package kr.gongdori.callmemo;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 메모를 폰 안에만 저장해요. 인터넷으로 보내지 않아요. */
public class Db extends SQLiteOpenHelper {

    public static class Memo {
        public long id;
        public long ts;
        public String number = "";
        public String name = "";
        public String deal = "";
        public String want = "";
        public String budget = "";
        public String note = "";
        public String kind = "";
        public long dur;
        public String rec = "";
        /** 분류: 집 찾는 손님, 집 내놓는 분, 기타, 또는 빈 글자 */
        public String cat = "";
        public String size = "";
        public String movein = "";
        public String nextcall = "";
        /** 대화 흐름. 줄마다 "(나) ..." 또는 "(상대방) ..." */
        public String talk = "";
        /** 한눈에 보는 짧은 제목 */
        public String head = "";
        /** 다음 연락 날짜. 2026-12-14 모양, 없으면 빈 글자 */
        public String nextdate = "";

        public boolean isCustomer() {
            return "집 찾는 손님".equals(cat) || "집 내놓는 분".equals(cat);
        }

        public String when() {
            return new SimpleDateFormat("M월 d일 (E) HH:mm", Locale.KOREAN).format(new Date(ts));
        }

        /** 목록에 쓰는 짧은 시각: 오늘이면 시간만, 아니면 날짜 */
        public String shortWhen() {
            SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.KOREAN);
            boolean today = day.format(new Date(ts)).equals(day.format(new Date()));
            return new SimpleDateFormat(today ? "a h:mm" : "M월 d일", Locale.KOREAN).format(new Date(ts));
        }

        public String who() {
            if (!name.isEmpty() && !number.isEmpty()) return name + " · " + number;
            if (!name.isEmpty()) return name;
            if (!number.isEmpty()) return number;
            return "번호 없음";
        }

        /** 까실장이나 카톡으로 보낼 글 */
        public String shareText() {
            if (isCustomer()) return formText();
            StringBuilder b = new StringBuilder();
            b.append(cat.isEmpty() ? "[통화 메모] " : "[" + cat + "] ").append(when()).append('\n');
            b.append("누구: ").append(who()).append('\n');
            if (!kind.isEmpty()) b.append("통화: ").append(kind);
            if (dur > 0) b.append(" ").append(dur / 60).append("분 ").append(dur % 60).append("초");
            if (!kind.isEmpty() || dur > 0) b.append('\n');
            if (!note.isEmpty()) b.append("내용: ").append(note).append('\n');
            return b.toString().trim();
        }

