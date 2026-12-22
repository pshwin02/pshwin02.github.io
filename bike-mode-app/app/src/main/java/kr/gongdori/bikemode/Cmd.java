package kr.gongdori.bikemode;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 들은 말을 할 일로 바꿔요. 안드로이드 기능을 쓰지 않아서 컴퓨터에서도 시험할 수 있어요. */
final class Cmd {
    static final int NONE = 0, FAV = 1, OPEN = 2, YT = 3, NAV = 4, COMBO = 5, NEXT = 6, PREV = 7, PAUSE = 8,
            PLAY = 9, VOLUP = 10, VOLDOWN = 11, MUTE = 12, HOME = 13, STOP = 14, TIME = 15, NOTE = 16;

    int type = NONE;
    /** 앱 이름, 검색어, 목적지 */
    String arg = "";
    /** 즐겨찾기 번호(1부터) 또는 화면 조합 번호(0부터) */
    int n;
    /** "naver", "kakao" 또는 null(기본 지도) */
    String map;
    /** 앱을 못 찾으면 유튜브에서 검색해도 되는 말인지 */
    boolean search;

    private static final String[] NAVW = {"안내", "길찾기", "길 찾", "가는 길", "가는길", "길 알려", "가자", "갈래", "데려다"};
    private static final Pattern MAPP = Pattern.compile("^(네이버\\s*(?:지도|맵)|카카오\\s*(?:맵|지도))\\s*(?:으로|로|에서)?\\s*");
    private static final Pattern YTP = Pattern.compile("^유튜브\\s*(?:에서|에|으로|로)?\\s*(.*)$");
    private static final Pattern VERB = Pattern.compile(
            "^(.*?)\\s*(?:좀\\s*)?(검색|찾아|틀어|보여|재생|열어|켜|실행)\\s*(?:해|하)?\\s*(?:줘요|줘|주세요|줄래|봐줘|봐 줘|봐|라)?$");
    /** "메모 ○○", "킵에 ○○ 적어 줘" */
    private static final Pattern NOTE_PRE = Pattern.compile(
            "^(?:구글\\s*)?(?:킵|keep|메모장|메모)(?:에다가|에다|에|로)?\\s*"
                    + "(?:(?:메모|적어|기록)?\\s*(?:해|하)?\\s*(?:줘요|줘|주세요))?\\s*(.*)$", Pattern.CASE_INSENSITIVE);
    /** "○○ 메모해 줘", "○○라고 적어 줘" */
    private static final Pattern NOTE_POST = Pattern.compile(
            "^(.+?)\\s*(?:이라고|라고)?\\s*(?:메모|적어|기록)\\s*(?:해|하)?\\s*(?:놔|둬)?\\s*(?:줘요|줘|주세요)?$");
    private static final Pattern FAVP = Pattern.compile("^(\\d+|일|이|삼|사|오|육|한|두|세|네|다섯|여섯|첫)번");
    private static final String NUMS = "일이삼사오육";
    private static final String[] NUMK = {"한", "두", "세", "네", "다섯", "여섯"};

    static String norm(String s) {
        return s == null ? "" : s.replaceAll("[\\s.,!?~\"'“”‘’]", "").toLowerCase(Locale.ROOT);
    }

    private static boolean has(String t, String... w) {
        for (String x : w) if (t.contains(x)) return true;
        return false;
    }

    private static Cmd of(int type) {
        Cmd c = new Cmd();
        c.type = type;
        return c;
    }

