#!/usr/bin/env python3
"""
매물 사진 쇼츠 만들기 (지평부동산 · 까치영상실 연동)

매물마다 폴더 하나:  <listing_folder>/<매물 이름>/
    사진들 (jpg/png/webp)            — 찍은 순서(파일 이름순)대로 나와요
    info.txt   (선택) 매물 정보를 자유롭게 적기 — 가격, 면적, 층, 방향, 입주일, 특징…
    음성 메모   (선택) m4a/mp3/wav — 사장님이 매물 설명을 말로 녹음하면 그 목소리가 그대로 내레이션이 돼요

만드는 것:
  1) 한 말(음성 메모) 또는 info.txt 로 Claude 가 제목·대본·끝 화면 정보를 만들고 빠진 광고 명시사항을 알려 줌
  2) 사진마다 천천히 확대/축소(켄 번스) — AI 로 없는 공간을 지어내지 않음
  3) 내레이션: 음성 메모 > edge-tts(설치돼 있으면) > 자막만
  4) 자막, 제목, 끝 화면(중개사무소 정보 + 매물 명시사항), 소리 크기 맞춤, 32MB 아래
  5) 까치영상실로 보냄 (임장 편집기와 같은 방법)

사용:  python listing.py            (한 번)
       python listing.py --watch    (계속)
설정은 imjang.py 와 같은 config.json 의 "listing" 칸.
"""
import argparse, json, shutil, subprocess, time, traceback
from pathlib import Path

import imjang as base
from imjang import log, run, probe, ff_path, find_font, srt_time, transcribe, send

PHOTO_EXT = {".jpg", ".jpeg", ".png", ".webp"}
AUDIO_EXT = {".m4a", ".mp3", ".wav", ".aac", ".ogg"}

LISTING_DEFAULT = {
    "listing_folder": "G:/내 드라이브/매물 사진",
    "channel": "지평부동산",
    "settle_seconds": 300,
    "max_photos": 12,
    "tts": "auto",                    # auto | edge-tts | none
    "tts_voice": "ko-KR-SunHiNeural",
    "bgm_file": "",                   # 저작권 문제 없는 배경음악 파일(선택)
    "bgm_volume": 0.10,
    "end_card_seconds": 4.5,
    "office": {
        "name": "지평부동산",
        "ceo": "대표 공인중개사 박현희",
        "address": "서울 은평구 은평터널로 27 DMC아트포레자이 상가동 126호",
        "phone": "02-304-8489",
        "reg_no": ""                  # 중개사무소 등록번호 — 꼭 채우세요 (광고 명시사항)
    }
}

REQUIRED_ITEMS = ["소재지", "면적", "가격", "종류", "거래 형태", "총 층수", "사용승인일", "방향",
                  "방·욕실 수", "입주가능일", "주차대수", "관리비", "위반건축물 여부"]


def load():
    cfg = base.load_config()
    lc = json.loads(json.dumps(LISTING_DEFAULT))
    for k, v in cfg.get("listing", {}).items():
        if isinstance(v, dict) and isinstance(lc.get(k), dict):
            lc[k].update(v)
        else:
            lc[k] = v
    cfg["listing"] = lc
    return cfg


def scan(cfg, state):
    lc = cfg["listing"]
    root = Path(lc["listing_folder"])
    if not root.exists():
        log("매물 사진 폴더가 없어요:", root)
        return []
    out, now = [], time.time()
    for d in sorted(p for p in root.iterdir() if p.is_dir()):
        files = [f for f in d.iterdir() if f.is_file()]
        photos = [f for f in files if f.suffix.lower() in PHOTO_EXT]
        if not photos:
            continue
        newest = max(f.stat().st_mtime for f in files)
        if now - newest < lc["settle_seconds"]:
            continue
        key = f"listing|{d.as_posix()}|{len(files)}|{int(newest)}"
        if key in state.data["done"]:
            continue
        out.append((d, key))
    return out


