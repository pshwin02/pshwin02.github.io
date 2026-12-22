package kr.gongdori.bikemode;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 호출어를 듣는 데 쓰는 한국어 음성 파일을 한 번 받아 둬요.
 * 받은 뒤에는 인터넷 없이 폰 안에서만 써요.
 */
final class ModelStore {
    static final String URL_ZIP = "https://alphacephei.com/vosk/models/vosk-model-small-ko-0.22.zip";
    static volatile boolean busy;
    /** 0~100, 크기를 모르면 -1 */
    static volatile int pct;
    static volatile String err = "";

    private ModelStore() {
    }

    private static File dir(Context c) {
        return new File(c.getFilesDir(), "vosk-ko");
    }

    static boolean ready(Context c) {
        return new File(dir(c), ".ok").exists() && path(c) != null;
    }

    /** 압축 안의 폴더 이름이 달라도 찾을 수 있게, "am" 폴더가 있는 곳을 찾아요. */
    static String path(Context c) {
        File d = dir(c);
        if (new File(d, "am").isDirectory()) return d.getAbsolutePath();
        File[] kids = d.listFiles();
        if (kids != null) for (File k : kids) if (new File(k, "am").isDirectory()) return k.getAbsolutePath();
        return null;
    }

    static void start(Context ctx) {
        if (busy) return;
        busy = true;
        pct = 0;
        err = "";
        final Context c = ctx.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    fetch(c);
                } catch (Exception e) {
                    err = "음성 파일을 받지 못했어요. 인터넷을 확인하고 다시 눌러 주세요.";
                    wipe(dir(c));
                } finally {
                    busy = false;
                }
            }
        }, "model").start();
    }

    private static void fetch(Context c) throws Exception {
        File d = dir(c);
        wipe(d);
        if (!d.mkdirs()) throw new IOException("mkdir");
        HttpURLConnection h = (HttpURLConnection) new URL(URL_ZIP).openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(60000);
        try {
            if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
            final long total = h.getContentLengthLong();
            if (total <= 0) pct = -1;
            final long[] got = {0};
            InputStream in = new FilterInputStream(h.getInputStream()) {
                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                    int n = super.read(b, off, len);
                    if (n > 0) {
                        got[0] += n;
                        if (total > 0) pct = (int) Math.min(99, got[0] * 100 / total);
                    }
                    return n;
                }
            };
            String root = d.getCanonicalPath() + File.separator;
            ZipInputStream z = new ZipInputStream(in);
            byte[] buf = new byte[65536];
            ZipEntry e;
            long written = 0;
            while ((e = z.getNextEntry()) != null) {
                File f = new File(d, e.getName());
                // 압축 파일이 폴더 밖에 쓰려고 하면 막아요.
                if (!f.getCanonicalPath().startsWith(root)) throw new IOException("bad entry");
                if (e.isDirectory()) {
                    f.mkdirs();
                    continue;
                }
                File parent = f.getParentFile();
                if (parent != null) parent.mkdirs();
                FileOutputStream out = new FileOutputStream(f);
                try {
                    int n;
                    while ((n = z.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        written += n;
                        if (written > 600L * 1024 * 1024) throw new IOException("too big");
                    }
                } finally {
                    out.close();
                }
            }
            z.close();
        } finally {
            h.disconnect();
        }
        if (path(c) == null) throw new IOException("no model");
        if (!new File(d, ".ok").createNewFile()) throw new IOException("mark");
        pct = 100;
    }

    private static void wipe(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) wipe(k);
        f.delete();
    }
}
