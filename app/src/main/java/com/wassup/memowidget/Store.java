package com.wassup.memowidget;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** 휴대폰 안(SharedPreferences)에 메모 목록을 저장. 저장할 때마다 위젯도 갱신. */
public class Store {
    private static final String PREF = "memo_store";
    private static final String KEY = "tasks";

    public static List<Task> load(Context c) {
        List<Task> out = new ArrayList<>();
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        try {
            JSONArray a = new JSONArray(p.getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Task.fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void save(Context c, List<Task> list) {
        JSONArray a = new JSONArray();
        for (Task t : list) a.put(t.toJson());
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, a.toString()).commit();
        MemoWidget.updateAll(c);
    }

    /** 일정: 긴급 먼저, 그다음 접수 순. */
    public static List<Task> pending(List<Task> all) {
        return pendingOf(all, false);
    }

    /** todo=false → 일정 메모, todo=true → 할 일 (추가한 순서대로). */
    public static List<Task> pendingOf(List<Task> all, boolean todo) {
        List<Task> out = new ArrayList<>();
        for (Task t : all) if (!t.done && t.isTodo() == todo) out.add(t);
        out.sort((a, b) -> {
            if (a.urgent != b.urgent) return a.urgent ? -1 : 1;
            return Long.compare(a.created, b.created);
        });
        return out;
    }

    /** 완료: 최근 완료가 위로. */
    public static List<Task> done(List<Task> all) {
        List<Task> out = new ArrayList<>();
        for (Task t : all) if (t.done) out.add(t);
        out.sort((a, b) -> Long.compare(b.doneAt, a.doneAt));
        return out;
    }

    public static Task find(List<Task> all, String id) {
        if (id == null) return null;
        for (Task t : all) if (id.equals(t.id)) return t;
        return null;
    }
}
