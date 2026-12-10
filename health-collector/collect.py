# -*- coding: utf-8 -*-
"""건강기능식품 자료 수집기.

하는 일
  1) 식품안전나라 OpenAPI: 건강기능식품 품목제조 신고사항 (기본 서비스 ID I0030)
  2) 식품안전나라 OpenAPI: 회수·판매중지 정보 (기본 서비스 ID I0490)
  3) PubMed E-utilities: 키워드별 최신 논문 목록 (esearch + esummary)
을 받아 SQLite 파일(data.db) 하나에 쌓습니다.

표준 라이브러리만 사용합니다 (추가 설치 없음). 윈도우에서 그대로 실행됩니다.

사용법
  python collect.py            전체 수집
  python collect.py --check    키와 주소만 점검 (각 1건씩 호출)
  python collect.py --only recalls,pubmed
  python collect.py --report   최근 수집 결과를 out/latest.md 로 저장
"""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import sqlite3
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent
DEFAULT_CONFIG_PATH = BASE_DIR / "config.json"
DEFAULT_DB_PATH = BASE_DIR / "data.db"
OUT_DIR = BASE_DIR / "out"

EUTILS_BASE = "https://eutils.ncbi.nlm.nih.gov/entrez/eutils"

DEFAULT_CONFIG = {
    "foodsafety_key": "",
    "ncbi_api_key": "",
    "ncbi_email": "",
    "ncbi_tool": "health-collector",
    "foodsafety_base_url": "http://openapi.foodsafetykorea.go.kr/api",
    "product_service_id": "I0030",
    "recall_service_id": "I0490",
    "page_size": 500,
    "product_max_pages_per_run": 20,
    "recall_max_pages_per_run": 20,
    "product_name_filters": [],
    "pubmed_keywords": ["vitamin D supplementation meta-analysis"],
    "pubmed_retmax": 20,
    "pubmed_sort": "date",
    "request_interval_sec": 0.5,
    "max_retries": 3,
    "timeout_sec": 30,
}

# 식품안전나라 결과 코드 (공개 안내 기준. 처음 실행 때 --check 로 확인하세요)
FS_OK = "INFO-000"
FS_NO_DATA = "INFO-200"


class CollectorError(Exception):
    """사람이 읽을 수 있는 한국어 메시지를 담는 오류."""


# --------------------------------------------------------------------------
# 설정 / 로그
# --------------------------------------------------------------------------
def log(msg: str) -> None:
    stamp = dt.datetime.now().strftime("%H:%M:%S")
    print(f"[{stamp}] {msg}", flush=True)


def now_iso() -> str:
    return dt.datetime.now().strftime("%Y-%m-%d %H:%M:%S")


def is_placeholder(value: str) -> bool:
    """키 자리에 안내 문구가 그대로 있거나 비어 있으면 True."""
    v = (value or "").strip()
    return (not v) or ("여기에" in v) or ("붙여넣" in v)


def load_config(path: Path | str = DEFAULT_CONFIG_PATH) -> dict:
    path = Path(path)
    if not path.exists():
        raise CollectorError(
            f"설정 파일이 없습니다: {path}\n"
            "config.example.json 을 복사해 config.json 으로 이름을 바꾸고 키를 넣어 주세요."
        )
    try:
        # utf-8-sig: 메모장이 붙이는 BOM 이 있어도 읽힌다
        user = json.loads(path.read_text(encoding="utf-8-sig"))
    except json.JSONDecodeError as e:
        raise CollectorError(
            f"config.json 형식이 깨졌습니다 ({e.lineno}번째 줄 근처). "
            "쉼표와 따옴표를 확인해 주세요."
        ) from e
    cfg = dict(DEFAULT_CONFIG)
    cfg.update(user)
    return cfg


def mask(url: str, secrets: list[str]) -> str:
    """로그에 키가 그대로 찍히지 않게 가린다."""
    for s in secrets:
        if s and len(s) >= 4:
            url = url.replace(s, s[:3] + "***")
    return url


