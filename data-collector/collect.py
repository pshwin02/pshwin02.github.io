# -*- coding: utf-8 -*-
"""국토교통부 실거래가 수집기 → SQLite(data.db)

실행:  python collect.py            (매일 실행용: 새 달 + 최근 2개월만 다시 받음)
       python collect.py --deep     (주 1회 권장: 최근 12개월을 다시 받아 뒤늦은 해제·정정 반영)
       python collect.py --full     (전부 다시 받기)
       python collect.py --check    (키가 되는지 한 번만 불러보고 끝)

수집 대상(공공데이터포털 apis.data.go.kr/1613000):
  apt_trade  아파트 매매 상세      RTMSDataSvcAptTradeDev/getRTMSDataSvcAptTradeDev
  apt_rent   아파트 전월세         RTMSDataSvcAptRent/getRTMSDataSvcAptRent
  rh_trade   연립다세대 매매       RTMSDataSvcRHTrade/getRTMSDataSvcRHTrade
  rh_rent    연립다세대 전월세     RTMSDataSvcRHRent/getRTMSDataSvcRHRent
  offi_trade 오피스텔 매매         RTMSDataSvcOffiTrade/getRTMSDataSvcOffiTrade
  offi_rent  오피스텔 전월세       RTMSDataSvcOffiRent/getRTMSDataSvcOffiRent
요청 변수: serviceKey, LAWD_CD(법정동코드 앞 5자리), DEAL_YMD(YYYYMM), pageNo, numOfRows
"""
from __future__ import annotations

import argparse
import hashlib
import json
import sqlite3
import sys
import xml.etree.ElementTree as ET

from common import (ApiError, Http, clean, connect, load_config, log, month_list,
                    normalize_service_key, now_iso, region_name, setup_console, to_float, to_int)

API_BASE = "https://apis.data.go.kr/1613000"

# kind: trade(매매) / rent(전월세),  ptype: 부동산 종류,  name_field: 단지명이 들어 있는 태그
DATASETS = {
    "apt_trade": {"svc": "RTMSDataSvcAptTradeDev", "kind": "trade", "ptype": "apt", "name_field": "aptNm", "label": "아파트 매매"},
    "apt_rent": {"svc": "RTMSDataSvcAptRent", "kind": "rent", "ptype": "apt", "name_field": "aptNm", "label": "아파트 전월세"},
    "rh_trade": {"svc": "RTMSDataSvcRHTrade", "kind": "trade", "ptype": "rh", "name_field": "mhouseNm", "label": "연립다세대 매매"},
    "rh_rent": {"svc": "RTMSDataSvcRHRent", "kind": "rent", "ptype": "rh", "name_field": "mhouseNm", "label": "연립다세대 전월세"},
    "offi_trade": {"svc": "RTMSDataSvcOffiTrade", "kind": "trade", "ptype": "offi", "name_field": "offiNm", "label": "오피스텔 매매"},
    "offi_rent": {"svc": "RTMSDataSvcOffiRent", "kind": "rent", "ptype": "offi", "name_field": "offiNm", "label": "오피스텔 전월세"},
}

# 공공데이터포털 공통 오류코드 (returnReasonCode / resultCode)
RETRIABLE_CODES = {"01", "02", "04", "05", "1", "2", "4", "5", "99"}
FATAL_CODES = {
    "12": "해당 오픈API 서비스가 없거나 폐기됨 (주소가 바뀌었는지 확인)",
    "20": "서비스 접근 거부 (활용신청이 안 된 API)",
    "22": "일일 호출 한도 초과 (내일 다시 실행하면 이어서 받습니다)",
    "30": "등록되지 않은 서비스키 (방금 신청했다면 1~2시간 뒤 다시, 또는 이 API를 활용신청했는지 확인)",
    "31": "기한이 만료된 서비스키 (공공데이터포털에서 연장)",
    "32": "등록되지 않은 IP",
}

