# 부동산·동네 상권 공공데이터 목록 (2026-12-10 조사)

중개사무소와 쇼츠 제작에 쓸 수 있는 공개 자료를 한곳에 모았습니다. 수집 프로그램은 `data-collector/` 폴더에 있습니다.

## 먼저 읽을 것

- **이 조사는 Claude 클라우드에서 했고, 여기서는 정부 사이트(data.go.kr, data.seoul.go.kr, reb.or.kr, kosis.kr, schoolinfo.go.kr 등)에 접속이 안 됩니다.** 그래서 공식 문서를 직접 열어 보지 못했고, 검색 결과에 보이는 공식 페이지 요약과 2025~2026년에 실제로 돌아가는 공개 프로그램 코드(깃허브)로 교차 확인했습니다.
- 각 항목의 **확인** 칸 뜻
  - **확인됨**: 공식 페이지 검색 요약 또는 2026년에 실제 호출한 공개 코드 2곳 이상에서 일치
  - **1곳 확인**: 출처가 하나뿐이거나 2025년 3월 자료(PublicDataReader)뿐. 이름 규칙상 맞을 가능성이 높음
  - **미확인**: 기억에 의존. 쓰기 전에 해당 사이트의 명세 페이지를 꼭 확인
- 수집은 **사장님 윈도우 PC**에서 합니다. 키는 `config.json`에만 넣고 깃허브에 올리지 않습니다.

## 1. 공공데이터포털(data.go.kr) 공통 사항

| 항목 | 내용 | 확인 |
|---|---|---|
| 키 받는 법 | 회원가입 → 자료 검색 → "오픈 API" → **활용신청** → 마이페이지에서 인증키 복사. 키는 계정에 하나지만 **API마다 따로 신청**해야 함 | 절차 확인됨, 계정 공통 키 여부는 미확인 |
| 승인 시간 | 국토부 실거래가는 개발·운영 모두 **자동승인**. 승인 뒤 실제 호출까지 보통 1~2시간, 일부 API는 24시간 이상 | 확인됨 |
| 하루 한도 | 국토부 실거래가: **개발계정 10,000회/일(API별)**. 활용사례를 등록하고 운영계정으로 신청하면 증가 | 확인됨 |
| 키 형태 | Encoding 키(% 포함)와 Decoding 키 두 가지. URL에 넣을 때 한 번만 인코딩되어야 함 (수집기는 자동 처리) | 확인됨 |
| 응답 | 기본 XML. 정상이면 `resultCode`가 `000` (예전 서비스는 `00`). 일부 API는 `_type=json` 지원 | 확인됨 |
| 오류 | 게이트웨이 오류는 `<OpenAPI_ServiceResponse><cmmMsgHeader><returnReasonCode>` 형태. 30=미등록 키, 22=한도 초과, 20=접근 거부, 31=기한 만료, 12=서비스 없음 | 오류 구조 확인됨, 코드 번호는 미확인 |
| 활용 기간 | 보통 2년, 연장 신청 가능 | 미확인 |
| 이용 조건 | 각 자료 상세페이지의 "이용허락범위" 칸을 봄. 국토부 실거래가는 대개 "제한 없음"(상업 이용 가능, 출처 표시 권장) | 미확인 |

## 2. 국토교통부 실거래가 (가장 중요)

2024년에 주소가 `openapi.molit.go.kr`에서 **`apis.data.go.kr/1613000/...`** 로 옮겨졌고, 항목 이름이 한글에서 영문(`aptNm`, `dealAmount` …)으로 바뀌었습니다.

- 주소 규칙: `https://apis.data.go.kr/1613000/<서비스명>/get<서비스명>`
- 요청 변수(모두 같음): `serviceKey`, `LAWD_CD`(법정동코드 앞 5자리), `DEAL_YMD`(계약년월 YYYYMM), `pageNo`, `numOfRows`
- 응답: XML `<response><header><resultCode>000</resultCode>…</header><body><items><item>…</item></items><numOfRows/><pageNo/><totalCount/></body></response>`
- 갱신: 매일 (계약 후 30일 안에 신고하므로 최근 1~2개월은 계속 늘어남. 해제되면 같은 행에 `cdealType=O`, `cdealDay=YY.MM.DD`가 채워짐)
- `numOfRows` 최대값은 공식 확인 못 함. 공개 코드들은 1000 또는 99999를 씀. 수집기는 1000 + 쪽 넘김

