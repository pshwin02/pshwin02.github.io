package kr.gongdori.callmemo;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.provider.CalendarContract;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * 일정 화면: 폰 캘린더의 일정, 통화에서 나온 "다음 연락" 약속, 그날 통화를 한 달력에 합쳐 보여줘요.
 */
final class CalendarPane {
    static final int REQ_CAL = 31;
    private static final int EVENT = 0, FOLLOW = 1, CALL = 2;
    private static final int C_EVENT = U.BLUE, C_FOLLOW = 0xFFEA580C, C_CALL = 0xFF9CA3AF;

    private static final class Item {
        int kind;
        int day;
        long time;
        boolean allDay;
        String title = "";
        Db.Memo memo;
    }

    private final MainActivity a;
    private final LinearLayout root;
    private final Calendar month = Calendar.getInstance();
    private int selDay;

    CalendarPane(MainActivity activity) {
        a = activity;
        root = U.col(a);
        root.setClipChildren(false);
        root.setClipToPadding(false);
        selDay = month.get(Calendar.DAY_OF_MONTH);
        month.set(Calendar.DAY_OF_MONTH, 1);
    }

    View view() {
        return root;
    }

    private boolean canRead() {
        return a.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    private long startOfMonth() {
        Calendar c = (Calendar) month.clone();
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private long endOfMonth() {
        Calendar c = (Calendar) month.clone();
        c.setTimeInMillis(startOfMonth());
        c.add(Calendar.MONTH, 1);
        return c.getTimeInMillis();
    }

    private List<Item> load() {
        List<Item> out = new ArrayList<>();
        long from = startOfMonth();
        long to = endOfMonth();
        int y = month.get(Calendar.YEAR);
        int mo = month.get(Calendar.MONTH);

        // 1) 폰 캘린더의 일정
        if (canRead()) {
            Cursor c = null;
            try {
                Uri.Builder ub = CalendarContract.Instances.CONTENT_URI.buildUpon();
                // 종일 일정은 세계 표준시 기준이라 앞뒤로 하루씩 넉넉히 읽어요.
                ContentUris.appendId(ub, from - 24L * 3600 * 1000);
                ContentUris.appendId(ub, to + 24L * 3600 * 1000);
                c = a.getContentResolver().query(ub.build(),
                        new String[]{CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                                CalendarContract.Instances.ALL_DAY},
                        null, null, CalendarContract.Instances.BEGIN + " ASC");
                while (c != null && c.moveToNext()) {
                    Item it = new Item();
                    it.kind = EVENT;
                    it.title = c.getString(0) == null || c.getString(0).isEmpty() ? "(제목 없음)" : c.getString(0);
                    it.time = c.getLong(1);
                    it.allDay = c.getInt(2) == 1;
                    Calendar d = Calendar.getInstance(it.allDay ? TimeZone.getTimeZone("UTC") : TimeZone.getDefault());
                    d.setTimeInMillis(it.time);
                    if (d.get(Calendar.YEAR) != y || d.get(Calendar.MONTH) != mo) continue;
                    it.day = d.get(Calendar.DAY_OF_MONTH);
                    out.add(it);
                }
            } catch (Exception ignored) {
                // 캘린더를 못 읽어도 통화 약속은 보여줘요.
            } finally {
                if (c != null) c.close();
            }
        }

        // 2) 통화에서 나온 다음 연락 약속, 3) 그날 한 통화
        String ym = String.format(Locale.US, "%04d-%02d-", y, mo + 1);
        Db db = new Db(a);
        List<Db.Memo> all = db.search("", 5000);
        db.close();
        for (Db.Memo m : all) {
            if (m.nextdate.startsWith(ym) && m.nextdate.length() >= 10) {
                try {
                    Item it = new Item();
                    it.kind = FOLLOW;
                    it.day = Integer.parseInt(m.nextdate.substring(8, 10));
                    it.allDay = true;
                    it.title = (m.name.isEmpty() ? m.number : m.name) + " · "
                            + (m.nextcall.isEmpty() ? "다시 연락" : m.nextcall);
                    it.memo = m;
                    out.add(it);
                } catch (Exception ignored) {
                }
            }
            if (m.ts >= from && m.ts < to) {
                Item it = new Item();
                it.kind = CALL;
                Calendar d = Calendar.getInstance();
                d.setTimeInMillis(m.ts);
                it.day = d.get(Calendar.DAY_OF_MONTH);
                it.time = m.ts;
                it.title = (m.name.isEmpty() ? (m.number.isEmpty() ? "번호 없음" : m.number) : m.name)
                        + (m.head.isEmpty() ? "" : " · " + m.head);
                it.memo = m;
                out.add(it);
            }
        }
        Collections.sort(out, new Comparator<Item>() {
            @Override
            public int compare(Item p, Item q) {
                if (p.day != q.day) return p.day - q.day;
                if (p.kind != q.kind) return p.kind - q.kind;
                return Long.compare(p.allDay ? 0 : p.time, q.allDay ? 0 : q.time);
            }
        });
        return out;
    }

    void refresh() {
        root.removeAllViews();
        final List<Item> items = load();
        Calendar now = Calendar.getInstance();
        boolean thisMonth = now.get(Calendar.YEAR) == month.get(Calendar.YEAR)
                && now.get(Calendar.MONTH) == month.get(Calendar.MONTH);
        int today = thisMonth ? now.get(Calendar.DAY_OF_MONTH) : -1;
        int days = month.getActualMaximum(Calendar.DAY_OF_MONTH);
        if (selDay > days) selDay = days;

        // ---- 달 고르기
        LinearLayout head = U.row(a);
        TextView prev = nav("‹");
        TextView next = nav("›");
        TextView title = U.text(a, month.get(Calendar.YEAR) + "년 " + (month.get(Calendar.MONTH) + 1) + "월", 20, U.INK, true);
        title.setGravity(Gravity.CENTER);
        head.addView(prev);
        head.addView(title, U.weight(a, 0));
        head.addView(next);
        root.addView(head, U.fill(a, 20));
        prev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                month.add(Calendar.MONTH, -1);
                selDay = 1;
                refresh();
            }
        });
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                month.add(Calendar.MONTH, 1);
                selDay = 1;
                refresh();
            }
        });
        title.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Calendar n = Calendar.getInstance();
                selDay = n.get(Calendar.DAY_OF_MONTH);
                month.setTimeInMillis(n.getTimeInMillis());
                month.set(Calendar.DAY_OF_MONTH, 1);
                refresh();
            }
        });

        // ---- 이번 달 통화 요약
        int calls = 0, find = 0, list = 0, follow = 0, events = 0;
        for (Item it : items) {
            if (it.kind == CALL) {
                calls++;
                if ("집 찾는 손님".equals(it.memo.cat)) find++;
                if ("집 내놓는 분".equals(it.memo.cat)) list++;
            } else if (it.kind == FOLLOW) follow++;
            else events++;
        }
        TextView sum = U.text(a, "일정 " + events + "건 · 연락 약속 " + follow + "건\n통화 " + calls + "건 (집 찾는 손님 " + find
                + " · 집 내놓는 분 " + list + " · 기타 " + (calls - find - list) + ")", 14, U.INK, false);
        sum.setBackground(U.box(a, U.BLUE_SOFT, 0, 14));
        sum.setPadding(U.dp(a, 14), U.dp(a, 11), U.dp(a, 14), U.dp(a, 11));
        root.addView(sum, U.fill(a, 12));

        // ---- 오늘 연락할 사람 (지난 약속 포함)
        if (thisMonth) {
            List<Db.Memo> due = Reminder.due(a);
            if (!due.isEmpty()) {
                root.addView(U.text(a, "오늘 연락할 사람 " + due.size() + "명", 18, 0xFFEA580C, true), U.fill(a, 18));
                String td = Reminder.today();
                for (final Db.Memo m : due) {
                    Item it = new Item();
                    it.kind = FOLLOW;
                    it.memo = m;
                    it.title = (m.name.isEmpty() ? m.number : m.name) + " · "
                            + (m.nextcall.isEmpty() ? "다시 연락" : m.nextcall)
                            + (m.nextdate.compareTo(td) < 0 ? "  (" + m.nextdate.substring(5).replace('-', '/') + " 약속, 지남)" : "");
                    root.addView(row(it, false), U.fill(a, 8));
                }
            }
        }

        if (canRead()) {
            TextView src = U.text(a, source(), 13, U.SUB, false);
            root.addView(src, U.fill(a, 8));
        }
        if (!canRead()) {
            TextView ask = U.button(a, "📅 구글 캘린더 일정 가져오기 (허용하기)", true);
            root.addView(ask, U.fill(a, 10));
            ask.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    a.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, REQ_CAL);
                }
            });
        }

        // ---- 달력
        LinearLayout cal = U.card(a);
        cal.setPadding(U.dp(a, 8), U.dp(a, 12), U.dp(a, 8), U.dp(a, 10));
        String[] wd = {"일", "월", "화", "수", "목", "금", "토"};
        LinearLayout wr = U.row(a);
        for (int i = 0; i < 7; i++) {
            TextView t = U.text(a, wd[i], 12, i == 0 ? U.RED : i == 6 ? U.BLUE : U.SUB, true);
            t.setGravity(Gravity.CENTER);
            wr.addView(t, U.weight(a, 0));
        }
        cal.addView(wr);
        Calendar first = (Calendar) month.clone();
        first.set(Calendar.DAY_OF_MONTH, 1);
        int offset = first.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY;
        int day = 1 - offset;
        while (day <= days) {
            LinearLayout row = U.row(a);
            for (int i = 0; i < 7; i++, day++) {
                final int d = day;
                LinearLayout cell = U.col(a);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(0, U.dp(a, 5), 0, U.dp(a, 4));
                if (d >= 1 && d <= days) {
                    boolean sel = d == selDay;
                    TextView num = U.text(a, String.valueOf(d), 15,
                            sel ? Color.WHITE : d == today ? U.BLUE : i == 0 ? U.RED : U.INK, d == today || sel);
                    num.setGravity(Gravity.CENTER);
                    if (sel) num.setBackground(U.box(a, U.BLUE, 0, 99));
                    else if (d == today) num.setBackground(U.box(a, U.BLUE_SOFT, 0, 99));
                    cell.addView(num, new LinearLayout.LayoutParams(U.dp(a, 32), U.dp(a, 32)));
                    SpannableStringBuilder dots = new SpannableStringBuilder();
                    boolean e = false, f = false, c = false;
                    for (Item it : items) {
                        if (it.day != d) continue;
                        if (it.kind == EVENT) e = true;
                        else if (it.kind == FOLLOW) f = true;
                        else c = true;
                    }
                    if (e) dot(dots, C_EVENT);
                    if (f) dot(dots, C_FOLLOW);
                    if (c) dot(dots, C_CALL);
                    TextView dv = new TextView(a);
                    dv.setText(dots.length() == 0 ? " " : dots);
                    dv.setTextSize(9);
                    dv.setGravity(Gravity.CENTER);
                    cell.addView(dv);
                    cell.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            selDay = d;
                            refresh();
                        }
                    });
                }
                row.addView(cell, U.weight(a, 0));
            }
            cal.addView(row);
        }
        SpannableStringBuilder legend = new SpannableStringBuilder();
        dot(legend, C_EVENT);
        legend.append(" 일정   ");
        dot(legend, C_FOLLOW);
        legend.append(" 연락 약속   ");
        dot(legend, C_CALL);
        legend.append(" 통화");
        TextView lg = new TextView(a);
        lg.setText(legend);
        lg.setTextSize(12);
        lg.setTextColor(U.SUB);
        lg.setGravity(Gravity.CENTER);
        cal.addView(lg, U.fill(a, 6));
        root.addView(cal, U.fill(a, 12));

        // ---- 고른 날
        Calendar sd = (Calendar) month.clone();
        sd.set(Calendar.DAY_OF_MONTH, selDay);
        LinearLayout dh = U.row(a);
        dh.addView(U.text(a, new SimpleDateFormat("M월 d일 (E)", Locale.KOREAN).format(sd.getTime()), 18, U.INK, true),
                U.weight(a, 0));
        TextView add = U.pill(a, "＋ 일정 추가", U.BLUE_SOFT, U.BLUE);
        add.setTextSize(13);
        add.setPadding(U.dp(a, 14), U.dp(a, 8), U.dp(a, 14), U.dp(a, 8));
        dh.addView(add);
        root.addView(dh, U.fill(a, 22));
        final long addAt = dayAt(selDay, 10);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                insert(a, "", "", addAt);
            }
        });
        int shown = 0;
        for (Item it : items) {
            if (it.day != selDay) continue;
            root.addView(row(it, false), U.fill(a, 8));
            shown++;
        }
        if (shown == 0) root.addView(U.text(a, "이날은 일정도 통화도 없어요.", 14, U.SUB, false), U.fill(a, 8));

        // ---- 이번 달 할 일 (일정 + 연락 약속)
        root.addView(U.text(a, (month.get(Calendar.MONTH) + 1) + "월 할 일", 18, U.INK, true), U.fill(a, 26));
        int todo = 0;
        for (Item it : items) {
            if (it.kind == CALL) continue;
            root.addView(row(it, true), U.fill(a, 8));
            todo++;
        }
        if (todo == 0) {
            root.addView(U.text(a, "이번 달에 잡힌 일정과 연락 약속이 없어요.", 14, U.SUB, false), U.fill(a, 8));
        }

        // ---- 앞으로 주요 일정 (오늘부터 두 달, 달이 바뀌어도 쭉)
        List<Item> up = upcoming();
        root.addView(U.text(a, "📌 앞으로 주요 일정", 18, U.INK, true), U.fill(a, 26));
        root.addView(U.text(a, "오늘부터 두 달 동안 잡힌 일정과 연락 약속이에요.", 13, U.SUB, false), U.fill(a, 2));
        if (up.isEmpty()) {
            root.addView(U.text(a, canRead() ? "앞으로 잡힌 일정이 없어요." : "위의 ‘구글 캘린더 일정 가져오기’를 누르면 여기에 나와요.",
                    14, U.SUB, false), U.fill(a, 8));
        }
        String lastDay = "";
        SimpleDateFormat dayFmt = new SimpleDateFormat("M월 d일 (E)", Locale.KOREAN);
        long todayStart = startOfDay(System.currentTimeMillis());
        for (Item it : up) {
            String dl = dayFmt.format(new Date(it.time));
            if (!dl.equals(lastDay)) {
                long diff = (startOfDay(it.time) - todayStart) / (24L * 3600 * 1000);
                String when = diff <= 0 ? "오늘" : diff == 1 ? "내일" : diff + "일 뒤";
                LinearLayout h = U.row(a);
                h.addView(U.text(a, dl, 15, U.INK, true));
                TextView w = U.text(a, "  " + when, 13, diff <= 1 ? 0xFFEA580C : U.SUB, diff <= 1);
                h.addView(w);
                root.addView(h, U.fill(a, 14));
                lastDay = dl;
            }
            root.addView(row(it, false), U.fill(a, 6));
        }
    }

    private static long startOfDay(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** 오늘부터 60일 동안의 캘린더 일정과 연락 약속. time은 그날(이 폰 시간 기준)로 맞춰요. */
    private List<Item> upcoming() {
        List<Item> out = new ArrayList<>();
        long from = startOfDay(System.currentTimeMillis());
        long to = from + 60L * 24 * 3600 * 1000;
        if (canRead()) {
            Cursor c = null;
            try {
                Uri.Builder ub = CalendarContract.Instances.CONTENT_URI.buildUpon();
                ContentUris.appendId(ub, from - 24L * 3600 * 1000);
                ContentUris.appendId(ub, to);
                c = a.getContentResolver().query(ub.build(),
                        new String[]{CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                                CalendarContract.Instances.ALL_DAY},
                        null, null, CalendarContract.Instances.BEGIN + " ASC");
                while (c != null && c.moveToNext() && out.size() < 80) {
                    Item it = new Item();
                    it.kind = EVENT;
                    it.title = c.getString(0) == null || c.getString(0).isEmpty() ? "(제목 없음)" : c.getString(0);
                    it.time = c.getLong(1);
                    it.allDay = c.getInt(2) == 1;
                    if (it.allDay) {
                        // 종일 일정은 세계 표준시 자정이라, 같은 날짜의 이 폰 자정으로 바꿔요.
                        Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
                        u.setTimeInMillis(it.time);
                        Calendar l = Calendar.getInstance();
                        l.clear();
                        l.set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH));
                        it.time = l.getTimeInMillis();
                    }
                    if (it.time < from || it.time >= to) continue;
                    out.add(it);
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.close();
            }
        }
        Db db = new Db(a);
        List<Db.Memo> all = db.search("", 5000);
        db.close();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        for (Db.Memo m : all) {
            if (m.nextdate.length() < 10) continue;
            try {
                long t = f.parse(m.nextdate.substring(0, 10)).getTime();
                if (t < from || t >= to) continue;
                Item it = new Item();
                it.kind = FOLLOW;
                it.allDay = true;
                it.time = t;
                it.title = (m.name.isEmpty() ? m.number : m.name) + " · " + (m.nextcall.isEmpty() ? "다시 연락" : m.nextcall);
                it.memo = m;
                out.add(it);
            } catch (Exception ignored) {
            }
        }
        Collections.sort(out, new Comparator<Item>() {
            @Override
            public int compare(Item p, Item q) {
                long dp = startOfDay(p.time), dq = startOfDay(q.time);
                if (dp != dq) return Long.compare(dp, dq);
                if (p.allDay != q.allDay) return p.allDay ? -1 : 1;
                return Long.compare(p.time, q.time);
            }
        });
        return out;
    }

    /** 어느 캘린더에서 일정을 가져오는지 한 줄로 알려줘요. */
    private String source() {
        int google = 0, other = 0;
        Cursor c = null;
        try {
            c = a.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI,
                    new String[]{CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.Calendars.VISIBLE},
                    null, null, null);
            while (c != null && c.moveToNext()) {
                if (c.getInt(1) != 1) continue;
                if ("com.google".equals(c.getString(0))) google++;
                else other++;
            }
        } catch (Exception e) {
            return "캘린더를 읽지 못했어요.";
        } finally {
            if (c != null) c.close();
        }
        if (google > 0) {
            return "📅 구글 캘린더 " + google + "개에서 가져오고 있어요" + (other > 0 ? " (폰 캘린더 " + other + "개 포함)" : "") + ".";
        }
        return "⚠ 이 폰에 구글 캘린더가 연결돼 있지 않아요. 폰 설정 → 계정에서 구글 계정의 ‘캘린더 동기화’를 켜 주세요."
                + (other > 0 ? " 지금은 폰 캘린더 " + other + "개만 보여요." : "");
    }

    private long dayAt(int day, int hour) {
        Calendar c = (Calendar) month.clone();
        c.set(Calendar.DAY_OF_MONTH, day);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        return c.getTimeInMillis();
    }

    private TextView nav(String s) {
        TextView t = U.text(a, s, 24, U.BLUE, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(U.box(a, Color.WHITE, U.LINE, 99));
        t.setLayoutParams(new LinearLayout.LayoutParams(U.dp(a, 44), U.dp(a, 44)));
        return t;
    }

    private static void dot(SpannableStringBuilder b, int color) {
        int at = b.length();
        b.append("●");
        b.setSpan(new ForegroundColorSpan(color), at, at + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private View row(final Item it, boolean withDay) {
        LinearLayout c = U.row(a);
        c.setBackground(U.box(a, Color.WHITE, 0, 16));
        c.setElevation(U.dp(a, 1));
        c.setPadding(U.dp(a, 14), U.dp(a, 12), U.dp(a, 14), U.dp(a, 12));
        int color = it.kind == EVENT ? C_EVENT : it.kind == FOLLOW ? C_FOLLOW : C_CALL;
        View bar = new View(a);
        bar.setBackground(U.box(a, color, 0, 99));
        c.addView(bar, new LinearLayout.LayoutParams(U.dp(a, 4), U.dp(a, 34)));
        if (withDay) {
            TextView d = U.text(a, it.day + "일", 16, U.INK, true);
            d.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(U.dp(a, 46), LinearLayout.LayoutParams.WRAP_CONTENT);
            dp.leftMargin = U.dp(a, 6);
            c.addView(d, dp);
        }
        LinearLayout texts = U.col(a);
        String label = it.kind == EVENT
                ? (it.allDay ? "하루 종일" : new SimpleDateFormat("a h:mm", Locale.KOREAN).format(new Date(it.time)))
                : it.kind == FOLLOW ? "📞 연락 약속"
                : "통화 " + new SimpleDateFormat("a h:mm", Locale.KOREAN).format(new Date(it.time));
        texts.addView(U.text(a, label, 12, color == C_CALL ? U.SUB : color, true));
        TextView t = U.text(a, it.title, 15, U.INK, it.kind != CALL);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(t);
        c.addView(texts, U.weight(a, withDay ? 4 : 12));
        if (it.memo != null) {
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    a.detail(it.memo);
                }
            });
        }
        return c;
    }

    /** 폰의 캘린더 앱을 열어 일정을 넣어요. 내용은 미리 채워 둬요. */
    static void insert(android.content.Context c, String title, String desc, long begin) {
        try {
            Intent i = new Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI);
            i.putExtra(CalendarContract.Events.TITLE, title);
            i.putExtra(CalendarContract.Events.DESCRIPTION, desc);
            i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin);
            i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 30L * 60 * 1000);
            // 구글 캘린더 앱이 있으면 그걸로 열어요. 없으면 폰의 캘린더 앱으로 열어요.
            try {
                Intent g = new Intent(i).setPackage("com.google.android.calendar");
                c.startActivity(g);
                return;
            } catch (Exception ignored) {
            }
            c.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(c, "캘린더 앱을 열 수 없어요.", Toast.LENGTH_LONG).show();
        }
    }
}