SCHEMA = """
CREATE TABLE IF NOT EXISTS trades (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    row_key TEXT NOT NULL UNIQUE,      -- 중복 방지 키 (거래 내용 해시 + 같은 내용 n번째)
    dataset TEXT NOT NULL,             -- apt_trade / rh_trade / offi_trade
    property_type TEXT NOT NULL,       -- apt / rh / offi
    lawd_cd TEXT NOT NULL,             -- 요청한 시군구 코드 5자리
    deal_ym TEXT NOT NULL,             -- 요청한 계약년월 YYYYMM
    sgg_cd TEXT, umd_nm TEXT, jibun TEXT,
    name TEXT,                         -- 단지명 (aptNm / mhouseNm / offiNm)
    house_type TEXT,                   -- 연립/다세대 구분
    excl_area REAL,                    -- 전용면적 ㎡
    land_area REAL,                    -- 대지권면적 ㎡ (연립다세대)
    deal_date TEXT,                    -- 계약일 YYYY-MM-DD
    deal_amount INTEGER,               -- 거래금액 (만원)
    floor INTEGER, build_year INTEGER,
    apt_dong TEXT, apt_seq TEXT,
    dealing_gbn TEXT,                  -- 중개거래 / 직거래
    agent_sgg TEXT,                    -- 중개사 소재지
    rgst_date TEXT,                    -- 등기일자
    seller_gbn TEXT, buyer_gbn TEXT, land_leasehold TEXT, road_nm TEXT,
    cancel_type TEXT,                  -- 해제여부 원문 (cdealType, 해제면 'O')
    cancel_date TEXT,                  -- 해제사유발생일 원문 (cdealDay)
    is_cancelled INTEGER NOT NULL DEFAULT 0,
    is_stale INTEGER NOT NULL DEFAULT 0,  -- 다시 받았더니 API에서 사라진 행 (정정·삭제)
    raw_json TEXT,
    first_seen TEXT, last_seen TEXT, cancel_first_seen TEXT
);
CREATE INDEX IF NOT EXISTS idx_trades_complex ON trades(property_type, lawd_cd, umd_nm, name);
CREATE INDEX IF NOT EXISTS idx_trades_date ON trades(deal_date);
CREATE INDEX IF NOT EXISTS idx_trades_month ON trades(dataset, lawd_cd, deal_ym);

CREATE TABLE IF NOT EXISTS rents (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    row_key TEXT NOT NULL UNIQUE,
    dataset TEXT NOT NULL, property_type TEXT NOT NULL,
    lawd_cd TEXT NOT NULL, deal_ym TEXT NOT NULL,
    sgg_cd TEXT, umd_nm TEXT, jibun TEXT, name TEXT, house_type TEXT,
    excl_area REAL,
    deal_date TEXT,
    deposit INTEGER,                   -- 보증금 (만원)
    monthly_rent INTEGER,              -- 월세 (만원), 0이면 전세
    rent_type TEXT,                    -- 전세 / 월세
    floor INTEGER, build_year INTEGER,
    contract_term TEXT, contract_type TEXT,   -- 계약기간, 신규/갱신
    use_rr_right TEXT,                 -- 갱신요구권 사용
    pre_deposit INTEGER, pre_monthly_rent INTEGER,
    apt_seq TEXT, road_nm TEXT,
    is_stale INTEGER NOT NULL DEFAULT 0,
    raw_json TEXT, first_seen TEXT, last_seen TEXT
);
CREATE INDEX IF NOT EXISTS idx_rents_complex ON rents(property_type, lawd_cd, umd_nm, name);
CREATE INDEX IF NOT EXISTS idx_rents_date ON rents(deal_date);
CREATE INDEX IF NOT EXISTS idx_rents_month ON rents(dataset, lawd_cd, deal_ym);

CREATE TABLE IF NOT EXISTS fetch_log (
    dataset TEXT NOT NULL, lawd_cd TEXT NOT NULL, deal_ym TEXT NOT NULL,
    fetched_at TEXT, total_count INTEGER, row_count INTEGER, status TEXT, message TEXT,
    PRIMARY KEY (dataset, lawd_cd, deal_ym)
);
CREATE TABLE IF NOT EXISTS runs (
    id INTEGER PRIMARY KEY AUTOINCREMENT, started_at TEXT, finished_at TEXT,
    mode TEXT, calls INTEGER, rows_new INTEGER, rows_updated INTEGER, new_cancels INTEGER, note TEXT
);
"""


def init_db(conn: sqlite3.Connection) -> None:
    conn.executescript(SCHEMA)
    conn.commit()


