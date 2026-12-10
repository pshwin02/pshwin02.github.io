# -*- coding: utf-8 -*-
"""(선택) 한국부동산원 R-ONE 부동산통계 Open API → data.db 의 rone_data / rone_tables

인증키는 공공데이터포털 키와 **별개**입니다. R-ONE 사이트에서 따로 받습니다:
  https://www.reb.or.kr/r-one/portal/openapi/openApiActKeyPage.do
config.json 의 "rone": {"enabled": true, "api_key": "..."} 로 켭니다.

주소 (공용 3개, 통계표는 STATBL_ID로 고름):
  https://www.reb.or.kr/r-one/openapi/SttsApiTbl.do       통계표 목록 (STATBL_ID 없이 부르면 전체)
  https://www.reb.or.kr/r-one/openapi/SttsApiTblItm.do    통계표의 그룹/분류(지역)/항목 코드
  https://www.reb.or.kr/r-one/openapi/SttsApiTblData.do   실제 수치
공통 변수: KEY, Type(xml 기본/json), pIndex, pSize(최대 1000)
수치 변수: STATBL_ID(필수), DTACYCLE_CD(필수: YY/HY/QY/MM/WK), START_WRTTIME, END_WRTTIME, CLS_ID, ITM_ID, GRP_ID
시점 형식: YY=2024, MM=202401, WK=202401(연도+주차), QY/HY=20240X

사용:
  python rone.py --search 매매가격지수      통계표 찾기 (ID 확인용)
  python rone.py --items A_2024_00178       그 통계표의 지역·항목 코드 보기
  python rone.py                            config.json 의 tables 수집
"""
from __future__ import annotations

import argparse
import datetime as dt
import sqlite3
import sys
import xml.etree.ElementTree as ET

from common import ApiError, Http, clean, connect, load_config, log, now_iso, setup_console, to_float, to_int

BASE = "https://www.reb.or.kr/r-one/openapi"
ERRORS = {
    "ERROR-300": "필수 값 누락", "ERROR-290": "인증키가 유효하지 않음 (R-ONE에서 받은 키인지 확인)",
    "ERROR-336": "1회 최대 1,000건 초과", "ERROR-337": "일별 트래픽 제한 초과 (내일 다시)",
    "ERROR-333": "요청위치(pIndex) 형식 오류", "ERROR-310": "서비스를 찾을 수 없음",
    "ERROR-500": "서버 오류", "ERROR-600": "DB 연결 오류", "ERROR-601": "SQL 오류",
}

SCHEMA = """
CREATE TABLE IF NOT EXISTS rone_data (
    statbl_id TEXT NOT NULL, dtacycle_cd TEXT NOT NULL,
    wrttime TEXT NOT NULL,             -- 시점 (WRTTIME_IDTFR_ID)
    grp_id TEXT NOT NULL DEFAULT '', cls_id TEXT NOT NULL DEFAULT '', itm_id TEXT NOT NULL DEFAULT '',
    cls_nm TEXT, cls_fullnm TEXT,      -- 분류(대개 지역)
    itm_nm TEXT,                       -- 항목
    dta_val REAL,                      -- 값
    ui_nm TEXT,                        -- 단위
    wrttime_desc TEXT, last_seen TEXT,
    PRIMARY KEY (statbl_id, dtacycle_cd, wrttime, grp_id, cls_id, itm_id)
);
CREATE TABLE IF NOT EXISTS rone_tables (
    statbl_id TEXT PRIMARY KEY, statbl_nm TEXT, dtacycle_cd TEXT, dtacycle_nm TEXT,
    data_start_yy TEXT, data_end_yy TEXT, last_seen TEXT
);
"""


def parse_rone(text: str) -> tuple[list[dict], int]:
    """R-ONE XML → (row 목록, list_total_count).

    정상: <SttsApiTblData><head><list_total_count>..</list_total_count><RESULT><CODE>INFO-000</CODE>…</RESULT></head><row>…</row></…>
    오류: 루트가 바로 <RESULT><CODE>ERROR-300</CODE><MESSAGE>…</MESSAGE></RESULT>
    """
    body = (text or "").lstrip("﻿ \t\r\n")
    try:
        root = ET.fromstring(body)
    except ET.ParseError as e:
        raise ApiError("XML", f"XML 해석 실패: {e}; 앞부분: {body[:150]}", retriable=True)
    result = root if root.tag == "RESULT" else root.find("head/RESULT")
    code = clean(result.findtext("CODE")) if result is not None else ""
    msg = clean(result.findtext("MESSAGE")) if result is not None else ""
    if not code:
        raise ApiError("FORMAT", f"알 수 없는 응답: {body[:150]}", retriable=True)
    if code == "INFO-200":  # 해당 자료 없음
        return [], 0
    if code != "INFO-000":
        raise ApiError(code, ERRORS.get(code, msg or "오류"),
                       retriable=code in ("ERROR-500", "ERROR-600", "ERROR-601"),
                       fatal=code in ("ERROR-290", "ERROR-337"))
    rows = [{c.tag: clean(c.text) for c in r} for r in root.findall("row")]
    total = to_int(root.findtext("head/list_total_count"))
    return rows, (total if total is not None else len(rows))


def call_pages(http: Http, key: str, endpoint: str, params: dict, page_size: int = 1000) -> list[dict]:
    rows: list[dict] = []
    for page in range(1, 501):
        q = {"KEY": key, "pIndex": page, "pSize": page_size}
        q.update({k: v for k, v in params.items() if v not in (None, "")})
        batch, total = http.get(f"{BASE}/{endpoint}", q, parse_rone)
        rows.extend(batch)
        if not batch or len(rows) >= total:
            break
    return rows