| 자료 | 포털 번호 | 서비스명 | 확인 |
|---|---|---|---|
| 아파트 매매 **상세** | 15126468 | `RTMSDataSvcAptTradeDev` | 확인됨 (포털 페이지 + 2026-10 코드) |
| 아파트 매매 (기본) | 15126469 | `RTMSDataSvcAptTrade` | 1곳 확인 |
| 아파트 전월세 | 15126474 | `RTMSDataSvcAptRent` | 확인됨 |
| 아파트 분양권전매 | 15126471 | `RTMSDataSvcSilvTrade` | 확인됨 |
| 연립다세대 매매 | 15126467 | `RTMSDataSvcRHTrade` | 확인됨 |
| 연립다세대 전월세 | 15126473 | `RTMSDataSvcRHRent` | 1곳 확인 (변수 LAWD_CD·DEAL_YMD는 포털 요약으로 확인) |
| 오피스텔 매매 | 15126464 | `RTMSDataSvcOffiTrade` | 1곳 확인 |
| 오피스텔 전월세 | 15126475 | `RTMSDataSvcOffiRent` | 1곳 확인 |
| 단독/다가구 매매 | 15126465 | `RTMSDataSvcSHTrade` | 확인됨 |
| 단독/다가구 전월세 | 15126472 | `RTMSDataSvcSHRent` | 1곳 확인 |
| 토지 매매 | 15126466 | `RTMSDataSvcLandTrade` | 확인됨 |
| 상업업무용 매매 | 15126463 | `RTMSDataSvcNrgTrade` | 확인됨 (2026-10 코드) |
| 공장·창고 등 매매 | 15126470 | `RTMSDataSvcInduTrade` | 1곳 확인 |

응답 항목 (PublicDataReader 2025-03 기준, 아파트 매매·전월세는 2026-10 코드와 일치)

| 종류 | 항목 |
|---|---|
| 아파트 매매 상세 | `sggCd` `umdCd` `landCd` `bonbun` `bubun` `roadNm` `roadNmSggCd` `roadNmCd` `roadNmSeq` `roadNmbCd` `roadNmBonbun` `roadNmBubun` `umdNm`(법정동) `aptNm`(단지명) `jibun` `excluUseAr`(전용면적) `dealYear` `dealMonth` `dealDay` `dealAmount`(만원, 쉼표 포함) `floor` `buildYear` `aptSeq`(단지 일련번호) `cdealType`(해제여부) `cdealDay`(해제사유발생일) `dealingGbn`(중개/직거래) `estateAgentSggNm`(중개사 소재지) `rgstDate`(등기일자) `aptDong` `slerGbn`(매도자) `buyerGbn`(매수자) `landLeaseholdGbn` |
| 아파트 전월세 | `sggCd` `umdNm` `aptNm` `jibun` `excluUseAr` `dealYear` `dealMonth` `dealDay` `deposit`(보증금) `monthlyRent`(월세, 0이면 전세) `floor` `buildYear` `contractTerm` `contractType`(신규/갱신) `useRRRight`(갱신요구권) `preDeposit` `preMonthlyRent` |
| 연립다세대 매매 | `sggCd` `umdNm` `mhouseNm`(단지명) `jibun` `buildYear` `excluUseAr` `landAr`(대지권면적) `dealYear` `dealMonth` `dealDay` `dealAmount` `floor` `cdealType` `cdealDay` `dealingGbn` `estateAgentSggNm` `rgstDate` `slerGbn` `buyerGbn` `houseType` |
| 연립다세대 전월세 | 위 + `deposit` `monthlyRent` `contractTerm` `contractType` `useRRRight` `preDeposit` `preMonthlyRent` (해제 항목 없음) |
| 오피스텔 매매 | `sggCd` `sggNm` `umdNm` `jibun` `offiNm`(단지명) `excluUseAr` `dealYear` `dealMonth` `dealDay` `dealAmount` `floor` `buildYear` `cdealType` `cdealDay` `dealingGbn` `estateAgentSggNm` `slerGbn` `buyerGbn` |
| 오피스텔 전월세 | `sggCd` `sggNm` `umdNm` `jibun` `offiNm` `excluUseAr` 날짜 `deposit` `monthlyRent` `floor` `buildYear` `contractType` `contractTerm` `useRRRight` `preDeposit` `preMonthlyRent` |
| 단독/다가구 매매 | `sggCd` `umdNm` `houseType` `jibun`(일부만 공개) `totalFloorAr`(연면적) `plottageAr`(대지면적) 날짜 `dealAmount` `buildYear` 해제·거래유형 항목 |
| 토지 매매 | `sggCd` `sggNm` `umdNm` `jibun` `jimok`(지목) `landUse`(용도지역) `dealArea` `dealingGbn` 날짜 `dealAmount` `cdealType` `cdealDay` `estateAgentSggNm` `shareDealingType`(지분거래) |
| 상업업무용 매매 | `sggCd` `sggNm` `umdNm` `jibun` `buildingType` `buildingUse` `landUse` `floor` 날짜 `dealAmount` `buildYear` `buildingAr` `plottageAr` 해제·거래유형 `shareDealingType` |

