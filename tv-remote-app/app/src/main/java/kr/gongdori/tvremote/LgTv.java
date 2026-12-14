package kr.gongdori.tvremote;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;

/**
 * LG 웹OS TV와 이야기하는 부분.
 * 새 TV는 wss://주소:3001, 옛 TV는 ws://주소:3000 으로 받아요. 둘 다 해봐요.
 * 처음 한 번은 TV 화면에 "허용할까요?" 가 뜨고, 허용하면 받은 열쇠(client-key)로 다음부터는 묻지 않아요.
 */
final class LgTv implements Tv {
    interface Listener {
        /** TV 화면에 허용 창이 떴어요. */
        void prompt();
    }

    /** LG 리모컨 앱과 같은 허락 요청서 (공개된 lgtv2 라이브러리와 같아요) */
    private static final String PAIRING =
            "{\"forcePairing\":false,\"pairingType\":\"PROMPT\",\"manifest\":{\"manifestVersion\":1,\"appVersion\":\"1.1\",\"signed\":{\"created\":\"20140509\",\"appId\":\"com.lge.test\",\"vendorId\":\"com.lge\",\"localizedAppNames\":{\"\":\"LG Remote App\",\"ko-KR\":\"\ub9ac\ubaa8\ucee8 \uc571\",\"zxx-XX\":\"\u041b\u0413 R\u044d\u043cot\u044d A\u041f\u041f\"},\"localizedVendorNames\":{\"\":\"LG Electronics\"}" +
            ",\"permissions\":[\"TEST_SECURE\",\"CONTROL_INPUT_TEXT\",\"CONTROL_MOUSE_AND_KEYBOARD\",\"READ_INSTA" +
            "LLED_APPS\",\"READ_LGE_SDX\",\"READ_NOTIFICATIONS\",\"SEARCH\",\"WRITE_SETTINGS\",\"WRITE_NOTIFICATI" +
            "ON_ALERT\",\"CONTROL_POWER\",\"READ_CURRENT_CHANNEL\",\"READ_RUNNING_APPS\",\"READ_UPDATE_INFO\",\"U" +
            "PDATE_FROM_REMOTE_APP\",\"READ_LGE_TV_INPUT_EVENTS\",\"READ_TV_CURRENT_TIME\"],\"serial\":\"2f930e2d" +
            "2cfe083771f68e4fe7bb07\"},\"permissions\":[\"LAUNCH\",\"LAUNCH_WEBAPP\",\"APP_TO_APP\",\"CLOSE\",\"T" +
            "EST_OPEN\",\"TEST_PROTECTED\",\"CONTROL_AUDIO\",\"CONTROL_DISPLAY\",\"CONTROL_INPUT_JOYSTICK\",\"CON" +
            "TROL_INPUT_MEDIA_RECORDING\",\"CONTROL_INPUT_MEDIA_PLAYBACK\",\"CONTROL_INPUT_TV\",\"CONTROL_POWER\"" +
            ",\"READ_APP_STATUS\",\"READ_CURRENT_CHANNEL\",\"READ_INPUT_DEVICE_LIST\",\"READ_NETWORK_STATE\",\"RE" +
            "AD_RUNNING_APPS\",\"READ_TV_CHANNEL_LIST\",\"WRITE_NOTIFICATION_TOAST\",\"READ_POWER_STATE\",\"READ_" +
            "COUNTRY_INFO\",\"READ_SETTINGS\",\"CONTROL_TV_SCREEN\",\"CONTROL_TV_STANBY\",\"CONTROL_FAVORITE_GROU" +
            "P\",\"CONTROL_USER_INFO\",\"CHECK_BLUETOOTH_DEVICE\",\"CONTROL_BLUETOOTH\",\"CONTROL_TIMER_INFO\",\"" +
            "STB_INTERNAL_CONNECTION\",\"CONTROL_RECORDING\",\"READ_RECORDING_STATE\",\"WRITE_RECORDING_LIST\",\"" +
            "READ_RECORDING_LIST\",\"READ_RECORDING_SCHEDULE\",\"WRITE_RECORDING_SCHEDULE\",\"READ_STORAGE_DEVICE" +
            "_LIST\",\"READ_TV_PROGRAM_INFO\",\"CONTROL_BOX_CHANNEL\",\"READ_TV_ACR_AUTH_TOKEN\",\"READ_TV_CONTEN" +
            "T_STATE\",\"READ_TV_CURRENT_TIME\",\"ADD_LAUNCHER_CHANNEL\",\"SET_CHANNEL_SKIP\",\"RELEASE_CHANNEL_S" +
            "KIP\",\"CONTROL_CHANNEL_BLOCK\",\"DELETE_SELECT_CHANNEL\",\"CONTROL_CHANNEL_GROUP\",\"SCAN_TV_CHANNE" +
            "LS\",\"CONTROL_TV_POWER\",\"CONTROL_WOL\"],\"signatures\":[{\"signatureVersion\":1,\"signature\":\"e" +
            "yJhbGdvcml0aG0iOiJSU0EtU0hBMjU2Iiwia2V5SWQiOiJ0ZXN0LXNpZ25pbmctY2VydCIsInNpZ25hdHVyZVZlcnNpb24iOjF9." +
            "hrVRgjCwXVvE2OOSpDZ58hR+59aFNwYDyjQgKk3auukd7pcegmE2CzPCa0bJ0ZsRAcKkCTJrWo5iDzNhMBWRyaMOv5zWSrthlf7G" +
            "128qvIlpMT0YNY+n/FaOHE73uLrS/g7swl3/qH/BGFG2Hu4RlL48eb3lLKqTt2xKHdCs6Cd4RMfJPYnzgvI4BNrFUKsjkcu+WD4O" +
            "O2A27Pq1n50cMchmcaXadJhGrOqH5YmHdOCj5NSHzJYrsW0HPlpuAx/ECMeIZYDh6RMqaFM2DXzdKX9NmmyqzJ3o/0lkk/N97gfV" +
            "RLW5hA29yeAwaCViZNCP8iC9aO0q9fQojoa7NQnAtw==\"}]}}";

