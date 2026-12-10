# -*- coding: utf-8 -*-
"""인터넷 없이 도는 시험. fixtures 폴더의 지어낸 자료만 씁니다.

실행:  python test_offline.py
"""
from __future__ import annotations

import json
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import collect

FX = Path(__file__).resolve().parent / "fixtures"


def fx(name: str) -> str:
    return (FX / name).read_text(encoding="utf-8")


def make_cfg(**over) -> dict:
    cfg = dict(collect.DEFAULT_CONFIG)
    cfg.update({
        "foodsafety_key": "TESTKEY1234567890",
        "page_size": 2,
        "request_interval_sec": 0,
        "pubmed_keywords": ["vitamin D supplementation meta-analysis"],
        "pubmed_retmax": 2,
    })
    cfg.update(over)
    return cfg


class FakeNet:
    """주소를 보고 맞는 가짜 응답을 돌려준다. 부른 주소를 기록한다."""

    def __init__(self, overrides: dict | None = None):
        self.calls: list[str] = []
        self.overrides = overrides or {}

    def __call__(self, url: str) -> str:
        self.calls.append(url)
        for needle, body in self.overrides.items():
            if needle in url:
                return body
        if "/I0030/json/1/2" in url:
            return fx("I0030_p1.json")
        if "/I0030/json/3/4" in url:
            return fx("I0030_p2.json")
        if "/I0030/json/5/6" in url:
            return fx("I0030_p3.json")
        if "/I0030/" in url:
            return fx("I0030_empty.json")
        if "/I0490/json/1/2" in url:
            return fx("I0490_p1.json")
        if "/I0490/" in url:
            return json.dumps({"I0490": {"total_count": "3", "RESULT": {
                "CODE": "INFO-200", "MSG": "해당하는 데이터가 없습니다."}}})
        if "esearch.fcgi" in url:
            return fx("esearch.json")
        if "esummary.fcgi" in url:
            return fx("esummary.json")
        raise AssertionError("예상 못 한 주소: " + url)


class Base(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.conn = collect.open_db(Path(self.tmp.name) / "t.db")
        p = mock.patch("collect.time.sleep", lambda s: None)
        p.start()
        self.addCleanup(p.stop)
        q = mock.patch("collect.log", lambda m: None)
        q.start()
        self.addCleanup(q.stop)

    def tearDown(self):
        self.conn.close()
        self.tmp.cleanup()

    def count(self, table: str) -> int:
        return self.conn.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]


class TestUrls(Base):
    def test_foodsafety_url(self):
        url = collect.foodsafety_url(make_cfg(), "I0030", 1, 500)
        self.assertEqual(
            url, "http://openapi.foodsafetykorea.go.kr/api/TESTKEY1234567890/I0030/json/1/500")

    def test_foodsafety_url_filter_is_encoded(self):
        url = collect.foodsafety_url(make_cfg(), "I0030", 1, 5, {"PRDLST_NM": "루테인"})
        self.assertTrue(url.endswith("/PRDLST_NM=%EB%A3%A8%ED%85%8C%EC%9D%B8"))

    def test_eutils_url_key_only_when_set(self):
        u1 = collect.eutils_url(make_cfg(), "esearch", {"db": "pubmed", "term": "a b"})
        self.assertNotIn("api_key", u1)
        self.assertIn("term=a+b", u1)
        self.assertIn("retmode=json", u1)
        u2 = collect.eutils_url(make_cfg(ncbi_api_key="abc123", ncbi_email="x@example.com"),
                                "esearch", {"db": "pubmed", "term": "a"})
        self.assertIn("api_key=abc123", u2)
        self.assertIn("email=x%40example.com", u2)

    def test_mask_hides_key(self):
        s = collect.mask("http://h/api/TESTKEY1234567890/I0030", ["TESTKEY1234567890"])
        self.assertNotIn("TESTKEY1234567890", s)
        self.assertIn("TES***", s)

    def test_placeholder(self):
        self.assertTrue(collect.is_placeholder(""))
        self.assertTrue(collect.is_placeholder("여기에_식품안전나라_인증키를_붙여넣으세요"))
        self.assertFalse(collect.is_placeholder("abcd1234"))


