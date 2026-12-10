# -*- coding: utf-8 -*-
"""공통 도구: 설정 읽기, SQLite 연결, HTTP 호출(재시도·속도 제한), 로그.

표준 라이브러리만 사용합니다 (requests 설치 불필요).
"""
from __future__ import annotations

import datetime as dt
import json
import os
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
LOG_TO_FILE = True  # 시험에서는 False로 바꿔 logs 폴더를 만들지 않는다

# 법정동코드 앞 5자리 (행정안전부 법정동코드 파일로 확인)
REGION_NAMES = {
    "11380": "서울 은평구",
    "11410": "서울 서대문구",
    "11440": "서울 마포구",
    "41281": "경기 고양시 덕양구",
    "41285": "경기 고양시 일산동구",
    "41287": "경기 고양시 일산서구",
}

DEFAULT_CONFIG = {
    "data_go_kr_service_key": "",
    "lawd_cd": ["11380", "11410", "11440", "41281"],
    "months_back": 36,
    "refresh_recent_months": 2,
    "deep_refresh_months": 12,
    "datasets": ["apt_trade", "apt_rent", "rh_trade", "rh_rent", "offi_trade", "offi_rent"],
    "num_of_rows": 1000,
    "request_interval_sec": 0.3,
    "max_retries": 4,
    "timeout_sec": 30,
    "max_calls_per_dataset_per_run": 9000,
    "region_names": {},
    "applyhome": {
        "enabled": False,
        "regions": ["서울", "경기"],
        "per_page": 200,
        "max_pages": 2,
        "fetch_models": True,
    },
    "rone": {
        "enabled": False,
        "api_key": "",
        "years_back": 3,
        "tables": [
            {"statbl_id": "A_2024_00178", "dtacycle_cd": "MM",
             "memo": "(월) 지역별 매매지수_아파트 = 공동주택 실거래가격지수"}
        ],
    },
}


class ApiError(Exception):
    """API가 오류를 돌려줬을 때. retriable=True면 잠시 뒤 다시 시도할 가치가 있음."""

    def __init__(self, code: str, message: str, retriable: bool = False, fatal: bool = False):
        super().__init__(f"[{code}] {message}")
        self.code = code
        self.message = message
        self.retriable = retriable
        self.fatal = fatal  # True면 이 API는 오늘 더 불러봐야 소용없음 (키 오류, 일일 한도 초과 등)


def setup_console() -> None:
    """윈도우 명령창(cp949)에서 한글·특수문자 때문에 죽지 않게 한다."""
    for stream in (sys.stdout, sys.stderr):
        try:
            stream.reconfigure(encoding="utf-8", errors="replace")
        except Exception:
            pass


def log(msg: str) -> None:
    line = f"{dt.datetime.now():%Y-%m-%d %H:%M:%S} {msg}"
    print(line, flush=True)
    if not LOG_TO_FILE:
        return
    try:
        log_dir = BASE_DIR / "logs"
        log_dir.mkdir(exist_ok=True)
        with open(log_dir / f"collect-{dt.date.today():%Y%m}.log", "a", encoding="utf-8") as f:
            f.write(line + "\n")
    except OSError:
        pass


def _merge(base: dict, override: dict) -> dict:
    out = dict(base)
    for k, v in override.items():
        if isinstance(v, dict) and isinstance(out.get(k), dict):
            out[k] = _merge(out[k], v)
        else:
            out[k] = v
    return out


def load_config(path: str | os.PathLike | None = None) -> dict:
    """config.json을 읽어 기본값과 합친다. 환경변수가 있으면 키는 환경변수가 우선."""
    p = Path(path) if path else DEFAULT_CONFIG_PATH
    cfg = dict(DEFAULT_CONFIG)
    if p.exists():
        with open(p, "r", encoding="utf-8-sig") as f:  # 메모장이 붙이는 BOM 허용
            cfg = _merge(DEFAULT_CONFIG, json.load(f))
    else:
        cfg = _merge(DEFAULT_CONFIG, {})
    env_key = os.environ.get("DATA_GO_KR_SERVICE_KEY")
    if env_key:
        cfg["data_go_kr_service_key"] = env_key
    env_reb = os.environ.get("REB_API_KEY")
    if env_reb:
        cfg["rone"]["api_key"] = env_reb
    cfg["lawd_cd"] = [str(x).strip() for x in cfg["lawd_cd"]]
    cfg["_config_path"] = str(p)
    cfg["_config_exists"] = p.exists()
    return cfg


def region_name(cfg: dict, lawd_cd: str) -> str:
    return (cfg.get("region_names") or {}).get(lawd_cd) or REGION_NAMES.get(lawd_cd, lawd_cd)


