# 밤샘 고민 5: 프로그램 점검과 컴퓨터 설치 순서표 (12/11 04:10)

## 1. 이번에 고친 것 (클라우드에서 테스트)
| 고친 곳 | 내용 | 확인 |
|---|---|---|
| imjang.py, listing.py | 자막·글자 파일을 작업 폴더 기준으로 읽게 바꿈. 윈도 `C:` 경로가 ffmpeg 필터에서 깨지는 일을 피하려고 | 두 프로그램 다시 돌려 영상·자막 나옴 |
| imjang.py | `work_folder` 를 상대 경로로 적어도 되게 (프로그램 폴더 기준) | 상대 경로 "work" 로 실행 확인 |
| run.bat, run_listing.bat | `PYTHONUTF8=1` 추가 (윈도 한글 깨짐 방지) | 파일 내용 확인 (윈도에서 실행은 못 해 봄) |
| listing.py | 시작할 때 ffmpeg 없으면 바로 알려 줌 | - |
| imjang.py | **`python imjang.py --check`** 설치 점검 추가. 빠진 것을 한눈에 보여 줌 | 실행 확인 |
| config.example.json | 매물 사진 설정(listing) 포함 | - |

오프라인 테스트: 실거래가 수집기 14개 통과, 건강 수집기 통과, 금지 표현 검사기 자체 점검 통과.

## 2. 아직 확인 못 한 것 (컴퓨터에서 처음 돌릴 때 볼 곳)
1. **윈도에서 실제 실행**: 전부 리눅스에서만 테스트했어요. 글꼴(맑은 고딕), 경로, 한글 파일 이름은 윈도에서 처음 확인.
2. **실제 음성 인식**: 테스트에서는 음성 인식 결과를 직접 넣었어요. faster-whisper 첫 실행 때 모델 내려받기(수백 MB)가 필요.
3. **까치영상실로 자동 전송**: `claude -p` 가 컴퓨터에서 claude-artifacts 도구를 쓸 수 있어야 해요. 도구 이름이 다르면 config 의 `send.allowed_tools` 를 고쳐야 해요. 안 되면 영상은 `work/outbox` 에 남고 다음에 다시 보내요.
4. **정부 API**: 수집기 두 개 모두 실제 서버를 불러 본 적 없음. `python collect.py --check` 부터.
5. **구글 드라이브 폴더 위치**: `G:\내 드라이브\...` 는 가정. 실제 드라이브 글자 확인.
6. **폰 사진 형식**: HEIC 는 못 읽어요. 카메라 설정에서 JPG 로.
7. **홍보 데스크 PC 업로더, 쇼츠 자동화 → 영상실 연결**: 아직 안 만들었어요 (컴퓨터에 있는 기존 스크립트를 봐야 함).

## 3. 설치 순서표 (컴퓨터 앞에서, 약 1~2시간)
컴퓨터의 Claude Code 에서 "night/05-install.md 읽고 설치 도와줘" 라고 하면 같이 해요.

### 0단계: 미리 (오늘 휴대폰으로도 가능)
- [ ] 공공데이터포털(data.go.kr) 가입 → 국토부 실거래가 6종 활용 신청 (아파트·연립다세대·오피스텔의 매매와 전월세)
- [ ] 중개사무소 등록번호 적어 두기
- [ ] 결재함에서 건강 쇼츠, 수익 조건 대비 결재 보기

### 1단계: 기본 도구 (15분)
- [ ] Claude 데스크톱 앱 업데이트 (클라우드에서 컴퓨터 폴더 연결이 막혀 있던 원인일 수 있음)
- [ ] Python 3 설치 (python.org, "Add to PATH" 체크)
- [ ] `winget install Gyan.FFmpeg`
- [ ] 저장소 받기: 브랜치 `claude/beautiful-turing-t33qzt`

### 2단계: 임장 편집기 + 매물 사진 쇼츠 (30분)
- [ ] `pip install faster-whisper`
- [ ] 컴퓨터에 Google Drive 데스크톱 설치, `임장 촬영`·`매물 사진` 폴더 만들기
- [ ] `imjang-pipeline` 에서 `python imjang.py` 한 번 실행 → `config.json` 생김 → 폴더 경로와 등록번호 입력
- [ ] `python imjang.py --check` → 전부 [준비됨] 인지
- [ ] 폰에 Autosync(또는 FolderSync) 설치 → 카메라 동영상을 `임장 촬영` 폴더로
- [ ] 시험: 폰으로 30초 말하며 찍기 → 20분 뒤 까치영상실에 뜨는지
- [ ] `run.bat`, `run_listing.bat` 바로가기를 `shell:startup` 에

### 3단계: 쇼츠 자동화를 영상실로 (30분, Claude 와 같이)
- [ ] 기존 지평·집볼레옹 쇼츠 자동화에 marketing-desk/HANDOFF.md 의 "붙일 문장" 넣기
- [ ] 승인된 것만 업로드되는지 1편으로 확인
- [ ] (건강 채널 시작하면) 건강 쇼츠는 건강 영상실로, 대본(script) 포함

### 4단계: 데이터 수집기 (20분)
- [ ] `data-collector/config.example.json` → `config.json` 복사, 키 입력
- [ ] `python collect.py --check` → 6종 연결 확인 → `python collect.py` → `python report.py`
- [ ] `run_daily.bat` 을 작업 스케줄러에 매일 아침으로
- [ ] (선택) `health-collector` 도 같은 순서

### 5단계: 기기 (나중에)
- [ ] 갤럭시 탭: 지평 컴퍼니·공돌이 컴퍼니·건강 영상실 홈 화면에 추가
- [ ] Home Assistant 두뇌 기기 정하기 (office-automation/README.md)

## 4. 문제가 생기면
| 증상 | 볼 곳 |
|---|---|
| 영상이 안 만들어짐 | `work/outbox/<id>/error.log` |
| 영상실에 안 뜸 | `work/outbox/<id>/send.log`, config 의 `send.allowed_tools` |
| 글자가 네모로 나옴 | config 의 `font_file`, `sub_font_name` |
| 수집기 오류 | `python collect.py --check` 결과, 키 승인 여부 |
