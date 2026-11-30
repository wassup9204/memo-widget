package com.wassup.memowidget;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Firebase(로그인 + Firestore)와 메모 목록을 맞춤. SDK 없이 HTTPS로 직접 호출.
 * 저장 위치: users/{uid}/tasks/{taskId}  →  { json: "Task JSON", updated: 숫자, deleted: 참/거짓, srv: 서버 시각 }
 * 규칙: 휴대폰에서 바꾼 것(대기열)을 먼저 올리고, 그다음 서버에서 바뀐 것만 받아 휴대폰 목록에 반영.
 */
public class Sync {
    private static final String PREF = "sync";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean running = false, again = false;

    /** 동기화로 목록이 바뀌었을 때 알려줄 곳 (앱 화면). 메인 스레드에서 호출. */
    public static Runnable listener;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static boolean loggedIn(Context c) {
        return Config.ready() && prefs(c).getString("refresh", null) != null;
    }

    public static String email(Context c) {
        return prefs(c).getString("email", "");
    }

    public static long lastSync(Context c) {
        return prefs(c).getLong("last", 0);
    }

    public static String lastError(Context c) {
        return prefs(c).getString("err", "");
    }

    // ---------------- 대기열 ----------------

    static void queue(Context c, Set<String> changed, Set<String> removed) {
        if (!loggedIn(c) || (changed.isEmpty() && removed.isEmpty())) return;
        Set<String> dirty = getSet(c, "dirty"), del = getSet(c, "deleted");
        dirty.addAll(changed);
        del.addAll(removed);
        dirty.removeAll(removed);
        putSet(c, "dirty", dirty);
        putSet(c, "deleted", del);
    }

    private static Set<String> getSet(Context c, String k) {
        return new HashSet<>(prefs(c).getStringSet(k, new HashSet<>()));
    }

    private static void putSet(Context c, String k, Set<String> v) {
        prefs(c).edit().putStringSet(k, new HashSet<>(v)).commit();
    }

    // ---------------- 로그인 ----------------

    /** 로그인(또는 가입). 성공하면 휴대폰에 있던 메모를 모두 올릴 대기열에 넣음. 실패하면 한국어 메시지로 예외. */
    public static void signIn(Context c, String email, String pw, boolean signUp) throws Exception {
        if (!Config.ready()) throw new Exception("아직 Firebase 연결 정보가 앱에 들어가지 않았어요.");
        JSONObject body = new JSONObject().put("email", email).put("password", pw).put("returnSecureToken", true);
        String url = "https://identitytoolkit.googleapis.com/v1/accounts:"
                + (signUp ? "signUp" : "signInWithPassword") + "?key=" + Config.API_KEY;
        JSONObject r = request("POST", url, null, body.toString(), "application/json");
        saveTokens(c, r.getString("idToken"), r.getString("refreshToken"), r.optString("expiresIn", "3600"));
        prefs(c).edit().putString("uid", r.getString("localId")).putString("email", email).remove("err").commit();
        Set<String> all = new HashSet<>();
        for (Task t : Store.load(c)) all.add(t.id);
        queue(c, all, new HashSet<>());
        schedule(c);
    }

