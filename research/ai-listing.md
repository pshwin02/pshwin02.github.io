# AI 가상 연출(스테이징) + 매물 사진 자동 쇼츠: 준비부터 판매까지

작성일: 2026-12-10
대상: 지평부동산 (은평·수색·DMC), 유튜브 채널 지평부동산 / 집볼레옹

## 먼저 읽어 주세요 (이 보고서의 한계)

- 이번 조사는 웹 검색 결과 요약만 볼 수 있었습니다. 공식 페이지(구글 가격표, 유튜브 고객센터, 국가법령정보센터 등)를 직접 열어 보는 것은 이 작업 환경의 네트워크 제한으로 막혀 있었습니다.
- 그래서 가격과 법 조문은 "검색에 나온 내용"입니다. 표에 **[확인됨]** 은 공식 문서 내용이 검색 결과에 그대로 잡힌 것, **[2차]** 는 블로그·기사 등 남이 정리한 것, **[미확인]** 은 찾지 못했거나 제 기억·추정인 것입니다.
- 환율은 1달러 = 1,400원으로 **가정**했습니다. 실제 환율로 다시 계산하세요.
- 법률 부분은 변호사 의견이 아닙니다. 팔기 전에 "등록관청(은평구청 부동산 담당)" 또는 "한국공인중개사협회"에 한 번 질의하시길 권합니다. 질의할 문장은 6장에 적어 두었습니다.

---

## 1. 한눈에 보는 결론

| 질문 | 결론 |
|---|---|
| AI로 빈방에 가구를 넣은 사진, 한국에서 써도 되나 | AI 가상 연출만 콕 집어 금지하거나 허용한 규정은 **찾지 못했습니다**. 대신 일반 규칙(공인중개사법 제18조의2의 거짓·과장·기만 광고 금지)이 그대로 적용됩니다. "가구만 넣고, 구조·창·전망·하자는 손대지 않고, 눈에 띄게 표시하고, 원본 사진을 같이 보여 준다"면 위험이 낮습니다. |
| 표시는 꼭 해야 하나 | 부동산 전용 표시 의무 조문은 못 찾았습니다. 하지만 (1) 표시가 없으면 "기만 광고"로 볼 여지가 커지고 (2) AI 기본법(2026-01-22 시행)이 AI 서비스를 **파는 사업자**에게 결과물 표시 의무를 두고 있어, 남에게 팔 계획이면 사실상 필수입니다. |
| 절대 하면 안 되는 것 | 벽·창문·방 크기 바꾸기, 창밖 풍경 바꾸기, 곰팡이·누수·균열 지우기, 없는 옵션(에어컨·붙박이장) 넣기, 원본 없이 연출 사진만 올리기 |
| 둘 중 무엇을 먼저 | **매물 사진 쇼츠(5번)를 먼저**. 이미 있는 ffmpeg 파이프라인에 바로 붙고, 실제 사진을 그대로 쓰니 법 위험이 낮고, 한 편당 원가가 100원 안팎입니다. 가상 연출(4번)은 내 매물로 먼저 시험한 뒤 "추가 옵션"으로 붙입니다. |
| 팔 수 있나 | 팔 수 있지만 경쟁이 이미 있습니다. 중개PD(월 약 2만원대, 릴스 자동 제작), 엘리티아(월 30만원부터), 방쇼, 비디오스튜, 크몽의 AI 가상 스테이징(12,000원~55,000원). "앱"으로 싸우지 말고 **"대신 해 주는 서비스 + 표시광고 점검 + 승인 페이지"** 로 차별화하는 쪽을 권합니다. |
| 유튜브 수익 | 비슷한 틀의 영상을 대량으로 올리면 유튜브가 "일반적이거나 반복적인 콘텐츠"로 보고 수익 창출을 막을 수 있습니다(2025-07, 2026-07 정책 정리). 매물 쇼츠는 **광고 수익이 아니라 문의 전화가 목적**이라고 생각하고 설계하세요. |

---

## 2. 프로젝트 4: AI 가상 연출 (빈방 사진에 가구 넣기)

### 2-1. 도구와 가격

전용 서비스 (사진을 올리면 알아서 가구를 넣어 줌)

| 서비스 | 가격 | API | 신뢰도 |
|---|---|---|---|
| Decor8 AI | 장당 0.20달러, 쓴 만큼 결제 | 있음 (공식 가격표 공개) | [확인됨] |
| Virtual Staging AI (질로우 계열) | 월 15달러에 20장 수준(장당 약 0.75달러), 엔터프라이즈는 연결제 월 79달러에 150장(장당 약 0.53달러) | 엔터프라이즈 요금제에 포함, 장당 API 단가는 비공개 | [2차] |
| REimagineHome | 월 19달러(60장)부터, 상위 요금제는 장당 약 0.23달러 | API 가격 못 찾음 | [2차] |
| InstantDeco | 장당 0.05~0.15달러라는 비교 글이 있음 | 있다고 알려짐 | [2차, 미확인] |
| Roomagen | 500장 묶음 장당 0.25달러, 10,000장 묶음 장당 0.20달러 | 있음 | [2차] |
| Apply Design | 코인(묶음) 방식 | 못 찾음 | [미확인] |
| Collov AI | 60크레딧 요금제가 있다는 정도 | 못 찾음 | [미확인] |

범용 이미지 모델 (직접 프롬프트를 써서 가구를 넣음)

| 모델 | 가격 | 메모 | 신뢰도 |
|---|---|---|---|
| 구글 Nano Banana 2 (gemini-3.1-flash-image) | 1K 이미지 0.067달러, 2K 0.101달러, 4K 0.151달러 | 구글 공식 가격표 문구가 검색에 잡힘 | [확인됨에 가까움] |
| 구글 Nano Banana Pro (gemini-3-pro-image) | 1K/2K 0.134달러, 4K 0.24달러. 배치 처리 시 약 50% 할인이라는 글 있음 | 품질은 높지만 비쌈 | [확인됨에 가까움] |
| 구글 Nano Banana 구형 (gemini-2.5-flash-image) | 약 0.039달러 | 종료 예정. 종료일이 자료마다 다름(2026-10-02 또는 2027-03-15). 새로 만들 때는 쓰지 마세요 | [2차] |
| OpenAI gpt-image-1.5 | 1024 정사각 기준 저 0.009 / 중 0.034 / 고 0.133달러. 세로형은 0.013 / 0.05 / 0.20달러 | "1.5는 지원 종료 예정, gpt-image-2로 이동"이라는 글이 있음 | [2차] |
| OpenAI gpt-image-2 | 세로형 기준 저 0.006 / 중 0.041 / 고 0.165달러 | 공식 페이지 확인 필요 | [2차, 미확인] |
| FLUX.1 Kontext pro / max | 장당 0.04 / 0.08달러 | BFL 공식 문서에 크레딧 가격 있음 | [확인됨에 가까움] |
| FLUX.2 pro | 첫 1메가픽셀 0.03달러, 추가 1메가픽셀당 0.015달러, 참고 이미지도 과금 | 해상도에 따라 달라짐 | [2차] |

추천
- 시작은 **Nano Banana 2 (1K 또는 2K)** 와 **FLUX Kontext pro** 두 개를 같은 사진 20장으로 비교해 보세요. 둘 다 "원본 사진을 주고 고쳐 달라"는 편집형 모델이고 장당 60~140원 수준입니다.
- 전용 서비스는 API 가격이 비공개이거나 범용 모델보다 3~10배 비쌉니다. 다만 "방 구조를 지키는 것"에 맞춰져 있어 실패율이 낮을 수 있습니다. 직접 만든 것의 실패율이 높으면 Decor8(장당 0.20달러)을 백업으로 붙이면 됩니다.

### 2-2. 품질 문제 (실제로 보고된 것들)

| 문제 | 설명 | 출처 성격 |
|---|---|---|
| 방 구조를 멋대로 바꿈 | 벽이 평평해지거나, 가구를 넣으려고 방이 넓어짐 | The Register(2025-08), 레딧 사례 |
| 창문·복도 비율 변화 | 창이 좁아지고 복도가 넓어 보임. 창문 위치가 움직였다는 사용자 글도 있음 | Inman(2026-04), Houzz 게시판 |
| 가구 크기가 안 맞음 | "스케일이 거의 항상 틀린다"는 구매자 반응 | 업체 글·구매자 반응 |
| 바닥·마감 색이 바뀜 | 바닥재, 벽난로 색이 달라짐 | Houzz 게시판 |
| 하자를 지움 | 천장 물자국, 마루 손상이 사라짐. 미국에서는 이를 "하우스피싱"이라고 부르며 기사화됨 | 보스턴글로브(2026-11) |
| 여러 각도가 서로 안 맞음 | 같은 방을 다른 각도로 찍으면 가구가 달라짐 | Inman(2026-04) |

얼마나 자주 일어나는지 숫자로 조사한 자료는 **찾지 못했습니다**. 그래서 자동 검사와 사람 승인이 꼭 필요합니다.

### 2-3. 우리 파이프라인 설계

