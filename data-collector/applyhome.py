# -*- coding: utf-8 -*-
"""(선택) 한국부동산원 청약홈 분양정보 수집 → data.db 의 applyhome_notices / applyhome_models

공공데이터포털에서 '한국부동산원_청약홈 분양정보 조회 서비스'(15098547)를 활용신청하면
실거래가와 같은 serviceKey로 됩니다. config.json 의 "applyhome": {"enabled": true} 로 켭니다.

주소: https://api.odcloud.kr/api/ApplyhomeInfoDetailSvc/v1/<기능명>?page=1&perPage=200&serviceKey=...
  getAPTLttotPblancDetail      APT 분양 공고
  getRemndrLttotPblancDetail   무순위·잔여세대 공고
  getAPTLttotPblancMdl         APT 주택형별 상세 (분양가 LTTOT_TOP_AMOUNT, 만원)
응답(JSON): {"page":1,"perPage":200,"totalCount":..,"currentCount":..,"matchCount":..,"data":[{...}]}

단독 실행:  python applyhome.py
"""
from __future__ import annotations

import json
import sqlite3
import sys

from common import (ApiError, Http, clean, connect, load_config, log, normalize_service_key, now_iso,
                    setup_console, to_int)

BASE = "https://api.odcloud.kr/api/ApplyhomeInfoDetailSvc/v1"
SOURCES = {
    "apt": {"detail": "getAPTLttotPblancDetail", "mdl": "getAPTLttotPblancMdl", "label": "APT 분양"},
    "remndr": {"detail": "getRemndrLttotPblancDetail", "mdl": "getRemndrLttotPblancMdl", "label": "무순위·잔여"},
}

SCHEMA = """
CREATE TABLE IF NOT EXISTS applyhome_notices (
    source TEXT NOT NULL,              -- apt / remndr
    pblanc_no TEXT NOT NULL,           -- 공고번호
    house_manage_no TEXT,              -- 주택관리번호
    house_nm TEXT,                     -- 주택명
    region TEXT,                       -- 공급지역명 (서울, 경기 …)
    addr TEXT,                         -- 공급위치
    house_secd_nm TEXT,                -- 주택구분 (APT, 신혼희망타운 …)
    total_units INTEGER,               -- 공급규모(세대)
    notice_date TEXT,                  -- 모집공고일
    rcept_bgn TEXT, rcept_end TEXT,    -- 청약 접수 시작/종료
    winner_date TEXT,                  -- 당첨자 발표일
    url TEXT, raw_json TEXT, first_seen TEXT, last_seen TEXT,
    PRIMARY KEY (source, pblanc_no)
);
CREATE TABLE IF NOT EXISTS applyhome_models (
    source TEXT NOT NULL, pblanc_no TEXT NOT NULL,
    model_key TEXT NOT NULL,           -- 주택형 구분값
    house_ty TEXT,                     -- 주택형 (예: 084.9543A)
    top_amount INTEGER,                -- 분양 최고가 (만원)
    raw_json TEXT, last_seen TEXT,
    PRIMARY KEY (source, pblanc_no, model_key)
);
"""


def parse_odcloud(text: str) -> tuple[list[dict], int]:
    """odcloud 형식 JSON → (data 목록, matchCount)."""
    body = (text or "").lstrip("﻿ \t\r\n")
    try:
        data = json.loads(body)
    except json.JSONDecodeError:
        up = body.upper()
        if "SERVICE_KEY" in up or "UNAUTHORIZED" in up or "인증" in body:
            raise ApiError("AUTH", f"인증키 오류: {body[:150]}", fatal=True)
        raise ApiError("JSON", f"JSON이 아닌 응답: {body[:150]}", retriable=True)
    if not isinstance(data, dict) or "data" not in data:
        code = clean(data.get("code")) if isinstance(data, dict) else ""
        msg = clean(data.get("msg") or data.get("message")) if isinstance(data, dict) else body[:150]
        raise ApiError(code or "ODCLOUD", msg or "알 수 없는 오류", fatal=True)
    rows = [r for r in (data.get("data") or []) if isinstance(r, dict)]
    match = to_int(data.get("matchCount"))
    if match is None:
        match = to_int(data.get("totalCount")) or len(rows)
    return rows, match


def iso_date(v) -> str:
    """'20260813' 과 '2026-08-13' 을 모두 '2026-08-13' 으로."""
    s = clean(v)
    if len(s) == 8 and s.isdigit():
        return f"{s[:4]}-{s[4:6]}-{s[6:]}"
    return s[:10]


def first(row: dict, *names: str) -> str:
    for n in names:
        if clean(row.get(n)):
            return clean(row.get(n))
    return ""


