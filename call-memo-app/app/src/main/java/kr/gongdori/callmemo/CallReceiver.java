package kr.gongdori.callmemo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.telephony.TelephonyManager;

/**
 * 전화 상태가 바뀔 때마다 불려요.
 * 벨 울림 → 통화 중 → 끊김 순서를 기억했다가, 끊기는 순간 메모 창을 띄워요.
 */
public class CallReceiver extends BroadcastReceiver {
    static final String PREF = "callmemo";
    static final String CH = "memo";
    static final int NOTI_ID = 71;

    static final String X_NUMBER = "number";
    static final String X_KIND = "kind";
    static final String X_START = "start";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null || !TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;
        Updater.schedule(ctx);
        Reminder.schedule(ctx);
        SharedPreferences p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (!p.getBoolean("enabled", true)) return;

        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        @SuppressWarnings("deprecation")
        String num = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
        if (state == null) return;

        SharedPreferences.Editor e = p.edit();
        if (num != null && !num.isEmpty() && !TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            e.putString("st_number", num);
        }

        // 번호를 처음 알게 된 순간, 지난 메모가 있으면 화면 위에 카드로 보여줘요.
        if (num != null && !num.isEmpty() && !TelephonyManager.EXTRA_STATE_IDLE.equals(state)
                && !p.getBoolean("st_popup", false) && p.getBoolean("popup", true)) {
            e.putBoolean("st_popup", true);
            OverlayService.show(ctx, num);
        }

        if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            e.putBoolean("st_ringing", true).apply();
        } else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) {
            if (!p.getBoolean("st_offhook", false)) {
                e.putBoolean("st_offhook", true).putLong("st_start", System.currentTimeMillis());
            }
            e.apply();
        } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            boolean offhook = p.getBoolean("st_offhook", false);
            boolean ringing = p.getBoolean("st_ringing", false);
            String number = p.getString("st_number", "");
            if (number == null || number.isEmpty()) number = num == null ? "" : num;
            long start = p.getLong("st_start", System.currentTimeMillis());
            // 같은 알림이 두 번 올 수 있어서, 먼저 지워 두면 두 번째는 아무 일도 안 해요.
            e.remove("st_offhook").remove("st_ringing").remove("st_number").remove("st_start")
                    .remove("st_popup").apply();
            OverlayService.hide(ctx);

            String kind = null;
            if (offhook) kind = ringing ? "받은 전화" : "건 전화";
            else if (ringing && p.getBoolean("missed", false)) kind = "부재중 전화";
            if (kind != null) fire(ctx, number, kind, start);
        }
    }

    private void fire(final Context ctx, final String number, final String kind, final long start) {
        notifyMemo(ctx, number, kind, start);
        if (!Settings.canDrawOverlays(ctx)) return;
        // 통화 종료 화면이 사라질 시간을 조금 준 뒤에 창을 띄워요.
        final PendingResult pr = goAsync();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    ctx.startActivity(memoIntent(ctx, number, kind, start));
                } catch (Exception ignored) {
                    // 못 띄워도 알림이 남아 있어요.
                } finally {
                    pr.finish();
                }
            }
        }, 1200);
    }

    static Intent memoIntent(Context ctx, String number, String kind, long start) {
        Intent i = new Intent(ctx, MemoActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        i.putExtra(X_NUMBER, number);
        i.putExtra(X_KIND, kind);
        i.putExtra(X_START, start);
        return i;
    }

    static void notifyMemo(Context ctx, String number, String kind, long start) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CH, "통화 뒤 메모", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("통화가 끝나면 메모를 남기라고 알려줘요.");
        nm.createNotificationChannel(ch);

        PendingIntent pi = PendingIntent.getActivity(ctx, 0, memoIntent(ctx, number, kind, start),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String who = number == null || number.isEmpty() ? kind : kind + " · " + number;
        Notification n = new Notification.Builder(ctx, CH)
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle("방금 통화, 메모 남길까요?")
                .setContentText(who)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setTimeoutAfter(30L * 60 * 1000)
                .build();
        try {
            nm.notify(NOTI_ID, n);
        } catch (SecurityException ignored) {
            // 알림 권한이 없으면 건너뛰어요.
        }
    }

    static void cancelNoti(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(NOTI_ID);
    }
}
