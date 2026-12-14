package kr.gongdori.tvremote;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 삼성 타이젠 TV와 이야기하는 부분.
 * wss://TV주소:8002 로 리모컨 버튼 신호를 보내요. 처음 한 번은 TV 화면에 "허용할까요?"가 뜨고,
 * 허용하면 받은 열쇠(token)로 다음부터는 묻지 않아요.
 * TV 정보(이름, MAC 주소, 켜짐 상태)는 http://TV주소:8001/api/v2/ 에서 읽어요.
 */
final class SamsungTv implements Tv {
    private static final String APP_NAME = "Mallo Remote";

    final String ip;
    String token;
    private WebSocket ws;
    JSONArray apps;

    private SamsungTv(String ip) {
        this.ip = ip;
    }

    /** 이 주소가 삼성 TV면 TV 정보, 아니면 null */
    static JSONObject info(String ip, int timeoutMs) {
        try {
            HttpURLConnection h = (HttpURLConnection) new URL("http://" + ip + ":8001/api/v2/").openConnection();
            h.setConnectTimeout(timeoutMs);
            h.setReadTimeout(timeoutMs);
            try {
                if (h.getResponseCode() != 200) return null;
                String body = read(h.getInputStream());
                JSONObject o = new JSONObject(body);
                String all = body.toLowerCase();
                if (!all.contains("samsung") && !all.contains("tizen")) return null;
                return o;
            } finally {
                h.disconnect();
            }
        } catch (Exception e) {
            return null;
        }
    }

    static String nameOf(JSONObject info) {
        JSONObject d = info == null ? null : info.optJSONObject("device");
        String n = d == null ? "" : d.optString("name", "");
        if (n.isEmpty() && info != null) n = info.optString("name", "");
        return n.isEmpty() ? "삼성 TV" : n;
    }

    static SamsungTv open(String ip, String token, LgTv.Listener l) throws Exception {
        SamsungTv tv = new SamsungTv(ip);
        tv.token = token == null ? "" : token;
        String name = Base64.getEncoder().encodeToString(APP_NAME.getBytes(StandardCharsets.UTF_8));
        String url = "wss://" + ip + ":8002/api/v2/channels/samsung.remote.control?name=" + name
                + (tv.token.isEmpty() ? "" : "&token=" + tv.token);
        try {
            tv.ws = WebSocket.connect(url, 4000);
        } catch (IOException e) {
            throw new Exception("삼성 TV에 연결하지 못했어요. TV가 켜져 있고 같은 와이파이인지 확인해 주세요.", e);
        }
        long end = System.currentTimeMillis() + 45000;
        boolean asked = false;
        try {
            while (System.currentTimeMillis() < end) {
                String t = tv.ws.receive(asked ? 45000 : 2500);
                if (t == null) {
                    if (!asked) {
                        asked = true;
                        if (l != null) l.prompt();
                    }
                    continue;
                }
                JSONObject r = new JSONObject(t);
                String ev = r.optString("event");
                if ("ms.channel.connect".equals(ev)) {
                    JSONObject d = r.optJSONObject("data");
                    String k = d == null ? "" : d.optString("token", "");
                    if (!k.isEmpty()) tv.token = k;
                    return tv;
                }
                if ("ms.channel.unauthorized".equals(ev)) {
                    throw new Exception("TV에서 허용하지 않았어요. TV 설정 → 일반 → 외부 기기 관리 → 기기 연결 관리자에서 "
                            + "‘Mallo Remote’를 허용으로 바꾸고 다시 해 주세요.");
                }
                if ("ms.channel.timeOut".equals(ev)) {
                    throw new Exception("TV 화면에서 ‘허용’을 누르지 않아서 시간이 지났어요. 다시 해 주세요.");
                }
            }
        } catch (Exception e) {
            tv.close();
            throw e;
        } 
        tv.close();
        throw new Exception("TV 화면에서 ‘허용’을 누르지 않아서 시간이 지났어요.");
    }

