package kr.gongdori.tvremote;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 말한 문장을 TV 명령으로 바꿔요. AI 없이 규칙으로 해서 빠르고, 인터넷이 필요 없어요.
 * "유튜브 켜고 소리 줄여"처럼 여러 개를 한 번에 말해도 돼요.
 */
final class Cmd {
    static final String VOL_UP = "VOL_UP", VOL_DOWN = "VOL_DOWN", VOL_SET = "VOL_SET", MUTE = "MUTE",
            POWER_OFF = "POWER_OFF", POWER_ON = "POWER_ON", SCREEN_OFF = "SCREEN_OFF", SCREEN_ON = "SCREEN_ON",
            APP = "APP", APP_NAME = "APP_NAME", LIVE = "LIVE", CH_UP = "CH_UP", CH_DOWN = "CH_DOWN",
            CH_NUM = "CH_NUM", INPUT = "INPUT", BTN = "BTN", MEDIA = "MEDIA", SLEEP = "SLEEP",
            SLEEP_CANCEL = "SLEEP_CANCEL";

    static final class Act {
        final String type;
        final String arg;
        final int n;

        Act(String type, String arg, int n) {
            this.type = type;
            this.arg = arg == null ? "" : arg;
            this.n = n;
        }

        @Override
        public String toString() {
            return type + (arg.isEmpty() ? "" : ":" + arg) + (n != 0 ? "×" + n : "");
        }
    }

    /** 앱 이름: 말에 나오는 낱말들 → 앱 열쇠 이름 */
    static final String[][] APPS = {
            {"youtube", "유튜브", "유투브", "youtube", "you tube"},
            {"netflix", "넷플릭스", "넷플", "netflix"},
            {"tving", "티빙", "tving"},
            {"wavve", "웨이브", "wavve"},
            {"coupang", "쿠팡", "coupang"},
            {"disney", "디즈니", "disney"},
            {"watcha", "왓챠", "watcha"},
            {"prime", "프라임", "아마존", "prime"},
            {"appletv", "애플", "apple"},
            {"browser", "인터넷", "브라우저", "웹"},
    };

    private Cmd() {
    }

    static List<Act> parse(String said) {
        List<Act> out = new ArrayList<>();
        if (said == null) return out;
        String all = said.toLowerCase(Locale.KOREAN).replaceAll("[!?~…]", " ").replaceAll("\\s+", " ").trim();
        // "켜고", "끄고" 처럼 '고'로 이어 말하면 나눠요.
        String[] parts = all.split("그리고 나서|그리고|그 다음에|그 다음|다음에|하고 |(?<=[가-힣])고 |[,.]");
        for (String p : parts) {
            p = p.trim();
            if (p.isEmpty()) continue;
            Act a = one(p);
            if (a != null) out.add(a);
        }
        return out;
    }

    private static boolean has(String s, String regex) {
        return Pattern.compile(regex).matcher(s).find();
    }