```
[원본 사진 업로드]
   -> 1) 전처리: 긴 변 2048로 줄이기, EXIF 방향 바로잡기, 원본은 따로 보관(절대 덮어쓰지 않음)
   -> 2) 방 종류 추정(거실/침실/주방/욕실/기타) - 비전 LLM 1회
   -> 3) 연출 생성: 스타일 2~3개(모던/내추럴/미니멀) x 1장씩
   -> 4) 자동 검사 A: 원본과 결과의 윤곽선 비교(창·문·벽 모서리가 그대로인지)
   -> 5) 자동 검사 B: 비전 LLM에게 원본/결과를 같이 보여 주고 "창, 문, 벽, 바닥재, 천장, 창밖 풍경, 붙박이 설비가 바뀌었는가" 예/아니오로 묻기
   -> 6) 통과한 것만 워터마크 "AI 가상 연출 (실제와 다름)" 넣기
   -> 7) 원본+연출 나란히 놓은 비교 이미지도 같이 생성
   -> 8) 승인 페이지로 보내기 (기존 승인 페이지 재사용)
   -> 9) 승인 기록 저장: 누가, 언제, 어떤 원본, 어떤 모델, 어떤 프롬프트
```

프롬프트의 핵심 문장 (영어로 주는 것이 보통 더 잘 지켜집니다)

```
Add furniture and decor only. Do NOT change walls, windows, doors, floor material,
ceiling, built-in fixtures, lighting fixtures, or the view outside the windows.
Do NOT remove stains, cracks, or any existing damage. Keep camera angle and room
proportions exactly the same. Furniture must be realistic in scale for a Korean apartment.
Style: {style}. Room type: {room_type}.
```

시작용 코드 뼈대 (모델 이름과 SDK 호출 형식은 바뀔 수 있으니 공식 문서로 확인 후 고치세요)

```python
# staging.py - AI 가상 연출 뼈대
import json, time, hashlib
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageOps
import numpy as np
import cv2

MODEL = "gemini-3.1-flash-image"   # [확인 필요] 실제 모델 ID는 공식 문서에서 확인
FONT = r"C:\Windows\Fonts\malgunbd.ttf"
LABEL = "AI 가상 연출 (실제와 다름)"
STYLES = {"modern": "modern, light wood, neutral colors",
          "natural": "warm natural, linen, plants",
          "minimal": "minimal, very few items"}

PROMPT = ("Add furniture and decor only. Do NOT change walls, windows, doors, floor "
          "material, ceiling, built-in fixtures, or the view outside the windows. "
          "Do NOT remove stains, cracks or damage. Keep camera angle and room "
          "proportions exactly the same. Style: {style}. Room type: {room}.")

def prepare(src: Path, work: Path) -> Path:
    img = ImageOps.exif_transpose(Image.open(src)).convert("RGB")
    img.thumbnail((2048, 2048))
    out = work / f"{src.stem}_orig.jpg"
    img.save(out, quality=92)
    return out

def generate(orig: Path, style: str, room: str) -> Image.Image:
    """이미지 모델 호출. 여기만 모델별로 바꿔 끼우면 됩니다."""
    from google import genai                      # pip install google-genai
    client = genai.Client()                       # GEMINI_API_KEY 환경변수
    resp = client.models.generate_content(
        model=MODEL,
        contents=[PROMPT.format(style=STYLES[style], room=room), Image.open(orig)])
    for part in resp.candidates[0].content.parts:
        if getattr(part, "inline_data", None):
            import io
            return Image.open(io.BytesIO(part.inline_data.data)).convert("RGB")
    raise RuntimeError("이미지가 돌아오지 않았습니다")

def structure_score(orig: Path, staged: Image.Image) -> float:
    """윗부분(천장·창 상단) 윤곽선이 얼마나 남았는지 0~1. 낮으면 구조가 바뀐 것."""
    a = cv2.imread(str(orig), cv2.IMREAD_GRAYSCALE)
    b = cv2.cvtColor(np.array(staged.resize((a.shape[1], a.shape[0]))), cv2.COLOR_RGB2GRAY)
    h = a.shape[0] // 2                           # 가구는 주로 아래쪽에 놓이므로 위 절반만 비교
    eb = cv2.Canny(b[:h], 60, 160)
    ea_raw = cv2.Canny(a[:h], 60, 160)
    eb_d = cv2.dilate(eb, np.ones((5, 5), np.uint8))
    kept = (ea_raw > 0) & (eb_d > 0)              # 원본 윤곽선 중 결과에도 있는 비율
    return float(kept.sum()) / max(1, int((ea_raw > 0).sum()))

def watermark(img: Image.Image) -> Image.Image:
    img = img.copy()
    d = ImageDraw.Draw(img, "RGBA")
    size = max(24, img.width // 28)
    font = ImageFont.truetype(FONT, size)
    w = d.textlength(LABEL, font=font)
    x, y = img.width - w - size, img.height - size * 2
    d.rectangle([x - 12, y - 8, x + w + 12, y + size + 12], fill=(0, 0, 0, 150))
    d.text((x, y), LABEL, font=font, fill=(255, 255, 255, 255))
    return img

def side_by_side(orig: Path, staged: Image.Image) -> Image.Image:
    o = Image.open(orig)
    s = staged.resize(o.size)
    canvas = Image.new("RGB", (o.width * 2, o.height))
    canvas.paste(o, (0, 0)); canvas.paste(s, (o.width, 0))
    return canvas

def run(src: Path, room: str, work: Path):
    work.mkdir(parents=True, exist_ok=True)
    orig = prepare(src, work)
    results = []
    for style in STYLES:
        staged = generate(orig, style, room)
        score = structure_score(orig, staged)
        ok = score >= 0.75                         # [조정 필요] 사진 50장으로 기준값을 맞추세요
        out = work / f"{src.stem}_{style}.jpg"
        watermark(staged).save(out, quality=90)
        watermark(side_by_side(orig, staged)).save(work / f"{src.stem}_{style}_compare.jpg")
        results.append({"style": style, "file": out.name, "structure_score": round(score, 3),
                        "auto_pass": ok})
    log = {"source": src.name, "sha256": hashlib.sha256(src.read_bytes()).hexdigest(),
           "model": MODEL, "prompt": PROMPT, "time": time.strftime("%Y-%m-%d %H:%M:%S"),
           "results": results, "approved_by": None}
    (work / f"{src.stem}_staging_log.json").write_text(
        json.dumps(log, ensure_ascii=False, indent=2), encoding="utf-8")
    return log   # 이 뒤에 기존 승인 페이지로 넘기는 코드를 붙입니다
```

주의: 윤곽선 검사는 "거친 1차 거름망"입니다. 2차로 비전 LLM에게 원본과 결과를 함께 주고 바뀐 곳을 묻는 검사를 꼭 추가하고, 마지막은 사람이 봅니다.

### 2-4. 한국 법규 (가상 연출)

확인된 사실

| 항목 | 내용 | 신뢰도 |
|---|---|---|
| 근거 법 | 공인중개사법 제18조의2. 제1·2항은 광고에 꼭 적어야 할 사항, 제3항은 개업공인중개사가 아닌 사람의 중개대상물 광고 금지, 제4항은 부당한 표시·광고(거짓·과장·기만 등) 금지 | [확인됨] |
| 세부 고시 2개 | 「중개대상물의 표시·광고 명시사항 세부기준」(무엇을 적어야 하나), 「부당한 중개대상물 표시·광고행위의 유형 및 기준」(무엇이 부당한가) | [확인됨] |
| 부당 광고 고시 개정 | 2026-07-03 시행(국토교통부고시 제2026-345호로 보도). 계약 끝난 매물을 못 지운 단순 실수는 "삭제 요청 통보 후 3일 안에 안 지운 경우"만 과태료, 허위·미끼매물 제재 조항(제5조제2항제4호) 신설 | [2차, 여러 기사 일치] |
| 사진 관련 기존 유형 | 예전 고시에는 "해당 중개대상물의 평면도나 사진이 아닌 것을 이용하여 표시·광고하는 경우"가 유형으로 있었음. 2026-07 개정 뒤에도 그대로 남아 있는지는 **확인 못 함** | [미확인] |
| 고시는 예시 | 고시에 안 적힌 행위도 부당 광고가 될 수 있다는 해설이 있음 | [2차] |
| 과태료 | 법은 500만원 이하. 시행령 기준표는 부당 표시·광고 250만원 또는 300만원, 명시사항 누락 50만원으로 보도됨 | [2차] |
| 무자격자 광고 | 개업공인중개사가 아닌 사람이 중개대상물 광고를 하면 1년 이하 징역 또는 1천만원 이하 벌금(제49조). 서울시가 2026년에 "건당 200원" 광고 대행 알바를 적발한 사례가 있음 | [확인됨에 가까움] |
| AI 가상 연출 전용 규정 | **찾지 못함**. 국토부 고시, 네이버 부동산, 직방, 다방, KISO 부동산매물클린관리센터 어디에서도 AI 연출 사진을 직접 다룬 공개 기준을 확인하지 못했습니다 | [미확인] |
| 사진 보정 신고 사례 | 방이 넓어 보이게 늘린 보정 사진이 허위매물 신고 유형(허위사진 게재)으로 보도된 적 있음 | [2차] |