def notice_from_row(source: str, r: dict) -> dict | None:
    no = clean(r.get("PBLANC_NO"))
    if not no:
        return None
    return {
        "source": source, "pblanc_no": no,
        "house_manage_no": clean(r.get("HOUSE_MANAGE_NO")),
        "house_nm": clean(r.get("HOUSE_NM")),
        "region": clean(r.get("SUBSCRPT_AREA_CODE_NM")),
        "addr": clean(r.get("HSSPLY_ADRES")),
        "house_secd_nm": clean(r.get("HOUSE_SECD_NM")),
        "total_units": to_int(r.get("TOT_SUPLY_HSHLDCO")),
        "notice_date": iso_date(r.get("RCRIT_PBLANC_DE")),
        # 접수일 필드 이름이 기능마다 다르다: APT는 RCEPT_*, 무순위는 SUBSCRPT_RCEPT_*, 드물게 GNRL_RCEPT_*
        "rcept_bgn": iso_date(first(r, "RCEPT_BGNDE", "SUBSCRPT_RCEPT_BGNDE", "GNRL_RCEPT_BGNDE")),
        "rcept_end": iso_date(first(r, "RCEPT_ENDDE", "SUBSCRPT_RCEPT_ENDDE", "GNRL_RCEPT_ENDDE")),
        "winner_date": iso_date(r.get("PRZWNER_PRESNATN_DE")),
        "url": clean(r.get("PBLANC_URL")),
        "raw_json": json.dumps(r, ensure_ascii=False, sort_keys=True),
    }


def region_ok(region: str, wanted: list[str]) -> bool:
    return not wanted or "전국" in wanted or any(w and w in region for w in wanted)


def collect(cfg: dict, conn: sqlite3.Connection, http: Http | None = None) -> int:
    conn.executescript(SCHEMA)
    key = normalize_service_key(cfg.get("data_go_kr_service_key", ""))
    ah = cfg["applyhome"]
    http = http or Http(cfg["request_interval_sec"], cfg["max_retries"], cfg["timeout_sec"])
    seen = now_iso()
    count = 0
    for source, meta in SOURCES.items():
        notices: list[dict] = []
        try:
            got = 0
            for page in range(1, int(ah.get("max_pages", 2)) + 1):
                rows, match = http.get(f"{BASE}/{meta['detail']}",
                                       {"page": page, "perPage": int(ah.get("per_page", 200)), "serviceKey": key},
                                       parse_odcloud)
                got += len(rows)
                notices.extend(n for n in (notice_from_row(source, r) for r in rows) if n)
                if not rows or got >= match:
                    break
        except ApiError as e:
            log(f"청약 {meta['label']} 실패: {e}")
            continue
        notices = [n for n in notices if region_ok(n["region"], ah.get("regions") or [])]
        cols = ["source", "pblanc_no", "house_manage_no", "house_nm", "region", "addr", "house_secd_nm",
                "total_units", "notice_date", "rcept_bgn", "rcept_end", "winner_date", "url", "raw_json"]
        for n in notices:
            new = conn.execute("SELECT 1 FROM applyhome_notices WHERE source=? AND pblanc_no=?",
                               (source, n["pblanc_no"])).fetchone() is None
            conn.execute(
                f"INSERT INTO applyhome_notices ({','.join(cols)},first_seen,last_seen) "
                f"VALUES ({','.join('?' * len(cols))},?,?) ON CONFLICT(source,pblanc_no) DO UPDATE SET "
                + ",".join(f"{c}=excluded.{c}" for c in cols[2:]) + ",last_seen=excluded.last_seen",
                [n[c] for c in cols] + [seen, seen])
            count += 1
            if new and ah.get("fetch_models", True):
                _fetch_models(conn, http, key, source, meta["mdl"], n["pblanc_no"], seen)
        conn.commit()
    return count


def _fetch_models(conn, http: Http, key: str, source: str, op: str, pblanc_no: str, seen: str) -> None:
    """새 공고만 주택형별 분양가를 따로 받는다 (공고 1건당 호출 1회)."""
    try:
        rows, _ = http.get(f"{BASE}/{op}", {"page": 1, "perPage": 100, "serviceKey": key,
                                            "cond[PBLANC_NO::EQ]": pblanc_no}, parse_odcloud)
    except ApiError as e:
        log(f"  주택형 정보 실패 {pblanc_no}: {e}")
        return
    for i, r in enumerate(rows):
        model_key = first(r, "MODEL_NO", "HOUSE_TY") or str(i)
        conn.execute(
            "INSERT INTO applyhome_models (source,pblanc_no,model_key,house_ty,top_amount,raw_json,last_seen) "
            "VALUES (?,?,?,?,?,?,?) ON CONFLICT(source,pblanc_no,model_key) DO UPDATE SET "
            "house_ty=excluded.house_ty, top_amount=excluded.top_amount, raw_json=excluded.raw_json, "
            "last_seen=excluded.last_seen",
            (source, pblanc_no, model_key, clean(r.get("HOUSE_TY")), to_int(r.get("LTTOT_TOP_AMOUNT")),
             json.dumps(r, ensure_ascii=False, sort_keys=True), seen))


if __name__ == "__main__":
    setup_console()
    _cfg = load_config()
    _conn = connect()
    print(f"청약 분양정보 {collect(_cfg, _conn)}건 반영")
    sys.exit(0)