# --------------------------------------------------------------------------
# HTTP
# --------------------------------------------------------------------------
def http_get(url: str, cfg: dict, secrets: list[str] | None = None) -> str:
    """GET 요청. 일시적 오류는 간격을 늘려 가며 다시 시도한다."""
    secrets = secrets or []
    retries = int(cfg.get("max_retries", 3))
    timeout = float(cfg.get("timeout_sec", 30))
    last_err: Exception | None = None
    for attempt in range(retries + 1):
        try:
            req = urllib.request.Request(
                url, headers={"User-Agent": "health-collector/1.0 (python-urllib)"}
            )
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                raw = resp.read()
            return raw.decode("utf-8", errors="replace")
        except urllib.error.HTTPError as e:
            last_err = e
            # 4xx 중 429(너무 잦음)만 다시 시도, 나머지는 바로 포기
            if e.code not in (429, 500, 502, 503, 504):
                break
        except (urllib.error.URLError, TimeoutError, ConnectionError, OSError) as e:
            last_err = e
        if attempt < retries:
            wait = 2 ** attempt
            log(f"  다시 시도 {attempt + 1}/{retries} ({wait}초 뒤): {last_err}")
            time.sleep(wait)
    raise CollectorError(f"접속 실패: {mask(url, secrets)} -> {last_err}")


# --------------------------------------------------------------------------
# DB
# --------------------------------------------------------------------------
SCHEMA = """
CREATE TABLE IF NOT EXISTS hff_products (
    report_no     TEXT PRIMARY KEY,   -- 품목제조번호
    product_name  TEXT,
    company       TEXT,
    report_date   TEXT,
    functionality TEXT,               -- 주된 기능성 (제품에 신고된 문구)
    intake_method TEXT,
    caution       TEXT,               -- 섭취 시 주의사항
    raw_materials TEXT,
    shape         TEXT,
    shelf_life    TEXT,
    raw_json      TEXT,
    first_seen    TEXT,
    last_seen     TEXT
);
CREATE TABLE IF NOT EXISTS recalls (
    recall_key    TEXT PRIMARY KEY,   -- 회수 일련번호 (없으면 내용으로 만든 값)
    product_name  TEXT,
    product_type  TEXT,
    is_hff        INTEGER,            -- 건강기능식품이면 1
    reason        TEXT,
    company       TEXT,
    address       TEXT,
    reg_date      TEXT,
    grade         TEXT,
    mfg_date      TEXT,
    shelf_life    TEXT,
    barcode       TEXT,
    report_no     TEXT,
    raw_json      TEXT,
    first_seen    TEXT,
    last_seen     TEXT
);
CREATE TABLE IF NOT EXISTS pubmed_articles (
    pmid       TEXT PRIMARY KEY,
    title      TEXT,
    journal    TEXT,
    pubdate    TEXT,
    authors    TEXT,
    pubtypes   TEXT,
    doi        TEXT,
    url        TEXT,
    raw_json   TEXT,
    first_seen TEXT
);
CREATE TABLE IF NOT EXISTS pubmed_hits (
    keyword    TEXT,
    pmid       TEXT,
    first_seen TEXT,
    PRIMARY KEY (keyword, pmid)
);
CREATE TABLE IF NOT EXISTS meta (
    k TEXT PRIMARY KEY,
    v TEXT
);
CREATE TABLE IF NOT EXISTS runs (
    id        INTEGER PRIMARY KEY AUTOINCREMENT,
    started   TEXT,
    job       TEXT,
    fetched   INTEGER,
    new_rows  INTEGER,
    note      TEXT
);
CREATE INDEX IF NOT EXISTS idx_products_name ON hff_products(product_name);
CREATE INDEX IF NOT EXISTS idx_recalls_date ON recalls(reg_date);
"""


def open_db(path: Path | str = DEFAULT_DB_PATH) -> sqlite3.Connection:
    conn = sqlite3.connect(str(path))
    conn.row_factory = sqlite3.Row
    conn.executescript(SCHEMA)
    return conn


def meta_get(conn: sqlite3.Connection, key: str, default: str = "") -> str:
    row = conn.execute("SELECT v FROM meta WHERE k=?", (key,)).fetchone()
    return row["v"] if row else default


def meta_set(conn: sqlite3.Connection, key: str, value: str) -> None:
    conn.execute(
        "INSERT INTO meta(k, v) VALUES(?, ?) ON CONFLICT(k) DO UPDATE SET v=excluded.v",
        (key, value),
    )


