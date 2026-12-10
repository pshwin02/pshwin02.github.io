#!/usr/bin/env python3
"""
임장 영상 자동 편집기 (지평부동산 · 까치영상실 연동)

폰으로 찍은 임장 영상이 구글 드라이브(또는 원드라이브) 폴더에 올라오면
  1) 같은 현장에서 연달아 찍은 클립을 하나로 묶고
  2) 찍으면서 한 말을 글로 바꿔서(Whisper) — 처음 설명·끝 멘트는 꼭 살리고 중간 장면은 골고루 골라 1분 안으로
  3) 세로 쇼츠(1080x1920)로 편집하고 (가로 영상은 흐린 배경 위에 얹음), 말한 내용은 자막으로
  4) 한 말로 제목·장소·설명을 만들고(Claude Code), 지평부동산 표시를 넣고, 소리 크기 맞추고, 32MB 아래로
  5) 까치영상실(지평 컴퍼니 '영상 검수')로 보냅니다 — 컴퓨터의 Claude Code 사용.

필요한 것: Python 3.8+, ffmpeg/ffprobe (PATH 에 있거나 config 에 경로),
          음성 인식은 pip install faster-whisper (없으면 말 없이 고르게 잘라 편집)
사용:  python imjang.py            (한 번 확인)
       python imjang.py --watch    (계속 지켜보기)
설정:  같은 폴더의 config.json (처음 실행하면 기본값으로 만들어 줌)
"""
import argparse, datetime, json, os, shutil, subprocess, sys, time, traceback
from pathlib import Path

HERE = Path(__file__).resolve().parent
VIDEO_EXT = {".mp4", ".mov", ".m4v", ".3gp", ".mkv"}

DEFAULT_CONFIG = {
    "watch_folder": "G:/내 드라이브/임장 촬영",
    "work_folder": str(HERE / "work"),
    "channel": "집볼레옹",
    "title_template": "{m}월 {d}일 임장",
    "brand_text": "지평부동산 02-304-8489",
    "max_seconds": 59,
    "group_gap_minutes": 20,
    "settle_seconds": 120,
    "max_mb": 30,
    "font_file": "",
    "subtitles": True,
    "sub_font_name": "Malgun Gothic",
    "whisper_model": "small",
    "ai_title": True,
    "ffmpeg": "ffmpeg",
    "ffprobe": "ffprobe",
    "interval_seconds": 60,
    "send": {
        "mode": "claude",
        "claude_command": "claude",
        "allowed_tools": "mcp__claude-artifacts__upload_asset,mcp__claude-artifacts__db_write",
        "artifact_slug": "ee420fec-2d4d-4cae-b624-f6eedadccf13",
        "artifact_title": "JIPYEONG COMPANY",
        "shared_live": "public",
        "timeout_seconds": 600
    }
}

FONT_CANDIDATES = [
    "C:/Windows/Fonts/malgunbd.ttf", "C:/Windows/Fonts/malgun.ttf",
    "/System/Library/Fonts/AppleSDGothicNeo.ttc",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/truetype/nanum/NanumGothicBold.ttf",
]


def log(*a):
    print(datetime.datetime.now().strftime("[%m/%d %H:%M:%S]"), *a, flush=True)


def load_config():
    p = HERE / "config.json"
    if not p.exists():
        p.write_text(json.dumps(DEFAULT_CONFIG, ensure_ascii=False, indent=2), encoding="utf-8")
        log("config.json 을 만들었어요. watch_folder 를 확인하고 다시 실행하세요:", p)
    cfg = json.loads(p.read_text(encoding="utf-8"))
    merged = json.loads(json.dumps(DEFAULT_CONFIG))
    for k, v in cfg.items():
        if isinstance(v, dict) and isinstance(merged.get(k), dict):
            merged[k].update(v)
        else:
            merged[k] = v
    wf = Path(merged["work_folder"])          # 상대 경로면 이 프로그램 폴더 기준으로
    merged["work_folder"] = str(wf if wf.is_absolute() else (HERE / wf).resolve())
    return merged


# ---------- 상태 ----------
class State:
    def __init__(self, path):
        self.path = path
        self.data = {"done": {}}
        if path.exists():
            self.data = json.loads(path.read_text(encoding="utf-8"))

    def key(self, f):
        st = f.stat()
        return f"{f.as_posix()}|{st.st_size}"

    def is_done(self, f):
        return self.key(f) in self.data["done"]

    def mark(self, files, job):
        for f in files:
            self.data["done"][self.key(f)] = job
        self.save()

    def save(self):
        tmp = self.path.with_suffix(".tmp")
        tmp.write_text(json.dumps(self.data, ensure_ascii=False, indent=1), encoding="utf-8")
        tmp.replace(self.path)