수동 대안: 국토부 실거래가 공개시스템 rt.molit.go.kr 에서 엑셀 내려받기 (API 없이 가능, 기간·건수 제한 있음).

## 3. 법정동코드 (LAWD_CD)

행정안전부 법정동코드 전체자료(2023-05 판)에서 직접 찾아 확인했습니다. **확인됨**

| 지역 | 10자리 | LAWD_CD(앞 5자리) |
|---|---|---|
| 서울 은평구 | 1138000000 | **11380** |
| 서울 서대문구 | 1141000000 | **11410** |
| 서울 마포구 | 1144000000 | **11440** |
| 경기 고양시 덕양구 | 4128100000 | **41281** |
| 경기 고양시 일산동구 | 4128500000 | 41285 |
| 경기 고양시 일산서구 | 4128700000 | 41287 |

- 고양시는 구가 있어서 `41280`(고양시 전체)이 아니라 **구 코드**로 불러야 합니다.
- 전체 코드: 행정표준코드관리시스템 code.go.kr → 법정동코드 전체자료 내려받기 (키 불필요).
- API: 행정안전부_행정표준코드_법정동코드 `apis.data.go.kr/1741000/StanReginCd/getStanReginCdList` (미확인)

## 4. 건물·단지 정보

| 자료 | 제공 | 주소·변수 | 형식·갱신 | 확인 |
|---|---|---|---|---|
| 건축물대장 (건축HUB) | 국토교통부 / 공공데이터포털 | `apis.data.go.kr/1613000/BldRgstHubService/` + `getBrTitleInfo`(표제부) `getBrRecapTitleInfo`(총괄표제부) `getBrBasisOulnInfo`(기본개요) `getBrFlrOulnInfo`(층별) `getBrExposPubuseAreaInfo`(전유공용면적) `getBrExposInfo`(전유부) `getBrHsprcInfo`(주택가격) `getBrJijiguInfo`(지역지구) `getBrAtchJibunInfo` `getBrWclfInfo`. 변수: `sigunguCd`(5자리) `bjdongCd`(법정동 뒤 5자리) `platGbCd`(0 대지/1 산) `bun` `ji`(4자리) `numOfRows` `pageNo` `_type=json` | XML/JSON, 매일 | 주소 1곳 확인(2025-03), 변수 미확인 |
| 건축인허가 | 국토교통부 | `apis.data.go.kr/1613000/ArchPmsHubService/getApBasisOulnInfo` 등 | XML/JSON | 1곳 확인 |
| 주택인허가 | 국토교통부 | `apis.data.go.kr/1613000/HsPmsHubService/getHpBasisOulnInfo` 등 | XML/JSON | 1곳 확인 |
| 공동주택 단지 목록 (K-apt) | 국토교통부 (한국부동산원 K-apt) | `apis.data.go.kr/1613000/AptListService3/getSigunguAptList3` 가 폐기되어 **`AptListService4/getSigunguAptList4`** 로 바뀌었다는 2026년 개발자 기록 다수. 변수 `sigunguCode`, `pageNo`, `numOfRows` | XML/JSON | 미확인 (포털 명세로 확인 필요) |
| 공동주택 기본·상세정보 (K-apt) | 국토교통부, 포털 15058453 | 예전 `AptBasisInfoServiceV4` → **`AptBasisInfoServiceV5/getAphusBassInfoV5`, `getAphusDtlInfoV5`** 로 바뀌었다는 기록. 변수 `kaptCode`. 세대수(`kaptdaCnt`), 동수, 사용승인일, 주차, 난방, 관리방식 등 | JSON | 미확인 (검색에 보인 포털 영문 페이지는 아직 V4로 표시. 옛 주소는 `NO_OPENAPI_SERVICE_ERROR`가 난다는 보고) |
| 공동주택 단지 식별정보 | 한국부동산원 | `https://api.odcloud.kr/api/AptIdInfoSvc/v1/getAptInfo` `getDongInfo` `getHistInfo` (변수 `page` `perPage` `serviceKey` `cond[…]`) | JSON | 1곳 확인 |
| 공동주택 공시가격 | 국토교통부 | `apis.data.go.kr/1611000/nsdi/ApartHousingPriceService/attr/getApartHousingPriceAttr` (pnu, stdrYear) | XML/JSON, 연 1회 | 미확인 |
| 개별공시지가 | 국토교통부 | `apis.data.go.kr/1611000/nsdi/IndvdLandPriceService/attr/getIndvdLandPriceAttr` | 연 1회 | 미확인 |

