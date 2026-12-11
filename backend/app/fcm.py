from __future__ import annotations

import base64
import hashlib
import json
import os
import time
from typing import Any

import asyncpg
import httpx
import jwt

from app.db import _acquire_conn

FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging"
OAUTH_TOKEN_URL = "https://oauth2.googleapis.com/token"


class FcmClient:
    def __init__(self) -> None:
        self._sa: dict[str, Any] | None = None
        self._loaded_env = False
        self._access_token: str | None = None
        self._access_token_exp: float = 0.0

    def _load_service_account(self) -> dict[str, Any] | None:
        if self._loaded_env:
            return self._sa
        self._loaded_env = True
        raw_json = os.getenv("FIREBASE_SERVICE_ACCOUNT_JSON", "").strip()
        if not raw_json:
            file_path = os.getenv("FIREBASE_SERVICE_ACCOUNT_FILE", "").strip()
            if file_path and os.path.isfile(file_path):
                with open(file_path, "r", encoding="utf-8") as fh:
                    raw_json = fh.read().strip()
        if not raw_json:
            self._sa = None
            return None
        try:
            if not raw_json.startswith("{"):
                raw_json = base64.b64decode(raw_json).decode("utf-8")
            parsed = json.loads(raw_json)
            if (
                isinstance(parsed, dict)
                and parsed.get("project_id")
                and parsed.get("client_email")
                and parsed.get("private_key")
            ):
                self._sa = parsed
        except Exception:
            self._sa = None
        return self._sa

    @property
    def is_configured(self) -> bool:
        return self._load_service_account() is not None

    async def _get_access_token(self, client: httpx.AsyncClient) -> str | None:
        sa = self._load_service_account()
        if not sa:
            return None
        now = time.time()
        if self._access_token and now < self._access_token_exp - 120.0:
            return self._access_token
        iat = int(now)
        exp = iat + 3600
        assertion = jwt.encode(
            {
                "iss": sa["client_email"],
                "scope": FCM_SCOPE,
                "aud": OAUTH_TOKEN_URL,
                "iat": iat,
                "exp": exp,
            },
            sa["private_key"],
            algorithm="RS256",
        )
        resp = await client.post(
            OAUTH_TOKEN_URL,
            data={
                "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
                "assertion": assertion,
            },
            timeout=10.0,
        )
        if resp.status_code != 200:
            return None
        payload = resp.json()
        tok = payload.get("access_token")
        if not tok:
            return None
        self._access_token = str(tok)
        self._access_token_exp = now + float(payload.get("expires_in") or 3600)
        return self._access_token

    async def send_push_to_uids(
        self,
        pool: asyncpg.Pool,
        target_uids: list[int],
        *,
        title: str,
        body: str,
        channel_id: str,
        data: dict[str, str] | None = None,
    ) -> int:
        clean_uids = sorted({int(u) for u in target_uids if int(u) > 0})
        if not clean_uids or not self.is_configured:
            return 0
        async with _acquire_conn(pool) as conn:
            rows = await conn.fetch(
                """
                SELECT DISTINCT ON (fcm_token) device_id, fcm_token
                FROM device_push_tokens
                WHERE uid = ANY($1::bigint[])
                ORDER BY fcm_token, updated_at_ms DESC
                """,
                clean_uids,
            )
        if not rows:
            return 0
        sa = self._load_service_account()
        assert sa is not None
        endpoint = f"https://fcm.googleapis.com/v1/projects/{sa['project_id']}/messages:send"
        sent = 0
        stale_tokens: list[str] = []
        str_data = {str(k): str(v) for k, v in (data or {}).items()}
        str_data.setdefault("title", title[:120])
        str_data.setdefault("body", body[:240])
        str_data.setdefault("channel_id", channel_id)
        if not str_data.get("event_id"):
            digest = hashlib.sha1(
                f"{channel_id}:{str_data.get('deep_link', '')}:{title[:120]}:{body[:240]}".encode("utf-8")
            ).hexdigest()[:16]
            str_data["event_id"] = f"auto:{digest}"

        async with httpx.AsyncClient() as client:
            token = await self._get_access_token(client)
            if not token:
                return 0
            headers = {
                "Authorization": f"Bearer {token}",
                "Content-Type": "application/json",
            }
            for r in rows:
                fcm_tok = str(r["fcm_token"])
                # Data-only message ensures Android always invokes PlatterFirebaseMessagingService
                # for deterministic dedup and PendingIntent deep-link routing in all app states.
                msg = {
                    "message": {
                        "token": fcm_tok,
                        "data": str_data,
                        "android": {
                            "priority": "HIGH",
                        },
                    }
                }
                try:
                    resp = await client.post(endpoint, json=msg, headers=headers, timeout=8.0)
                    if resp.status_code == 200:
                        sent += 1
                    elif resp.status_code in (404, 410) or "UNREGISTERED" in resp.text:
                        stale_tokens.append(fcm_tok)
                except Exception:
                    continue

        if stale_tokens:
            async with _acquire_conn(pool) as conn:
                await conn.execute(
                    "DELETE FROM device_push_tokens WHERE fcm_token = ANY($1::text[])",
                    stale_tokens,
                )
        return sent


fcm_client = FcmClient()
