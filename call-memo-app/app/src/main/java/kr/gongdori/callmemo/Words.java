package kr.gongdori.callmemo;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * 부동산 통화에서 자주 나오는 단어 사전이에요.
 * 통화 내용에 이 단어들이 얼마나 나오는지 세어서 "부동산 통화인지"를 한 번 더 확인해요.
 * AI에게도 이 사전을 알려줘서 분류할 때 쓰게 해요.
 */
final class Words {
    /** 거래 종류와 돈: 부동산 통화라는 강한 신호 (3점) */
    static final String[] STRONG = {
            "매매", "전세", "월세", "반전세", "전월세", "보증금", "임대", "임차", "임대인", "임차인", "세입자", "집주인",
            "계약금", "중도금", "잔금", "가계약", "계약서", "등기", "등기부", "매물", "급매", "시세", "호가", "실거래",
            "복비", "중개", "중개수수료", "분양", "입주권", "분양권", "재개발", "재건축", "조합원", "전세대출", "근저당",
            "확정일자", "전입", "묵시적", "갱신", "계약갱신", "만기", "명도", "권리금", "관리비"};

    /** 집과 건물을 가리키는 말 (2점) */
    static final String[] HOUSE = {
            "아파트", "빌라", "오피스텔", "원룸", "투룸", "쓰리룸", "주택", "다세대", "다가구", "상가", "사무실", "단지",
            "평수", "평형", "평짜리", "평대", "평 정도", "㎡", "제곱", "동 호수", "호수", "저층", "고층", "탑층", "남향", "동향", "서향",
            "방 두", "방 세", "방 3", "방 2", "베란다", "올수리", "역세권",
            "학군", "초품아", "입주", "공실"};

    /** 집을 찾는 사람이 쓰는 말 */
    static final String[] FIND = {
            "구하", "찾고", "찾는", "알아보", "보러", "볼 수", "보여", "살 집", "이사 가", "이사하", "들어갈", "입주하고",
            "매수", "사려고", "사고 싶", "예산", "대출", "얼마까지", "나온 거", "나온 집", "있어요?", "있나요", "추천"};

    /** 집을 내놓는 사람이 쓰는 말 */
    static final String[] LIST = {
            "내놓", "내놨", "팔려고", "팔고 싶", "매도", "세놓", "세 놓", "세를 놓", "임대 놓", "빼려고", "빼야", "나가려고",
            "세입자 구", "임차인 구", "얼마에 내", "얼마 받", "받고 싶", "제 집", "우리 집", "저희 집", "소유", "집주인인데"};

    /** 우리 동네 단지와 지명 (3점). 설정에서 더 넣을 수 있어요. */
    static final String[] LOCAL = {
            "수색", "증산", "DMC", "디엠씨", "상암", "가재울", "북가좌", "남가좌", "신사동", "응암", "은평", "서대문",
            "파인시티", "수색에코포레", "에코포레", "SK뷰", "에스케이뷰", "아이파크포레", "롯데캐슬", "센트럴자이",
            "아트포레", "자이", "대림한숲", "두산위브", "8구역", "13구역", "수색역", "증산역", "디지털미디어시티"};

    private Words() {
    }

    static final class Result {
        int score;
        int find;
        int list;
        final List<String> hits = new ArrayList<>();

        /** 부동산 통화로 볼 만한가: 점수가 충분하고, 서로 다른 단어가 여러 개 나와야 해요. */
        boolean realEstate() {
            return score >= 10 && hits.size() >= 4;
        }

        /** 찾는 쪽인지 내놓는 쪽인지 단어 수로 본 짐작. 비슷하면 빈 글자. */
        String side() {
            if (find >= list + 2) return "집 찾는 손님";
            if (list >= find + 2) return "집 내놓는 분";
            return "";
        }

        String top(int n) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < hits.size() && i < n; i++) b.append(i > 0 ? ", " : "").append(hits.get(i));
            return b.toString();
        }
    }

    static String[] extra(Context c) {
        String raw = c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE).getString("words", "");
        if (raw == null || raw.trim().isEmpty()) return new String[0];
        List<String> out = new ArrayList<>();
        for (String w : raw.split("[,\\n]")) if (w.trim().length() >= 2) out.add(w.trim());
        return out.toArray(new String[0]);
    }

    static Result score(Context c, String text) {
        Result r = new Result();
        if (text == null || text.isEmpty()) return r;
        add(r, text, STRONG, 3, true);
        add(r, text, LOCAL, 3, true);
        add(r, text, extra(c), 3, true);
        add(r, text, HOUSE, 2, true);
        r.find = add(r, text, FIND, 1, false);
        r.list = add(r, text, LIST, 1, false);
        return r;
    }

    /** 단어마다 나온 횟수를 세요. 같은 단어는 최대 3번까지만 점수로 쳐요. */
    private static int add(Result r, String text, String[] words, int weight, boolean show) {
        int total = 0;
        for (String w : words) {
            int n = 0;
            int at = text.indexOf(w);
            while (at >= 0) {
                n++;
                at = text.indexOf(w, at + w.length());
            }
            if (n == 0) continue;
            total += n;
            r.score += weight * Math.min(n, 3);
            if (show && !r.hits.contains(w)) r.hits.add(w);
        }
        return total;
    }

    /** AI에게 알려줄 사전 글 */
    static String forPrompt(Context c) {
        StringBuilder b = new StringBuilder();
        b.append("\n분류할 때 아래 단어 사전을 참고해요. 이런 단어가 여러 번 나오면 부동산 상담·문의·계약·임대차 통화일 가능성이 높아요.\n");
        b.append("- 거래·돈: ").append(join(STRONG)).append('\n');
        b.append("- 집·건물: ").append(join(HOUSE)).append('\n');
        b.append("- 우리 동네 지명·단지: ").append(join(LOCAL));
        String[] ex = extra(c);
        if (ex.length > 0) b.append(", ").append(join(ex));
        b.append('\n');
        b.append("- 집 찾는 사람의 말: ").append(join(FIND)).append('\n');
        b.append("- 집 내놓는 사람의 말: ").append(join(LIST)).append('\n');
        b.append("단, 단어만 보고 정하지 말아요. 상대방이 실제로 집을 구하거나 내놓으려는 손님일 때만 손님으로 분류해요. ");
        b.append("다른 중개사나 업체와 일 이야기를 하면서 이 단어들이 나온 통화는 \"기타\"예요.\n");
        return b.toString();
    }

    private static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length; i++) b.append(i > 0 ? ", " : "").append(a[i]);
        return b.toString();
    }
}
