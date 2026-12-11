package kr.gongdori.callmemo;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 통화 녹음을 구글 Gemini에 보내 요약을 받아요.
 * 사장님이 넣은 키가 있을 때만, 요약을 누르거나 자동 요약을 켰을 때만 보내요.
 */
final class Ai {
    static final String HOST = "https://generativelanguage.googleapis.com/v1beta/";
    static final String DEFAULT_MODEL = "gemini-flash-latest";
    static final String LITE_MODEL = "gemini-flash-lite-latest";
    static final int MAX_BYTES = 14 * 1024 * 1024;

    static final String PROMPT = "이 소리는 한국의 부동산 중개사무소(지평부동산) 중개사가 한 전화 통화 녹음이에요.\n"
            + "중개사가 문의손님 장부와 매물장에 옮겨 적을 수 있게 정리해 주세요.\n"
            + "아래 키를 가진 JSON 하나만 답하세요. 값은 모두 한국어 글자예요.\n"
            + "- cat: 아래 셋 중 하나\n"
            + "  \"집 찾는 손님\": 살 집, 전세·월세 집, 상가를 구하려고 문의한 사람\n"
            + "  \"집 내놓는 분\": 자기 집이나 상가를 팔거나 세놓으려고 내놓는 사람\n"
            + "  \"기타\": 그 밖의 모든 통화 (가족, 지인, 다른 중개사, 업체, 광고, 이미 계약한 손님의 단순 연락 등)\n"
            + "- name: 상대방 이름이나 호칭. 이름이 안 나오면 \"전세 찾는 신혼부부\"처럼 알아보기 쉬운 짧은 별명. 기타면 빈 글자도 돼요\n"
            + "- head: 이 통화를 한눈에 알 수 있는 아주 짧은 제목. 띄어쓰기 포함 12자 안쪽, 명사로 끝내요 (예: \"전세 3억5천 문의\", \"단체 식사 예약\", \"늦는다는 연락\", \"붙박이장 시공 완료\")\n"
            + "- summary: 누가 무슨 일로 전화했는지 2~4줄. 기타면 한두 줄\n"
            + "- talk: 대화를 말한 순서대로 옮긴 배열. 항목은 {\"who\": \"나\" 또는 \"상대방\", \"text\": 그 사람이 한 말}\n"
            + "  \"나\"는 이 폰의 주인인 중개사, \"상대방\"은 통화한 사람이에요. 목소리와 말의 내용으로 둘을 구분해요\n"
            + "  인사, 맞장구(네, 아), 되풀이는 빼고 뜻이 있는 말만 넣어요. 말한 표현을 살려 한두 문장으로 적어요\n"
            + "  숫자, 금액, 날짜, 주소, 이름은 들린 그대로 정확히 적어요. 짧은 통화는 전부, 긴 통화는 중요한 말 위주로 최대 20개\n"
            + "cat이 \"집 찾는 손님\"이나 \"집 내놓는 분\"일 때만 아래 칸도 채워요. 기타면 전부 빈 글자로 둬요.\n"
            + "- deal: 거래 종류. \"매매\", \"전세\", \"월세\" 중 통화에 나온 것. 여러 개면 띄어쓰기로 이어요 (예: \"매매 전세\")\n"
            + "- place: 찾는 손님이면 찾는 곳(동네, 단지 이름). 내놓는 분이면 내놓는 집(단지, 동·호수, 주소, 층)\n"
            + "- budget: 찾는 손님이면 예산, 내놓는 분이면 받고 싶은 가격. 통화에서 말한 그대로 (예: \"3억 5,000\", \"보증금 1억 월 80\")\n"
            + "- size: 크기 (예: \"25~33평\", \"84㎡\", \"방 3개\")\n"
            + "- movein: 찾는 손님이면 입주하고 싶은 때, 내놓는 분이면 비워줄 수 있는 때 (예: \"2027년 3월 10일\", \"내년 1~2월\")\n"
            + "- next: 다음에 연락하거나 할 일과 날짜 (예: \"12/14 매물 보내주기\", \"금요일 2시 방문\")\n"
            + "- next_date: 다시 연락하거나 만나기로 한 날짜가 통화에 나왔으면 YYYY-MM-DD 모양으로. 기타 통화라도 약속 날짜가 있으면 적어요. 날짜가 안 나왔으면 빈 글자\n"
            + "- next: (기타 통화도) 약속이나 할 일이 있으면 짧게 (예: \"토요일 6시 단체 식사\")\n"
            + "규칙: 통화에서 실제로 말한 것만 적어요. 말하지 않았거나 안 들린 칸은 빈 글자로 두고, 짐작해서 지어내지 않아요.";