def start_time(cycle: str, years_back: int, today: dt.date | None = None) -> str:
    y = (today or dt.date.today()).year - int(years_back)
    return {"YY": f"{y}", "MM": f"{y}01", "WK": f"{y}01", "QY": f"{y}01", "HY": f"{y}01"}.get(cycle, f"{y}")


def store_data(conn: sqlite3.Connection, rows: list[dict], seen: str) -> int:
    n = 0
    for r in rows:
        if not clean(r.get("STATBL_ID")) or not clean(r.get("WRTTIME_IDTFR_ID")):
            continue
        conn.execute(
            "INSERT INTO rone_data (statbl_id,dtacycle_cd,wrttime,grp_id,cls_id,itm_id,cls_nm,cls_fullnm,itm_nm,"
            "dta_val,ui_nm,wrttime_desc,last_seen) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?) "
            "ON CONFLICT(statbl_id,dtacycle_cd,wrttime,grp_id,cls_id,itm_id) DO UPDATE SET "
            "cls_nm=excluded.cls_nm, cls_fullnm=excluded.cls_fullnm, itm_nm=excluded.itm_nm, "
            "dta_val=excluded.dta_val, ui_nm=excluded.ui_nm, wrttime_desc=excluded.wrttime_desc, "
            "last_seen=excluded.last_seen",
            (clean(r.get("STATBL_ID")), clean(r.get("DTACYCLE_CD")), clean(r.get("WRTTIME_IDTFR_ID")),
             clean(r.get("GRP_ID")), clean(r.get("CLS_ID")), clean(r.get("ITM_ID")),
             clean(r.get("CLS_NM")), clean(r.get("CLS_FULLNM")), clean(r.get("ITM_NM")),
             to_float(r.get("DTA_VAL")), clean(r.get("UI_NM")), clean(r.get("WRTTIME_DESC")), seen))
        n += 1
    return n


def collect(cfg: dict, conn: sqlite3.Connection, http: Http | None = None, today: dt.date | None = None) -> int:
    conn.executescript(SCHEMA)
    rc = cfg["rone"]
    key = clean(rc.get("api_key"))
    if not key:
        raise ApiError("NO-KEY", "config.json 의 rone.api_key 가 비어 있습니다", fatal=True)
    http = http or Http(max(0.5, cfg["request_interval_sec"]), cfg["max_retries"], cfg["timeout_sec"])
    seen = now_iso()
    total = 0
    for t in rc.get("tables") or []:
        sid, cycle = clean(t.get("statbl_id")), clean(t.get("dtacycle_cd")).upper()
        if not sid or not cycle:
            continue
        params = {"STATBL_ID": sid, "DTACYCLE_CD": cycle,
                  "START_WRTTIME": t.get("start") or start_time(cycle, rc.get("years_back", 3), today),
                  "CLS_ID": t.get("cls_id"), "ITM_ID": t.get("itm_id")}
        try:
            rows = call_pages(http, key, "SttsApiTblData.do", params)
        except ApiError as e:
            log(f"R-ONE {sid} 실패: {e}")
            if e.fatal:
                break
            continue
        n = store_data(conn, rows, seen)
        conn.commit()
        log(f"R-ONE {sid} ({cycle}): {n}건")
        total += n
    return total


def search_tables(cfg: dict, conn: sqlite3.Connection, keyword: str, http: Http | None = None) -> list[dict]:
    """전체 통계표 목록을 받아 DB에 넣어 두고(하루 한 번이면 충분) 이름으로 찾는다."""
    conn.executescript(SCHEMA)
    http = http or Http(0.5, cfg["max_retries"], cfg["timeout_sec"])
    rows = call_pages(http, clean(cfg["rone"].get("api_key")), "SttsApiTbl.do", {})
    seen = now_iso()
    for r in rows:
        conn.execute("INSERT OR REPLACE INTO rone_tables VALUES (?,?,?,?,?,?,?)",
                     (clean(r.get("STATBL_ID")), clean(r.get("STATBL_NM")), clean(r.get("DTACYCLE_CD")),
                      clean(r.get("DTACYCLE_NM")), clean(r.get("DATA_START_YY")), clean(r.get("DATA_END_YY")), seen))
    conn.commit()
    words = keyword.split()
    return [r for r in rows if all(w in clean(r.get("STATBL_NM")) for w in words)]


def main(argv=None) -> int:
    setup_console()
    ap = argparse.ArgumentParser(description="R-ONE 부동산통계 수집")
    ap.add_argument("--search", help="통계표 이름 검색 (예: '매매가격지수')")
    ap.add_argument("--items", help="통계표ID의 지역·항목 코드 보기")
    ap.add_argument("--config", default=None)
    ap.add_argument("--db", default=None)
    args = ap.parse_args(argv)
    cfg = load_config(args.config)
    conn = connect(args.db)
    try:
        if args.search:
            for r in search_tables(cfg, conn, args.search):
                print(f"{r.get('STATBL_ID'):<20} {r.get('DTACYCLE_CD'):<3} {r.get('STATBL_NM')}")
        elif args.items:
            http = Http(0.5, cfg["max_retries"], cfg["timeout_sec"])
            for r in call_pages(http, clean(cfg["rone"].get("api_key")), "SttsApiTblItm.do", {"STATBL_ID": args.items}):
                print(f"{r.get('ITM_TAG'):<4} {r.get('ITM_ID'):<10} {r.get('ITM_FULLNM') or r.get('ITM_NM')}")
        else:
            print(f"R-ONE {collect(cfg, conn)}건 반영")
    except ApiError as e:
        print(f"실패: {e}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
