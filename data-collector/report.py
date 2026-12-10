# -*- coding: utf-8 -*-
"""data.db → out/ 폴더에 CSV와 summary.json 을 만든다 (쇼츠 소재용).

실행:  python report.py                 (오늘 기준)
       python report.py --as-of 2026-12-10 --months 3

만드는 파일 (엑셀에서 바로 열리는 UTF-8 BOM CSV):
  complex_summary.csv   단지별: 최근 3개월 거래 건수, 평균 ㎡당 가격, 전세가율, 수집기간 최고가
  dong_summary.csv      동별 같은 내용
  record_highs.csv      신고가 거래 (이번 달 + 지난달 계약분, 같은 단지·같은 면적의 과거 최고가와 비교)
  monthly_trend.csv     구별·월별 거래량과 평균 ㎡당 가격
  cancelled_recent.csv  최근 해제(취소)된 거래
  summary.json          위 내용을 요약 (Claude에게 그대로 붙여넣는 용도)

주의: '신고가'는 data.db에 들어 있는 기간(기본 36개월) 안에서의 최고가 갱신입니다.
"""
from __future__ import annotations

import argparse
import csv
import datetime as dt
import json
import sqlite3
import statistics
import sys
from collections import defaultdict
from pathlib import Path

from common import BASE_DIR, connect, load_config, region_name, setup_console

PYEONG = 3.3058
PTYPE_LABEL = {"apt": "아파트", "rh": "연립다세대", "offi": "오피스텔"}


def months_ago(d: dt.date, n: int) -> dt.date:
    y, m = d.year, d.month - n
    while m <= 0:
        y, m = y - 1, m + 12
    day = min(d.day, [31, 29 if y % 4 == 0 and (y % 100 != 0 or y % 400 == 0) else 28, 31, 30, 31, 30,
                      31, 31, 30, 31, 30, 31][m - 1])
    return dt.date(y, m, day)


def parse_cancel_date(s: str) -> str:
    """'24.07.30' / '2024-07-30' / '20240730' → '2024-07-30' (못 읽으면 빈 문자열)"""
    s = (s or "").strip()
    digits = "".join(ch for ch in s if ch.isdigit())
    try:
        if len(digits) == 6:
            return dt.date(2000 + int(digits[:2]), int(digits[2:4]), int(digits[4:])).isoformat()
        if len(digits) == 8:
            return dt.date(int(digits[:4]), int(digits[4:6]), int(digits[6:])).isoformat()
    except ValueError:
        pass
    return ""


def table_exists(conn: sqlite3.Connection, name: str) -> bool:
    return conn.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", (name,)).fetchone() is not None


def avg(xs):
    xs = [x for x in xs if x is not None]
    return sum(xs) / len(xs) if xs else None


def r1(x, n=1):
    return None if x is None else round(x, n)


def eok(manwon) -> str:
    """만원 → '12억 3,000만' 같은 읽기 쉬운 글자."""
    if manwon is None:
        return ""
    manwon = int(round(manwon))
    e, m = divmod(manwon, 10000)
    if e and m:
        return f"{e}억 {m:,}만"
    if e:
        return f"{e}억"
    return f"{m:,}만"


def load(conn: sqlite3.Connection, lawd_cds: list[str]):
    q = ",".join("?" * len(lawd_cds))
    trades = [dict(r) for r in conn.execute(
        f"SELECT * FROM trades WHERE is_stale=0 AND deal_date IS NOT NULL AND lawd_cd IN ({q})", lawd_cds)]
    rents = [dict(r) for r in conn.execute(
        f"SELECT * FROM rents WHERE is_stale=0 AND deal_date IS NOT NULL AND lawd_cd IN ({q})", lawd_cds)]
    return trades, rents


def per_m2(amount, area):
    if not amount or not area or area <= 0:
        return None
    return amount / area


