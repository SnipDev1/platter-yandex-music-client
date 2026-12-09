from __future__ import annotations

import json
import re
import time
from collections import OrderedDict
from typing import Any, Literal, Mapping
from urllib.parse import quote_plus, urljoin

import httpx
from pydantic import BaseModel, Field

RZT_BASE_URL = "https://risazatvorchestvo.com"
_CACHE_MAX_ENTRIES = 500
_TTL_RESULT_SEC = 900.0
_TTL_CAPTCHA_SEC = 60.0

_FEAT_RE = re.compile(r"\((?:feat\.?|ft\.?|при уч\.?)[^)]*\)|\[[^\]]*\]", re.IGNORECASE)
_SPACE_RE = re.compile(r"\s+")
_NON_WORD_RE = re.compile(r"[^\w\s]+", re.UNICODE)
_NEXT_DATA_RE = re.compile(
    r'<script[^>]*\bid=["\']__NEXT_DATA__["\'][^>]*>(.*?)</script>',
    re.DOTALL | re.IGNORECASE,
)


class RztCriterionOut(BaseModel):
    name: str
    score: int
    max_score: int = 10


class RztReviewOut(BaseModel):
    author: str
    score: int | None = None
    date: str | None = None
    text: str


class RztReleaseOut(BaseModel):
    id: str | None = None
    title: str
    artist: str
    cover_url: str | None = None
    url: str
    total_score: int | None = None
    flomaster_score: int | None = None
    community_score: int | None = None
    criteria: list[RztCriterionOut] = Field(default_factory=list)
    reviews: list[RztReviewOut] = Field(default_factory=list)


class RztLookupResponse(BaseModel):
    status: Literal["found", "not_found", "captcha_required", "error"]
    match_type: Literal["track", "album"] | None = None
    release: RztReleaseOut | None = None
    search_url: str


_cache: OrderedDict[str, tuple[float, RztLookupResponse]] = OrderedDict()


def clear_rzt_cache() -> None:
    _cache.clear()


_CYR_TRANSLIT = {
    "а": "a", "б": "b", "в": "v", "г": "g", "д": "d", "е": "e", "ё": "e",
    "ж": "zh", "з": "z", "и": "i", "й": "y", "к": "k", "л": "l", "м": "m",
    "н": "n", "о": "o", "п": "p", "р": "r", "с": "s", "т": "t", "у": "u",
    "ф": "f", "х": "h", "ц": "ts", "ч": "ch", "ш": "sh", "щ": "shch",
    "ъ": "", "ы": "y", "ь": "", "э": "e", "ю": "yu", "я": "ya",
}
_LINK_RE = re.compile(
    r'<a[^>]+href=["\']([^"\']*?/release/[a-z0-9-]+[^"\']*)["\'][^>]*>(.*?)</a>',
    re.DOTALL | re.IGNORECASE,
)
_OG_TITLE_RE = re.compile(
    r'<meta[^>]+(?:property|name)=["\']og:title["\'][^>]+content=["\']([^"\']+)["\']|<meta[^>]+content=["\']([^"\']+)["\'][^>]+(?:property|name)=["\']og:title["\']',
    re.IGNORECASE,
)
_OG_IMAGE_RE = re.compile(
    r'<meta[^>]+(?:property|name)=["\']og:image["\'][^>]+content=["\']([^"\']+)["\']|<meta[^>]+content=["\']([^"\']+)["\'][^>]+(?:property|name)=["\']og:image["\']',
    re.IGNORECASE,
)
_TITLE_RE = re.compile(r"<title[^>]*>(.*?)</title>", re.DOTALL | re.IGNORECASE)


def slugify_for_rzt(text: str | None) -> str:
    if not text:
        return ""
    cleaned = _FEAT_RE.sub(" ", text).strip().lower()
    out: list[str] = []
    for ch in cleaned:
        if ch in _CYR_TRANSLIT:
            out.append(_CYR_TRANSLIT[ch])
        elif ("a" <= ch <= "z") or ("0" <= ch <= "9"):
            out.append(ch)
        else:
            out.append("-")
    return re.sub(r"-{2,}", "-", "".join(out)).strip("-")