AI 관련 일반 규칙

| 항목 | 내용 | 신뢰도 |
|---|---|---|
| AI 기본법 | 2026-01-22 시행. 생성형 AI 결과물 표시(투명성) 의무는 "AI 서비스를 제공하는 사업자"에게 있음. 개인이 AI로 만든 것을 올리는 것만으로는 대상이 아니라는 해설이 다수. 표시는 보이는 것(자막·워터마크) 또는 안 보이는 것(메타데이터) 중 선택, 실제와 구분이 어려운 결과물은 보이는 표시 필요. 위반 시 시정명령 뒤 3,000만원 이하 과태료. 최소 1년 계도기간 운영 중(끝나는 날은 미확인) | [2차, 여러 자료 일치] |
| 공정위 AI 표시·광고 가이드라인(안) | 2026-10-22~11-11 의견 수렴. 아직 확정 전. 법적 구속력은 없고 표시광고법 일반 원칙을 사례로 설명. "AI라고 과장하는 광고(AI 워싱)"가 중심 | [2차] |
| 공정위 가상인물 표시 | 추천·보증 광고에서 AI 가상인물을 쓰면 표시 의무(2026-06-01 시행). 매물 사진에는 직접 해당하지 않지만, AI 아바타가 매물을 "추천"하는 영상을 만들면 해당할 수 있음 | [2차] |
| 네이버 쇼핑 | 2026-07-10부터 AI 생성·변형 이미지에 표시 의무, 위반 시 검색 제외 등 불이익. 블로그·카페는 권장 수준이라는 보도. 스마트스토어에서 이 서비스를 팔 때 샘플 이미지에 해당 | [2차] |

제 판단 (법률 의견 아님)

1. 가구만 넣은 사진 + 눈에 띄는 "AI 가상 연출" 표시 + 원본 사진 동시 게재 → 위험 낮음.
2. 표시 없이 연출 사진만 대표 사진으로 → "기만적 표시·광고"로 볼 여지가 있음. 하지 마세요.
3. 구조·창·전망·하자·옵션을 바꾼 사진 → 표시를 해도 거짓·과장 광고 위험. 금지.
4. 네이버 부동산·직방·다방에 올릴 때는 **연출 사진을 올리지 말고 원본만** 올리는 것을 기본으로 하세요. 플랫폼 기준을 확인하지 못했고, 매물 검증 과정에서 "실제 사진이 아님"으로 걸릴 수 있습니다. 연출 사진은 블로그·쇼츠·카톡 안내 자료에 쓰는 것이 안전합니다. 플랫폼에 쓰고 싶다면 각 고객센터에 먼저 물어보세요.
5. 다른 중개사에게 이 서비스를 팔면 내가 "AI 서비스를 제공하는 사업자"가 될 수 있습니다. 워터마크를 기본값으로 넣고 "워터마크 제거 옵션"은 만들지 마세요.

### 2-5. 해외 참고

| 곳 | 내용 | 신뢰도 |
|---|---|---|
| 미국 캘리포니아 AB 723 | 2025-10 서명, **2026-01-01 시행** (요청하신 "2025 시행"은 2026년이 맞습니다). 중개인이 디지털로 바꾼 사진을 광고에 쓰면 눈에 잘 띄는 문구로 알려야 하고, 원본 사진을 볼 수 있게 해야 함(링크·QR 가능, 자기 사이트에는 원본 포함). 가구·요소를 넣고 빼고 바꾸는 것이 대상이고 밝기·색·자르기 같은 일반 보정은 제외 | [2차, 여러 매체 일치] |
| NAR 윤리강령 제12조 | 광고에서 "진실한 모습(true picture)"을 보여야 함. NAR는 AI를 "가능성을 보여 주는 데" 쓰고 "현실을 고쳐 쓰지 말라"고 안내. "AI 사용"이라는 뭉뚱그린 표시보다 무엇을 바꿨는지 적는 편이 좋다는 해설 | [2차] |
| NorthstarMLS(미네소타) | 연출한 방마다 원본(Before) 사진 최소 1장 요구(제안 단계 지침) | [2차] |
| 뉴욕 | AI로 바꾼 매물 사진 관련 법안(A9028) 계류 중으로 보도 | [2차] |

해외 흐름은 한 줄로 "금지가 아니라 **표시 + 원본 공개**"입니다. 한국에 전용 규정이 생긴다면 이 방향일 가능성이 높으니 지금부터 이 방식으로 만들어 두면 됩니다.

---

## 3. 프로젝트 5: 매물 사진 → 자동 쇼츠 ("매물 사진 모드")

### 3-1. 흐름

```
[사진 6~10장 + 매물 정보(JSON)]
 -> 1) 사진 고르기·순서 정하기 (외관 -> 거실 -> 주방 -> 방 -> 욕실 -> 전망/주변)
 -> 2) 대본 만들기 (LLM, 5~7문장, 25~35초). 숫자는 LLM이 지어내지 못하게 JSON 값만 쓰도록 강제
 -> 3) 금지어·필수 표시 검사 (최고, 유일, 급매 남발, 확정 수익 등)
 -> 4) 문장별 TTS -> 문장별 mp3 + 길이 측정
 -> 5) 문장 길이에 맞춰 사진 배분, Ken Burns(천천히 확대·이동) 클립 만들기
 -> 6) 자막: 대본을 그대로 쓰므로 Whisper 불필요. 문장 길이로 SRT 생성
 -> 7) 엔드 카드: 중개사무소 명칭, 소재지, 연락처, 등록번호, 대표자 성명
 -> 8) ffmpeg로 합치기 (1080x1920, 30fps, 배경음 작게)
 -> 9) 승인 페이지 (기존 것 재사용) -> 10) 유튜브 업로드 (설명란에 명시사항 자동 삽입)
```

### 3-2. 한국어 TTS 비교

| 서비스 | 가격 | 상업적 이용 | 신뢰도 |
|---|---|---|---|
| ElevenLabs | 구독: 스타터 월 6달러, 크리에이터 22달러, 프로 99달러. API: 1,000자당 0.08달러(고품질 모델) 또는 0.04달러(빠른 모델) | 무료 요금제는 불가. 스타터부터 가능 | [2차, 여러 자료 일치] |
| 네이버 CLOVA Voice (API) | Premium 월 기본료 90,000원(부가세 별도)에 100만 자 포함, 초과 1,000자당 100원. 안 써도 기본료 발생 | 유료 판매·재판매용 제작은 Premium 필요 | [확인됨에 가까움] |
| 구글 Cloud TTS (Chirp 3 HD) | 월 100만 자까지 무료, 이후 100만 자당 30달러 | 클라우드 약관에 따름(일반적으로 가능, 직접 확인 필요) | [확인됨에 가까움] |
| 타입캐스트 | 웹: 베이직 월 9,900원, 비즈니스 월 99,000원. API: 라이트 월 15달러(20만 자), 플러스 월 280달러(400만 자) | 유료 요금제부터 가능. 기업·대행 용도는 비즈니스 요금제를 봐야 한다는 안내 | [2차] |
| 수퍼톤 플레이 | 유료 가격 확인 못 함 | 유료 구독자는 출처 표기 없이 가능(공식 FAQ, 오래된 자료) | [미확인] |

추천
- 내 채널용: **구글 Chirp 3 HD** (무료 한도 안에서 사실상 0원)로 시작하고, 목소리가 마음에 안 들면 ElevenLabs 스타터나 타입캐스트.
- 남에게 팔 때: 약관에서 "제3자를 위한 제작·재판매"가 되는지 반드시 확인. CLOVA는 Premium, 타입캐스트는 비즈니스가 그 용도로 안내되어 있습니다. ElevenLabs는 유료 요금제의 상업 이용 범위를 약관에서 직접 확인하세요.
- 가장 깔끔한 방법: **중개사 본인 목소리 녹음**을 옵션으로 두기. 반복 콘텐츠 판정과 목소리 권리 문제를 동시에 줄입니다.

### 3-3. 움직임: Ken Burns와 AI 영상

| 방법 | 원가 | 메모 | 신뢰도 |
|---|---|---|---|
| Ken Burns (ffmpeg zoompan) | 0원 | 사진을 그대로 쓰므로 왜곡 없음. 기본값으로 추천 | - |
| Veo 3.1 Lite | 초당 0.05달러(720p), 0.08달러(1080p) | | [2차] |
| Veo 3.1 Fast | 초당 0.10(720p) / 0.12(1080p)달러 | | [2차] |
| Veo 3.1 | 초당 0.40달러 | 매물 쇼츠에는 과함 | [2차] |
| Kling 2.5 Turbo / 2.6 | 초당 약 0.042달러(720p) | 공식 가격인지 불확실 | [2차, 미확인] |
| Kling 3.0 | 초당 0.084(720p) / 0.112(1080p)달러, 소리 포함 시 더 비쌈 | fal.ai 가격과 일치 | [2차] |
| Runway gen4_turbo | 초당 5크레딧 = 0.05달러 | 공식 문서 내용이 검색에 잡힘 | [확인됨에 가까움] |