K-apt 관리비·시설 화면(k-apt.go.kr)은 열람용이고, 대량 수집은 위 API를 써야 합니다.

## 5. 한국부동산원 R-ONE 통계 (가격지수·거래현황)

2026-08·11에 실제 호출해 정리한 공개 프로젝트(r-one-mcp) 기록과 공식 개발가이드 요약이 일치합니다. **확인됨**

| 항목 | 내용 |
|---|---|
| 키 | **공공데이터포털 키와 별개.** reb.or.kr/r-one → Open API → 인증키 신청 (로그인 필요). 키 없이 부르면 견본으로 5~10건만 나옴 |
| 주소 3개 | `https://www.reb.or.kr/r-one/openapi/SttsApiTbl.do`(통계표 목록, STATBL_ID 없이 부르면 전체 약 770개) · `SttsApiTblItm.do`(지역·항목 코드) · `SttsApiTblData.do`(수치) |
| 공통 변수 | `KEY`, `Type`(xml 기본 / json), `pIndex`, `pSize`(최대 1000) |
| 수치 변수 | `STATBL_ID`(필수) `DTACYCLE_CD`(필수: YY 년, HY 반기, QY 분기, MM 월, WK 주) `START_WRTTIME` `END_WRTTIME` `WRTTIME_IDTFR_ID`(한 시점) `CLS_ID`(지역) `ITM_ID`(항목) `GRP_ID` |
| 시점 형식 | YY=`2024`, MM=`202401`, WK=`202401`(연도+주차), QY·HY=`20240X` |
| 응답 항목 | `STATBL_ID` `DTACYCLE_CD` `WRTTIME_IDTFR_ID` `GRP_ID/NM` `CLS_ID` `CLS_NM` `CLS_FULLNM` `ITM_ID` `ITM_NM` `DTA_VAL`(값) `UI_NM`(단위) `WRTTIME_DESC` |
| 결과 코드 | `INFO-000` 정상, `INFO-200` 자료 없음, `ERROR-290` 키 오류, `ERROR-300` 필수값 누락, `ERROR-336` 1000건 초과, `ERROR-337` 하루 한도 초과. 오류 때는 `<head>` 없이 바로 `<RESULT>` |
| 한도 | 1회 1,000건, 하루 한도 있음(숫자는 공개 자료에서 못 찾음) |
| 주의 | `Type=json`은 한글이 깨진 적이 있어 XML 권장. `CLS_ID`는 하나만 받음. 브라우저에서 직접 호출 불가(서버·PC 프로그램에서만) |
| 갱신 | 주간 아파트 동향은 매주(보통 목요일), 월간은 매월 중순 (발표 요일은 미확인) |
| 이용 조건 | 출처 "한국부동산원" 표시 |

통계표 예 (이름은 `python rone.py --search …`로 다시 확인)

| STATBL_ID | 이름 | 주기 | 확인 |
|---|---|---|---|
| `A_2024_00178` | (월) 지역별 매매지수_아파트 (공동주택 실거래가격지수) | MM | 확인됨 |
| `A_2024_00180` | (분기) 시군구별 매매지수_아파트 | QY | 확인됨 |
| `A_2024_00045` | 전국주택가격동향조사 > 월간 > 아파트 > 매매가격지수 | MM | 1곳 확인 (정확한 표 이름 미확인) |
| `A_2024_00050` | 전국주택가격동향조사 > 월간 > 아파트 > 전세가격지수 | MM | 1곳 확인 |
| `T244183132827305` 등 3개 | 전국주택가격동향조사 > 주간아파트동향 > 매매가격지수 | WK | 1곳 확인 (셋 중 어느 것이 지수·변동률인지 미확인) |
| `A_2024_00900` | (연) 지역별 지가지수 | YY | 확인됨 |

같은 통계 일부는 공공데이터포털에서도 odcloud 형식으로 제공합니다(공공데이터포털 키 사용, 2025-03 기준 주소, 1곳 확인):
`https://api.odcloud.kr/api/WeeklyAptTrendSvc/v1/getAptTradingPriceIndex`(주간 아파트 매매가격지수), `.../HousePriceTrendSvc/v1/getHousePriceIndex`(월간), `.../RealTradingPriceIndexSvc/v1/getAptRealTradingPriceIndex`(실거래가격지수), `.../OfstPriceTrendSvc/v1/getOfstPriceIndex`(오피스텔), `.../CommercialRealEstateLeaseTrendSvc/v1/getLeasePriceIndex`(상업용 임대).