def log_run(conn, job: str, fetched: int, new_rows: int, note: str = "") -> None:
    conn.execute(
        "INSERT INTO runs(started, job, fetched, new_rows, note) VALUES(?,?,?,?,?)",
        (now_iso(), job, fetched, new_rows, note),
    )
    conn.commit()


# --------------------------------------------------------------------------
# 식품안전나라
# --------------------------------------------------------------------------
def foodsafety_url(cfg: dict, service_id: str, start: int, end: int,
                   filters: dict | None = None) -> str:
    """주소 형식: {base}/{인증키}/{서비스ID}/json/{시작}/{끝}[/항목=값&항목=값]"""
    base = cfg["foodsafety_base_url"].rstrip("/")
    key = urllib.parse.quote(cfg["foodsafety_key"].strip(), safe="")
    url = f"{base}/{key}/{service_id}/json/{start}/{end}"
    if filters:
        parts = [f"{k}={urllib.parse.quote(str(v), safe='')}" for k, v in filters.items()]
        url += "/" + "&".join(parts)
    return url


def parse_foodsafety(text: str, service_id: str) -> tuple[list[dict], int]:
    """응답 글자를 (행 목록, 전체 건수)로 바꾼다. 오류면 CollectorError."""
    try:
        data = json.loads(text)
    except json.JSONDecodeError as e:
        snippet = " ".join(text.split())[:120]
        raise CollectorError(
            "식품안전나라 응답이 JSON 이 아닙니다. 인증키가 틀렸거나 사이트 점검 중일 수 "
            f"있습니다. 응답 앞부분: {snippet}"
        ) from e

    body = data.get(service_id)
    result = (body or {}).get("RESULT") or data.get("RESULT") or {}
    code = str(result.get("CODE", "")).strip()
    msg = str(result.get("MSG", "")).strip()

    if code == FS_NO_DATA:
        return [], 0
    if code and code != FS_OK:
        raise CollectorError(f"식품안전나라 오류 [{code}] {msg}")
    if body is None:
        raise CollectorError(
            f"응답에 '{service_id}' 항목이 없습니다. 서비스 ID 가 바뀌었는지 "
            "식품안전나라 공공데이터 메뉴에서 확인해 주세요."
        )
    rows = body.get("row") or []
    try:
        total = int(body.get("total_count") or len(rows))
    except (TypeError, ValueError):
        total = len(rows)
    return rows, total


def pick(row: dict, *names: str) -> str:
    """항목 이름이 서비스마다 조금씩 달라, 후보 중 먼저 있는 값을 쓴다."""
    for n in names:
        v = row.get(n)
        if v is not None and str(v).strip() != "":
            return str(v).strip()
    return ""


def normalize_product(row: dict) -> dict | None:
    report_no = pick(row, "PRDLST_REPORT_NO", "PRDLST_REPORT_LEDG_NO")
    if not report_no:
        return None
    return {
        "report_no": report_no,
        "product_name": pick(row, "PRDLST_NM", "PRDT_NM"),
        "company": pick(row, "BSSH_NM", "ENTRPS"),
        "report_date": pick(row, "PRMS_DT", "REPORT_DT"),
        "functionality": pick(row, "PRIMARY_FNCLTY", "MAIN_FNCTN"),
        "intake_method": pick(row, "NTK_MTHD", "SRV_USE"),
        "caution": pick(row, "IFTKN_ATNT_MATR_CN", "INTAKE_HINT1"),
        "raw_materials": pick(row, "RAWMTRL_NM"),
        "shape": pick(row, "PRDT_SHAP_CD_NM", "SHAP", "DISPOS"),
        "shelf_life": pick(row, "POG_DAYCNT", "DISTB_PD"),
        "raw_json": json.dumps(row, ensure_ascii=False, sort_keys=True),
    }