    final String ip;
    String key;
    boolean secure;
    private WebSocket ws;
    private WebSocket pointer;
    private int seq;
    JSONArray apps;

    private LgTv(String ip) {
        this.ip = ip;
    }

    /** 연결하고 허락까지 받아요. 다른 스레드에서 불러야 해요. */
    static LgTv open(String ip, String key, Listener l) throws Exception {
        LgTv tv = new LgTv(ip);
        tv.key = key == null ? "" : key;
        Exception last = null;
        for (int i = 0; i < 2; i++) {
            boolean sec = i == 0;
            try {
                tv.ws = WebSocket.connect(sec ? "wss://" + ip + ":3001/" : "ws://" + ip + ":3000/", 3500);
                tv.secure = sec;
                break;
            } catch (IOException e) {
                last = e;
            }
        }
        if (tv.ws == null) throw new Exception("TV에 연결하지 못했어요. TV가 켜져 있고 같은 와이파이인지 확인해 주세요.", last);
        try {
            tv.register(l, true);
        } catch (Exception e) {
            tv.close();
            throw e;
        }
        return tv;
    }

    private void register(Listener l, boolean signed) throws Exception {
        JSONObject pairing = new JSONObject(PAIRING);
        if (!signed) {
            JSONObject man = pairing.getJSONObject("manifest");
            man.remove("signed");
            man.put("appVersion", "1.0");
            man.getJSONArray("permissions").put("CONTROL_INPUT_TEXT").put("CONTROL_MOUSE_AND_KEYBOARD");
        }
        if (!key.isEmpty()) pairing.put("client-key", key);
        String id = "register_" + (seq++);
        JSONObject msg = new JSONObject().put("type", "register").put("id", id).put("payload", pairing);
        ws.send(msg.toString());
        long end = System.currentTimeMillis() + 60000;
        boolean asked = false;
        while (System.currentTimeMillis() < end) {
            String t = ws.receive(asked ? 60000 : 8000);
            if (t == null) {
                if (!asked) throw new Exception("TV가 대답하지 않아요.");
                continue;
            }
            JSONObject r = new JSONObject(t);
            if (!id.equals(r.optString("id"))) continue;
            String type = r.optString("type");
            if ("registered".equals(type)) {
                String k = r.optJSONObject("payload") == null ? "" : r.getJSONObject("payload").optString("client-key");
                if (!k.isEmpty()) key = k;
                return;
            }
            if ("error".equals(type)) {
                String err = r.optString("error");
                if (signed && err.toLowerCase().contains("blacklisted")) {
                    register(l, false);
                    return;
                }
                if (err.contains("cancel") || err.contains("reject") || err.contains("denied")) {
                    throw new Exception("TV에서 허용하지 않았어요. 다시 연결해서 TV 화면의 ‘허용’을 눌러 주세요.");
                }
                throw new Exception("TV가 거절했어요: " + err);
            }
            JSONObject p = r.optJSONObject("payload");
            if (p != null && "PROMPT".equals(p.optString("pairingType"))) {
                asked = true;
                if (l != null) l.prompt();
            }
        }
        throw new Exception("TV 화면에서 ‘허용’을 누르지 않아서 시간이 지났어요.");
    }