중요한 경고: 사진을 AI 영상으로 바꾸면 카메라가 움직이면서 **사진에 없던 공간을 AI가 지어냅니다**(없는 문, 없는 창, 더 넓은 방). 매물 광고에서는 그 자체가 거짓 광고 위험입니다. 기본은 Ken Burns로 하고, AI 영상은 외관·동네 분위기 컷 1~2개에만, 아주 작은 움직임으로, "AI 생성 영상" 자막을 붙여서 쓰세요.

### 3-4. 시작용 코드 뼈대

```python
# listing_shorts.py - 매물 사진 모드 뼈대 (기존 ffmpeg 파이프라인에 붙이는 용도)
import json, subprocess
from pathlib import Path

W, H, FPS = 1080, 1920, 30
OFFICE = {"name": "지평부동산공인중개사사무소", "addr": "서울 은평구 ...", "tel": "02-...",
          "reg_no": "등록번호 ...", "ceo": "대표 ..."}        # 실제 값으로 채우기
BANNED = ["최고", "유일", "무조건", "확정 수익", "100%", "절대"]   # 계속 추가

def sh(cmd):
    subprocess.run(cmd, check=True)

def duration(path: Path) -> float:
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                          "-of", "csv=p=0", str(path)], capture_output=True, text=True, check=True)
    return float(out.stdout.strip())

# 1) 대본 ----------------------------------------------------------------
def make_script(listing: dict) -> list[str]:
    """LLM 호출. 반드시 listing 안의 숫자만 쓰게 하고, 문장 배열(JSON)로 받는다.
    규칙: 5~7문장, 문장당 35자 이하, 가격은 단일 가격, 과장 표현 금지,
    마지막 문장은 문의 안내. 연출 사진이 있으면 'AI 가상 연출' 언급."""
    raise NotImplementedError("Claude API 등으로 구현")

def check_script(lines: list[str], listing: dict):
    for s in lines:
        for b in BANNED:
            if b in s:
                raise ValueError(f"금지어 '{b}': {s}")
    # 숫자 검사: 대본에 나온 숫자가 listing 값에 없는 숫자면 막기 (지어낸 숫자 방지)

# 2) TTS -----------------------------------------------------------------
def tts(text: str, out: Path):
    """TTS 호출 한 곳으로 모으기. 구글 / ElevenLabs / 타입캐스트를 바꿔 끼울 수 있게."""
    raise NotImplementedError

# 3) Ken Burns 클립 --------------------------------------------------------
def kenburns(img: Path, sec: float, out: Path, mode: int):
    frames = int(sec * FPS)
    zoom = ["min(zoom+0.0006,1.12)", "if(eq(on,1),1.12,max(zoom-0.0006,1.0))"][mode % 2]
    vf = (f"scale={W*2}:{H*2}:force_original_aspect_ratio=increase,crop={W*2}:{H*2},"
          f"zoompan=z='{zoom}':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)'"
          f":d={frames}:s={W}x{H}:fps={FPS},format=yuv420p")
    sh(["ffmpeg", "-y", "-i", str(img), "-vf", vf, "-frames:v", str(frames),
        "-c:v", "libx264", "-preset", "medium", "-crf", "20", str(out)])
    # 가로 사진은 가운데를 잘라 냅니다. 잘리는 게 싫으면 흐린 배경 위에 얹는 방식으로 바꾸세요.

# 4) 자막 (대본 = 자막이므로 Whisper 불필요) ------------------------------------
def ts(t: float) -> str:
    h, m = int(t // 3600), int(t % 3600 // 60)
    s, ms = int(t % 60), int((t % 1) * 1000)
    return f"{h:02}:{m:02}:{s:02},{ms:03}"

def write_srt(lines, durs, out: Path):
    t, rows = 0.0, []
    for i, (line, d) in enumerate(zip(lines, durs), 1):
        rows.append(f"{i}\n{ts(t)} --> {ts(t + d)}\n{line}\n")
        t += d
    out.write_text("\n".join(rows), encoding="utf-8")

# 5) 조립 ----------------------------------------------------------------
def build(listing_json: Path, photos: list[Path], work: Path) -> Path:
    work.mkdir(parents=True, exist_ok=True)
    listing = json.loads(listing_json.read_text(encoding="utf-8"))
    lines = make_script(listing)
    check_script(lines, listing)

    durs, auds = [], []
    for i, line in enumerate(lines):
        a = work / f"s{i:02}.mp3"
        tts(line, a)
        durs.append(duration(a) + 0.25)          # 문장 사이 짧은 쉼
        auds.append(a)

    clips = []
    for i, d in enumerate(durs):                 # 문장 1개 = 사진 1장 (사진이 모자라면 돌려 씀)
        c = work / f"c{i:02}.mp4"
        kenburns(photos[i % len(photos)], d, c, i)
        clips.append(c)

    (work / "v.txt").write_text("".join(f"file '{c.name}'\n" for c in clips), encoding="utf-8")
    sh(["ffmpeg", "-y", "-f", "concat", "-safe", "0", "-i", str(work / "v.txt"),
        "-c", "copy", str(work / "video.mp4")])

    # 음성 이어 붙이기: 문장마다 0.25초 무음을 붙여 영상 길이와 맞춤
    inputs, filt = [], ""
    for i, a in enumerate(auds):
        inputs += ["-i", str(a)]
        filt += f"[{i}:a]apad=pad_dur=0.25[a{i}];"
    filt += "".join(f"[a{i}]" for i in range(len(auds))) + f"concat=n={len(auds)}:v=0:a=1[a]"
    sh(["ffmpeg", "-y", *inputs, "-filter_complex", filt, "-map", "[a]", str(work / "voice.m4a")])

    write_srt(lines, durs, work / "sub.srt")
    foot = f"{OFFICE['name']} | {OFFICE['tel']} | {OFFICE['reg_no']}"
    (work / "foot.txt").write_text(foot, encoding="utf-8")
    vf = ("subtitles=sub.srt:force_style='FontName=Malgun Gothic,FontSize=14,"
          "Outline=2,MarginV=70,Alignment=2',"
          "drawtext=fontfile='C\\:/Windows/Fonts/malgun.ttf':textfile=foot.txt:"
          "fontsize=30:fontcolor=white:box=1:boxcolor=black@0.5:x=(w-tw)/2:y=h-60")
    out = work / "final.mp4"
    subprocess.run(["ffmpeg", "-y", "-i", "video.mp4", "-i", "voice.m4a", "-vf", vf,
                    "-c:v", "libx264", "-crf", "20", "-c:a", "aac", "-shortest", out.name],
                   check=True, cwd=work)         # 자막 경로 문제를 피하려고 작업 폴더에서 실행
    return out   # 이 뒤는 기존 승인 페이지 -> 업로드 코드로 연결
```

메모
- 사무소 정보를 영상 아래에 **계속** 띄우는 방식으로 짰습니다(엔드 카드보다 안전). 설명란에도 같은 정보를 자동으로 넣으세요.
- 가상 연출 사진을 섞으면 그 컷에만 "AI 가상 연출" 자막이 뜨게 하고, 바로 앞이나 뒤에 원본 사진 컷을 넣으세요.
- 매물 정보 JSON 예시 항목: 소재지(동·리까지), 면적(제곱미터), 가격(단일 가격), 종류, 거래 형태, 총 층수, 사용승인일, 방향, 방·욕실 수, 입주가능일, 주차대수, 관리비, 위반건축물 여부. 이것이 곧 광고 명시사항이므로 설명란에 그대로 찍으면 됩니다.

### 3-5. 유튜브·네이버 규칙

AI 사용 표시 (유튜브 "변경되거나 합성된 콘텐츠")

| 경우 | 표시 필요 여부 (제 정리) | 신뢰도 |
|---|---|---|
| 실제 사진 + Ken Burns + 색보정 | 필요 없음. 색·조명 보정, 흐림 효과, 뷰티 필터는 예외로 안내됨 | [2차] |
| AI 목소리 내레이션 (실존 인물 흉내 아님) | 보통 필요 없다고 정리되지만 공식 문서로 확인 못 함 | [미확인] |
| AI 가상 연출 사진을 넣은 영상 | **표시하세요.** "실제 장소의 사실적인 변경·추가 영상"은 표시 대상 예시로 설명됨 | [2차] |
| 사진을 AI 영상으로 바꾼 컷 | **표시하세요** | [2차] |
| 업로드 API로 표시하기 | 유튜브 Data API에 `status.containsSyntheticMedia` 항목이 있다고 기억하지만 이번에 확인 못 함. 공식 API 문서에서 확인 후 사용 | [미확인] |

헷갈리면 표시하는 쪽이 안전합니다. 표시한다고 노출이 줄어든다는 공식 근거는 못 찾았습니다.