def normalize_service_key(key: str) -> str:
    """공공데이터포털 키는 Encoding(% 포함)과 Decoding 두 가지로 준다.

    어느 쪽을 붙여넣어도 되도록 '원래 값(Decoding)'으로 통일한다.
    URL을 만들 때 urlencode가 한 번만 인코딩하므로 이중 인코딩 문제가 없다.
    """
    key = (key or "").strip()
    if not key.isascii():  # 예시 파일의 한글 안내문이 그대로 남아 있는 경우
        return ""
    if "%" in key:
        key = urllib.parse.unquote(key)
    return key


def month_list(months_back: int, today: dt.date | None = None) -> list[str]:
    """이번 달부터 과거로 months_back개월의 'YYYYMM' 목록 (최신순)."""
    today = today or dt.date.today()
    y, m = today.year, today.month
    out = []
    for _ in range(max(1, int(months_back))):
        out.append(f"{y:04d}{m:02d}")
        m -= 1
        if m == 0:
            y, m = y - 1, 12
    return out


def connect(db_path: str | os.PathLike | None = None) -> sqlite3.Connection:
    conn = sqlite3.connect(str(db_path or DEFAULT_DB_PATH), timeout=60)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL")
    conn.execute("PRAGMA busy_timeout=60000")
    return conn


def now_iso() -> str:
    return dt.datetime.now().strftime("%Y-%m-%dT%H:%M:%S")


class Http:
    """속도 제한 + 재시도가 붙은 GET. 테스트에서는 fetcher를 바꿔 끼운다."""

    def __init__(self, interval_sec: float = 0.3, max_retries: int = 4, timeout_sec: float = 30,
                 fetcher=None, sleeper=time.sleep):
        self.interval = float(interval_sec)
        self.max_retries = int(max_retries)
        self.timeout = float(timeout_sec)
        self._fetcher = fetcher or self._urlopen
        self._sleep = sleeper
        self._last = 0.0
        self.calls = 0

    def _urlopen(self, url: str) -> tuple[int, str]:
        req = urllib.request.Request(url, headers={
            "User-Agent": "Mozilla/5.0 (data-collector; python-urllib)",
            "Accept": "application/xml, application/json, */*",
        })
        try:
            with urllib.request.urlopen(req, timeout=self.timeout) as resp:
                raw = resp.read()
                status = resp.status
        except urllib.error.HTTPError as e:  # 4xx/5xx도 본문에 오류 설명이 들어 있다
            raw = e.read() or b""
            status = e.code
        return status, decode_body(raw)

    def get(self, base_url: str, params: dict, parse):
        """GET 후 parse(text)를 돌려준다. 일시 오류는 점점 길게 쉬며 재시도한다."""
        url = base_url + ("&" if "?" in base_url else "?") + urllib.parse.urlencode(params)
        last_err: Exception | None = None
        for attempt in range(self.max_retries + 1):
            wait = self.interval - (time.monotonic() - self._last)
            if wait > 0:
                self._sleep(wait)
            self._last = time.monotonic()
            self.calls += 1
            try:
                status, text = self._fetcher(url)
                if status == 429:
                    raise ApiError("HTTP429", "요청이 너무 잦거나 일일 한도를 넘었습니다", fatal=True)
                if status >= 500:
                    raise ApiError(f"HTTP{status}", "서버 오류", retriable=True)
                if status in (401, 403):
                    try:
                        parse(text)  # 본문에 구체적인 오류코드가 있으면 그걸 쓴다
                    except ApiError as e:
                        if e.fatal:
                            raise
                    raise ApiError(f"HTTP{status}", "인증 실패: 키 오타, 활용신청 안 함, 또는 신청 직후(1~2시간 대기)", fatal=True)
                return parse(text)
            except ApiError as e:
                last_err = e
                if not e.retriable:
                    raise
            except (urllib.error.URLError, TimeoutError, ConnectionError, OSError) as e:
                last_err = ApiError("NETWORK", str(e), retriable=True)
            if attempt < self.max_retries:
                self._sleep(min(60.0, 2.0 * (2 ** attempt)))
        assert last_err is not None
        raise last_err


def decode_body(raw: bytes) -> str:
    for enc in ("utf-8-sig", "cp949"):
        try:
            return raw.decode(enc)
        except UnicodeDecodeError:
            continue
    return raw.decode("utf-8", errors="replace")


def to_int(v) -> int | None:
    """'12,000' ' 82,500 ' '' None → 12000 / 82500 / None / None"""
    if v is None:
        return None
    s = str(v).replace(",", "").strip()
    if not s:
        return None
    try:
        return int(float(s))
    except ValueError:
        return None


def to_float(v) -> float | None:
    if v is None:
        return None
    s = str(v).replace(",", "").strip()
    if not s:
        return None
    try:
        return float(s)
    except ValueError:
        return None


def clean(v) -> str:
    return "" if v is None else str(v).strip()
