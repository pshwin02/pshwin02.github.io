package kr.gongdori.callmemo;

import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 새 버전이 나오면 스스로 받아서 깔아요.
 * GitHub 저장소의 version.txt 숫자가 지금 버전보다 크면 call-memo.apk를 받아요.
 * 받기만 하고, 메모나 번호는 어디로도 보내지 않아요.
 */
final class Updater {
    static final String BASE =
            "https://raw.githubusercontent.com/pshwin02/pshwin02.github.io/claude/beautiful-turing-t33qzt/call-memo-app/";
    static final int JOB_ID = 91;
    private static volatile boolean busy;

    private Updater() {
    }

    static long current(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
        } catch (Exception e) {
            return 0;
        }
    }

    static String currentName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    /** 하루에 두 번쯤, 인터넷이 될 때 알아서 확인하도록 예약해요. */
    static void schedule(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null || js.getPendingJob(JOB_ID) != null) return;
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, UpdateJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(12L * 60 * 60 * 1000)
                    .build());
        } catch (Exception ignored) {
        }
    }

    /** 다른 스레드에서 불러야 해요. 새 버전을 깔기 시작했으면 true. */
    static boolean checkNow(Context ctx, boolean talk) {
        if (busy) return false;
        busy = true;
        final Context c = ctx.getApplicationContext();
        try {
            String txt = new String(get(BASE + "version.txt?t=" + System.currentTimeMillis()), "UTF-8").trim();
            long latest = Long.parseLong(txt);
            if (latest <= current(c)) {
                if (talk) toast(c, "지금이 가장 새 버전이에요");
                return false;
            }
            if (!c.getPackageManager().canRequestPackageInstalls()) {
                if (talk) toast(c, "먼저 ‘이 앱의 설치 허용’을 켜 주세요");
                return false;
            }
            if (talk) toast(c, "새 버전을 받고 있어요…");
            byte[] apk = get(BASE + "call-memo.apk?t=" + System.currentTimeMillis());
            install(c, apk);
            return true;
        } catch (Exception e) {
            if (talk) toast(c, "업데이트를 확인하지 못했어요. 인터넷을 확인해 주세요.");
            return false;
        } finally {
            busy = false;
        }
    }

    private static void install(Context c, byte[] apk) throws Exception {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(c.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) {
            // 가능한 폰에서는 묻지 않고 조용히 깔아요. 안 되면 "업데이트" 창이 한 번 떠요.
            sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        }
        int id = pi.createSession(sp);
        PackageInstaller.Session s = pi.openSession(id);
        try {
            OutputStream out = s.openWrite("call-memo.apk", 0, apk.length);
            out.write(apk);
            s.fsync(out);
            out.close();
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent done = PendingIntent.getBroadcast(c, id, new Intent(c, UpdateReceiver.class), flags);
            s.commit(done.getIntentSender());
        } finally {
            s.close();
        }
    }

    private static byte[] get(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setUseCaches(false);
        try {
            if (h.getResponseCode() != 200) throw new Exception("HTTP " + h.getResponseCode());
            InputStream in = h.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
                if (bo.size() > 30 * 1024 * 1024) throw new Exception("too big");
            }
            in.close();
            return bo.toByteArray();
        } finally {
            h.disconnect();
        }
    }

    static void toast(final Context c, final String msg) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
            }
        });
    }
}
