package com.wassup.memowidget;

import org.json.JSONException;
import org.json.JSONObject;

/** 메모 한 건. */
public class Task {
    public String id = "", raw = "", mgmt = "", building = "", phone = "", kind = "",
            type = "", wish = "", note = "", result = "";
    public boolean urgent, done;
    public long created, doneAt;

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id).put("raw", raw).put("mgmt", mgmt).put("building", building)
                    .put("phone", phone).put("kind", kind).put("type", type).put("wish", wish)
                    .put("note", note).put("result", result).put("urgent", urgent)
                    .put("done", done).put("created", created).put("doneAt", doneAt);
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
        return t;
    }

    public Task copy() {
        return fromJson(toJson());
    }

    /** 첫 번째 연락처의 숫자만. */
    public String firstPhoneDigits() {
        String p = phone.split(",")[0];
        return p.replaceAll("\\D", "");
    }
}
