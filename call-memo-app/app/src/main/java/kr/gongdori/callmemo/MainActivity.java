package kr.gongdori.callmemo;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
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

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        pref = getSharedPreferences(CallReceiver.PREF, MODE_PRIVATE);
        getWindow().setStatusBarColor(U.BLUE);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(U.SOFT);
        sv.setFitsSystemWindows(true);
        LinearLayout root = U.col(this);
        int pad = U.dp(this, 16);
        root.setPadding(pad, pad, pad, U.dp(this, 40));
        sv.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(U.text(this, "통화메모", 26, U.INK, true));
        root.addView(U.text(this, "통화가 끝나면 메모 창이 뜨고, 전화가 오면 지난 메모를 보여줘요.", 14, U.SUB, false),
                U.fill(this, 4));

        setupBox = card();
        root.addView(setupBox, U.fill(this, 14));

        LinearLayout opt = card();
        opt.addView(toggle("통화 뒤 메모 창 켜기", "enabled", true));
        opt.addView(toggle("전화 올 때 지난 메모 보여주기", "popup", true), U.fill(this, 6));
        opt.addView(toggle("못 받은 전화도 메모하기", "missed", false), U.fill(this, 6));
        opt.addView(toggle("보낼 때 카카오톡 바로 열기", "kakao", true), U.fill(this, 6));
        TextView test = U.button(this, "시험해 보기 (메모 창 열기)", false);
        opt.addView(test, U.fill(this, 12));
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = CallReceiver.memoIntent(MainActivity.this, "010-0000-0000", "시험", System.currentTimeMillis());
                i.putExtra("test", true);
                startActivity(i);
            }
        });
        root.addView(opt, U.fill(this, 12));

        LinearLayout head = U.row(this);
        countView = U.text(this, "메모", 18, U.INK, true);
        head.addView(countView, U.weight(this, 0));
        TextView export = U.text(this, "전체 내보내기", 14, U.BLUE, true);
        export.setPadding(U.dp(this, 10), U.dp(this, 10), 0, U.dp(this, 10));
        head.addView(export);
        export.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Db db = new Db(MainActivity.this);
                int n = db.count();
                String csv = db.csv();
                db.close();
                if (n == 0) {
                    Toast.makeText(MainActivity.this, "아직 메모가 없어요", Toast.LENGTH_SHORT).show();
                } else {
                    U.share(MainActivity.this, csv);
                }
            }
        });
        root.addView(head, U.fill(this, 20));

        searchIn = U.input(this, "이름, 번호, 내용으로 찾기", false);
        root.addView(searchIn, U.fill(this, 8));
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
        root.addView(listBox, U.fill(this, 8));

        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildSetup();
        loadList();
    }

    private LinearLayout card() {
        LinearLayout c = U.col(this);
        c.setBackground(U.box(this, Color.WHITE, U.LINE, 14));
        int p = U.dp(this, 14);
        c.setPadding(p, p, p, p);
        return c;
    }

    private View toggle(String label, final String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(16);
        s.setTextColor(U.INK);
        s.setMinHeight(U.dp(this, 44));
        s.setChecked(pref.getBoolean(key, def));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean on) {
                pref.edit().putBoolean(key, on).apply();
            }
        });
        return s;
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
        boolean all = phone && noti && overlay;

        setupBox.addView(U.text(this, all ? "준비 끝 ✓" : "처음 한 번만 허용해 주세요", 17, all ? U.GREEN : U.INK, true));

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
        buildSetup();
        boolean denied = false;
        for (int r : results) if (r != PackageManager.PERMISSION_GRANTED) denied = true;
        if (denied) {
            Toast.makeText(this, "허용되지 않았어요. ‘앱 정보 열기’ → 권한에서 직접 켤 수 있어요.", Toast.LENGTH_LONG).show();
        }
    }

    private void loadList() {
        Db db = new Db(this);
        int total = db.count();
        List<Db.Memo> list = db.search(searchIn.getText().toString(), 300);
        db.close();
        countView.setText("메모 " + total + "건");
        listBox.removeAllViews();
        if (list.isEmpty()) {
            String msg = total == 0 ? "아직 메모가 없어요. 통화가 끝나면 메모 창이 떠요." : "찾는 메모가 없어요.";
            TextView empty = U.text(this, msg, 14, U.SUB, false);
            empty.setPadding(0, U.dp(this, 16), 0, 0);
            listBox.addView(empty);
            return;
        }
        for (final Db.Memo m : list) {
            LinearLayout c = card();
            c.addView(U.text(this, m.who(), 16, U.INK, true));
            TextView body = U.text(this, OverlayService.summary(m), 14, U.SUB, false);
            body.setMaxLines(4);
            c.addView(body, U.fill(this, 4));
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    detail(m);
                }
            });
            listBox.addView(c, U.fill(this, 8));
        }
    }

    private void detail(final Db.Memo m) {
        new AlertDialog.Builder(this)
                .setTitle(m.who())
                .setMessage(m.shareText())
                .setPositiveButton("보내기", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        U.share(MainActivity.this, m.shareText());
                    }
                })
                .setNeutralButton(m.number.isEmpty() ? null : "전화 걸기",
                        m.number.isEmpty() ? null : new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                try {
                                    startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + m.number)));
                                } catch (Exception ignored) {
                                }
                            }
                        })
                .setNegativeButton("지우기", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        confirmDelete(m);
                    }
                })
                .show();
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
