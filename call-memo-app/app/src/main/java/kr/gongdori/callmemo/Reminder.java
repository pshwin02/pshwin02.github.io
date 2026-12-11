package kr.gongdori.callmemo;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 매일 아침, 오늘 연락하기로 한 사람과 어제 통화를 알림으로 알려줘요. */
public class Reminder extends BroadcastReceiver {
    static final String CH = "morning";
    static final int NOTI_ID = 73;
    static final int HOUR = 8, MINUTE = 30;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)) show(ctx);
        schedule(ctx);
    }

    /** 다음 아침 8시 30분에 깨워 달라고 폰에 부탁해요. 몇 분 늦을 수 있어요. */
    static void schedule(Context ctx) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, HOUR);
            c.set(Calendar.MINUTE, MINUTE);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            if (c.getTimeInMillis() <= System.currentTimeMillis() + 60 * 1000) c.add(Calendar.DAY_OF_MONTH, 1);
            PendingIntent pi = PendingIntent.getBroadcast(ctx, 0, new Intent(ctx, Reminder.class).setAction("morning"),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.getTimeInMillis(), pi);
        } catch (Exception ignored) {
        }
    }

    static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    /** 오늘 연락할 사람과, 날짜가 지났는데 아직 "연락했어요"를 안 누른 사람 */
    static List<Db.Memo> due(Context ctx) {
        String today = today();
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, -14);
        String from = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
        List<Db.Memo> out = new ArrayList<>();
        Db db = new Db(ctx);
        for (Db.Memo m : db.search("", 5000)) {
            if (m.nextdate.length() == 10 && m.nextdate.compareTo(today) <= 0 && m.nextdate.compareTo(from) >= 0) {
                out.add(m);
            }
        }
        db.close();
        return out;
    }

    static void show(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE);
        if (!p.getBoolean("morning", true)) return;
        String today = today();
        List<Db.Memo> due = due(ctx);

        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long todayStart = c.getTimeInMillis();
        long yStart = todayStart - 24L * 3600 * 1000;
        int calls = 0, find = 0, list = 0;
        Db db = new Db(ctx);
        for (Db.Memo m : db.search("", 2000)) {
            if (m.ts < yStart) break;
            if (m.ts >= todayStart) continue;
            calls++;
            if ("집 찾는 손님".equals(m.cat)) find++;
            if ("집 내놓는 분".equals(m.cat)) list++;
        }
        db.close();
        if (due.isEmpty() && calls == 0) return;

        StringBuilder b = new StringBuilder();
        int late = 0;
        for (Db.Memo m : due) {
            boolean old = m.nextdate.compareTo(today) < 0;
            if (old) late++;
            b.append("• ").append(m.name.isEmpty() ? m.number : m.name).append(" · ")
                    .append(m.nextcall.isEmpty() ? (m.head.isEmpty() ? "다시 연락" : m.head) : m.nextcall);
            if (old) b.append(" (").append(m.nextdate.substring(5).replace('-', '/')).append(" 약속, 지남)");
            b.append('\n');
        }
        if (calls > 0) {
            b.append("어제 통화 ").append(calls).append("건");
            if (find + list > 0) b.append(" · 집 찾는 손님 ").append(find).append(" · 집 내놓는 분 ").append(list);
        }
        String title = due.isEmpty() ? "어제 통화 " + calls + "건을 정리했어요"
                : "오늘 연락할 사람 " + due.size() + "명" + (late > 0 ? " (지난 약속 " + late + "명)" : "");

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CH, "아침 알림", NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription("오늘 연락할 사람과 어제 통화를 아침에 알려줘요.");
        nm.createNotificationChannel(ch);
        Intent open = new Intent(ctx, MainActivity.class).putExtra("tab", "cal")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = b.toString().trim();
        Notification n = new Notification.Builder(ctx, CH)
                .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
                .setContentTitle(title)
                .setContentText(text.replace('\n', ' '))
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(NOTI_ID, n);
        } catch (SecurityException ignored) {
        }
    }
}
