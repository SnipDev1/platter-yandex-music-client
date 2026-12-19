from __future__ import annotations

from dataclasses import dataclass
import hashlib
import hmac
import os
import re
import time
from typing import Any

import httpx
import jwt
from fastapi import Header, HTTPException, Request

JWT_ISSUER = "platter-stats"
DEFAULT_YANDEX_ACCOUNT_URL = "https://api.music.yandex.net/account/status"
DEFAULT_SOUNDCLOUD_ME_URL = "https://api-v2.soundcloud.com/me"
SC_UID_BASE = 9_000_000_000_000_000
DEFAULT_JWT_TTL_SECONDS = 14 * 24 * 3600
_TOKEN_RE = re.compile(r"^\S{16,512}$")


@dataclass(frozen=True)
class SoundCloudIdentity:
    sc_user_id: int
    username: str
    full_name: str | None = None
    avatar_url: str | None = None


def get_sc_upstream_proxy() -> str | None:
    raw = os.environ.get("SOUNDCLOUD_UPSTREAM_PROXY", "").strip()
    return raw or None


def get_jwt_secret() -> str:
    secret = os.environ.get("JWT_SECRET", "").strip()
    if len(secret) < 32:
        raise RuntimeError("JWT_SECRET must be set and at least 32 characters long")
    return secret


def get_jwt_ttl_seconds() -> int:
    raw = os.environ.get("JWT_TTL_SECONDS", "").strip()
    if not raw:
        return DEFAULT_JWT_TTL_SECONDS
    try:
        return max(300, min(int(raw), 90 * 24 * 3600))
    except ValueError:
        return DEFAULT_JWT_TTL_SECONDS


def extract_yandex_oauth_token(authorization: str | None) -> str:
    if not authorization:
        raise HTTPException(status_code=401, detail="Missing Authorization header")
    parts = authorization.strip().split(" ", 1)
    if len(parts) != 2 or parts[0].lower() not in ("oauth", "bearer"):
        raise HTTPException(status_code=401, detail="Expected Authorization: OAuth <token>")
    token = parts[1].strip()
    if not _TOKEN_RE.match(token):
        raise HTTPException(status_code=401, detail="Malformed OAuth token")
    return token


async def verify_yandex_oauth(token: str, http_client: httpx.AsyncClient) -> tuple[int, str]:
    account_url = os.environ.get("YANDEX_ACCOUNT_URL", DEFAULT_YANDEX_ACCOUNT_URL)
    try:
        resp = await http_client.get(
            account_url,
            headers={
                "Authorization": f"OAuth {token}",
                "Accept-Language": "ru",
                "X-Yandex-Music-Client": "YandexMusicAndroid/24023621",
            },
            timeout=8.0,
        )
    except httpx.HTTPError as exc:
        raise HTTPException(status_code=502, detail="Failed to reach Yandex Music auth") from exc

    if resp.status_code in (401, 403):
        raise HTTPException(status_code=401, detail="Invalid or expired Yandex OAuth token")
    if resp.status_code >= 400:
        raise HTTPException(status_code=502, detail=f"Yandex Music auth error ({resp.status_code})")

    try:
        payload: dict[str, Any] = resp.json()
    except ValueError as exc:
        raise HTTPException(status_code=502, detail="Invalid JSON from Yandex Music") from exc

    result = payload.get("result") or {}
    account = result.get("account") or {}
    uid = account.get("uid")
    if not isinstance(uid, int) or uid <= 0:
        raise HTTPException(status_code=401, detail="Yandex account UID missing")

    login = str(account.get("login") or account.get("displayName") or uid)
    return uid, login[:120]


def issue_jwt(uid: int, secret: str | None = None, now_sec: int | None = None) -> tuple[str, int]:
    key = secret if secret is not None else get_jwt_secret()
    iat = int(time.time()) if now_sec is None else now_sec
    exp = iat + get_jwt_ttl_seconds()
    token = jwt.encode(
        {
            "sub": str(uid),
            "iss": JWT_ISSUER,
            "iat": iat,
            "exp": exp,
        },
        key,
        algorithm="HS256",
    )
    return token, exp * 1000


