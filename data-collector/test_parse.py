# -*- coding: utf-8 -*-
"""인터넷 없이 돌아가는 시험.  실행:  python test_parse.py

fixtures/ 폴더의 응답 파일은 문서화된 응답 형식에 맞춰 **지어낸 가짜 자료**입니다
(단지명·가격 모두 가상). 실제 API 응답을 저장한 것이 아닙니다.
"""
import datetime as dt
import json
import sqlite3
import tempfile
import unittest
import urllib.parse
from pathlib import Path

import applyhome
import collect
import common
import report
import rone
from common import (ApiError, Http, load_config, month_list, normalize_service_key, to_float, to_int)

common.LOG_TO_FILE = False
FX = Path(__file__).resolve().parent / "fixtures"
TODAY = dt.date(2026, 12, 10)


def fx(name: str) -> str:
    return (FX / name).read_text(encoding="utf-8")


class FakeServer:
    """URL을 보고 fixtures 파일을 돌려주는 가짜 서버."""

    def __init__(self, refreshed: bool = False):
        self.refreshed = refreshed  # True면 '며칠 뒤 다시 받은' 응답을 준다
        self.urls: list[str] = []

    def __call__(self, url: str):
        self.urls.append(url)
        u = urllib.parse.urlsplit(url)
        q = dict(urllib.parse.parse_qsl(u.query))
        if "odcloud" in u.netloc:
            if u.path.endswith("getAPTLttotPblancDetail"):
                return 200, fx("applyhome_detail.json")
            if u.path.endswith("getAPTLttotPblancMdl"):
                assert q.get("cond[PBLANC_NO::EQ]"), "주택형 조회에는 공고번호 조건이 있어야 함"
                return 200, fx("applyhome_mdl.json")
            return 200, json.dumps({"currentCount": 0, "matchCount": 0, "page": 1, "perPage": 200, "totalCount": 0, "data": []})
        if "reb.or.kr" in u.netloc:
            return 200, fx("rone_data.xml")
        svc = u.path.rstrip("/").split("/")[-2]
        ym, page = q["DEAL_YMD"], int(q["pageNo"])
        assert q["LAWD_CD"] == "11380" and q["serviceKey"] == "abc+/=="
        name = {"RTMSDataSvcAptRent": "apt_rent", "RTMSDataSvcRHTrade": "rh_trade", "RTMSDataSvcRHRent": "rh_rent",
                "RTMSDataSvcOffiTrade": "offi_trade", "RTMSDataSvcOffiRent": "offi_rent"}.get(svc)
        if svc == "RTMSDataSvcAptTradeDev":
            if ym == "202611":
                if self.refreshed:
                    return 200, fx("apt_trade_202611_refresh.xml")
                return 200, fx(f"apt_trade_202611_p{page}.xml")
            if ym == "202606":
                return 200, fx("apt_trade_202606.xml")
        elif name and ym == "202611":
            return 200, fx(f"{name}_202611.xml")
        return 200, fx("empty.xml")


def make_cfg() -> dict:
    cfg = load_config(FX / "no-such-config.json")  # 기본값만
    cfg.update({"data_go_kr_service_key": "abc%2B%2F%3D%3D", "lawd_cd": ["11380"], "months_back": 7,
                "num_of_rows": 3, "request_interval_sec": 0, "max_retries": 2})
    cfg["rone"]["api_key"] = "testkey"
    return cfg


def make_http(server) -> Http:
    return Http(0, 2, 5, fetcher=server, sleeper=lambda s: None)