# ---------------------------------------------------------------- 응답 해석

def parse_response(text: str) -> tuple[list[dict], int]:
    """XML 또는 JSON 응답을 (item 목록, totalCount)로 바꾼다. 오류면 ApiError."""
    body = (text or "").lstrip("﻿ \t\r\n")
    if not body:
        raise ApiError("EMPTY", "빈 응답", retriable=True)
    if body[0] in "{[":
        return _parse_json(body)
    if body[0] != "<":
        # 게이트웨이가 글자만 돌려주는 경우: SERVICE_KEY_IS_NOT_REGISTERED_ERROR 등
        up = body.upper()
        if "SERVICE_KEY_IS_NOT_REGISTERED" in up or "SERVICE KEY IS NOT REGISTERED" in up:
            raise ApiError("30", FATAL_CODES["30"], fatal=True)
        if "LIMITED_NUMBER_OF_SERVICE_REQUESTS" in up:
            raise ApiError("22", FATAL_CODES["22"], fatal=True)
        raise ApiError("FORMAT", f"알 수 없는 응답: {body[:200]}", retriable=True)
    try:
        root = ET.fromstring(body)
    except ET.ParseError as e:
        raise ApiError("XML", f"XML 해석 실패: {e}; 앞부분: {body[:200]}", retriable=True)

    if root.tag == "OpenAPI_ServiceResponse":  # 게이트웨이 단계 오류
        code = clean(root.findtext(".//returnReasonCode"))
        auth = clean(root.findtext(".//returnAuthMsg"))
        msg = clean(root.findtext(".//errMsg"))
        _raise_for_code(code, f"{msg} {auth}".strip())
        raise ApiError(code or "GATEWAY", f"{msg} {auth}".strip(), retriable=True)

    code = clean(root.findtext("./header/resultCode"))
    msg = clean(root.findtext("./header/resultMsg"))
    if code.strip("0") != "":  # 정상은 '000' (예전 서비스는 '00')
        if code.lstrip("0") == "3":  # NODATA_ERROR: 그 달 거래 없음
            return [], 0
        _raise_for_code(code, msg)
        raise ApiError(code or "UNKNOWN", msg or "알 수 없는 오류", retriable=True)
    items = []
    for it in root.iterfind("./body/items/item"):
        items.append({child.tag: clean(child.text) for child in it})
    total = to_int(root.findtext("./body/totalCount"))
    return items, (total if total is not None else len(items))


def _parse_json(body: str) -> tuple[list[dict], int]:
    try:
        data = json.loads(body)
    except json.JSONDecodeError as e:
        raise ApiError("JSON", f"JSON 해석 실패: {e}", retriable=True)
    resp = data.get("response", data) if isinstance(data, dict) else {}
    header = resp.get("header") or {}
    code = clean(header.get("resultCode"))
    if code.strip("0") != "":
        if code.lstrip("0") == "3":
            return [], 0
        _raise_for_code(code, clean(header.get("resultMsg")))
        raise ApiError(code, clean(header.get("resultMsg")), retriable=True)
    b = resp.get("body") or {}
    items = b.get("items") or {}
    if isinstance(items, dict):
        items = items.get("item") or []
    if isinstance(items, dict):  # 1건이면 목록이 아니라 객체로 온다
        items = [items]
    if not isinstance(items, list):
        items = []
    rows = [{k: clean(v) for k, v in it.items()} for it in items if isinstance(it, dict)]
    total = to_int(b.get("totalCount"))
    return rows, (total if total is not None else len(rows))


def _raise_for_code(code: str, msg: str) -> None:
    c = code.lstrip("0") or "0"
    if code in FATAL_CODES or c in FATAL_CODES:
        raise ApiError(code, f"{FATAL_CODES.get(code) or FATAL_CODES.get(c)} / {msg}", fatal=True)
    if code in RETRIABLE_CODES:
        raise ApiError(code, msg or "일시 오류", retriable=True)
    if c != "0":
        raise ApiError(code, msg or "오류", fatal=False)


# ---------------------------------------------------------------- 행 변환