def normalize_recall(row: dict) -> dict | None:
    name = pick(row, "PRDTNM", "PRDLST_NM")
    if not name:
        return None
    key = pick(row, "RTRVLDSUSE_SEQ")
    if not key:
        basis = "|".join([name, pick(row, "BSSHNM", "BSSH_NM"), pick(row, "CRET_DTM"),
                          pick(row, "MNFDT"), pick(row, "RTRVLPRVNS")])
        key = "h" + hashlib.sha1(basis.encode("utf-8")).hexdigest()[:16]
    ptype = pick(row, "PRDLST_TYPE", "PRDLST_CD_NM")
    return {
        "recall_key": key,
        "product_name": name,
        "product_type": ptype,
        "is_hff": 1 if "건강기능" in (ptype + name) else 0,
        "reason": pick(row, "RTRVLPRVNS"),
        "company": pick(row, "BSSHNM", "BSSH_NM"),
        "address": pick(row, "ADDR"),
        "reg_date": pick(row, "CRET_DTM"),
        "grade": pick(row, "RTRVL_GRDCD_NM"),
        "mfg_date": pick(row, "MNFDT"),
        "shelf_life": pick(row, "DISTBTMLMT"),
        "barcode": pick(row, "BRCDNO"),
        "report_no": pick(row, "PRDLST_REPORT_NO"),
        "raw_json": json.dumps(row, ensure_ascii=False, sort_keys=True),
    }


def upsert(conn: sqlite3.Connection, table: str, pk: str, rec: dict) -> bool:
    """있으면 고치고 없으면 넣는다. 새로 넣었으면 True."""
    now = now_iso()
    exists = conn.execute(
        f"SELECT 1 FROM {table} WHERE {pk}=?", (rec[pk],)
    ).fetchone()
    if exists:
        cols = [c for c in rec if c != pk]
        sets = ", ".join(f"{c}=?" for c in cols) + ", last_seen=?"
        conn.execute(
            f"UPDATE {table} SET {sets} WHERE {pk}=?",
            [rec[c] for c in cols] + [now, rec[pk]],
        )
        return False
    cols = list(rec) + ["first_seen", "last_seen"]
    marks = ",".join("?" for _ in cols)
    conn.execute(
        f"INSERT INTO {table}({','.join(cols)}) VALUES({marks})",
        [rec[c] for c in rec] + [now, now],
    )
    return True


def fetch_foodsafety_pages(cfg: dict, service_id: str, start_at: int, max_pages: int,
                           fetch, filters: dict | None = None):
    """페이지를 차례로 받아 (행 목록, 전체 건수, 다음 시작 위치)를 내준다."""
    size = max(1, int(cfg.get("page_size", 500)))
    start = max(1, start_at)
    for _ in range(max(1, max_pages)):
        url = foodsafety_url(cfg, service_id, start, start + size - 1, filters)
        rows, total = parse_foodsafety(fetch(url), service_id)
        nxt = start + size
        yield rows, total, nxt
        if not rows or nxt > total:
            return
        start = nxt
        time.sleep(float(cfg.get("request_interval_sec", 0.5)))


def collect_products(conn, cfg: dict, fetch) -> tuple[int, int]:
    """건강기능식품 품목. 품목이 수만 건이라 하루에 일정 쪽수만 받고 이어서 받는다."""
    sid = cfg["product_service_id"]
    max_pages = int(cfg.get("product_max_pages_per_run", 20))
    fetched = new = 0
    name_filters = [f for f in cfg.get("product_name_filters", []) if str(f).strip()]

    if name_filters:
        # 제품명에 특정 단어가 든 것만 (예: "루테인"). 항목 이름 PRDLST_NM 사용.
        for word in name_filters:
            for rows, total, _ in fetch_foodsafety_pages(
                    cfg, sid, 1, max_pages, fetch, {"PRDLST_NM": word}):
                for row in rows:
                    rec = normalize_product(row)
                    if rec:
                        fetched += 1
                        new += upsert(conn, "hff_products", "report_no", rec)
                conn.commit()
            log(f"  품목 '{word}': 누적 {fetched}건")
    else:
        cursor_key = f"cursor:{sid}"
        start = int(meta_get(conn, cursor_key, "1") or 1)
        total = 0
        nxt = start
        for rows, total, nxt in fetch_foodsafety_pages(cfg, sid, start, max_pages, fetch):
            for row in rows:
                rec = normalize_product(row)
                if rec:
                    fetched += 1
                    new += upsert(conn, "hff_products", "report_no", rec)
            conn.commit()
        # 끝까지 갔으면 다음에는 처음부터 다시 (바뀐 내용 반영)
        meta_set(conn, cursor_key, "1" if (nxt > total or fetched == 0) else str(nxt))
        meta_set(conn, f"total:{sid}", str(total))
        log(f"  품목 전체 {total}건 중 {start}번부터 {fetched}건 받음")
    log_run(conn, "products", fetched, new)
    return fetched, new