def ask_claude(cfg, name, info, said):
    """제목·대본 줄·끝 화면 정보·빠진 명시사항."""
    fallback_lines = [l.strip() for l in (said or info).replace("\r", "").split("\n") if l.strip()][:8]
    res = {"title": name[:22], "lines": fallback_lines or [name], "card": [], "missing": list(REQUIRED_ITEMS)}
    if not cfg.get("ai_title", True):
        return res
    prompt = (
        "공인중개사가 올릴 매물 소개 유튜브 쇼츠 대본을 써 줘. 아래 자료에 있는 사실만 쓰고, 없는 것은 지어내지 마.\n"
        "과장·단정 금지('무조건', '최고', '오를 수밖에', '급매' 같은 근거 없는 말), 가격은 자료에 적힌 하나의 값만.\n"
        f"광고 명시사항 항목: {', '.join(REQUIRED_ITEMS)}. 자료에 없는 항목은 missing 에 넣어.\n"
        "도구는 쓰지 말고 JSON 한 줄만 출력: {\"title\": 22자 이내, \"lines\": [내레이션 문장 5~8개, 각 25자 안팎], "
        "\"card\": [\"항목: 값\" 형태로 자료에 있는 명시사항], \"missing\": [빠진 항목]}\n\n"
        f"매물 이름: {name}\n정보 메모:\n{info[:3000]}\n\n사장님이 말한 설명(음성 인식):\n{said[:3000]}"
    )
    exe = shutil.which(cfg["send"]["claude_command"]) or cfg["send"]["claude_command"]
    try:
        r = subprocess.run([exe, "-p"], input=prompt, capture_output=True, text=True, encoding="utf-8",
                           errors="replace", timeout=240)
        t = r.stdout
        j = json.loads(t[t.index("{"): t.rindex("}") + 1])
        for k in res:
            if j.get(k):
                res[k] = j[k]
        res["title"] = str(res["title"])[:30]
        res["lines"] = [str(x) for x in res["lines"]][:10]
        res["card"] = [str(x) for x in res["card"]][:12]
        res["missing"] = [str(x) for x in res["missing"]]
    except Exception as e:
        log("  AI 대본 만들기 실패, 메모를 그대로 씀:", str(e)[:120])
    return res


def tts_lines(cfg, lines, job):
    """edge-tts 로 줄마다 음성 → [(파일, 길이)]. 안 되면 None."""
    lc = cfg["listing"]
    if lc["tts"] == "none":
        return None
    exe = shutil.which("edge-tts")
    if not exe:
        if lc["tts"] == "edge-tts":
            log("  edge-tts 가 없어요 (pip install edge-tts). 자막만으로 만들어요")
        return None
    out = []
    for i, line in enumerate(lines):
        f = job / f"tts{i:02d}.mp3"
        try:
            subprocess.run([exe, "--voice", lc["tts_voice"], "--text", line, "--write-media", str(f)],
                           capture_output=True, timeout=60, check=True)
            out.append((f, probe(cfg, f)[0]))
        except Exception as e:
            log("  음성 만들기 실패, 자막만으로:", str(e)[:100])
            return None
    return out


def kenburns(cfg, photo, seconds, out, n):
    frames = max(int(seconds * 30), 30)
    zoom = (f"zoompan=z='min(1+0.10*on/{frames},1.10)'" if n % 2 == 0
            else f"zoompan=z='max(1.10-0.10*on/{frames},1.0)'")
    vf = ("[0:v]scale=1080:1920:force_original_aspect_ratio=increase,crop=1080:1920,boxblur=24:2,setsar=1[bg];"
          "[0:v]scale=1080:1920:force_original_aspect_ratio=decrease,setsar=1[fg];"
          "[bg][fg]overlay=(W-w)/2:(H-h)/2,scale=2160:3840,"
          f"{zoom}:x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d={frames}:s=1080x1920:fps=30,format=yuv420p[v]")
    run([cfg["ffmpeg"], "-y", "-loglevel", "error", "-i", str(photo), "-filter_complex", vf, "-map", "[v]",
         "-frames:v", str(frames), "-c:v", "libx264", "-preset", "veryfast", "-crf", "20", str(out)])


def end_card(cfg, card_lines, seconds, out, font):
    office = cfg["listing"]["office"]
    lines = [office["name"], office["ceo"], office["address"], f"전화 {office['phone']}"]
    lines.append(f"등록번호 {office['reg_no']}" if office.get("reg_no") else "등록번호 (입력 필요)")
    lines.append("")
    lines += card_lines[:9]
    wrapped = []
    for l in lines:                     # 긴 줄은 띄어쓰기에서 나눔 (화면 폭 약 22자)
        while len(l) > 22:
            cut = l.rfind(" ", 0, 22)
            cut = cut if cut > 8 else 22
            wrapped.append(l[:cut].rstrip())
            l = "   " + l[cut:].lstrip()
        wrapped.append(l)
    txt = out.with_suffix(".txt")
    txt.write_text("\n".join(wrapped), encoding="utf-8")
    draw = (f"drawtext=fontfile='{ff_path(font)}':textfile='{txt.name}':fontsize=40:line_spacing=18:"
            "fontcolor=white:x=90:y=(h-th)/2") if font else "null"
    run([cfg["ffmpeg"], "-y", "-loglevel", "error", "-f", "lavfi", "-i",
         f"color=c=0x1f1b16:s=1080x1920:d={seconds}:r=30", "-vf", f"{draw},format=yuv420p",
         "-c:v", "libx264", "-preset", "veryfast", "-crf", "20", str(out)], cwd=str(out.parent))