## 6. 청약홈 분양정보 (한국부동산원)

2026년에 실제 돌아가는 공개 프로그램 코드로 항목 이름을 확인했습니다. **확인됨** (금액 항목 외 주택형 세부 항목은 미확인)

| 항목 | 내용 |
|---|---|
| 신청 | 공공데이터포털 "한국부동산원_청약홈 분양정보 조회 서비스" (15098547). 실거래가와 같은 키 |
| 주소 | `https://api.odcloud.kr/api/ApplyhomeInfoDetailSvc/v1/<기능>` |
| 기능 | `getAPTLttotPblancDetail`(APT 분양) `getRemndrLttotPblancDetail`(무순위·잔여) `getUrbtyOfctlLttotPblancDetail`(오피스텔·도시형) `getOPTLttotPblancDetail`(임의공급) `getPblPvtRentLttotPblancDetail`(공공지원 민간임대) + 주택형별 `getAPTLttotPblancMdl` `getRemndrLttotPblancMdl` `getUrbtyOfctlLttotPblancMdl` |
| 변수 | `page`, `perPage`, `serviceKey`, 조건 `cond[항목::EQ]=값` (예: `cond[PBLANC_NO::EQ]`). 응답은 공고일 최신순 |
| 응답 | JSON `{"page","perPage","totalCount","currentCount","matchCount","data":[…]}` |
| 공고 항목 | `HOUSE_MANAGE_NO` `PBLANC_NO` `HOUSE_NM` `HOUSE_SECD_NM` `SUBSCRPT_AREA_CODE_NM`(서울·경기 …) `HSSPLY_ADRES` `TOT_SUPLY_HSHLDCO` `RCRIT_PBLANC_DE`(공고일) `RCEPT_BGNDE`/`RCEPT_ENDDE`(무순위는 `SUBSCRPT_RCEPT_*`, 드물게 `GNRL_RCEPT_*`) `PRZWNER_PRESNATN_DE` `PBLANC_URL` |
| 주택형 항목 | `HOUSE_TY`, `LTTOT_TOP_AMOUNT`(분양 최고가, 만원. 쉼표가 들어오는 경우 있음) |
| 날짜 | 대부분 `2026-08-13`, 임의공급은 `20260813` |
| 관련 | 경쟁률 `https://api.odcloud.kr/api/ApplyhomeInfoCmpetRtSvc/v1/getAPTLttotPblancCmpet`, 통계 `.../ApplyhomeStatSvc/v1/getAPTReqstAreaStat` 등 (1곳 확인, 각각 따로 활용신청) |
| 한도·갱신 | 매일 갱신. 하루 한도는 포털 상세페이지 확인 (미확인) |

## 7. 서울 열린데이터광장 (data.seoul.go.kr)

| 항목 | 내용 | 확인 |
|---|---|---|
| 키 | data.seoul.go.kr 회원가입 → 인증키 신청. 공공데이터포털 키와 별개 | 확인됨 (발급 소요 시간 미확인) |
| 주소 형식 | `http://openapi.seoul.go.kr:8088/{키}/{json 또는 xml}/{서비스명}/{시작번호}/{끝번호}/{선택 조건…}` | 확인됨 |
| 한도 | **한 번에 최대 1,000건.** 견본 키(`sample`)는 5건. 하루 한도는 일반 키 기준 공식 숫자를 못 찾음. 활용사례를 등록해 심사를 통과하면 제한 없이 사용 | 확인됨(1,000건·견본), 하루 한도 미확인 |
| 응답 | `list_total_count`, `RESULT.CODE`(`INFO-000` 정상), `row[]` | 확인됨 |
| 이용 조건 | 대부분 공공누리 1유형(출처 표시, 상업 이용 가능). 자료별 표시 확인 | 미확인 |

