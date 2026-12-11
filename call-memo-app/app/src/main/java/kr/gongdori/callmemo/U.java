package kr.gongdori.callmemo;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 화면을 만드는 작은 도구들 */
final class U {
    static final int BLUE = 0xFF1F6FEB;
    static final int INK = 0xFF1B1F24;
    static final int SUB = 0xFF5B6470;
    static final int LINE = 0xFFD5DAE1;
    static final int SOFT = 0xFFF2F5F9;
    static final int RED = 0xFFC62828;
    static final int GREEN = 0xFF1B7F3B;

    private U() {
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable box(Context c, int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(dp(c, 1), stroke);
        return g;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    static TextView button(Context c, String s, boolean primary) {
        TextView t = text(c, s, 16, primary ? Color.WHITE : INK, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(box(c, primary ? BLUE : Color.WHITE, primary ? 0 : LINE, 10));
        t.setPadding(dp(c, 14), dp(c, 13), dp(c, 14), dp(c, 13));
        t.setMinHeight(dp(c, 48));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    static EditText input(Context c, String hint, boolean multi) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        e.setTextColor(INK);
        e.setHintTextColor(0xFF98A1AD);
        e.setBackground(box(c, Color.WHITE, LINE, 10));
        e.setPadding(dp(c, 12), dp(c, 11), dp(c, 12), dp(c, 11));
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(3);
            e.setGravity(Gravity.TOP | Gravity.START);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT);
            e.setSingleLine(true);
        }
        return e;
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams fill(Context c, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, topDp);
        return p;
    }

    static LinearLayout.LayoutParams weight(Context c, int leftDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        p.leftMargin = dp(c, leftDp);
        return p;
    }

    static View gap(Context c, int hDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, hDp)));
        return v;
    }

    static void share(Context c, String text) {
        // 설정이 켜져 있으면 카카오톡을 바로 열어요. 맨 위 "나와의 채팅"을 고르면 돼요.
        boolean kakao = c.getSharedPreferences(CallReceiver.PREF, Context.MODE_PRIVATE).getBoolean("kakao", true);
        if (kakao) {
            try {
                Intent k = new Intent(Intent.ACTION_SEND);
                k.setType("text/plain");
                k.putExtra(Intent.EXTRA_TEXT, text);
                k.setPackage("com.kakao.talk");
                k.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(k);
                return;
            } catch (Exception ignored) {
                // 카카오톡이 없으면 아래에서 보낼 곳을 고르게 해요.
            }
        }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        Intent chooser = Intent.createChooser(i, "보낼 곳 고르기");
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(chooser);
    }
}