class ParseTests(unittest.TestCase):
    def test_numbers(self):
        self.assertEqual(to_int(" 82,500 "), 82500)
        self.assertIsNone(to_int(" "))
        self.assertEqual(to_float("84.97"), 84.97)

    def test_service_key_both_forms(self):
        self.assertEqual(normalize_service_key("abc%2B%2F%3D%3D"), "abc+/==")
        self.assertEqual(normalize_service_key(" abc+/== "), "abc+/==")

    def test_month_list(self):
        self.assertEqual(month_list(3, dt.date(2026, 1, 15)), ["202601", "202512", "202511"])

    def test_xml_items(self):
        items, total = collect.parse_response(fx("apt_trade_202611_p1.xml"))
        self.assertEqual((len(items), total), (3, 5))
        self.assertEqual(items[0]["aptNm"], "가상힐즈아파트")
        self.assertEqual(items[0]["cdealType"], "")  # 공백은 빈 값으로

    def test_json_single_item(self):
        items, total = collect.parse_response(fx("apt_trade_single.json"))
        self.assertEqual((len(items), total), (1, 1))
        self.assertEqual(items[0]["dealAmount"], "135,000")

    def test_empty(self):
        self.assertEqual(collect.parse_response(fx("empty.xml")), ([], 0))

    def test_errors(self):
        with self.assertRaises(ApiError) as c:
            collect.parse_response(fx("error_key.xml"))
        self.assertTrue(c.exception.fatal)
        self.assertEqual(c.exception.code, "30")
        with self.assertRaises(ApiError) as c:
            collect.parse_response(fx("error_limit.xml"))
        self.assertTrue(c.exception.fatal)
        with self.assertRaises(ApiError) as c:
            collect.parse_response(fx("error_app.xml"))
        self.assertTrue(c.exception.retriable)
        with self.assertRaises(ApiError) as c:
            collect.parse_response("SERVICE_KEY_IS_NOT_REGISTERED_ERROR")
        self.assertTrue(c.exception.fatal)
        with self.assertRaises(ApiError) as c:
            collect.parse_response("<html><body>Unexpected errors")
        self.assertTrue(c.exception.retriable)

    def test_normalize_trade_and_rent(self):
        items, _ = collect.parse_response(fx("apt_trade_202611_p1.xml"))
        rows = collect.normalize_items("apt_trade", "11380", "202611", items)
        self.assertEqual(rows[0]["deal_amount"], 135000)
        self.assertEqual(rows[0]["deal_date"], "2026-11-03")
        self.assertEqual(rows[0]["is_cancelled"], 0)
        self.assertEqual(len({r["row_key"] for r in rows}), 3)  # 내용이 같은 2건도 키가 다르다
        items, _ = collect.parse_response(fx("apt_rent_202611.xml"))
        rents = collect.normalize_items("apt_rent", "11380", "202611", items)
        self.assertEqual([r["rent_type"] for r in rents], ["전세", "월세", "전세"])
        self.assertEqual(rents[1]["monthly_rent"], 150)
        self.assertEqual(rents[1]["pre_monthly_rent"], 140)
        items, _ = collect.parse_response(fx("rh_trade_202611.xml"))
        rh = collect.normalize_items("rh_trade", "11380", "202611", items)
        self.assertEqual(rh[0]["name"], "가상해피빌")
        self.assertEqual(rh[1]["is_cancelled"], 1)
        self.assertEqual(rh[1]["floor"], -1)

    def test_retry_then_success(self):
        calls = []

        def flaky(url):
            calls.append(url)
            return (200, fx("error_app.xml")) if len(calls) < 3 else (200, fx("empty.xml"))
        http = Http(0, 3, 5, fetcher=flaky, sleeper=lambda s: None)
        self.assertEqual(http.get("https://x/y", {"a": 1}, collect.parse_response), ([], 0))
        self.assertEqual(len(calls), 3)

    def test_fatal_is_not_retried(self):
        calls = []

        def bad(url):
            calls.append(url)
            return 200, fx("error_key.xml")
        with self.assertRaises(ApiError):
            Http(0, 3, 5, fetcher=bad, sleeper=lambda s: None).get("https://x/y", {}, collect.parse_response)
        self.assertEqual(len(calls), 1)


class CollectTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.conn = sqlite3.connect(str(Path(self.tmp.name) / "t.db"))
        self.conn.row_factory = sqlite3.Row
        self.cfg = make_cfg()

    def tearDown(self):
        self.conn.close()
        self.tmp.cleanup()

    def count(self, sql, *a):
        return self.conn.execute(sql, a).fetchone()[0]

    def test_full_flow(self):
        # 1회차: 7개월 × 6종 = 42번 + 아파트 매매 202611의 2쪽째 1번
        s1 = FakeServer()
        t1 = collect.collect(self.cfg, self.conn, make_http(s1), today=TODAY)
        self.assertEqual(t1["errors"], 0)
        self.assertEqual(len(s1.urls), 43)
        self.assertEqual(self.count("SELECT COUNT(*) FROM trades WHERE dataset='apt_trade'"), 9)
        self.assertEqual(self.count("SELECT COUNT(*) FROM trades"), 12)
        self.assertEqual(self.count("SELECT COUNT(*) FROM rents"), 5)
        self.assertEqual(self.count("SELECT COUNT(*) FROM fetch_log WHERE status='ok'"), 42)

        rep1 = report.build_report(self.conn, self.cfg, TODAY, 3, Path(self.tmp.name) / "out1")
        names = sorted((r["단지명"], r["거래금액_만원"]) for r in rep1["신고가_상위"])
        self.assertEqual(names, [("가상힐즈아파트", 104000), ("가상힐즈아파트", 135000)])
        top = max(rep1["신고가_상위"], key=lambda r: r["거래금액_만원"])
        self.assertEqual((top["이전최고가_만원"], top["상승액_만원"]), (128000, 7000))

        # 2회차(같은 응답): 최근 2개월(202612, 202611)만 다시 받고, 행 수는 그대로
        s2 = FakeServer()
        t2 = collect.collect(self.cfg, self.conn, make_http(s2), today=TODAY)
        self.assertEqual(len(s2.urls), 2 * 6 + 1)
        self.assertEqual((t2["new"], t2["updated"], t2["stale"]), (0, 0, 0))
        self.assertEqual(self.count("SELECT COUNT(*) FROM trades"), 12)

        # 3회차(며칠 뒤): 1건 해제, 1건 정정(사라지고 새 값), 1건 등기일 채워짐
        s3 = FakeServer(refreshed=True)
        t3 = collect.collect(self.cfg, self.conn, make_http(s3), today=TODAY)
        self.assertEqual(t3["new_cancels"], 1)
        self.assertEqual(t3["new"], 1)
        self.assertEqual(t3["stale"], 1)
        self.assertEqual(self.count("SELECT COUNT(*) FROM trades WHERE dataset='apt_trade'"), 10)
        self.assertEqual(self.count("SELECT COUNT(*) FROM trades WHERE dataset='apt_trade' AND is_cancelled=1"), 1)
        self.assertEqual(self.count("SELECT COUNT(*) FROM trades WHERE is_stale=1 AND deal_amount=104000"), 1)
        self.assertEqual(self.count("SELECT COUNT(*) FROM trades WHERE rgst_date='26.11.28' AND apt_dong='101'"), 1)
        self.assertEqual(self.count("SELECT COUNT(*) FROM trades WHERE name='가상마을1차' AND deal_ym='202611' AND is_stale=0"), 2)

        out = Path(self.tmp.name) / "out3"
        rep3 = report.build_report(self.conn, self.cfg, TODAY, 3, out)
        # 해제된 13.5억은 신고가에서 빠지고, 정정된 10.3억이 신고가로 남는다
        self.assertEqual([(r["단지명"], r["거래금액_만원"]) for r in rep3["신고가_상위"]], [("가상힐즈아파트", 103000)])
        self.assertEqual(len(rep3["최근_해제_거래"]), 2)  # 아파트 1 + 연립 1
        for f in ("complex_summary.csv", "dong_summary.csv", "record_highs.csv", "monthly_trend.csv",
                  "cancelled_recent.csv", "summary.json"):
            self.assertTrue((out / f).exists(), f)
        json.loads((out / "summary.json").read_text(encoding="utf-8"))
        cx = [c for c in rep3["거래_많은_단지"] if c["단지명"] == "가상힐즈아파트"][0]
        self.assertEqual(cx["매매건수_최근"], 1)
        self.assertEqual(cx["전세건수_최근"], 1)
        expect = (75000 / 84.97) / (103000 / 59.98) * 100
        self.assertAlmostEqual(cx["전세가율_최근_%"], round(expect, 1))

    def test_fatal_error_stops_dataset_and_resumes_later(self):
        def server(url):
            if "RTMSDataSvcAptTradeDev" in url:
                return 200, fx("error_limit.xml")
            return FakeServer()(url)
        t = collect.collect(self.cfg, self.conn, make_http(server), today=TODAY)
        self.assertEqual(t["errors"], 1)  # 첫 달에서 멈추고 나머지 달은 부르지 않음
        self.assertEqual(self.count("SELECT COUNT(*) FROM fetch_log WHERE dataset='apt_trade' AND status='ok'"), 0)
        self.assertEqual(self.count("SELECT COUNT(*) FROM rents"), 5)  # 다른 API는 계속 받음
        t = collect.collect(self.cfg, self.conn, make_http(FakeServer()), today=TODAY)  # 다음 날
        self.assertEqual(self.count("SELECT COUNT(*) FROM fetch_log WHERE dataset='apt_trade' AND status='ok'"), 7)
        self.assertEqual(self.count("SELECT COUNT(*) FROM trades WHERE dataset='apt_trade'"), 9)

    def test_applyhome(self):
        collect.init_db(self.conn)
        n = applyhome.collect(self.cfg, self.conn, make_http(FakeServer()))
        self.assertEqual(n, 2)  # 서울·경기만 (부산 제외)
        row = self.conn.execute("SELECT * FROM applyhome_notices WHERE region='경기'").fetchone()
        self.assertEqual((row["notice_date"], row["rcept_bgn"], row["rcept_end"]), ("2026-11-20", "2026-12-01", "2026-12-03"))
        self.assertEqual(self.count("SELECT MAX(top_amount) FROM applyhome_models"), 149800)
        applyhome.collect(self.cfg, self.conn, make_http(FakeServer()))
        self.assertEqual(self.count("SELECT COUNT(*) FROM applyhome_notices"), 2)
        with self.assertRaises(ApiError):
            applyhome.parse_odcloud(fx("applyhome_error.json"))

    def test_rone(self):
        n = rone.collect(self.cfg, self.conn, make_http(FakeServer()), today=TODAY)
        self.assertEqual(n, 4)
        rone.collect(self.cfg, self.conn, make_http(FakeServer()), today=TODAY)
        self.assertEqual(self.count("SELECT COUNT(*) FROM rone_data"), 4)
        self.assertEqual(self.count("SELECT dta_val FROM rone_data WHERE cls_nm='서울' AND wrttime='202610'"), 172.9)
        self.assertEqual(rone.parse_rone(fx("rone_nodata.xml")), ([], 0))
        with self.assertRaises(ApiError) as c:
            rone.parse_rone(fx("rone_error.xml"))
        self.assertEqual(c.exception.code, "ERROR-290")
        self.assertEqual(rone.start_time("WK", 3, TODAY), "202301")


if __name__ == "__main__":
    unittest.main(verbosity=2)