def build_direct_release_urls(artist: str, target_title: str) -> list[str]:
    t_slug = slugify_for_rzt(target_title)
    if not t_slug:
        return []
    parts = [p.strip() for p in re.split(r"[,&;]", artist or "") if p.strip()]
    primary_a = slugify_for_rzt(parts[0] if parts else artist)
    full_a = slugify_for_rzt(artist)
    urls: list[str] = []
    if primary_a:
        urls.append(f"{RZT_BASE_URL}/release/{t_slug}-{primary_a}")
    if full_a and full_a != primary_a:
        urls.append(f"{RZT_BASE_URL}/release/{t_slug}-{full_a}")
    return urls


def normalize_query(text: str | None) -> str:
    if not text:
        return ""
    cleaned = _FEAT_RE.sub(" ", text)
    cleaned = _NON_WORD_RE.sub(" ", cleaned)
    return _SPACE_RE.sub(" ", cleaned).strip().lower()


def build_search_url(artist: str, title: str, album: str | None = None) -> str:
    q = f"{normalize_query(artist)} {normalize_query(title or album)}".strip()
    if not q:
        return RZT_BASE_URL
    return f"{RZT_BASE_URL}/search?q={quote_plus(q)}"


def detect_smartcaptcha(
    status_code: int,
    final_url: str,
    headers: Mapping[str, str],
    body: str,
) -> bool:
    if status_code in (307, 403, 429):
        return True
    lower_url = (final_url or "").lower()
    if "showcaptcha" in lower_url or "_ycch=" in lower_url:
        return True
    captcha_hdr = (
        headers.get("x-yandex-captcha")
        or headers.get("X-Yandex-Captcha")
        or ""
    ).strip().lower()
    if captcha_hdr == "captcha":
        return True
    snippet = (body or "")[:4096].lower()
    return "/tmgrdfrend/showcaptcha" in snippet or "smartcaptcha" in snippet


def _find_candidate_url_from_html(html: str, artist: str, target_title: str) -> str | None:
    title_slug = slugify_for_rzt(target_title)
    artist_slug = slugify_for_rzt(artist)
    best_score = -1
    best_url: str | None = None
    for href, raw_anchor in _LINK_RE.findall(html or ""):
        clean_href = href.split("#")[0].split("?")[0]
        abs_link = _abs_url(clean_href)
        if not abs_link:
            continue
        slug_lower = clean_href.lower()
        anchor_text = normalize_query(re.sub(r"<[^>]+>", " ", raw_anchor or ""))
        score = 0
        if title_slug and title_slug in slug_lower:
            score += 10
        if artist_slug and artist_slug in slug_lower:
            score += 6
        nt = normalize_query(target_title)
        na = normalize_query(artist)
        if nt and nt in anchor_text:
            score += 8
        if na and na in anchor_text:
            score += 5
        if score > best_score and score >= 6:
            best_score = score
            best_url = abs_link
    return best_url


def _parse_release_from_html(html: str, page_url: str, fallback_artist: str, fallback_title: str) -> RztReleaseOut | None:
    if not html:
        return None
    unescaped = html.replace('\\"', '"')
    m_tot = re.search(r'"(?:totalScore|total_score)"\s*:\s*(\d{1,3})', unescaped)
    total_score = int(m_tot.group(1)) if m_tot and 1 <= int(m_tot.group(1)) <= 90 else None
    m_fl = re.search(r'"(?:flomasterScore|flomaster_score|authorScore)"\s*:\s*(\d{1,3})', unescaped)
    flomaster_score = int(m_fl.group(1)) if m_fl and 1 <= int(m_fl.group(1)) <= 90 else None
    m_com = re.search(r'"(?:communityScore|community_score|usersScore)"\s*:\s*(\d{1,3})', unescaped)
    community_score = int(m_com.group(1)) if m_com and 1 <= int(m_com.group(1)) <= 90 else None

    m_og = _OG_TITLE_RE.search(html)
    og_title = (m_og.group(1) or m_og.group(2)).strip() if m_og else ""
    m_tag = _TITLE_RE.search(html)
    title_tag = (m_tag.group(1) or "").strip() if m_tag else ""
    if ("404" in title_tag or "не найден" in title_tag.lower()) and total_score is None:
        return None

    heading = og_title or title_tag
    parsed_artist, parsed_title = "", ""
    if heading:
        clean_h = heading.split("|")[0].split("— Риса")[0].strip()
        parts = re.split(r"\s[—–-]\s", clean_h, maxsplit=1)
        if len(parts) == 2:
            parsed_artist, parsed_title = parts[0].strip(), parts[1].strip()
        else:
            parsed_title = clean_h

    final_title = parsed_title or fallback_title
    final_artist = parsed_artist or fallback_artist
    if not final_title:
        return None
    m_img = _OG_IMAGE_RE.search(html)
    cover = _abs_url((m_img.group(1) or m_img.group(2)).strip()) if m_img else None
    is_release = "/release/" in page_url.lower() and "страница не найдена" not in html.lower()
    if total_score is None and flomaster_score is None and community_score is None and not is_release:
        return None
    return RztReleaseOut(
        title=final_title,
        artist=final_artist,
        cover_url=cover,
        url=page_url,
        total_score=total_score,
        flomaster_score=flomaster_score,
        community_score=community_score,
    )


