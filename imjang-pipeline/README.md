# 임장 영상 자동 편집기

폰으로 **말하면서 찍기만** 하면 → 컴퓨터가 알아서 쇼츠로 편집 → 까치영상실(지평 컴퍼니)로 보냄 → 사장님은 보고 승인.

## 찍는 법 (폰)
1. 평소 카메라로 동영상 촬영.
2. **시작할 때 말하기**: "여기는 수색8구역, 지금 DMC역에서 걸어가는 길 찍을게요"
3. 찍고 싶은 것 찍기 (길, 단지, 상가, 학교…)
4. **끝날 때 한마디**: "역까지 7분 걸렸어요, 상가는 아직 비어 있어요"
5. 끝. 한 현장에서 여러 번 끊어 찍어도 20분 안이면 하나로 묶어요.

→ 처음 설명과 끝 멘트는 꼭 살리고, 중간은 고르게 골라 1분 안으로. 한 말은 자막이 되고, 제목·장소·설명은 Claude가 한 말로 만들어요.

## 폰 → 컴퓨터 자동 전송 (한 번만 설정)
- **구글 드라이브**: 폰에 'Autosync for Google Drive'(또는 FolderSync) 설치 → 카메라 폴더(DCIM/Camera)의 **동영상만** 드라이브 `임장 촬영` 폴더로 자동 업로드(와이파이에서만 권장).
- 컴퓨터에 **Google Drive 데스크톱** 설치 → `G:\내 드라이브\임장 촬영` 으로 보임.
- (삼성 갤러리 ↔ 원드라이브 동기화를 쓰면 원드라이브 폴더를 watch_folder 로 지정해도 돼요.)
- 폴더 안에 `수색8구역` 같은 하위 폴더를 만들어 찍어 두면 그 이름도 참고해요.

## 컴퓨터 설치 (한 번만)
1. Python 3 설치 (python.org, 설치 때 "Add to PATH" 체크)
2. ffmpeg 설치: `winget install Gyan.FFmpeg`
3. 음성 인식: `pip install faster-whisper` (처음 실행 때 모델을 내려받아 몇 분 걸려요)
4. 이 폴더에서 `python imjang.py` 한 번 실행 → `config.json` 이 생겨요. `watch_folder` 확인.
5. Claude Code 가 이 컴퓨터에 있고 claude-artifacts 연결이 돼 있어야 까치영상실로 보낼 수 있어요.
   (도구 이름이 다르면 config 의 `send.allowed_tools` 수정)
6. `run.bat` 더블클릭 → 계속 지켜봐요. 윈도 시작 때 자동 실행하려면 `run.bat` 바로가기를
   `shell:startup` 폴더에 넣으세요.

## config.json 주요 값
| 값 | 뜻 | 기본 |
|---|---|---|
| watch_folder | 폰 영상이 들어오는 폴더 | G:/내 드라이브/임장 촬영 |
| channel | 까치영상실에 표시할 채널 | 집볼레옹 |
| max_seconds | 쇼츠 최대 길이 | 59 |
| group_gap_minutes | 이 시간 안에 찍은 건 한 편으로 묶음 | 20 |
| brand_text | 화면 아래 표시 | 지평부동산 02-304-8489 |
| subtitles / ai_title | 자막·AI 제목 켜기 | true |
| send.mode | `claude` = 자동 전송, `none` = work/outbox 에만 둠 | claude |

## 결과물 위치
- `work/outbox/<id>/` : 아직 못 보낸 것 (다음 바퀴에 다시 보냄)
- `work/sent/<id>/` : 보낸 것 (short.mp4, said.txt=한 말, subs.srt, meta.json)
- `work/transcripts/` : 음성 인식 결과 (다시 하지 않게 저장)

## 그다음 (까치영상실)
`검토 대기` → 고칠 점 → `최종 확인` → `승인`이면 기존 업로드 스크립트로 올리기. (marketing-desk/HANDOFF.md 참고)