    public static void signOut(Context c) {
        prefs(c).edit().clear().commit();
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js != null) js.cancel(SyncJob.ID);
    }

    private static void saveTokens(Context c, String id, String refresh, String expiresIn) {
        long exp = System.currentTimeMillis() + (Long.parseLong(expiresIn) - 120) * 1000L;
        prefs(c).edit().putString("id", id).putString("refresh", refresh).putLong("exp", exp).commit();
    }

    private static String token(Context c) throws Exception {
        SharedPreferences p = prefs(c);
        if (p.getString("id", null) != null && System.currentTimeMillis() < p.getLong("exp", 0)) return p.getString("id", null);
        String form = "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(p.getString("refresh", ""), "UTF-8");
        JSONObject r = request("POST", "https://securetoken.googleapis.com/v1/token?key=" + Config.API_KEY,
                null, form, "application/x-www-form-urlencoded");
        saveTokens(c, r.getString("id_token"), r.getString("refresh_token"), r.optString("expires_in", "3600"));
        return r.getString("id_token");
    }

    // ---------------- 동기화 ----------------

    /** 백그라운드에서 동기화. 이미 도는 중이면 끝난 뒤 한 번 더. */
    public static void syncAsync(Context ctx) {
        final Context c = ctx.getApplicationContext();
        if (!loggedIn(c)) return;
        synchronized (Sync.class) {
            if (running) {
                again = true;
                return;
            }
            running = true;
        }
        new Thread(() -> {
            boolean changed = false;
            while (true) {
                try {
                    changed |= syncNow(c);
                } catch (Throwable ignored) {
                }
                synchronized (Sync.class) {
                    if (!again) {
                        running = false;
                        break;
                    }
                    again = false;
                }
            }
            if (changed) {
                try {
                    MemoWidget.updateAll(c);
                } catch (Throwable ignored) {
                }
                MAIN.post(() -> {
                    try {
                        if (listener != null) listener.run();
                    } catch (Throwable ignored) {
                    }
                });
            }
        }).start();
    }

    /**
     * 한 번 동기화. 휴대폰 목록이 바뀌었으면 true.
     * 서버 문서마다 srv(서버 기록 시각)가 있어서, 마지막으로 받은 시각 이후에 바뀐 문서만 받아옴.
     * 지운 항목은 문서를 없애지 않고 deleted=true 표시를 남겨서 다른 기기도 지운 걸 알 수 있게 함.
     * 하루 한 번(또는 처음)은 전체를 받아 어긋난 게 없게 맞춤.
     */
    public static boolean syncNow(Context c) throws Exception {
        if (!loggedIn(c)) return false;
        try {
            String tok = token(c);
            String root = "projects/" + Config.PROJECT_ID + "/databases/(default)/documents";
            String userPath = root + "/users/" + prefs(c).getString("uid", "");
            String api = "https://firestore.googleapis.com/v1/";

            // 1) 바뀐 것·지운 것 올리기 (한 번에 묶어서)
            Set<String> dirty = getSet(c, "dirty"), del = getSet(c, "deleted");
            if (!dirty.isEmpty() || !del.isEmpty()) {
                List<Task> local = Store.load(c);
                JSONArray writes = new JSONArray();
                for (String id : del) writes.put(write(userPath, id, null));
                for (String id : dirty) {
                    Task t = Store.find(local, id);
                    if (t != null) writes.put(write(userPath, id, t));
                }
                for (int i = 0; i < writes.length(); i += 400) {
                    JSONArray part = new JSONArray();
                    for (int k = i; k < Math.min(i + 400, writes.length()); k++) part.put(writes.get(k));
                    request("POST", api + root + ":commit", tok, new JSONObject().put("writes", part).toString(), "application/json");
                }
                Set<String> d2 = getSet(c, "dirty"), x2 = getSet(c, "deleted");
                d2.removeAll(dirty);
                x2.removeAll(del);
                putSet(c, "dirty", d2);
                putSet(c, "deleted", x2);
            }

            // 2) 받아오기: 전체 또는 바뀐 것만
            String lastSrv = prefs(c).getString("srv", "");
            boolean full = lastSrv.isEmpty() || System.currentTimeMillis() - prefs(c).getLong("full", 0) > 24 * 3600 * 1000L;
            List<JSONObject> docs = new ArrayList<>();
            if (full) {
                String pageToken = null;
                do {
                    String url = api + userPath + "/tasks?pageSize=300"
                            + (pageToken != null ? "&pageToken=" + URLEncoder.encode(pageToken, "UTF-8") : "");
                    JSONObject r = request("GET", url, tok, null, null);
                    JSONArray arr = r.optJSONArray("documents");
                    if (arr != null) for (int i = 0; i < arr.length(); i++) docs.add(arr.getJSONObject(i));
                    pageToken = r.optString("nextPageToken", null);
                    if (pageToken != null && pageToken.isEmpty()) pageToken = null;
                } while (pageToken != null);
            } else {
                // 2분 겹쳐서 받음 (같은 시각 근처에 쓰인 것을 놓치지 않도록)
                String from = Instant.parse(lastSrv).minusSeconds(120).toString();
                JSONObject q = new JSONObject().put("structuredQuery", new JSONObject()
                        .put("from", new JSONArray().put(new JSONObject().put("collectionId", "tasks")))
                        .put("where", new JSONObject().put("fieldFilter", new JSONObject()
                                .put("field", new JSONObject().put("fieldPath", "srv"))
                                .put("op", "GREATER_THAN")
                                .put("value", new JSONObject().put("timestampValue", from)))));
                JSONArray res = requestArray(api + userPath + ":runQuery", tok, q.toString());
                for (int i = 0; i < res.length(); i++) {
                    JSONObject d = res.getJSONObject(i).optJSONObject("document");
                    if (d != null) docs.add(d);
                }
            }

            // 3) 휴대폰 목록에 반영 (그 사이 휴대폰에서 바뀐 건 휴대폰 것을 유지)
            String maxSrv = lastSrv;
            boolean changed;
            synchronized (Store.LOCK) {
                List<Task> local = Store.load(c);
                Set<String> dNow = getSet(c, "dirty"), xNow = getSet(c, "deleted");
                java.util.LinkedHashMap<String, Task> map = new java.util.LinkedHashMap<>();
                if (!full) for (Task t : local) map.put(t.id, t);
                for (JSONObject d : docs) {
                    String name = d.optString("name");
                    String id = name.substring(name.lastIndexOf('/') + 1);
                    JSONObject f = d.optJSONObject("fields");
                    if (f == null) continue;
                    JSONObject srv = f.optJSONObject("srv");
                    if (srv != null) {
                        String ts = srv.optString("timestampValue");
                        if (!ts.isEmpty() && (maxSrv.isEmpty() || Instant.parse(ts).isAfter(Instant.parse(maxSrv)))) maxSrv = ts;
                    }
                    if (dNow.contains(id) || xNow.contains(id)) continue;
                    boolean gone = f.optJSONObject("deleted") != null && f.getJSONObject("deleted").optBoolean("booleanValue");
                    JSONObject js = f.optJSONObject("json");
                    if (gone || js == null || js.optString("stringValue").isEmpty()) {
                        map.remove(id);
                        continue;
                    }
                    try {
                        map.put(id, Task.fromJson(new JSONObject(js.getString("stringValue"))));
                    } catch (Exception ignored) {
                    }
                }
                // 전체 받기일 때: 휴대폰에서만 바뀐(아직 못 올린) 것은 유지
                if (full) for (Task t : local) if (dNow.contains(t.id)) map.put(t.id, t);
                List<Task> merged = new ArrayList<>(map.values());
                changed = !sameContent(local, merged);
                if (changed) Store.writeRaw(c, merged);
            }
            SharedPreferences.Editor ed = prefs(c).edit().putLong("last", System.currentTimeMillis()).remove("err");
            if (!maxSrv.isEmpty()) ed.putString("srv", maxSrv);
            if (full) ed.putLong("full", System.currentTimeMillis());
            ed.commit();
            return changed;
        } catch (Exception e) {
            prefs(c).edit().putString("err", e.getMessage() == null ? "연결 실패" : e.getMessage()).commit();
            throw e;
        }
    }

    /** 문서 하나 쓰기(서버 시각 srv 자동 기록). t == null 이면 '지움' 표시. */
    private static JSONObject write(String userPath, String id, Task t) throws Exception {
        JSONObject fields = new JSONObject();
        if (t == null) {
            fields.put("deleted", new JSONObject().put("booleanValue", true))
                    .put("json", new JSONObject().put("stringValue", ""))
                    .put("updated", new JSONObject().put("integerValue", String.valueOf(System.currentTimeMillis())));
        } else {
            fields.put("deleted", new JSONObject().put("booleanValue", false))
                    .put("json", new JSONObject().put("stringValue", t.toJson().toString()))
                    .put("updated", new JSONObject().put("integerValue", String.valueOf(t.updated)));
        }
        return new JSONObject()
                .put("update", new JSONObject().put("name", userPath + "/tasks/" + id).put("fields", fields))
                .put("updateTransforms", new JSONArray().put(new JSONObject()
                        .put("fieldPath", "srv").put("setToServerValue", "REQUEST_TIME")));
    }

    private static boolean sameContent(List<Task> a, List<Task> b) {
        if (a.size() != b.size()) return false;
        Set<String> x = new HashSet<>(), y = new HashSet<>();
        for (Task t : a) x.add(t.toJson().toString());
        for (Task t : b) y.add(t.toJson().toString());
        return x.equals(y);
    }

    /** 15분마다 동기화(위젯이 PC에서 바꾼 내용을 받아오도록). */
    public static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == SyncJob.ID) return;
        js.schedule(new JobInfo.Builder(SyncJob.ID, new ComponentName(c, SyncJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build());
    }

    // ---------------- HTTP ----------------

    static class HttpError extends Exception {
        final int code;

        HttpError(int code, String msg) {
            super(msg);
            this.code = code;
        }
    }

    private static JSONArray requestArray(String url, String bearer, String body) throws Exception {
        String text = raw("POST", url, bearer, body, "application/json");
        return text.trim().isEmpty() ? new JSONArray() : new JSONArray(text);
    }

    private static JSONObject request(String method, String url, String bearer, String body, String type) throws Exception {
        String text = raw(method, url, bearer, body, type);
        return text.trim().isEmpty() ? new JSONObject() : new JSONObject(text);
    }

    private static String raw(String method, String url, String bearer, String body, String type) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(10000);
        h.setReadTimeout(15000);
        if ("PATCH".equals(method)) {   // HttpURLConnection은 PATCH를 못 보내서 구글 API의 대체 방식 사용
            h.setRequestMethod("POST");
            h.setRequestProperty("X-HTTP-Method-Override", "PATCH");
        } else {
            h.setRequestMethod(method);
        }
        if (bearer != null) h.setRequestProperty("Authorization", "Bearer " + bearer);
        if (body != null) {
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", type + "; charset=UTF-8");
            try (OutputStream o = h.getOutputStream()) {
                o.write(body.getBytes("UTF-8"));
            }
        }
        int code = h.getResponseCode();
        InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream();
        String text = in == null ? "" : readAll(in);
        if (code >= 400) throw new HttpError(code, friendly(code, text));
        return text;
    }

    private static String friendly(int code, String text) {
        String m = text;
        try {
            m = new JSONObject(text).getJSONObject("error").optString("message", text);
        } catch (Exception ignored) {
        }
        if (m.contains("EMAIL_EXISTS")) return "이미 가입된 이메일이에요. '로그인'을 눌러 주세요.";
        if (m.contains("INVALID_LOGIN_CREDENTIALS") || m.contains("INVALID_PASSWORD") || m.contains("EMAIL_NOT_FOUND"))
            return "이메일 또는 비밀번호가 맞지 않아요.";
        if (m.contains("WEAK_PASSWORD")) return "비밀번호는 6자 이상이어야 해요.";
        if (m.contains("INVALID_EMAIL")) return "이메일 형식이 올바르지 않아요.";
        if (m.contains("TOO_MANY_ATTEMPTS")) return "시도가 너무 많아요. 잠시 후 다시 해 주세요.";
        if (code == 403 || m.contains("PERMISSION_DENIED")) return "저장소 접근이 거부됐어요. Firestore 보안 규칙을 확인해 주세요.";
        if (m.contains("OPERATION_NOT_ALLOWED")) return "Firebase에서 이메일/비밀번호 로그인이 꺼져 있어요.";
        return "오류 (" + code + "): " + m;
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }
}
