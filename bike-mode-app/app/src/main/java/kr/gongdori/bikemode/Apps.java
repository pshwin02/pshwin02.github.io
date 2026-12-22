package kr.gongdori.bikemode;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.location.Address;
import android.location.Geocoder;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** 다른 앱을 열고, 지도와 영상에 일을 시켜요. */
final class Apps {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String[][] ALIAS = {
            {"유튜브뮤직", "com.google.android.apps.youtube.music"}, {"유튜브", Store.YT},
            {"네이버지도", Store.NMAP}, {"네이버맵", Store.NMAP}, {"지도", Store.NMAP},
            {"카카오톡", Store.TALK}, {"카톡", Store.TALK}, {"카카오맵", Store.KMAP}, {"카카오지도", Store.KMAP},
            {"네이버티비", "com.nhn.android.naverplayer"}, {"네이버tv", "com.nhn.android.naverplayer"},
            {"킵", Store.KEEP}, {"구글킵", Store.KEEP}, {"keep", Store.KEEP}, {"메모장", Store.KEEP},
            {"티맵", "com.skt.tmap.ku"}, {"멜론", "com.iloen.melon"}};

    interface Told {
        void say(String msg);
    }

    private Apps() {
    }

    static boolean installed(Context c, String pkg) {
        return pkg != null && !pkg.isEmpty() && c.getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return "";
        }
    }

    static Drawable icon(Context c, String pkg) {
        try {
            return c.getPackageManager().getApplicationIcon(pkg);
        } catch (Exception e) {
            return null;
        }
    }

    /** 폰에 깔린 앱 목록: [패키지, 이름], 이름 순 */
    static List<String[]> launchers(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<String[]> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            String pkg = r.activityInfo.packageName;
            if (seen.contains(pkg) || pkg.equals(c.getPackageName())) continue;
            seen.add(pkg);
            out.add(new String[]{pkg, String.valueOf(r.loadLabel(pm))});
        }
        Collections.sort(out, new Comparator<String[]>() {
            @Override
            public int compare(String[] a, String[] b) {
                return a[1].compareToIgnoreCase(b[1]);
            }
        });
        return out;
    }

    /** 말한 이름에 맞는 앱을 찾아요. 없으면 null. */
    static String find(Context c, String name) {
        String n = Cmd.norm(name);
        if (n.length() < 2) return null;
        for (String[] a : ALIAS) if (n.equals(a[0]) && installed(c, a[1])) return a[1];
        List<String[]> all = launchers(c);
        for (String[] a : all) if (Cmd.norm(a[1]).equals(n)) return a[0];
        for (String[] a : all) {
            String l = Cmd.norm(a[1]);
            if (l.length() >= 2 && (l.contains(n) || n.contains(l))) return a[0];
        }
        return null;
    }

    static boolean open(Context c, String pkg) {
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean youtube(Context c, String q) {
        try {
            c.startActivity(new Intent(Intent.ACTION_SEARCH).setPackage(Store.YT).putExtra("query", q)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            try {
                c.startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q)))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (Exception e2) {
                return false;
            }
        }
    }

    /** 구글 킵에 새 메모를 적어요. 킵 앱이 없으면 false. */
    static boolean note(Context c, String text) {
        try {
            c.startActivity(new Intent("com.google.android.gms.actions.CREATE_NOTE").setPackage(Store.KEEP)
                    .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            try {
                c.startActivity(new Intent(Intent.ACTION_SEND).setPackage(Store.KEEP).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (Exception e2) {
                return false;
            }
        }
    }

    /**
     * 자전거 길 안내를 열어요. 목적지 좌표를 찾으면 바로 길 안내로,
     * 못 찾으면 지도 앱의 검색 화면으로 가요. 찾은 주소를 told로 알려 줘서 엉뚱한 곳이면 바로 알 수 있어요.
     */
    static void nav(final Context ctx, final String map, final String dest, final Told told) {
        final Context c = ctx.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                Address hit = null;
                String[] tries = dest.endsWith("로") && dest.length() > 2
                        ? new String[]{dest, dest.substring(0, dest.length() - 1)} : new String[]{dest};
                try {
                    Geocoder g = new Geocoder(c, Locale.KOREA);
                    for (String q : tries) {
                        // 우리나라 안에서만 찾아요.
                        List<Address> r = g.getFromLocationName(q, 1, 33.0, 124.0, 39.0, 132.0);
                        if (r != null && !r.isEmpty()) {
                            hit = r.get(0);
                            break;
                        }
                    }
                } catch (Exception ignored) {
                }
                final boolean kakao = "kakao".equals(map);
                final String pkg = kakao ? Store.KMAP : Store.NMAP;
                final Uri u;
                final String msg;
                if (hit != null) {
                    String addr = hit.getMaxAddressLineIndex() >= 0 ? hit.getAddressLine(0) : null;
                    if (addr == null || addr.isEmpty()) addr = dest;
                    addr = addr.replaceFirst("^대한민국\\s*", "");
                    String lat = String.format(Locale.US, "%.6f", hit.getLatitude());
                    String lng = String.format(Locale.US, "%.6f", hit.getLongitude());
                    u = kakao ? Uri.parse("kakaomap://route?ep=" + lat + "," + lng + "&by=BICYCLE")
                            : Uri.parse("nmap://route/bicycle?dlat=" + lat + "&dlng=" + lng + "&dname=" + Uri.encode(addr)
                            + "&appname=kr.gongdori.bikemode");
                    msg = "길 안내: " + addr;
                } else {
                    u = kakao ? Uri.parse("kakaomap://search?q=" + Uri.encode(dest))
                            : Uri.parse("nmap://search?query=" + Uri.encode(dest) + "&appname=kr.gongdori.bikemode");
                    msg = "위치를 못 찾아서 지도에서 “" + dest + "”을 검색했어요";
                }
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            c.startActivity(new Intent(Intent.ACTION_VIEW, u).setPackage(pkg)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                            told.say(msg);
                        } catch (Exception e) {
                            told.say((kakao ? "카카오맵" : "네이버 지도") + " 앱이 없어요");
                        }
                    }
                });
            }
        }, "nav").start();
    }

    /** 재생 중인 앱에 "다음", "멈춰" 같은 버튼을 눌러 줘요. */
    static void media(Context c, int key) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        long t = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, key, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, key, 0));
    }

    static void volume(Context c, int dir, int times) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        for (int i = 0; i < times; i++) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI);
    }

    /**
     * 화면을 위아래로 나눠 앱 두 개를 띄워요.
     * 먼저 아래 앱을 옆 창으로 열고, 조금 뒤 위 앱을 이 앱 자리에 열어요.
     * 폰에 따라 나눠지지 않을 수 있어요. 그때는 위 앱만 크게 열려요.
     */
    static void split(final Activity a, String[] pair) {
        final String top = pair[0], bottom = pair[1];
        final PackageManager pm = a.getPackageManager();
        Intent b = pm.getLaunchIntentForPackage(bottom);
        final Intent t = pm.getLaunchIntentForPackage(top);
        if (t == null || b == null) {
            Toast.makeText(a, "이 조합에 넣은 앱이 폰에 없어요. 길게 눌러 바꿔 주세요.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            b.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
            a.startActivity(b);
        } catch (Exception e) {
            Toast.makeText(a, "화면을 나누지 못했어요", Toast.LENGTH_LONG).show();
            return;
        }
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    t.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    a.startActivity(t);
                } catch (Exception ignored) {
                }
            }
        }, 1200);
    }
}