| 자료 | 번호 / 서비스명 | 내용 | 확인 |
|---|---|---|---|
| 서울시 부동산 실거래가 정보 | OA-21275 / `tbLnOpendataRtmsV` | 국토부 자료 연계, 매일 1회. 항목 `RCPT_YR`(접수연도) `CGG_CD` `CGG_NM`(자치구) `STDG_NM`(법정동) `BLDG_NM` `CTRT_DAY`(계약일) `THING_AMT`(금액, 만원) `ARCH_AREA` `LAND_AREA` `ARCH_YR` `BLDG_USG`(건물용도) 등 21개. 서울만 해당(덕양구 없음) | 서비스명·항목 확인됨, 조건 순서 미확인 |
| 서울시 부동산 전월세가 정보 | OA-21276 / `tbLnOpendataRentV` | 전월세 | 번호 확인됨, 서비스명 미확인 |
| 행정동 단위 서울 생활인구(내국인) | OA-14991(번호 미확인, 집계구 단위는 OA-14979) / `SPOP_LOCAL_RESD_DONG` | 시간대별 생활인구. **주의: 통신사 원자료가 250m 격자로 바뀌면서 기존 행정동·집계구 자료 생산이 2026-07-31 이후 끝난다는 공지가 있었음.** 지금은 새 격자 자료를 찾아야 함 | 공지 확인됨, 새 서비스명 미확인 |
| 자치구 단위 생활인구 일별 집계 | OA-15379 | 구 단위 | 번호 확인됨 |
| 상권분석서비스 (우리마을가게) | `VwsmTrdarSelngQq`(추정매출-상권) `VwsmTrdarFlpopQq`(길단위 유동인구) `VwsmTrdarStorQq`(점포) `VwsmTrdarRepopQq`(상주인구) 등 | 분기별. 화면은 golmok.seoul.go.kr | 미확인 |
| 서울 실시간 도시데이터 | `citydata` (`…/citydata/1/5/홍대 관광특구`) | 주요 장소 실시간 인구·혼잡도 | 미확인 |
| 지하철 역별 승하차 | `CardSubwayStatsNew` | 일별 승하차 | 미확인 |
| 정비사업 현황 | 아래 11번 참고 | | |

실거래가는 국토부 API가 원본이고 덕양구까지 한 번에 받으므로, 서울 API는 생활인구·상권용으로만 씁니다.

## 8. KOSIS 국가통계포털 (인구·가구)

| 항목 | 내용 | 확인 |
|---|---|---|
| 키 | kosis.kr/openapi 회원가입 → 활용신청 (바로 발급) | 미확인 |
| 주소 | 통계자료: `https://kosis.kr/openapi/Param/statisticsParameterData.do?method=getList` · 목록: `https://kosis.kr/openapi/statisticsList.do?method=getList` · 설명: `.../statisticsData.do?method=getMeta` · 검색: `.../statisticsSearch.do?method=getList` | 확인됨 |
| 변수 | `apiKey` `orgId`(기관) `tblId`(통계표) `objL1`~`objL8`(분류, `ALL` 가능) `itmId`(항목) `prdSe`(Y/M/Q) `newEstPrdCnt`(최근 n개 시점) 또는 `startPrdDe`/`endPrdDe`, `format=json`, `jsonVD=Y` | 확인됨 |
| 자주 쓰는 표 | 주민등록인구 `orgId=101`, `tblId=DT_1B040A3`(행정구역 시군구별·성별 인구) · 세대수 `DT_1B040B3` · 미분양 주택은 국토교통부(`orgId=116`) 표 | 미확인 (표 번호는 KOSIS에서 "URL 생성"으로 확인) |
| 한도 | 한 번에 받을 수 있는 칸 수 제한이 있음(약 4만 칸). 하루 한도 숫자는 못 찾음 | 미확인 |
| 갱신·조건 | 주민등록인구 매월. 출처 표시("통계청, KOSIS") | 미확인 |

쉬운 방법: KOSIS에서 원하는 표를 연 뒤 "OpenAPI → URL 생성"을 누르면 변수가 채워진 주소가 나옵니다.

관련: 행정안전부 법정동별 주민등록 인구·세대현황 API(공공데이터포털, `apis.data.go.kr/1741000/stdgPpltnHhStus/selectStdgPpltnHhStus`, 미확인), 통계지리정보 SGIS(sgis.kostat.go.kr, 동 경계와 소지역 인구·사업체, 미확인).

## 9. 학교 정보

| 자료 | 주소·변수 | 키 | 확인 |
|---|---|---|---|
| 학교알리미 | `https://www.schoolinfo.go.kr/openApi.do?apiKey=…&apiType=…&pbanYr=…&schulKndCode=…` GET. `sidoCode` `sggCode` `schulKndCode`(02 초, 03 중, 04 고, 05 특수) `apiType`(공시 항목 번호: 학교 기본정보, 학생수, 졸업생 진로 등) | schoolinfo.go.kr에서 네이버·카카오 로그인 → 인증키 신청(사용 목적 입력). 한 번만 신청 | 주소·변수 확인됨, `pbanYr`·`apiType` 번호표·승인 기간 미확인 |
| 나이스 교육정보 개방포털 | `https://open.neis.go.kr/hub/schoolInfo?KEY=…&Type=json&pIndex=1&pSize=100&ATPT_OFCDC_SC_CODE=B10`(서울 B10, 경기 J10) | open.neis.go.kr 가입 → 인증키 | 미확인 |
| 학구도(통학구역) | schoolzone.emac.kr 화면 조회, 공공데이터포털에 경계 파일 | 없음 | 미확인 |

