package kr.gongdori.tvremote;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** "30분 뒤에 꺼줘" 꺼짐 예약. 시간이 되면 뒤에서 TV를 꺼요. */
public class Sleep extends BroadcastReceiver {
    private static PendingIntent pi(Context c) {
        return PendingIntent.getBroadcast(c, 7, new Intent(c, Sleep.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void set(Context c, int minutes) {
        long at = System.currentTimeMillis() + minutes * 60_000L;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c));
        c.getSharedPreferences(Remote.PREF, Context.MODE_PRIVATE).edit().putLong("sleep_at", at).apply();
    }

    static void cancel(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pi(c));
        c.getSharedPreferences(Remote.PREF, Context.MODE_PRIVATE).edit().remove("sleep_at").apply();
    }

    /** 예약 시각. 없거나 지났으면 0 */
    static long at(Context c) {
        long at = c.getSharedPreferences(Remote.PREF, Context.MODE_PRIVATE).getLong("sleep_at", 0);
        return at > System.currentTimeMillis() ? at : 0;
    }

    static String text(Context c) {
        long at = at(c);
        return at == 0 ? "" : new SimpleDateFormat("a h:mm", Locale.KOREAN).format(new Date(at));
    }

    @Override
    public void onReceive(final Context c, Intent intent) {
        final PendingResult r = goAsync();
        c.getSharedPreferences(Remote.PREF, Context.MODE_PRIVATE).edit().remove("sleep_at").apply();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Remote.get(c).powerOffNow();
                } finally {
                    r.finish();
                }
            }
        }).start();
    }
}
