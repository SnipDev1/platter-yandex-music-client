from __future__ import annotations

import ipaddress
import re
from typing import Any
from urllib.parse import quote, urljoin, urlparse

from fastapi import HTTPException
import httpx

from app.auth import get_sc_upstream_proxy, sign_relay_url

_ALLOWED_EXACT_HOSTS = frozenset(
    {
        "api-v2.soundcloud.com",
        "soundcloud.com",
        "m.soundcloud.com",
        "on.soundcloud.com",
        "media.soundcloud.com",
    }
)
_ALLOWED_SUFFIXES = (".sndcdn.com", ".soundcloud.com", ".soundcloud.cloud")
_MAX_REDIRECTS = 5
_EXT_X_MAP_URI_RE = re.compile(r'(#EXT-X-MAP:[^\n]*URI=")([^"]+)(")')
_EXT_X_KEY_URI_RE = re.compile(r'(#EXT-X-KEY:[^\n]*URI=")([^"]+)(")')


def is_allowed_soundcloud_url(url: str) -> bool:
    if not url or not isinstance(url, str):
        return False
    raw = url.strip()
    if len(raw) > 2048 or any(ch.isspace() for ch in raw):
        return False
    parsed = urlparse(raw)
    if parsed.scheme.lower() != "https":
        return False
    if parsed.username or parsed.password:
        return False
    if parsed.port not in (None, 443):
        return False
    host = (parsed.hostname or "").rstrip(".").lower()
    if not host:
        return False
    # Reject raw IP addresses / localhost explicitly
    if host in ("localhost", "localhost.localdomain"):
        return False
    try:
        ipaddress.ip_address(host)
        return False
    except ValueError:
        pass
    if host in _ALLOWED_EXACT_HOSTS:
        return True
    return any(host.endswith(suffix) and len(host) > len(suffix) for suffix in _ALLOWED_SUFFIXES)


def create_sc_http_client() -> httpx.AsyncClient:
    proxy = get_sc_upstream_proxy()
    if proxy:
        return httpx.AsyncClient(proxy=proxy, follow_redirects=False, timeout=20.0)
    return httpx.AsyncClient(follow_redirects=False, timeout=20.0)


def _safe_sc_headers(
    sc_oauth_token: str | None = None,
    extra_headers: dict[str, str] | None = None,
    target_url: str | None = None,
) -> dict[str, str]:
    headers = {
        "User-Agent": (
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        ),
        "Accept": "application/json, text/plain, */*",
    }
    if target_url:
        host = (urlparse(target_url).hostname or "").rstrip(".").lower()
        if host == "soundcloud.com" or host.endswith(".soundcloud.com"):
            headers["Origin"] = "https://soundcloud.com"
            headers["Referer"] = "https://soundcloud.com/"
    if sc_oauth_token and sc_oauth_token.strip():
        headers["Authorization"] = f"OAuth {sc_oauth_token.strip()}"
    if extra_headers:
        for k, v in extra_headers.items():
            if k.lower() in ("range", "accept", "content-type"):
                headers[k] = v
    return headers


async def fetch_allowlisted_sc_response(
    client: httpx.AsyncClient,
    method: str,
    url: str,
    sc_oauth_token: str | None = None,
    json_body: Any = None,
    extra_headers: dict[str, str] | None = None,
    stream: bool = False,
) -> httpx.Response:
    current_url = url.strip()
    current_method = method.upper()
    if current_method not in ("GET", "POST", "PUT", "DELETE", "HEAD"):
        raise HTTPException(status_code=400, detail="Unsupported HTTP method")
    for _ in range(_MAX_REDIRECTS + 1):
        if not is_allowed_soundcloud_url(current_url):
            raise HTTPException(status_code=400, detail="Disallowed target SoundCloud host")
        try:
            headers = _safe_sc_headers(sc_oauth_token, extra_headers, target_url=current_url)
            if stream:
                req = client.build_request(
                    current_method,
                    current_url,
                    headers=headers,
                    json=json_body if (json_body is not None and current_method in ("POST", "PUT")) else None,
                    content=b"" if (json_body is None and current_method in ("POST", "PUT")) else None,
                    timeout=30.0,
                )
                resp = await client.send(req, stream=True, follow_redirects=False)
            else:
                kwargs: dict[str, Any] = {
                    "headers": headers,
                    "follow_redirects": False,
                    "timeout": 20.0,
                }
                if json_body is not None and current_method in ("POST", "PUT"):
                    kwargs["json"] = json_body
                elif current_method in ("POST", "PUT"):
                    kwargs["content"] = b""
                resp = await client.request(current_method, current_url, **kwargs)
        except httpx.HTTPError as exc:
            raise HTTPException(status_code=502, detail=f"SoundCloud upstream error: {exc}") from exc

        if resp.status_code in (301, 302, 303, 307, 308):
            loc = resp.headers.get("location")
            await resp.aclose()
            if not loc:
                raise HTTPException(status_code=502, detail="Redirect without Location")
            next_url = urljoin(current_url, loc.strip())
            if not is_allowed_soundcloud_url(next_url):
                raise HTTPException(status_code=400, detail="Disallowed redirect target")
            current_url = next_url
            if resp.status_code in (301, 302, 303):
                current_method = "GET"
                json_body = None
            continue
        return resp
    raise HTTPException(status_code=502, detail="Too many SoundCloud redirects")


def build_signed_relay_endpoint_url(
    endpoint_path: str,
    target_url: str,
    public_base_url: str,
    exp_ms: int,
    secret: str | None = None,
) -> str:
    sig = sign_relay_url(target_url, exp_ms, secret=secret)
    base = public_base_url.rstrip("/")
    encoded = quote(target_url, safe="")
    return f"{base}{endpoint_path}?url={encoded}&exp={exp_ms}&sig={sig}"


def rewrite_hls_playlist(
    playlist_text: str,
    base_url: str,
    public_base_url: str,
    exp_ms: int,
    secret: str | None = None,
) -> str:
    lines = playlist_text.splitlines()
    out: list[str] = []
    for raw_line in lines:
        line = raw_line.strip()
        if not line:
            out.append(raw_line)
            continue
        if line.startswith("#"):
            def _replace_attr(match: re.Match[str], is_master_variant: bool = False) -> str:
                abs_uri = urljoin(base_url, match.group(2))
                if not is_allowed_soundcloud_url(abs_uri):
                    return match.group(0)
                endpoint = "/v1/sc/hls" if is_master_variant else "/v1/sc/stream"
                signed = build_signed_relay_endpoint_url(endpoint, abs_uri, public_base_url, exp_ms, secret=secret)
                return f"{match.group(1)}{signed}{match.group(3)}"

            rewritten = _EXT_X_MAP_URI_RE.sub(lambda m: _replace_attr(m, False), raw_line)
            rewritten = _EXT_X_KEY_URI_RE.sub(lambda m: _replace_attr(m, False), rewritten)
            out.append(rewritten)
            continue

        abs_url = urljoin(base_url, line)
        if not is_allowed_soundcloud_url(abs_url):
            out.append(raw_line)
            continue
        endpoint = "/v1/sc/hls" if (".m3u8" in abs_url.lower() and not out[-1].startswith("#EXTINF")) else "/v1/sc/stream"
        out.append(build_signed_relay_endpoint_url(endpoint, abs_url, public_base_url, exp_ms, secret=secret))
    return "\n".join(out) + ("\n" if playlist_text.endswith("\n") else "")
