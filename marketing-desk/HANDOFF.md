# 공돌이 마케팅 데스크: 이어서 하기

노트북의 Claude에게 이 파일을 먼저 읽어 달라고 하면 됩니다.
예: "marketing-desk/HANDOFF.md 읽고 마케팅 데스크 이어서 하자"

## 지금 있는 것 (2026-12-10)

- 앱 주소: https://claude.ai/artifact/QNny8FNbit8VjZjNH6XaHV
- 작품 slug: `bd4d230e-1b5a-4079-bafd-3c5d9a22d9a0`
- 코드: 이 폴더의 `index.html` (작품에 올린 것과 같음)
- 브랜치: `claude/beautiful-turing-t33qzt`
- Claude 데스크톱 앱에서 열면 '앱으로 설치' 버튼으로 따로 창을 띄울 수 있음

### 앱에서 되는 것

1. SNS 고르기: 유튜브 쇼츠(채널 5개), 틱톡, 인스타그램, 쓰레드, 네이버 블로그, 네이버 카페(2곳), 티스토리, 페이스북. 끌어다 놓거나 눌러서 넣음. SNS마다 올릴 시간 따로 설정.
2. 사진·영상 넣기: 끌어다 놓기. 작품 저장소(assets)에 올라감, 한 파일 32MB까지.
3. 내용, 말투, 목표 쓰기
4. '샘플 만들기': Claude가 SNS마다 글(제목, 본문, 해시태그)을 씀. 사진은 4장까지 Claude가 보고 씀.
5. 아래에서 '고친 샘플 받기'로 계속 고침. 본문을 직접 고쳐도 됨. 버전 20개까지 남고 되돌릴 수 있음.
6. '확정하고 예약': 캠페인이 `예약` 상태가 되고 SNS마다 `final` 목록이 생김.
7. 학습: 고쳐 달라고 한 말, 확정할 때 처음 샘플과 최종본을 비교해 뽑은 규칙, SNS별 최근 확정 글 3개를 `memory/style`에 저장하고 다음 샘플에 반영. 화면의 '배운 것'에서 지우거나 직접 넣을 수 있음.
8. 작성 중인 것은 클라우드 db에 저장. 어느 기기에서 열어도 아래 목록의 '이어서 하기'로 계속할 수 있음.

### 지평 모드 (까치비서 홍보 데스크)

- 주소 끝에 `#jipyeong`을 붙이면 지평 모드: https://claude.ai/artifact/QNny8FNbit8VjZjNH6XaHV#jipyeong
- 지평 컴퍼니(JIPYEONG COMPANY, slug `ee420fec-2d4d-4cae-b624-f6eedadccf13`)의 '까치비서실'에 '홍보 글 만들기' 버튼과 안내 칸이 있다.
- 올릴 곳이 미리 들어감: 유튜브(지평부동산, 집볼레옹), 네이버 블로그, 지평부동산 카페, 틱톡, 인스타, 쓰레드. 말투 기본값은 '믿음직하게'.
- 사무소 정보(이름, 대표, 주소, 전화, 카톡, 홈페이지)를 샘플에 써도 되는 정보로 넘긴다.
- 캠페인에 `brand:"jipyeong"`이 붙고, 목록은 모드별로 따로 보인다. 학습은 `memory/style-jipyeong`에 따로 쌓인다(공돌이 쪽은 `memory/style`).
- 업로드 작업은 `brand`를 보고 지평 계정(지평 유튜브·지평 카페 등)으로 올려야 한다. 올라간 결과는 지평 컴퍼니 data.json의 `recent`·`upcoming`에도 들어가게 하면 까치비서실 현황에 같이 잡힌다.


### 12/22에 더한 것 (성장 키트 연결)

- 맨 위 '오늘 올릴 영상' 칸: 성장 키트(growth-kit/index.html의 V 목록) 달력에서 오늘 영상을 보여 주고 '이걸로 채우기'로 내용·올릴 곳(유튜브 채널, 블로그, 스레드, 인스타, 지평이면 카페)·시간을 채운다. 지평 모드는 지평부동산·집볼레옹 영상만, 공돌이 모드는 명언·경제·맛집만.
- '남은 n편 샘플 한꺼번에 만들기': 아직 캠페인이 없는 영상마다 샘플을 만들어 '작성 중'으로 저장. 캠페인에 `card`(영상 id)가 붙는다.
- 검사: 샘플 위에 금지 표현(건강 효능, 집값 전망, 투자 권유, 과장)과 출처 누락을 표시. 빨간 줄이 있으면 확정이 막힌다.
- 달력 영상을 바꾸려면 growth-kit/index.html의 V를 고치고, 이 파일의 `const CARDS=`에 같은 배열을 넣는다.
- 따로 만들었던 '공돌이 홍보 에이전트' 화면은 겹쳐서 지웠다.

## 아직 없는 것: 실제 업로드 (다음에 할 일)

앱은 예약 목록만 만든다. SNS에 실제로 올리는 건 컴퓨터의 자동 작업이 해야 한다.
지금 컴퍼니의 쇼츠 업로드 스크립트(유튜브·틱톡·인스타·쓰레드)를 재사용하면 된다.

### 만들 것: '마케팅 데스크 업로드' 자동 작업 (컴퓨터, 10분마다)