def _date(item: dict) -> str | None:
    y, m, d = to_int(item.get("dealYear")), to_int(item.get("dealMonth")), to_int(item.get("dealDay"))
    if not (y and m and d):
        return None
    return f"{y:04d}-{m:02d}-{d:02d}"


def _key_base(dataset: str, lawd_cd: str, item: dict, fields: list[str]) -> str:
    """거래를 구별하는 값들로 만든 해시. 나중에 채워지는 값(해제·등기·동)은 넣지 않는다."""
    parts = [dataset, lawd_cd] + [clean(item.get(f)).replace(",", "") for f in fields]
    return hashlib.sha1("|".join(parts).encode("utf-8")).hexdigest()


def normalize_items(dataset: str, lawd_cd: str, deal_ym: str, items: list[dict]) -> list[dict]:
    """API item들을 DB 행(dict)으로 바꾸고 중복 방지 키(row_key)를 붙인다."""
    meta = DATASETS[dataset]
    nf = meta["name_field"]
    if meta["kind"] == "trade":
        key_fields = ["umdNm", "jibun", nf, "excluUseAr", "dealYear", "dealMonth", "dealDay", "dealAmount", "floor"]
    else:
        key_fields = ["umdNm", "jibun", nf, "excluUseAr", "dealYear", "dealMonth", "dealDay",
                      "deposit", "monthlyRent", "floor", "contractType"]
    rows = []
    for it in items:
        base = _key_base(dataset, lawd_cd, it, key_fields)
        common = {
            "dataset": dataset, "property_type": meta["ptype"], "lawd_cd": lawd_cd, "deal_ym": deal_ym,
            "sgg_cd": clean(it.get("sggCd")) or lawd_cd, "umd_nm": clean(it.get("umdNm")),
            "jibun": clean(it.get("jibun")), "name": clean(it.get(nf)),
            "house_type": clean(it.get("houseType")),
            "excl_area": to_float(it.get("excluUseAr")), "deal_date": _date(it),
            "floor": to_int(it.get("floor")), "build_year": to_int(it.get("buildYear")),
            "apt_seq": clean(it.get("aptSeq")), "road_nm": clean(it.get("roadNm")),
            "raw_json": json.dumps(it, ensure_ascii=False, sort_keys=True),
            "_base": base,
        }
        if meta["kind"] == "trade":
            ctype = clean(it.get("cdealType"))
            common.update({
                "land_area": to_float(it.get("landAr")),
                "deal_amount": to_int(it.get("dealAmount")),
                "apt_dong": clean(it.get("aptDong")),
                "dealing_gbn": clean(it.get("dealingGbn")),
                "agent_sgg": clean(it.get("estateAgentSggNm")),
                "rgst_date": clean(it.get("rgstDate")),
                "seller_gbn": clean(it.get("slerGbn")), "buyer_gbn": clean(it.get("buyerGbn")),
                "land_leasehold": clean(it.get("landLeaseholdGbn")),
                "cancel_type": ctype, "cancel_date": clean(it.get("cdealDay")),
                "is_cancelled": 1 if (ctype or clean(it.get("cdealDay"))) else 0,
            })
        else:
            monthly = to_int(it.get("monthlyRent")) or 0
            common.update({
                "deposit": to_int(it.get("deposit")), "monthly_rent": monthly,
                "rent_type": "전세" if monthly == 0 else "월세",
                "contract_term": clean(it.get("contractTerm")), "contract_type": clean(it.get("contractType")),
                "use_rr_right": clean(it.get("useRRRight")),
                "pre_deposit": to_int(it.get("preDeposit")), "pre_monthly_rent": to_int(it.get("preMonthlyRent")),
            })
        rows.append(common)

    # 내용이 완전히 같은 거래(같은 날 같은 층 같은 값)가 실제로 여러 건일 수 있다 → n번째 번호를 붙인다.
    # 해제된 건이 항상 앞 번호를 받도록 정렬해서, 해제 후 재신고가 들어와도 키가 흔들리지 않게 한다.
    groups: dict[str, list[dict]] = {}
    for r in rows:
        groups.setdefault(r["_base"], []).append(r)
    for base, grp in groups.items():
        grp.sort(key=lambda r: (0 if r.get("is_cancelled") else 1, r.get("cancel_date") or "",
                                r.get("rgst_date") or "", r["raw_json"]))
        for n, r in enumerate(grp):
            r["row_key"] = f"{base}-{n}"
    for r in rows:
        del r["_base"]
    return rows


