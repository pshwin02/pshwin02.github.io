package kr.gongdori.callmemo;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CallLog;
import android.speech.RecognizerIntent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 통화가 끝나면 뜨는 메모 창 */
public class MemoActivity extends Activity {
    private static final int REQ_VOICE = 11;
    private static final String[] DEALS = {"집 찾는 손님", "집 내놓는 분", "기타"};

    private String number = "";
    private String kind = "";
    private long start;
    private long dur;

    private TextView whoView;
    private LinearLayout pastBox;
    private TextView recView, aiView;
    private String rec = "";
    private String cat = "";
    private String talk = "";
    private String head = "";
    private String nextdate = "";
    private boolean aiBusy, aiDone;
    private int aiTries;
    private TextView errView;
    private EditText nameIn, dealIn, wantIn, budgetIn, sizeIn, moveIn, nextIn, noteIn;
    private LinearLayout formBox;
    private TextView wantLabel, budgetLabel, moveLabel;
    private final List<TextView> dealChips = new ArrayList<>();
    private final List<String> picked = new ArrayList<>();
    private boolean nameTouched;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        setFinishOnTouchOutside(false);
        readIntent(getIntent());
        build();
        refreshHeader();
        // 통화 기록에 방금 통화가 적힐 시간을 조금 기다렸다가 읽어요.
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                readCallLog();
                findRec();
            }
        }, 900);
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!isFinishing()) {
                    readCallLog();
                    findRec();
                }
            }
        }, 4000);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // 메모를 쓰는 중이면 쓰던 걸 지키고, 비어 있을 때만 새 통화로 바꿔요.
        if (isEmptyForm()) {
            setIntent(intent);
            readIntent(intent);
            refreshHeader();
            readCallLog();
        }
    }

    private void readIntent(Intent i) {
        number = i.getStringExtra(CallReceiver.X_NUMBER);
        if (number == null) number = "";
        kind = i.getStringExtra(CallReceiver.X_KIND);
        if (kind == null) kind = "";
        start = i.getLongExtra(CallReceiver.X_START, System.currentTimeMillis());
        dur = 0;
        rec = "";
        cat = "";
        talk = "";
        head = "";
        nextdate = "";
        aiTries = 0;
        aiDone = false;
    }

    private boolean isEmptyForm() {
        return wantIn.getText().length() == 0 && budgetIn.getText().length() == 0
                && noteIn.getText().length() == 0 && picked.isEmpty();
    }

    private void build() {
        ScrollView sv = new ScrollView(this);
        LinearLayout root = U.col(this);
        int pad = U.dp(this, 18);
        root.setPadding(pad, pad, pad, pad);
        int padW = U.dp(this, 20);
        root.setPadding(padW, U.dp(this, 8), padW, padW);
        // 화면 아래쪽에 붙여요. 엄지로 누르기 편해요.
        android.graphics.drawable.GradientDrawable sheet = new android.graphics.drawable.GradientDrawable();
        sheet.setColor(Color.WHITE);
        float rr = U.dp(this, 18);
        sheet.setCornerRadii(new float[]{rr, rr, rr, rr, 0, 0, 0, 0});
        getWindow().setBackgroundDrawable(sheet);
        sv.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // 위에 작은 손잡이 (아이폰 아래 창 느낌)
        View grab = new View(this);
        grab.setBackground(U.box(this, 0xFFD1D1D6, 0, 99));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(U.dp(this, 36), U.dp(this, 5));
        gp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        gp.bottomMargin = U.dp(this, 14);
        root.addView(grab, gp);
        LinearLayout titleRow = U.row(this);
        TextView badge = U.text(this, "📞", 20, U.INK, false);
        badge.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(U.BLUE_SOFT);
        badge.setBackground(circle);
        titleRow.addView(badge, new LinearLayout.LayoutParams(U.dp(this, 44), U.dp(this, 44)));
        LinearLayout titles = U.col(this);
        titles.addView(U.text(this, "방금 통화 메모", 20, U.INK, true));
        whoView = U.text(this, "", 14, U.SUB, false);
        titles.addView(whoView);
        titleRow.addView(titles, U.weight(this, 12));
        root.addView(titleRow);

        recView = U.pill(this, "🎙 녹음 듣기", U.BLUE_SOFT, U.BLUE);
        recView.setTextSize(14);
        recView.setPadding(U.dp(this, 14), U.dp(this, 9), U.dp(this, 14), U.dp(this, 9));
        recView.setVisibility(View.GONE);
        aiView = U.pill(this, "✨ AI로 정리하기", U.BLUE, Color.WHITE);
        aiView.setTextSize(14);
        aiView.setPadding(U.dp(this, 14), U.dp(this, 9), U.dp(this, 14), U.dp(this, 9));
        aiView.setVisibility(View.GONE);
        aiView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runAi(true);
            }
        });
        LinearLayout recRow = U.row(this);
        recRow.addView(recView);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ap.leftMargin = U.dp(this, 8);
        recRow.addView(aiView, ap);
        root.addView(recRow, U.fill(this, 12));
        errView = U.text(this, "", 13, U.RED, false);
        errView.setVisibility(View.GONE);
        root.addView(errView, U.fill(this, 6));
        recView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!rec.isEmpty()) Recordings.play(MemoActivity.this, rec);
            }
        });

        pastBox = U.col(this);
        pastBox.setBackground(U.box(this, U.BLUE_SOFT, 0, 16));
        pastBox.setPadding(U.dp(this, 12), U.dp(this, 10), U.dp(this, 12), U.dp(this, 10));
        pastBox.setVisibility(View.GONE);
        root.addView(pastBox, U.fill(this, 12));

        root.addView(label("이름"), U.fill(this, 14));
        nameIn = U.input(this, "예: 김OO 손님", false);
        root.addView(nameIn, U.fill(this, 4));
        nameIn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean has) {
                if (has) nameTouched = true;
            }
        });

        root.addView(label("분류"), U.fill(this, 12));
        LinearLayout chips = U.row(this);
        for (int i = 0; i < DEALS.length; i++) {
            final String d = DEALS[i];
            final TextView chip = U.text(this, d, 15, U.INK, true);
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setPadding(0, U.dp(this, 11), 0, U.dp(this, 11));
            chip.setMinHeight(U.dp(this, 44));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean was = picked.contains(d);
                    picked.clear();
                    if (!was) picked.add(d);
                    paintChips();
                }
            });
            dealChips.add(chip);
            chips.addView(chip, U.weight(this, i == 0 ? 0 : 6));
        }
        root.addView(chips, U.fill(this, 4));
        paintChips();

        // 문의손님·매물장 양식 칸. 분류가 손님일 때만 보여요.
        formBox = U.col(this);
        formBox.setBackground(U.box(this, U.SOFT, 0, 16));
        formBox.setPadding(U.dp(this, 12), U.dp(this, 4), U.dp(this, 12), U.dp(this, 12));
        formBox.setVisibility(View.GONE);
        dealIn = formRow(label("거래"), "매매, 전세, 월세");
        wantLabel = label("찾는 곳");
        wantIn = formRow(wantLabel, "예: DMC파인시티자이, 수색동");
        budgetLabel = label("예산");
        budgetIn = formRow(budgetLabel, "예: 3억 5,000");
        sizeIn = formRow(label("크기"), "예: 25~33평");
        moveLabel = label("입주");
        moveIn = formRow(moveLabel, "예: 2027년 3월");
        nextIn = formRow(label("다음 연락"), "예: 12/14 매물 보내기");
        root.addView(formBox, U.fill(this, 10));
        paintChips();

        LinearLayout noteHead = U.row(this);
        noteHead.addView(label("통화 내용"), U.weight(this, 0));
        TextView mic = U.pill(this, "🎤 말로 적기", U.BLUE_SOFT, U.BLUE);
        mic.setTextSize(14);
        mic.setPadding(U.dp(this, 14), U.dp(this, 8), U.dp(this, 14), U.dp(this, 8));
        mic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                voice();
            }
        });
        noteHead.addView(mic);
        root.addView(noteHead, U.fill(this, 8));
        noteIn = U.input(this, "누가, 무슨 일로 전화했는지", true);
        noteIn.setMinLines(4);
        root.addView(noteIn, U.fill(this, 2));

        LinearLayout row = U.row(this);
        TextView skip = U.button(this, "건너뛰기", false);
        TextView save = U.button(this, "저장", true);
        row.addView(skip, U.weight(this, 0));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f);
        sp.leftMargin = U.dp(this, 8);
        row.addView(save, sp);
        root.addView(row, U.fill(this, 16));
        skip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                CallReceiver.cancelNoti(MemoActivity.this);
                finish();
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        });

        setContentView(sv);
        getWindow().setGravity(android.view.Gravity.BOTTOM);
        getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private TextView label(String s) {
        return U.text(this, s, 13, U.SUB, true);
    }

    private EditText formRow(TextView label, String hint) {
        formBox.addView(label, U.fill(this, 8));
        EditText e = U.input(this, hint, false);
        e.setPadding(U.dp(this, 12), U.dp(this, 9), U.dp(this, 12), U.dp(this, 9));
        formBox.addView(e, U.fill(this, 3));
        return e;
    }

    private boolean customer() {
        return picked.contains("집 찾는 손님") || picked.contains("집 내놓는 분");
    }

    private void paintChips() {
        if (formBox != null) {
            boolean listing = picked.contains("집 내놓는 분");
            formBox.setVisibility(customer() ? View.VISIBLE : View.GONE);
            wantLabel.setText(listing ? "내놓는 곳" : "찾는 곳");
            budgetLabel.setText(listing ? "가격" : "예산");
            moveLabel.setText(listing ? "입주 가능" : "입주");
        }
        for (TextView chip : dealChips) {
            boolean on = picked.contains(chip.getText().toString());
            chip.setBackground(U.box(this, on ? U.BLUE : U.FILL, 0, 99));
            chip.setTextColor(on ? Color.WHITE : U.INK);
        }
    }

    private void refreshHeader() {
        StringBuilder b = new StringBuilder();
        if (!kind.isEmpty()) b.append(kind);
        if (!number.isEmpty()) b.append(b.length() > 0 ? " · " : "").append(number);
        if (dur > 0) b.append(" · ").append(dur / 60).append("분 ").append(dur % 60).append("초");
        if (b.length() == 0) b.append("번호를 알 수 없어요");
        whoView.setText(b.toString());

        pastBox.removeAllViews();
        Db db = new Db(this);
        List<Db.Memo> past = db.byNumber(number, 3);
        db.close();
        if (past.isEmpty()) {
            pastBox.setVisibility(View.GONE);
            return;
        }
        pastBox.setVisibility(View.VISIBLE);
        pastBox.addView(U.text(this, "이 번호의 지난 메모", 13, U.BLUE, true));
        for (Db.Memo m : past) {
            TextView t = U.text(this, OverlayService.summary(m), 14, U.INK, false);
            pastBox.addView(t, U.fill(this, 6));
        }
        String name = OverlayService.nameOf(past);
        if (!nameTouched && nameIn.getText().length() == 0 && !name.isEmpty()) nameIn.setText(name);
    }

    /** 통화 기록에서 방금 통화의 번호, 저장된 이름, 통화 시간을 읽어요. */
    private void readCallLog() {
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return;
        if (getIntent().getBooleanExtra("test", false)) return;
        Cursor c = null;
        try {
            c = getContentResolver().query(CallLog.Calls.CONTENT_URI,
                    new String[]{CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.DURATION,
                            CallLog.Calls.DATE},
                    null, null, CallLog.Calls.DATE + " DESC");
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                String cached = c.getString(1);
                long d = c.getLong(2);
                long date = c.getLong(3);
                // 방금 통화가 맞는지 확인해요 (시작 시각이 3분 안쪽으로 가까워야 해요).
                boolean recent = Math.abs(date - start) < 3 * 60 * 1000L;
                boolean same = number.isEmpty() || Db.digits(number).equals(Db.digits(n));
                if (recent && same) {
                    if (number.isEmpty() && n != null) number = n;
                    dur = d;
                    if (!nameTouched && nameIn.getText().length() == 0 && cached != null && !cached.isEmpty()) {
                        nameIn.setText(cached);
                    }
                    refreshHeader();
                }
            }
        } catch (Exception ignored) {
            // 통화 기록을 못 읽어도 메모는 쓸 수 있어요.
        } finally {
            if (c != null) c.close();
        }
    }

    /** 그 통화의 녹음 파일을 찾아요. 폰이 파일을 저장하는 데 몇 초 걸려서 여러 번 불러요. */
    private void findRec() {
        if (getIntent().getBooleanExtra("test", false)) return;
        if (rec.isEmpty()) rec = Recordings.find(this, start, dur, number, nameIn.getText().toString().trim());
        recView.setVisibility(rec.isEmpty() ? View.GONE : View.VISIBLE);
        aiView.setVisibility(rec.isEmpty() ? View.GONE : View.VISIBLE);
        // 자동 요약이 켜져 있으면 녹음을 찾자마자 한 번 요약해요.
        if (!rec.isEmpty() && !aiDone && !aiBusy && aiTries == 0 && Ai.auto(this) && !Ai.key(this).isEmpty()) runAi(false);
    }

    /** 녹음을 AI에 보내 요약을 받아, 비어 있는 칸을 채워요. 저장은 사장님이 눌러야 돼요. */
    private void runAi(boolean byHand) {
        if (aiBusy || rec.isEmpty()) return;
        if (Ai.key(this).isEmpty()) {
            Toast.makeText(this, "앱 첫 화면의 ‘AI 정리’에 키를 먼저 넣어 주세요.", Toast.LENGTH_LONG).show();
            return;
        }
        aiBusy = true;
        aiTries++;
        final boolean byHandNow = byHand;
        aiView.setText("✨ 정리하는 중…");
        final String recNow = rec;
        final String nameNow = nameIn.getText().toString().trim();
        new Thread(new Runnable() {
            @Override
            public void run() {
                org.json.JSONObject out = null;
                String err = null;
                try {
                    out = Ai.summarize(MemoActivity.this, recNow, kind, nameNow, start);
                } catch (Exception e) {
                    err = e.getMessage() == null ? "요약하지 못했어요." : e.getMessage();
                }
                final org.json.JSONObject o = out;
                final String error = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        aiBusy = false;
                        if (isFinishing()) return;
                        if (o == null) {
                            aiView.setText("✨ 다시 정리하기");
                            // 통화가 끝난 직후에는 폰이 녹음을 아직 다 저장하지 못했을 수 있어요. 한 번 더 해봐요.
                            if (!byHandNow && aiTries < 2) {
                                aiView.setText("✨ 정리하는 중…");
                                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (!isFinishing() && !aiDone) runAi(false);
                                    }
                                }, 6000);
                                return;
                            }
                            errView.setText("AI 정리가 안 됐어요: " + error);
                            errView.setVisibility(View.VISIBLE);
                            return;
                        }
                        aiDone = true;
                        errView.setVisibility(View.GONE);
                        aiView.setText("✨ 정리 완료 · 다시 하기");
                        applyAi(o);
                    }
                });
            }
        }).start();
    }

    private void applyAi(org.json.JSONObject o) {
        cat = Ai.str(o, "cat");
        if (!cat.equals("집 찾는 손님") && !cat.equals("집 내놓는 분")) cat = "기타";
        picked.clear();
        picked.add(cat);
        paintChips();
        if (nameIn.getText().length() == 0) nameIn.setText(Ai.str(o, "name"));
        talk = Ai.talk(o);
        head = Ai.str(o, "head");
        nextdate = Ai.date(o);
        fill(dealIn, Ai.str(o, "deal"));
        fill(wantIn, Ai.str(o, "place"));
        fill(budgetIn, Ai.str(o, "budget"));
        fill(sizeIn, Ai.str(o, "size"));
        fill(moveIn, Ai.str(o, "movein"));
        fill(nextIn, Ai.str(o, "next"));
        String sum = Ai.str(o, "summary");
        String old = noteIn.getText().toString().trim();
        // 직접 적은 내용은 지우지 않고, 그 아래에 AI가 정리한 내용을 붙여요.
        String mark = "[AI 정리]\n";
        int cut = old.indexOf(mark);
        if (cut >= 0) old = old.substring(0, cut).trim();
        noteIn.setText(old.isEmpty() ? sum : old + "\n\n" + mark + sum);
    }

    /** 사장님이 이미 적은 칸은 건드리지 않고, 빈 칸만 채워요. */
    private static void fill(EditText e, String v) {
        if (e.getText().length() == 0 && v != null && !v.isEmpty()) e.setText(v);
    }

    private void voice() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "메모할 내용을 말해 주세요");
        try {
            startActivityForResult(i, REQ_VOICE);
        } catch (Exception e) {
            Toast.makeText(this, "음성 입력을 열 수 없어요. 자판의 마이크 버튼을 써 주세요.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_VOICE || res != RESULT_OK || data == null) return;
        ArrayList<String> out = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (out == null || out.isEmpty()) return;
        String old = noteIn.getText().toString();
        noteIn.setText(old.isEmpty() ? out.get(0) : old + " " + out.get(0));
        noteIn.setSelection(noteIn.getText().length());
    }

    private void save() {
        Db.Memo m = new Db.Memo();
        m.ts = start > 0 ? start : System.currentTimeMillis();
        m.number = number;
        m.name = nameIn.getText().toString().trim();
        if (customer()) {
            m.deal = dealIn.getText().toString().trim();
            m.want = wantIn.getText().toString().trim();
            m.budget = budgetIn.getText().toString().trim();
            m.size = sizeIn.getText().toString().trim();
            m.movein = moveIn.getText().toString().trim();
            m.nextcall = nextIn.getText().toString().trim();
        }
        m.note = noteIn.getText().toString().trim();
        m.kind = kind;
        m.dur = dur;
        findRec();
        m.rec = rec;
        m.talk = talk;
        m.head = head;
        m.nextdate = nextdate;
        if (!customer() && m.nextcall.isEmpty()) m.nextcall = nextIn.getText().toString().trim();
        m.cat = picked.isEmpty() ? "" : picked.get(0);
        if (m.name.isEmpty() && m.cat.isEmpty() && m.note.isEmpty()) {
            Toast.makeText(this, "적은 내용이 없어요. 분류만 골라도 저장돼요.", Toast.LENGTH_SHORT).show();
            return;
        }
        Db db = new Db(this);
        long id = db.insert(m);
        db.close();
        if (id < 0) {
            Toast.makeText(this, "저장하지 못했어요. 다시 눌러 주세요.", Toast.LENGTH_LONG).show();
            return;
        }
        CallReceiver.cancelNoti(this);
        // AI 정리가 안 된 채로 저장했으면, 조금 뒤에 뒤에서 알아서 정리해요.
        if (!m.rec.isEmpty() && m.head.isEmpty()) AiJob.schedule(this, 60L * 1000);
        Toast.makeText(this, "저장했어요", Toast.LENGTH_SHORT).show();
        finish();
    }
}