def summarize_group(trades: list[dict], rents: list[dict], start3: str, start12: str, as_of: str) -> dict:
    """한 묶음(단지 또는 동)의 지표."""
    t3 = [t for t in trades if start3 <= t["deal_date"] <= as_of]
    t12 = [t for t in trades if start12 <= t["deal_date"] <= as_of]
    j3 = [r for r in rents if r["rent_type"] == "전세" and start3 <= r["deal_date"] <= as_of]
    j12 = [r for r in rents if r["rent_type"] == "전세" and start12 <= r["deal_date"] <= as_of]
    w3 = [r for r in rents if r["rent_type"] == "월세" and start3 <= r["deal_date"] <= as_of]
    sale3 = avg(per_m2(t["deal_amount"], t["excl_area"]) for t in t3)
    sale12 = avg(per_m2(t["deal_amount"], t["excl_area"]) for t in t12)
    je3 = avg(per_m2(r["deposit"], r["excl_area"]) for r in j3)
    je12 = avg(per_m2(r["deposit"], r["excl_area"]) for r in j12)
    best = max(trades, key=lambda t: t["deal_amount"] or 0) if trades else None
    last = max((t["deal_date"] for t in trades), default="")
    return {
        "매매건수_최근": len(t3),
        "평균_㎡당_매매가_만원": r1(sale3),
        "평균_평당_매매가_만원": r1(sale3 * PYEONG, 0) if sale3 else None,
        "최근_최고가_만원": max((t["deal_amount"] for t in t3), default=None),
        "전세건수_최근": len(j3),
        "평균_㎡당_전세가_만원": r1(je3),
        "전세가율_최근_%": r1(je3 / sale3 * 100) if sale3 and je3 else None,
        "전세가율_12개월_%": r1(je12 / sale12 * 100) if sale12 and je12 else None,
        "월세건수_최근": len(w3),
        "매매건수_12개월": len(t12),
        "매매건수_전체기간": len(trades),
        "전체기간_최고가_만원": best["deal_amount"] if best else None,
        "전체기간_최고가_계약일": best["deal_date"] if best else "",
        "마지막_매매_계약일": last,
    }


def find_record_highs(trades: list[dict], since: str, as_of: str, cfg: dict) -> list[dict]:
    """since 이후 계약 중, 같은 단지·같은 면적(㎡ 반올림)의 이전 최고가를 넘은 거래."""
    groups: dict[tuple, list[dict]] = defaultdict(list)
    for t in trades:
        if t["deal_amount"] and t["excl_area"]:
            groups[(t["property_type"], t["lawd_cd"], t["umd_nm"], t["name"], round(t["excl_area"]))].append(t)
    out = []
    for (ptype, lawd, umd, name, area), grp in groups.items():
        grp.sort(key=lambda t: (t["deal_date"], t["deal_amount"]))
        for i, t in enumerate(grp):
            if not (since <= t["deal_date"] <= as_of):
                continue
            prior = [p for p in grp[:i] if p["deal_date"] < t["deal_date"]]
            if not prior:
                continue
            pmax = max(prior, key=lambda p: p["deal_amount"])
            if t["deal_amount"] > pmax["deal_amount"]:
                diff = t["deal_amount"] - pmax["deal_amount"]
                out.append({
                    "지역": region_name(cfg, lawd), "법정동": umd, "종류": PTYPE_LABEL.get(ptype, ptype),
                    "단지명": name, "전용면적_㎡": t["excl_area"], "층": t["floor"],
                    "계약일": t["deal_date"], "거래금액_만원": t["deal_amount"], "거래금액": eok(t["deal_amount"]),
                    "이전최고가_만원": pmax["deal_amount"], "이전최고가_계약일": pmax["deal_date"],
                    "상승액_만원": diff, "상승률_%": r1(diff / pmax["deal_amount"] * 100),
                    "이전_거래건수": len(prior), "거래유형": t.get("dealing_gbn") or "",
                    "건축년도": t["build_year"],
                })
    out.sort(key=lambda r: (r["계약일"], r["상승액_만원"]), reverse=True)
    return out


