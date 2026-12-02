package com.wassup.memowidget;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 메모 한 건. */
public class Task {
    public String id = "", raw = "", mgmt = "", building = "", phone = "", kind = "",
            type = "", wish = "", note = "", result = "";
    public boolean urgent, done;
    /** 종류: "" = 일정 메모, "todo" = 일반 할 일 */
    public String cat = "";
    /** 할 일 내용 (할 일일 때만) */
    public String title = "";
    public long created, doneAt;
    /** 마지막으로 바뀐 시각 (동기화용) */
    public long updated;
    /** 통화·진행 기록. 오래된 것 → 최근 순으로 저장. */
    public List<Note> notes = new ArrayList<>();

    public static class Note {
        public long t;
        public String text = "";
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id).put("raw", raw).put("mgmt", mgmt).put("building", building)
                    .put("phone", phone).put("kind", kind).put("type", type).put("wish", wish)
                    .put("note", note).put("result", result).put("urgent", urgent)
                    .put("done", done).put("created", created).put("doneAt", doneAt)
                    .put("cat", cat).put("title", title).put("updated", updated);
            JSONArray a = new JSONArray();
            for (Note n : notes) a.put(new JSONObject().put("t", n.t).put("text", n.text));
            o.put("notes", a);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static Task fromJson(JSONObject o) {
        Task t = new Task();
        t.id = o.optString("id");
        t.raw = o.optString("raw");
        t.mgmt = o.optString("mgmt");
        t.building = o.optString("building");
        t.phone = o.optString("phone");
        t.kind = o.optString("kind");
        t.type = o.optString("type");
        t.wish = o.optString("wish");
        t.note = o.optString("note");
        t.result = o.optString("result");
        t.urgent = o.optBoolean("urgent");
        t.done = o.optBoolean("done");
        t.created = o.optLong("created");
        t.doneAt = o.optLong("doneAt");
        t.cat = o.optString("cat");
        t.title = o.optString("title");
        t.updated = o.optLong("updated");
        JSONArray a = o.optJSONArray("notes");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject n = a.optJSONObject(i);
                if (n == null) continue;
                Note x = new Note();
                x.t = n.optLong("t");
                x.text = n.optString("text");
                t.notes.add(x);
            }
        }
        return t;
    }

    public Task copy() {
        return fromJson(toJson());
    }

    /**
     * 다른 Task의 내용을 이 객체에 덮어씀 (객체는 그대로 유지).
     * 앱 화면이 목록을 새로 불러와도, 열려 있는 입력창이 잡고 있는 객체가 계속 목록 안에 있도록.
     */
    public void copyFrom(Task o) {
        raw = o.raw; mgmt = o.mgmt; building = o.building; phone = o.phone; kind = o.kind;
        type = o.type; wish = o.wish; note = o.note; result = o.result; urgent = o.urgent; done = o.done;
        cat = o.cat; title = o.title; created = o.created; doneAt = o.doneAt; updated = o.updated;
        java.util.Map<Long, Note> old = new java.util.HashMap<>();
        for (Note n : notes) old.put(n.t, n);
        List<Note> list = new ArrayList<>();
        for (Note n : o.notes) {
            Note e = old.get(n.t);
            if (e != null) {
                e.text = n.text;
                list.add(e);
            } else {
                list.add(n);
            }
        }
        notes = list;
    }

    public boolean isTodo() {
        return "todo".equals(cat);
    }

    /** 화면·알림에 쓸 짧은 이름. */
    public String label() {
        if (isTodo()) return title;
        return mgmt.isEmpty() ? building : mgmt;
    }

    public Note lastNote() {
        return notes.isEmpty() ? null : notes.get(notes.size() - 1);
    }

    public static long dayStart(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static String noteTime(long ms) {
        boolean today = dayStart(ms) == dayStart(System.currentTimeMillis());
        return new SimpleDateFormat(today ? "'오늘' HH:mm" : "M/d HH:mm", Locale.KOREA).format(new Date(ms));
    }

    /** 첫 번째 연락처의 숫자만. */
    public String firstPhoneDigits() {
        String p = phone.split(",")[0];
        return p.replaceAll("\\D", "");
    }
}