    private static Act one(String s) {
        String ns = s.replace(" ", "");

        // ---- 꺼짐 예약
        if (has(ns, "(예약|타이머|꺼짐|끄기)\\S*(취소|해제|없애|그만)")) return new Act(SLEEP_CANCEL, "", 0);
        int mins = minutes(s);
        if (mins > 0 && has(ns, "(꺼|끄|꺼짐|종료|잘)")) return new Act(SLEEP, "", mins);

        // ---- 음소거
        if (has(ns, "음소거")) {
            boolean off = has(ns, "음소거(해제|풀|꺼|끄|취소|그만)");
            return new Act(MUTE, off ? "off" : "on", 0);
        }
        if (has(ns, "(소리|볼륨|음량)(좀)?(꺼|끄|없애|죽여)") || has(ns, "조용")) return new Act(MUTE, "on", 0);
        if (has(ns, "(소리|볼륨|음량)(좀)?(켜|살려|다시)")) return new Act(MUTE, "off", 0);

        // ---- 소리 크기
        boolean volWord = has(ns, "(소리|볼륨|음량)");
        boolean up = has(ns, "(키워|키우|크게|올려|올리|높여|높이|업|더크)");
        boolean down = has(ns, "(줄여|줄이|작게|낮춰|낮추|내려|내리|다운)");
        if (volWord || ((up || down) && has(ns, "(크게|작게)"))) {
            int num = number(s);
            if (num >= 0 && (has(ns, "\\d+(으로|로|에맞|까지)") || (!up && !down))) {
                return new Act(VOL_SET, "", Math.min(100, num));
            }
            if (up || down) return new Act(up && !down ? VOL_UP : VOL_DOWN, "", steps(s, 2));
        }

        // ---- 화면만 끄기/켜기 (소리는 그대로)
        if (has(ns, "화면(좀)?(꺼|끄)")) return new Act(SCREEN_OFF, "", 0);
        if (has(ns, "화면(좀)?(켜|다시)")) return new Act(SCREEN_ON, "", 0);

        // ---- 되감기/빨리감기 (뒤로/앞으로 보다 먼저)
        if (has(ns, "(되감|뒤로감|뒤로돌려)")) return new Act(MEDIA, "rewind", 0);
        if (has(ns, "(빨리감|앞으로감|빨리돌려)")) return new Act(MEDIA, "fastForward", 0);

        // ---- 앱
        for (String[] app : APPS) {
            for (int i = 1; i < app.length; i++) {
                if (ns.contains(app[i].replace(" ", ""))) return new Act(APP, app[0], 0);
            }
        }

        // ---- 외부 입력
        if (has(ns, "(hdmi|에이치디엠아이|외부입력|입력)")) {
            int num = number(s);
            return new Act(INPUT, "", num > 0 && num < 5 ? num : 1);
        }

        // ---- 방송
        if (has(ns, "(방송|공중파|지상파|라이브|티비보|tv보|텔레비전보)")) {
            if (!has(ns, "채널")) return new Act(LIVE, "", 0);
        }

        // ---- 채널
        boolean chWord = has(ns, "채널");
        int chNum = number(s);
        if (chWord || (chNum > 0 && has(ns, "\\d+번(틀|으로|채널|봐|켜|돌려)"))) {
            if (has(ns, "(올려|위로|다음|업|넘겨|올리)")) return new Act(CH_UP, "", steps(s, 1));
            if (has(ns, "(내려|아래|이전|전채널|다운|내리)")) return new Act(CH_DOWN, "", steps(s, 1));
            if (chNum > 0) return new Act(CH_NUM, String.valueOf(chNum), 0);
            if (chWord) return new Act(CH_UP, "", 1);
        }

        // ---- 재생
        if (has(ns, "(일시정지|일시중지|멈춰|멈춤|정지|스톱|stop|pause|잠깐)")) return new Act(MEDIA, "pause", 0);
        if (has(ns, "(재생|플레이|play|계속봐|다시틀)")) return new Act(MEDIA, "play", 0);

        // ---- 전원
        if (has(ns, "(꺼|끄|끌래|전원끄|잘게|잘래)")) return new Act(POWER_OFF, "", 0);

        // ---- 방향과 버튼
        if (has(ns, "(홈|처음화면|메인화면|첫화면)")) return new Act(BTN, "HOME", 1);
        if (has(ns, "(뒤로|이전화면|돌아가|백)")) return new Act(BTN, "BACK", 1);
        if (has(ns, "(설정|메뉴)")) return new Act(BTN, "MENU", 1);
        if (has(ns, "(나가|종료)")) return new Act(BTN, "EXIT", 1);
        if (has(ns, "(위로|위쪽|올라)") || ns.equals("위")) return new Act(BTN, "UP", steps(s, 1));
        if (has(ns, "(아래로|아래쪽|밑으로|내려가)") || ns.equals("아래")) return new Act(BTN, "DOWN", steps(s, 1));
        if (has(ns, "(왼쪽|왼편|좌로|좌측)")) return new Act(BTN, "LEFT", steps(s, 1));
        if (has(ns, "(오른쪽|오른편|우로|우측)")) return new Act(BTN, "RIGHT", steps(s, 1));
        if (has(ns, "(확인|선택|눌러|엔터|오케이|ok|그거|이거)")) return new Act(BTN, "ENTER", 1);

        // ---- 켜기: "티비 켜" 는 전원, 그 밖의 "○○ 켜/틀어/열어" 는 TV 안 앱 찾기
        Matcher m = Pattern.compile("^(.*?)\\s*(좀\\s*)?(켜|틀어|열어|실행|보여)").matcher(s);
        if (m.find()) {
            String name = m.group(1).replaceAll("(을|를|에서|좀)$", "").trim();
            if (name.isEmpty() || has(name.replace(" ", ""), "^(티비|tv|텔레비전|테레비|티브이|전원|화면)")) {
                return new Act(POWER_ON, "", 0);
            }
            return new Act(APP_NAME, name, 0);
        }
        if (has(ns, "(켜|전원)")) return new Act(POWER_ON, "", 0);
        return null;
    }