def write_csv(path: Path, rows: list[dict], columns: list[str] | None = None) -> None:
    columns = columns or (list(rows[0].keys()) if rows else ["내용없음"])
    with open(path, "w", newline="", encoding="utf-8-sig") as f:
        w = csv.DictWriter(f, fieldnames=columns, extrasaction="ignore")
        w.writeheader()
        for r in rows:
            w.writerow({k: ("" if r.get(k) is None else r.get(k)) for k in columns})


def build_report(conn: sqlite3.Connection, cfg: dict, as_of: dt.date | None = None, months: int = 3,
                 out_dir: Path | None = None) -> dict:
    as_of = as_of or dt.date.today()
    out_dir = Path(out_dir or BASE_DIR / "out")
    out_dir.mkdir(parents=True, exist_ok=True)
    as_of_s = as_of.isoformat()
    start3 = months_ago(as_of, months).isoformat()
    prev3 = months_ago(as_of, months * 2).isoformat()
    start12 = months_ago(as_of, 12).isoformat()
    record_since = months_ago(as_of.replace(day=1), 1).isoformat()  # 지난달 1일부터

    all_trades, rents = load(conn, cfg["lawd_cd"])
    trades = [t for t in all_trades if not t["is_cancelled"] and t["deal_amount"]]
    cancelled = [t for t in all_trades if t["is_cancelled"]]

    # ---- 단지별
    ckey = lambda r: (r["property_type"], r["lawd_cd"], r["umd_nm"], r["name"])
    t_by, r_by = defaultdict(list), defaultdict(list)
    for t in trades:
        t_by[ckey(t)].append(t)
    for r in rents:
        r_by[ckey(r)].append(r)
    complexes = []
    for key in sorted(set(t_by) | set(r_by)):
        ptype, lawd, umd, name = key
        if not name:
            continue
        ts, rs = t_by.get(key, []), r_by.get(key, [])
        row = {"지역": region_name(cfg, lawd), "법정동": umd, "종류": PTYPE_LABEL.get(ptype, ptype), "단지명": name,
               "건축년도": next((x["build_year"] for x in ts + rs if x.get("build_year")), None)}
        row.update(summarize_group(ts, rs, start3, start12, as_of_s))
        complexes.append(row)
    complexes.sort(key=lambda r: (-r["매매건수_최근"], -(r["전세건수_최근"] or 0), r["지역"], r["단지명"]))
    write_csv(out_dir / "complex_summary.csv", complexes)

    # ---- 동별
    dkey = lambda r: (r["property_type"], r["lawd_cd"], r["umd_nm"])
    td, rd = defaultdict(list), defaultdict(list)
    for t in trades:
        td[dkey(t)].append(t)
    for r in rents:
        rd[dkey(r)].append(r)
    dongs = []
    for key in sorted(set(td) | set(rd)):
        ptype, lawd, umd = key
        row = {"지역": region_name(cfg, lawd), "법정동": umd, "종류": PTYPE_LABEL.get(ptype, ptype)}
        row.update(summarize_group(td.get(key, []), rd.get(key, []), start3, start12, as_of_s))
        dongs.append(row)
    dongs.sort(key=lambda r: (r["지역"], r["종류"], -r["매매건수_최근"]))
    write_csv(out_dir / "dong_summary.csv", dongs)

    # ---- 신고가
    records = find_record_highs(trades, record_since, as_of_s, cfg)
    write_csv(out_dir / "record_highs.csv", records, [
        "지역", "법정동", "종류", "단지명", "전용면적_㎡", "층", "계약일", "거래금액_만원", "거래금액",
        "이전최고가_만원", "이전최고가_계약일", "상승액_만원", "상승률_%", "이전_거래건수", "거래유형", "건축년도"])

    # ---- 월별 추이 (구 단위)
    trend: dict[tuple, dict] = {}
    def slot(ptype, lawd, ym):
        return trend.setdefault((ptype, lawd, ym), {"amounts": [], "pm2": [], "전세": 0, "월세": 0, "해제": 0})
    for t in trades:
        s = slot(t["property_type"], t["lawd_cd"], t["deal_date"][:7])
        s["amounts"].append(t["deal_amount"])
        p = per_m2(t["deal_amount"], t["excl_area"])
        if p:
            s["pm2"].append(p)
    for t in cancelled:
        slot(t["property_type"], t["lawd_cd"], t["deal_date"][:7])["해제"] += 1
    for r in rents:
        slot(r["property_type"], r["lawd_cd"], r["deal_date"][:7])[r["rent_type"]] += 1
    trend_rows = []
    for (ptype, lawd, ym), s in sorted(trend.items()):
        trend_rows.append({
            "지역": region_name(cfg, lawd), "종류": PTYPE_LABEL.get(ptype, ptype), "계약월": ym,
            "매매건수": len(s["amounts"]), "평균_㎡당_매매가_만원": r1(avg(s["pm2"])),
            "매매_중위가_만원": int(statistics.median(s["amounts"])) if s["amounts"] else None,
            "전세건수": s["전세"], "월세건수": s["월세"], "해제건수": s["해제"]})
    write_csv(out_dir / "monthly_trend.csv", trend_rows)

    # ---- 최근 해제
    cancel_since = months_ago(as_of, 2).isoformat()
    cancel_rows = []
    for t in cancelled:
        cdate = parse_cancel_date(t["cancel_date"])
        seen = (t.get("cancel_first_seen") or "")[:10]
        if (cdate and cdate >= cancel_since) or (not cdate and seen >= cancel_since):
            cancel_rows.append({
                "지역": region_name(cfg, t["lawd_cd"]), "법정동": t["umd_nm"],
                "종류": PTYPE_LABEL.get(t["property_type"], t["property_type"]), "단지명": t["name"],
                "전용면적_㎡": t["excl_area"], "층": t["floor"], "계약일": t["deal_date"],
                "거래금액_만원": t["deal_amount"], "거래금액": eok(t["deal_amount"]),
                "해제사유발생일": cdate or t["cancel_date"], "수집기가_해제를_처음_본_날": seen,
                "거래유형": t.get("dealing_gbn") or ""})
    cancel_rows.sort(key=lambda r: r["해제사유발생일"], reverse=True)
    write_csv(out_dir / "cancelled_recent.csv", cancel_rows, [
        "지역", "법정동", "종류", "단지명", "전용면적_㎡", "층", "계약일", "거래금액_만원", "거래금액",
        "해제사유발생일", "수집기가_해제를_처음_본_날", "거래유형"])

    # ---- 요약 JSON
    regions = []
    for lawd in cfg["lawd_cd"]:
        for ptype in ("apt", "rh", "offi"):
            ts = [t for t in trades if t["lawd_cd"] == lawd and t["property_type"] == ptype]
            cur = [t for t in ts if start3 <= t["deal_date"] <= as_of_s]
            prev = [t for t in ts if prev3 <= t["deal_date"] < start3]
            if not ts:
                continue
            a_cur = avg(per_m2(t["deal_amount"], t["excl_area"]) for t in cur)
            a_prev = avg(per_m2(t["deal_amount"], t["excl_area"]) for t in prev)
            regions.append({
                "지역": region_name(cfg, lawd), "종류": PTYPE_LABEL[ptype],
                "최근_매매건수": len(cur), "직전_같은기간_매매건수": len(prev),
                "거래량_변화_%": r1((len(cur) - len(prev)) / len(prev) * 100) if prev else None,
                "최근_평균_평당가_만원": r1(a_cur * PYEONG, 0) if a_cur else None,
                "평당가_변화_%": r1((a_cur - a_prev) / a_prev * 100) if a_cur and a_prev else None,
            })
    apt_cx = [c for c in complexes if c["종류"] == "아파트"]
    high_ratio = sorted([c for c in apt_cx if c["전세가율_12개월_%"] and c["매매건수_12개월"] >= 3],
                        key=lambda c: -c["전세가율_12개월_%"])[:15]
    ideas = []
    for r in sorted(records, key=lambda r: -r["상승액_만원"])[:5]:
        ideas.append(f"{r['지역']} {r['법정동']} {r['단지명']} {r['전용면적_㎡']:.0f}㎡ 신고가 {r['거래금액']} "
                     f"(이전 최고 {eok(r['이전최고가_만원'])}, +{eok(r['상승액_만원'])})")
    for g in regions:
        if g["거래량_변화_%"] is not None and abs(g["거래량_변화_%"]) >= 30 and g["최근_매매건수"] >= 10:
            word = "급증" if g["거래량_변화_%"] > 0 else "급감"
            ideas.append(f"{g['지역']} {g['종류']} 거래량 {word}: 최근 {months}개월 {g['최근_매매건수']}건 "
                         f"(직전 대비 {g['거래량_변화_%']:+.0f}%)")
    if cancel_rows:
        ideas.append(f"최근 2개월 해제(취소) 거래 {len(cancel_rows)}건 — 최고가 취소 사례 점검")

    summary = {
        "만든_시각": dt.datetime.now().strftime("%Y-%m-%d %H:%M"),
        "기준일": as_of_s, "최근_기간": f"{start3} ~ {as_of_s} ({months}개월)",
        "신고가_대상_계약일": f"{record_since} 이후",
        "주의": "신고가는 DB에 들어 있는 기간 안에서의 최고가 갱신. 금액 단위는 만원. 최근 1~2개월은 신고가 덜 들어와 건수가 적게 보임(계약 후 30일 안에 신고).",
        "DB": {
            "매매_건수": len(trades), "해제_건수": len(cancelled), "전월세_건수": len(rents),
            "가장_오래된_계약일": min((t["deal_date"] for t in trades), default=""),
            "가장_최근_계약일": max((t["deal_date"] for t in trades), default=""),
        },
        "지역별_요약": regions,
        "신고가_건수": len(records),
        "신고가_상위": sorted(records, key=lambda r: -r["상승액_만원"])[:30],
        "거래_많은_단지": [c for c in apt_cx if c["매매건수_최근"] > 0][:20],
        "전세가율_높은_아파트": high_ratio,
        "최근_해제_거래": cancel_rows[:30],
        "쇼츠_소재_후보": ideas,
    }
    if table_exists(conn, "applyhome_notices"):
        summary["청약_진행_예정"] = [dict(r) for r in conn.execute(
            "SELECT house_nm AS 주택명, region AS 지역, addr AS 위치, total_units AS 세대수, notice_date AS 공고일, "
            "rcept_bgn AS 접수시작, rcept_end AS 접수종료, url FROM applyhome_notices "
            "WHERE rcept_end >= ? OR rcept_end = '' ORDER BY rcept_bgn LIMIT 30", (as_of_s,))]
    with open(out_dir / "summary.json", "w", encoding="utf-8") as f:
        json.dump(summary, f, ensure_ascii=False, indent=2)
    return summary