쇼츠 활용: "이 단지 배정 초등학교", "학급당 학생수". 학교별 학업성취 순위 매기기는 민감하니 사실 전달만.

## 10. 상가(상권)정보 — 소상공인시장진흥공단

| 항목 | 내용 | 확인 |
|---|---|---|
| 주소 | `apis.data.go.kr/B553077/api/open/sdsc2/` + `storeListInDong`(행정구역별 상가) `storeListInRadius`(반경) `storeListInRectangle` `storeListInBuilding` `storeListInUpjong`(업종별) `storeListByDate`(수정일자별) `storeOne` `storeZoneInAdmi`(상권) `largeUpjongList`/`middleUpjongList`/`smallUpjongList`(업종 코드) | 1곳 확인(2025-03) |
| 변수 | `serviceKey`, `divId`(`ctprvnCd` 시도 / `signguCd` 시군구 / `adongCd` 행정동), `key`(코드값), `indsLclsCd` 등 업종, `numOfRows`, `pageNo`, `type=json` | 미확인 |
| 내용 | 상호, 업종(대·중·소), 주소, 좌표, 건물 | 1곳 확인 |
| 갱신 | 분기 | 미확인 |
| 대안 | 공공데이터포털에서 "소상공인시장진흥공단_상가(상권)정보" 전국 CSV 파일(분기)을 통째로 받는 편이 쉬움 | 미확인 |

활용: 동별 카페·학원·병원 수, 새로 생긴 업종. 폐업 여부는 정확하지 않으니 "등록 기준"이라고 말해야 합니다.

## 11. 토지이용계획·정비사업

| 자료 | 주소·내용 | 키·한도 | 확인 |
|---|---|---|---|
| V-World 2D 데이터 API | `https://api.vworld.kr/req/data?service=data&request=GetFeature&data=<레이어>&key=…&domain=…&geomFilter=…&page=1&size=1000` (용도지역 `LT_C_UQ111` 등, 연속지적도 `LP_PA_CBND_BUBUN`) | vworld.kr 가입 → 인증키 신청(사용 주소 등록). **개발키 6개월 유효, 만료 전 연장(최대 3회)**, 운영키 전환 가능 | 주소 1곳 확인, 키 조건 확인됨(개발자 기록), 레이어 코드 미확인 |
| V-World 토지이용계획 속성 | `https://api.vworld.kr/ned/data/getLandUseAttr?key=…&pnu=<19자리>&format=json&numOfRows=…&pageNo=…&domain=…` 필지에 걸린 용도지역·지구 | 같은 키. 하루 한도 숫자 못 찾음 | 기능 이름 확인됨, 변수 미확인 |
| 공공데이터포털 토지이용계획 | `apis.data.go.kr/1611000/nsdi/LandUseService/attr/getLandUseAttr` | 공공데이터포털 키 | 미확인 |
| 토지임야 정보 | `apis.data.go.kr/1611000/nsdi/eios/LadfrlService/ladfrlList.xml` | 공공데이터포털 키 | 1곳 확인 |
| 토지이음 (eum.go.kr) | 토지이용계획확인서 열람, 고시·도시계획 | 공식 공개 API는 확인 못 함 (화면 조회) | 미확인 |
| 서울 정비사업 정보몽땅 (cleanup.seoul.go.kr) | 재개발·재건축 구역별 추진 단계, 조합 공개자료 100만 건 이상. 2021-09에 클린업시스템 등을 합쳐 만든 사이트 | **공개 API는 확인 못 함.** 화면 열람용. 자동 수집 금지 여부는 사이트 약관 확인 | 확인됨(사이트 성격), API 없음은 미확인 |
| 서울 열린데이터광장 정비사업 현황 | "서울시 재개발 재건축 정비사업 현황" (서비스명 `upisRebuild`로 알려짐) | 서울 키 | 미확인 |
| 경기데이터드림 (data.gg.go.kr) | `https://openapi.gg.go.kr/<서비스명>?KEY=…&Type=json&pIndex=1&pSize=1000&SIGUN_NM=고양시` 고양시 정비사업·개발 자료 | data.gg.go.kr 키 | 미확인 |

정비사업은 단계가 자주 바뀌고 오보 위험이 크니, 영상에 쓸 때는 구청 고시문·정보몽땅 화면을 직접 확인하고 날짜를 적으세요.

## 12. 그 밖에 쓸 만한 것