class TestParse(Base):
    def test_parse_ok(self):
        rows, total = collect.parse_foodsafety(fx("I0030_p1.json"), "I0030")
        self.assertEqual((len(rows), total), (2, 5))

    def test_parse_no_data(self):
        self.assertEqual(collect.parse_foodsafety(fx("I0030_empty.json"), "I0030"), ([], 0))

    def test_parse_error_code(self):
        with self.assertRaises(collect.CollectorError) as cm:
            collect.parse_foodsafety(fx("error_limit.json"), "I0030")
        self.assertIn("INFO-300", str(cm.exception))

    def test_parse_html_instead_of_json(self):
        with self.assertRaises(collect.CollectorError):
            collect.parse_foodsafety("<script>alert('인증키가 유효하지 않습니다.');</script>", "I0030")

    def test_parse_wrong_service(self):
        with self.assertRaises(collect.CollectorError):
            collect.parse_foodsafety(fx("I0490_p1.json"), "I0030")

    def test_normalize_product(self):
        rows, _ = collect.parse_foodsafety(fx("I0030_p1.json"), "I0030")
        rec = collect.normalize_product(rows[0])
        self.assertEqual(rec["report_no"], "20040000000001")
        self.assertEqual(rec["product_name"], "시험용 비타민D 1000")
        self.assertIn("칼슘과 인", rec["functionality"])
        self.assertIsNone(collect.normalize_product({"PRDLST_NM": "번호 없음"}))

    def test_normalize_recall_key_fallback(self):
        rows, _ = collect.parse_foodsafety(fx("I0490_p1.json"), "I0490")
        recs = [collect.normalize_recall(r) for r in rows]
        self.assertEqual(recs[0]["recall_key"], "900001")
        self.assertEqual(recs[0]["is_hff"], 1)
        self.assertEqual(recs[1]["is_hff"], 0)
        self.assertTrue(recs[2]["recall_key"].startswith("h"))
        again = collect.normalize_recall(rows[2])
        self.assertEqual(recs[2]["recall_key"], again["recall_key"])

    def test_parse_pubmed(self):
        ids, count = collect.parse_esearch(fx("esearch.json"))
        self.assertEqual((ids, count), (["90000001", "90000002"], 1234))
        arts = collect.parse_esummary(fx("esummary.json"))
        self.assertEqual(len(arts), 2)
        self.assertEqual(arts[0]["doi"], "10.0000/synth.1")
        self.assertEqual(arts[0]["authors"], "Kim A; Lee B")
        self.assertIn("Meta-Analysis", arts[0]["pubtypes"])
        self.assertEqual(arts[0]["url"], "https://pubmed.ncbi.nlm.nih.gov/90000001/")

    def test_pubmed_error(self):
        with self.assertRaises(collect.CollectorError):
            collect.parse_esearch('{"error":"API rate limit exceeded"}')


