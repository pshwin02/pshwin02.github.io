package kr.gongdori.tvremote;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 말로 리모컨 첫 화면: 큰 마이크 버튼 + 애플 TV 리모컨처럼 생긴 버튼들 */
public class MainActivity extends Activity implements Remote.Ui {
    private static final int REQ_SPEECH = 11;
    // 어두운 화면 색 (애플 TV 리모컨 느낌)
    private static final int BG = 0xFF000000, CARD = 0xFF1C1C1E, KEY = 0xFF2C2C2E, KEY_ON = 0xFF3A3A3C,
            TEXT = 0xFFFFFFFF, SUB = 0xFF8E8E93, BLUE = 0xFF0A84FF, GREEN = 0xFF30D158, RED = 0xFFFF453A,
            ORANGE = 0xFFFF9F0A;

    private SharedPreferences pref;
    private Remote remote;
    private TextView status, heard, result, sleepView, mic, tvInfo, updateHint;
    private LinearLayout settings, foundBox;
    private boolean listening;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        pref = getSharedPreferences(Remote.PREF, MODE_PRIVATE);
        remote = Remote.get(this);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFitsSystemWindows(true);
        LinearLayout root = U.col(this);
        int pad = U.dp(this, 18);
        root.setPadding(pad, U.dp(this, 12), pad, U.dp(this, 40));
        sv.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- 제목
        LinearLayout top = U.row(this);
        top.addView(U.text(this, "말로 리모컨", 30, TEXT, true), U.weight(this, 0));
        final TextView gear = U.text(this, "설정", 17, BLUE, false);
        gear.setPadding(U.dp(this, 12), U.dp(this, 8), 0, U.dp(this, 8));
        top.addView(gear);
        root.addView(top);
        status = U.text(this, "", 14, SUB, true);
        root.addView(status, U.fill(this, 4));