    /** 쌓인 TV 메시지를 비워요. 끊긴 연결도 여기서 알아채요. */
    synchronized void drain() {
        if (ws == null) return;
        try {
            for (int i = 0; i < 50 && ws.receive(5) != null; i++) {
                // 버려요
            }
        } catch (IOException e) {
            ws.close();
        }
    }

    @Override
    public boolean isOpen() {
        return ws != null && ws.isOpen();
    }

    @Override
    public String key() {
        return token;
    }

    /** 리모컨 버튼 하나 누르기 (예: KEY_VOLUP) */
    synchronized void key(String k) throws IOException {
        JSONObject m = new JSONObject();
        try {
            m.put("method", "ms.remote.control").put("params", new JSONObject()
                    .put("Cmd", "Click").put("DataOfCmd", k).put("Option", "false").put("TypeOfRemote", "SendRemoteKey"));
        } catch (Exception ignored) {
        }
        ws.send(m.toString());
    }

    void keys(String k, int n) throws Exception {
        for (int i = 0; i < n; i++) {
            key(k);
            Thread.sleep(110);
        }
    }

    /** TV에 깔린 앱 목록 [{appId, name, app_type}] */
    synchronized JSONArray apps() throws Exception {
        if (apps != null) return apps;
        JSONObject m = new JSONObject().put("method", "ms.channel.emit").put("params",
                new JSONObject().put("event", "ed.installedApp.get").put("to", "host").put("data", ""));
        ws.send(m.toString());
        long end = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < end) {
            String t = ws.receive((int) Math.max(1, end - System.currentTimeMillis()));
            if (t == null) break;
            JSONObject r = new JSONObject(t);
            if ("ed.installedApp.get".equals(r.optString("event"))) {
                JSONObject d = r.optJSONObject("data");
                apps = d == null ? new JSONArray() : d.optJSONArray("data");
                if (apps == null) apps = new JSONArray();
                return apps;
            }
        }
        throw new Exception("TV가 앱 목록을 주지 않았어요");
    }

    /** 앱 열기. 웹소켓으로 해보고, 안 되면 주소로 한 번 더 해봐요. */
    synchronized void launch(String appId, int appType) throws Exception {
        try {
            JSONObject m = new JSONObject().put("method", "ms.channel.emit").put("params",
                    new JSONObject().put("event", "ed.apps.launch").put("to", "host").put("data",
                            new JSONObject().put("appId", appId)
                                    .put("action_type", appType == 2 ? "DEEP_LINK" : "NATIVE_LAUNCH")));
            ws.send(m.toString());
            return;
        } catch (IOException e) {
            // 아래로
        }
        HttpURLConnection h = (HttpURLConnection) new URL("http://" + ip + ":8001/api/v2/applications/" + appId).openConnection();
        h.setRequestMethod("POST");
        h.setConnectTimeout(3000);
        h.setReadTimeout(5000);
        int code = h.getResponseCode();
        h.disconnect();
        if (code >= 300) throw new Exception("앱을 열지 못했어요 (" + code + ")");
    }

    /** "on" / "standby" / "" */
    String powerState() {
        JSONObject i = info(ip, 2000);
        JSONObject d = i == null ? null : i.optJSONObject("device");
        return d == null ? "" : d.optString("PowerState", "");
    }

    @Override
    public String[] macs() {
        JSONObject i = info(ip, 2500);
        JSONObject d = i == null ? null : i.optJSONObject("device");
        return new String[]{"", d == null ? "" : d.optString("wifiMac", "")};
    }

    @Override
    public void toast(String message) {
        // 삼성 TV는 화면에 글을 띄우는 길이 없어요.
    }

    @Override
    public void close() {
        if (ws != null) ws.close();
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            b.write(buf, 0, n);
            if (b.size() > 1024 * 1024) break;
        }
        in.close();
        return b.toString("UTF-8");
    }
}