def collect_recalls(conn, cfg: dict, fetch) -> tuple[int, int]:
    """회수·판매중지. 건수가 적어 매번 처음부터 다 받는다."""
    sid = cfg["recall_service_id"]
    fetched = new = 0
    for rows, total, _ in fetch_foodsafety_pages(
            cfg, sid, 1, int(cfg.get("recall_max_pages_per_run", 20)), fetch):
        for row in rows:
            rec = normalize_recall(row)
            if rec:
                fetched += 1
                new += upsert(conn, "recalls", "recall_key", rec)
        conn.commit()
    log(f"  회수·판매중지 {fetched}건 받음 (새로 {new}건)")
    log_run(conn, "recalls", fetched, new)
    return fetched, new


# --------------------------------------------------------------------------
# PubMed
# --------------------------------------------------------------------------
def eutils_url(cfg: dict, tool_name: str, params: dict) -> str:
    p = dict(params)
    p["retmode"] = "json"
    if cfg.get("ncbi_tool"):
        p["tool"] = cfg["ncbi_tool"]
    if cfg.get("ncbi_email"):
        p["email"] = cfg["ncbi_email"]
    if not is_placeholder(cfg.get("ncbi_api_key", "")):
        p["api_key"] = cfg["ncbi_api_key"].strip()
    return f"{EUTILS_BASE}/{tool_name}.fcgi?" + urllib.parse.urlencode(p)


def parse_esearch(text: str) -> tuple[list[str], int]:
    data = json.loads(text)
    if "error" in data:
        raise CollectorError(f"PubMed 오류: {data['error']}")
    res = data.get("esearchresult") or {}
    if "ERROR" in res:
        raise CollectorError(f"PubMed 검색 오류: {res['ERROR']}")
    ids = [str(x) for x in res.get("idlist", [])]
    try:
        count = int(res.get("count", len(ids)))
    except (TypeError, ValueError):
        count = len(ids)
    return ids, count


def parse_esummary(text: str) -> list[dict]:
    data = json.loads(text)
    if "error" in data:
        raise CollectorError(f"PubMed 오류: {data['error']}")
    result = data.get("result") or {}
    out = []
    for uid in result.get("uids", []):
        item = result.get(str(uid)) or {}
        if "error" in item:
            continue
        doi = ""
        for aid in item.get("articleids", []) or []:
            if aid.get("idtype") == "doi":
                doi = aid.get("value", "")
                break
        authors = [a.get("name", "") for a in item.get("authors", []) or []]
        out.append({
            "pmid": str(uid),
            "title": (item.get("title") or "").strip(),
            "journal": item.get("fulljournalname") or item.get("source") or "",
            "pubdate": item.get("pubdate") or item.get("epubdate") or "",
            "authors": "; ".join(a for a in authors if a),
            "pubtypes": "; ".join(item.get("pubtype", []) or []),
            "doi": doi,
            "url": f"https://pubmed.ncbi.nlm.nih.gov/{uid}/",
            "raw_json": json.dumps(item, ensure_ascii=False, sort_keys=True),
        })
    return out