def make(cfg, folder, job):
    lc = cfg["listing"]
    job.mkdir(parents=True, exist_ok=True)
    files = sorted(f for f in folder.iterdir() if f.is_file())
    photos = [f for f in files if f.suffix.lower() in PHOTO_EXT][: lc["max_photos"]]
    memo = next((f for f in files if f.suffix.lower() in AUDIO_EXT), None)
    info_f = folder / "info.txt"
    info = info_f.read_text(encoding="utf-8", errors="replace") if info_f.exists() else ""

    segs = []
    if memo:
        try:
            segs = transcribe(cfg, memo, Path(cfg["work_folder"]) / "transcripts") or []
        except Exception as e:
            log("  음성 메모 인식 실패:", str(e)[:120])
    said = " ".join(t for _, _, t in segs)
    plan = ask_claude(cfg, folder.name, info, said)
    if plan["missing"]:
        log("  빠진 광고 명시사항:", ", ".join(plan["missing"]))

    max_body = cfg["max_seconds"] - lc["end_card_seconds"]
    subs, audio = [], None
    if memo:                                   # 사장님 목소리 그대로
        body = min(probe(cfg, memo)[0], max_body)
        audio = memo
        subs = [(a, min(b, body), t) for a, b, t in segs if a < body]
    else:
        voice = tts_lines(cfg, plan["lines"], job)
        if voice:
            lst = job / "tts.txt"
            lst.write_text("".join(f"file '{f.name}'\n" for f, _ in voice), encoding="utf-8")
            audio = job / "voice.m4a"
            run([cfg["ffmpeg"], "-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", str(lst),
                 "-c:a", "aac", "-b:a", "160k", str(audio)])
            t = 0.0
            for (f, d), line in zip(voice, plan["lines"]):
                subs.append((t, t + d, line))
                t += d
            body = min(t + 0.8, max_body)
        else:                                  # 자막만: 줄마다 2.8초
            t = 0.0
            for line in plan["lines"]:
                subs.append((t, t + 2.8, line))
                t += 2.8
            body = min(max(t, len(photos) * 2.5), max_body)

    each = body / len(photos)
    parts = []
    for n, ph in enumerate(photos):
        p = job / f"ph{n:02d}.mp4"
        kenburns(cfg, ph, each, p, n)
        parts.append(p)
    log(f"  사진 {len(photos)}장 × {each:.1f}초")
    font = find_font(cfg)
    card = job / "card.mp4"
    end_card(cfg, plan["card"], lc["end_card_seconds"], card, font)
    parts.append(card)
    lst = job / "parts.txt"
    lst.write_text("".join(f"file '{p.name}'\n" for p in parts), encoding="utf-8")
    silent = job / "silent.mp4"
    run([cfg["ffmpeg"], "-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", str(lst),
         "-c", "copy", str(silent)])
    total = probe(cfg, silent)[0]

    draw = []
    if subs and cfg.get("subtitles", True):
        srt = job / "subs.srt"
        srt.write_text("".join(f"{i+1}\n{srt_time(a)} --> {srt_time(b)}\n{t}\n\n" for i, (a, b, t) in enumerate(subs)),
                       encoding="utf-8")
        style = (f"FontName={cfg['sub_font_name']},FontSize=13,Bold=1,PrimaryColour=&H00FFFFFF,"
                 "OutlineColour=&H00000000,BorderStyle=1,Outline=2,Shadow=0,Alignment=2,MarginV=48")
        draw.append(f"subtitles='{srt.name}':force_style='{style}'")
    if font:
        (job / "title.txt").write_text(plan["title"], encoding="utf-8")
        draw.append(f"drawtext=fontfile='{ff_path(font)}':textfile='title.txt':fontsize=66:"
                    f"fontcolor=white:borderw=5:bordercolor=black@0.85:x=(w-tw)/2:y=170:enable='lt(t,{body:.2f})'")
        (job / "brand.txt").write_text(f"{lc['office']['name']} {lc['office']['phone']}", encoding="utf-8")
        draw.append(f"drawtext=fontfile='{ff_path(font)}':textfile='brand.txt':fontsize=40:"
                    f"fontcolor=white:borderw=3:bordercolor=black@0.8:x=(w-tw)/2:y=h-150:enable='lt(t,{body:.2f})'")

    cmd = [cfg["ffmpeg"], "-y", "-loglevel", "error", "-i", str(silent)]
    ins = 1
    amix = []
    if audio:
        cmd += ["-i", str(audio)]
        amix.append(f"[{ins}:a]atrim=0:{body:.2f},loudnorm=I=-14:TP=-1.5:LRA=11[va]")
        ins += 1
    if lc.get("bgm_file") and Path(lc["bgm_file"]).exists():
        cmd += ["-stream_loop", "-1", "-i", lc["bgm_file"]]
        amix.append(f"[{ins}:a]atrim=0:{total:.2f},volume={lc['bgm_volume']}[bg]")
        ins += 1
    if not amix:
        cmd += ["-f", "lavfi", "-t", f"{total:.2f}", "-i", "anullsrc=r=48000:cl=stereo"]
        fc, amap = "", "1:a"
    else:
        labels = [x.split("]")[-1].strip("[") for x in amix]
        fc = ";".join(amix) + ";" + "".join(f"[{l}]" for l in labels) + \
             f"amix=inputs={len(labels)}:duration=longest:normalize=0,apad,atrim=0:{total:.2f}[a]"
        amap = "[a]"
    if draw:
        fc = (fc + ";" if fc else "") + "[0:v]" + ",".join(draw) + "[v]"
        vmap = "[v]"
    else:
        vmap = "0:v"
    if fc:
        cmd += ["-filter_complex", fc]
    final = job / "short.mp4"
    cmd += ["-map", vmap, "-map", amap, "-c:v", "libx264", "-preset", "medium", "-crf", "23",
            "-c:a", "aac", "-b:a", "128k", "-ar", "48000", "-t", f"{total:.2f}", "-movflags", "+faststart", str(final)]
    run(cmd, cwd=str(job))
    for p in parts + [silent, lst]:
        p.unlink(missing_ok=True)
    return final, total, plan, said