반복·대량 생산 콘텐츠

| 시점 | 내용 | 신뢰도 |
|---|---|---|
| 2025-07 | 유튜브가 "반복적인 콘텐츠" 규정 이름을 "진정성 없는 콘텐츠"로 바꾸고, 대량 생산·반복 콘텐츠가 대상임을 분명히 함. 유튜브는 "원래 있던 규정의 작은 정리"라고 설명. AI를 썼다는 이유만으로 수익이 막히지는 않음 | [2차, 주요 매체 일치] |
| 2026-01~04 | 국내에서 AI 양산 쇼츠 채널 수익 정지 사례가 늘었다는 보도. 공들인 AI 채널도 정지되고 이의신청이 기각됐다는 사례 보도 | [2차] |
| 2026-07 | 유튜브가 수익 불가 유형을 세 가지로 다시 정리: (1) 일반적이거나 반복적인 콘텐츠 (2) 불쾌감을 주는 콘텐츠 (3) AI 인물이 금융·의료·법률 같은 민감한 정보를 다루는 채널. 유튜브는 "새 정책이 아니다"라고 설명 | [2차, 주요 매체 일치] |
| 네이버 클립 | 2025-12-04부터 AI 생성 표시를 안 한 클립은 유효 조회수에서 제외, 3회 누적 시 광고 수익 자격 영구 박탈로 보도. 비슷한 콘텐츠를 짧은 기간에 대량으로 올리면 수익화 대상으로 인정하지 않는다는 정리 | [2차] |

우리에게 주는 뜻
- 매물 쇼츠는 틀이 같을 수밖에 없습니다. 수익 창출(YPP) 심사에서 "반복적"으로 보일 위험이 **실제로 있습니다**.
- 그래서 (1) 매물 쇼츠의 목표는 문의 전화로 잡고 (2) 집볼레옹처럼 수익을 노리는 채널에는 매물 쇼츠를 쏟아붓지 말고 (3) 매물 쇼츠는 지평부동산 채널이나 별도 채널에 올리고 (4) 영상마다 사람이 쓴 한 줄 평(이 집의 진짜 장단점), 다른 구성, 직접 찍은 임장 컷을 섞으세요.
- 부동산 중개인 AI 아바타가 "투자 조언"을 하는 형식은 2026-07 정리의 세 번째 유형에 걸릴 수 있으니 피하세요.

AI 목소리 권리
- 한국에는 목소리를 직접 보호하는 명문 규정이 아직 분명하지 않고, AI 결과물의 퍼블리시티권 침해를 다루는 부정경쟁방지법 개정안이 2026년 가을 발의된 단계로 보도됩니다. 일본은 2026-09 성우 목소리를 퍼블리시티권 대상으로 본 판결이 보도됐습니다. [2차]
- 실무 규칙: 유명인·성우 목소리 흉내 금지, 서비스가 제공하는 정식 목소리만 사용, 고객(중개사) 목소리를 복제할 때는 **서면 동의서**를 받고 용도·기간·삭제 방법을 적기.

---

## 4. 두 프로젝트 공통 계획

### (a) 준비물 체크리스트

| 구분 | 항목 | 비고 |
|---|---|---|
| 계정·키 | 구글 AI(Gemini API) 키, 결제 등록 | 이미지·TTS·Veo 공용 |
| | BFL(FLUX) 또는 fal.ai 키 | 비교 시험용, 선불 10달러면 충분 |
| | TTS 키 1개 (구글 Cloud TTS 또는 ElevenLabs 또는 타입캐스트) | 팔 계획이면 재판매 가능한 요금제 |
| | Claude API 키 | 대본, 구조 변경 검사 |
| | 유튜브 Data API 프로젝트 | 이미 있으면 재사용. 업로드 할당량 확인 |
| 예산 | 시험 1개월 5만~10만원 | 대부분 쓴 만큼 결제 |
| 장비 | 지금 쓰는 윈도우 PC 그대로 | 생성은 전부 클라우드라 그래픽카드 불필요. Whisper도 이 모드에서는 불필요 |
| | 디스크 여유 100GB, 원본 사진 백업 폴더 | 원본 보관은 법적 방어 자료 |
| 글꼴 | 상업 이용 가능한 한글 글꼴 (맑은 고딕은 윈도우 포함, 영상 삽입 조건 확인. 프리텐다드·나눔 계열이 안전) | |
| 음악 | 유튜브 오디오 보관함 등 상업 이용 가능한 배경음 | |
| 서류 | 동의서 3종: 집주인 사진 사용 동의, 중개사 목소리 사용 동의, 서비스 이용 계약 | 6장 참고 |
| 사진 규칙 | 촬영 가이드 1장 (가로·세로, 밝기, 사람·차량번호·가족사진 안 나오게) | 세입자 물건은 세입자 동의도 |

### (b) 단계별 개발 계획

매물 사진 쇼츠 (먼저)

| 단계 | 할 일 | 끝났다는 기준 |
|---|---|---|
| 1 | 매물 정보 JSON 틀 정하기 (명시사항 항목 그대로) | 내 매물 3개를 JSON으로 적음 |
| 2 | Ken Burns 클립 함수, 세로 자르기·흐린 배경 처리 | 사진 8장이 떨림 없이 움직임 |
| 3 | 대본 생성 + 금지어·숫자 검사 | 지어낸 숫자가 0개 |
| 4 | TTS 연결, 문장별 길이 측정, 자막 생성 | 목소리와 자막이 맞음 |
| 5 | 사무소 정보 표시, 설명란 자동 작성 | 명시사항 빠짐 없음 |
| 6 | 기존 승인 페이지에 "매물 사진 모드" 종류 추가 | 승인 뒤에만 업로드됨 |
| 7 | 계약 완료 매물 영상 내리기 기능 (비공개 전환 목록) | 버튼 한 번으로 비공개 |

가상 연출 (그 다음)

| 단계 | 할 일 | 끝났다는 기준 |
|---|---|---|
| 1 | 빈방 사진 20장으로 모델 2개 비교 | 표로 실패율 기록 |
| 2 | 구조 검사(윤곽선 + 비전 LLM) | 일부러 망친 사진을 잡아냄 |
| 3 | 워터마크, 원본·연출 비교 이미지 | 글자가 잘리지 않음 |
| 4 | 승인 페이지에 원본과 나란히 표시, 승인 기록 저장 | 기록 JSON이 남음 |
| 5 | 쇼츠 파이프라인에 "연출 컷" 옵션 연결 | 연출 컷에만 자막 표시 |

### (c) 월 비용 추정 (원, 부가세·환율 변동 제외, 1달러=1,400원 가정)

가상 연출 가정: 매물 1건당 사진 5장, 스타일 2개, 실패 재시도 20% → 약 12회 생성

| 항목 | 30건/월 | 300건/월 | 근거 |
|---|---|---|---|
| Nano Banana 2 (1K, 0.067달러) | 약 34,000원 | 약 338,000원 | 12회 x 0.067달러 |
| 또는 FLUX Kontext pro (0.04달러) | 약 20,000원 | 약 202,000원 | 12회 x 0.04달러 |
| 또는 Decor8 (0.20달러) | 약 101,000원 | 약 1,008,000원 | 12회 x 0.20달러 |
| 구조 검사용 비전 LLM | 약 3,000~6,000원 | 약 30,000~60,000원 | 추정, [미확인] |
| 합계 (범용 모델 기준) | **약 2.5만~4만원** | **약 23만~40만원** | |

매물 사진 쇼츠 가정: 1편 30초, 대본 약 220자, 사진 8장

| 항목 | 30편/월 | 300편/월 | 근거 |
|---|---|---|---|
| 대본 LLM | 약 1,000원 | 약 10,000원 | 추정 |
| TTS 구글 Chirp 3 HD | 0원 | 0원 | 월 100만 자 무료 한도 안(300편 = 약 6.6만 자) |
| 또는 ElevenLabs API (1,000자 0.08달러) | 약 740원 | 약 7,400원 | 220자 x 0.08달러/1000 |
| 또는 타입캐스트 API 라이트 | 21,000원 | 21,000원 | 월 15달러, 20만 자 포함 |
| 또는 CLOVA Voice Premium | 90,000원 | 90,000원 | 기본료 |
| Ken Burns 렌더 | 0원 | 0원 (전기료·PC 시간) | |
| AI 영상 옵션 (편당 10초, Veo Lite 720p) | 약 21,000원 | 약 210,000원 | 10초 x 0.05달러 |
| 합계 (AI 영상 없이) | **약 0.2만~2.5만원** | **약 1만~3만원** | |
| 합계 (AI 영상 10초 포함) | 약 2.5만~4.5만원 | 약 22만~24만원 | |

요약: 원가는 매물 1건당 가상 연출 약 700~1,300원, 쇼츠 약 50~100원(AI 영상 넣으면 약 800원). 원가보다 **사람이 승인하는 시간**이 진짜 비용입니다. 300건이면 건당 3분만 봐도 15시간입니다.