def extract_next_data_json(html: str) -> dict[str, Any] | None:
    match = _NEXT_DATA_RE.search(html or "")
    if not match:
        return None
    try:
        loaded = json.loads(match.group(1))
        return loaded if isinstance(loaded, dict) else None
    except ValueError:
        return None


def _as_int(v: Any) -> int | None:
    if isinstance(v, bool) or v is None:
        return None
    if isinstance(v, (int, float)):
        return int(round(v))
    if isinstance(v, str):
        s = v.strip()
        if s.isdigit():
            return int(s)
    return None


def _abs_url(raw: str | None) -> str | None:
    if not raw:
        return None
    s = raw.strip()
    if not s:
        return None
    if s.startswith("http://") or s.startswith("https://"):
        return s
    return urljoin(RZT_BASE_URL, s)


def _extract_criteria(node: dict[str, Any]) -> list[RztCriterionOut]:
    known_keys = [
        ("Рифмы / образы", ("rhymes", "rhymesImages", "рифмы"), 10),
        ("Структура / ритмика", ("structure", "rhythm", "структура"), 10),
        ("Реализация стиля", ("realization", "style", "реализация"), 10),
        ("Индивидуальность / харизма", ("charisma", "individuality", "индивидуальность"), 10),
        ("Атмосфера / вайб", ("atmosphere", "vibe", "атмосфера"), 10),
    ]
    out: list[RztCriterionOut] = []
    raw_criteria = node.get("criteria") or node.get("grades")
    if isinstance(raw_criteria, list):
        for item in raw_criteria:
            if not isinstance(item, dict):
                continue
            name = str(item.get("name") or item.get("title") or "").strip()
            score = _as_int(item.get("score") or item.get("value"))
            max_score = _as_int(item.get("max_score") or item.get("maxScore") or item.get("max")) or 10
            if name and score is not None:
                out.append(RztCriterionOut(name=name, score=score, max_score=max_score))
        if out:
            return out

    scores_obj = node.get("scores") if isinstance(node.get("scores"), dict) else node
    if isinstance(scores_obj, dict):
        for label, keys, max_val in known_keys:
            for k in keys:
                val = _as_int(scores_obj.get(k))
                if val is not None:
                    out.append(RztCriterionOut(name=label, score=val, max_score=max_val))
                    break
    return out


def _extract_reviews(node: dict[str, Any]) -> list[RztReviewOut]:
    raw_reviews = node.get("reviews") or node.get("comments") or []
    if not isinstance(raw_reviews, list):
        return []
    out: list[RztReviewOut] = []
    for item in raw_reviews[:25]:
        if not isinstance(item, dict):
            continue
        text = str(item.get("text") or item.get("body") or item.get("content") or "").strip()
        if not text:
            continue
        author_obj = item.get("author")
        if isinstance(author_obj, dict):
            author = str(author_obj.get("name") or author_obj.get("username") or "Слушатель").strip()
        else:
            author = str(item.get("authorName") or author_obj or "Слушатель").strip()
        score = _as_int(item.get("score") or item.get("totalScore") or item.get("rating"))
        date = str(item.get("createdAt") or item.get("date") or "").strip() or None
        out.append(RztReviewOut(author=author or "Слушатель", score=score, date=date, text=text[:1500]))
    return out


