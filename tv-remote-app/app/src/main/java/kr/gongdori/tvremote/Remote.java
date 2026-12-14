package kr.gongdori.tvremote;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** TV 연결을 붙잡고, 명령을 차례대로 보내요. 앱 전체에 하나만 있어요. */
final class Remote {
    static final String PREF = "tv";
    static final int ST_IDLE = 0, ST_BUSY = 1, ST_PROMPT = 2, ST_ON = 3, ST_FAIL = 4;

    interface Ui {
        void state(int st, String text);

        void done(String text, boolean ok);
    }

    private static Remote inst;

    static synchronized Remote get(Context c) {
        if (inst == null) inst = new Remote(c.getApplicationContext());
        return inst;
    }

    private final Context app;
    private final SharedPreferences pref;
    private final ExecutorService ex = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Tv tv;
    private volatile Ui ui;
    volatile List<Discovery.Found> lastFound = new ArrayList<>();

    private Remote(Context c) {
        app = c;
        pref = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    void setUi(Ui u) {
        ui = u;
    }

    String ip() {
        return pref.getString("ip", "");
    }

    String name() {
        return pref.getString("name", "");
    }

    boolean connected() {
        return tv != null && tv.isOpen();
    }

    private void state(final int st, final String text) {
        final Ui u = ui;
        if (u == null) return;
        main.post(new Runnable() {
            @Override
            public void run() {
                u.state(st, text);
            }
        });
    }

    private void done(final String text, final boolean ok) {
        final Ui u = ui;
        if (u == null) return;
        main.post(new Runnable() {
            @Override
            public void run() {
                u.done(text, ok);
            }
        });
    }

    /** 앱을 열면 미리 연결해 둬요. */
    void connect() {
        ex.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    ensure();
                } catch (Exception e) {
                    state(ST_FAIL, msg(e));
                }
            }
        });
    }

    /** 다른 TV를 골랐어요. */
    void choose(final String ip, final String name, final String brand) {
        ex.execute(new Runnable() {
            @Override
            public void run() {
                dropTv();
                pref.edit().putString("ip", ip).putString("name", name).putString("brand", brand == null ? "" : brand)
                        .remove("mac1").remove("mac2").apply();
                try {
                    ensure();
                } catch (Exception e) {
                    state(ST_FAIL, msg(e));
                }
            }
        });
    }

    /** TV 다시 찾기 */
    void rediscover(final Runnable after) {
        ex.execute(new Runnable() {
            @Override
            public void run() {
                state(ST_BUSY, "집 와이파이에서 TV를 찾고 있어요…");
                lastFound = Discovery.find(app);
                if (lastFound.isEmpty()) state(ST_FAIL, "TV를 찾지 못했어요. TV를 켜고 폰과 같은 와이파이인지 확인해 주세요.");
                else state(connected() ? ST_ON : ST_IDLE, "TV " + lastFound.size() + "대를 찾았어요. 아래에서 골라 주세요.");
                if (after != null) main.post(after);
            }
        });
    }

    /** 처음부터 다시 (허락 열쇠도 지워요) */
    void forget() {
        ex.execute(new Runnable() {
            @Override
            public void run() {
                dropTv();
                pref.edit().clear().apply();
                state(ST_IDLE, "연결을 지웠어요. 다시 연결하면 TV 화면에 허용 창이 떠요.");
            }
        });
    }

    private void dropTv() {
        Tv t = tv;
        tv = null;
        if (t != null) t.close();
    }

    private Tv ensure() throws Exception {
        Tv t = tv;
        if (t instanceof SamsungTv) ((SamsungTv) t).drain();
        if (t != null && t.isOpen()) return t;
        dropTv();
        String ip = ip();
        if (ip.isEmpty()) {
            state(ST_BUSY, "집 와이파이에서 TV를 찾고 있어요…");
            lastFound = Discovery.find(app);
            if (lastFound.isEmpty()) {
                throw new Exception("TV를 찾지 못했어요. TV를 켜고 같은 와이파이인지 확인해 주세요. 자세한 건 위 ‘설정’ → ‘TV 다시 찾기’에서 볼 수 있어요.");
            }
            Discovery.Found f = lastFound.get(0);
            ip = f.ip;
            pref.edit().putString("ip", f.ip).putString("name", f.name).putString("brand", f.brand).apply();
        }
        try {
            t = open(ip);
        } catch (Exception first) {
            if (first.getMessage() != null && first.getMessage().contains("허용")) throw first;
            // 공유기가 TV 주소를 바꿨을 수 있어요. 한 번 다시 찾아봐요.
            state(ST_BUSY, "TV 주소를 다시 찾고 있어요…");
            List<Discovery.Found> again = Discovery.find(app);
            String newIp = null;
            for (Discovery.Found f : again) {
                if (!f.ip.equals(ip)) {
                    newIp = f.ip;
                    pref.edit().putString("ip", f.ip).putString("name", f.name).putString("brand", f.brand).apply();
                    break;
                }
            }
            if (newIp == null) throw first;
            lastFound = again;
            t = open(newIp);
        }
        tv = t;
        return t;
    }

    private Tv open(String ip) throws Exception {
        state(ST_BUSY, "TV에 연결하는 중…");
        String brand = pref.getString("brand", "");
        if (brand.isEmpty() || !ip.equals(ip())) {
            Discovery.Found f = Discovery.probe(ip);
            if (f == null) throw new Exception("이 주소(" + ip + ")에서 TV가 대답하지 않아요. TV가 켜져 있는지 확인해 주세요.");
            brand = f.brand;
            if (ip.equals(ip())) {
                SharedPreferences.Editor b = pref.edit().putString("brand", brand);
                if (name().isEmpty() || name().startsWith("LG TV") || name().equals("TV")) b.putString("name", f.name);
                b.apply();
            }
        }
        String key = pref.getString("key_" + ip, "");
        LgTv.Listener ask = new LgTv.Listener() {
            @Override
            public void prompt() {
                state(ST_PROMPT, "TV 화면에 뜬 ‘허용’을 TV 리모컨으로 눌러 주세요. 처음 한 번만 하면 돼요.");
            }
        };
        Tv t = Discovery.SAMSUNG.equals(brand) ? SamsungTv.open(ip, key, ask) : LgTv.open(ip, key, ask);
        SharedPreferences.Editor e = pref.edit().putString("key_" + ip, t.key());
        if (pref.getString("mac1", "").isEmpty() && pref.getString("mac2", "").isEmpty()) {
            String[] m = t.macs();
            e.putString("mac1", m[0]).putString("mac2", m[1]);
        }
        e.apply();
        if (key.isEmpty()) t.toast("말로 리모컨이 연결됐어요");
        state(ST_ON, (name().isEmpty() ? "TV" : name()) + " 연결됨");
        return t;
    }

    private boolean canWake() {
        return !pref.getString("mac1", "").isEmpty() || !pref.getString("mac2", "").isEmpty();
    }

    /** 꺼진 TV를 깨우고 연결될 때까지 기다려요. */
    private Tv wakeAndWait() throws Exception {
        if (!canWake()) {
            throw new Exception("TV가 꺼져 있는 것 같아요. 처음 한 번은 TV를 켠 상태에서 연결해야 말로 켤 수 있어요.");
        }
        state(ST_BUSY, "TV를 켜는 중…");
        long end = System.currentTimeMillis() + 25000;
        Exception last = null;
        while (System.currentTimeMillis() < end) {
            Discovery.wake(ip(), pref.getString("mac1", ""), pref.getString("mac2", ""));
            try {
                Tv t = open(ip());
                tv = t;
                return t;
            } catch (Exception e) {
                last = e;
                if (e.getMessage() != null && e.getMessage().contains("허용")) throw e;
            }
            Thread.sleep(1500);
        }
        throw new Exception(isSamsung()
                ? "TV가 켜지지 않았어요. 삼성 TV 설정 → 일반 → 네트워크 → 전문가 설정에서 ‘모바일로 TV 켜기’와 ‘IP 원격’을 켜 주세요."
                : "TV가 켜지지 않았어요. LG TV 설정에서 ‘모바일로 TV 켜기’가 켜져 있는지 확인해 주세요.", last);
    }

    void run(final List<Cmd.Act> acts) {
        ex.execute(new Runnable() {
            @Override
            public void run() {
                List<String> said = new ArrayList<>();
                boolean ok = true;
                for (Cmd.Act a : acts) {
                    try {
                        said.add(doAct(a));
                    } catch (Exception e) {
                        ok = false;
                        said.add(msg(e));
                        if (!connected()) state(ST_FAIL, "TV와 연결이 안 돼요");
                        break;
                    }
                }
                done(String.join("\n", said), ok);
            }
        });
    }

    /** 꺼짐 예약 시간이 됐을 때 (뒤에서 불러요) */
    void powerOffNow() {
        try {
            Tv t = ensure();
            if (t instanceof SamsungTv) ((SamsungTv) t).key("KEY_POWER");
            else ((LgTv) t).request("ssap://system/turnOff");
        } catch (Exception ignored) {
        }
        dropTv();
    }

    private String doAct(Cmd.Act a) throws Exception {
        switch (a.type) {
            case Cmd.SLEEP_CANCEL:
                Sleep.cancel(app);
                return "꺼짐 예약을 취소했어요";
            case Cmd.SLEEP: {
                Sleep.set(app, a.n);
                String when = Sleep.text(app);
                Tv t = tv;
                if (t != null && t.isOpen()) t.toast(when + "에 TV가 꺼져요");
                return when + "에 TV를 끌게요 (" + a.n + "분 뒤)";
            }
            case Cmd.POWER_ON: {
                Tv t0 = null;
                try {
                    t0 = ensure();
                } catch (Exception ignored) {
                }
                if (t0 instanceof SamsungTv) {
                    SamsungTv st = (SamsungTv) t0;
                    String ps = st.powerState();
                    if (ps.isEmpty() || ps.equalsIgnoreCase("on")) return "TV는 이미 켜져 있어요";
                    st.key("KEY_POWER");
                    return "TV를 켰어요";
                }
                LgTv t = (LgTv) t0;
                if (t != null) {
                    String st = "";
                    try {
                        st = t.request("ssap://com.webos.service.tvpower/power/getPowerState").optString("state");
                    } catch (Exception ignored) {
                    }
                    if (st.isEmpty() || st.equalsIgnoreCase("Active")) return "TV는 이미 켜져 있어요";
                    try {
                        t.request("ssap://com.webos.service.tvpower/power/turnOnScreen");
                        return "TV 화면을 켰어요";
                    } catch (Exception ignored) {
                    }
                    dropTv();
                }
                wakeAndWait();
                return "TV를 켰어요";
            }
            default:
                break;
        }

        Tv t;
        try {
            t = ensure();
        } catch (Exception e) {
            if (Cmd.POWER_OFF.equals(a.type)) return "TV가 이미 꺼져 있는 것 같아요";
            if (e.getMessage() != null && e.getMessage().contains("허용")) throw e;
            if (!canWake()) throw e;
            t = wakeAndWait();
            Thread.sleep(2500); // 켜지자마자는 앱이 잘 안 열려요
        }
        try {
            return send(t, a);
        } catch (java.io.IOException e) {
            // 연결이 끊겼으면 한 번만 다시 연결해서 해봐요.
            dropTv();
            return send(ensure(), a);
        }
    }

    private boolean isSamsung() {
        return Discovery.SAMSUNG.equals(pref.getString("brand", ""));
    }

    private String send(Tv tv0, Cmd.Act a) throws Exception {
        if (tv0 instanceof SamsungTv) return sendSamsung((SamsungTv) tv0, a);
        LgTv t = (LgTv) tv0;
        switch (a.type) {
            case Cmd.VOL_UP:
            case Cmd.VOL_DOWN: {
                String uri = Cmd.VOL_UP.equals(a.type) ? "ssap://audio/volumeUp" : "ssap://audio/volumeDown";
                int n = Math.max(1, Math.min(a.n, 30));
                for (int i = 0; i < n; i++) t.request(uri);
                return "소리를 " + n + "칸 " + (Cmd.VOL_UP.equals(a.type) ? "올렸어요" : "줄였어요") + volNow(t);
            }
            case Cmd.VOL_SET:
                t.request("ssap://audio/setVolume", new JSONObject().put("volume", a.n));
                return "소리를 " + a.n + "(으)로 맞췄어요";
            case Cmd.MUTE: {
                boolean on = "on".equals(a.arg);
                t.request("ssap://audio/setMute", new JSONObject().put("mute", on));
                return on ? "소리를 껐어요 (음소거)" : "소리를 다시 켰어요";
            }
            case Cmd.POWER_OFF:
                t.request("ssap://system/turnOff");
                dropTv();
                return "TV를 껐어요";
            case Cmd.SCREEN_OFF:
                try {
                    t.request("ssap://com.webos.service.tvpower/power/turnOffScreen");
                } catch (Exception e) {
                    t.request("ssap://com.webos.service.tv.power/turnOffScreen");
                }
                return "화면만 껐어요 (소리는 나와요)";
            case Cmd.SCREEN_ON:
                try {
                    t.request("ssap://com.webos.service.tvpower/power/turnOnScreen");
                } catch (Exception e) {
                    t.request("ssap://com.webos.service.tv.power/turnOnScreen");
                }
                return "화면을 다시 켰어요";
            case Cmd.APP:
            case Cmd.APP_NAME: {
                String[] app = findApp(t, a);
                t.request("ssap://system.launcher/launch", new JSONObject().put("id", app[0]));
                return app[1] + "을(를) 켰어요";
            }
            case Cmd.LIVE:
                t.request("ssap://system.launcher/launch", new JSONObject().put("id", "com.webos.app.livetv"));
                return "TV 방송으로 바꿨어요";
            case Cmd.CH_UP:
            case Cmd.CH_DOWN: {
                int n = Math.max(1, Math.min(a.n, 20));
                for (int i = 0; i < n; i++) {
                    t.request(Cmd.CH_UP.equals(a.type) ? "ssap://tv/channelUp" : "ssap://tv/channelDown");
                }
                return "채널을 " + (n > 1 ? n + "번 " : "") + (Cmd.CH_UP.equals(a.type) ? "올렸어요" : "내렸어요");
            }
            case Cmd.CH_NUM: {
                for (char ch : a.arg.toCharArray()) {
                    t.button(String.valueOf(ch));
                    Thread.sleep(150);
                }
                t.button("ENTER");
                return a.arg + "번 채널로 바꿨어요";
            }
            case Cmd.INPUT:
                t.request("ssap://tv/switchInput", new JSONObject().put("inputId", "HDMI_" + a.n));
                return "HDMI " + a.n + "번으로 바꿨어요";
            case Cmd.BTN: {
                int n = Math.max(1, Math.min(a.n, 20));
                for (int i = 0; i < n; i++) {
                    t.button(a.arg);
                    if (n > 1) Thread.sleep(150);
                }
                return btnName(a.arg) + (n > 1 ? " " + n + "번" : "");
            }
            case Cmd.MEDIA:
                t.request("ssap://media.controls/" + a.arg);
                return "play".equals(a.arg) ? "재생" : "pause".equals(a.arg) ? "일시정지"
                        : "rewind".equals(a.arg) ? "되감기" : "fastForward".equals(a.arg) ? "빨리 감기" : "정지";
            default:
                return "";
        }
    }

    private String sendSamsung(SamsungTv t, Cmd.Act a) throws Exception {
        switch (a.type) {
            case Cmd.VOL_UP:
            case Cmd.VOL_DOWN: {
                int n = Math.max(1, Math.min(a.n, 30));
                t.keys(Cmd.VOL_UP.equals(a.type) ? "KEY_VOLUP" : "KEY_VOLDOWN", n);
                return "소리를 " + n + "칸 " + (Cmd.VOL_UP.equals(a.type) ? "올렸어요" : "줄였어요");
            }
            case Cmd.VOL_SET:
                // 삼성 TV는 숫자로 바로 맞추는 길이 없어서, 끝까지 내린 뒤 그만큼 올려요.
                t.keys("KEY_VOLDOWN", 45);
                t.keys("KEY_VOLUP", Math.min(a.n, 60));
                return "소리를 " + a.n + "(으)로 맞췄어요";
            case Cmd.MUTE:
                t.key("KEY_MUTE");
                return "음소거 버튼을 눌렀어요 (한 번 더 하면 풀려요)";
            case Cmd.POWER_OFF:
                t.key("KEY_POWER");
                dropTv();
                return "TV를 껐어요";
            case Cmd.SCREEN_OFF:
            case Cmd.SCREEN_ON:
                return "삼성 TV는 화면만 끄고 켜기가 안 돼요";
            case Cmd.APP:
            case Cmd.APP_NAME: {
                String[] app = findApp(t, a);
                t.launch(app[0], app.length > 2 ? Integer.parseInt(app[2]) : 2);
                return app[1] + "을(를) 켰어요";
            }
            case Cmd.LIVE:
                t.key("KEY_TV");
                return "TV 방송으로 바꿨어요";
            case Cmd.CH_UP:
            case Cmd.CH_DOWN: {
                int n = Math.max(1, Math.min(a.n, 20));
                t.keys(Cmd.CH_UP.equals(a.type) ? "KEY_CHUP" : "KEY_CHDOWN", n);
                return "채널을 " + (n > 1 ? n + "번 " : "") + (Cmd.CH_UP.equals(a.type) ? "올렸어요" : "내렸어요");
            }
            case Cmd.CH_NUM:
                for (char ch : a.arg.toCharArray()) t.keys("KEY_" + ch, 1);
                t.key("KEY_ENTER");
                return a.arg + "번 채널로 바꿨어요";
            case Cmd.INPUT:
                t.key("KEY_HDMI" + Math.max(1, Math.min(a.n, 4)));
                return "HDMI " + a.n + "번으로 바꿨어요";
            case Cmd.BTN: {
                String k;
                switch (a.arg) {
                    case "BACK":
                        k = "KEY_RETURN";
                        break;
                    default:
                        k = "KEY_" + a.arg;
                }
                int n = Math.max(1, Math.min(a.n, 20));
                t.keys(k, n);
                return btnName(a.arg) + (n > 1 ? " " + n + "번" : "");
            }
            case Cmd.MEDIA: {
                String k = "play".equals(a.arg) ? "KEY_PLAY" : "pause".equals(a.arg) ? "KEY_PAUSE"
                        : "rewind".equals(a.arg) ? "KEY_REWIND" : "fastForward".equals(a.arg) ? "KEY_FF" : "KEY_STOP";
                t.key(k);
                return "play".equals(a.arg) ? "재생" : "pause".equals(a.arg) ? "일시정지"
                        : "rewind".equals(a.arg) ? "되감기" : "fastForward".equals(a.arg) ? "빨리 감기" : "정지";
            }
            default:
                return "";
        }
    }

    private static String volNow(LgTv t) {
        try {
            JSONObject p = t.request("ssap://audio/getVolume");
            int v = p.has("volume") ? p.optInt("volume", -1)
                    : p.optJSONObject("volumeStatus") != null ? p.getJSONObject("volumeStatus").optInt("volume", -1) : -1;
            return v >= 0 ? " (지금 " + v + ")" : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static String btnName(String b) {
        switch (b) {
            case "HOME":
                return "홈";
            case "BACK":
                return "뒤로";
            case "ENTER":
                return "확인";
            case "UP":
                return "위";
            case "DOWN":
                return "아래";
            case "LEFT":
                return "왼쪽";
            case "RIGHT":
                return "오른쪽";
            case "MENU":
                return "설정";
            case "EXIT":
                return "나가기";
            default:
                return b;
        }
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[\\s+_\\-.:]", "");
    }

    /** {앱 id, 보여줄 이름} */
    private static String[] findApp(Tv t, Cmd.Act a) throws Exception {
        List<String> words = new ArrayList<>();
        String label = a.arg;
        if (Cmd.APP.equals(a.type)) {
            for (String[] row : Cmd.APPS) {
                if (row[0].equals(a.arg)) {
                    label = row[1];
                    for (int i = 1; i < row.length; i++) words.add(norm(row[i]));
                }
            }
            if ("coupang".equals(a.arg)) words.add("coupangplay");
            if ("disney".equals(a.arg)) words.add("disney+");
            if ("prime".equals(a.arg)) words.add("primevideo");
            if ("browser".equals(a.arg)) words.add("browser");
        } else {
            words.add(norm(a.arg));
        }
        boolean sam = t instanceof SamsungTv;
        JSONArray apps = null;
        try {
            apps = sam ? ((SamsungTv) t).apps() : ((LgTv) t).apps();
        } catch (Exception ignored) {
        }
        String idKey = sam ? "appId" : "id", titleKey = sam ? "name" : "title";
        if (apps != null) {
            for (int i = 0; i < apps.length(); i++) {
                JSONObject o = apps.optJSONObject(i);
                if (o == null) continue;
                String title = norm(o.optString(titleKey));
                String id = norm(o.optString(idKey));
                for (String w : words) {
                    if (w.isEmpty()) continue;
                    if (title.contains(w) || id.contains(w) || (title.length() > 1 && w.contains(title))) {
                        return new String[]{o.optString(idKey), o.optString(titleKey, label), String.valueOf(o.optInt("app_type", 2))};
                    }
                }
            }
        }
        if (sam) {
            if ("youtube".equals(a.arg)) return new String[]{"111299001912", "유튜브", "2"};
            if ("netflix".equals(a.arg)) return new String[]{"3201907018807", "넷플릭스", "2"};
            if ("disney".equals(a.arg)) return new String[]{"3201901017640", "디즈니+", "2"};
            if ("browser".equals(a.arg)) return new String[]{"org.tizen.browser", "인터넷", "4"};
        } else {
            if ("youtube".equals(a.arg)) return new String[]{"youtube.leanback.v4", "유튜브"};
            if ("netflix".equals(a.arg)) return new String[]{"netflix", "넷플릭스"};
            if ("browser".equals(a.arg)) return new String[]{"com.webos.app.browser", "인터넷"};
        }
        throw new Exception("TV에서 ‘" + label + "’ 앱을 찾지 못했어요. TV에 깔려 있는지 확인해 주세요.");
    }

    static String msg(Exception e) {
        String m = e.getMessage();
        if (m == null || m.isEmpty()) return "잘 안 됐어요. 다시 해 주세요.";
        if (m.contains("Connection refused") || m.contains("timed out") || m.contains("Network is unreachable")
                || m.contains("EHOSTUNREACH") || m.contains("No route")) {
            return "TV에 연결하지 못했어요. TV가 켜져 있고 같은 와이파이인지 확인해 주세요.";
        }
        return m;
    }
}