    private Ai() {
    }

    static String key(Context c) {
        String k = c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE).getString("ai_key", "");
        return k == null ? "" : k.trim();
    }

    static boolean auto(Context c) {
        return c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE).getBoolean("ai_auto", true);
    }

    /** 다른 스레드에서 불러야 해요. 실패하면 사람이 읽을 수 있는 이유를 담아 던져요. */
    static JSONObject summarize(Context c, String recUri, String kind, String name, long callTs) throws Exception {
        String key = key(c);
        if (key.isEmpty()) throw new Exception("AI 키가 없어요. 앱 첫 화면의 ‘AI 정리’에 키를 넣어 주세요.");
        Uri uri = Uri.parse(recUri);
        byte[] audio;
        try {
            audio = read(c.getContentResolver().openInputStream(uri));
        } catch (TooBig e) {
            throw new Exception("녹음이 너무 길어요 (14MB 넘음). 아직은 긴 통화를 요약하지 못해요.");
        } catch (Exception e) {
            throw new Exception("녹음 파일을 읽지 못했어요. 파일이 지워졌을 수 있어요.");
        }
        String mime = c.getContentResolver().getType(uri);
        if (mime == null || !mime.startsWith("audio/")) mime = "audio/mp4";
        if (mime.equals("audio/mp4a-latm") || mime.equals("audio/x-m4a") || mime.equals("audio/m4a")) mime = "audio/mp4";
        if (mime.equals("audio/amr-wb") || mime.equals("audio/3gpp")) mime = "audio/amr";

        String day = new java.text.SimpleDateFormat("yyyy-MM-dd (E)", java.util.Locale.KOREAN)
                .format(new java.util.Date(callTs > 0 ? callTs : System.currentTimeMillis()));
        String hint = "\n참고: 통화한 날은 " + day + "예요. ‘내일’, ‘다음 주 화요일’ 같은 말은 이 날을 기준으로 날짜를 계산해요."
                + " 이 통화는 중개사(나) 쪽에서 보면 ‘" + kind + "’예요."
                + ("건 전화".equals(kind) ? " 전화를 건 사람이 ‘나’예요." : "받은 전화".equals(kind) ? " 전화를 받은 사람이 ‘나’예요." : "")
                + (name == null || name.isEmpty() ? "" : " 연락처에 저장된 이름은 ‘" + name + "’예요.");
        JSONObject inline = new JSONObject().put("mime_type", mime)
                .put("data", Base64.encodeToString(audio, Base64.NO_WRAP));
        JSONArray parts = new JSONArray()
                .put(new JSONObject().put("text", PROMPT + Words.forPrompt(c) + hint))
                .put(new JSONObject().put("inline_data", inline));
        JSONArray contents = new JSONArray().put(new JSONObject().put("parts", parts));
        SharedPreferences p = c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE);
        // "깊이 생각하기"를 끄면 훨씬 빨라요. 이 설정을 모르는 모델이면 빼고 다시 보내요.
        boolean fast = p.getBoolean("ai_fast", true);
        byte[] payload = body(contents, fast);

        String model = p.getString("ai_model", DEFAULT_MODEL);
        Http r = post(HOST + "models/" + model + ":generateContent", key, payload);
        // 서버가 바쁘다고 하면(503 등) 조금 기다렸다 다시 하고, 그래도 안 되면 다른 모델로 해봐요.
        String[] others = {model, LITE_MODEL, LITE_MODEL};
        long[] waits = {4000, 2000, 8000};
        for (int i = 0; i < others.length && (r.code == 503 || r.code == 500 || r.code == 429); i++) {
            try {
                Thread.sleep(waits[i]);
            } catch (InterruptedException ignored) {
            }
            Http r2 = post(HOST + "models/" + others[i] + ":generateContent", key, payload);
            if (r2.code == 404 || r2.code == 400) continue;
            r = r2;
        }
        if (r.code == 400 && fast && !r.text.contains("API key")) {
            p.edit().putBoolean("ai_fast", false).apply();
            payload = body(contents, false);
            r = post(HOST + "models/" + model + ":generateContent", key, payload);
        }
        if (r.code == 404) {
            // 모델 이름이 바뀌었으면, 쓸 수 있는 모델 목록에서 새로 골라요.
            model = pickModel(key);
            p.edit().putString("ai_model", model).apply();
            r = post(HOST + "models/" + model + ":generateContent", key, payload);
        }
        if (r.code != 200) throw new Exception(explain(r));

        JSONObject res = new JSONObject(r.text);
        JSONArray cands = res.optJSONArray("candidates");
        if (cands == null || cands.length() == 0) throw new Exception("AI가 답을 주지 않았어요. 다시 눌러 주세요.");
        JSONObject content = cands.getJSONObject(0).optJSONObject("content");
        JSONArray ps = content == null ? null : content.optJSONArray("parts");
        StringBuilder txt = new StringBuilder();
        if (ps != null) for (int i = 0; i < ps.length(); i++) txt.append(ps.getJSONObject(i).optString("text", ""));
        String t = txt.toString().trim();
        int a = t.indexOf('{');
        int z = t.lastIndexOf('}');
        if (a < 0 || z <= a) throw new Exception("AI 답을 읽지 못했어요. 다시 눌러 주세요.");
        return new JSONObject(t.substring(a, z + 1));
    }

    /** 대화 배열을 "(나) ..." 줄로 바꿔요. */
    static String talk(JSONObject o) {
        JSONArray arr = o.optJSONArray("talk");
        if (arr == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject t = arr.optJSONObject(i);
            if (t == null) continue;
            String text = t.optString("text", "").replace('\n', ' ').trim();
            if (text.isEmpty()) continue;
            String who = t.optString("who", "").contains("나") ? "나" : "상대방";
            b.append(b.length() > 0 ? "\n" : "").append('(').append(who).append(") ").append(text);
        }
        return b.toString();
    }

    /** AI가 준 분류와 내용을 메모에 적어요. 직접 적은 내용은 지우지 않아요. */
    static void apply(Db.Memo m, JSONObject o) {
        String cat = str(o, "cat");
        if (!cat.equals("집 찾는 손님") && !cat.equals("집 내놓는 분")) cat = "기타";
        m.cat = cat;
        if (m.name.isEmpty()) m.name = str(o, "name");
        m.talk = talk(o);
        m.head = str(o, "head");
        m.nextdate = date(o);
        if (!m.isCustomer()) m.nextcall = str(o, "next");
        if (m.isCustomer()) {
            if (m.deal.isEmpty()) m.deal = str(o, "deal");
            if (m.want.isEmpty()) m.want = str(o, "place");
            if (m.budget.isEmpty()) m.budget = str(o, "budget");
            if (m.size.isEmpty()) m.size = str(o, "size");
            if (m.movein.isEmpty()) m.movein = str(o, "movein");
            if (m.nextcall.isEmpty()) m.nextcall = str(o, "next");
        }
        String sum = str(o, "summary");
        String mark = "[AI 정리]\n";
        String old = m.note;
        int cut = old.indexOf(mark);
        if (cut >= 0) old = old.substring(0, cut).trim();
        if (old.startsWith("[AI 요약]")) old = "";
        m.note = old.isEmpty() ? sum : old + "\n\n" + mark + sum;
    }

    interface Progress {
        void at(int now, int all);
    }

    static volatile String lastError = "";
    private static final Object LOCK = new Object();

    /** 녹음은 있는데 아직 정리가 안 됐거나 큰 제목이 없는 최근 3일 메모 */
    static java.util.List<Db.Memo> pending(Context c) {
        java.util.List<Db.Memo> todo = new java.util.ArrayList<>();
        if (key(c).isEmpty()) return todo;
        SharedPreferences p = c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE);
        long since = System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000;
        Db db = new Db(c);
        for (Db.Memo m : db.search("", 300)) {
            if (m.ts <= since) break;
            if (m.rec.isEmpty() || !(m.cat.isEmpty() || m.head.isEmpty())) continue;
            // 여러 번 해도 안 되는 건(파일이 지워졌거나 너무 긴 통화) 그만둬요.
            if (p.getInt("ai_fail_" + m.id, 0) >= 8) continue;
            todo.add(m);
        }
        db.close();
        return todo;
    }

    /** 여러 번 해도 안 돼서 그만둔 최근 3일 메모 수 */
    static int stuck(Context c) {
        if (key(c).isEmpty()) return 0;
        SharedPreferences p = c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE);
        long since = System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000;
        int n = 0;
        Db db = new Db(c);
        for (Db.Memo m : db.search("", 300)) {
            if (m.ts <= since) break;
            if (m.rec.isEmpty() || !(m.cat.isEmpty() || m.head.isEmpty())) continue;
            if (p.getInt("ai_fail_" + m.id, 0) >= 8) n++;
        }
        db.close();
        return n;
    }

    /** 그만둔 것들을 처음부터 다시 해보게 해요. */
    static void retryAll(Context c) {
        SharedPreferences p = c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE);
        SharedPreferences.Editor e = p.edit();
        for (String k : p.getAll().keySet()) if (k.startsWith("ai_fail_")) e.remove(k);
        e.apply();
    }

    /** 이 메모가 왜 정리가 안 됐는지 (없으면 빈 글자) */
    static String errorOf(Context c, long id) {
        return c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE).getString("ai_err_" + id, "");
    }

    /**
     * 밀린 메모를 하나씩 정리해요. 하나가 실패해도 나머지는 계속해요.
     * 돌려주는 숫자는 아직 못 한 건수예요. 다른 스레드에서 불러야 해요.
     */
    static int runPending(Context c, Progress progress) {
        synchronized (LOCK) {
            java.util.List<Db.Memo> todo = pending(c);
            SharedPreferences p = c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE);
            int left = 0;
            int n = 0;
            for (Db.Memo m : todo) {
                n++;
                if (progress != null) progress.at(n, todo.size());
                try {
                    JSONObject o = summarize(c, m.rec, m.kind, m.name, m.ts);
                    apply(m, o);
                    if (m.head.isEmpty()) m.head = m.cat;
                    Db d = new Db(c);
                    d.update(m);
                    d.close();
                    p.edit().remove("ai_fail_" + m.id).remove("ai_err_" + m.id).apply();
                } catch (Exception e) {
                    left++;
                    lastError = e.getMessage() == null ? "알 수 없는 이유" : e.getMessage();
                    boolean forever = lastError.contains("너무 길어요") || lastError.contains("녹음 파일을 읽지 못했어요");
                    // 사용량 초과, 서버 바쁨, 인터넷 끊김은 내 잘못이 아니라서 횟수를 세지 않고 계속 다시 해요.
                    boolean wait = lastError.contains("(429)") || lastError.contains("서버가") || lastError.contains("인터넷");
                    SharedPreferences.Editor ed = p.edit().putString("ai_err_" + m.id, lastError);
                    if (!wait) ed.putInt("ai_fail_" + m.id, forever ? 99 : p.getInt("ai_fail_" + m.id, 0) + 1);
                    ed.apply();
                    if (lastError.contains("(429)")) {
                        // 사용량이 넘었을 때 계속 부르면 더 늦어져요. 남은 건 다음에 해요.
                        left += todo.size() - n;
                        break;
                    }
                    if (lastError.contains("키")) break;
                }
            }
            return left;
        }
    }

    /** 날짜가 2026-12-14 모양일 때만 돌려줘요. */
    static String date(JSONObject o) {
        String d = str(o, "next_date");
        return d.matches("\\d{4}-\\d{2}-\\d{2}") ? d : "";
    }

    private static byte[] body(JSONArray contents, boolean fast) throws Exception {
        JSONObject gen = new JSONObject().put("responseMimeType", "application/json").put("temperature", 0.2);
        if (fast) gen.put("thinkingConfig", new JSONObject().put("thinkingBudget", 0));
        return new JSONObject().put("contents", contents).put("generationConfig", gen)
                .toString().getBytes("UTF-8");
    }

    /** 요약 결과에서 글자 하나를 꺼내요. 배열이면 쉼표로 이어요. */
    static String str(JSONObject o, String k) {
        Object v = o.opt(k);
        if (v == null || v == JSONObject.NULL) return "";
        if (v instanceof JSONArray) {
            JSONArray arr = (JSONArray) v;
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "").trim();
                if (!s.isEmpty()) b.append(b.length() > 0 ? ", " : "").append(s);
            }
            return b.toString();
        }
        return String.valueOf(v).trim();
    }

    private static String pickModel(String key) throws Exception {
        Http r = get(HOST + "models?pageSize=200", key);
        if (r.code != 200) throw new Exception(explain(r));
        JSONArray ms = new JSONObject(r.text).optJSONArray("models");
        String best = "";
        if (ms != null) {
            for (int i = 0; i < ms.length(); i++) {
                JSONObject m = ms.getJSONObject(i);
                String n = m.optString("name", "").replace("models/", "");
                String methods = String.valueOf(m.optJSONArray("supportedGenerationMethods"));
                if (!methods.contains("generateContent") || !n.contains("flash")) continue;
                if (n.contains("lite") || n.contains("image") || n.contains("tts") || n.contains("live")
                        || n.contains("audio") || n.contains("embedding")) continue;
                // 이름이 뒤에 오는 것(새 버전)을 골라요.
                if (best.isEmpty() || n.compareTo(best) > 0) best = n;
            }
        }
        if (best.isEmpty()) throw new Exception("이 키로 쓸 수 있는 AI 모델을 찾지 못했어요.");
        return best;
    }

    private static String explain(Http r) {
        String msg = "";
        try {
            msg = new JSONObject(r.text).getJSONObject("error").optString("message", "");
        } catch (Exception ignored) {
        }
        if (r.code == 400 && msg.contains("API key")) return "AI 키가 맞지 않아요. 키를 다시 확인해 주세요.";
        if (r.code == 403) return "이 키로는 쓸 수 없어요 (403). " + msg;
        if (r.code == 429) {
            boolean day = msg.contains("PerDay") || msg.contains("per day") || msg.contains("daily");
            return day ? "오늘 무료 사용량을 다 썼어요 (429). 내일 다시 알아서 정리해요."
                    : "지금은 사용량이 넘었어요 (429). 잠시 뒤에 알아서 다시 해요.";
        }
        if (r.code >= 500) return "AI 서버가 잠깐 안 돼요 (" + r.code + "). 잠시 뒤에 다시 눌러 주세요.";
        return "요약하지 못했어요 (" + r.code + "). " + msg;
    }

    private static final class Http {
        int code;
        String text = "";
    }

    private static final class TooBig extends Exception {
    }

    private static Http post(String url, String key, byte[] payload) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        try {
            h.setConnectTimeout(20000);
            h.setReadTimeout(180000);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            h.setRequestProperty("x-goog-api-key", key);
            h.setFixedLengthStreamingMode(payload.length);
            OutputStream out = h.getOutputStream();
            out.write(payload);
            out.close();
            return finish(h);
        } catch (java.io.IOException e) {
            throw new Exception("인터넷 연결이 안 돼요. 연결을 확인하고 다시 눌러 주세요.");
        } finally {
            h.disconnect();
        }
    }

    private static Http get(String url, String key) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        try {
            h.setConnectTimeout(20000);
            h.setReadTimeout(30000);
            h.setRequestProperty("x-goog-api-key", key);
            return finish(h);
        } catch (java.io.IOException e) {
            throw new Exception("인터넷 연결이 안 돼요. 연결을 확인하고 다시 눌러 주세요.");
        } finally {
            h.disconnect();
        }
    }

    private static Http finish(HttpURLConnection h) throws java.io.IOException {
        Http r = new Http();
        r.code = h.getResponseCode();
        InputStream in = r.code >= 400 ? h.getErrorStream() : h.getInputStream();
        if (in != null) {
            try {
                r.text = new String(read(in), "UTF-8");
            } catch (TooBig e) {
                r.text = "";
            }
        }
        return r;
    }

    private static byte[] read(InputStream in) throws java.io.IOException, TooBig {
        if (in == null) throw new java.io.IOException("no stream");
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
                if (bo.size() > MAX_BYTES) throw new TooBig();
            }
            return bo.toByteArray();
        } finally {
            in.close();
        }
    }
}