def cycle(cfg, state):
    work = Path(cfg["work_folder"])
    outbox, sent = work / "outbox", work / "sent"
    outbox.mkdir(parents=True, exist_ok=True)
    sent.mkdir(parents=True, exist_ok=True)
    for folder, key in scan(cfg, state):
        job_id = "listing-" + time.strftime("%y%m%d-%H%M%S")
        job = outbox / job_id
        log(f"매물 사진 → 쇼츠: {folder.name} ({job_id})")
        try:
            final, total, plan, said = make(cfg, folder, job)
        except Exception as e:
            log("  만들기 실패:", str(e)[:400])
            job.mkdir(parents=True, exist_ok=True)
            (job / "error.log").write_text(traceback.format_exc(), encoding="utf-8")
            state.data["done"][key] = job_id + " (실패)"
            state.save()
            continue
        note = "명시사항 빠짐: " + ", ".join(plan["missing"]) if plan["missing"] else "명시사항 모두 있음"
        meta = {"id": job_id, "title": plan["title"], "place": folder.name, "desc": " / ".join(plan["lines"])[:300],
                "said": said[:2000], "ch": cfg["listing"]["channel"], "seconds": round(total, 1),
                "mb": round(final.stat().st_size / 1e6, 1), "sources": [str(folder)], "missing": plan["missing"]}
        (job / "meta.json").write_text(json.dumps(meta, ensure_ascii=False, indent=1), encoding="utf-8")
        state.data["done"][key] = job_id
        state.save()
        log(f"  끝: '{meta['title']}' {meta['seconds']}초 {meta['mb']}MB · {note}")
        if send(cfg, job, meta):
            (job / "meta.json").write_text(json.dumps(meta, ensure_ascii=False, indent=1), encoding="utf-8")
            shutil.move(str(job), str(sent / job.name))


def main():
    ap = argparse.ArgumentParser(description="매물 사진 쇼츠 만들기")
    ap.add_argument("--watch", action="store_true")
    a = ap.parse_args()
    cfg = load()
    for exe in (cfg["ffmpeg"], cfg["ffprobe"]):
        if not shutil.which(exe) and not Path(exe).exists():
            raise SystemExit(f"{exe} 를 찾을 수 없어요. ffmpeg 를 설치하거나 config.json 에 경로를 적어 주세요.")
    work = Path(cfg["work_folder"])
    work.mkdir(parents=True, exist_ok=True)
    state = base.State(work / "state.json")
    log("매물 사진 쇼츠 시작. 폴더:", cfg["listing"]["listing_folder"])
    while True:
        try:
            cycle(cfg, state)
        except Exception:
            log("오류:", traceback.format_exc()[-800:])
        if not a.watch:
            break
        time.sleep(cfg["interval_seconds"])


if __name__ == "__main__":
    main()
