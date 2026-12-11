package kr.gongdori.callmemo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** 전화가 오는 동안, 그 번호의 지난 메모를 화면 위쪽 카드로 보여줘요. */
public class OverlayService extends Service {
    static final String CH = "caller";
    static final int NOTI_ID = 72;
    private View card;

    /** 지난 메모가 있을 때만 띄워요. 없으면 아무것도 안 해요. */
    static void show(Context ctx, String number) {
        try {
            Db db = new Db(ctx);
            List<Db.Memo> past = db.byNumber(number, 3);
            db.close();
            if (past.isEmpty()) return;
            if (Settings.canDrawOverlays(ctx)) {
                Intent i = new Intent(ctx, OverlayService.class).putExtra("number", number);
                ctx.startForegroundService(i);
            } else {
                // 화면 위 표시 권한이 없으면 알림으로만 보여줘요.
                NotificationManager nm = (NotificationManager) ctx.getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.notify(NOTI_ID, buildNoti(ctx, number, past));
            }
        } catch (Exception ignored) {
            // 카드를 못 띄워도 전화에는 영향이 없게 해요.
        }
    }

    static void hide(Context ctx) {
        try {
            ctx.stopService(new Intent(ctx, OverlayService.class));
            NotificationManager nm = (NotificationManager) ctx.getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTI_ID);
        } catch (Exception ignored) {
        }
    }

    static String summary(Db.Memo m) {
        StringBuilder b = new StringBuilder(m.when());
        if (!m.head.isEmpty()) b.append(" · ").append(m.head);
        if (!m.deal.isEmpty()) b.append(" · ").append(m.deal);
        if (!m.want.isEmpty()) b.append(" · ").append(m.want);
        if (!m.budget.isEmpty()) b.append(" · ").append(m.budget);
        if (!m.note.isEmpty()) b.append("\n").append(m.note);
        return b.toString();
    }

    static String nameOf(List<Db.Memo> past) {
        for (Db.Memo m : past) if (!m.name.isEmpty()) return m.name;
        return "";
    }

    static Notification buildNoti(Context ctx, String number, List<Db.Memo> past) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CH, "전화 올 때 지난 메모", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);
        ch.enableVibration(false);
        if (nm != null) nm.createNotificationChannel(ch);
        String name = nameOf(past);
        StringBuilder b = new StringBuilder();
        for (Db.Memo m : past) {
            if (b.length() > 0) b.append("\n\n");
            b.append(summary(m));
        }
        return new Notification.Builder(ctx, CH)
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .setContentTitle((name.isEmpty() ? number : name + " · " + number) + " 지난 메모")
                .setContentText(summary(past.get(0)).replace('\n', ' '))
                .setStyle(new Notification.BigTextStyle().bigText(b.toString()))
                .setOnlyAlertOnce(true)
                .setTimeoutAfter(10L * 60 * 1000)
                .build();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String number = intent == null ? "" : intent.getStringExtra("number");
        if (number == null) number = "";
        Db db = new Db(this);
        List<Db.Memo> past = db.byNumber(number, 3);
        db.close();
        if (past.isEmpty()) {
            Db.Memo m = new Db.Memo();
            m.ts = System.currentTimeMillis();
            past.add(m);
        }
        try {
            Notification n = buildNoti(this, number, past);
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTI_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTI_ID, n);
            }
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        showCard(number, past);
        // 혹시 끊김 신호를 놓쳐도 카드가 계속 남지 않게, 10분 뒤에는 스스로 닫아요.
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                stopSelf();
            }
        }, 10L * 60 * 1000);
        return START_NOT_STICKY;
    }

    private void showCard(String number, List<Db.Memo> past) {
        removeCard();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null || !Settings.canDrawOverlays(this)) return;

        LinearLayout box = U.col(this);
        box.setBackground(U.box(this, 0xF5172033, 0xFF3B82F6, 20));
        box.setElevation(U.dp(this, 8));
        int pad = U.dp(this, 16);
        box.setPadding(pad, U.dp(this, 14), pad, U.dp(this, 14));

        box.addView(U.text(this, "통화메모 · 지난 메모", 12, 0xFF93B4F8, true));
        LinearLayout head = U.row(this);
        String name = nameOf(past);
        TextView title = U.text(this, name.isEmpty() ? "지난 메모가 있는 손님" : name + " 손님", 18, 0xFFFFFFFF, true);
        head.addView(title, U.weight(this, 0));
        TextView close = U.text(this, "닫기 ✕", 14, 0xFFB8C4D4, true);
        close.setPadding(U.dp(this, 12), U.dp(this, 8), 0, U.dp(this, 8));
        head.addView(close);
        box.addView(head);
        box.addView(U.text(this, number + " · 메모 " + past.size() + "건", 13, 0xFFB8C4D4, false));

        for (Db.Memo m : past) {
            TextView t = U.text(this, summary(m), 15, 0xFFFFFFFF, false);
            t.setMaxLines(4);
            box.addView(t, U.fill(this, 10));
        }

        View.OnClickListener bye = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                removeCard();
            }
        };
        close.setOnClickListener(bye);
        box.setOnClickListener(bye);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = U.dp(this, 96);
        lp.horizontalMargin = 0.03f;
        try {
            wm.addView(box, lp);
            card = box;
        } catch (Exception ignored) {
            card = null;
        }
    }

    private void removeCard() {
        if (card == null) return;
        try {
            WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (wm != null) wm.removeView(card);
        } catch (Exception ignored) {
        }
        card = null;
    }

    @Override
    public void onDestroy() {
        removeCard();
        super.onDestroy();
    }
}