1. 작품 db의 `campaigns`에서 `status == "예약"`인 문서를 읽는다.
2. 각 문서의 `final[i]` 중 `status == "대기"`이고 `at <= 지금`인 것만 고른다. `"취소"`는 건너뛴다.
3. `media`의 id마다 `https://claude.ai` 쪽 `/_blob/<id>`로 파일을 받는다(작품 assets). 또는 artifacts 도구의 read_asset으로 받는다.
4. `k`에 맞는 기존 업로드 방법으로 올린다.
   - `yt`: 채널 `ch`에 쇼츠. 제목 `title`, 설명 `text` + `tags`
   - `tt`, `ig`, `th`: 지금 쇼츠 작업이 쓰는 방법 그대로
   - `blog`, `cafe`, `ts`: 지금 블로그·카페·티스토리 작업이 쓰는 방법 그대로
   - `fb`: 아직 연결 없음. 실패로 적고 메모 남기기
5. 결과를 같은 문서의 `results[i] = {status:"올림"|"실패", url, memo, at}`에 적는다. 모두 끝나면 `status: "올림 완료"`.
6. 실패하면 꽁돌이 방(텔레그램)으로 알린다.

### db 모양

```
campaigns/<id> = {
  id, name, brief, tone, goal, status: "작성 중"|"예약"|"올림 완료",
  targets: [{k, ch, at: "YYYY-MM-DDTHH:MM"(한국 시간)}],
  media: [{id, url:"/_blob/<id>", type:"image"|"video", name}],
  versions: [{at, req, note, posts:{"<k>|<ch>": {title, text, tags[]}}}], cur,
  final: [{k, sns, ch, at(ms), title, text, tags[], media[ids], status:"대기"|"취소"}],
  results: {<i>: {status, url, memo, at}},   // 업로드 작업이 씀
  created, updated, confirmed
}
memory/style = { rules:[{t, src, at}], examples:{<k>:[{title,text,at}]} }
```

권한: 주인만 읽고 씀 (`rules: [{path:"", read:"owner", write:"owner"}]`).

## 더 하면 좋은 것

- 컴퍼니 '성과' 화면에 마케팅 데스크로 올린 글의 조회수·문의 수 같이 보기
- SNS별 추천 시간을 지난 성과로 자동 제안
- 지평부동산 매물에서 바로 캠페인 만들기(매물 카드의 '홍보하기' 버튼)

---

## 지평 컴퍼니 · 까치영상실 (부동산 쇼츠 검수만)

지평 컴퍼니 페이지(https://claude.ai/artifact/WRReejmnCeBqokB4jhQZa2#review) 의 **까치영상실** 탭.
지평부동산·집볼레옹 쇼츠는 바로 올리지 않고 여기서 사람이 보고 결정한다. 다른 채널(명언·경제·맛집)은 기존대로.

흐름: `검토 대기`(1차 샘플) → 고칠 점 보내기 → `수정 요청` → (PC가 집으면) `수정 중` → 고친 영상 올림 → `최종 확인` → `승인` / `비승인`
(최종 확인에서 "한 번 더 고쳐 달라고 하기" 를 누르면 다시 `수정 요청`)

### db: `reviews/<id>` (지평 컴퍼니 아티팩트, 소유자만 읽기·쓰기)
```
{ title, ch: "지평부동산"|"집볼레옹", file, made(ms),
  videos:  [{round, asset, at, note}],   // asset = 아티팩트 assets id, 재생은 /_blob/<asset>
  requests:[{round, at, text}],          // 사장님이 보낸 고칠 점 (예: "0:05 자막이 가격을 가려요")
  status, decidedAt, memo, updatedAt }
```

### PC 파이프라인이 할 일 (노트북/PC 세션에서 만들기)
1. 부동산 쇼츠 렌더 후 **바로 업로드하지 말고**: mp4를 지평 컴퍼니 아티팩트 assets 로 올리고(upload_asset, 32MB 이하)
   `reviews` 문서 생성 `{status:"검토 대기", videos:[{round:1,asset}], requests:[]}`.
2. 주기적으로 `status=="수정 요청"` 인 문서 확인 → `수정 중` 으로 바꾸고 마지막 requests.text 반영해 재렌더
   → 새 asset 업로드, videos 에 `{round:n+1}` 추가, `status:"최종 확인"`.
3. `승인` → 기존 업로드 스크립트로 예약/업로드, memo 에 결과 URL 남김.
4. `비승인` → 업로드하지 않음. memo(사유)는 다음 제작 프롬프트에 학습용으로 반영.

### PC 쇼츠 자동화 프롬프트에 붙일 문장 (그대로 복사)
> 지평부동산·집볼레옹 쇼츠가 완성되면 바로 업로드하지 말 것.
> claude-artifacts 의 upload_asset 으로 mp4 를 JIPYEONG COMPANY(slug ee420fec-2d4d-4cae-b624-f6eedadccf13, shared_live public, artifact_title "JIPYEONG COMPANY")에 올리고,
> db_write 로 `reviews/<날짜-채널-번호>` 를 set: {title, ch, file, made:지금ms, videos:[{round:1, asset:<opaque_id>, at:지금ms, note}], requests:[], status:"검토 대기", updatedAt:지금ms}.
> 실행할 때마다 db_list reviews 를 보고: "수정 요청" → 고쳐서 새 asset 올리고 videos 에 round 추가, status "최종 확인" / "승인" → 업로드 / "비승인" → 건너뜀.

(2026-12-09 클라우드에서 upload_asset + db_write 로 `reviews/test-auto-1` 넣어 경로 동작 확인함)
