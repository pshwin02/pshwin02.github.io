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
    static final int MAX_BYTES = 14 * 1024 * 1024;

    static final String PROMPT = "이 소리는 한국의 부동산 중개사무소(지평부동산)가 한 전화 통화 녹음이에요.\n"
            + "중개사가 나중에 손님 문의 장부와 매물장에 옮겨 적을 수 있게 정리해 주세요.\n"
            + "아래 키를 가진 JSON 하나만 답하세요. 모든 값은 한국어 글자예요.\n"
            + "- cat: \"손님 문의\"(집이나 상가를 구하는 사람), \"매물 접수\"(자기 집·상가를 내놓는 사람), \"기타\" 중 하나\n"
            + "- name: 상대방 이름이나 호칭. 통화에서 안 나오면 빈 글자\n"
            + "- deal: 거래 종류 배열. \"매매\", \"전세\", \"월세\", \"상가\", \"기타\" 중에서만\n"
            + "- want: 손님 문의면 찾는 조건(지역, 평형, 방 수, 층, 입주 시기 등). 매물 접수면 내놓는 물건(주소, 동·호수, 면적, 층, 방향 등)\n"
            + "- budget: 손님 문의면 예산, 매물 접수면 희망 가격. 숫자와 단위를 통화에서 말한 그대로\n"
            + "- summary: 통화 핵심을 3~5줄로. 줄마다 짧게\n"
            + "- todo: 중개사가 다음에 할 일 (예: 금요일 2시 방문 약속, 등기부 확인). 없으면 빈 글자\n"
            + "규칙: 통화에서 실제로 말한 것만 적어요. 안 들렸거나 말하지 않은 것은 빈 글자로 두고, 짐작해서 지어내지 않아요.";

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
    static JSONObject summarize(Context c, String recUri, String kind, String name) throws Exception {
        String key = key(c);
        if (key.isEmpty()) throw new Exception("AI 키가 없어요. 앱 첫 화면의 ‘AI 요약’에 키를 넣어 주세요.");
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

        String hint = "\n참고: 이 통화는 중개사 쪽에서 보면 ‘" + kind + "’예요."
                + (name == null || name.isEmpty() ? "" : " 연락처에 저장된 이름은 ‘" + name + "’예요.");
        JSONObject inline = new JSONObject().put("mime_type", mime)
                .put("data", Base64.encodeToString(audio, Base64.NO_WRAP));
        JSONArray parts = new JSONArray()
                .put(new JSONObject().put("text", PROMPT + hint))
                .put(new JSONObject().put("inline_data", inline));
        JSONObject body = new JSONObject()
                .put("contents", new JSONArray().put(new JSONObject().put("parts", parts)))
                .put("generationConfig", new JSONObject()
                        .put("responseMimeType", "application/json")
                        .put("temperature", 0.2));
        byte[] payload = body.toString().getBytes("UTF-8");

        SharedPreferences p = c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE);
        String model = p.getString("ai_model", DEFAULT_MODEL);
        Http r = post(HOST + "models/" + model + ":generateContent", key, payload);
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
        if (r.code == 429) return "지금은 사용량이 넘었어요 (429). 잠시 뒤에 다시 눌러 주세요.";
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
