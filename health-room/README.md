# 건강 영상실

https://claude.ai/artifact/68arCLKKKK7fy5H8KPNP5Q (slug 298cc266-df27-4f18-94ee-e17e538b5bbf, 소유자만)

건강 쇼츠를 올리기 전에 영상과 대본을 보고, 금지 표현 검사(규칙 113개, research/health/banned_phrases.json)를 통과해야 승인할 수 있는 방.
- 차단 표현·빠진 필수 고지(상품 영상)·대본 없음 → 승인 단추 잠김
- 확인 칸 2개(영상 끝까지 봄, AI 전문가 인물 없음·표시 있음)를 체크해야 승인
- 대본 미리 검사(영상 없이)도 가능

## db `reviews/<id>` (까치영상실과 같은 모양 + 대본)
{ title, kind:"정보 영상"|"상품 영상", product:bool, script, desc, file, made, videos:[{round,asset,at,note}], requests:[{round,at,text}], status, decidedAt, memo, checked, updatedAt }
상태: 검토 대기 → 수정 요청 → 수정 중 → 최종 확인 → 승인/비승인

## PC 자동화가 할 일
건강 쇼츠 완성 → upload_asset 으로 mp4 올리고 db_write 로 reviews 문서 생성(대본 script 꼭 포함) → 수정 요청이면 고쳐서 round 추가 → 승인된 것만 업로드.
규칙을 바꾸면 `python build.py` 로 index.html 다시 만들고 다시 게시.