def decode_jwt(token: str, secret: str | None = None) -> int:
    key = secret if secret is not None else get_jwt_secret()
    try:
        claims = jwt.decode(
            token,
            key,
            algorithms=["HS256"],
            issuer=JWT_ISSUER,
            options={"require": ["sub", "exp", "iat", "iss"]},
        )
        uid = int(claims["sub"])
        if uid <= 0:
            raise ValueError("non-positive uid")
        return uid
    except (jwt.PyJWTError, ValueError, TypeError) as exc:
        raise HTTPException(status_code=401, detail="Invalid or expired session token") from exc


def require_uid(authorization: str | None = Header(default=None)) -> int:
    if not authorization:
        raise HTTPException(status_code=401, detail="Missing Authorization header")
    parts = authorization.strip().split(" ", 1)
    if len(parts) != 2 or parts[0].lower() != "bearer":
        raise HTTPException(status_code=401, detail="Expected Authorization: Bearer <jwt>")
    return decode_jwt(parts[1].strip())


def client_ip(request: Request) -> str:
    if request.client and request.client.host:
        return request.client.host
    return "unknown"


async def verify_soundcloud_oauth(token: str, http_client: httpx.AsyncClient) -> SoundCloudIdentity:
    cleaned = token.strip().strip("\"'")
    if cleaned.lower().startswith("oauth "):
        cleaned = cleaned[6:].strip()
    elif cleaned.lower().startswith("bearer "):
        cleaned = cleaned[7:].strip()
    if len(cleaned) < 8 or len(cleaned) > 4096 or any(ch.isspace() for ch in cleaned):
        raise HTTPException(status_code=401, detail="Malformed SoundCloud OAuth token")
    me_url = os.environ.get("SOUNDCLOUD_ME_URL", DEFAULT_SOUNDCLOUD_ME_URL)
    try:
        resp = await http_client.get(
            me_url,
            headers={
                "Authorization": f"OAuth {cleaned}",
                "Accept": "application/json",
            },
            timeout=10.0,
        )
    except httpx.HTTPError as exc:
        raise HTTPException(status_code=502, detail="Failed to reach SoundCloud auth") from exc

    if resp.status_code in (401, 403):
        raise HTTPException(status_code=401, detail="Invalid or expired SoundCloud OAuth token")
    if resp.status_code >= 400:
        raise HTTPException(status_code=502, detail=f"SoundCloud auth error ({resp.status_code})")

    try:
        payload: dict[str, Any] = resp.json()
    except ValueError as exc:
        raise HTTPException(status_code=502, detail="Invalid JSON from SoundCloud") from exc

    sc_uid = payload.get("id")
    if not isinstance(sc_uid, int) or sc_uid <= 0:
        raise HTTPException(status_code=401, detail="SoundCloud user ID missing")

    username = str(payload.get("username") or payload.get("permalink") or f"sc_{sc_uid}")[:120]
    full_name = str(payload.get("full_name") or "").strip()[:120] or None
    avatar_url = str(payload.get("avatar_url") or "").strip()[:512] or None
    return SoundCloudIdentity(
        sc_user_id=sc_uid,
        username=username,
        full_name=full_name,
        avatar_url=avatar_url,
    )


def sign_relay_url(url: str, exp_ms: int, secret: str | None = None) -> str:
    key = (secret if secret is not None else get_jwt_secret()).encode("utf-8")
    msg = f"{exp_ms}\n{url}".encode("utf-8")
    return hmac.new(key, msg, hashlib.sha256).hexdigest()


def verify_relay_url(url: str, exp_ms: int, sig: str, secret: str | None = None, now_ms: int | None = None) -> bool:
    if not url or not sig or exp_ms <= 0:
        return False
    cur_ms = int(time.time() * 1000) if now_ms is None else now_ms
    if cur_ms > exp_ms:
        return False
    expected = sign_relay_url(url, exp_ms, secret=secret)
    return hmac.compare_digest(expected, sig.strip().lower())
