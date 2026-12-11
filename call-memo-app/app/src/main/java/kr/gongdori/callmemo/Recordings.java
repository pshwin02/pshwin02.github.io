package kr.gongdori.callmemo;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.widget.Toast;

/** 폰이 자동으로 저장한 통화 녹음 파일을 찾아요. 파일을 듣기만 하고, 어디로도 보내지 않아요. */
final class Recordings {
    private Recordings() {
    }

    static String permission() {
        return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(permission()) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * 통화 시작 시각과 길이로 그 통화의 녹음 파일을 찾아요.
     * 못 찾으면 빈 글자를 돌려줘요.
     */
    static String find(Context c, long startMs, long durSec, String number, String name) {
        if (!allowed(c) || startMs <= 0) return "";
        long end = durSec > 0 ? startMs + durSec * 1000 : startMs;
        long from = startMs / 1000 - 90;
        long to = end / 1000 + 600;
        String folder = Build.VERSION.SDK_INT >= 29 ? MediaStore.Audio.Media.RELATIVE_PATH : "_data";
        String where = "(" + folder + " LIKE ? OR " + folder + " LIKE ? OR " + MediaStore.Audio.Media.DISPLAY_NAME
                + " LIKE ? OR " + MediaStore.Audio.Media.DISPLAY_NAME + " LIKE ?) AND "
                + MediaStore.Audio.Media.DATE_MODIFIED + " BETWEEN ? AND ?";
        String[] args = {"%Recordings/Call%", "%/Call/%", "통화 녹음%", "Call recording%",
                String.valueOf(from), String.valueOf(to)};
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME,
                            MediaStore.Audio.Media.DATE_MODIFIED},
                    where, args, null);
            if (cur == null) return "";
            String digits = Db.digits(number);
            long best = -1;
            long bestScore = Long.MAX_VALUE;
            while (cur.moveToNext()) {
                long id = cur.getLong(0);
                String file = cur.getString(1);
                long mod = cur.getLong(2);
                long score = Math.abs(mod - end / 1000);
                // 파일 이름에 번호나 이름이 들어 있으면 그 통화일 가능성이 높아요.
                if (file != null) {
                    String fd = file.replaceAll("[^0-9]", "");
                    if (digits.length() >= 7 && fd.contains(digits)) score -= 100000;
                    else if (name != null && name.length() >= 2 && file.contains(name)) score -= 100000;
                }
                if (score < bestScore) {
                    bestScore = score;
                    best = id;
                }
            }
            if (best < 0) return "";
            return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, best).toString();
        } catch (Exception e) {
            return "";
        } finally {
            if (cur != null) cur.close();
        }
    }

    static void play(Context c, String uri) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Uri.parse(uri), "audio/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(c, "녹음을 열 수 없어요. 파일이 지워졌을 수 있어요.", Toast.LENGTH_LONG).show();
        }
    }
}