TRADE_COLS = ["row_key", "dataset", "property_type", "lawd_cd", "deal_ym", "sgg_cd", "umd_nm", "jibun", "name",
              "house_type", "excl_area", "land_area", "deal_date", "deal_amount", "floor", "build_year", "apt_dong",
              "apt_seq", "dealing_gbn", "agent_sgg", "rgst_date", "seller_gbn", "buyer_gbn", "land_leasehold",
              "road_nm", "cancel_type", "cancel_date", "is_cancelled", "raw_json"]
RENT_COLS = ["row_key", "dataset", "property_type", "lawd_cd", "deal_ym", "sgg_cd", "umd_nm", "jibun", "name",
             "house_type", "excl_area", "deal_date", "deposit", "monthly_rent", "rent_type", "floor", "build_year",
             "contract_term", "contract_type", "use_rr_right", "pre_deposit", "pre_monthly_rent", "apt_seq",
             "road_nm", "raw_json"]


def upsert_rows(conn: sqlite3.Connection, kind: str, rows: list[dict], seen_at: str) -> dict:
    """행을 넣거나(신규) 고친다(기존). 통계를 돌려준다."""
    table, cols = ("trades", TRADE_COLS) if kind == "trade" else ("rents", RENT_COLS)
    stats = {"new": 0, "updated": 0, "new_cancels": 0}
    for r in rows:
        old = conn.execute(f"SELECT * FROM {table} WHERE row_key=?", (r["row_key"],)).fetchone()
        if old is None:
            names = cols + ["first_seen", "last_seen", "is_stale"]
            vals = [r.get(c) for c in cols] + [seen_at, seen_at, 0]
            if kind == "trade":
                names.append("cancel_first_seen")
                vals.append(seen_at if r.get("is_cancelled") else None)
            conn.execute(f"INSERT INTO {table} ({','.join(names)}) VALUES ({','.join('?' * len(names))})", vals)
            stats["new"] += 1
            if kind == "trade" and r.get("is_cancelled"):
                stats["new_cancels"] += 1
        else:
            sets = [f"{c}=?" for c in cols if c != "row_key"] + ["last_seen=?", "is_stale=0"]
            vals = [r.get(c) for c in cols if c != "row_key"] + [seen_at]
            if kind == "trade" and r.get("is_cancelled") and not old["is_cancelled"]:
                sets.append("cancel_first_seen=?")
                vals.append(seen_at)
                stats["new_cancels"] += 1
            if old["raw_json"] != r["raw_json"] or old["is_stale"]:
                stats["updated"] += 1
            conn.execute(f"UPDATE {table} SET {','.join(sets)} WHERE row_key=?", vals + [r["row_key"]])
    return stats


# ---------------------------------------------------------------- 수집

def fetch_month(http: Http, service_key: str, dataset: str, lawd_cd: str, deal_ym: str,
                num_of_rows: int = 1000) -> tuple[list[dict], int]:
    """한 지역·한 달치를 페이지 끝까지 받는다."""
    svc = DATASETS[dataset]["svc"]
    url = f"{API_BASE}/{svc}/get{svc}"
    items: list[dict] = []
    total = 0
    for page in range(1, 201):
        params = {"serviceKey": service_key, "LAWD_CD": lawd_cd, "DEAL_YMD": deal_ym,
                  "pageNo": page, "numOfRows": num_of_rows}
        batch, total = http.get(url, params, parse_response)
        items.extend(batch)
        if not batch or len(items) >= total:
            break
    return items, total


def months_to_fetch(conn, dataset: str, lawd_cd: str, months: list[str], refresh_n: int, full: bool) -> list[str]:
    """받아야 할 달: 아직 성공 기록이 없는 달 + 최근 refresh_n개월(늦은 신고·해제 반영)."""
    done = {r["deal_ym"] for r in conn.execute(
        "SELECT deal_ym FROM fetch_log WHERE dataset=? AND lawd_cd=? AND status='ok'", (dataset, lawd_cd))}
    recent = set(months[:max(0, refresh_n)])
    return [ym for ym in months if full or ym in recent or ym not in done]


