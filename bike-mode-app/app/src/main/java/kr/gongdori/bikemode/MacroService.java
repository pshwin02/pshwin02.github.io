package kr.gongdori.bikemode;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 원클릭 주문.
 * 기록: 주문 앱에서 내가 누르는 버튼의 이름과 자리를 순서대로 적어 둬요.
 * 실행: 앱을 처음 화면부터 열고, 적어 둔 버튼이 화면에 보일 때만 눌러요.
 *       못 찾으면 아무 데나 누르지 않고 거기서 멈춰요.
 * 비밀번호 숫자판은 적지 않아요. 숫자를 누르기 시작하면 기록을 거기서 끝내요.
 */
public class MacroService extends AccessibilityService {
    static MacroService me;
    static boolean recording;

    private final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private TextView bar;

    private int slot;
    private String name = "", pkg = "";
    private JSONArray steps = new JSONArray();
    private boolean pinSeen;

    private boolean running, counted;
    private int at, scrolls;
    private long stepStart;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            step();
        }
    };
    private final Runnable hide = new Runnable() {
        @Override
        public void run() {
            removeBar();
        }
    };

    @Override
    protected void onServiceConnected() {
        me = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        stopAll();
        me = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onInterrupt() {
    }

    private void stopAll() {
        h.removeCallbacksAndMessages(null);
        recording = false;
        running = false;
        removeBar();
    }

    private boolean launch() {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            // 늘 같은 첫 화면에서 시작해야 순서가 맞아요.
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- 기록 ----------

    void record(int slot, String name, String pkg) {
        stopAll();
        this.slot = slot;
        this.name = name;
        this.pkg = pkg;
        steps = new JSONArray();
        pinSeen = false;
        if (!launch()) {
            say("앱을 열지 못했어요", 4000);
            return;
        }
        recording = true;
        show("● 기록 중 · 0번 누름 · 다 했으면 여기를 누르세요");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (!recording || pinSeen || e.getEventType() != AccessibilityEvent.TYPE_VIEW_CLICKED) return;
        if (!pkg.contentEquals(e.getPackageName() == null ? "" : e.getPackageName())) return;
        AccessibilityNodeInfo src = e.getSource();
        String text = label(src, 3);
        if (text.isEmpty() && e.getText() != null) {
            StringBuilder b = new StringBuilder();
            for (CharSequence c : e.getText()) if (c != null) b.append(c).append(' ');
            text = clip(b.toString());
        }
        // 숫자판은 결제 비밀번호일 수 있어서 적지 않고, 기록을 여기서 끝내요.
        if (text.matches("\\d") || (src != null && src.isPassword())) {
            pinSeen = true;
            show("● 숫자판은 기억하지 않아요 · 주문을 마친 뒤 여기를 누르세요");
            return;
        }
        try {
            JSONObject s = new JSONObject();
            s.put("text", text);
            String id = src == null ? null : src.getViewIdResourceName();
            s.put("id", id == null ? "" : id);
            Rect r = new Rect();
            if (src != null) src.getBoundsInScreen(r);
            s.put("x", r.centerX());
            s.put("y", r.centerY());
            steps.put(s);
        } catch (Exception ignored) {
        }
        show("● 기록 중 · " + steps.length() + "번 누름 · 다 했으면 여기를 누르세요");
    }

    private void finishRecord() {
        recording = false;
        int saved = -1;
        if (steps.length() == 0) {
            say("누른 것이 하나도 기록되지 않았어요. 이 앱은 버튼 정보를 알려 주지 않는 것 같아요.", 6000);
        } else {
            try {
                JSONObject m = new JSONObject();
                m.put("name", name);
                m.put("pkg", pkg);
                m.put("pin", pinSeen);
                m.put("steps", steps);
                Store.setMacro(this, slot, m.toString());
                say("“" + name + "” 저장 · " + steps.length() + "단계", 4000);
                saved = slot;
            } catch (Exception e) {
                say("저장하지 못했어요", 4000);
            }
        }
        try {
            startActivity(new Intent(this, MainActivity.class).putExtra("pin", saved)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
        }
    }

    // ---------- 실행 ----------

    /** 말한 문장에 원클릭 버튼 이름이 들어 있으면 그 번호, 없으면 -1 */
    static int match(android.content.Context c, String said) {
        String t = Cmd.norm(said);
        int best = -1, len = 0;
        for (int i = 0; i < 6; i++) {
            try {
                String n = Cmd.norm(new JSONObject(Store.macro(c, i)).optString("name"));
                if (n.length() >= 2 && n.length() > len && t.contains(n)) {
                    best = i;
                    len = n.length();
                }
            } catch (Exception ignored) {
            }
        }
        return best;
    }

    void play(int slot) {
        stopAll();
        try {
            JSONObject m = new JSONObject(Store.macro(this, slot));
            name = m.optString("name");
            pkg = m.optString("pkg");
            steps = m.getJSONArray("steps");
        } catch (Exception e) {
            say("주문 버튼이 비어 있어요", 3000);
            return;
        }
        if (!launch()) {
            say("주문 앱이 폰에 없어요", 4000);
            return;
        }
        running = true;
        counted = false;
        at = 0;
        scrolls = 0;
        stepStart = SystemClock.uptimeMillis() + 1500;
        progress();
        h.postDelayed(tick, 1500);
    }

    private void progress() {
        show("주문 중 " + Math.min(at + 1, steps.length()) + "/" + steps.length() + " · 누르면 멈춰요");
    }

    private void step() {
        if (!running) return;
        if (at >= steps.length()) {
            running = false;
            say("끝까지 눌렀어요. 주문이 됐는지 화면을 확인하세요.", 6000);
            return;
        }
        JSONObject s = steps.optJSONObject(at);
        String text = s.optString("text"), id = s.optString("id");
        long waited = SystemClock.uptimeMillis() - stepStart;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        boolean here = root != null && pkg.contentEquals(root.getPackageName() == null ? "" : root.getPackageName());
        AccessibilityNodeInfo n = here ? find(root, s) : null;
        boolean blind = text.isEmpty() && id.isEmpty();
        if (n == null && !(blind && here && waited > 1500)) {
            if (waited > 15000) {
                running = false;
                String what = text.isEmpty() ? (at + 1) + "번째 버튼" : "‘" + text + "’";
                say(what + "을 못 찾아서 멈췄어요. 여기서부터 직접 눌러 주세요.", 8000);
                return;
            }
            // 화면 아래에 있을 수 있어서 조금씩 내려 봐요.
            if (here && !blind && waited > 3000 + scrolls * 1300L && scrolls < 6) {
                scroll(root);
                scrolls++;
            }
            h.postDelayed(tick, 400);
            return;
        }
        // 마지막 버튼은 보통 결제라서, 3초 동안 멈출 기회를 줘요.
        if (at == steps.length() - 1 && steps.length() > 1 && !counted) {
            counted = true;
            countdown(3, text);
            return;
        }
        if (n != null) click(n);
        else tap(s.optInt("x"), s.optInt("y"));
        at++;
        scrolls = 0;
        stepStart = SystemClock.uptimeMillis();
        if (at < steps.length()) progress();
        h.postDelayed(tick, 900);
    }

    private void countdown(final int left, final String text) {
        if (!running) return;
        if (left == 0) {
            stepStart = SystemClock.uptimeMillis();
            step();
            return;
        }
        show(left + "초 뒤 " + (text.isEmpty() ? "마지막 버튼" : "‘" + text + "’") + "을 눌러요 · 누르면 취소");
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                countdown(left - 1, text);
            }
        }, 1000);
    }

    /** 적어 둔 버튼을 지금 화면에서 찾아요. 여러 개면 기록할 때 자리와 가장 가까운 것. */
    private AccessibilityNodeInfo find(AccessibilityNodeInfo root, JSONObject s) {
        String text = s.optString("text"), id = s.optString("id");
        List<AccessibilityNodeInfo> c = new ArrayList<>();
        if (!id.isEmpty()) {
            for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(id)) {
                if (n.isVisibleToUser() && (text.isEmpty() || label(n, 3).equals(text))) c.add(n);
            }
        }
        if (c.isEmpty() && !text.isEmpty()) {
            for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(text)) {
                if (n.isVisibleToUser() && label(n, 0).equals(text)) c.add(n);
            }
        }
        AccessibilityNodeInfo best = null;
        long bestD = Long.MAX_VALUE;
        Rect r = new Rect();
        for (AccessibilityNodeInfo n : c) {
            n.getBoundsInScreen(r);
            long dx = r.centerX() - s.optInt("x"), dy = r.centerY() - s.optInt("y");
            long d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = n;
            }
        }
        return best;
    }

    private void click(AccessibilityNodeInfo n) {
        for (AccessibilityNodeInfo p = n; p != null; p = p.getParent()) {
            if (p.isClickable() && p.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
        }
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        tap(r.centerX(), r.centerY());
    }

    private void tap(int x, int y) {
        if (x <= 0 || y <= 0) return;
        Path p = new Path();
        p.moveTo(x, y);
        try {
            dispatchGesture(new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
        } catch (Exception ignored) {
        }
    }

    private boolean scroll(AccessibilityNodeInfo n) {
        if (n == null) return false;
        if (n.isScrollable() && n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (scroll(n.getChild(i))) return true;
        return false;
    }

    /** 버튼에 적힌 글. 버튼 자체에 없으면 그 안쪽에서 찾아요. */
    private static String label(AccessibilityNodeInfo n, int depth) {
        if (n == null) return "";
        if (n.getText() != null && n.getText().length() > 0) return clip(n.getText().toString());
        if (n.getContentDescription() != null && n.getContentDescription().length() > 0)
            return clip(n.getContentDescription().toString());
        if (depth > 0) {
            for (int i = 0; i < n.getChildCount(); i++) {
                String t = label(n.getChild(i), depth - 1);
                if (!t.isEmpty()) return t;
            }
        }
        return "";
    }

    private static String clip(String s) {
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > 40 ? s.substring(0, 40) : s;
    }

    // ---------- 메모 마무리 ----------

    /**
     * 킵에 메모가 열리면 "저장"이 있으면 누르고, 없으면 뒤로 가서 저장되게 해요.
     * 그래서 메모한 뒤에 보던 화면으로 저절로 돌아와요.
     */
    void closeNote(final int tries) {
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                AccessibilityNodeInfo root = getRootInActiveWindow();
                boolean keep = root != null && Store.KEEP.contentEquals(root.getPackageName() == null ? "" : root.getPackageName());
                if (!keep) {
                    if (tries > 0) closeNote(tries - 1);
                    return;
                }
                for (String w : new String[]{"저장", "Save"}) {
                    for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(w)) {
                        if (n.isVisibleToUser() && label(n, 0).equals(w)) {
                            click(n);
                            return;
                        }
                    }
                }
                performGlobalAction(GLOBAL_ACTION_BACK);
            }
        }, 1300);
    }

    // ---------- 화면 위 안내 띠 ----------

    private void say(String msg, long ms) {
        show(msg);
        h.removeCallbacks(hide);
        h.postDelayed(hide, ms);
    }

    private void show(String msg) {
        h.removeCallbacks(hide);
        if (bar == null) {
            bar = U.text(this, "", 16, 0xFF000000, true);
            bar.setBackground(U.box(this, U.ACC, 22));
            bar.setPadding(U.dp(this, 18), U.dp(this, 12), U.dp(this, 18), U.dp(this, 12));
            bar.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (recording) finishRecord();
                    else if (running) {
                        running = false;
                        h.removeCallbacksAndMessages(null);
                        say("멈췄어요", 2500);
                    } else removeBar();
                }
            });
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.y = U.dp(this, 36);
            try {
                wm.addView(bar, lp);
            } catch (Exception e) {
                bar = null;
                return;
            }
        }
        bar.setText(msg);
    }

    private void removeBar() {
        if (bar == null) return;
        try {
            wm.removeView(bar);
        } catch (Exception ignored) {
        }
        bar = null;
    }
}
