package kr.gongdori.bikemode;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** 자전거 탈 때 보는 화면. 큰 버튼과 말로 써요. */
public class MainActivity extends Activity implements ListenService.Ui {
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout wakeCard, heardList;
    private TextView wakeTitle, wakeSub, wakeBtn, notice;
    private boolean inSettings;
    private String pending;
    private final List<String> heard = new ArrayList<>();

    private interface Pick {
        void got(String pkg);
    }

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (ModelStore.busy) {
                refresh();
                h.postDelayed(this, 500);
                return;
            }
            if (ModelStore.ready(MainActivity.this)) {
                toast("음성 파일을 받았어요");
                if (!inSettings) act("wake");
                else settings();
            } else {
                toast(ModelStore.err.isEmpty() ? "음성 파일을 받지 못했어요" : ModelStore.err);
            }
            refresh();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(U.BG);
        getWindow().setNavigationBarColor(U.BG);
        home();
        Updater.schedule(this);
        handle(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handle(i);
    }

    /** "지도 모드"라고 말하면 서비스가 이 화면을 앞으로 불러서 화면을 나누게 해요. */
    private void handle(Intent i) {
        final int c = i == null ? -1 : i.getIntExtra("combo", -1);
        final int pin = i == null ? -1 : i.getIntExtra("pin", -1);
        if (pin >= 0) {
            i.removeExtra("pin");
            new AlertDialog.Builder(this).setTitle("홈 화면에도 둘까요?")
                    .setMessage("홈 화면에 버튼을 꺼내 두면 자전거 모드를 열지 않고 한 번에 실행할 수 있어요. "
                            + "말로는 호출어 뒤에 버튼 이름을 말하면 돼요.")
                    .setPositiveButton("홈 화면에 두기", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) {
                            pinHome(pin);
                        }
                    }).setNegativeButton("괜찮아요", null).show();
        }
        if (c < 0 || c > 1) return;
        i.removeExtra("combo");
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                Apps.split(MainActivity.this, Store.combo(MainActivity.this, c));
            }
        }, 600);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ListenService.ui = this;
        ListenService.front(true);
        if (inSettings) settings();
        else home();
        if (ModelStore.busy) {
            h.removeCallbacks(poll);
            h.post(poll);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        ListenService.front(false);
        if (ListenService.sEnroll) svc("enroll_off", null);
    }

    @Override
    protected void onDestroy() {
        if (ListenService.ui == this) ListenService.ui = null;
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (inSettings) {
            if (ListenService.sEnroll) svc("enroll_off", null);
            home();
        } else super.onBackPressed();
    }

    // ---------- 첫 화면 ----------

    private void home() {
        inSettings = false;
        LinearLayout page = U.col(this);
        page.setBackgroundColor(U.BG);
        int p = U.dp(this, 18);
        page.setPadding(p, U.dp(this, 12), p, p);

        LinearLayout top = U.row(this);
        top.addView(U.text(this, "자전거 모드", 15, U.DIM, true), U.weight(this, 1, 0));
        TextView set = U.text(this, "설정", 16, U.ACC, true);
        set.setPadding(U.dp(this, 16), U.dp(this, 12), 0, U.dp(this, 12));
        set.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                settings();
            }
        });
        top.addView(set);
        page.addView(top);

        wakeCard = U.col(this);
        wakeCard.setPadding(U.dp(this, 20), U.dp(this, 16), U.dp(this, 20), U.dp(this, 16));
        LinearLayout r = U.row(this);
        View dot = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(U.ACC);
        dot.setBackground(d);
        r.addView(dot, new LinearLayout.LayoutParams(U.dp(this, 12), U.dp(this, 12)));
        wakeTitle = U.text(this, "", 28, U.INK, true);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.leftMargin = U.dp(this, 10);
        r.addView(wakeTitle, tl);
        wakeCard.addView(r);
        wakeSub = U.text(this, "", 16, U.SUB, false);
        wakeCard.addView(wakeSub, U.fill(this, 6));
        page.addView(wakeCard, U.fill(this, 4));

        notice = U.text(this, "유튜브나 지도를 보는 중에도 쓰려면 눌러서 ‘다른 앱 위에 표시’를 켜 주세요", 14, U.ACC, true);
        notice.setBackground(U.box(this, U.LISTEN, 16));
        notice.setPadding(U.dp(this, 16), U.dp(this, 12), U.dp(this, 16), U.dp(this, 12));
        notice.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                overlaySettings();
            }
        });
        page.addView(notice, U.fill(this, 10));

        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(true);
        LinearLayout mid = U.col(this);
        mid.addView(label("즐겨찾기 · “1번 틀어줘” · 길게 누르면 바꿔요"));
        for (int row = 0; row < 3; row++) {
            LinearLayout g = U.row(this);
            g.addView(tile(row * 2), cell(0));
            g.addView(tile(row * 2 + 1), cell(10));
            mid.addView(g, U.fill(this, row == 0 ? 0 : 10));
        }
        mid.addView(label("화면 조합 · “지도 모드”"));
        LinearLayout cr = U.row(this);
        cr.addView(combo(0), U.weight(this, 1, 0));
        cr.addView(combo(1), U.weight(this, 1, 10));
        mid.addView(cr);
        mid.addView(label("자전거 길 · “한강공원까지 안내해줘”"));
        LinearLayout nr = U.row(this);
        nr.addView(navBtn("네이버 지도", "naver"), U.weight(this, 1, 0));
        nr.addView(navBtn("카카오맵", "kakao"), U.weight(this, 1, 10));
        mid.addView(nr);
        mid.addView(label("원클릭 · 어떤 앱이든 내 순서대로 · 길게 누르면 바꿔요"));
        for (int row = 0; row < 3; row++) {
            LinearLayout mr = U.row(this);
            mr.addView(macro(row * 2), U.weight(this, 1, 0));
            mr.addView(macro(row * 2 + 1), U.weight(this, 1, 10));
            mid.addView(mr, U.fill(this, row == 0 ? 0 : 10));
        }
        sc.addView(mid);
        page.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout bottom = U.row(this);
        wakeBtn = U.button(this, "", U.CARD, U.INK, 17, 76);
        wakeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Store.wakeOn(MainActivity.this)) {
                    if (ListenService.me != null) svc("wake_off", null);
                    else Store.setWakeOn(MainActivity.this, false);
                    refresh();
                } else act("wake");
            }
        });
        bottom.addView(wakeBtn, U.weight(this, 1, 0));
        TextView talk = U.button(this, "말하기", U.ACC, 0xFF000000, 21, 76);
        talk.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act("talk");
            }
        });
        bottom.addView(talk, U.weight(this, 1.3f, 12));
        page.addView(bottom, U.fill(this, 12));

        setContentView(page);
        refresh();
    }

    private TextView label(String s) {
        TextView t = U.text(this, s, 14, U.DIM, true);
        t.setPadding(U.dp(this, 4), U.dp(this, 16), 0, U.dp(this, 8));
        return t;
    }

    private LinearLayout.LayoutParams cell(int leftDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, U.dp(this, 92), 1f);
        lp.leftMargin = U.dp(this, leftDp);
        return lp;
    }

    private View tile(final int i) {
        final String pkg = Store.fav(this, i);
        final boolean has = Apps.installed(this, pkg);
        FrameLayout f = new FrameLayout(this);
        f.setBackground(U.box(this, U.CARD, 24));
        int p = U.dp(this, 14);
        TextView num = U.text(this, String.valueOf(i + 1), 30, has ? U.ACC : 0xFF48484A, true);
        FrameLayout.LayoutParams a = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        a.setMargins(p, U.dp(this, 6), 0, 0);
        f.addView(num, a);
        Drawable ic = has ? Apps.icon(this, pkg) : null;
        if (ic != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(ic);
            FrameLayout.LayoutParams b = new FrameLayout.LayoutParams(U.dp(this, 38), U.dp(this, 38), Gravity.TOP | Gravity.END);
            b.setMargins(0, U.dp(this, 12), U.dp(this, 12), 0);
            f.addView(iv, b);
        }
        String name = has ? Apps.label(this, pkg) : pkg.isEmpty() ? "비어 있음" : "앱이 없어요";
        TextView l = U.text(this, name, 17, has ? U.INK : U.DIM, true);
        l.setSingleLine(true);
        FrameLayout.LayoutParams c = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        c.setMargins(p, 0, p, U.dp(this, 12));
        f.addView(l, c);
        final Runnable change = new Runnable() {
            @Override
            public void run() {
                pick((i + 1) + "번에 넣을 앱", new Pick() {
                    @Override
                    public void got(String chosen) {
                        Store.setFav(MainActivity.this, i, chosen);
                        home();
                    }
                });
            }
        };
        f.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (has) {
                    if (!Apps.open(MainActivity.this, pkg)) toast("앱을 열지 못했어요");
                } else change.run();
            }
        });
        f.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                change.run();
                return true;
            }
        });
        return f;
    }

    private View combo(final int i) {
        String[] c = Store.combo(this, i);
        LinearLayout b = U.col(this);
        b.setBackground(U.box(this, U.CARD, 22));
        b.setPadding(U.dp(this, 16), U.dp(this, 14), U.dp(this, 16), U.dp(this, 14));
        b.addView(U.text(this, Store.COMBO_NAME[i], 17, U.INK, true));
        b.addView(U.text(this, "위 " + nameOf(c[0]) + " · 아래 " + nameOf(c[1]), 13, U.SUB, false), U.fill(this, 4));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Apps.split(MainActivity.this, Store.combo(MainActivity.this, i));
            }
        });
        b.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                pick(Store.COMBO_NAME[i] + ": 위에 둘 앱", new Pick() {
                    @Override
                    public void got(final String top) {
                        if (top.isEmpty()) return;
                        pick(Store.COMBO_NAME[i] + ": 아래에 둘 앱", new Pick() {
                            @Override
                            public void got(String bottom) {
                                if (bottom.isEmpty()) return;
                                Store.setCombo(MainActivity.this, i, top, bottom);
                                home();
                            }
                        });
                    }
                });
                return true;
            }
        });
        return b;
    }

    private String nameOf(String pkg) {
        String l = Apps.label(this, pkg);
        return l.isEmpty() ? "없는 앱" : l;
    }

    private View navBtn(String name, final String map) {
        TextView b = U.button(this, name, U.CARD, U.INK, 16, 58);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act("talk:" + map);
            }
        });
        return b;
    }

    // ---------- 원클릭 주문 ----------

    private View macro(final int i) {
        String name = "", sub = "";
        try {
            org.json.JSONObject m = new org.json.JSONObject(Store.macro(this, i));
            name = m.optString("name");
            sub = nameOf(m.optString("pkg")) + " · " + m.getJSONArray("steps").length() + "단계"
                    + (m.optBoolean("pin") ? " · 비밀번호는 직접" : "");
        } catch (Exception ignored) {
        }
        final boolean has = !name.isEmpty();
        LinearLayout b = U.col(this);
        b.setBackground(U.box(this, has ? U.LISTEN : U.CARD, 22));
        b.setPadding(U.dp(this, 16), U.dp(this, 14), U.dp(this, 16), U.dp(this, 14));
        b.setMinimumHeight(U.dp(this, 76));
        b.addView(U.text(this, has ? name : "＋ 원클릭 만들기", 17, has ? U.ACC : U.DIM, true));
        b.addView(U.text(this, has ? sub : "한 번 보여 주면 기억해요", 13, U.SUB, false), U.fill(this, 4));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!macroReady()) return;
                if (has) MacroService.me.play(i);
                else newMacro(i);
            }
        });
        b.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (!has) return false;
                new AlertDialog.Builder(MainActivity.this).setTitle("이 주문 버튼")
                        .setItems(new String[]{"홈 화면에 꺼내기", "다시 만들기", "지우기"}, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                if (w == 0) pinHome(i);
                                else if (w == 1) {
                                    if (macroReady()) newMacro(i);
                                } else {
                                    Store.setMacro(MainActivity.this, i, "");
                                    home();
                                }
                            }
                        }).show();
                return true;
            }
        });
        return b;
    }

    /** 홈 화면에 이 버튼을 꺼내요. 그림은 주문 앱의 그림을 써서 알아보기 쉽게 해요. */
    private void pinHome(int i) {
        try {
            org.json.JSONObject m = new org.json.JSONObject(Store.macro(this, i));
            android.content.pm.ShortcutManager sm = getSystemService(android.content.pm.ShortcutManager.class);
            if (sm == null || !sm.isRequestPinShortcutSupported()) {
                toast("이 폰의 홈 화면은 버튼 꺼내기를 지원하지 않아요");
                return;
            }
            android.content.pm.ShortcutInfo.Builder b = new android.content.pm.ShortcutInfo.Builder(this, "macro" + i)
                    .setShortLabel(m.optString("name"))
                    .setIntent(new Intent(this, RunActivity.class).setAction("kr.gongdori.bikemode.RUN")
                            .putExtra("slot", i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            Drawable ic = Apps.icon(this, m.optString("pkg"));
            if (ic != null) {
                int s = U.dp(this, 48);
                android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(s, s, android.graphics.Bitmap.Config.ARGB_8888);
                ic.setBounds(0, 0, s, s);
                ic.draw(new android.graphics.Canvas(bmp));
                b.setIcon(android.graphics.drawable.Icon.createWithBitmap(bmp));
            }
            sm.requestPinShortcut(b.build(), null);
        } catch (Exception e) {
            toast("홈 화면에 꺼내지 못했어요");
        }
    }

    /** 버튼을 대신 눌러 주는 기능이 켜져 있는지 보고, 꺼져 있으면 켜는 곳으로 안내해요. */
    private boolean macroReady() {
        if (MacroService.me != null) return true;
        new AlertDialog.Builder(this).setTitle("한 번만 켜 주세요")
                .setMessage("주문 앱의 버튼을 대신 누르려면 ‘접근성’에서 ‘자전거 모드 원클릭 주문’을 켜야 해요.\n\n"
                        + "‘제한된 설정’이라며 안 켜지면: 설정 > 애플리케이션 > 자전거 모드 > 오른쪽 위 점 세 개 > "
                        + "‘제한된 설정 허용’을 누른 뒤 다시 켜 주세요.")
                .setPositiveButton("접근성 열기", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        try {
                            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        } catch (Exception e) {
                            toast("설정 > 접근성 > 설치된 앱에서 켜 주세요");
                        }
                    }
                }).setNegativeButton("나중에", null).show();
        return false;
    }

    private void newMacro(final int i) {
        pick("어느 앱에서 할까요", new Pick() {
            @Override
            public void got(final String pkg) {
                if (pkg.isEmpty()) return;
                final EditText name = new EditText(MainActivity.this);
                name.setHint("예: 수색점 메가리카노");
                name.setSingleLine(true);
                new AlertDialog.Builder(MainActivity.this).setTitle("버튼 이름").setView(name)
                        .setMessage("‘시작’을 누르면 그 앱이 열려요. 평소 하던 대로 끝까지 누르세요. "
                                + "주문이라면 이때 실제로 주문돼요. 다 끝나면 화면 위의 연두색 띠를 누르세요.\n\n"
                                + "결제 비밀번호 숫자는 기억하지 않아요.")
                        .setPositiveButton("시작", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                String n = name.getText().toString().trim();
                                if (MacroService.me != null) MacroService.me.record(i, n.isEmpty() ? "주문 " + (i + 1) : n, pkg);
                            }
                        }).setNegativeButton("취소", null).show();
            }
        });
    }

    private void pick(String title, final Pick cb) {
        final List<String[]> apps = Apps.launchers(this);
        String[] names = new String[apps.size() + 1];
        names[0] = "(비우기)";
        for (int i = 0; i < apps.size(); i++) names[i + 1] = apps.get(i)[1];
        new AlertDialog.Builder(this).setTitle(title).setItems(names, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int w) {
                cb.got(w == 0 ? "" : apps.get(w - 1)[0]);
            }
        }).show();
    }

    // ---------- 듣기 시작 ----------

    private void svc(String action, String nav) {
        Intent i = new Intent(this, ListenService.class).setAction(action);
        if (nav != null) i.putExtra("nav", nav);
        try {
            startForegroundService(i);
        } catch (Exception e) {
            toast("듣기를 시작하지 못했어요");
        }
    }

    /** "wake", "enroll", "talk", "talk:naver", "talk:kakao" */
    private void act(String a) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pending = a;
            requestPermissions(Build.VERSION.SDK_INT >= 33
                    ? new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}
                    : new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        if (a.equals("wake") || a.equals("enroll")) {
            if (!ModelStore.ready(this)) {
                askDownload();
                return;
            }
            svc(a.equals("wake") ? "wake_on" : "enroll_on", null);
        } else {
            svc("talk", a.startsWith("talk:") ? a.substring(5) : null);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        String a = pending;
        pending = null;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            if (a != null) act(a);
        } else {
            toast("마이크를 허용해야 말로 쓸 수 있어요");
        }
    }

    private void askDownload() {
        if (ModelStore.busy) return;
        new AlertDialog.Builder(this)
                .setTitle("음성 파일 받기")
                .setMessage("호출어를 폰 안에서 듣기 위한 파일(약 80MB)을 한 번 받아요. 와이파이에서 받는 걸 권해요. "
                        + "받은 뒤에는 인터넷 없이 호출어를 들어요.")
                .setPositiveButton("받기", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        ModelStore.start(MainActivity.this);
                        h.removeCallbacks(poll);
                        h.postDelayed(poll, 500);
                        refresh();
                    }
                })
                .setNegativeButton("나중에", null).show();
    }

    private void overlaySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            toast("설정 > 앱 > 자전거 모드 > 다른 앱 위에 표시를 켜 주세요");
        }
    }

    // ---------- 듣는 상태 보여 주기 ----------

    @Override
    public void state() {
        refresh();
    }

    @Override
    public void heard(String text) {
        if (!heard.contains(text)) heard.add(0, text);
        while (heard.size() > 6) heard.remove(heard.size() - 1);
        if (inSettings) fillHeard();
    }

    private void refresh() {
        if (inSettings || wakeCard == null) return;
        boolean on = Store.wakeOn(this);
        boolean listening = ListenService.sListening;
        wakeCard.setBackground(U.box(this, listening ? U.LISTEN : U.CARD, 28));
        wakeTitle.setText(listening ? "듣고 있어요" : "“" + Store.wake(this) + "”");
        wakeTitle.setTextColor(listening ? U.ACC : U.INK);
        String sub;
        if (listening) sub = ListenService.sHeard.isEmpty() ? "말이 끝나면 바로 실행해요" : ListenService.sHeard;
        else if (!ListenService.sMsg.isEmpty()) sub = ListenService.sMsg;
        else if (ModelStore.busy) sub = "음성 파일 받는 중… " + (ModelStore.pct >= 0 ? ModelStore.pct + "%" : "");
        else if (on && ListenService.me != null) sub = Store.variants(this).isEmpty()
                ? "부르면 들어요. 잘 안 되면 설정의 ‘호출어 익히기’를 꼭 해 주세요."
                : "부르면 바로 들어요 · 호출어는 인터넷 없이";
        else if (!ModelStore.ready(this)) sub = "호출어를 쓰려면 ‘호출어 켜기’를 눌러 음성 파일을 받아요";
        else sub = "호출어가 꺼져 있어요. ‘말하기’는 언제든 돼요.";
        wakeSub.setText(sub);
        wakeBtn.setText(on && ListenService.me != null ? "호출어 끄기" : "호출어 켜기");
        notice.setVisibility(Settings.canDrawOverlays(this) ? View.GONE : View.VISIBLE);
    }

    // ---------- 설정 ----------

    private void settings() {
        inSettings = true;
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(U.BG);
        LinearLayout page = U.col(this);
        int p = U.dp(this, 18);
        page.setPadding(p, U.dp(this, 12), p, U.dp(this, 40));
        sc.addView(page);

        TextView back = U.text(this, "‹ 돌아가기", 17, U.ACC, true);
        back.setPadding(0, U.dp(this, 12), U.dp(this, 20), U.dp(this, 12));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBackPressed();
            }
        });
        page.addView(back);

        page.addView(label("부르는 말"));
        final EditText name = new EditText(this);
        name.setText(Store.wake(this));
        name.setSingleLine(true);
        name.setTextColor(U.INK);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        name.setBackground(U.box(this, U.CARD, 14));
        name.setPadding(U.dp(this, 16), U.dp(this, 14), U.dp(this, 16), U.dp(this, 14));
        page.addView(name, U.fill(this, 0));
        page.addView(small("세 글자가 넘는, 평소에 잘 안 쓰는 말이 좋아요. 짧으면 영상 소리에도 반응할 수 있어요."));
        page.addView(row("저장", new Runnable() {
            @Override
            public void run() {
                String w = name.getText().toString().trim();
                if (Cmd.norm(w).length() < 2) {
                    toast("두 글자 이상으로 적어 주세요");
                    return;
                }
                Store.setWake(MainActivity.this, w);
                if (Store.wakeOn(MainActivity.this) && ListenService.me != null) svc("wake_on", null);
                toast("이제 “" + w + "”라고 부르세요");
                settings();
            }
        }), U.fill(this, 10));

        page.addView(label("호출어 익히기"));
        page.addView(small("폰이 내 목소리를 다르게 받아 적을 수 있어요. ‘익히기 시작’을 누르고 호출어를 서너 번 말한 뒤, "
                + "아래에 뜨는 말 중 맞게 들린 것의 ‘등록’을 누르세요. 그 말이 들려도 호출어로 알아들어요."));
        final boolean en = ListenService.sEnroll;
        page.addView(row(en ? "익히기 끝내기" : "익히기 시작", new Runnable() {
            @Override
            public void run() {
                if (ListenService.sEnroll) {
                    svc("enroll_off", null);
                    heard.clear();
                } else act("enroll");
                h.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (inSettings) settings();
                    }
                }, 400);
            }
        }), U.fill(this, 10));
        heardList = U.col(this);
        page.addView(heardList, U.fill(this, 6));
        fillHeard();
        for (final String v : new TreeSet<>(Store.variants(this))) {
            page.addView(pair("등록됨: " + v, "지우기", new Runnable() {
                @Override
                public void run() {
                    Set<String> s = Store.variants(MainActivity.this);
                    s.remove(v);
                    Store.setVariants(MainActivity.this, s);
                    if (Store.wakeOn(MainActivity.this) && ListenService.me != null && !ListenService.sEnroll) svc("wake_on", null);
                    settings();
                }
            }), U.fill(this, 8));
        }

        page.addView(label("길 안내에 쓸 지도"));
        final boolean kakao = "kakao".equals(Store.map(this));
        page.addView(pair("지금: " + (kakao ? "카카오맵" : "네이버 지도"), kakao ? "네이버 지도로" : "카카오맵으로", new Runnable() {
            @Override
            public void run() {
                Store.setMap(MainActivity.this, kakao ? "naver" : "kakao");
                settings();
            }
        }));

        page.addView(label("허용"));
        final boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        page.addView(pair("마이크: " + (mic ? "허용됨" : "꺼져 있음"), mic ? "" : "허용", new Runnable() {
            @Override
            public void run() {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            }
        }));
        boolean ov = Settings.canDrawOverlays(this);
        page.addView(pair("다른 앱 위에 표시: " + (ov ? "켜짐" : "꺼져 있음"), ov ? "" : "켜기", new Runnable() {
            @Override
            public void run() {
                overlaySettings();
            }
        }), U.fill(this, 8));
        boolean md = ModelStore.ready(this);
        page.addView(pair("음성 파일: " + (md ? "받음" : ModelStore.busy ? "받는 중" : "없음"), md || ModelStore.busy ? "" : "받기", new Runnable() {
            @Override
            public void run() {
                askDownload();
            }
        }), U.fill(this, 8));

        page.addView(label("앱"));
        page.addView(pair("버전 " + Updater.currentName(this), "새 버전 확인", new Runnable() {
            @Override
            public void run() {
                if (!getPackageManager().canRequestPackageInstalls()) {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {
                    }
                    toast("‘이 앱의 설치 허용’을 켜고 다시 눌러 주세요");
                    return;
                }
                toast("확인하고 있어요…");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        Updater.checkNow(MainActivity.this, true);
                    }
                }).start();
            }
        }));
        page.addView(small("호출어는 폰 안에서만 듣고 어디로도 보내지 않아요. 명령 한 마디는 폰의 음성 인식(Google)이 받아 적어요."));
        setContentView(sc);
    }

    private void fillHeard() {
        if (heardList == null) return;
        heardList.removeAllViews();
        if (ListenService.sEnroll && heard.isEmpty()) heardList.addView(small("듣고 있어요. 호출어를 말해 보세요."));
        for (final String t : heard) {
            heardList.addView(pair("들린 말: " + t, "등록", new Runnable() {
                @Override
                public void run() {
                    if (Cmd.norm(t).length() < 2) {
                        toast("너무 짧아서 등록할 수 없어요");
                        return;
                    }
                    Set<String> s = Store.variants(MainActivity.this);
                    s.add(t);
                    Store.setVariants(MainActivity.this, s);
                    heard.remove(t);
                    toast("등록했어요");
                    settings();
                }
            }), U.fill(this, 8));
        }
    }

    private TextView small(String s) {
        TextView t = U.text(this, s, 14, U.SUB, false);
        t.setPadding(U.dp(this, 4), U.dp(this, 8), U.dp(this, 4), 0);
        return t;
    }

    private View row(String s, final Runnable r) {
        TextView b = U.button(this, s, U.CARD2, U.INK, 16, 52);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                r.run();
            }
        });
        return b;
    }

    /** 왼쪽에 글, 오른쪽에 버튼 하나. 버튼 이름이 비면 글만 보여요. */
    private View pair(String text, String btn, final Runnable r) {
        LinearLayout l = U.row(this);
        l.setBackground(U.box(this, U.CARD, 16));
        l.setPadding(U.dp(this, 16), U.dp(this, 6), U.dp(this, 8), U.dp(this, 6));
        l.setMinimumHeight(U.dp(this, 56));
        l.addView(U.text(this, text, 16, U.INK, false), U.weight(this, 1, 0));
        if (!btn.isEmpty()) {
            TextView b = U.button(this, btn, U.CARD2, U.ACC, 15, 44);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    r.run();
                }
            });
            l.addView(b);
        }
        return l;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
