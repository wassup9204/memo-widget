package com.wassup.memowidget;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 휴대폰 안(SharedPreferences)에 메모 목록을 저장.
 * 저장할 때 바뀐 항목을 골라 동기화 대기열에 넣고, 위젯을 갱신하고, (로그인돼 있으면) 동기화를 시작.
 */
public class Store {
    private static final String PREF = "memo_store";
    private static final String KEY = "tasks";
    static final Object LOCK = new Object();

    public static List<Task> load(Context c) {
        synchronized (LOCK) {
            return parse(c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "[]"));
        }
    }

    private static List<Task> parse(String json) {
        List<Task> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) out.add(Task.fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) {
        }
        return out;
    }

    /** 사용자가 바꾼 내용 저장. 바뀐 항목은 updated 시각을 찍고 동기화 대기열에 넣음. */
    public static void save(Context c, List<Task> list) {
        synchronized (LOCK) {
            Map<String, String> old = new HashMap<>();
            for (Task t : load(c)) old.put(t.id, bare(t));
            long now = System.currentTimeMillis();
            Set<String> changed = new HashSet<>();
            Set<String> ids = new HashSet<>();
            for (Task t : list) {
                ids.add(t.id);
                if (!bare(t).equals(old.get(t.id))) {
                    t.updated = now;
                    changed.add(t.id);
                }
            }
            Set<String> removed = new HashSet<>();
            for (String id : old.keySet()) if (!ids.contains(id)) removed.add(id);
            writeRaw(c, list);
            Sync.queue(c, changed, removed);
        }
        MemoWidget.updateAll(c);
        Sync.syncAsync(c);
    }

    /** 동기화가 받아온 목록을 그대로 저장 (대기열에 넣지 않음). */
    static void writeRaw(Context c, List<Task> list) {
        JSONArray a = new JSONArray();
        for (Task t : list) a.put(t.toJson());
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, a.toString()).commit();
    }

    /** updated를 뺀 내용 비교용 문자열. */
    static String bare(Task t) {
        JSONObject o = t.toJson();
        o.remove("updated");
        return o.toString();
    }

    /** 일정: 긴급 먼저, 그다음 접수 순. */
    public static List<Task> pending(List<Task> all) {
        return pendingOf(all, false);
    }

    /** todo=false → 일정 메모, todo=true → 할 일. 긴급 먼저, 그다음 추가한 순서. */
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