### (d) 한국 법규·규정 체크리스트

광고 자체
- [ ] 영상·사진 광고에 명시사항이 다 있는가: 중개사무소 명칭, 소재지, 연락처, 등록번호, 개업공인중개사 성명 + 매물의 소재지, 면적, 가격(단일 가격), 종류, 거래 형태, (건축물) 총 층수, 사용승인일, 방향, 방·욕실 수, 입주가능일, 주차대수, 관리비, 위반건축물 여부. 영상 광고에서 화면 안에 넣어야 하는지 설명란으로 충분한지는 **확인 못 했습니다**. 둘 다 넣으세요.
- [ ] 대본의 숫자가 등록한 매물 정보와 완전히 같은가 (LLM이 지어낸 숫자 0개)
- [ ] 과장 표현(최고, 유일, 확정 수익 등)이 없는가
- [ ] 계약이 끝난 매물의 영상·사진을 바로 내리는 절차가 있는가 (삭제 요청 통보 후 3일 넘기면 과태료 대상으로 보도됨)
- [ ] 의뢰받지 않은 매물, 다른 집 사진을 쓰지 않았는가

AI 사용
- [ ] 연출 사진에 "AI 가상 연출" 표시가 잘 보이는가 (작은 글씨 금지)
- [ ] 연출 사진마다 원본 사진을 같이 올렸는가
- [ ] 구조, 창, 전망, 하자, 옵션을 바꾸지 않았는가 (승인자가 확인했다는 기록)
- [ ] 유튜브 업로드 때 AI 사용 표시를 켰는가 (연출 사진·AI 영상 포함 시)
- [ ] 네이버 클립에 올릴 때 AI 표시를 했는가
- [ ] 원본, 프롬프트, 모델 이름, 승인자, 날짜를 3년 이상 보관하는가 (보관 기간은 제 권고)

권리·개인정보
- [ ] 집주인(임대 중이면 세입자도)에게 사진 촬영·광고·AI 연출 동의를 받았는가
- [ ] 사진에 사람 얼굴, 가족사진, 차량 번호, 우편물, 동·호수가 안 보이는가
- [ ] 목소리는 정식 제공 목소리이거나 본인 동의를 받은 것인가
- [ ] 배경음, 글꼴이 상업 이용 가능한가

판매할 때
- [ ] 고객은 개업공인중개사만 받는다 (등록번호 확인). 중개보조원·무자격자 요청은 거절
- [ ] 광고 게시 주체는 고객 중개사 본인이다. 내 채널에 남의 매물을 대신 올리지 않는다 (제18조의2 제3항 위험, 그리고 공동중개가 아니면 내가 그 매물 광고의 책임자가 됨)
- [ ] 결과물에 AI 표시가 기본으로 들어간다 (AI 기본법 대비)

### (e) 실제로 파는 길

한국 시장에 이미 있는 것

| 서비스 | 형태 | 가격 | 신뢰도 |
|---|---|---|---|
| 크몽 "AI 가상 스테이징 원룸 아파트 상가 매물사진" (공인중개사 자격 판매자) | 건별 대행 | 12,000원 / 30,000원 / 55,000원 3단계. 몇 장 기준인지는 확인 못 함 | [2차] |
| 크몽 부동산 분양 쇼츠·릴스 제작 | 건별 대행 | 99,000원 / 149,000원 / 249,000원, 출장비 서울 5만원 (오래된 정보일 수 있음) | [2차] |
| 중개PD | 공인중개사 전용 앱, 릴스 1분 제작, AI 성우, 금지어 자동 교정 | 프로 월 19,900원(할인가)이라는 자료 1건. 공식 확인 못 함 | [2차, 미확인] |
| 엘리티아 AI | 블로그·매물 영상 자동 제작 구독 | 라이트 월 30만원부터, 매물 영상 월 3~16편 | [2차] |
| 방쇼(BangShow) | 매물 선택 → AI 숏폼 → SNS 자동 업로드 | 가격 못 찾음 | [미확인] |
| 비디오스튜 | 매물 주소(URL) → 템플릿 영상 | 프로 월 6만원대라는 글 | [2차] |
| 고급 영상 업체 | 촬영 포함 | 매물 1건 180만원, 월 구독 490만원 | [2차] |
| 해외 가상 스테이징 | AI | 장당 1~3달러 수준, 사람이 편집하면 장당 20~50달러 | [2차] |

읽는 법: 싼 자동 앱(월 2만원대)과 비싼 대행(건당 10만원 이상) 사이가 비어 있습니다. 혼자 앱을 만들어 중개PD와 가격으로 싸우는 것은 불리합니다. **"사진만 카톡으로 보내면 다음 날 승인 링크가 오는 반(半)대행"** 이 맞는 자리입니다.

가격 아이디어 (시험용 초안, 시장 반응 보고 조정)

| 상품 | 가격(부가세 별도) | 원가 | 메모 |
|---|---|---|---|
| 가상 연출 낱장 | 장당 3,000원 | 약 250원 | 스타일 2개, 원본 비교 이미지 포함 |
| 가상 연출 매물 묶음 | 매물 1건(5장) 12,000원 | 약 1,300원 | 크몽 최저가와 같은 선 |
| 매물 쇼츠 1편 | 9,900원 | 약 100원 | 사진+정보 받아 24시간 안 승인 링크 |
| 쇼츠 + 연출 묶음 | 매물 1건 19,000원 | 약 1,500원 | |
| 월 구독 기본 | 월 49,000원 (매물 5건: 쇼츠 5편 + 연출 15장) | 약 7,000원 | 해지 자유 |
| 월 구독 플러스 | 월 99,000원 (매물 12건) | 약 17,000원 | 사무소 로고·전용 목소리 |
| 초기 설정비 | 30,000원 1회 또는 면제 | | 사무소 정보·로고 틀 만들기 |

- 첫 5곳은 "한 달 무료 + 후기·사례 사용 동의" 조건으로 받으세요. 숫자(문의가 늘었는지)가 다음 영업의 전부입니다.
- 원가율이 낮아 보이지만 승인·수정·응대 시간이 건당 10~20분 듭니다. 혼자서는 월 100건 안팎이 현실적 한계입니다.

판매 경로

| 경로 | 장점 | 주의 |
|---|---|---|
| 아는 중개사 직접 소개 (은평·마포·서대문) | 가장 빠름. 내 채널 실적이 곧 견본 | 같은 동네 경쟁자는 꺼릴 수 있음. 다른 구부터 |
| 한국공인중개사협회 지회·분회 모임, 교육 | 신뢰가 높음 | 협회 제휴는 시간이 걸림 |
| 중개사 커뮤니티 (네이버 카페, 오픈채팅, 밴드) | 대상이 정확함 | 홍보 글 규칙이 엄격. 먼저 정보 글로 신뢰 쌓기 |
| 크몽 | 결제·정산이 편함. 이미 비슷한 상품이 팔리고 있음 | 수수료가 있음(요율은 직접 확인). 리뷰가 쌓일 때까지 느림 |
| 숨고 | 견적 요청형 | 견적마다 비용이 드는 구조로 알려짐(확인 필요). 건당 단가가 낮은 상품에는 안 맞을 수 있음 |
| 네이버 스마트스토어 | 검색 유입 | 용역 상품 등록 가능 여부와 AI 이미지 표시 규칙 확인. 통신판매업 신고증을 요구할 수 있음 |
| 내 유튜브·블로그 | "이 영상도 자동으로 만들었습니다" 사례 | 가장 좋은 광고판 |

사업 준비

| 항목 | 내용 | 신뢰도 |
|---|---|---|
| 사업자등록 | 지금 중개업 사업자등록증에 업종을 추가하는 방법이 가장 간단합니다(예: 영상 제작, 광고 대행, 정보서비스 계열). 정확한 업종 코드는 홈택스나 세무사에게 확인 | [일반 지식, 확인 필요] |
| 겸업 | 제 기억으로 겸업 제한(제14조)은 법인인 개업공인중개사에 대한 것이고 개인 개업공인중개사는 다른 일을 할 수 있습니다. 조문을 직접 확인하지 못했으니 협회에 확인하세요 | [미확인] |
| 부가세 | 중개 보수와 마찬가지로 10% 과세. 중개사무소는 대부분 사업자이므로 세금계산서 발행 준비 | [일반 지식] |
| 통신판매업 신고 | 직전 연도 통신판매 거래가 50회 미만이거나 간이과세자면 면제(크몽 공식 안내). 다만 스마트스토어·결제대행사가 신고증을 요구하면 어차피 해야 함. 고객이 전부 사업자(B2B)일 때 달라지는지는 확인 못 함 | [확인됨에 가까움 / 일부 미확인] |
| 결제 | 초기에는 계좌이체 + 세금계산서. 구독이 10곳 넘으면 정기결제 도구 검토 | |

계약·환불 (한 장짜리 이용 약정에 넣을 것)