    /** "3번", "세 칸", "많이" 같은 횟수 */
    private static int steps(String s, int def) {
        int n = number(s);
        if (n > 0) return Math.min(n, 30);
        String ns = s.replace(" ", "");
        if (has(ns, "(많이|확|팍|훨씬|크게크게)")) return Math.max(def, 5);
        if (has(ns, "(조금|살짝|약간|쪼금)")) return 1;
        return def;
    }

    /** "30분 뒤에", "1시간 반 있다가" → 분. 시간 말이 없으면 0 */
    static int minutes(String s) {
        String ns = s.replace(" ", "");
        if (!has(ns, "(분|시간|시간반)(뒤|후|있다가|이따|지나|되면|만|정도|쯤|에|동안)")) return 0;
        int total = 0;
        Matcher h = Pattern.compile("([0-9]+|[가-힣]+?)시간").matcher(ns);
        if (h.find()) {
            int v = toNum(h.group(1));
            if (v > 0) total += v * 60;
            if (has(ns, "시간반")) total += 30;
        }
        Matcher mm = Pattern.compile("([0-9]+|[가-힣]+?)분").matcher(ns);
        while (mm.find()) {
            int v = toNum(mm.group(1));
            if (v > 0) {
                total += v;
                break;
            }
        }
        return total;
    }

    /** 말 속의 첫 숫자. 없으면 -1 */
    static int number(String s) {
        Matcher d = Pattern.compile("[0-9]+").matcher(s);
        if (d.find()) {
            try {
                return Integer.parseInt(d.group());
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        Matcher c = Pattern.compile("채널\\s*([가-힣]+)").matcher(s);
        if (c.find()) {
            int v = toNum(c.group(1).replaceAll("(번|으로|로)$", ""));
            if (v > 0) return v;
        }
        Matcher w = Pattern.compile("([가-힣]+)\\s*(번|칸|단계|개|만큼|채널)").matcher(s);
        while (w.find()) {
            String word = w.group(1);
            // "세 칸" 은 "세", "열다섯번" 은 "열다섯" 처럼 끝부분에서 숫자 말을 찾아요.
            for (int i = 0; i < word.length(); i++) {
                int v = toNum(word.substring(i));
                if (v > 0) return v;
            }
        }
        return -1;
    }

    private static final String[] TENS = {"", "열", "스물", "서른", "마흔", "쉰", "예순", "일흔", "여든", "아흔"};
    private static final String[][] ONES = {
            {}, {"한", "하나"}, {"두", "둘"}, {"세", "셋", "석"}, {"네", "넷", "넉"}, {"다섯"}, {"여섯"},
            {"일곱"}, {"여덟"}, {"아홉"}};
    private static final String[] SINO = {"", "일", "이", "삼", "사", "오", "육", "칠", "팔", "구"};

    /** "15", "열다섯", "스무", "삼십" → 숫자. 모르면 -1 */
    static int toNum(String w) {
        if (w == null || w.isEmpty()) return -1;
        if (w.matches("[0-9]+")) {
            try {
                return Integer.parseInt(w);
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        if (w.equals("스무")) return 20;
        // 고유어: (열|스물|서른…)(한|두|…)?
        for (int t = TENS.length - 1; t >= 0; t--) {
            String tp = TENS[t];
            if (!w.startsWith(tp)) continue;
            String rest = w.substring(tp.length());
            if (rest.isEmpty()) return t == 0 ? -1 : t * 10;
            for (int o = 1; o < ONES.length; o++) {
                for (String one : ONES[o]) if (rest.equals(one)) return t * 10 + o;
            }
            if (t > 0) break;
        }
        // 한자어: 삼십, 십오, 이십오
        if (w.matches("[일이삼사오육칠팔구]?십[일이삼사오육칠팔구]?")) {
            int i = w.indexOf('십');
            int tens = i == 0 ? 1 : idx(w.charAt(0));
            int ones = i == w.length() - 1 ? 0 : idx(w.charAt(i + 1));
            return tens * 10 + ones;
        }
        if (w.length() == 1) {
            int v = idx(w.charAt(0));
            if (v > 0) return v;
        }
        return -1;
    }

    private static int idx(char c) {
        for (int i = 1; i < SINO.length; i++) if (SINO[i].charAt(0) == c) return i;
        return 0;
    }
}