class TestCollect(Base):
    def test_products_paging_and_cursor(self):
        net = FakeNet()
        cfg = make_cfg(product_max_pages_per_run=2)
        fetched, new = collect.collect_products(self.conn, cfg, net)
        self.assertEqual((fetched, new), (4, 4))
        self.assertEqual(collect.meta_get(self.conn, "cursor:I0030"), "5")
        # 다음 실행은 5번부터 이어받고, 끝에 닿으면 1로 되돌린다
        fetched, new = collect.collect_products(self.conn, cfg, net)
        self.assertEqual((fetched, new), (1, 1))
        self.assertEqual(collect.meta_get(self.conn, "cursor:I0030"), "1")
        self.assertEqual(self.count("hff_products"), 5)
        self.assertEqual(sum("/I0030/" in u for u in net.calls), 3)

    def test_products_rerun_does_not_duplicate(self):
        cfg = make_cfg(product_max_pages_per_run=10)
        collect.collect_products(self.conn, cfg, FakeNet())
        fetched, new = collect.collect_products(self.conn, cfg, FakeNet())
        self.assertEqual((fetched, new), (5, 0))
        self.assertEqual(self.count("hff_products"), 5)

    def test_products_update_changes_text(self):
        cfg = make_cfg(product_max_pages_per_run=1)
        collect.collect_products(self.conn, cfg, FakeNet())
        changed = json.loads(fx("I0030_p1.json"))
        changed["I0030"]["row"][0]["IFTKN_ATNT_MATR_CN"] = "바뀐 주의사항"
        collect.meta_set(self.conn, "cursor:I0030", "1")
        collect.collect_products(
            self.conn, cfg, FakeNet({"/I0030/json/1/2": json.dumps(changed)}))
        row = self.conn.execute(
            "SELECT caution FROM hff_products WHERE report_no='20040000000001'").fetchone()
        self.assertEqual(row[0], "바뀐 주의사항")

    def test_products_name_filter(self):
        net = FakeNet({"PRDLST_NM=": fx("I0030_p3.json")})
        cfg = make_cfg(product_name_filters=["밀크씨슬"], page_size=10)
        fetched, new = collect.collect_products(self.conn, cfg, net)
        self.assertEqual((fetched, new), (1, 1))
        self.assertIn("PRDLST_NM=%EB%B0%80", net.calls[0])

    def test_recalls(self):
        fetched, new = collect.collect_recalls(self.conn, make_cfg(), FakeNet())
        self.assertEqual((fetched, new), (3, 3))
        fetched, new = collect.collect_recalls(self.conn, make_cfg(), FakeNet())
        self.assertEqual((fetched, new), (3, 0))
        hff = self.conn.execute("SELECT product_name FROM recalls WHERE is_hff=1").fetchall()
        self.assertEqual([r[0] for r in hff], ["시험용 다이어트 캡슐"])

    def test_pubmed(self):
        net = FakeNet()
        fetched, new = collect.collect_pubmed(self.conn, make_cfg(), net)
        self.assertEqual((fetched, new), (2, 2))
        fetched, new = collect.collect_pubmed(self.conn, make_cfg(), net)
        self.assertEqual((fetched, new), (2, 0))
        self.assertEqual(self.count("pubmed_articles"), 2)
        self.assertEqual(self.count("pubmed_hits"), 2)

    def test_run_skips_foodsafety_without_key_and_survives_failure(self):
        cfg = make_cfg(foodsafety_key="여기에_식품안전나라_인증키를_붙여넣으세요")
        s = collect.run(cfg, self.conn, FakeNet())
        self.assertTrue(str(s["products"]).startswith("건너뜀"))
        self.assertEqual(s["pubmed"], {"fetched": 2, "new": 2})
        # 품목이 한도 초과로 실패해도 회수와 논문은 계속 받는다
        s = collect.run(make_cfg(), self.conn, FakeNet({"/I0030/": fx("error_limit.json")}))
        self.assertTrue(s["products"].startswith("실패"))
        self.assertEqual(s["recalls"]["fetched"], 3)

    def test_check_and_report(self):
        self.assertEqual(collect.check(make_cfg(page_size=2), FakeNet({
            "/I0030/json/1/1": fx("I0030_p1.json"), "/I0490/json/1/1": fx("I0490_p1.json")})), 0)
        self.assertEqual(collect.check(make_cfg(foodsafety_key=""), FakeNet()), 1)
        collect.run(make_cfg(product_max_pages_per_run=10), self.conn, FakeNet())
        text = collect.build_report(self.conn)
        self.assertIn("시험용 다이어트 캡슐", text)
        self.assertIn("Synthetic title", text)
        self.assertIn("품목 5건", text)


class TestConfig(Base):
    def test_load_config_with_bom_and_defaults(self):
        p = Path(self.tmp.name) / "config.json"
        p.write_text('{"foodsafety_key": "k1"}', encoding="utf-8-sig")
        cfg = collect.load_config(p)
        self.assertEqual(cfg["foodsafety_key"], "k1")
        self.assertEqual(cfg["recall_service_id"], "I0490")

    def test_missing_and_broken_config(self):
        with self.assertRaises(collect.CollectorError):
            collect.load_config(Path(self.tmp.name) / "none.json")
        p = Path(self.tmp.name) / "bad.json"
        p.write_text('{"a": 1,}', encoding="utf-8")
        with self.assertRaises(collect.CollectorError):
            collect.load_config(p)

    def test_example_config_is_valid(self):
        cfg = collect.load_config(Path(collect.BASE_DIR) / "config.example.json")
        self.assertTrue(collect.is_placeholder(cfg["foodsafety_key"]))
        self.assertGreaterEqual(len(cfg["pubmed_keywords"]), 1)


if __name__ == "__main__":
    unittest.main(verbosity=1)