1. 결과물은 "광고 보조 자료"이며, 광고의 게시와 법적 책임은 고객(개업공인중개사)에게 있다.
2. 고객은 사진과 매물 정보가 사실이고, 집주인 동의를 받았음을 보증한다.
3. 가상 연출은 가구·소품만 추가한다. 구조·창·전망·하자 수정 요청은 받지 않는다.
4. 결과물에는 "AI 가상 연출" 표시가 들어가며 고객은 이를 지우거나 자르지 않는다. 연출 사진은 원본과 함께 게시한다.
5. 수정은 1회 무료. 작업 시작 전 취소는 전액 환불, 승인 링크 발송 뒤에는 환불 없음(대신 재작업 1회). 구독은 다음 결제일 전 언제든 해지.
6. 계약이 끝난 매물의 게시물을 내리는 것은 고객 책임이다(우리는 알림만 제공).
7. 사진 원본과 작업 기록은 일정 기간 보관 후 삭제한다. 고객 목소리 복제는 별도 동의서로 한다.
8. 우리 책임 한도는 해당 건의 이용 요금까지로 한다.

약정서 문구는 변호사나 협회 자문을 한 번 받으세요.

### (f) 위험과 대비

| 위험 | 가능성 | 대비 |
|---|---|---|
| 연출 사진이 구조·하자를 바꿔 허위 광고로 신고됨 | 중 | 자동 검사 2단계 + 사람 승인 + 원본 동시 게재 + 기록 보관 |
| 고객이 워터마크를 잘라 내고 올림 | 중 | 약정 금지 조항, 워터마크를 사진 안쪽에, 원본 비교 이미지를 기본 제공 |
| 부동산 플랫폼이 연출 사진을 허위 사진으로 처리 | 미확인 | 플랫폼에는 원본만. 쓰려면 고객센터에 먼저 질의 |
| 유튜브가 반복 콘텐츠로 보고 수익 정지 | 중~높음 | 매물 쇼츠는 문의 목적, 수익 채널과 분리, 사람 해설·임장 컷 섞기 |
| LLM이 가격·면적을 틀리게 말함 | 중 | 숫자 대조 검사, 승인 화면에 매물 정보와 대본을 나란히 표시 |
| 계약 끝난 매물 영상이 계속 남음 | 높음 | 매물 상태 목록과 연결, 주 1회 점검 알림, 일괄 비공개 버튼 |
| 모델 가격·종료 변화 (실제로 2026년에 여러 모델이 종료·교체됨) | 높음 | 모델 호출을 함수 하나로 감싸고 설정 파일로 교체. 두 회사 이상 붙여 두기 |
| 경쟁 앱이 같은 기능을 더 싸게 | 높음 | 기능이 아니라 대행·점검·지역 전문성으로 차별화 |
| AI 규정이 새로 생김 (국토부·공정위·AI 기본법 계도기간 종료) | 중 | 이미 "표시 + 원본 공개" 방식이면 대부분 대응됨. 분기 1회 점검 |
| 집주인·세입자 항의 (사진, 가상 가구로 인한 오해) | 낮~중 | 사전 동의서, 연출 표시 |
| 혼자 감당 못 할 주문량 | 중 | 구독 인원 상한(예: 15곳), 승인 화면 속도 개선 먼저 |

### (g) 4주 실행 계획

| 주 | 개발 | 영업·서류 |
|---|---|---|
| 1주 | 매물 JSON 틀, Ken Burns, 대본+검사, TTS, 자막까지 연결. 내 매물 3건으로 쇼츠 3편 | API 키 발급, 공식 가격·약관 직접 확인(이 보고서의 [2차]·[미확인] 항목), 집주인 동의서 초안 |
| 2주 | 사무소 정보 표시, 설명란 자동 작성, 승인 페이지 연결, 업로드. 내 매물 10편 올리고 조회·문의 기록 | 구청 또는 협회에 질의 보내기(6장), 아는 중개사 3명에게 견본 보여 주기 |
| 3주 | 가상 연출 시험: 빈방 사진 20장 x 모델 2개, 구조 검사, 워터마크, 비교 이미지. 실패율 표 작성 | 이용 약정 초안, 가격표 초안, 무료 시범 고객 3~5곳 모집 |
| 4주 | 연출 컷을 쇼츠에 연결, 매물 내리기 기능, 고객별 폴더·로고 틀. 시범 고객 매물 처리 | 시범 결과 정리(문의 수, 작업 시간, 원가), 업종 추가, 크몽 상품 등록 초안, 계속할지 판단 |

4주 뒤 판단 기준 (예시)
- 쇼츠 1편 승인까지 사람 시간이 5분 이하인가
- 가상 연출 자동 통과분 중 사람이 걸러 낸 비율이 20% 이하인가
- 시범 고객 5곳 중 2곳 이상이 "돈 내고 쓰겠다"고 하는가
- 구청·협회 답변에 금지 취지가 없는가

### (h) 무엇을 먼저 할까

**매물 사진 쇼츠를 먼저 하세요.**

| 기준 | 매물 사진 쇼츠 | 가상 연출 |
|---|---|---|
| 지금 가진 것과의 거리 | 가까움. ffmpeg·자막·승인 페이지·업로드를 그대로 씀 | 새 검사 로직이 필요 |
| 법 위험 | 낮음. 실제 사진을 그대로 씀 | 중간. 전용 규정이 없고 구조 변경 사고 가능 |
| 원가 | 편당 약 100원 | 건당 약 700~1,300원 |
| 내 사무소에 바로 도움 | 매물마다 영상이 생김 | 공실 매물에만 도움 |
| 팔기 쉬움 | 설명이 쉬움("사진 보내면 영상") | 설명은 쉽지만 책임 문제 설명이 필요 |
| 경쟁 | 앱 경쟁자가 많음 | 국내 전문 서비스는 적어 보임 |

순서: 1~2주에 쇼츠를 내 매물로 완성 → 3주에 가상 연출을 내 매물로 시험 → 4주부터 "쇼츠 기본 + 연출 옵션" 묶음으로 시범 판매. 가상 연출은 경쟁이 적어 차별화 무기가 되지만, 구청·협회 답변과 실패율 숫자를 본 뒤에 남에게 파는 것이 안전합니다.

---

## 5. 팔기 전에 직접 확인할 것 (이번에 확인 못 한 항목)

1. 국가법령정보센터에서 「부당한 중개대상물 표시·광고행위의 유형 및 기준」 현행본(2026-07-03 시행) 전문. 사진 관련 유형이 남아 있는지.
2. 「중개대상물의 표시·광고 명시사항 세부기준」 현행본. 영상 광고에서 명시사항을 어디에 표시해야 하는지.
3. 네이버 부동산, 직방, 다방 고객센터. AI로 가구를 넣은 사진을 올려도 되는지, 표시 방법은 무엇인지.
4. 구글·OpenAI·BFL·ElevenLabs·타입캐스트·네이버클라우드 공식 가격표와 약관(특히 재판매·대행 허용 여부).
5. 유튜브 고객센터 "변경되거나 합성된 콘텐츠 공개" 문서와 Data API의 표시 항목.
6. AI 기본법 계도기간 종료일과 과기정통부 투명성 가이드라인.
7. 개인 개업공인중개사의 겸업 가능 여부, 추가할 업종 코드, 통신판매업 신고 필요 여부(세무사·구청).
8. 크몽·숨고 수수료와 상품 등록 규칙.

## 6. 구청·협회에 보낼 질의 문장 (그대로 쓰셔도 됩니다)

> 개업공인중개사가 의뢰받은 공실 매물의 실제 사진에 AI로 가구와 소품만 추가한 이미지를 만들어, (1) 이미지 안에 "AI 가상 연출"이라고 표시하고 (2) 수정하지 않은 원본 사진을 함께 게시하는 경우, 공인중개사법 제18조의2 제4항의 부당한 표시·광고에 해당하는지 문의드립니다. 건물의 구조, 창문, 전망, 하자, 옵션은 변경하지 않습니다. 또한 유튜브 등 동영상 광고에서 중개사무소 및 중개대상물 명시사항을 영상 화면과 설명란 중 어디에 표시해야 하는지도 함께 문의드립니다.

---

## 7. 출처

