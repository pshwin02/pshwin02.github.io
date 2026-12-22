package kr.gongdori.bikemode;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 화면을 만드는 작은 도구들. 밤에도 햇빛 아래에서도 보이게 검정 바탕에 연두색을 써요. */
final class U {
    static final int BG = 0xFF000000;
    static final int CARD = 0xFF1C1C1E;
    static final int CARD2 = 0xFF2C2C2E;
    static final int INK = 0xFFFFFFFF;
    static final int SUB = 0xFFA1A1A6;
    static final int DIM = 0xFF8E8E93;
    static final int ACC = 0xFFC6FF3D;
    static final int LISTEN = 0xFF24310A;
    static final int RED = 0xFFFF453A;

    private U() {
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable box(Context c, int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    /** 장갑 낀 손으로도 누를 수 있는 큰 버튼 */
    static TextView button(Context c, String s, int fill, int color, float sp, int heightDp) {
        TextView t = text(c, s, sp, color, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(box(c, fill, heightDp / 2f));
        t.setMinHeight(dp(c, heightDp));
        t.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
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

    static LinearLayout.LayoutParams weight(Context c, float w, int leftDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w);
        p.leftMargin = dp(c, leftDp);
        return p;
    }
}