def parse_release_from_next_data(data: dict[str, Any], fallback_url: str) -> RztReleaseOut | None:
    page_props = (data.get("props") or {}).get("pageProps") if isinstance(data.get("props"), dict) else None
    if not isinstance(page_props, dict):
        return None
    node = (
        page_props.get("release")
        or page_props.get("post")
        or page_props.get("item")
        or (page_props if ("title" in page_props and ("totalScore" in page_props or "score" in page_props or "rating" in page_props)) else None)
    )
    if not isinstance(node, dict):
        return None
    title = str(node.get("title") or node.get("name") or "").strip()
    if not title:
        return None
    artist_raw = node.get("artist") or node.get("artists") or node.get("author") or ""
    if isinstance(artist_raw, list):
        artist = ", ".join(
            str(a.get("name") if isinstance(a, dict) else a).strip()
            for a in artist_raw
            if a
        )
    elif isinstance(artist_raw, dict):
        artist = str(artist_raw.get("name") or "").strip()
    else:
        artist = str(artist_raw).strip()

    url = _abs_url(node.get("url") or node.get("slug")) or fallback_url
    if url and not url.startswith(RZT_BASE_URL) and node.get("slug"):
        url = f"{RZT_BASE_URL}/release/{node['slug']}"
    reviews = _extract_reviews(page_props) or _extract_reviews(node)
    return RztReleaseOut(
        id=str(node.get("id")) if node.get("id") is not None else None,
        title=title,
        artist=artist,
        cover_url=_abs_url(node.get("cover") or node.get("coverUrl") or node.get("image")),
        url=url,
        total_score=_as_int(node.get("totalScore") or node.get("score") or node.get("rating")),
        flomaster_score=_as_int(node.get("flomasterScore") or node.get("authorScore")),
        community_score=_as_int(node.get("communityScore") or node.get("usersScore")),
        criteria=_extract_criteria(node),
        reviews=reviews,
    )


def _match_candidate_from_search(
    data: dict[str, Any],
    artist: str,
    target_title: str,
) -> tuple[str | None, RztReleaseOut | None]:
    page_props = (data.get("props") or {}).get("pageProps") if isinstance(data.get("props"), dict) else None
    if not isinstance(page_props, dict):
        return None, None
    results = (
        page_props.get("results")
        or page_props.get("releases")
        or page_props.get("items")
        or []
    )
    if not isinstance(results, list) or not results:
        return None, None

    norm_artist = normalize_query(artist)
    norm_title = normalize_query(target_title)
    best_item: dict[str, Any] | None = None
    best_score = -1
    for item in results:
        if not isinstance(item, dict):
            continue
        it_title = normalize_query(str(item.get("title") or item.get("name") or ""))
        if not it_title:
            continue
        score = 0
        if it_title == norm_title:
            score += 10
        elif norm_title and (norm_title in it_title or it_title in norm_title):
            score += 5
        it_artist = normalize_query(str(item.get("artist") or item.get("artists") or ""))
        if norm_artist and (norm_artist in it_artist or it_artist in norm_artist):
            score += 4
        if score > best_score and score >= 5:
            best_score = score
            best_item = item

    if best_item is None:
        return None, None

    item_url = _abs_url(best_item.get("url") or (f"/release/{best_item['slug']}" if best_item.get("slug") else None))
    direct = parse_release_from_next_data({"props": {"pageProps": {"release": best_item}}}, item_url or RZT_BASE_URL)
    return item_url, direct


def _cache_get(key: str) -> RztLookupResponse | None:
    entry = _cache.get(key)
    if not entry:
        return None
    expires_at, val = entry
    if time.monotonic() > expires_at:
        _cache.pop(key, None)
        return None
    _cache.move_to_end(key)
    return val


def _cache_put(key: str, val: RztLookupResponse) -> None:
    ttl = _TTL_CAPTCHA_SEC if val.status in ("captcha_required", "error") else _TTL_RESULT_SEC
    _cache[key] = (time.monotonic() + ttl, val)
    _cache.move_to_end(key)
    while len(_cache) > _CACHE_MAX_ENTRIES:
        _cache.popitem(last=False)