def collect_pubmed(conn, cfg: dict, fetch) -> tuple[int, int]:
    # 키 없으면 초당 3회, 키 있으면 초당 10회까지 (NCBI 안내). 넉넉히 쉰다.
    has_key = not is_placeholder(cfg.get("ncbi_api_key", ""))
    pause = max(float(cfg.get("request_interval_sec", 0.5)), 0.15 if has_key else 0.4)
    fetched = new = 0
    for kw in cfg.get("pubmed_keywords", []):
        kw = str(kw).strip()
        if not kw:
            continue
        ids, count = parse_esearch(fetch(eutils_url(cfg, "esearch", {
            "db": "pubmed", "term": kw,
            "retmax": int(cfg.get("pubmed_retmax", 20)),
            "sort": cfg.get("pubmed_sort", "date"),
        })))
        time.sleep(pause)
        kw_new = 0
        if ids:
            arts = parse_esummary(fetch(eutils_url(cfg, "esummary", {
                "db": "pubmed", "id": ",".join(ids),
            })))
            time.sleep(pause)
            now = now_iso()
            for a in arts:
                fetched += 1
                cur = conn.execute(
                    "INSERT OR IGNORE INTO pubmed_articles"
                    "(pmid,title,journal,pubdate,authors,pubtypes,doi,url,raw_json,first_seen)"
                    " VALUES(?,?,?,?,?,?,?,?,?,?)",
                    (a["pmid"], a["title"], a["journal"], a["pubdate"], a["authors"],
                     a["pubtypes"], a["doi"], a["url"], a["raw_json"], now),
                )
                new += cur.rowcount
                cur = conn.execute(
                    "INSERT OR IGNORE INTO pubmed_hits(keyword, pmid, first_seen) VALUES(?,?,?)",
                    (kw, a["pmid"], now),
                )
                kw_new += cur.rowcount
            conn.commit()
        log(f"  PubMed '{kw}': 전체 {count}건 중 {len(ids)}건 확인, 이 키워드로 처음 본 것 {kw_new}건")
    log_run(conn, "pubmed", fetched, new)
    return fetched, new


# --------------------------------------------------------------------------
# 보고서
# --------------------------------------------------------------------------
def build_report(conn, days: int = 14) -> str:
    since = (dt.datetime.now() - dt.timedelta(days=days)).strftime("%Y-%m-%d %H:%M:%S")
    lines = [f"# 건강기능식품 수집 요약 ({now_iso()})", ""]
    n_prod = conn.execute("SELECT COUNT(*) c FROM hff_products").fetchone()["c"]
    n_rec = conn.execute("SELECT COUNT(*) c FROM recalls").fetchone()["c"]
    n_art = conn.execute("SELECT COUNT(*) c FROM pubmed_articles").fetchone()["c"]
    lines += [f"- 쌓인 품목 {n_prod}건, 회수·판매중지 {n_rec}건, 논문 {n_art}건", ""]

    lines += [f"## 최근 {days}일 사이 처음 본 회수·판매중지 (건강기능식품 먼저)", "",
              "| 등록일 | 제품 | 유형 | 업체 | 사유 |", "|---|---|---|---|---|"]
    for r in conn.execute(
            "SELECT * FROM recalls WHERE first_seen>=? ORDER BY is_hff DESC, reg_date DESC LIMIT 50",
            (since,)):
        cells = [r["reg_date"], r["product_name"], r["product_type"], r["company"], r["reason"]]
        lines.append("| " + " | ".join((c or "").replace("|", "/").replace("\n", " ")
                                       for c in cells) + " |")
    lines += ["", f"## 최근 {days}일 사이 처음 본 논문", "",
              "| 키워드 | 발행 | 제목 | 유형 | 주소 |", "|---|---|---|---|---|"]
    for r in conn.execute(
            "SELECT h.keyword, a.* FROM pubmed_hits h JOIN pubmed_articles a ON a.pmid=h.pmid "
            "WHERE h.first_seen>=? ORDER BY h.keyword, a.pubdate DESC LIMIT 200", (since,)):
        cells = [r["keyword"], r["pubdate"], r["title"], r["pubtypes"], r["url"]]
        lines.append("| " + " | ".join((c or "").replace("|", "/").replace("\n", " ")
                                       for c in cells) + " |")
    lines += ["", "주의: 논문 제목만으로 효능을 말하면 안 됩니다. 영상에서는 식약처가 인정한 "
              "기능성 문구만 쓰세요.", ""]
    return "\n".join(lines)


