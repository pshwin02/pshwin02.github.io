package kr.gongdori.callmemo;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.widget.Switch;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 화면을 만드는 작은 도구들 */
final class U {
    static final int BLUE = 0xFF2563EB;
    static final int INDIGO = 0xFF4F46E5;
    static final int BLUE_SOFT = 0xFFE8EFFE;
    static final int INK = 0xFF111827;
    static final int SUB = 0xFF6B7280;
    static final int LINE = 0xFFE5E7EB;
    static final int SOFT = 0xFFF4F6FA;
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
        t.setBackground(box(c, primary ? BLUE : Color.WHITE, primary ? 0 : LINE, 14));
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
        StateListDrawable bg = new StateListDrawable();
        GradientDrawable on = box(c, Color.WHITE, 0, 14);
        on.setStroke(dp(c, 2), BLUE);
        bg.addState(new int[]{android.R.attr.state_focused}, on);
        bg.addState(new int[]{}, box(c, SOFT, LINE, 14));
        e.setBackground(bg);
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

    /** 살짝 떠 보이는 흰 카드 */
    static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(box(c, Color.WHITE, 0, 20));
        int p = dp(c, 18);
        l.setPadding(p, p, p, p);
        l.setElevation(dp(c, 2));
        return l;
    }

    /** 작은 알약 모양 꼬리표 */
    static TextView pill(Context c, String s, int fill, int color) {
        TextView t = text(c, s, 12, color, true);
        t.setBackground(box(c, fill, 0, 99));
        t.setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4));
        return t;
    }

    /** 이름 첫 글자가 들어간 동그라미 */
    static TextView avatar(Context c, String name, int sizeDp) {
        String ch = name == null || name.trim().isEmpty() ? "?" : name.trim().substring(0, 1);
        TextView t = text(c, ch, sizeDp * 0.42f, BLUE, true);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(BLUE_SOFT);
        t.setBackground(g);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return t;
    }

    static void tint(Switch s) {
        int[][] st = {new int[]{android.R.attr.state_checked}, new int[]{}};
        s.setThumbTintList(new ColorStateList(st, new int[]{BLUE, 0xFFFFFFFF}));
        s.setTrackTintList(new ColorStateList(st, new int[]{0xFF93B4F8, 0xFFCBD5E1}));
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
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        Intent chooser = Intent.createChooser(i, "보낼 곳 고르기");
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(chooser);
    }
}