async def lookup_rzt(
    http: httpx.AsyncClient,
    artist: str,
    title: str,
    album: str | None = None,
    cookie: str | None = None,
) -> RztLookupResponse:
    norm_artist = normalize_query(artist)
    norm_title = normalize_query(title)
    norm_album = normalize_query(album)
    cache_key = f"{norm_artist}|{norm_title}|{norm_album}"
    search_url = build_search_url(artist, title, album)

    if not norm_title and not norm_album:
        return RztLookupResponse(status="not_found", search_url=search_url)

    if not cookie:
        cached = _cache_get(cache_key)
        if cached is not None:
            return cached

    headers: dict[str, str] = {
        "User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36",
        "Accept": "text/html,application/json;q=0.9,*/*;q=0.8",
        "Accept-Language": "ru-RU,ru;q=0.9,en;q=0.8",
    }
    if cookie:
        headers["Cookie"] = cookie

    candidates: list[tuple[Literal["track", "album"], str]] = []
    if norm_title:
        candidates.append(("track", title))
    if norm_album and norm_album != norm_title:
        candidates.append(("album", album or ""))

    captcha_url: str | None = None
    for match_type, target_name in candidates:
        for direct_url in build_direct_release_urls(artist, target_name):
            try:
                d_resp = await http.get(direct_url, headers=headers, follow_redirects=True, timeout=6.0)
                if detect_smartcaptcha(d_resp.status_code, str(d_resp.url), d_resp.headers, d_resp.text):
                    captcha_url = captcha_url or direct_url
                    res = RztLookupResponse(status="captcha_required", search_url=captcha_url)
                    if not cookie:
                        _cache_put(cache_key, res)
                    return res
                if d_resp.status_code == 200:
                    d_data = extract_next_data_json(d_resp.text)
                    parsed = (parse_release_from_next_data(d_data, str(d_resp.url)) if d_data else None) or _parse_release_from_html(d_resp.text, str(d_resp.url), artist, target_name)
                    if parsed is not None:
                        res = RztLookupResponse(status="found", match_type=match_type, release=parsed, search_url=parsed.url)
                        if not cookie:
                            _cache_put(cache_key, res)
                        return res
            except Exception:
                pass

        cand_url = build_search_url(artist, target_name)
        try:
            resp = await http.get(cand_url, headers=headers, follow_redirects=True, timeout=6.0)
        except Exception:
            res = RztLookupResponse(status="error", search_url=search_url)
            if not cookie:
                _cache_put(cache_key, res)
            return res

        if detect_smartcaptcha(resp.status_code, str(resp.url), resp.headers, resp.text):
            res = RztLookupResponse(status="captcha_required", search_url=captcha_url or cand_url)
            if not cookie:
                _cache_put(cache_key, res)
            return res

        if resp.status_code != 200:
            continue

        next_data = extract_next_data_json(resp.text)
        item_url, fallback_release = _match_candidate_from_search(next_data, artist, target_name) if next_data else (None, None)
        if not item_url:
            item_url = _find_candidate_url_from_html(resp.text, artist, target_name)
        if item_url:
            try:
                rel_resp = await http.get(item_url, headers=headers, follow_redirects=True, timeout=6.0)
                if detect_smartcaptcha(rel_resp.status_code, str(rel_resp.url), rel_resp.headers, rel_resp.text):
                    return RztLookupResponse(status="captcha_required", search_url=item_url)
                if rel_resp.status_code == 200:
                    rel_data = extract_next_data_json(rel_resp.text)
                    parsed = (parse_release_from_next_data(rel_data, item_url) if rel_data else None) or _parse_release_from_html(rel_resp.text, str(rel_resp.url), artist, target_name)
                    if parsed is not None:
                        res = RztLookupResponse(
                            status="found",
                            match_type=match_type,
                            release=parsed,
                            search_url=parsed.url,
                        )
                        if not cookie:
                            _cache_put(cache_key, res)
                        return res
            except Exception:
                pass

        if fallback_release is not None:
            res = RztLookupResponse(
                status="found",
                match_type=match_type,
                release=fallback_release,
                search_url=fallback_release.url,
            )
            if not cookie:
                _cache_put(cache_key, res)
            return res

    res = RztLookupResponse(status="not_found", search_url=search_url)
    if not cookie:
        _cache_put(cache_key, res)
    return res
