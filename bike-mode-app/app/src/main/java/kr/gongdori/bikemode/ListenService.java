package kr.gongdori.bikemode;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * 다른 앱을 보는 동안에도 듣는 일을 맡아요.
 * 1) 호출어 기다리기: 폰 안의 엔진(WakeEngine)이 계속 들어요.
 * 2) 명령 듣기: 호출어가 들리거나 버튼을 누르면 폰의 음성 인식으로 한 마디를 받아 적어요.
 * 3) 받아 적은 말을 Cmd가 할 일로 바꾸고, 여기서 실행해요.
 */
public class ListenService extends Service implements RecognitionListener, WakeEngine.Heard {
    interface Ui {
        void state();

        void heard(String text);
    }

    static volatile Ui ui;
    static ListenService me;
    /** 지금 명령을 듣는 중인지, 들린 말, 방금 한 일 */
    static boolean sListening;
    static String sHeard = "";
    static String sMsg = "";
    static boolean sEnroll;
    private static boolean front;

    private final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private TextView pill;
    private WindowManager.LayoutParams pillLp;
    private SpeechRecognizer sr;
    private WakeEngine eng;
    private String pendingNav;
    private boolean pendingNote;
    private ToneGenerator tone;
    private TextToSpeech tts;
    private boolean ttsOk;

    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            if (sr != null) fail("못 들었어요. 다시 불러 주세요.");
        }
    };
    private final Runnable idle = new Runnable() {
        @Override
        public void run() {
            sMsg = "";
            rest();
        }
    };

    /** 우리 앱 화면이 보이는 동안에는 떠 있는 버튼을 숨겨요. */
    static void front(boolean f) {
        front = f;
        if (me != null) me.pill();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        me = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        try {
            tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90);
        } catch (Exception ignored) {
        }
        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    int r = tts.setLanguage(Locale.KOREAN);
                    ttsOk = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED;
                }
            }
        });
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        String a = i == null || i.getAction() == null ? "" : i.getAction();
        if (!foreground()) {
            Store.setWakeOn(this, false);
            sMsg = "듣기를 시작하지 못했어요. 앱을 열고 다시 눌러 주세요.";
            update();
            stopSelf();
            return START_NOT_STICKY;
        }
        switch (a) {
            case "wake_on":
                Store.setWakeOn(this, true);
                sEnroll = false;
                if (!sListening) {
                    stopEngine();
                    startEngine();
                }
                break;
            case "wake_off":
                Store.setWakeOn(this, false);
                stopEngine();
                if (!sListening) rest();
                break;
            case "talk":
                pendingNav = i.getStringExtra("nav");
                listen(pendingNav != null ? "어디로 갈까요?" : "");
                break;
            case "enroll_on":
                sEnroll = true;
                stopListening();
                stopEngine();
                startEngine();
                break;
            case "enroll_off":
                sEnroll = false;
                stopEngine();
                rest();
                break;
            default:
                rest();
        }
        update();
        return START_NOT_STICKY;
    }

    private boolean foreground() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel("listen", "듣는 중", NotificationManager.IMPORTANCE_LOW));
            int f = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), f);
            PendingIntent off = PendingIntent.getService(this, 1,
                    new Intent(this, ListenService.class).setAction("wake_off"), f);
            Notification n = new Notification.Builder(this, "listen")
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .setContentTitle("자전거 모드")
                    .setContentText("“" + Store.wake(this) + "”라고 부르면 들어요")
                    .setContentIntent(open)
                    .setOngoing(true)
                    .addAction(new Notification.Action.Builder(null, "끄기", off).build())
                    .build();
            if (Build.VERSION.SDK_INT >= 30) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(7, n);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- 호출어 기다리기 ----------

    private void startEngine() {
        if (eng != null) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            sMsg = "마이크 권한이 없어요";
            return;
        }
        if (!ModelStore.ready(this)) {
            sMsg = "음성 파일을 먼저 받아 주세요";
            return;
        }
        eng = new WakeEngine(this, sEnroll ? null : Store.wakeKeys(this), this);
        eng.start();
    }

    private void stopEngine() {
        WakeEngine e = eng;
        eng = null;
        if (e == null) return;
        e.quit = true;
        try {
            e.join(700);
        } catch (InterruptedException ignored) {
        }
    }

    @Override
    public void wake(final WakeEngine from) {
        h.post(new Runnable() {
            @Override
            public void run() {
                if (eng != from) return;
                eng = null;
                pendingNav = null;
                listen("");
            }
        });
    }

    @Override
    public void said(final String text) {
        h.post(new Runnable() {
            @Override
            public void run() {
                Ui u = ui;
                if (sEnroll && u != null) u.heard(text);
            }
        });
    }

    @Override
    public void failed(final WakeEngine from, final String msg) {
        h.post(new Runnable() {
            @Override
            public void run() {
                if (eng != from) return;
                eng = null;
                Store.setWakeOn(ListenService.this, false);
                sEnroll = false;
                sMsg = msg;
                update();
                h.postDelayed(idle, 4000);
            }
        });
    }

    // ---------- 명령 듣기 ----------

    private void listen(String prompt) {
        h.removeCallbacks(idle);
        h.removeCallbacks(timeout);
        stopEngine();
        stopListening();
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            done("이 폰에서 음성 인식을 쓸 수 없어요. Google 앱이 켜져 있는지 확인해 주세요.");
            return;
        }
        beep(ToneGenerator.TONE_PROP_BEEP);
        sListening = true;
        sHeard = prompt;
        sMsg = "";
        try {
            sr = SpeechRecognizer.createSpeechRecognizer(this);
            sr.setRecognitionListener(this);
            Intent r = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            r.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            r.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR");
            r.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            r.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            r.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            sr.startListening(r);
            h.postDelayed(timeout, 12000);
        } catch (Exception e) {
            fail("음성 인식을 시작하지 못했어요");
            return;
        }
        update();
    }

    private void stopListening() {
        h.removeCallbacks(timeout);
        SpeechRecognizer s = sr;
        sr = null;
        sListening = false;
        if (s != null) {
            try {
                s.cancel();
                s.destroy();
            } catch (Exception ignored) {
            }
        }
    }

    private static String first(Bundle b) {
        ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return l == null || l.isEmpty() || l.get(0) == null ? "" : l.get(0).trim();
    }

    @Override
    public void onPartialResults(Bundle b) {
        if (sr == null) return;
        String t = first(b);
        if (!t.isEmpty()) {
            sHeard = t;
            update();
        }
    }

    @Override
    public void onResults(Bundle b) {
        if (sr == null) return;
        String t = first(b);
        stopListening();
        if (t.isEmpty()) {
            fail("못 들었어요. 다시 불러 주세요.");
            return;
        }
        sHeard = t;
        String nav = pendingNav;
        pendingNav = null;
        if (pendingNote) {
            pendingNote = false;
            done(note(Cmd.noteText(t)));
            return;
        }
        if (nav != null) {
            String d = Cmd.dest(t);
            if (d.isEmpty()) fail("목적지를 못 들었어요");
            else goNav(nav, d);
            return;
        }
        String m = run(Cmd.parse(t), t);
        if (m != null) done(m);
    }

    @Override
    public void onError(int error) {
        if (sr == null) return;
        fail(error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                ? "인터넷이 안 돼서 말을 못 받아 적었어요" : "못 들었어요. 다시 불러 주세요.");
    }

    private void fail(String msg) {
        pendingNav = null;
        pendingNote = false;
        stopListening();
        beep(ToneGenerator.TONE_PROP_NACK);
        done(msg);
    }

    /** 한 일을 잠깐 보여 주고, 다시 호출어를 기다려요. */
    private void done(String msg) {
        sListening = false;
        sMsg = msg;
        update();
        h.removeCallbacks(idle);
        h.postDelayed(idle, 3500);
    }

    private void rest() {
        if (sListening) return;
        if (Store.wakeOn(this) || sEnroll) {
            startEngine();
            update();
        } else {
            stopEngine();
            update();
            removePill();
            stopForeground(true);
            stopSelf();
        }
    }

    // ---------- 실행 ----------

    private void goNav(String map, final String dest) {
        sMsg = "“" + dest + "” 길을 찾고 있어요";
        update();
        Apps.nav(this, map, dest, new Apps.Told() {
            @Override
            public void say(String msg) {
                done(msg);
            }
        });
    }

    /** 한 일을 알려 줄 말을 돌려줘요. null이면 이어서 다른 일을 하는 중이에요. */
    private String run(Cmd c, String heard) {
        // 원클릭 버튼 이름을 말하면 그걸 먼저 해요. 예: "메가리카노 주문해 줘"
        int m = MacroService.match(this, heard);
        if (m >= 0) {
            if (MacroService.me == null) return "접근성에서 ‘원클릭 주문’을 켜야 해요";
            MacroService.me.play(m);
            return "원클릭 실행";
        }
        switch (c.type) {
            case Cmd.FAV: {
                String pkg = Store.fav(this, c.n - 1);
                if (c.n < 1 || c.n > 6) return c.n + "번은 없어요. 1번부터 6번까지 있어요.";
                if (pkg.isEmpty()) return c.n + "번은 비어 있어요";
                return open(pkg);
            }
            case Cmd.OPEN: {
                String pkg = Apps.find(this, c.arg);
                if (pkg != null) return open(pkg);
                if (c.search) return yt(c.arg);
                beep(ToneGenerator.TONE_PROP_NACK);
                return "못 알아들었어요: “" + heard + "”";
            }
            case Cmd.YT:
                return yt(c.arg);
            case Cmd.NOTE:
                if (c.arg.isEmpty()) {
                    pendingNote = true;
                    listen("뭐라고 적을까요?");
                    return null;
                }
                return note(c.arg);
            case Cmd.NAV: {
                String map = c.map != null ? c.map : Store.map(this);
                if (c.arg.isEmpty()) {
                    pendingNav = map;
                    listen("어디로 갈까요?");
                    return null;
                }
                goNav(map, c.arg);
                return null;
            }
            case Cmd.COMBO:
                try {
                    startActivity(new Intent(this, MainActivity.class).putExtra("combo", c.n)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) {
                    return needOverlay();
                }
                return Store.COMBO_NAME[c.n];
            case Cmd.HOME:
                try {
                    startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) {
                    return needOverlay();
                }
                return "자전거 모드";
            case Cmd.NEXT:
                return key(KeyEvent.KEYCODE_MEDIA_NEXT, "다음");
            case Cmd.PREV:
                return key(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "이전");
            case Cmd.PAUSE:
                return key(KeyEvent.KEYCODE_MEDIA_PAUSE, "멈춤");
            case Cmd.PLAY:
                return key(KeyEvent.KEYCODE_MEDIA_PLAY, "재생");
            case Cmd.VOLUP:
                Apps.volume(this, AudioManager.ADJUST_RAISE, 2);
                return "소리 크게";
            case Cmd.VOLDOWN:
                Apps.volume(this, AudioManager.ADJUST_LOWER, 2);
                return "소리 작게";
            case Cmd.MUTE:
                Apps.volume(this, AudioManager.ADJUST_TOGGLE_MUTE, 1);
                return "소리 끔/켬";
            case Cmd.TIME: {
                String t = new SimpleDateFormat("a h시 m분", Locale.KOREAN).format(new Date());
                if (ttsOk) tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "time");
                return t;
            }
            case Cmd.STOP:
                Store.setWakeOn(this, false);
                return "호출어를 껐어요";
            default:
                beep(ToneGenerator.TONE_PROP_NACK);
                return "못 알아들었어요: “" + heard + "”";
        }
    }

    private String open(String pkg) {
        String l = Apps.label(this, pkg);
        if (!Apps.installed(this, pkg)) return "그 앱이 폰에 없어요";
        if (!Apps.open(this, pkg)) return needOverlay();
        return l + " 열어요";
    }

    private String note(String text) {
        if (!Apps.note(this, text)) return "구글 킵 앱을 열지 못했어요";
        if (MacroService.me != null) {
            MacroService.me.closeNote(4);
            return "메모: " + text;
        }
        return "메모: " + text + " · 뒤로 가면 저장돼요";
    }

    private String yt(String q) {
        return Apps.youtube(this, q) ? "유튜브에서 “" + q + "”" : "유튜브 앱을 열지 못했어요";
    }

    /** 음성 인식이 끝나면 영상이 다시 재생될 수 있어서, 조금 기다렸다가 눌러요. */
    private String key(final int code, String msg) {
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                Apps.media(ListenService.this, code);
            }
        }, 700);
        return msg;
    }

    private String needOverlay() {
        return "앱을 열려면 설정에서 ‘다른 앱 위에 표시’를 켜 주세요";
    }

    private void beep(int t) {
        try {
            if (tone != null) tone.startTone(t, 150);
        } catch (Exception ignored) {
        }
    }

    // ---------- 다른 앱 위에 떠 있는 버튼 ----------

    private void update() {
        pill();
        Ui u = ui;
        if (u != null) u.state();
    }

    private void pill() {
        boolean show = Settings.canDrawOverlays(this) && !front
                && (sListening || !sMsg.isEmpty() || eng != null);
        if (!show) {
            removePill();
            return;
        }
        if (pill == null) {
            pill = U.text(this, "", 17, 0xFF000000, true);
            pill.setPadding(U.dp(this, 20), U.dp(this, 14), U.dp(this, 20), U.dp(this, 14));
            pill.setMaxWidth(U.dp(this, 300));
            pillLp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                    PixelFormat.TRANSLUCENT);
            pillLp.gravity = Gravity.TOP | Gravity.END;
            pillLp.x = U.dp(this, 12);
            int y = Store.pillY(this);
            pillLp.y = y >= 0 ? y : U.dp(this, 96);
            pill.setOnTouchListener(new View.OnTouchListener() {
                private float downY;
                private int startY;
                private boolean moved;

                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            downY = e.getRawY();
                            startY = pillLp.y;
                            moved = false;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            float dy = e.getRawY() - downY;
                            if (Math.abs(dy) > U.dp(ListenService.this, 12)) moved = true;
                            if (moved && pill != null) {
                                pillLp.y = Math.max(0, startY + (int) dy);
                                try {
                                    wm.updateViewLayout(pill, pillLp);
                                } catch (Exception ignored) {
                                }
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                            if (moved) Store.setPillY(ListenService.this, pillLp.y);
                            else if (!sListening) {
                                pendingNav = null;
                                listen("");
                            }
                            return true;
                        default:
                            return false;
                    }
                }
            });
            try {
                wm.addView(pill, pillLp);
            } catch (Exception e) {
                pill = null;
                return;
            }
        }
        String t;
        int bg = U.ACC;
        if (sListening) t = "● 듣고 있어요… " + sHeard;
        else if (!sMsg.isEmpty()) t = sMsg;
        else {
            t = sEnroll ? "● 호출어 익히는 중" : "● “" + Store.wake(this) + "”";
            bg = 0xE6C6FF3D;
        }
        pill.setText(t);
        pill.setBackground(U.box(this, bg, 26));
    }

    private void removePill() {
        if (pill == null) return;
        try {
            wm.removeView(pill);
        } catch (Exception ignored) {
        }
        pill = null;
    }

    @Override
    public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        stopListening();
        stopEngine();
        removePill();
        if (tts != null) {
            tts.shutdown();
            tts = null;
        }
        if (tone != null) {
            tone.release();
            tone = null;
        }
        sListening = false;
        sEnroll = false;
        sHeard = "";
        me = null;
        Ui u = ui;
        if (u != null) u.state();
        super.onDestroy();
    }

    @Override
    public void onReadyForSpeech(Bundle params) {
    }

    @Override
    public void onBeginningOfSpeech() {
    }

    @Override
    public void onRmsChanged(float rmsdB) {
    }

    @Override
    public void onBufferReceived(byte[] buffer) {
    }

    @Override
    public void onEndOfSpeech() {
    }

    @Override
    public void onEvent(int eventType, Bundle params) {
    }
}
