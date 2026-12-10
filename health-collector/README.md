# 건강기능식품 수집기

식약처(식품안전나라)의 건강기능식품 품목 정보와 회수·판매중지 정보, 그리고 PubMed 논문 목록을 매일 받아 `data.db` 파일 하나에 쌓습니다. 쇼츠 대본을 쓰기 전에 "이 제품에 신고된 기능성 문구가 뭔지", "회수된 제품은 아닌지", "최근 근거 논문이 뭐가 나왔는지"를 확인하는 용도입니다.

- 필요한 것: 윈도우 PC, 파이썬 3.10 이상. 추가 설치 없음 (파이썬 기본 기능만 사용)
- 파일: `collect.py`(수집), `config.example.json`(설정 견본), `test_offline.py`(시험), `fixtures`(시험용 가짜 자료), `run_daily.bat`(매일 실행용)

> 아직 실제 키로 돌려 보지 못했습니다. 이 작업 환경에서는 식품안전나라와 PubMed 접속이 막혀 있어서, 응답 해석은 지어낸 자료로만 시험했습니다(25개 시험 통과). 주소 형식과 서비스 번호 I0490은 공식 안내 페이지 검색 결과로 확인했지만, 품목 서비스 번호 I0030과 영문 항목 이름은 확인하지 못했습니다. 처음에 꼭 `python collect.py --check`를 돌려 보세요.

## 1. 키 받기 (무료)

| 어디 | 방법 | 꼭 필요한가 |
|---|---|---|
| 식품안전나라 | https://www.foodsafetykorea.go.kr 회원가입 → 위쪽 메뉴 "공공데이터" → "OpenAPI 인증키 신청" → 발급된 인증키 복사 | 품목·회수 수집에 필요 |
| PubMed (NCBI) | https://www.ncbi.nlm.nih.gov 계정 만들기 → Account settings → API Key Management 에서 키 만들기 | 없어도 됨. 없으면 초당 3회, 있으면 초당 10회까지 |

## 2. 설정

1. `config.example.json`을 복사해 이름을 `config.json`으로 바꿉니다.
2. 메모장으로 열어 `foodsafety_key` 자리에 인증키를 붙여넣고 저장합니다.
3. `config.json`은 깃허브에 올라가지 않게 되어 있습니다(`.gitignore`). 키를 다른 곳에 붙여넣지 마세요.

| 설정 이름 | 뜻 | 기본값 |
|---|---|---|
| `foodsafety_key` | 식품안전나라 인증키 | (직접 입력) |
| `ncbi_api_key`, `ncbi_email` | PubMed 키와 연락용 이메일 (선택) | 빈칸 |
| `product_service_id` | 건강기능식품 품목 서비스 번호 | I0030 (미확인. 안 되면 C003으로 바꿔 보세요) |
| `recall_service_id` | 회수·판매중지 서비스 번호 | I0490 (확인됨) |
| `page_size` | 한 번에 받는 건수 | 500 |
| `product_max_pages_per_run` | 하루에 받는 품목 쪽수. 500건 x 20쪽 = 1만 건씩 이어받기 | 20 |
| `product_name_filters` | 제품명에 이 단어가 든 것만 받기. 예: `["루테인", "오메가"]`. 비우면 전체 | 비어 있음 |
| `pubmed_keywords` | 논문 검색어 (영어) | 10개 들어 있음 |
| `pubmed_retmax` | 검색어마다 최신 몇 건 볼지 | 20 |

## 3. 실행

```
python collect.py --check     키와 주소 점검 (각 1건만 호출)
python collect.py             전체 수집
python collect.py --only recalls,pubmed    골라서 수집
python collect.py --report    out\latest.md 요약 만들기
python test_offline.py        인터넷 없이 시험
```

`--check`가 정상이면 받은 자료의 항목 이름이 한 줄로 찍힙니다. 그 이름이 아래 표와 다르면 알려 주세요. 원본은 `raw_json` 칸에 통째로 저장되므로 자료를 잃지는 않습니다.

매일 자동 실행: 윈도우 "작업 스케줄러" → 기본 작업 만들기 → 매일 → 프로그램 시작 → `run_daily.bat` 선택.

## 4. 쌓이는 자료

| 표 이름 | 내용 | 주요 칸 |
|---|---|---|
| `hff_products` | 건강기능식품 품목 | 품목제조번호, 제품명, 업체, 주된 기능성, 섭취방법, 섭취 시 주의사항, 원재료 |
| `recalls` | 회수·판매중지 | 제품명, 유형, 건강기능식품 여부(`is_hff`), 사유, 업체, 등록일, 등급 |
| `pubmed_articles` | 논문 | PMID, 제목, 학술지, 발행일, 저자, 논문 유형, DOI, 주소 |
| `pubmed_hits` | 어떤 검색어로 걸렸는지 | 검색어, PMID |
| `runs` | 실행 기록 | 시각, 작업, 받은 건수, 새 건수, 오류 |

`data.db`는 "DB Browser for SQLite"(무료)로 열어 볼 수 있습니다. 예:

```sql
-- 제품에 신고된 기능성 문구 확인
SELECT product_name, company, functionality, caution FROM hff_products WHERE product_name LIKE '%루테인%';
-- 건강기능식품 회수만
SELECT reg_date, product_name, company, reason FROM recalls WHERE is_hff = 1 ORDER BY reg_date DESC;
-- 메타분석·체계적 문헌고찰만
SELECT pubdate, title, url FROM pubmed_articles WHERE pubtypes LIKE '%Meta-Analysis%' OR pubtypes LIKE '%Systematic Review%';
```

## 5. 자주 나는 오류

| 화면에 나오는 말 | 뜻과 해결 |
|---|---|
| 설정 파일이 없습니다 | `config.example.json`을 복사해 `config.json`으로 만드세요 |
| 응답이 JSON 이 아닙니다 | 인증키가 틀렸거나 사이트 점검 중. 키를 다시 복사해 넣으세요 |
| 식품안전나라 오류 [INFO-300] | 하루 호출 한도 초과. 내일 다시 |
| 응답에 'I0030' 항목이 없습니다 | 서비스 번호가 다릅니다. 식품안전나라 "공공데이터 → 데이터 목록"에서 "건강기능식품 품목제조"를 찾아 번호를 `product_service_id`에 넣으세요 |
| 접속 실패 | 인터넷 연결 또는 사이트 장애. 자동으로 3번 다시 시도합니다 |

## 6. 쓸 때 주의

- 품목 정보의 "주된 기능성"은 그 제품이 신고한 문구입니다. 영상에서는 이 문구를 넘는 표현을 쓰지 마세요.
- 논문 목록은 "읽을거리 찾기"용입니다. 논문 한 편을 근거로 효능을 말하면 안 됩니다.
- 회수 정보는 제조일자·소비기한이 맞는 제품에만 해당합니다. "이 브랜드 전부 위험" 식으로 말하면 안 됩니다.
- 자세한 표현 기준은 `research/health/supplements.md`를 보세요.
