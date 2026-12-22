package kr.gongdori.bikemode;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 설정을 폰 안에만 적어 둬요. */
final class Store {
    static final String YT = "com.google.android.youtube";
    static final String NMAP = "com.nhn.android.nmap";
    static final String KMAP = "net.daum.android.map";
    static final String TALK = "com.kakao.talk";
    static final String KEEP = "com.google.android.keep";
    private static final String[] FAV = {YT, NMAP, TALK, KMAP, "com.nhn.android.naverplayer", ""};
    private static final String[][] COMBO = {{NMAP, YT}, {YT, TALK}};
    static final String[] COMBO_NAME = {"지도 모드", "영상 모드"};

    private Store() {
    }

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("bike", Context.MODE_PRIVATE);
    }

    static String fav(Context c, int i) {
        return i < 0 || i >= FAV.length ? "" : p(c).getString("fav" + i, FAV[i]);
    }

    static void setFav(Context c, int i, String pkg) {
        p(c).edit().putString("fav" + i, pkg).apply();
    }

    /** [위 앱, 아래 앱] */
    static String[] combo(Context c, int i) {
        return new String[]{p(c).getString("ct" + i, COMBO[i][0]), p(c).getString("cb" + i, COMBO[i][1])};
    }

    static void setCombo(Context c, int i, String top, String bottom) {
        p(c).edit().putString("ct" + i, top).putString("cb" + i, bottom).apply();
    }

    static String wake(Context c) {
        return p(c).getString("wake", "헤이 승호");
    }

    static void setWake(Context c, String w) {
        p(c).edit().putString("wake", w.trim()).apply();
    }

    /** 폰이 호출어를 다르게 받아적은 말들. 설정의 "호출어 익히기"로 넣어요. */
    static Set<String> variants(Context c) {
        return new HashSet<>(p(c).getStringSet("variants", new HashSet<String>()));
    }

    static void setVariants(Context c, Set<String> v) {
        p(c).edit().putStringSet("variants", new HashSet<>(v)).apply();
    }

    /** 이 중 하나가 들리면 호출어로 봐요. 띄어쓰기는 빼고 비교해요. */
    static List<String> wakeKeys(Context c) {
        List<String> out = new ArrayList<>();
        String w = wake(c);
        String full = Cmd.norm(w);
        if (full.length() >= 2) out.add(full);
        String[] parts = w.trim().split("\\s+");
        String last = Cmd.norm(parts[parts.length - 1]);
        if (parts.length > 1 && last.length() >= 2 && !out.contains(last)) out.add(last);
        for (String v : variants(c)) {
            String n = Cmd.norm(v);
            if (n.length() >= 2 && !out.contains(n)) out.add(n);
        }
        return out;
    }

    static String map(Context c) {
        return p(c).getString("map", "naver");
    }

    static void setMap(Context c, String m) {
        p(c).edit().putString("map", m).apply();
    }

    static boolean wakeOn(Context c) {
        return p(c).getBoolean("wakeOn", false);
    }

    static void setWakeOn(Context c, boolean on) {
        p(c).edit().putBoolean("wakeOn", on).apply();
    }

    /** 원클릭 주문 버튼 하나의 내용(JSON). 없으면 빈 글자. */
    static String macro(Context c, int i) {
        return p(c).getString("macro" + i, "");
    }

    static void setMacro(Context c, int i, String json) {
        p(c).edit().putString("macro" + i, json).apply();
    }

    static int pillY(Context c) {
        return p(c).getInt("pillY", -1);
    }

    static void setPillY(Context c, int y) {
        p(c).edit().putInt("pillY", y).apply();
    }
}