    static Cmd parse(String raw) {
        String s = raw == null ? "" : raw.replaceAll("[.,!?~\"“”‘’]", " ").replaceAll("\\s+", " ").trim();
        String t = norm(s);
        Cmd c = new Cmd();
        if (t.isEmpty()) return c;

        if (has(t, "호출어꺼", "호출어끄", "그만들어", "듣기꺼")) return of(STOP);
        if (t.contains("지도모드")) { c.type = COMBO; c.n = 0; return c; }
        if (t.contains("영상모드")) { c.type = COMBO; c.n = 1; return c; }

        // 메모
        Matcher np = NOTE_PRE.matcher(s);
        if (np.matches()) {
            String rest = np.group(1).trim();
            Matcher open = VERB.matcher(rest);
            // "메모장 열어 줘"는 메모가 아니라 앱 열기예요.
            if (!(open.matches() && open.group(1).trim().isEmpty() && !rest.isEmpty())) {
                Matcher post = NOTE_POST.matcher(rest);
                if (post.matches()) rest = post.group(1).trim();
                c.type = NOTE;
                c.arg = rest;
                return c;
            }
        } else if (!t.startsWith("유튜브")) {
            Matcher post = NOTE_POST.matcher(s);
            if (post.matches()) {
                c.type = NOTE;
                c.arg = post.group(1).trim();
                return c;
            }
        }

        // "유튜브에서 ○○"
        if (t.startsWith("유튜브") && !t.startsWith("유튜브뮤직")) {
            Matcher m = YTP.matcher(s);
            String rest = m.matches() ? m.group(1).trim() : "";
            if (!rest.isEmpty()) {
                Cmd inner = media(norm(rest));
                if (inner != null) return inner;
            }
            Matcher v = VERB.matcher(rest);
            if (v.matches()) rest = v.group(1).trim();
            if (rest.isEmpty()) { c.type = OPEN; c.arg = "유튜브"; return c; }
            c.type = YT; c.arg = rest; return c;
        }

        // 길 안내
        int k = -1;
        for (String w : NAVW) {
            int i = s.indexOf(w);
            if (i >= 0 && (k < 0 || i < k)) k = i;
        }
        if (k >= 0) {
            c.type = NAV;
            String d = s.substring(0, k).trim();
            Matcher m = MAPP.matcher(d);
            if (m.find()) {
                c.map = m.group(1).startsWith("네이버") ? "naver" : "kakao";
                d = d.substring(m.end()).trim();
            }
            c.arg = place(d);
            return c;
        }

        Cmd md = media(t);
        if (md != null) return md;

        if (t.contains("몇시")) return of(TIME);
        if (t.equals("홈") || has(t, "자전거모드", "홈으로", "홈화면", "처음화면", "돌아가")) return of(HOME);

        Matcher f = FAVP.matcher(t);
        if (f.find()) {
            String g = f.group(1);
            int n = 0;
            if (g.matches("\\d+")) n = g.length() > 2 ? -1 : Integer.parseInt(g);
            else if (g.equals("첫")) n = 1;
            else if (NUMS.contains(g)) n = NUMS.indexOf(g) + 1;
            else for (int i = 0; i < NUMK.length; i++) if (NUMK[i].equals(g)) n = i + 1;
            // 없는 번호도 즐겨찾기 말로 봐요. 실행할 때 "7번은 없어요"라고 알려 줘요.
            if (n >= 0) { c.type = FAV; c.n = n; return c; }
        }

        Matcher v = VERB.matcher(s);
        if (v.matches()) {
            String a = v.group(1).trim();
            if (a.isEmpty()) return c;
            c.type = OPEN;
            c.arg = a;
            String verb = v.group(2);
            c.search = !(verb.equals("열어") || verb.equals("켜") || verb.equals("실행"));
            return c;
        }
        // 앱 이름만 말한 경우. 앱이 없으면 못 알아들은 걸로 해요.
        c.type = OPEN;
        c.arg = s;
        return c;
    }

    /** 짧은 말일 때만 재생 조작으로 봐요. 긴 말은 검색어일 수 있어요. */
    private static Cmd media(String t) {
        if (t.length() > 10) return null;
        boolean vol = has(t, "소리", "볼륨", "음량");
        if (vol && has(t, "크게", "키워", "올려", "업", "높여")) return of(VOLUP);
        if (vol && has(t, "작게", "줄여", "내려", "다운", "낮춰")) return of(VOLDOWN);
        if (has(t, "음소거", "조용히")) return of(MUTE);
        if (has(t, "다음", "넘겨", "넘어가", "스킵")) return of(NEXT);
        if (has(t, "이전", "앞에", "전영상", "전곡")) return of(PREV);
        if (has(t, "멈춰", "멈춤", "일시정지", "정지", "스톱", "잠깐만")) return of(PAUSE);
        if (has(t, "재생", "계속", "다시틀어", "플레이")) return of(PLAY);
        return null;
    }

    private static String place(String d) {
        d = d.replaceAll("\\s*(자전거\\s*길|자전거로|자전거)\\s*$", "");
        d = d.replaceAll("\\s*(까지|으로)\\s*$", "");
        if (d.equals("길") || d.equals("자전거")) d = "";
        return d.trim();
    }

    /** "뭐라고 적을까요?"에 대한 대답에서 적을 말만 꺼내요. */
    static String noteText(String raw) {
        Cmd c = parse(raw);
        if (c.type == NOTE && !c.arg.isEmpty()) return c.arg;
        return raw == null ? "" : raw.trim();
    }

    /** "어디로 갈까요?"에 대한 대답에서 목적지만 꺼내요. */
    static String dest(String raw) {
        Cmd c = parse(raw);
        if (c.type == NAV) return c.arg;
        String s = raw == null ? "" : raw.replaceAll("[.,!?~\"“”‘’]", " ").replaceAll("\\s+", " ").trim();
        return place(s);
    }
}