def collect(cfg: dict, conn: sqlite3.Connection, http: Http | None = None, mode: str = "daily",
            today=None) -> dict:
    init_db(conn)
    key = normalize_service_key(cfg.get("data_go_kr_service_key", ""))
    if not key:
        raise SystemExit("config.json에 data_go_kr_service_key가 비어 있습니다. README.md의 '1. 키 받기'를 보세요.")
    http = http or Http(cfg["request_interval_sec"], cfg["max_retries"], cfg["timeout_sec"])
    months = month_list(cfg["months_back"], today)
    refresh_n = cfg["refresh_recent_months"] if mode == "daily" else cfg["deep_refresh_months"]
    full = mode == "full"
    started = now_iso()
    totals = {"new": 0, "updated": 0, "new_cancels": 0, "stale": 0, "months": 0, "errors": 0}
    cur = conn.execute("INSERT INTO runs (started_at, mode) VALUES (?,?)", (started, mode))
    run_id = cur.lastrowid
    conn.commit()

    for dataset in cfg["datasets"]:
        if dataset not in DATASETS:
            log(f"설정의 datasets에 모르는 이름이 있습니다: {dataset} (건너뜀)")
            continue
        meta = DATASETS[dataset]
        table = "trades" if meta["kind"] == "trade" else "rents"
        calls_start = http.calls
        stop_dataset = False
        for lawd_cd in cfg["lawd_cd"]:
            if stop_dataset:
                break
            todo = months_to_fetch(conn, dataset, lawd_cd, months, refresh_n, full)
            if todo:
                log(f"{meta['label']} · {region_name(cfg, lawd_cd)}: {len(todo)}개월 받기")
            for ym in todo:
                if http.calls - calls_start >= cfg["max_calls_per_dataset_per_run"]:
                    log(f"{meta['label']}: 오늘 호출 한도({cfg['max_calls_per_dataset_per_run']})에 닿아 멈춤. 내일 이어서 받습니다.")
                    stop_dataset = True
                    break
                seen_at = now_iso()
                try:
                    items, total = fetch_month(http, key, dataset, lawd_cd, ym, cfg["num_of_rows"])
                except ApiError as e:
                    totals["errors"] += 1
                    conn.execute(
                        "INSERT INTO fetch_log (dataset,lawd_cd,deal_ym,fetched_at,status,message) VALUES (?,?,?,?,?,?) "
                        "ON CONFLICT(dataset,lawd_cd,deal_ym) DO UPDATE SET fetched_at=excluded.fetched_at, "
                        "status=CASE WHEN fetch_log.status='ok' THEN 'ok' ELSE 'error' END, message=excluded.message",
                        (dataset, lawd_cd, ym, seen_at, "error", str(e)))
                    conn.commit()
                    log(f"  오류 {meta['label']} {lawd_cd} {ym}: {e}")
                    if e.fatal:
                        log(f"  → {meta['label']}은(는) 오늘 더 받지 않습니다.")
                        stop_dataset = True
                        break
                    continue
                rows = normalize_items(dataset, lawd_cd, ym, items)
                st = upsert_rows(conn, meta["kind"], rows, seen_at)
                complete = len(items) >= total
                stale = 0
                if complete:
                    # 이번에 다시 받은 달인데 응답에 없던 예전 행 = 정정·삭제된 거래 → 지우지 않고 표시만
                    keys = {r["row_key"] for r in rows}
                    old_keys = [r["row_key"] for r in conn.execute(
                        f"SELECT row_key FROM {table} WHERE dataset=? AND lawd_cd=? AND deal_ym=? AND is_stale=0",
                        (dataset, lawd_cd, ym))]
                    gone = [k for k in old_keys if k not in keys]
                    for k in gone:
                        conn.execute(f"UPDATE {table} SET is_stale=1 WHERE row_key=?", (k,))
                    stale = len(gone)
                conn.execute(
                    "INSERT INTO fetch_log (dataset,lawd_cd,deal_ym,fetched_at,total_count,row_count,status,message) "
                    "VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(dataset,lawd_cd,deal_ym) DO UPDATE SET "
                    "fetched_at=excluded.fetched_at,total_count=excluded.total_count,row_count=excluded.row_count,"
                    "status=excluded.status,message=excluded.message",
                    (dataset, lawd_cd, ym, seen_at, total, len(items), "ok" if complete else "partial", ""))
                conn.commit()
                totals["months"] += 1
                totals["stale"] += stale
                for k in ("new", "updated", "new_cancels"):
                    totals[k] += st[k]
                if st["new"] or st["updated"] or stale:
                    log(f"  {ym}: {len(items)}건 (새 {st['new']}, 변경 {st['updated']}, 새 해제 {st['new_cancels']}, 사라짐 {stale})")

    conn.execute("UPDATE runs SET finished_at=?, calls=?, rows_new=?, rows_updated=?, new_cancels=?, note=? WHERE id=?",
                 (now_iso(), http.calls, totals["new"], totals["updated"], totals["new_cancels"],
                  f"errors={totals['errors']} stale={totals['stale']}", run_id))
    conn.commit()
    totals["calls"] = http.calls
    return totals


