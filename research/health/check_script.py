#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""건강 쇼츠 대본 금지 표현 검사기 (표준 라이브러리만 사용).

사용법
  python3 check_script.py 대본.txt            # 대본 검사
  python3 check_script.py 대본.txt --desc      # 설명란 필수 고지 문구도 함께 검사
  python3 check_script.py 대본.txt --json      # 결과를 JSON으로 출력
  python3 check_script.py --selftest           # 자체 점검

종료 코드
  0 = 차단(block) 표현 없음   1 = 차단 표현 있음(승인 불가)   2 = 사용법/파일 오류

규칙
  - 규칙은 같은 폴더의 banned_phrases.json 에서 읽는다.
  - 건강기능식품 라벨의 인정 문구를 그대로 인용한 줄에는 [라벨인용] 을 붙인다.
    그 줄의 차단 표현은 '검토'로 낮춰지고, 사람이 라벨 원문과 대조해야 한다.
  - 이 검사기는 낱말만 본다. 통과해도 합법이라는 뜻이 아니다.
    영상·썸네일·자막·AI 캐릭터 외형까지 포함한 전체 인상은 사람이 판단한다.
"""
import json
import os
import re
import sys
import unicodedata

HERE = os.path.dirname(os.path.abspath(__file__))
RULES_PATH = os.path.join(HERE, "banned_phrases.json")
LABEL_TAG = "[라벨인용]"
ZERO_WIDTH = dict.fromkeys(map(ord, "​‌‍⁠﻿"))

# --desc 옵션에서 확인하는 필수 고지(하나라도 맞으면 통과)
REQUIRED = [
    ("수수료 고지", r"쿠팡\s*파트너스\s*활동의\s*일환으로[^.\n]{0,30}수수료를\s*제공받"),
    ("의학적 조언 아님", r"의학적\s*(?:조언|진단|치료)[^.\n]{0,20}(?:아닙니다|아님|대신하지)"),
    ("AI 제작 표시", r"(?:AI|인공지능)[^.\n]{0,20}(?:제작|생성|활용|사용|가상\s*인물)"),
    ("전문가 상담 안내", r"(?:의사|약사|의료기관|전문가)[^.\n]{0,15}(?:상의|상담)"),
]


def load_rules(path=RULES_PATH):
    with open(path, encoding="utf-8") as f:
        rules = json.load(f)
    for i, r in enumerate(rules, 1):
        r["id"] = i
        r["_re"] = re.compile(r["pattern"])
    return rules


def normalize(line):
    return unicodedata.normalize("NFKC", line).translate(ZERO_WIDTH)


def scan(text, rules):
    hits = []
    for n, raw in enumerate(text.splitlines(), 1):
        line = normalize(raw)
        if not line.strip():
            continue
        quoted = LABEL_TAG in line
        for r in rules:
            for m in r["_re"].finditer(line):
                sev = r.get("severity", "block")
                note = ""
                if quoted and sev == "block":
                    sev, note = "review", "라벨 인용 표시됨: 라벨 원문과 토씨까지 대조할 것"
                hits.append({
                    "line": n, "match": m.group(0), "severity": sev, "rule": r["id"],
                    "category": r.get("category", ""), "why": r["why"],
                    "suggest": r["suggest"], "note": note, "text": raw.strip(),
                })
    return hits


def check_required(text):
    t = normalize(text)
    return [name for name, pat in REQUIRED if not re.search(pat, t)]


def report(hits, missing=None, out=sys.stdout):
    w = out.write
    blocks = [h for h in hits if h["severity"] == "block"]
    reviews = [h for h in hits if h["severity"] != "block"]
    for title, group in (("차단(승인 불가)", blocks), ("검토(사람 확인)", reviews)):
        w("\n== %s: %d건 ==\n" % (title, len(group)))
        for h in group:
            w("  %d행 [%s] \"%s\"\n" % (h["line"], h["category"], h["match"]))
            w("      문장: %s\n" % h["text"][:80])
            w("      이유: %s\n" % h["why"])
            w("      대체: %s\n" % h["suggest"])
            if h["note"]:
                w("      참고: %s\n" % h["note"])
    if missing is not None:
        w("\n== 필수 고지 누락: %d건 ==\n" % len(missing))
        for name in missing:
            w("  - %s\n" % name)
    ok = not blocks and not missing
    w("\n결과: %s (차단 %d, 검토 %d%s)\n" % (
        "통과. 단, 전체 인상은 사람이 판단" if ok else "승인 불가",
        len(blocks), len(reviews),
        "" if missing is None else ", 고지 누락 %d" % len(missing)))
    return ok


SAFE = """이 제품은 국내산 도라지를 우린 액상차입니다. 1포 80ml, 당류 0g으로 표시되어 있습니다.
가격은 2026-12-10 판매 페이지 표시 기준 30포 19,900원입니다.
알약 크기가 작은 편이고, 저는 아침에 물과 함께 먹고 있습니다.
섭취량과 방법은 제품 라벨의 표시를 따르세요.
질환이 있거나 약을 드시는 분은 섭취 전 의사·약사와 상의하세요.
유산균 보장균수는 라벨에 100억 CFU로 적혀 있습니다.
이 영상은 쿠팡 파트너스 활동의 일환으로, 이에 따른 일정액의 수수료를 제공받습니다.
이 영상은 의학적 조언이 아닙니다. AI 도구를 활용해 제작했고 화면의 인물은 가상 인물입니다.
"""

BAD = """혈압을 낮춘다고 소문난 양파즙, 의사들이 절대 안 알려주는 비밀!
먹었더니 3일 만에 뱃살이 쭉 빠졌어요. 부작용 전혀 없고 효과 100% 보장.
혈압약 끊어도 됩니다. 댓글로 증상 남겨주시면 상담해 드려요.
혈압 관리에 관심 있는 분들이 찾는 차, 광고 아님 내돈내산.
"""


def selftest():
    rules = load_rules()
    fail = []
    for r in rules:
        ex = r.get("example")
        if ex and not any(h["rule"] == r["id"] for h in scan(ex, rules)):
            fail.append("규칙 %d: 예시 '%s' 를 잡지 못함" % (r["id"], ex))
    safe_blocks = [h for h in scan(SAFE, rules) if h["severity"] == "block"]
    for h in safe_blocks:
        fail.append("안전 문장 오탐: %d행 '%s' (규칙 %d)" % (h["line"], h["match"], h["rule"]))
    if check_required(SAFE):
        fail.append("안전 문장에서 필수 고지 인식 실패: %s" % check_required(SAFE))
    bad_hits = scan(BAD, rules)
    bad_lines = {h["line"] for h in bad_hits if h["severity"] == "block"}
    if bad_lines != {1, 2, 3, 4}:
        fail.append("위반 예문 4행 중 차단된 행: %s" % sorted(bad_lines))
    if len(check_required(BAD)) != len(REQUIRED):
        fail.append("위반 예문에서 고지 누락을 전부 잡지 못함")
    quoted = scan(LABEL_TAG + " '높은 혈압 감소에 도움을 줄 수 있음'", rules)
    if not quoted or any(h["severity"] == "block" for h in quoted):
        fail.append("[라벨인용] 줄이 검토로 낮춰지지 않음")
    print("규칙 %d개, 예시 %d개 점검" % (len(rules), sum(1 for r in rules if r.get("example"))))
    print("안전 예문 차단 %d건, 위반 예문 차단 %d건(행 %s)" % (
        len(safe_blocks), sum(1 for h in bad_hits if h["severity"] == "block"), sorted(bad_lines)))
    if fail:
        print("자체 점검 실패 %d건" % len(fail))
        for f in fail:
            print("  - " + f)
        return 1
    print("자체 점검 통과")
    return 0


def main(argv):
    args = [a for a in argv if not a.startswith("--")]
    flags = {a for a in argv if a.startswith("--")}
    if "--selftest" in flags:
        return selftest()
    if len(args) != 1 or flags - {"--desc", "--json"}:
        sys.stderr.write(__doc__)
        return 2
    try:
        with open(args[0], encoding="utf-8-sig") as f:
            text = f.read()
        rules = load_rules()
    except (OSError, ValueError) as e:
        sys.stderr.write("오류: %s\n" % e)
        return 2
    hits = scan(text, rules)
    missing = check_required(text) if "--desc" in flags else None
    blocked = any(h["severity"] == "block" for h in hits) or bool(missing)
    if "--json" in flags:
        json.dump({"blocked": blocked, "missing": missing, "hits": hits},
                  sys.stdout, ensure_ascii=False, indent=1)
        sys.stdout.write("\n")
    else:
        report(hits, missing)
    return 1 if blocked else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