# ---------- ffmpeg 도우미 ----------
def run(cmd, **kw):
    r = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", **kw)
    if r.returncode != 0:
        raise RuntimeError(f"명령 실패: {' '.join(map(str, cmd[:3]))} ...\n{r.stderr[-1500:]}")
    return r.stdout


def probe(cfg, f):
    out = run([cfg["ffprobe"], "-v", "error", "-show_entries", "format=duration:stream=codec_type",
               "-of", "json", str(f)])
    j = json.loads(out)
    dur = float(j.get("format", {}).get("duration") or 0)
    has_audio = any(s.get("codec_type") == "audio" for s in j.get("streams", []))
    has_video = any(s.get("codec_type") == "video" for s in j.get("streams", []))
    return dur, has_audio, has_video


def ff_path(p):
    """ffmpeg 필터 안에서 쓸 경로 (윈도 C: 의 콜론 처리)"""
    return str(p).replace("\\", "/").replace(":", "\\:").replace("'", "\\'")


def find_font(cfg):
    if cfg.get("font_file") and Path(cfg["font_file"]).exists():
        return cfg["font_file"]
    for c in FONT_CANDIDATES:
        if Path(c).exists():
            return c
    return ""


def share_seconds(durs, total):
    """클립들 길이를 합쳐 total 초 안에 들도록 고르게 나눔 (짧은 클립은 통째로)."""
    if sum(durs) <= total:
        return list(durs)
    order = sorted(range(len(durs)), key=lambda i: durs[i])
    out, left = [0.0] * len(durs), total
    for n, i in enumerate(order):
        give = min(durs[i], left / (len(durs) - n))
        out[i] = give
        left -= give
    return out


# ---------- 음성 인식 ----------
_WHISPER = None


def transcribe(cfg, f, cache_dir):
    """[(start, end, text)] — 결과는 work/transcripts 에 저장해 다시 쓰지 않음."""
    cache_dir.mkdir(parents=True, exist_ok=True)
    st = f.stat()
    key = "".join(c if c.isalnum() else "_" for c in f"{f.stem}_{st.st_size}")[:120]
    cp = cache_dir / f"{key}.json"
    if cp.exists():
        return [tuple(x) for x in json.loads(cp.read_text(encoding="utf-8"))]
    global _WHISPER
    try:
        from faster_whisper import WhisperModel
    except ImportError:
        return None
    if _WHISPER is None:
        log(f"  음성 인식 모델 불러오는 중 ({cfg['whisper_model']}) — 처음 한 번은 오래 걸려요")
        _WHISPER = WhisperModel(cfg["whisper_model"], device="auto", compute_type="int8")
    segs, _ = _WHISPER.transcribe(str(f), language="ko", vad_filter=True)
    out = [(round(s.start, 2), round(s.end, 2), s.text.strip()) for s in segs if s.text.strip()]
    cp.write_text(json.dumps(out, ensure_ascii=False), encoding="utf-8")
    return out


