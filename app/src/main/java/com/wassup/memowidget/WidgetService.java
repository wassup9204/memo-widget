package com.wassup.memowidget;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;
import java.util.List;

/** 위젯 목록의 각 줄을 만듦. */
public class WidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext());
    }

    static class Factory implements RemoteViewsFactory {
        private final Context c;
        private List<Task> items = new ArrayList<>();

        Factory(Context c) {
            this.c = c;
        }

        @Override public void onCreate() {}

        @Override
        public void onDataSetChanged() {
            items = Store.pending(Store.load(c));
        }

        @Override public void onDestroy() {}

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public RemoteViews getViewAt(int pos) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_item);
            if (pos >= items.size()) return v;
            Task t = items.get(pos);
            v.setTextViewText(R.id.i_mg, t.mgmt.isEmpty() ? "번호없음" : t.mgmt);
            v.setTextViewText(R.id.i_bld, t.building.isEmpty() ? t.type : t.building);
            v.setViewVisibility(R.id.i_tag, t.urgent ? View.VISIBLE : View.GONE);

            StringBuilder sub = new StringBuilder();
            if (!t.phone.isEmpty()) sub.append(t.phone);
            if (!t.wish.isEmpty()) sub.append(sub.length() > 0 ? " · " : "").append(t.wish);
            if (sub.length() == 0) sub.append(t.type);
            v.setTextViewText(R.id.i_sub, sub.toString());

            v.setTextViewText(R.id.i_memo, t.raw);

            // 가장 최근 기록
            Task.Note last = t.lastNote();
            if (last != null) {
                v.setViewVisibility(R.id.i_log, View.VISIBLE);
                v.setTextViewText(R.id.i_log, "↳ " + Task.noteTime(last.t) + "  " + last.text);
            } else {
                v.setViewVisibility(R.id.i_log, View.GONE);
            }
            fill(v, R.id.i_note, "note", t.id);
            v.setViewVisibility(R.id.i_call, t.firstPhoneDigits().isEmpty() ? View.GONE : View.VISIBLE);
            fill(v, R.id.i_call, "call", t.id);
            fill(v, R.id.i_done, "done", t.id);
            fill(v, R.id.i_row, "open", t.id);
            return v;
        }

        private static void fill(RemoteViews v, int viewId, String act, String taskId) {
            Intent i = new Intent();
            i.putExtra("act", act);
            i.putExtra("id", taskId);
            v.setOnClickFillInIntent(viewId, i);
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public boolean hasStableIds() { return false; }
    }
}
