from __future__ import annotations

from contextlib import asynccontextmanager

import asyncpg
import httpx
from fastapi import Depends, FastAPI, Header, Path, Query, Request

from app.auth import (
    client_ip,
    extract_yandex_oauth_token,
    get_jwt_secret,
    issue_jwt,
    require_uid,
    verify_yandex_oauth,
)
from app.db import (
    clear_account_stats,
    create_db_pool,
    insert_platter_events,
    load_user_summary,
    remove_track_stats,
    sync_user_snapshot,
    touch_user,
)
from app.models import (
    AuthResponse,
    IngestAckResponse,
    IngestEventsRequest,
    StatsSummaryResponse,
    SyncAckResponse,
    SyncSnapshotRequest,
)
from app.rate_limit import (
    auth_ip_limiter,
    read_uid_limiter,
    write_ip_limiter,
    write_uid_limiter,
)


@asynccontextmanager
async def lifespan(app: FastAPI):
    get_jwt_secret()  # Fail fast if JWT secret is missing or weak
    pool = await create_db_pool()
    http_client = httpx.AsyncClient()
    app.state.pool = pool
    app.state.http = http_client
    try:
        yield
    finally:
        await http_client.aclose()
        await pool.close()


app = FastAPI(
    title="Platter Stats API",
    version="1.0.0",
    docs_url=None,
    redoc_url=None,
    openapi_url=None,
    lifespan=lifespan,
)


@app.get("/health")
async def health(request: Request) -> dict[str, str]:
    pool: asyncpg.Pool = request.app.state.pool
    async with pool.acquire() as conn:
        await conn.fetchval("SELECT 1")
    return {"status": "ok"}


@app.post("/v1/auth/yandex", response_model=AuthResponse)
async def auth_yandex(
    request: Request,
    authorization: str | None = Header(default=None),
) -> AuthResponse:
    auth_ip_limiter.check(client_ip(request))
    yandex_token = extract_yandex_oauth_token(authorization)
    uid, login = await verify_yandex_oauth(yandex_token, request.app.state.http)
    await touch_user(request.app.state.pool, uid, login)
    access_token, expires_at_ms = issue_jwt(uid)
    return AuthResponse(access_token=access_token, uid=uid, expires_at_ms=expires_at_ms)


@app.post("/v1/stats/events", response_model=IngestAckResponse)
async def ingest_events(
    request: Request,
    body: IngestEventsRequest,
    uid: int = Depends(require_uid),
) -> IngestAckResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    accepted = await insert_platter_events(request.app.state.pool, uid, body.events)
    return IngestAckResponse(accepted=accepted)


@app.post("/v1/stats/sync", response_model=SyncAckResponse)
async def sync_snapshot(
    request: Request,
    body: SyncSnapshotRequest,
    tz: str = Query(default="UTC", max_length=64),
    uid: int = Depends(require_uid),
) -> SyncAckResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    hist_upserts, base_upserts = await sync_user_snapshot(
        pool=request.app.state.pool,
        uid=uid,
        history_records=body.history_records,
        likes_baselines=body.likes_baselines,
        artist_avatars=body.artist_avatars,
        hidden_tracks=body.hidden_tracks,
        tz_name=tz,
    )
    return SyncAckResponse(history_upserts=hist_upserts, baselines_upserts=base_upserts)


@app.get("/v1/stats/summary", response_model=StatsSummaryResponse)
async def stats_summary(
    request: Request,
    tz: str = Query(default="UTC", max_length=64),
    uid: int = Depends(require_uid),
) -> StatsSummaryResponse:
    read_uid_limiter.check(str(uid))
    return await load_user_summary(request.app.state.pool, uid, tz_name=tz)


@app.delete("/v1/stats/tracks/{track_id}", response_model=StatsSummaryResponse)
async def delete_track_stats(
    request: Request,
    track_id: str = Path(pattern=r"^[A-Za-z0-9:_-]{1,64}$"),
    tz: str = Query(default="UTC", max_length=64),
    uid: int = Depends(require_uid),
) -> StatsSummaryResponse:
    write_uid_limiter.check(str(uid))
    return await remove_track_stats(request.app.state.pool, uid, track_id, tz_name=tz)


@app.delete("/v1/stats/account")
async def delete_account_stats(
    request: Request,
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_uid_limiter.check(str(uid))
    await clear_account_stats(request.app.state.pool, uid)
    return {"status": "cleared"}