| 자료 | 제공 | 접근 | 확인 |
|---|---|---|---|
| 기준금리·주택담보대출 금리 | 한국은행 ECOS | `https://ecos.bok.or.kr/api/StatisticSearch/{키}/json/kr/1/100/{통계표코드}/{주기}/{시작}/{끝}/{항목}` (ecos.bok.or.kr 가입 후 키) | 미확인 |
| 미분양·인허가·착공 | 국토교통부 통계누리 / KOSIS | KOSIS API 또는 stat.molit.go.kr 엑셀 | 미확인 |
| 민간아파트 분양가격 동향 | 주택도시보증공사(HUG) | 공공데이터포털 파일 | 미확인 |
| 개업공인중개사 정보 | 국토교통부 | 공공데이터포털 부동산중개업 정보 API | 미확인 |
| 주소→좌표 | 행안부 도로명주소(juso.go.kr), V-World 지오코더, 카카오 로컬 API | 각 사이트 키. 카카오·네이버 지도 API는 공식 제공이므로 약관 범위 안에서 사용 가능 | 미확인 |
| 온비드 공매 | 캠코 | `http://openapi.onbid.co.kr/openapi/services` (공공데이터포털 키) | 1곳 확인 |
| KB부동산 통계 | KB국민은행 | data.kbland.kr에서 주간·월간 시계열 엑셀 내려받기. **공식 공개 API 아님**(비공식 호출은 약관 확인 필요) | 미확인 |

## 13. API가 없는 곳과 하면 안 되는 것

| 곳 | 상태 | 판단 |
|---|---|---|
| **네이버 부동산** | 공개 API 없음. 이용약관이 자동화 수단(크롤러·매크로)으로 정보를 수집·복제하는 것을 금지 | **긁어오지 않습니다.** 매물·호가 자료는 네이버와 등록 중개사·정보업체의 자산이라, 대량 수집은 약관 위반일 뿐 아니라 저작권법(데이터베이스 제작자 권리)·부정경쟁방지법 문제로 손해배상 판결이 난 사례들이 있습니다(채용정보·숙박정보 사이트 크롤링 사건). 정확한 약관 조항과 판례 번호는 인용 전에 직접 확인하세요 |
| 호갱노노·아실·직방·다방·부동산플래닛 | 공개 API 없음 | 같은 이유로 자동 수집 금지. 화면을 보고 참고만 |
| 네이버 부동산에 올린 **내 매물** | 내 자료 | 내가 가진 원본(매물장, 사진)을 쓰면 됨 |
| 인터넷등기소(등기부) | 유료 열람, 일반용 API 없음 | 건별 열람 |
| KB시세 | 화면·엑셀 제공 | 수치 인용 시 출처 "KB부동산" 표시, 대량 자동 수집 금지 |

대신 쓸 수 있는 것: 호가가 아니라 **실거래가(국토부)** 와 **가격지수(부동산원)**. 이 둘은 공공데이터라 영상에 출처만 적으면 됩니다.

## 14. 우선순위 제안

1. **지금**: 국토부 실거래가 6종 (수집기 완성) → 신고가·전세가율·거래량 쇼츠
2. **다음**: 청약홈 분양정보(같은 키, 수집기에 포함) + R-ONE 주간 지수(별도 키, 수집기에 포함)
3. **그다음**: K-apt 단지 기본정보(세대수·입주년도를 단지 표에 붙이기), 상가정보 CSV(동네 상권 소재)
4. **필요할 때**: 건축물대장·토지이용계획(매물 설명 자동화), 학교알리미, KOSIS 인구

## 조사에 쓴 자료

- 공공데이터포털 국토부 실거래가 상세페이지 검색 요약 (15126463~15126475): 요청 주소, 개발계정 10,000, 자동승인
- PublicDataReader (github.com/WooilJeong/PublicDataReader, 2025-03 판): 실거래가 12종 주소와 항목, 건축물대장·상가정보·부동산원 odcloud·KOSIS·V-World 주소, 법정동코드 파일
- realestate-mcp (github.com/kimju1416/realestate-mcp, 2026-10): 아파트 매매·전월세·분양권·토지·상업용·단독 주소와 `resultCode` 처리
- r-one-mcp (github.com/greenoceanplanet/r-one-mcp, 2026-11): R-ONE 실제 호출 기록, 오류코드, 통계표 ID
- cheongyak-alert (github.com/Jung-Yunho/cheongyak-alert, 2026): 청약홈 항목 이름, 날짜 형식
- 서울 열린데이터광장·학교알리미·KOSIS·R-ONE 개발가이드 페이지의 검색 요약
- K-apt 주소 변경: 여러 깃허브 저장소의 2026년 수정 기록 (공식 명세로 재확인 필요)