# --------------------------------------------------------------------------
# 실행
# --------------------------------------------------------------------------
def run(cfg: dict, conn, fetch, only: set[str] | None = None) -> dict:
    """작업별로 따로 실행한다. 하나가 실패해도 나머지는 계속한다."""
    jobs = [("products", collect_products), ("recalls", collect_recalls),
            ("pubmed", collect_pubmed)]
    summary: dict = {}
    for name, fn in jobs:
        if only and name not in only:
            continue
        if name in ("products", "recalls") and is_placeholder(cfg.get("foodsafety_key", "")):
            summary[name] = "건너뜀: 식품안전나라 인증키가 없습니다"
            log(f"{name}: {summary[name]}")
            continue
        log(f"{name} 시작")
        try:
            fetched, new = fn(conn, cfg, fetch)
            summary[name] = {"fetched": fetched, "new": new}
        except (CollectorError, json.JSONDecodeError) as e:
            conn.rollback()
            summary[name] = f"실패: {e}"
            log(f"{name} 실패: {e}")
            log_run(conn, name, 0, 0, f"실패: {e}"[:300])
    return summary


def check(cfg: dict, fetch) -> int:
    """키와 주소 점검. 각 1건씩만 부른다."""
    bad = 0
    if is_placeholder(cfg.get("foodsafety_key", "")):
        log("식품안전나라: 인증키가 비어 있습니다 (config.json 의 foodsafety_key)")
        bad += 1
    else:
        for label, sid in (("품목", cfg["product_service_id"]),
                           ("회수", cfg["recall_service_id"])):
            try:
                rows, total = parse_foodsafety(fetch(foodsafety_url(cfg, sid, 1, 1)), sid)
                names = ", ".join(sorted(rows[0].keys())) if rows else "(행 없음)"
                log(f"식품안전나라 {label} [{sid}] 정상. 전체 {total}건. 항목: {names}")
            except CollectorError as e:
                log(f"식품안전나라 {label} [{sid}] 실패: {e}")
                bad += 1
    try:
        ids, count = parse_esearch(fetch(eutils_url(cfg, "esearch", {
            "db": "pubmed", "term": "vitamin D", "retmax": 1})))
        log(f"PubMed 정상. 'vitamin D' 검색 {count}건")
    except (CollectorError, json.JSONDecodeError) as e:
        log(f"PubMed 실패: {e}")
        bad += 1
    return bad


def main(argv: list[str] | None = None) -> int:
    for stream in (sys.stdout, sys.stderr):
        try:
            stream.reconfigure(encoding="utf-8", errors="replace")  # 윈도우 한글 깨짐 방지
        except (AttributeError, ValueError):
            pass
    ap = argparse.ArgumentParser(description="건강기능식품 자료 수집기")
    ap.add_argument("--config", default=str(DEFAULT_CONFIG_PATH))
    ap.add_argument("--db", default=str(DEFAULT_DB_PATH))
    ap.add_argument("--only", default="", help="products,recalls,pubmed 중 골라서")
    ap.add_argument("--check", action="store_true", help="키와 주소만 점검")
    ap.add_argument("--report", action="store_true", help="out/latest.md 만들기")
    ap.add_argument("--days", type=int, default=14, help="보고서에 넣을 최근 일수")
    args = ap.parse_args(argv)

    if args.report:
        conn = open_db(args.db)
        text = build_report(conn, args.days)
        OUT_DIR.mkdir(exist_ok=True)
        path = OUT_DIR / "latest.md"
        path.write_text(text, encoding="utf-8")
        log(f"보고서 저장: {path}")
        return 0

    try:
        cfg = load_config(args.config)
    except CollectorError as e:
        log(str(e))
        return 2

    secrets = [cfg.get("foodsafety_key", ""), cfg.get("ncbi_api_key", "")]

    def fetch(url: str) -> str:
        return http_get(url, cfg, secrets)

    if args.check:
        return 1 if check(cfg, fetch) else 0

    only = {s.strip() for s in args.only.split(",") if s.strip()} or None
    unknown = (only or set()) - {"products", "recalls", "pubmed"}
    if unknown:
        log(f"--only 에 모르는 이름이 있습니다: {', '.join(sorted(unknown))}")
        return 2
    conn = open_db(args.db)
    summary = run(cfg, conn, fetch, only)
    log("끝: " + json.dumps(summary, ensure_ascii=False))
    failed = any(isinstance(v, str) and v.startswith("실패") for v in summary.values())
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