def check_key(cfg: dict) -> int:
    """각 API를 한 번씩만 불러 키·신청 상태를 확인한다."""
    key = normalize_service_key(cfg.get("data_go_kr_service_key", ""))
    if not key:
        print("config.json에 data_go_kr_service_key가 없습니다.")
        return 1
    http = Http(cfg["request_interval_sec"], 1, cfg["timeout_sec"])
    ym = month_list(2)[1]
    bad = 0
    for dataset in cfg["datasets"]:
        label = DATASETS[dataset]["label"]
        try:
            items, total = fetch_month(http, key, dataset, cfg["lawd_cd"][0], ym, 10)
            print(f"  정상  {label}: {ym} {region_name(cfg, cfg['lawd_cd'][0])} 전체 {total}건")
        except ApiError as e:
            bad += 1
            print(f"  실패  {label}: {e}")
    return 1 if bad else 0


def main(argv=None) -> int:
    setup_console()
    ap = argparse.ArgumentParser(description="국토교통부 실거래가 수집기")
    ap.add_argument("--config", default=None, help="설정 파일 (기본: config.json)")
    ap.add_argument("--db", default=None, help="DB 파일 (기본: data.db)")
    g = ap.add_mutually_exclusive_group()
    g.add_argument("--deep", action="store_true", help="최근 12개월을 다시 받아 늦은 해제·정정 반영 (주 1회 권장)")
    g.add_argument("--full", action="store_true", help="전 기간 다시 받기")
    g.add_argument("--check", action="store_true", help="키가 되는지만 확인")
    ap.add_argument("--no-extras", action="store_true", help="청약·R-ONE 모듈은 건너뜀")
    args = ap.parse_args(argv)

    cfg = load_config(args.config)
    if not cfg["_config_exists"]:
        print("config.json이 없습니다. config.example.json을 복사해 config.json으로 이름을 바꾸고 키를 넣으세요.")
        return 1
    if args.check:
        return check_key(cfg)

    mode = "full" if args.full else "deep" if args.deep else "daily"
    conn = connect(args.db)
    log(f"수집 시작 (mode={mode}, 지역={','.join(cfg['lawd_cd'])}, 기간={cfg['months_back']}개월)")
    totals = collect(cfg, conn, mode=mode)
    log(f"실거래 끝: 호출 {totals['calls']}회, {totals['months']}개월분, 새 {totals['new']}건, "
        f"변경 {totals['updated']}건, 새 해제 {totals['new_cancels']}건, 오류 {totals['errors']}건")

    if not args.no_extras:
        if cfg["applyhome"].get("enabled"):
            try:
                import applyhome
                n = applyhome.collect(cfg, conn)
                log(f"청약 분양정보: {n}건 반영")
            except Exception as e:  # 부가 기능 실패가 본 수집을 망치지 않게
                log(f"청약 분양정보 실패: {e}")
        if cfg["rone"].get("enabled"):
            try:
                import rone
                n = rone.collect(cfg, conn)
                log(f"R-ONE 지수: {n}건 반영")
            except Exception as e:
                log(f"R-ONE 실패: {e}")
    conn.close()
    return 0 if totals["errors"] == 0 else 2


if __name__ == "__main__":
    sys.exit(main())