    @Override
    public boolean isOpen() {
        return ws != null && ws.isOpen();
    }

    @Override
    public String key() {
        return key;
    }

    JSONObject request(String uri) throws Exception {
        return request(uri, null);
    }

    /** ssap:// 명령을 보내고 대답을 기다려요. */
    synchronized JSONObject request(String uri, JSONObject payload) throws Exception {
        String id = "req_" + (seq++);
        JSONObject msg = new JSONObject().put("type", "request").put("id", id).put("uri", uri);
        if (payload != null) msg.put("payload", payload);
        ws.send(msg.toString());
        long end = System.currentTimeMillis() + 6000;
        while (System.currentTimeMillis() < end) {
            String t = ws.receive((int) Math.max(1, end - System.currentTimeMillis()));
            if (t == null) break;
            JSONObject r = new JSONObject(t);
            if (!id.equals(r.optString("id"))) continue;
            if ("error".equals(r.optString("type"))) throw new Exception(r.optString("error", "명령 실패"));
            JSONObject p = r.optJSONObject("payload");
            if (p == null) p = new JSONObject();
            if (p.has("returnValue") && !p.optBoolean("returnValue")) {
                throw new Exception(p.optString("errorText", "TV가 이 명령을 못 했어요"));
            }
            return p;
        }
        throw new Exception("TV가 대답하지 않아요.");
    }

    /** 방향키, 확인, 홈, 뒤로, 숫자 같은 버튼 누르기 */
    synchronized void button(String name) throws Exception {
        for (int attempt = 0; attempt < 2; attempt++) {
            if (pointer == null || !pointer.isOpen()) openPointer();
            try {
                pointer.send("type:button\nname:" + name + "\n\n");
                return;
            } catch (IOException e) {
                pointer = null;
            }
        }
        throw new Exception("버튼을 보내지 못했어요.");
    }

    private void openPointer() throws Exception {
        String path = request("ssap://com.webos.service.networkinput/getPointerInputSocket").optString("socketPath");
        if (path.isEmpty()) throw new Exception("TV가 버튼 통로를 열어주지 않아요.");
        try {
            pointer = WebSocket.connect(path, 3500);
        } catch (IOException e) {
            // 새 TV는 보안 통로(3001)만 받을 때가 있어요.
            String alt = path.startsWith("ws://")
                    ? "wss://" + path.substring(5).replaceFirst(":3000/", ":3001/")
                    : "ws://" + path.substring(6).replaceFirst(":3001/", ":3000/");
            pointer = WebSocket.connect(alt, 3500);
        }
    }

    /** TV에 깔린 앱 목록 (이름, id) */
    JSONArray apps() throws Exception {
        if (apps == null) {
            apps = request("ssap://com.webos.applicationManager/listLaunchPoints").optJSONArray("launchPoints");
            if (apps == null) apps = new JSONArray();
        }
        return apps;
    }

    /** 유선, 무선 MAC 주소 (TV 켜기에 써요) */
    @Override
    public String[] macs() {
        try {
            JSONObject p = request("ssap://com.webos.service.connectionmanager/getinfo");
            String a = p.optJSONObject("wiredInfo") == null ? "" : p.getJSONObject("wiredInfo").optString("macAddress");
            String b = p.optJSONObject("wifiInfo") == null ? "" : p.getJSONObject("wifiInfo").optString("macAddress");
            return new String[]{a, b};
        } catch (Exception e) {
            return new String[]{"", ""};
        }
    }

    @Override
    public void toast(String message) {
        try {
            request("ssap://system.notifications/createToast", new JSONObject().put("message", message));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void close() {
        if (pointer != null) pointer.close();
        if (ws != null) ws.close();
        pointer = null;
    }
}