def plan_clip(d, segs, budget, piece=3.0, pad=0.3):
    """한 클립에서 쓸 구간 [(시작, 길이)]. 처음 설명·끝 멘트를 살리고 중간은 고르게."""
    if d <= budget + 0.5:
        return [(0.0, d)]
    segs = segs or []
    intro_end = 0.0
    for a, b, _ in segs:
        if a < d * 0.35:
            intro_end = max(intro_end, min(b + pad, d))
    outro_start = d
    for a, b, _ in segs:
        if b > d * 0.65 and a > intro_end:
            outro_start = min(outro_start, max(a - pad, 0))
    intro = min(intro_end, budget * 0.5)
    outro = min(d - outro_start, budget * 0.3)
    outro_start = d - outro
    mid_a, mid_b = intro, outro_start
    left = budget - intro - outro
    out = [(0.0, intro)] if intro > 0.5 else []
    if left >= 1 and mid_b - mid_a > 1:
        k = max(1, int(left // piece))
        each = left / k
        span = mid_b - mid_a
        for i in range(k):
            st = mid_a + (span - each) * (i + 0.5) / k if k > 1 else mid_a + (span - each) / 2
            out.append((round(st, 2), round(min(each, span), 2)))
    if outro > 0.5:
        out.append((round(outro_start, 2), round(outro, 2)))
    return out


def srt_time(t):
    ms = int(round(t * 1000))
    return f"{ms//3600000:02d}:{ms//60000%60:02d}:{ms//1000%60:02d},{ms%1000:03d}"


def ai_title(cfg, said, fallback):
    """찍으면서 한 말로 제목·장소·설명 만들기 (Claude Code). 안 되면 fallback."""
    res = {"title": fallback, "place": "", "desc": ""}
    if not said.strip():
        return res
    first = said.strip().split("\n")[0][:30].strip(" .,")
    if first:
        res["title"] = first
    if not cfg.get("ai_title"):
        return res
    prompt = ("부동산 임장 영상을 찍으면서 한 말이야(음성 인식이라 틀린 글자가 있을 수 있어).\n"
              "이걸로 유튜브 쇼츠용 제목(22자 이내, 과장·가격 단정 없이), 장소 이름, 설명 2줄을 만들어.\n"
              "도구는 쓰지 말고 JSON 한 줄만 출력해: {\"title\":..., \"place\":..., \"desc\":...}\n\n" + said[:3000])
    exe = shutil.which(cfg["send"]["claude_command"]) or cfg["send"]["claude_command"]
    try:
        r = subprocess.run([exe, "-p"], input=prompt, capture_output=True, text=True, encoding="utf-8",
                           errors="replace", timeout=180)
        txt = r.stdout
        j = json.loads(txt[txt.index("{"): txt.rindex("}") + 1])
        for k in res:
            if isinstance(j.get(k), str) and j[k].strip():
                res[k] = j[k].strip()[:200]
    except Exception as e:
        log("  AI 제목 만들기 실패, 한 말 첫 줄로 씀:", str(e)[:100])
    return res


# ---------- 찾기·묶기 ----------
def scan(cfg, state):
    root = Path(cfg["watch_folder"])
    if not root.exists():
        log("지켜볼 폴더가 없어요:", root)
        return []
    now = time.time()
    files = []
    for f in root.rglob("*"):
        if f.is_file() and f.suffix.lower() in VIDEO_EXT and not f.name.startswith("."):
            try:
                if now - f.stat().st_mtime < cfg["settle_seconds"] or state.is_done(f):
                    continue
            except OSError:
                continue
            files.append(f)
    # 폴더별로, 찍은 시각 순으로 묶기
    groups, gap = [], cfg["group_gap_minutes"] * 60
    by_dir = {}
    for f in files:
        by_dir.setdefault(f.parent, []).append(f)
    for d, fs in by_dir.items():
        fs.sort(key=lambda x: x.stat().st_mtime)
        cur = [fs[0]]
        for f in fs[1:]:
            if f.stat().st_mtime - cur[-1].stat().st_mtime <= gap:
                cur.append(f)
            else:
                groups.append(cur)
                cur = [f]
        groups.append(cur)
    # 마지막 클립 뒤로 group_gap 이 지나야 촬영이 끝난 것으로 봄
    return [g for g in groups if now - g[-1].stat().st_mtime >= gap]


def title_for(cfg, group):
    root = Path(cfg["watch_folder"])
    parent = group[0].parent
    if parent != root:
        return f"{parent.name} 임장"
    t = datetime.datetime.fromtimestamp(group[0].stat().st_mtime)
    return cfg["title_template"].format(m=t.month, d=t.day, y=t.year)


# ---------- 편집 ----------
def edit(cfg, group, job_dir, fallback_title):
    job_dir.mkdir(parents=True, exist_ok=True)
    tdir = Path(cfg["work_folder"]) / "transcripts"
    infos = []
    for f in group:
        try:
            d, a, v = probe(cfg, f)
        except Exception as e:
            log("  읽을 수 없는 파일, 건너뜀:", f.name, str(e)[:120])
            continue
        if v and d >= 1:
            segs = None
            if a:
                try:
                    segs = transcribe(cfg, f, tdir)
                except Exception as e:
                    log("  음성 인식 실패, 말 없이 진행:", str(e)[:120])
            infos.append((f, d, a, segs or []))
    if not infos:
        raise RuntimeError("쓸 수 있는 영상이 없어요")
    if all(not s for *_, s in infos):
        log("  알아들은 말이 없어요 (faster-whisper 설치 안 됨이거나 말이 없음) — 고르게 잘라 편집")
    budgets = share_seconds([d for _, d, _, _ in infos], cfg["max_seconds"])

    vf = ("[0:v]scale=1080:1920:force_original_aspect_ratio=increase,crop=1080:1920,boxblur=24:2,setsar=1[bg];"
          "[0:v]scale=1080:1920:force_original_aspect_ratio=decrease,setsar=1[fg];"
          "[bg][fg]overlay=(W-w)/2:(H-h)/2,fps=30,format=yuv420p[v]")
    parts, subs, said, offset = [], [], [], 0.0
    for n, ((f, d, a, segs), budget) in enumerate(zip(infos, budgets)):
        said.append(" ".join(t for _, _, t in segs))
        pieces = plan_clip(d, segs, budget)
        for st, ln in pieces:
            out = job_dir / f"part{len(parts):03d}.mp4"
            cmd = [cfg["ffmpeg"], "-y", "-loglevel", "error", "-ss", f"{st:.2f}", "-t", f"{ln:.2f}", "-i", str(f)]
            if not a:
                cmd += ["-f", "lavfi", "-t", f"{ln:.2f}", "-i", "anullsrc=r=48000:cl=stereo"]
            cmd += ["-filter_complex", vf, "-map", "[v]", "-map", "0:a:0" if a else "1:a:0",
                    "-c:v", "libx264", "-preset", "veryfast", "-crf", "20",
                    "-c:a", "aac", "-ar", "48000", "-ac", "2", "-b:a", "160k", "-shortest", str(out)]
            run(cmd)
            real = probe(cfg, out)[0] or ln
            for sa, sb, tx in segs:          # 이 구간에 들어가는 말 → 자막 시간으로 옮기기
                a0, b0 = max(sa, st), min(sb, st + real)
                if b0 - a0 > 0.3:
                    subs.append((offset + a0 - st, offset + b0 - st, tx))
            parts.append(out)
            offset += real
        log(f"  클립 {n+1}/{len(infos)}: {f.name} {d:.0f}초 → {len(pieces)}구간 {sum(l for _, l in pieces):.0f}초")

    lst = job_dir / "parts.txt"
    lst.write_text("".join(f"file '{p.name}'\n" for p in parts), encoding="utf-8")
    joined = job_dir / "joined.mp4"
    run([cfg["ffmpeg"], "-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", str(lst),
         "-c", "copy", str(joined)])

    said_txt = "\n".join(s for s in said if s.strip())
    (job_dir / "said.txt").write_text(said_txt, encoding="utf-8")
    info = ai_title(cfg, said_txt, fallback_title)
    title = info["title"]

    # 제목·표시·자막 넣기 + 소리 맞추기
    font = find_font(cfg)
    draw = []
    if subs and cfg.get("subtitles"):
        srt = job_dir / "subs.srt"
        srt.write_text("".join(f"{i+1}\n{srt_time(a)} --> {srt_time(b)}\n{t}\n\n" for i, (a, b, t) in enumerate(subs)),
                       encoding="utf-8")
        style = (f"FontName={cfg['sub_font_name']},FontSize=13,Bold=1,PrimaryColour=&H00FFFFFF,"
                 "OutlineColour=&H00000000,BorderStyle=1,Outline=2,Shadow=0,Alignment=2,MarginV=48")
        draw.append(f"subtitles='{srt.name}':force_style='{style}'")
    if font:
        (job_dir / "title.txt").write_text(title, encoding="utf-8")
        draw.append(f"drawtext=fontfile='{ff_path(font)}':textfile='title.txt':"
                    "fontsize=68:fontcolor=white:borderw=5:bordercolor=black@0.85:x=(w-tw)/2:y=170")
        if cfg.get("brand_text"):
            (job_dir / "brand.txt").write_text(cfg["brand_text"], encoding="utf-8")
            draw.append(f"drawtext=fontfile='{ff_path(font)}':textfile='brand.txt':"
                        "fontsize=40:fontcolor=white:borderw=3:bordercolor=black@0.8:x=(w-tw)/2:y=h-150")
    else:
        log("  한글 글꼴을 못 찾아 제목은 넣지 않아요 (config 의 font_file 지정)")
    total = offset
    final = job_dir / "short.mp4"
    max_bytes = cfg["max_mb"] * 1024 * 1024

    def encode(extra):
        cmd = [cfg["ffmpeg"], "-y", "-loglevel", "error", "-i", str(joined)]
        if draw:
            cmd += ["-vf", ",".join(draw)]
        cmd += ["-af", "loudnorm=I=-14:TP=-1.5:LRA=11", "-c:v", "libx264", "-preset", "medium"] + extra + \
               ["-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart", str(final)]
        run(cmd, cwd=str(job_dir))

    encode(["-crf", "23"])
    if final.stat().st_size > max_bytes:
        kbps = max(int(max_bytes * 8 * 0.92 / total / 1000) - 128, 600)
        log(f"  {final.stat().st_size/1e6:.1f}MB → {kbps}kbps 로 다시 줄임")
        encode(["-b:v", f"{kbps}k", "-maxrate", f"{kbps}k", "-bufsize", f"{2*kbps}k"])
    for p in parts + [joined, lst]:
        p.unlink(missing_ok=True)
    return final, total, [str(f) for f, *_ in infos], info, said_txt


# ---------- 까치영상실로 보내기 ----------
def send(cfg, job_dir, meta):
    s = cfg["send"]
    if s["mode"] != "claude":
        log("  보내기 꺼짐(send.mode). outbox 에 그대로 둠:", job_dir)
        return False
    now = int(time.time() * 1000)
    doc = {"title": meta["title"], "ch": meta["ch"], "file": "short.mp4", "made": now,
           "videos": [{"round": 1, "asset": "<ASSET>", "at": now, "note": f"임장 원본 {len(meta['sources'])}개 자동 편집"}],
           "requests": [], "status": "검토 대기", "updatedAt": now, "source": "imjang",
           "place": meta.get("place", ""), "desc": meta.get("desc", ""), "said": meta.get("said", "")}
    prompt = (
        "임장 영상 자동 편집기가 맡기는 일이야. 아래 두 가지만 하고 다른 일은 하지 마.\n"
        f"1) claude-artifacts 의 upload_asset 으로 파일 {(job_dir / 'short.mp4').resolve()} 를 이름 short.mp4 로 "
        f"아티팩트 slug {s['artifact_slug']} 에 올려 (shared_live \"{s['shared_live']}\", artifact_title \"{s['artifact_title']}\").\n"
        f"2) db_write 로 같은 아티팩트(shared_live \"{s['shared_live']}\")에 op set, path reviews/{meta['id']}, "
        f"data 는 아래 JSON 에서 \"<ASSET>\" 를 1)의 opaque_id 로 바꾼 것:\n"
        f"{json.dumps(doc, ensure_ascii=False)}\n"
        "끝나면 마지막 줄에 정확히 'RESULT_OK <opaque_id>' 를, 실패하면 'RESULT_FAIL <이유>' 를 출력해."
    )
    exe = shutil.which(s["claude_command"]) or s["claude_command"]
    cmd = [exe, "-p", "--allowedTools", s["allowed_tools"]]
    log("  까치영상실로 보내는 중 (Claude Code)…")
    try:
        r = subprocess.run(cmd, input=prompt, capture_output=True, text=True, encoding="utf-8",
                           errors="replace", timeout=s["timeout_seconds"], cwd=str(job_dir))
    except Exception as e:
        log("  Claude Code 실행 실패:", e)
        return False
    out = (r.stdout or "").strip().splitlines()
    last = next((l for l in reversed(out) if l.startswith("RESULT_")), "")
    (job_dir / "send.log").write_text((r.stdout or "") + "\n---\n" + (r.stderr or ""), encoding="utf-8")
    if last.startswith("RESULT_OK"):
        meta["asset"] = last.split(maxsplit=1)[1] if " " in last else ""
        log("  보냄 ✓", last)
        return True
    log("  보내기 실패:", last or "결과 줄 없음 (send.log 확인)")
    return False


# ---------- 한 바퀴 ----------
def cycle(cfg, state):
    work = Path(cfg["work_folder"])
    outbox, sent = work / "outbox", work / "sent"
    outbox.mkdir(parents=True, exist_ok=True)
    sent.mkdir(parents=True, exist_ok=True)

    # 1) 전에 못 보낸 것 다시 보내기
    for job_dir in sorted(outbox.iterdir()):
        mp = job_dir / "meta.json"
        if job_dir.is_dir() and mp.exists() and (job_dir / "short.mp4").exists():
            meta = json.loads(mp.read_text(encoding="utf-8"))
            log("다시 보내기:", meta["title"])
            if send(cfg, job_dir, meta):
                mp.write_text(json.dumps(meta, ensure_ascii=False, indent=1), encoding="utf-8")
                shutil.move(str(job_dir), str(sent / job_dir.name))

    # 2) 새로 찍은 것 편집
    for group in scan(cfg, state):
        t0 = datetime.datetime.fromtimestamp(group[0].stat().st_mtime)
        job_id = f"imjang-{t0:%y%m%d-%H%M}"
        title = title_for(cfg, group)
        job_dir = outbox / job_id
        log(f"새 임장 영상 {len(group)}개 → '{title}' ({job_id})")
        try:
            final, total, sources, info, said = edit(cfg, group, job_dir, title)
        except Exception as e:
            log("  편집 실패:", str(e)[:400])
            (job_dir / "error.log").parent.mkdir(parents=True, exist_ok=True)
            (job_dir / "error.log").write_text(traceback.format_exc(), encoding="utf-8")
            state.mark(group, job_id + " (실패)")
            continue
        meta = {"id": job_id, "title": info["title"], "place": info["place"], "desc": info["desc"],
                "said": said[:2000], "ch": cfg["channel"], "seconds": round(total, 1),
                "mb": round(final.stat().st_size / 1e6, 1), "sources": sources}
        (job_dir / "meta.json").write_text(json.dumps(meta, ensure_ascii=False, indent=1), encoding="utf-8")
        state.mark(group, job_id)
        log(f"  편집 끝: '{meta['title']}' {meta['seconds']}초, {meta['mb']}MB")
        if send(cfg, job_dir, meta):
            (job_dir / "meta.json").write_text(json.dumps(meta, ensure_ascii=False, indent=1), encoding="utf-8")
            shutil.move(str(job_dir), str(sent / job_dir.name))


def doctor(cfg):
    """설치 점검: 무엇이 준비됐고 무엇이 빠졌는지 한눈에."""
    bad = 0

    def line(ok, name, note=""):
        nonlocal bad
        bad += 0 if ok else 1
        print(("  [준비됨] " if ok else "  [빠짐]   ") + name + (" — " + note if note else ""))

    print("임장 영상 자동 편집기 설치 점검")
    for exe in (cfg["ffmpeg"], cfg["ffprobe"]):
        line(bool(shutil.which(exe) or Path(exe).exists()), exe, "" if shutil.which(exe) else "winget install Gyan.FFmpeg")
    font = find_font(cfg)
    line(bool(font), "한글 글꼴", font or "config 의 font_file 에 ttf 경로")
    try:
        import faster_whisper  # noqa: F401
        line(True, "음성 인식 (faster-whisper)")
    except ImportError:
        line(False, "음성 인식 (faster-whisper)", "pip install faster-whisper (없어도 말 없이 편집은 됨)")
    wf = Path(cfg["watch_folder"])
    line(wf.exists(), "임장 영상 폴더", str(wf))
    lf = Path(cfg.get("listing", {}).get("listing_folder", "G:/내 드라이브/매물 사진"))
    line(lf.exists(), "매물 사진 폴더", str(lf))
    exe = shutil.which(cfg["send"]["claude_command"])
    line(bool(exe), "Claude Code 명령", exe or "claude 명령을 찾을 수 없음 (보내기와 AI 제목에 필요)")
    reg = cfg.get("listing", {}).get("office", {}).get("reg_no", "")
    line(bool(reg), "중개사무소 등록번호", "config 의 listing.office.reg_no 에 입력" if not reg else "")
    print("모두 준비됐어요." if not bad else f"빠진 것 {bad}개. 위 안내대로 채우고 다시 점검하세요.")
    return 1 if bad else 0


def main():
    ap = argparse.ArgumentParser(description="임장 영상 자동 편집기")
    ap.add_argument("--watch", action="store_true", help="계속 지켜보기")
    ap.add_argument("--check", action="store_true", help="설치 점검만 하고 끝내기")
    args = ap.parse_args()
    cfg = load_config()
    if args.check:
        sys.exit(doctor(cfg))
    for exe in (cfg["ffmpeg"], cfg["ffprobe"]):
        if not shutil.which(exe) and not Path(exe).exists():
            sys.exit(f"{exe} 를 찾을 수 없어요. ffmpeg 를 설치하거나 config.json 에 경로를 적어 주세요.")
    work = Path(cfg["work_folder"])
    work.mkdir(parents=True, exist_ok=True)
    state = State(work / "state.json")
    log("임장 영상 자동 편집기 시작. 지켜보는 폴더:", cfg["watch_folder"])
    while True:
        try:
            cycle(cfg, state)
        except Exception:
            log("오류:", traceback.format_exc()[-800:])
        if not args.watch:
            break
        time.sleep(cfg["interval_seconds"])


if __name__ == "__main__":
    main()