        // ---- 큰 마이크
        mic = U.text(this, "🎤", 46, TEXT, false);
        mic.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(BLUE);
        mic.setBackground(circle);
        mic.setElevation(U.dp(this, 6));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(U.dp(this, 124), U.dp(this, 124));
        mp.gravity = Gravity.CENTER_HORIZONTAL;
        mp.topMargin = U.dp(this, 26);
        root.addView(mic, mp);
        TextView micHint = U.text(this, "눌러서 말하기", 14, SUB, true);
        micHint.setGravity(Gravity.CENTER);
        root.addView(micHint, U.fill(this, 10));
        mic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                listen();
            }
        });
        press(mic);

        heard = U.text(this, "", 19, TEXT, true);
        heard.setGravity(Gravity.CENTER);
        root.addView(heard, U.fill(this, 16));
        result = U.text(this, "“유튜브 틀어줘”, “소리 줄여”, “30분 뒤에 꺼줘”", 15, SUB, false);
        result.setGravity(Gravity.CENTER);
        root.addView(result, U.fill(this, 4));

        sleepView = U.text(this, "", 14, ORANGE, true);
        sleepView.setGravity(Gravity.CENTER);
        sleepView.setPadding(U.dp(this, 14), U.dp(this, 8), U.dp(this, 14), U.dp(this, 8));
        sleepView.setBackground(U.box(this, 0x33FF9F0A, 0, 99));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        sp.topMargin = U.dp(this, 12);
        root.addView(sleepView, sp);
        sleepView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Sleep.cancel(MainActivity.this);
                refreshSleep();
                Toast.makeText(MainActivity.this, "꺼짐 예약을 취소했어요", Toast.LENGTH_SHORT).show();
            }
        });

        // ---- 자주 쓰는 앱
        LinearLayout apps = U.row(this);
        String[][] quick = {{"▶ 유튜브", "youtube"}, {"넷플릭스", "netflix"}, {"티빙", "tving"},
                {"쿠팡플레이", "coupang"}, {"디즈니+", "disney"}, {"웨이브", "wavve"}, {"📺 방송", "live"}};
        for (final String[] q : quick) {
            TextView b = U.text(this, q[0], 15, TEXT, true);
            b.setPadding(U.dp(this, 16), U.dp(this, 10), U.dp(this, 16), U.dp(this, 10));
            b.setBackground(U.box(this, CARD, 0, 99));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = U.dp(this, 8);
            apps.addView(b, lp);
            press(b);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    tap(v, "live".equals(q[1]) ? new Cmd.Act(Cmd.LIVE, "", 0) : new Cmd.Act(Cmd.APP, q[1], 0));
                }
            });
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(apps);
        root.addView(hs, U.fill(this, 26));

        // ---- 리모컨
        root.addView(remotePad(), U.fill(this, 14));

        // ---- 말하는 법
        LinearLayout ex = card();
        ex.addView(U.text(this, "이렇게 말해 보세요", 17, TEXT, true));
        String[] lines = {
                "“유튜브 틀어줘” · “넷플릭스 켜줘” · “방송 보여줘”",
                "“소리 줄여” · “소리 세 칸 올려” · “볼륨 15로”",
                "“음소거” · “음소거 풀어” · “화면 꺼줘”",
                "“채널 올려” · “채널 11번” · “HDMI 2”",
                "“30분 뒤에 꺼줘” · “1시간 반 있다가 꺼줘” · “예약 취소”",
                "“오른쪽 세 번” · “확인” · “뒤로” · “홈”",
                "“티비 켜줘” · “티비 꺼줘”",
                "“유튜브 켜고 소리 줄여” 처럼 한 번에 여러 개도 돼요"};
        for (String l : lines) ex.addView(U.text(this, l, 14, SUB, false), U.fill(this, 8));
        root.addView(ex, U.fill(this, 14));

        // ---- 설정 (접혀 있어요)
        settings = U.col(this);
        settings.setVisibility(View.GONE);
        buildSettings();
        root.addView(settings, U.fill(this, 0));
        gear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean open = settings.getVisibility() != View.VISIBLE;
                settings.setVisibility(open ? View.VISIBLE : View.GONE);
                gear.setText(open ? "완료" : "설정");
                if (open) {
                    refreshTvInfo();
                    root.post(new Runnable() {
                        @Override
                        public void run() {
                            ((ScrollView) root.getParent()).smoothScrollTo(0, settings.getTop());
                        }
                    });
                }
            }
        });

        setContentView(sv);
        remote.setUi(this);
        if (wantsListen(getIntent()) || (saved == null && pref.getBoolean("auto_listen", true))) {
            mic.postDelayed(new Runnable() {
                @Override
                public void run() {
                    listen();
                }
            }, 350);
        }
    }

    private static boolean wantsListen(Intent i) {
        if (i == null || i.getExtras() == null) return false;
        Object o = i.getExtras().get("listen");
        return Boolean.TRUE.equals(o) || "true".equals(o);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (wantsListen(intent)) listen();
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        // 다른 앱 보다가 다시 열면 바로 들어요. (말하기 창에서 돌아온 건 빼고요)
        if (!listening && pref.getBoolean("auto_listen", true)) {
            mic.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!listening && !isFinishing()) listen();
                }
            }, 350);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        remote.setUi(this);
        if (!remote.connected()) remote.connect();
        refreshSleep();
        Updater.schedule(this);
        boolean can = getPackageManager().canRequestPackageInstalls();
        if (updateHint != null) {
            updateHint.setText(can ? "새 버전이 나오면 스스로 업데이트해요" : "눌러서 ‘이 앱의 설치 허용’을 켜 주세요 (한 번만)");
            updateHint.setTextColor(can ? SUB : RED);
        }
        long last = pref.getLong("up_checked", 0);
        if (can && System.currentTimeMillis() - last > 30L * 60 * 1000) {
            pref.edit().putLong("up_checked", System.currentTimeMillis()).apply();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    Updater.checkNow(MainActivity.this, false);
                }
            }).start();
        }
    }

    // ================= 말하기

    private void listen() {
        if (listening) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "TV에 시킬 말을 하세요");
        try {
            listening = true;
            startActivityForResult(i, REQ_SPEECH);
        } catch (Exception e) {
            listening = false;
            Toast.makeText(this, "음성 입력을 쓸 수 없어요. ‘Google’ 앱이 있는지 확인해 주세요.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_SPEECH) return;
        listening = false;
        if (res != RESULT_OK || data == null) return;
        ArrayList<String> said = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (said == null || said.isEmpty()) return;
        for (String s : said) {
            List<Cmd.Act> acts = Cmd.parse(s);
            if (!acts.isEmpty()) {
                heard.setText("“" + s + "”");
                result.setText("보내는 중…");
                result.setTextColor(SUB);
                remote.run(acts);
                return;
            }
        }
        heard.setText("“" + said.get(0) + "”");
        result.setText("아직 모르는 말이에요. 아래 ‘이렇게 말해 보세요’처럼 말해 주세요.");
        result.setTextColor(ORANGE);
    }

    // ================= 리모컨 버튼

    private LinearLayout card() {
        LinearLayout c = U.col(this);
        c.setBackground(U.box(this, CARD, 0, 26));
        int p = U.dp(this, 18);
        c.setPadding(p, p, p, p);
        return c;
    }

    private void tap(View v, Cmd.Act a) {
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        remote.run(Collections.singletonList(a));
    }

    /** 누르는 동안 살짝 밝아져요 */
    private void press(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) view.animate().scaleX(0.94f).scaleY(0.94f).alpha(0.75f).setDuration(70).start();
                else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(110).start();
                }
                return false;
            }
        });
    }

    private TextView key(String label, float sp, int color, final Cmd.Act a, boolean round) {
        TextView t = U.text(this, label, sp, color, true);
        t.setGravity(Gravity.CENTER);
        if (round) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(KEY);
            t.setBackground(g);
        } else {
            t.setBackground(U.box(this, KEY, 0, 18));
        }
        press(t);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tap(v, a);
            }
        });
        return t;
    }

    private LinearLayout.LayoutParams sq(int dp) {
        return new LinearLayout.LayoutParams(U.dp(this, dp), U.dp(this, dp));
    }

    private View remotePad() {
        LinearLayout c = card();
        c.setPadding(U.dp(this, 18), U.dp(this, 20), U.dp(this, 18), U.dp(this, 22));

        // 전원 · 입력 · 음소거
        LinearLayout r1 = U.row(this);
        TextView power = key("⏻", 24, RED, new Cmd.Act(Cmd.POWER_OFF, "", 0), true);
        // 켜져 있으면 끄고, 꺼져 있으면 켜요.
        power.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tap(v, new Cmd.Act(remote.connected() ? Cmd.POWER_OFF : Cmd.POWER_ON, "", 0));
            }
        });
        r1.addView(power, sq(56));
        r1.addView(new View(this), U.weight(this, 0));
        r1.addView(key("HDMI", 13, TEXT, new Cmd.Act(Cmd.INPUT, "", 1), true), sq(56));
        LinearLayout.LayoutParams ml = sq(56);
        ml.leftMargin = U.dp(this, 14);
        r1.addView(key("🔇", 20, TEXT, new Cmd.Act(Cmd.MUTE, "on", 0), true), ml);
        LinearLayout.LayoutParams ml2 = sq(56);
        ml2.leftMargin = U.dp(this, 14);
        r1.addView(key("🔈", 20, TEXT, new Cmd.Act(Cmd.MUTE, "off", 0), true), ml2);
        c.addView(r1);

        // 방향 패드 (동그란 판 위에 화살표, 가운데 확인)
        LinearLayout pad = U.col(this);
        pad.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(KEY);
        pad.setBackground(ring);
        int ps = 236;
        pad.addView(arrow("▲", "UP"), new LinearLayout.LayoutParams(U.dp(this, 78), U.dp(this, 70)));
        LinearLayout mid = U.row(this);
        mid.setGravity(Gravity.CENTER);
        mid.addView(arrow("◀", "LEFT"), new LinearLayout.LayoutParams(U.dp(this, 70), U.dp(this, 78)));
        TextView ok = U.text(this, "확인", 16, TEXT, true);
        ok.setGravity(Gravity.CENTER);
        GradientDrawable okBg = new GradientDrawable();
        okBg.setShape(GradientDrawable.OVAL);
        okBg.setColor(KEY_ON);
        ok.setBackground(okBg);
        press(ok);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tap(v, new Cmd.Act(Cmd.BTN, "ENTER", 1));
            }
        });
        mid.addView(ok, sq(92));
        mid.addView(arrow("▶", "RIGHT"), new LinearLayout.LayoutParams(U.dp(this, 70), U.dp(this, 78)));
        pad.addView(mid);
        pad.addView(arrow("▼", "DOWN"), new LinearLayout.LayoutParams(U.dp(this, 78), U.dp(this, 70)));
        pad.setPadding(0, U.dp(this, 2), 0, U.dp(this, 2));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(U.dp(this, ps), U.dp(this, ps));
        pl.gravity = Gravity.CENTER_HORIZONTAL;
        pl.topMargin = U.dp(this, 22);
        c.addView(pad, pl);

        // 뒤로 · 홈 · 설정
        LinearLayout r3 = U.row(this);
        r3.setGravity(Gravity.CENTER);
        String[][] nav = {{"↩", "BACK"}, {"⌂", "HOME"}, {"⚙", "MENU"}};
        for (int i = 0; i < nav.length; i++) {
            LinearLayout.LayoutParams lp = sq(62);
            if (i > 0) lp.leftMargin = U.dp(this, 28);
            r3.addView(key(nav[i][0], 24, TEXT, new Cmd.Act(Cmd.BTN, nav[i][1], 1), true), lp);
        }
        c.addView(r3, U.fill(this, 22));

        // 볼륨 · 재생 · 채널
        LinearLayout r4 = U.row(this);
        r4.setGravity(Gravity.CENTER);
        r4.addView(rocker("소리", new Cmd.Act(Cmd.VOL_UP, "", 1), new Cmd.Act(Cmd.VOL_DOWN, "", 1)));
        LinearLayout media = U.col(this);
        media.setGravity(Gravity.CENTER);
        media.addView(key("⏯", 22, TEXT, new Cmd.Act(Cmd.MEDIA, "play", 0), true), sq(56));
        LinearLayout.LayoutParams pz = sq(56);
        pz.topMargin = U.dp(this, 10);
        media.addView(key("⏸", 22, TEXT, new Cmd.Act(Cmd.MEDIA, "pause", 0), true), pz);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.leftMargin = U.dp(this, 30);
        mlp.rightMargin = U.dp(this, 30);
        r4.addView(media, mlp);
        r4.addView(rocker("채널", new Cmd.Act(Cmd.CH_UP, "", 1), new Cmd.Act(Cmd.CH_DOWN, "", 1)));
        c.addView(r4, U.fill(this, 24));
        return c;
    }

    private TextView arrow(String s, final String btn) {
        TextView t = U.text(this, s, 20, 0xFFD1D1D6, false);
        t.setGravity(Gravity.CENTER);
        press(t);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tap(v, new Cmd.Act(Cmd.BTN, btn, 1));
            }
        });
        return t;
    }

    /** 세로로 긴 + / − 버튼 */
    private View rocker(String label, final Cmd.Act upAct, final Cmd.Act downAct) {
        LinearLayout r = U.col(this);
        r.setGravity(Gravity.CENTER_HORIZONTAL);
        r.setBackground(U.box(this, KEY, 0, 99));
        TextView up = U.text(this, "+", 30, TEXT, false);
        up.setGravity(Gravity.CENTER);
        TextView mid = U.text(this, label, 12, SUB, true);
        mid.setGravity(Gravity.CENTER);
        TextView down = U.text(this, "−", 30, TEXT, false);
        down.setGravity(Gravity.CENTER);
        if ("채널".equals(label)) {
            up.setText("⌃");
            down.setText("⌄");
        }
        r.addView(up, new LinearLayout.LayoutParams(U.dp(this, 64), U.dp(this, 58)));
        r.addView(mid, new LinearLayout.LayoutParams(U.dp(this, 64), U.dp(this, 20)));
        r.addView(down, new LinearLayout.LayoutParams(U.dp(this, 64), U.dp(this, 58)));
        press(up);
        press(down);
        up.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tap(v, upAct);
            }
        });
        down.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tap(v, downAct);
            }
        });
        return r;
    }

    // ================= 설정

    private Switch toggle(LinearLayout parent, String label, String desc, final String k, boolean def) {
        LinearLayout r = U.row(this);
        LinearLayout t = U.col(this);
        t.addView(U.text(this, label, 16, TEXT, true));
        t.addView(U.text(this, desc, 13, SUB, false));
        r.addView(t, U.weight(this, 0));
        final Switch s = new Switch(this);
        s.setChecked(pref.getBoolean(k, def));
        U.tint(s);
        s.setOnCheckedChangeListener((b, on) -> pref.edit().putBoolean(k, on).apply());
        r.addView(s);
        parent.addView(r, U.fill(this, 14));
        return s;
    }

    private TextView darkButton(String s, boolean primary) {
        TextView t = U.text(this, s, 16, primary ? TEXT : BLUE, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(U.box(this, primary ? BLUE : KEY, 0, 14));
        t.setPadding(U.dp(this, 14), U.dp(this, 13), U.dp(this, 14), U.dp(this, 13));
        press(t);
        return t;
    }

    private void buildSettings() {
        LinearLayout tvc = card();
        tvc.addView(U.text(this, "TV 연결", 17, TEXT, true));
        tvInfo = U.text(this, "", 14, SUB, false);
        tvc.addView(tvInfo, U.fill(this, 6));
        TextView find = darkButton("🔍 TV 다시 찾기", false);
        tvc.addView(find, U.fill(this, 12));
        foundBox = U.col(this);
        tvc.addView(foundBox);
        find.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                foundBox.removeAllViews();
                foundBox.addView(U.text(MainActivity.this, "찾는 중… (10초쯤 걸려요)", 14, SUB, false), U.fill(MainActivity.this, 10));
                remote.rediscover(new Runnable() {
                    @Override
                    public void run() {
                        showFound();
                    }
                });
            }
        });
        tvc.addView(U.text(this, "못 찾으면 TV 주소를 직접 넣어 주세요 (TV 설정 → 네트워크에서 볼 수 있어요)", 13, SUB, false),
                U.fill(this, 14));
        LinearLayout ipRow = U.row(this);
        final EditText ip = U.input(this, "예: 192.168.0.15", false);
        ip.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        ip.setText(remote.ip());
        ip.setBackground(U.box(this, KEY, 0, 12));
        ip.setTextColor(TEXT);
        ip.setHintTextColor(SUB);
        ipRow.addView(ip, U.weight(this, 0));
        TextView go = darkButton("연결", true);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gl.leftMargin = U.dp(this, 8);
        ipRow.addView(go, gl);
        tvc.addView(ipRow, U.fill(this, 8));
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String a = ip.getText().toString().trim();
                if (!a.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
                    Toast.makeText(MainActivity.this, "주소를 192.168.0.15 처럼 넣어 주세요", Toast.LENGTH_SHORT).show();
                    return;
                }
                remote.choose(a, "TV", null);
            }
        });
        TextView reset = U.text(this, "연결 지우고 처음부터", 14, RED, false);
        reset.setPadding(0, U.dp(this, 14), 0, 0);
        tvc.addView(reset);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                remote.forget();
            }
        });
        settings.addView(tvc, U.fill(this, 14));

        LinearLayout opt = card();
        opt.addView(U.text(this, "편하게 쓰기", 17, TEXT, true));
        toggle(opt, "앱 열면 바로 듣기", "아이콘을 누르면 바로 말할 수 있어요", "auto_listen", true);
        opt.addView(U.text(this, "더 빠르게: 알림창을 내려 연필(편집) 버튼 → ‘말로 TV’ 타일을 끌어다 놓으면, 알림창에서 바로 말할 수 있어요. "
                + "앱 아이콘을 꾹 누르면 ‘말하기’도 있어요.", 13, SUB, false), U.fill(this, 14));
        opt.addView(U.text(this, "TV가 꺼져 있을 때 말로 켜려면 TV 설정에서 ‘모바일로 TV 켜기’를 켜 주세요. 삼성: 설정 → 일반 → 네트워크 → 전문가 설정 → ‘모바일로 TV 켜기’, ‘IP 원격’. LG: 설정 → 일반(또는 연결). "
                + "TV가 켜진 상태에서 한 번 연결한 뒤부터 돼요.", 13, SUB, false), U.fill(this, 10));
        settings.addView(opt, U.fill(this, 14));

        LinearLayout up = card();
        up.addView(U.text(this, "버전 " + Updater.currentName(this), 17, TEXT, true));
        updateHint = U.text(this, "", 13, SUB, false);
        up.addView(updateHint, U.fill(this, 4));
        updateHint.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!getPackageManager().canRequestPackageInstalls()) {
                    startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName())));
                }
            }
        });
        TextView check = darkButton("새 버전 확인", false);
        up.addView(check, U.fill(this, 12));
        check.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        Updater.checkNow(MainActivity.this, true);
                    }
                }).start();
            }
        });
        settings.addView(up, U.fill(this, 14));
    }

    private void refreshTvInfo() {
        if (tvInfo == null) return;
        String ip = remote.ip();
        String me = Discovery.myIp();
        tvInfo.setText((ip.isEmpty() ? "아직 연결한 TV가 없어요" : "")
                + (ip.isEmpty() ? "" : (remote.name().isEmpty() ? "TV" : remote.name()) + " · " + ip
                + (remote.connected() ? " · 연결됨" : ""))
                + "\n내 폰 와이파이 주소: " + (me.isEmpty() ? "없음 (와이파이를 켜 주세요)" : me));
    }

    private void showFound() {
        foundBox.removeAllViews();
        List<Discovery.Found> list = remote.lastFound;
        if (list.isEmpty()) {
            String me = Discovery.myIp();
            foundBox.addView(U.text(this, "찾지 못했어요. 이것들을 확인해 주세요:\n"
                    + "① TV가 켜져 있나요? (꺼져 있으면 못 찾아요)\n"
                    + "② 삼성 TV: 설정 → 일반 → 외부 기기 관리 → 기기 연결 관리자에서 ‘접근 알림’이 켜져 있나요?\n"
                    + "   LG TV: ‘LG Connect Apps’ 또는 ‘모바일로 TV 켜기’를 켜 주세요\n"
                    + "③ 폰과 TV가 같은 와이파이인가요? (게스트 와이파이는 안 돼요)\n"
                    + (me.isEmpty() ? "⚠ 지금 폰이 와이파이에 연결돼 있지 않아요."
                    : "내 폰 주소: " + me + "\nTV 설정 → 네트워크의 TV 주소가 " + me.substring(0, me.lastIndexOf('.') + 1)
                    + "○ 처럼 앞부분이 같아야 해요. 같다면 그 주소를 아래 칸에 넣어 주세요."),
                    14, ORANGE, false), U.fill(this, 10));
            return;
        }
        for (final Discovery.Found f : list) {
            TextView b = darkButton(f.name + "  (" + f.ip + ")" + (f.ip.equals(remote.ip()) ? "  ✓" : ""), false);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            foundBox.addView(b, U.fill(this, 8));
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    remote.choose(f.ip, f.name, f.brand);
                    foundBox.removeAllViews();
                }
            });
        }
    }

    private void refreshSleep() {
        String t = Sleep.text(this);
        sleepView.setVisibility(t.isEmpty() ? View.GONE : View.VISIBLE);
        sleepView.setText("⏰ " + t + "에 TV가 꺼져요 · 눌러서 취소");
    }

    // ================= 연결 상태 / 결과

    @Override
    public void state(int st, String text) {
        int color = st == Remote.ST_ON ? GREEN : st == Remote.ST_FAIL ? RED : st == Remote.ST_PROMPT ? ORANGE : SUB;
        status.setText("● " + text);
        status.setTextColor(color);
        if (st == Remote.ST_PROMPT) {
            result.setText(text);
            result.setTextColor(ORANGE);
        }
        refreshTvInfo();
    }

    @Override
    public void done(String text, boolean ok) {
        result.setText(text);
        result.setTextColor(ok ? GREEN : RED);
        refreshSleep();
        refreshTvInfo();
    }

    @Override
    protected void onDestroy() {
        remote.setUi(null);
        super.onDestroy();
    }
}