        /** 지평 컴퍼니의 문의손님·매물장 칸 순서에 맞춘 글. 그대로 "글로 올리기"에 붙여 넣어요. */
        public String formText() {
            boolean listing = "집 내놓는 분".equals(cat);
            StringBuilder b = new StringBuilder();
            b.append(listing ? "[매물장 · 집 내놓는 분]" : "[문의손님 · 집 찾는 손님]").append(' ').append(when()).append('\n');
            b.append("구분: 전화\n");
            b.append("이름: ").append(name).append('\n');
            b.append("전화번호: ").append(number).append('\n');
            b.append("거래: ").append(deal).append('\n');
            b.append(listing ? "내놓는 곳: " : "찾는 곳: ").append(want).append('\n');
            b.append(listing ? "가격: " : "예산: ").append(budget).append('\n');
            b.append("크기: ").append(size).append('\n');
            b.append(listing ? "입주 가능: " : "입주: ").append(movein).append('\n');
            b.append("다음 연락: ").append(nextcall).append('\n');
            if (!note.isEmpty()) b.append("내용: ").append(note).append('\n');
            return b.toString().trim();
        }
    }

    public Db(Context c) {
        super(c.getApplicationContext(), "memo.db", null, 8);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE memo (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, number TEXT, digits TEXT,"
                + " name TEXT, deal TEXT, want TEXT, budget TEXT, note TEXT, kind TEXT, dur INTEGER, rec TEXT, cat TEXT, size TEXT, movein TEXT, nextcall TEXT, talk TEXT, head TEXT, nextdate TEXT)");
        db.execSQL("CREATE INDEX memo_digits ON memo(digits)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        if (oldV < 2) db.execSQL("ALTER TABLE memo ADD COLUMN rec TEXT");
        if (oldV < 3) db.execSQL("ALTER TABLE memo ADD COLUMN cat TEXT");
        if (oldV < 6) db.execSQL("ALTER TABLE memo ADD COLUMN talk TEXT");
        if (oldV < 7) db.execSQL("ALTER TABLE memo ADD COLUMN head TEXT");
        if (oldV < 8) db.execSQL("ALTER TABLE memo ADD COLUMN nextdate TEXT");
        if (oldV < 5) {
            db.execSQL("ALTER TABLE memo ADD COLUMN size TEXT");
            db.execSQL("ALTER TABLE memo ADD COLUMN movein TEXT");
            db.execSQL("ALTER TABLE memo ADD COLUMN nextcall TEXT");
        }
        if (oldV < 4) {
            db.execSQL("UPDATE memo SET cat='집 찾는 손님' WHERE cat='손님 문의'");
            db.execSQL("UPDATE memo SET cat='집 내놓는 분' WHERE cat='매물 접수'");
        }
    }

    /** 찾은 녹음 파일 주소를 메모에 적어 둬요. */
    public void setRec(long id, String rec) {
        ContentValues v = new ContentValues();
        v.put("rec", rec);
        getWritableDatabase().update("memo", v, "id=?", new String[]{String.valueOf(id)});
    }

    /** 번호에서 숫자만 남겨요. +82 10... 과 010... 을 같은 번호로 봐요. */
    public static String digits(String number) {
        if (number == null) return "";
        String d = number.replaceAll("[^0-9]", "");
        if (d.startsWith("82") && d.length() >= 11) d = "0" + d.substring(2);
        return d;
    }

    public long insert(Memo m) {
        return getWritableDatabase().insert("memo", null, values(m));
    }

    public void update(Memo m) {
        getWritableDatabase().update("memo", values(m), "id=?", new String[]{String.valueOf(m.id)});
    }

    private static ContentValues values(Memo m) {
        ContentValues v = new ContentValues();
        v.put("ts", m.ts);
        v.put("number", m.number);
        v.put("digits", digits(m.number));
        v.put("name", m.name);
        v.put("deal", m.deal);
        v.put("want", m.want);
        v.put("budget", m.budget);
        v.put("note", m.note);
        v.put("kind", m.kind);
        v.put("dur", m.dur);
        v.put("rec", m.rec);
        v.put("cat", m.cat);
        v.put("size", m.size);
        v.put("movein", m.movein);
        v.put("nextcall", m.nextcall);
        v.put("talk", m.talk);
        v.put("head", m.head);
        v.put("nextdate", m.nextdate);
        return v;
    }

    /** 같은 번호인데 이름이 비어 있는 다른 메모에도 이름을 넣어요. */
    public void nameSameNumber(String number, String name) {
        String d = digits(number);
        if (d.isEmpty() || name.isEmpty()) return;
        ContentValues v = new ContentValues();
        v.put("name", name);
        getWritableDatabase().update("memo", v, "digits=? AND (name IS NULL OR name='')", new String[]{d});
    }

    public void delete(long id) {
        getWritableDatabase().delete("memo", "id=?", new String[]{String.valueOf(id)});
    }

    public List<Memo> byNumber(String number, int limit) {
        String d = digits(number);
        if (d.isEmpty()) return new ArrayList<>();
        return read(getReadableDatabase().query("memo", null, "digits=?", new String[]{d},
                null, null, "ts DESC", String.valueOf(limit)));
    }

    public List<Memo> search(String q, int limit) {
        return search(q, "", limit);
    }

    /** cat이 비어 있으면 전부, 아니면 그 분류만 찾아요. */
    public List<Memo> search(String q, String cat, int limit) {
        SQLiteDatabase db = getReadableDatabase();
        StringBuilder where = new StringBuilder("1=1");
        List<String> args = new ArrayList<>();
        if (cat != null && !cat.isEmpty()) {
            where.append(" AND cat=?");
            args.add(cat);
        }
        if (q != null && !q.trim().isEmpty()) {
            String like = "%" + q.trim() + "%";
            where.append(" AND (number LIKE ? OR digits LIKE ? OR name LIKE ? OR deal LIKE ? OR want LIKE ?"
                    + " OR budget LIKE ? OR note LIKE ? OR head LIKE ?)");
            for (int i = 0; i < 8; i++) args.add(like);
        }
        return read(db.query("memo", null, where.toString(), args.toArray(new String[0]),
                null, null, "ts DESC", String.valueOf(limit)));
    }

    public int count() {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM memo", null);
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    public int countSince(long ts) {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM memo WHERE ts>=?",
                new String[]{String.valueOf(ts)});
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    private static List<Memo> read(Cursor c) {
        List<Memo> out = new ArrayList<>();
        try {
            while (c.moveToNext()) {
                Memo m = new Memo();
                m.id = c.getLong(c.getColumnIndexOrThrow("id"));
                m.ts = c.getLong(c.getColumnIndexOrThrow("ts"));
                m.number = s(c, "number");
                m.name = s(c, "name");
                m.deal = s(c, "deal");
                m.want = s(c, "want");
                m.budget = s(c, "budget");
                m.note = s(c, "note");
                m.kind = s(c, "kind");
                m.rec = s(c, "rec");
                m.cat = s(c, "cat");
                m.size = s(c, "size");
                m.movein = s(c, "movein");
                m.nextcall = s(c, "nextcall");
                m.talk = s(c, "talk");
                m.head = s(c, "head");
                m.nextdate = s(c, "nextdate");
                m.dur = c.getLong(c.getColumnIndexOrThrow("dur"));
                out.add(m);
            }
        } finally {
            c.close();
        }
        return out;
    }

    private static String s(Cursor c, String col) {
        String v = c.getString(c.getColumnIndexOrThrow(col));
        return v == null ? "" : v;
    }

    /** 엑셀에서 열 수 있는 글(CSV) */
    public String csv() {
        return csv("");
    }

    public String csv(String cat) {
        StringBuilder b = new StringBuilder("날짜,분류,번호,이름,통화,통화시간(초),거래,찾는 곳·내놓는 곳,예산·가격,크기,입주,다음 연락,내용\n");
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREAN);
        for (Memo m : search("", cat, 100000)) {
            b.append(q(f.format(new Date(m.ts)))).append(',').append(q(m.cat)).append(',')
                    .append(q(m.number)).append(',')
                    .append(q(m.name)).append(',').append(q(m.kind)).append(',').append(m.dur).append(',')
                    .append(q(m.deal)).append(',').append(q(m.want)).append(',')
                    .append(q(m.budget)).append(',').append(q(m.size)).append(',').append(q(m.movein)).append(',')
                    .append(q(m.nextcall)).append(',').append(q(m.note)).append('\n');
        }
        return b.toString();
    }

    private static String q(String s) {
        return "\"" + s.replace("\"", "\"\"").replace("\n", " ") + "\"";
    }
}
