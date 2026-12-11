package kr.gongdori.callmemo;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 앱을 열면 보이는 화면: 준비 상태, 설정, 메모 목록 */
public class MainActivity extends Activity {
    private static final int REQ_PERM = 21;

    private SharedPreferences pref;
    private LinearLayout setupBox;
    private LinearLayout listBox;
    private TextView countView;
    private EditText searchIn;

    private TextView statusPill, todayView, totalView;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        pref = getSharedPreferences(CallReceiver.PREF, MODE_PRIVATE);
        onCal = "cal".equals(getIntent().getStringExtra("tab"));
        getWindow().setStatusBarColor(U.BLUE);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(U.SOFT);
        sv.setFitsSystemWindows(true);
        LinearLayout page = U.col(this);
        sv.addView(page, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // 위쪽 파란 머리 부분
        LinearLayout hero = U.col(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{U.BLUE, U.INDIGO});
        float r = U.dp(this, 28);
        g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        hero.setBackground(g);
        hero.setPadding(U.dp(this, 22), U.dp(this, 22), U.dp(this, 22), U.dp(this, 26));

        LinearLayout top = U.row(this);
        top.addView(U.text(this, "통화메모", 28, Color.WHITE, true), U.weight(this, 0));
        statusPill = U.pill(this, "", 0x33FFFFFF, Color.WHITE);
        statusPill.setTextSize(13);
        top.addView(statusPill);
        final TextView gear = U.pill(this, "⚙ 설정", 0x33FFFFFF, Color.WHITE);
        gear.setTextSize(13);
        gear.setPadding(U.dp(this, 12), U.dp(this, 6), U.dp(this, 12), U.dp(this, 6));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gl.leftMargin = U.dp(this, 8);
        top.addView(gear, gl);
        hero.addView(top);
        hero.addView(U.text(this, "통화가 끝나면 메모 창이 뜨고,\n전화가 오면 지난 메모를 보여줘요.", 14, 0xE6FFFFFF, false),
                U.fill(this, 6));

        LinearLayout stats = U.row(this);
        todayView = U.text(this, "0", 24, Color.WHITE, true);
        totalView = U.text(this, "0", 24, Color.WHITE, true);
        todayBox = statBox("오늘 메모  ›", todayView);
        totalBox = statBox("전체 메모  ›", totalView);
        stats.addView(todayBox, U.weight(this, 0));
        stats.addView(totalBox, U.weight(this, 10));
        todayBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                todayOnly = true;
                loadList();
            }
        });
        totalBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                todayOnly = false;
                loadList();
            }
        });
        hero.addView(stats, U.fill(this, 18));
        page.addView(hero);

        LinearLayout root = U.col(this);
        int pad = U.dp(this, 16);
        root.setPadding(pad, 0, pad, U.dp(this, 48));
        root.setClipToPadding(false);
        root.setClipChildren(false);
        page.addView(root);

        setupBox = U.card(this);
        root.addView(setupBox, U.fill(this, 16));

        // 설정은 평소에 접어 두고, 위의 "⚙ 설정"을 누르면 펼쳐요.
        settingsBox = U.col(this);
        settingsBox.setClipChildren(false);
        settingsBox.setClipToPadding(false);
        settingsBox.setVisibility(View.GONE);
        root.addView(settingsBox);
        gear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean open = settingsBox.getVisibility() != View.VISIBLE;
                settingsBox.setVisibility(open ? View.VISIBLE : View.GONE);
                gear.setText(open ? "✕ 설정 닫기" : "⚙ 설정");
            }
        });

        LinearLayout opt = U.card(this);
        opt.addView(U.text(this, "설정", 13, U.BLUE, true));
        opt.addView(toggle("통화 뒤 메모 창", "통화가 끝나면 바로 떠요", "enabled", true), U.fill(this, 10));
        opt.addView(divider(), U.fill(this, 10));
        opt.addView(toggle("전화 올 때 지난 메모", "메모가 있는 번호만 카드로 보여줘요", "popup", true), U.fill(this, 10));
        opt.addView(divider(), U.fill(this, 10));
        opt.addView(toggle("못 받은 전화도 메모", "부재중 전화에도 창을 띄워요", "missed", false), U.fill(this, 10));
        opt.addView(divider(), U.fill(this, 10));
        opt.addView(toggle("아침 알림 (8시 30분)", "오늘 연락할 사람과 어제 통화를 알려줘요", "morning", true), U.fill(this, 10));
        TextView test = U.text(this, "메모 창 시험해 보기  ›", 15, U.BLUE, true);
        test.setGravity(android.view.Gravity.CENTER);
        test.setBackground(U.box(this, U.BLUE_SOFT, 0, 14));
        test.setPadding(0, U.dp(this, 13), 0, U.dp(this, 13));
        opt.addView(test, U.fill(this, 16));
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = CallReceiver.memoIntent(MainActivity.this, "010-0000-0000", "시험", System.currentTimeMillis());
                i.putExtra("test", true);
                startActivity(i);
            }
        });
        settingsBox.addView(opt, U.fill(this, 14));

        LinearLayout ai = U.card(this);
        ai.addView(U.text(this, "AI 정리", 13, U.BLUE, true));
        ai.addView(U.text(this, "통화 녹음을 구글 AI가 듣고, 누가 무슨 일로 전화했는지 적고 분류해 줘요. 키는 구글 AI를 쓰기 위한 비밀번호예요.",
                13, U.SUB, false), U.fill(this, 6));
        final EditText keyIn = U.input(this, "Gemini API 키 붙여넣기", false);
        keyIn.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyIn.setText(Ai.key(this));
        ai.addView(keyIn, U.fill(this, 10));
        TextView keyHelp = U.text(this, "키 받으러 가기 (무료)  ›", 14, U.BLUE, true);
        keyHelp.setPadding(0, U.dp(this, 10), 0, U.dp(this, 2));
        ai.addView(keyHelp);
        keyHelp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")));
                } catch (Exception ignored) {
                }
            }
        });
        final TextView keySave = U.button(this, "키 저장", false);
        ai.addView(keySave, U.fill(this, 8));
        keySave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String k = keyIn.getText().toString().trim();
                pref.edit().putString("ai_key", k).remove("ai_model").remove("ai_fast").apply();
                keyIn.clearFocus();
                Toast.makeText(MainActivity.this, k.isEmpty() ? "키를 지웠어요. 이제 AI로 보내지 않아요." : "키를 저장했어요",
                        Toast.LENGTH_SHORT).show();
            }
        });
        ai.addView(divider(), U.fill(this, 12));
        ai.addView(toggle("통화 끝나면 자동 정리", "꺼두면 ‘AI로 정리하기’를 누를 때만 해요", "ai_auto", true),
                U.fill(this, 10));
        settingsBox.addView(ai, U.fill(this, 14));

        LinearLayout wc = U.card(this);
        wc.addView(U.text(this, "부동산 단어 사전", 13, U.BLUE, true));
        wc.addView(U.text(this, "매매·전세·보증금 같은 단어와 우리 동네 단지 이름이 이미 들어 있어요. 자주 다루는 단지나 지명을 쉼표로 더 넣으면 분류가 정확해져요.",
                13, U.SUB, false), U.fill(this, 6));
        final EditText wordsIn = U.input(this, "예: 수색13구역, 증산자이, 한숲", true);
        wordsIn.setMinLines(2);
        wordsIn.setText(pref.getString("words", ""));
        wc.addView(wordsIn, U.fill(this, 10));
        TextView wordsSave = U.button(this, "단어 저장", false);
        wc.addView(wordsSave, U.fill(this, 8));
        wordsSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pref.edit().putString("words", wordsIn.getText().toString().trim()).apply();
                wordsIn.clearFocus();
                loadList();
                Toast.makeText(MainActivity.this, "단어를 저장했어요", Toast.LENGTH_SHORT).show();
            }
        });
        settingsBox.addView(wc, U.fill(this, 14));

        LinearLayout head = U.row(this);
        countView = U.text(this, "메모", 20, U.INK, true);
        head.addView(countView, U.weight(this, 0));
        TextView export = U.pill(this, "전체 내보내기", U.BLUE_SOFT, U.BLUE);
        export.setTextSize(13);
        export.setPadding(U.dp(this, 14), U.dp(this, 8), U.dp(this, 14), U.dp(this, 8));
        head.addView(export);
        export.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Db db = new Db(MainActivity.this);
                int n = db.count();
                String csv = db.csv(filter);
                db.close();
                if (n == 0) {
                    Toast.makeText(MainActivity.this, "아직 메모가 없어요", Toast.LENGTH_SHORT).show();
                } else {
                    U.share(MainActivity.this, csv);
                }
            }
        });
        // 화면 고르기: 통화 메모 / 일정
        LinearLayout tabs = U.row(this);
        tabs.setBackground(U.box(this, 0xFFE5E9F2, 0, 99));
        tabs.setPadding(U.dp(this, 4), U.dp(this, 4), U.dp(this, 4), U.dp(this, 4));
        tabMemo = U.text(this, "📞 통화 메모", 15, U.INK, true);
        tabCal = U.text(this, "📅 일정", 15, U.INK, true);
        for (TextView t : new TextView[]{tabMemo, tabCal}) {
            t.setGravity(android.view.Gravity.CENTER);
            t.setPadding(0, U.dp(this, 10), 0, U.dp(this, 10));
            tabs.addView(t, U.weight(this, 0));
        }
        root.addView(tabs, U.fill(this, 16));
        memoPane = U.col(this);
        memoPane.setClipChildren(false);
        memoPane.setClipToPadding(false);
        root.addView(memoPane);
        calPane = new CalendarPane(this);
        calPane.view().setVisibility(View.GONE);
        root.addView(calPane.view());
        tabMemo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTab(false);
            }
        });
        tabCal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTab(true);
            }
        });

        aiStatus = U.text(this, "", 14, U.BLUE, true);
        aiStatus.setBackground(U.box(this, U.BLUE_SOFT, 0, 14));
        aiStatus.setPadding(U.dp(this, 14), U.dp(this, 12), U.dp(this, 14), U.dp(this, 12));
        aiStatus.setVisibility(View.GONE);
        memoPane.addView(aiStatus, U.fill(this, 16));
        memoPane.addView(head, U.fill(this, 18));

        LinearLayout filters = U.row(this);
        final String[] cats = {"", "집 찾는 손님", "집 내놓는 분", "기타"};
        final String[] catNames = {"전체", "집 찾는 손님", "집 내놓는 분", "기타"};
        for (int i = 0; i < cats.length; i++) {
            final int idx = i;
            TextView f = U.pill(this, catNames[i], Color.WHITE, U.INK);
            f.setTextSize(13);
            f.setPadding(U.dp(this, 13), U.dp(this, 9), U.dp(this, 13), U.dp(this, 9));
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            fl.rightMargin = U.dp(this, 6);
            filters.addView(f, fl);
            filterViews.add(f);
            f.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    filter = cats[idx];
                    loadList();
                }
            });
        }
        android.widget.HorizontalScrollView fs = new android.widget.HorizontalScrollView(this);
        fs.setHorizontalScrollBarEnabled(false);
        fs.addView(filters);
        memoPane.addView(fs, U.fill(this, 12));

        searchIn = U.input(this, "🔍  이름, 번호, 내용으로 찾기", false);
        searchIn.setBackground(U.box(this, Color.WHITE, U.LINE, 99));
        searchIn.setPadding(U.dp(this, 18), U.dp(this, 12), U.dp(this, 18), U.dp(this, 12));
        memoPane.addView(searchIn, U.fill(this, 10));
        searchIn.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                loadList();
            }
        });

        listBox = U.col(this);
        listBox.setClipChildren(false);
        listBox.setClipToPadding(false);
        memoPane.addView(listBox, U.fill(this, 4));

        LinearLayout up = U.card(this);
        LinearLayout upRow = U.row(this);
        LinearLayout upTexts = U.col(this);
        upTexts.addView(U.text(this, "버전 " + Updater.currentName(this), 15, U.INK, true));
        updateHint = U.text(this, "새 버전이 나오면 스스로 업데이트해요", 13, U.SUB, false);
        upTexts.addView(updateHint);
        upRow.addView(upTexts, U.weight(this, 0));
        TextView upBtn = U.pill(this, "지금 확인", U.BLUE_SOFT, U.BLUE);
        upBtn.setTextSize(13);
        upBtn.setPadding(U.dp(this, 14), U.dp(this, 8), U.dp(this, 14), U.dp(this, 8));
        upRow.addView(upBtn);
        up.addView(upRow);
        settingsBox.addView(up, U.fill(this, 14));
        View.OnClickListener upClick = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!getPackageManager().canRequestPackageInstalls()) {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        openAppInfo();
                    }
                    return;
                }
                checkUpdate(true);
            }
        };
        upBtn.setOnClickListener(upClick);
        up.setOnClickListener(upClick);

        setContentView(sv);
    }

    private TextView updateHint, tabMemo, tabCal;
    private LinearLayout memoPane;
    private CalendarPane calPane;
    private boolean onCal;

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // 아침 알림을 누르고 들어오면 일정 화면을 보여줘요.
        if ("cal".equals(intent.getStringExtra("tab"))) onCal = true;
    }

    private void showTab(boolean cal) {
        onCal = cal;
        memoPane.setVisibility(cal ? View.GONE : View.VISIBLE);
        calPane.view().setVisibility(cal ? View.VISIBLE : View.GONE);
        tabMemo.setBackground(cal ? null : U.box(this, Color.WHITE, 0, 99));
        tabCal.setBackground(cal ? U.box(this, Color.WHITE, 0, 99) : null);
        tabMemo.setTextColor(cal ? U.SUB : U.BLUE);
        tabCal.setTextColor(cal ? U.BLUE : U.SUB);
        if (cal) calPane.refresh();
    }
    private String filter = "";
    private boolean todayOnly;
    private View todayBox, totalBox;
    private LinearLayout settingsBox;
    private final List<TextView> filterViews = new ArrayList<>();

    private void checkUpdate(final boolean talk) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                Updater.checkNow(MainActivity.this, talk);
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildSetup();
        loadList();
        showTab(onCal);
        Updater.schedule(this);
        Reminder.schedule(this);
        catchUp();
        boolean can = getPackageManager().canRequestPackageInstalls();
        updateHint.setText(can ? "새 버전이 나오면 스스로 업데이트해요" : "눌러서 ‘이 앱의 설치 허용’을 켜 주세요 (한 번만)");
        updateHint.setTextColor(can ? U.SUB : U.RED);
        long last = pref.getLong("up_checked", 0);
        if (can && System.currentTimeMillis() - last > 30L * 60 * 1000) {
            pref.edit().putLong("up_checked", System.currentTimeMillis()).apply();
            checkUpdate(false);
        }
    }

    private View statBox(String label, TextView value) {
        LinearLayout b = U.col(this);
        b.setBackground(U.box(this, 0x26FFFFFF, 0, 16));
        b.setPadding(U.dp(this, 16), U.dp(this, 12), U.dp(this, 16), U.dp(this, 12));
        b.addView(U.text(this, label, 12, 0xD9FFFFFF, false));
        b.addView(value);
        return b;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(U.LINE);
        v.setMinimumHeight(U.dp(this, 1));
        return v;
    }

    private View toggle(String label, String desc, final String key, boolean def) {
        LinearLayout r = U.row(this);
        LinearLayout texts = U.col(this);
        texts.addView(U.text(this, label, 16, U.INK, true));
        texts.addView(U.text(this, desc, 13, U.SUB, false));
        r.addView(texts, U.weight(this, 0));
        final Switch s = new Switch(this);
        U.tint(s);
        s.setChecked(pref.getBoolean(key, def));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean on) {
                pref.edit().putBoolean(key, on).apply();
                paintStatus();
            }
        });
        r.addView(s);
        r.setMinimumHeight(U.dp(this, 48));
        r.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                s.toggle();
            }
        });
        return r;
    }

    private boolean ready() {
        return has(Manifest.permission.READ_PHONE_STATE) && has(Manifest.permission.READ_CALL_LOG)
                && (Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS))
                && Settings.canDrawOverlays(this);
    }

    private void paintStatus() {
        if (!ready()) statusPill.setText("● 허용 필요");
        else if (!pref.getBoolean("enabled", true)) statusPill.setText("● 꺼져 있음");
        else statusPill.setText("● 작동 중");
    }

    private boolean has(String perm) {
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    /** 준비 상태 3가지를 보여주고, 안 된 것은 누르면 허용 화면으로 가요. */
    private void buildSetup() {
        setupBox.removeAllViews();
        boolean phone = has(Manifest.permission.READ_PHONE_STATE) && has(Manifest.permission.READ_CALL_LOG);
        boolean noti = Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS);
        boolean overlay = Settings.canDrawOverlays(this);
        boolean audio = Recordings.allowed(this);
        boolean all = phone && noti && overlay && audio;
        paintStatus();
        setupBox.setVisibility(all ? View.GONE : View.VISIBLE);
        if (all) return;

        setupBox.addView(U.text(this, all ? "준비 끝 ✓" : "허용이 필요한 게 있어요", 17, all ? U.GREEN : U.INK, true));

        setupBox.addView(step("1. 전화와 통화 기록", "통화가 끝난 걸 알고, 번호를 읽어요.", phone, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.READ_CALL_LOG}, REQ_PERM);
            }
        }), U.fill(this, 10));

        setupBox.addView(step("2. 알림", "메모 창을 못 띄울 때 알림으로 알려줘요.", noti, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_PERM);
                }
            }
        }), U.fill(this, 8));

        setupBox.addView(step("3. 다른 앱 위에 표시", "통화가 끝나자마자 창을 바로 띄우는 데 필요해요.", overlay,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            openAppInfo();
                        }
                    }
                }), U.fill(this, 8));

        setupBox.addView(step("4. 통화 녹음 파일", "메모에 ‘녹음 듣기’를 붙여요. (음악·오디오 권한)", audio,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestPermissions(new String[]{Recordings.permission()}, REQ_PERM);
                    }
                }), U.fill(this, 8));

        if (!all) {
            TextView help = U.text(this,
                    "허용 버튼이 회색이라 안 눌리면: 아래 ‘앱 정보 열기’ → 오른쪽 위 ⋮ → ‘제한된 설정 허용’을 누른 뒤 다시 해 주세요.",
                    13, U.SUB, false);
            setupBox.addView(help, U.fill(this, 10));
            TextView info = U.button(this, "앱 정보 열기", false);
            setupBox.addView(info, U.fill(this, 8));
            info.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openAppInfo();
                }
            });
        }
    }

    private void openAppInfo() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) {
        }
    }

    private View step(String title, String why, boolean ok, View.OnClickListener onFix) {
        LinearLayout r = U.row(this);
        LinearLayout texts = U.col(this);
        texts.addView(U.text(this, title, 15, U.INK, true));
        texts.addView(U.text(this, why, 13, U.SUB, false));
        r.addView(texts, U.weight(this, 0));
        if (ok) {
            TextView done = U.text(this, "허용됨 ✓", 14, U.GREEN, true);
            done.setPadding(U.dp(this, 10), 0, 0, 0);
            r.addView(done);
        } else {
            TextView fix = U.button(this, "허용하기", true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = U.dp(this, 10);
            r.addView(fix, lp);
            fix.setOnClickListener(onFix);
        }
        return r;
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        if (req == CalendarPane.REQ_CAL) {
            calPane.refresh();
            return;
        }
        buildSetup();
        boolean denied = false;
        for (int r : results) if (r != PackageManager.PERMISSION_GRANTED) denied = true;
        if (denied) {
            Toast.makeText(this, "허용되지 않았어요. ‘앱 정보 열기’ → 권한에서 직접 켤 수 있어요.", Toast.LENGTH_LONG).show();
        }
    }

    private void loadList() {
        if (onCal && calPane != null) calPane.refresh();
        Db db = new Db(this);
        int total = db.count();
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
        cal.set(java.util.Calendar.MINUTE, 0);
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        long midnight = cal.getTimeInMillis();
        int today = db.countSince(midnight);
        List<Db.Memo> list = db.search(searchIn.getText().toString(), filter, 300);
        db.close();
        if (todayOnly) {
            List<Db.Memo> only = new ArrayList<>();
            for (Db.Memo x : list) if (x.ts >= midnight) only.add(x);
            list = only;
        }
        todayBox.setBackground(U.box(this, todayOnly ? 0x59FFFFFF : 0x26FFFFFF, 0, 16));
        totalBox.setBackground(U.box(this, todayOnly ? 0x26FFFFFF : 0x59FFFFFF, 0, 16));
        String[] fc = {"", "집 찾는 손님", "집 내놓는 분", "기타"};
        for (int i = 0; i < filterViews.size(); i++) {
            boolean on = fc[i].equals(filter);
            filterViews.get(i).setBackground(U.box(this, on ? U.BLUE : Color.WHITE, on ? 0 : U.LINE, 99));
            filterViews.get(i).setTextColor(on ? Color.WHITE : U.INK);
        }
        todayView.setText(today + "건");
        totalView.setText(total + "건");
        countView.setText(todayOnly ? "오늘 메모" : "전체 메모");
        listBox.removeAllViews();
        if (list.isEmpty()) {
            LinearLayout e = U.col(this);
            e.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            e.setPadding(0, U.dp(this, 36), 0, U.dp(this, 20));
            TextView icon = U.text(this, total == 0 ? "📞" : "🔍", 40, U.INK, false);
            icon.setGravity(android.view.Gravity.CENTER);
            e.addView(icon);
            TextView t1 = U.text(this, total == 0 ? "아직 메모가 없어요" : "여기에 해당하는 메모가 없어요", 16, U.INK, true);
            t1.setGravity(android.view.Gravity.CENTER);
            e.addView(t1, U.fill(this, 10));
            if (total == 0) {
                TextView t2 = U.text(this, "통화가 끝나면 메모 창이 저절로 떠요.", 14, U.SUB, false);
                t2.setGravity(android.view.Gravity.CENTER);
                e.addView(t2, U.fill(this, 4));
            }
            listBox.addView(e);
            return;
        }
        for (final Db.Memo m : list) {
            LinearLayout c = U.card(this);
            c.setPadding(U.dp(this, 16), U.dp(this, 14), U.dp(this, 16), U.dp(this, 14));

            LinearLayout top = U.row(this);
            TextView av = U.avatar(this, m.name, 42);
            top.addView(av);
            if (m.name.isEmpty()) {
                // 물음표를 누르면 누군지 바로 적을 수 있어요.
                av.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        edit(m, null);
                    }
                });
            }
            LinearLayout names = U.col(this);
            names.addView(U.text(this, m.name.isEmpty() ? (m.number.isEmpty() ? "번호 없음" : m.number) : m.name,
                    16, U.INK, true));
            if (m.name.isEmpty()) names.addView(U.text(this, "✏ 눌러서 누군지 적기", 13, U.BLUE, true));
            if (!m.name.isEmpty() && !m.number.isEmpty()) names.addView(U.text(this, m.number, 13, U.SUB, false));
            top.addView(names, U.weight(this, 12));
            if (m.head.isEmpty()) {
                top.addView(U.text(this, m.shortWhen(), 12, U.SUB, false));
            } else {
                // 이름 오른쪽 빈 자리에 큰 글자 제목을 보여줘요.
                LinearLayout right = U.col(this);
                right.setGravity(android.view.Gravity.END);
                TextView when = U.text(this, m.shortWhen(), 12, U.SUB, false);
                when.setGravity(android.view.Gravity.END);
                right.addView(when);
                TextView big = U.text(this, m.head, 18, m.isCustomer() ? U.BLUE : U.INK, true);
                big.setGravity(android.view.Gravity.END);
                big.setMaxLines(2);
                big.setEllipsize(android.text.TextUtils.TruncateAt.END);
                right.addView(big);
                LinearLayout.LayoutParams rp2 = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f);
                rp2.leftMargin = U.dp(this, 8);
                top.addView(right, rp2);
            }
            c.addView(top);

            if (m.rec.isEmpty() && m.ts > System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000) {
                // 저장할 때 못 찾았던 녹음을 나중에 다시 찾아봐요.
                String found = Recordings.find(this, m.ts, m.dur, m.number, m.name);
                if (!found.isEmpty()) {
                    m.rec = found;
                    Db d2 = new Db(this);
                    d2.setRec(m.id, found);
                    d2.close();
                }
            }
            if (!m.deal.isEmpty() || !m.rec.isEmpty() || !m.cat.isEmpty()) {
                LinearLayout chips = U.row(this);
                if (!m.cat.isEmpty()) {
                    LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    cl.rightMargin = U.dp(this, 6);
                    boolean listing = "집 내놓는 분".equals(m.cat);
                    boolean etc = "기타".equals(m.cat);
                    chips.addView(U.pill(this, m.cat, etc ? 0xFFE5E7EB : listing ? 0xFFDCFCE7 : 0xFFEDE9FE,
                            etc ? 0xFF4B5563 : listing ? 0xFF15803D : 0xFF6D28D9), cl);
                }
                if ("기타".equals(m.cat) && Words.score(this, m.talk + " " + m.note).realEstate()) {
                    LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    wl.rightMargin = U.dp(this, 6);
                    chips.addView(U.pill(this, "🏠 부동산 단어 많음", 0xFFFEF3C7, 0xFFB45309), wl);
                }
                if (!m.rec.isEmpty()) {
                    LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    rl.rightMargin = U.dp(this, 6);
                    chips.addView(U.pill(this, "🎙 녹음", 0xFFFFEDD5, 0xFFC2410C), rl);
                }
                for (String d : m.deal.isEmpty() ? new String[0] : m.deal.trim().split("[,\\s]+")) {
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.rightMargin = U.dp(this, 6);
                    chips.addView(U.pill(this, d, U.BLUE_SOFT, U.BLUE), lp);
                }
                c.addView(chips, U.fill(this, 10));
            }
            StringBuilder line = new StringBuilder();
            if (!m.want.isEmpty()) line.append(m.want);
            if (!m.budget.isEmpty()) line.append(line.length() > 0 ? "  ·  " : "").append(m.budget);
            if (!m.size.isEmpty()) line.append(line.length() > 0 ? "  ·  " : "").append(m.size);
            if (!m.movein.isEmpty()) line.append(line.length() > 0 ? "  ·  " : "").append(m.movein);
            if (line.length() > 0) c.addView(U.text(this, line.toString(), 15, U.INK, false), U.fill(this, 8));
            if (!m.note.isEmpty()) {
                TextView note = U.text(this, m.note, 14, U.SUB, false);
                note.setMaxLines(3);
                note.setEllipsize(android.text.TextUtils.TruncateAt.END);
                c.addView(note, U.fill(this, 4));
            }
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    detail(m);
                }
            });
            listBox.addView(c, U.fill(this, 10));
        }
    }

    void detail(final Db.Memo m) {
        LinearLayout box = U.col(this);
        int p = U.dp(this, 22);
        box.setPadding(p, p, p, U.dp(this, 16));
        box.addView(U.text(this, m.who(), 19, U.INK, true));
        if (!m.head.isEmpty()) box.addView(U.text(this, m.head, 22, U.BLUE, true), U.fill(this, 6));
        TextView body = U.text(this, m.shareText(), 15, U.INK, false);
        body.setTextIsSelectable(true);
        box.addView(body, U.fill(this, 10));

        if (m.note.isEmpty()) {
            String hint = m.rec.isEmpty() ? "적어 둔 내용이 없어요."
                    : "아직 정리된 내용이 없어요. 아래 ‘AI로 정리하기’를 누르면 통화 내용이 여기에 적혀요.";
            box.addView(U.text(this, hint, 14, U.SUB, false), U.fill(this, 8));
        }

        final Words.Result wr = Words.score(this, m.talk + " " + m.note + " " + m.want);
        if (wr.score > 0) {
            String line = "부동산 단어 점수 " + wr.score + "점 · " + wr.hits.size() + "가지 (" + wr.top(8) + ")";
            if (wr.realEstate() && "기타".equals(m.cat)) {
                line += "\n⚠ 부동산 단어가 많이 나왔어요. 손님 통화가 아닌지 확인해 보세요."
                        + (wr.side().isEmpty() ? "" : " 단어로 보면 ‘" + wr.side() + "’ 쪽이에요.");
            }
            TextView stat = U.text(this, line, 13, U.SUB, false);
            stat.setBackground(U.box(this, U.SOFT, 0, 12));
            stat.setPadding(U.dp(this, 12), U.dp(this, 9), U.dp(this, 12), U.dp(this, 9));
            box.addView(stat, U.fill(this, 12));
        }
        if (!m.talk.isEmpty()) {
            box.addView(U.text(this, "대화 내용", 13, U.BLUE, true), U.fill(this, 16));
            for (String line : m.talk.split("\n")) {
                boolean me = line.startsWith("(나)");
                String text = line.replaceFirst("^\\((나|상대방)\\)\\s*", "");
                LinearLayout bubble = U.col(this);
                bubble.setBackground(U.box(this, me ? U.BLUE : 0xFFEEF0F4, 0, 16));
                bubble.setPadding(U.dp(this, 12), U.dp(this, 8), U.dp(this, 12), U.dp(this, 9));
                bubble.addView(U.text(this, me ? "나" : "상대방", 11, me ? 0xCCFFFFFF : U.SUB, true));
                TextView tv = U.text(this, text, 15, me ? Color.WHITE : U.INK, false);
                tv.setTextIsSelectable(true);
                bubble.addView(tv);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                bp.topMargin = U.dp(this, 6);
                bp.gravity = me ? android.view.Gravity.END : android.view.Gravity.START;
                if (me) bp.leftMargin = U.dp(this, 36);
                else bp.rightMargin = U.dp(this, 36);
                box.addView(bubble, bp);
            }
        } else if (!m.rec.isEmpty() && !m.cat.isEmpty()) {
            box.addView(U.text(this, "‘AI로 정리하기’를 다시 누르면 (나)·(상대방) 대화 내용도 볼 수 있어요.",
                    13, U.SUB, false), U.fill(this, 8));
        }

        ScrollView dsv = new ScrollView(this);
        dsv.addView(box);
        final AlertDialog dlg = new AlertDialog.Builder(this).setView(dsv).create();

        if (m.isCustomer()) {
            final boolean listing = "집 내놓는 분".equals(m.cat);
            TextView copy = U.button(this, listing ? "📋 매물장 양식으로 복사" : "📋 문의손님 양식으로 복사", true);
            box.addView(copy, U.fill(this, 16));
            copy.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    android.content.ClipboardManager cm =
                            (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("통화메모", m.formText()));
                        Toast.makeText(MainActivity.this,
                                "복사했어요. 지평 컴퍼니 ‘글로 올리기’에 붙여 넣으세요.", Toast.LENGTH_LONG).show();
                    }
                }
            });
        }
        if (!m.rec.isEmpty()) {
            TextView play = U.button(this, "🎙 녹음 듣기", !m.isCustomer());
            box.addView(play, U.fill(this, m.isCustomer() ? 8 : 16));
            play.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Recordings.play(MainActivity.this, m.rec);
                }
            });
        }
        if (!m.rec.isEmpty()) {
            final TextView aiBtn = U.button(this, "✨ AI로 정리하기", false);
            aiBtn.setTextColor(U.BLUE);
            box.addView(aiBtn, U.fill(this, 8));
            aiBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (Ai.key(MainActivity.this).isEmpty()) {
                        Toast.makeText(MainActivity.this, "‘AI 정리’ 칸에 키를 먼저 넣어 주세요.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    aiBtn.setText("✨ 정리하는 중…");
                    aiBtn.setEnabled(false);
                    summarizeSaved(m, dlg, aiBtn);
                }
            });
        }
        TextView calBtn = U.button(this, m.nextdate.isEmpty() ? "📅 일정에 넣기" : "📅 일정에 넣기 (" + m.nextdate.substring(5).replace('-', '/') + ")", false);
        box.addView(calBtn, U.fill(this, 8));
        calBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long at = System.currentTimeMillis() + 24L * 3600 * 1000;
                try {
                    if (!m.nextdate.isEmpty()) {
                        at = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                                .parse(m.nextdate + " 10:00").getTime();
                    }
                } catch (Exception ignored) {
                }
                String who = m.name.isEmpty() ? m.number : m.name;
                String what = m.nextcall.isEmpty() ? (m.head.isEmpty() ? "다시 연락" : m.head) : m.nextcall;
                CalendarPane.insert(MainActivity.this, who + " · " + what, m.shareText(), at);
            }
        });
        if (!m.nextdate.isEmpty()) {
            TextView done = U.button(this, "✅ 연락했어요 (약속 끝내기)", false);
            done.setTextColor(U.GREEN);
            box.addView(done, U.fill(this, 8));
            done.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    m.nextdate = "";
                    Db db = new Db(MainActivity.this);
                    db.update(m);
                    db.close();
                    try {
                        dlg.dismiss();
                    } catch (Exception ignored) {
                    }
                    loadList();
                    Toast.makeText(MainActivity.this, "약속을 끝냈어요. 알림과 달력에서 빠져요.", Toast.LENGTH_SHORT).show();
                }
            });
        }
        TextView editBtn = U.button(this, "✏ 이름·분류·내용 고치기", false);
        box.addView(editBtn, U.fill(this, 8));
        editBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                edit(m, dlg);
            }
        });
        LinearLayout row = U.row(this);
        if (!m.number.isEmpty()) {
            TextView call = U.button(this, "전화 걸기", false);
            row.addView(call, U.weight(this, 0));
            call.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + m.number)));
                    } catch (Exception ignored) {
                    }
                }
            });
        }
        TextView send = U.button(this, "보내기", false);
        row.addView(send, U.weight(this, m.number.isEmpty() ? 0 : 8));
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                U.share(MainActivity.this, m.shareText());
            }
        });
        TextView del = U.button(this, "지우기", false);
        del.setTextColor(U.RED);
        row.addView(del, U.weight(this, 8));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                confirmDelete(m);
            }
        });
        box.addView(row, U.fill(this, m.rec.isEmpty() ? 16 : 8));

        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(U.box(this, Color.WHITE, 0, 24));
    }

    /** AI가 준 분류와 내용을 메모에 적어요. 직접 적은 내용은 지우지 않아요. */
    private static void applySummary(Db.Memo m, org.json.JSONObject o) {
        String cat = Ai.str(o, "cat");
        if (!cat.equals("집 찾는 손님") && !cat.equals("집 내놓는 분")) cat = "기타";
        m.cat = cat;
        if (m.name.isEmpty()) m.name = Ai.str(o, "name");
        m.talk = Ai.talk(o);
        m.head = Ai.str(o, "head");
        m.nextdate = Ai.date(o);
        if (!m.isCustomer()) m.nextcall = Ai.str(o, "next");
        if (m.isCustomer()) {
            if (m.deal.isEmpty()) m.deal = Ai.str(o, "deal");
            if (m.want.isEmpty()) m.want = Ai.str(o, "place");
            if (m.budget.isEmpty()) m.budget = Ai.str(o, "budget");
            if (m.size.isEmpty()) m.size = Ai.str(o, "size");
            if (m.movein.isEmpty()) m.movein = Ai.str(o, "movein");
            if (m.nextcall.isEmpty()) m.nextcall = Ai.str(o, "next");
        }
        String sum = Ai.str(o, "summary");
        String mark = "[AI 정리]\n";
        String old = m.note;
        int cut = old.indexOf(mark);
        if (cut >= 0) old = old.substring(0, cut).trim();
        if (old.startsWith("[AI 요약]")) old = "";
        m.note = old.isEmpty() ? sum : old + "\n\n" + mark + sum;
    }

    private static volatile boolean catchingUp;
    private TextView aiStatus;

    /** 녹음은 있는데 아직 정리 안 된 메모를 뒤에서 하나씩 정리해요. */
    private void catchUp() {
        if (catchingUp || !Ai.auto(this) || Ai.key(this).isEmpty()) return;
        Db db = new Db(this);
        final List<Db.Memo> todo = new ArrayList<>();
        long since = System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000;
        for (Db.Memo m : db.search("", 200)) {
            // 분류가 안 됐거나, 예전 방식으로 정리돼서 큰 제목이 없는 메모를 다시 정리해요.
            if (!m.rec.isEmpty() && (m.cat.isEmpty() || m.head.isEmpty()) && m.ts > since) todo.add(m);
        }
        db.close();
        if (todo.isEmpty()) return;
        catchingUp = true;
        aiStatus.setText("✨ AI가 통화 " + todo.size() + "건을 정리하고 있어요…");
        aiStatus.setVisibility(View.VISIBLE);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String err = null;
                int n = 0;
                for (Db.Memo m : todo) {
                    final int now = ++n;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            aiStatus.setText("✨ AI가 통화를 정리하고 있어요… (" + now + "/" + todo.size() + ")\n긴 통화는 1분쯤 걸려요. 다른 일을 하셔도 돼요.");
                        }
                    });
                    try {
                        org.json.JSONObject o = Ai.summarize(MainActivity.this, m.rec, m.kind, m.name, m.ts);
                        applySummary(m, o);
                        Db d = new Db(MainActivity.this);
                        d.update(m);
                        d.close();
                    } catch (Exception e) {
                        err = e.getMessage();
                        break;
                    }
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (!isFinishing()) loadList();
                        }
                    });
                }
                final String error = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        catchingUp = false;
                        if (isFinishing()) return;
                        if (error == null) {
                            aiStatus.setVisibility(View.GONE);
                        } else {
                            aiStatus.setText("AI 정리가 안 됐어요: " + error);
                        }
                        loadList();
                    }
                });
            }
        }).start();
    }

    /** 이미 저장한 메모를 AI로 요약해서, 비어 있는 칸을 채우고 메모 아래에 요약을 붙여요. */
    private void summarizeSaved(final Db.Memo m, final AlertDialog dlg, final TextView btn) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                org.json.JSONObject out = null;
                String err = null;
                try {
                    out = Ai.summarize(MainActivity.this, m.rec, m.kind, m.name, m.ts);
                } catch (Exception e) {
                    err = e.getMessage() == null ? "요약하지 못했어요." : e.getMessage();
                }
                final org.json.JSONObject o = out;
                final String error = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        if (o == null) {
                            btn.setText("✨ 다시 정리하기");
                            btn.setEnabled(true);
                            Toast.makeText(MainActivity.this, error, Toast.LENGTH_LONG).show();
                            return;
                        }
                        applySummary(m, o);
                        Db db = new Db(MainActivity.this);
                        db.update(m);
                        db.close();
                        try {
                            dlg.dismiss();
                        } catch (Exception ignored) {
                        }
                        loadList();
                        detail(m);
                    }
                });
            }
        }).start();
    }

    /** 이름, 분류, 내용을 손으로 고쳐요. */
    private void edit(final Db.Memo m, final AlertDialog parent) {
        LinearLayout box = U.col(this);
        int p = U.dp(this, 22);
        box.setPadding(p, p, p, U.dp(this, 16));
        box.addView(U.text(this, m.number.isEmpty() ? "메모 고치기" : m.number, 18, U.INK, true));

        box.addView(U.text(this, "누구인가요?", 13, U.SUB, true), U.fill(this, 14));
        final EditText nameIn = U.input(this, "예: 김OO 손님, 식당, 인테리어 업체", false);
        nameIn.setText(m.name);
        box.addView(nameIn, U.fill(this, 4));

        box.addView(U.text(this, "분류", 13, U.SUB, true), U.fill(this, 12));
        final String[] cats = {"집 찾는 손님", "집 내놓는 분", "기타"};
        final String[] picked = {m.cat};
        final List<TextView> chips = new ArrayList<>();
        LinearLayout chipRow = U.row(this);
        final Runnable paint = new Runnable() {
            @Override
            public void run() {
                for (TextView c : chips) {
                    boolean on = c.getText().toString().equals(picked[0]);
                    c.setBackground(U.box(MainActivity.this, on ? U.BLUE : U.SOFT, on ? 0 : U.LINE, 99));
                    c.setTextColor(on ? Color.WHITE : U.INK);
                }
            }
        };
        for (int i = 0; i < cats.length; i++) {
            final String c = cats[i];
            TextView chip = U.text(this, c, 14, U.INK, true);
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setPadding(0, U.dp(this, 10), 0, U.dp(this, 10));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    picked[0] = c.equals(picked[0]) ? "" : c;
                    paint.run();
                }
            });
            chips.add(chip);
            chipRow.addView(chip, U.weight(this, i == 0 ? 0 : 6));
        }
        paint.run();
        box.addView(chipRow, U.fill(this, 4));

        box.addView(U.text(this, "통화 내용", 13, U.SUB, true), U.fill(this, 12));
        final EditText noteIn = U.input(this, "누가, 무슨 일로 전화했는지", true);
        noteIn.setText(m.note);
        box.addView(noteIn, U.fill(this, 4));

        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        final AlertDialog dlg = new AlertDialog.Builder(this).setView(sv).create();

        LinearLayout row = U.row(this);
        TextView cancel = U.button(this, "취소", false);
        TextView ok = U.button(this, "저장", true);
        row.addView(cancel, U.weight(this, 0));
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f);
        op.leftMargin = U.dp(this, 8);
        row.addView(ok, op);
        box.addView(row, U.fill(this, 16));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                m.name = nameIn.getText().toString().trim();
                m.cat = picked[0];
                m.note = noteIn.getText().toString().trim();
                Db db = new Db(MainActivity.this);
                db.update(m);
                db.nameSameNumber(m.number, m.name);
                db.close();
                dlg.dismiss();
                if (parent != null) {
                    try {
                        parent.dismiss();
                    } catch (Exception ignored) {
                    }
                }
                loadList();
                Toast.makeText(MainActivity.this, "고쳤어요", Toast.LENGTH_SHORT).show();
            }
        });

        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(U.box(this, Color.WHITE, 0, 24));
            dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        if (m.name.isEmpty()) nameIn.requestFocus();
    }

    private void confirmDelete(final Db.Memo m) {
        new AlertDialog.Builder(this)
                .setMessage("이 메모를 지울까요? 되돌릴 수 없어요.")
                .setPositiveButton("지우기", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Db db = new Db(MainActivity.this);
                        db.delete(m.id);
                        db.close();
                        loadList();
                    }
                })
                .setNegativeButton("취소", null)
                .show();
    }
}