법규·정책 (한국)
- 국토교통부 「부당한 중개대상물 표시·광고 행위의 유형 및 기준」 고시 안내: https://www.molit.go.kr/USR/law/m_46/dtl.jsp?r_id=9903
- 국가법령정보센터 「중개대상물의 표시·광고 명시사항 세부기준」: https://www.law.go.kr/행정규칙/중개대상물의표시·광고명시사항세부기준
- 공인중개사법 제18조의2 (케이스노트): https://casenote.kr/법령/공인중개사법/제18조의2
- 부당 표시·광고 고시 (LBOX, 2023-09-21본): https://lbox.kr/v2/statute-admin/부당한중개대상물표시ㆍ광고행위의유형및기준
- 한국경제 "계약완료 매물 방치 단순실수는 구제" (2026-07): https://www.hankyung.com/article/2026070226941
- 한국부동산뉴스 고시 개정 안내: https://www.karnews.or.kr/news/articleView.html?idxno=24531
- 한국부동산뉴스 명시사항 세부기준 개정 안내: https://www.karnews.or.kr/news/articleView.html?idxno=18012
- 머니투데이 "국토부, 허위·미끼매물 중개 광고 기준 정비" (2026-06): https://www.mt.co.kr/estate/2026/06/04/2026060415500020623
- 금강 다온 실무 해설 (2026-07 개정): https://realty99.kr/naver-224355579197/
- 머니투데이 법률칼럼 "공인중개사의 부당한 표시·광고에 대한 과태료": https://news.mt.co.kr/mtview.php?no=2023050118230360511
- 서울시 "건당 200원 벌려다 형사처벌 위기" 불법 광고 적발: https://news.seoul.go.kr/safe/archives/518733
- 법률신문 헌재 단일가격 표시 합헌 결정: https://www.lawtimes.co.kr/news/articleView.html?idxno=225508
- 이뉴스투데이 "뽀샵에 속지 마세요" 허위매물 보도: https://www.enewstoday.co.kr/news/articleView.html?idxno=1481066
- 브런치 "부동산 매물 사진, AI 사용 논란": https://brunch.co.kr/@jabez/103
- AI 기본법 해설 (오픈위키): https://wikidocs.net/blog/@openwiki/28121/
- AI 기본법 계도기간 해설: https://datalaw.kr/posts/ai-basic-law-grace-period-penalty/
- 포인트데일리 "AI기본법 1월 22일 시행, 과태료 1년 계도": https://www.pointdaily.co.kr/news/articleView.html?idxno=287029
- 법률신문 공정위 AI 표시·광고 가이드라인(안): https://www.lawtimes.co.kr/news/articleView.html?idxno=229251 , https://www.lawtimes.co.kr/news/articleViewAmp.html?idxno=228372
- 법률신문 AI 가상인물 광고 표시 의무화: https://www.lawtimes.co.kr/news/articleViewAmp.html?idxno=219126
- MTN "네이버, AI 생성물 표기 이중 기준": https://news.mtn.co.kr/news-detail/2026072417015682342
- 다음뉴스 "네이버, AI 활용 표시 기준 강화": https://v.daum.net/v/20260722060501990
- 나스미디어 플랫폼별 AI 라벨 정책: https://blog.nasmedia.co.kr/entry/2608naspick
- 법률신문 부정경쟁방지법 개정안(AI 산출물 퍼블리시티권): https://www.lawtimes.co.kr/news/articleViewAmp.html?idxno=229874
- SBS Biz 일본 성우 AI 음성 모방 승소: https://biz.sbs.co.kr/amp/article/20000337618
- 크몽 통신판매업 신고 안내: https://kmong.com/support/expert-center/posts/671
- 통신판매업 신고 면제 기준 해설: https://thecheck.co.kr/mail-order-business-report-exemption/

해외 규정
- 캘리포니아 AB 723 법안 원문 (LegiScan): https://legiscan.com/CA/text/AB723/
- CRMLS AB 723 안내: https://kb.crmls.org/knowledgebase/californias-altered-image-law-ca-ab-723-faqs/
- Inman AB 723 해설: https://www.inman.com/2026/01/23/what-you-should-know-about-californias-new-listing-photo-law/
- The Real Deal AB 723 시행 보도: https://therealdeal.com/san-francisco/2026/01/26/ab-723-takes-effect-cracking-down-on-fake-listing-photos
- NAR "When does enhancing listing photos go too far": https://www.nar.realtor/news/real-estate-news/when-does-enhancing-listing-photos-go-too-far
- NAR 변경 사진 관련 기사: https://www.nar.realtor/news/real-estate-news/big-tech-has-a-fix-for-keeping-altered-listing-photos-more-honest
- NorthstarMLS 가상 연출 지침: https://northstarmls.com/insights/guidelines-for-virtual-staging-and-ai-enhanced-listing-photos/
- Florida Realtors: https://www.floridarealtors.org/news-media/news-articles/2026/02/risk-over-perfected-listings
- 보스턴글로브 하우스피싱 (2026-11): https://www.bostonglobe.com/2026/11/25/real-estate/ai-real-estate-listings-massachusetts-new-york-housefishing/

품질 문제
- The Register (2025-08): https://www.theregister.com/2025/08/07/real_estate
- Inman 다각도 연출 문제 (2026-04): https://www.inman.com/2026/04/27/why-your-ai-staged-listing-photos-dont-match-and-how-multi-angle-ai-staging-fixes-it/
- Redfin 가상 연출 가이드: https://www.redfin.com/blog/virtual-staging-ai/
- Houzz 게시판: https://www.houzz.com/discussions/6569863/the-hallucination-trap-ai-renderings

가격 (이미지·영상·음성)
- 구글 Gemini API 가격: https://ai.google.dev/gemini-api/docs/pricing
- BFL(FLUX) 가격: https://docs.bfl.ai/quick_start/pricing , https://bfl.ai/pricing
- GPT Image 가격 정리: https://pricepertoken.com/gpt-image-pricing , https://www.aifreeapi.com/en/posts/gpt-image-1-5-pricing
- Decor8 AI API 가격: https://decor8.ai/api-docs/pricing
- Virtual Staging AI 가격 정리: https://archome.ai/prices/virtual-staging-ai
- 가상 스테이징 API 비교: https://roomagen.com/blog/best-virtual-staging-apis-2026-compared
- 가상 스테이징 비용 정리: https://dev.to/kunstudio/what-virtual-staging-actually-costs-in-2026-and-a-cheaper-per-image-option-4cg2
- Veo 가격 정리: https://www.cloudzero.com/blog/veo-3-pricing/ , https://benchlm.ai/blog/posts/ai-video-generation-models
- Kling API 가격 정리: https://useapi.net/docs/articles/kling-4-api-pricing , https://aireiter.com/blog/kling-api-pricing
- Runway API 가격: https://docs.dev.runwayml.com/guides/pricing/
- ElevenLabs 가격 정리: https://www.cloudzero.com/blog/elevenlabs-pricing/ , https://texttolab.com/blog/elevenlabs-pricing
- 네이버 CLOVA 더빙·Voice 요금제 정책: https://guide.ncloud-docs.com/docs/clovadubbing-serviceplan , https://api.ncloud-docs.com/docs/ai-naver-clovavoice-ttspremium
- 구글 Cloud TTS 가격: https://cloud.google.com/text-to-speech/pricing?hl=en
- 타입캐스트 요금·상업 이용: https://typecast.ai/kr/learn/professional-tts-cost-commercial-use-2026/ , https://typecast.ai/kr/learn/ai-voice-pricing-comparison/
- 수퍼톤 플레이 FAQ: https://www.supertone.ai/en/work/supertone-play-ai-voice-faq-eng

유튜브·네이버 콘텐츠 정책
- 유튜브 채널 수익 창출 정책: https://support.google.com/youtube/answer/1311392?hl=en
- 유튜브 스팸 정책: https://support.google.com/youtube/answer/2801973
- 유튜브 변경·합성 콘텐츠 공개 (고객센터): https://support.google.com/youtube/answer/14328491
- 구글 블로그 "변경·합성 콘텐츠 공개": https://blog.google/intl/en-in/products/platforms/how-were-helping-creators-disclose-altered-or-synthetic-content/
- TechCrunch 2025-07 대량 생산 콘텐츠 정책: https://techcrunch.com/2025/07/09/youtube-prepares-crackdown-on-mass-produced-and-repetitive-videos-as-concern-over-ai-slop-grows
- TechCrunch 2026-07 정책 정리: https://techcrunch.com/2026/07/20/youtube-clarifies-policies-around-ai-slop-and-upsetting-videos/
- Tubefilter 2026-07: https://www.tubefilter.com/2026-07-13/youtube-inauthentic-content-monetization-policy-update/
- 다음뉴스 "유튜브, AI 콘텐츠 수익화 정지 확산" (2026-04): https://v.daum.net/v/20260429142333468
- 네이트뉴스 "유튜브, AI 양산형 영상 수익 자격 박탈 기준 공개" (2026-07): https://m.news.nate.com/view/20260726n02759
- 다음뉴스 "AI 숨기면 클립 광고 수익 없다" (2025-10): https://v.daum.net/v/20251029172424579
- CEO스코어데일리 플랫폼 AI 투명성 규제: https://www.ceoscoredaily.com/page/view/2025103116444827768

국내 경쟁 서비스
- 크몽 AI 가상 스테이징: https://kmong.com/gig/817492
- 크몽 부동산 분양 쇼츠 제작: https://kmong.com/gig/638984
- 중개PD: https://jungaepd.com/
- 엘리티아 AI 요금제: https://www.eliteia.ai/pricing
- 방쇼: https://bangshow.net/
- 비디오스튜 부동산 영상 소개 글: https://refy.kr/real-estate-video-cost-reduction-ai-videostew-price-guide
- 고급 부동산 영상 구독 업체: https://home.otb1004.com/
- Edensign 중개법인용 가상 스테이징: https://edensign.io/solutions/brokerage
