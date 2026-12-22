package kr.gongdori.bikemode;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.util.List;

/**
 * 호출어를 기다리며 계속 들어요. 폰 안에서만 돌아가고(Vosk) 소리를 어디로도 보내지 않아요.
 * 마이크만 쓰고 소리 재생에는 끼어들지 않아서, 듣는 동안에도 영상이 멈추지 않아요.
 */
final class WakeEngine extends Thread {
    interface Heard {
        /** 호출어가 들렸어요. 마이크를 놓은 뒤에 불러요. */
        void wake(WakeEngine from);

        /** 익히기 때: 한 마디가 끝날 때마다 들린 말 */
        void said(String text);

        void failed(WakeEngine from, String msg);
    }

    private static Model model;
    private static String modelPath;

    private final Context c;
    private final List<String> keys;
    private final Heard cb;
    volatile boolean quit;

    /** keys가 null이면 익히기: 호출어를 찾지 않고 들린 말만 알려 줘요. */
    WakeEngine(Context c, List<String> keys, Heard cb) {
        super("wake");
        this.c = c.getApplicationContext();
        this.keys = keys;
        this.cb = cb;
    }

    private static synchronized Model model(Context c) throws Exception {
        String p = ModelStore.path(c);
        if (p == null) throw new Exception("no model");
        if (model == null || !p.equals(modelPath)) {
            model = new Model(p);
            modelPath = p;
        }
        return model;
    }

    @Override
    public void run() {
        AudioRecord rec = null;
        Recognizer r = null;
        boolean woke = false;
        String fail = null;
        try {
            r = new Recognizer(model(c), 16000f);
            int min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min * 2, 12800));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) throw new Exception("mic");
            rec.startRecording();
            short[] buf = new short[1600];
            String lastPartial = "";
            while (!quit) {
                int n = rec.read(buf, 0, buf.length);
                if (n < 0) throw new Exception("mic read");
                if (n == 0) continue;
                boolean end = r.acceptWaveForm(buf, n);
                String txt = end ? field(r.getResult(), "text") : field(r.getPartialResult(), "partial");
                if (txt.isEmpty()) continue;
                if (keys == null) {
                    if (end) cb.said(txt);
                    continue;
                }
                if (!end && txt.equals(lastPartial)) continue;
                lastPartial = end ? "" : txt;
                String t = Cmd.norm(txt);
                for (String k : keys) {
                    if (t.contains(k)) {
                        woke = true;
                        break;
                    }
                }
                if (woke) break;
            }
        } catch (SecurityException e) {
            fail = "마이크 권한이 없어요";
        } catch (Throwable e) {
            fail = "호출어 듣기를 시작하지 못했어요";
        } finally {
            if (rec != null) {
                try {
                    rec.stop();
                } catch (Exception ignored) {
                }
                rec.release();
            }
            if (r != null) r.close();
        }
        if (woke && !quit) cb.wake(this);
        else if (fail != null && !quit) cb.failed(this, fail);
    }

    private static String field(String json, String key) {
        try {
            return new JSONObject(json).optString(key, "").trim();
        } catch (Exception e) {
            return "";
        }
    }
}