def main(argv=None) -> int:
    setup_console()
    ap = argparse.ArgumentParser(description="data.db로 CSV·요약 JSON 만들기")
    ap.add_argument("--as-of", default=None, help="기준일 YYYY-MM-DD (기본: 오늘)")
    ap.add_argument("--months", type=int, default=3, help="'최근' 기간(개월), 기본 3")
    ap.add_argument("--out", default=None, help="저장 폴더 (기본: out)")
    ap.add_argument("--config", default=None)
    ap.add_argument("--db", default=None)
    args = ap.parse_args(argv)
    cfg = load_config(args.config)
    conn = connect(args.db)
    if not table_exists(conn, "trades"):
        print("data.db에 자료가 없습니다. 먼저 python collect.py 를 실행하세요.")
        return 1
    as_of = dt.date.fromisoformat(args.as_of) if args.as_of else None
    s = build_report(conn, cfg, as_of, args.months, Path(args.out) if args.out else None)
    print(f"기준일 {s['기준일']} · 매매 {s['DB']['매매_건수']}건 · 전월세 {s['DB']['전월세_건수']}건 · 신고가 {s['신고가_건수']}건")
    for line in s["쇼츠_소재_후보"]:
        print("  -", line)
    print(f"저장: {Path(args.out) if args.out else BASE_DIR / 'out'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
