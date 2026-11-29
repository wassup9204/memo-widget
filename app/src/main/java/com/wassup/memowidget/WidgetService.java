package com.wassup.memowidget;

import android.appwidget.AppWidgetManager;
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
        int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        return new Factory(getApplicationContext(), id);
    }

    static class Factory implements RemoteViewsFactory {
        private final Context c;
        private final int widgetId;
        private List<Task> items = new ArrayList<>();
        private boolean todoTab = false;

        Factory(Context c, int widgetId) {
            this.c = c;
            this.widgetId = widgetId;
        }

        @Override public void onCreate() {}

        @Override
        public void onDataSetChanged() {
            todoTab = MemoWidget.getTab(c, widgetId) == 1;
            items = Store.pendingOf(Store.load(c), todoTab);
        }

        @Override public void onDestroy() {}

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public RemoteViews getViewAt(int pos) {
            if (pos >= items.size()) return new RemoteViews(c.getPackageName(), R.layout.widget_item);
            Task t = items.get(pos);
            if (t.isTodo()) return todoView(t);
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_item);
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

        private RemoteViews todoView(Task t) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_todo_item);
            v.setTextViewText(R.id.t_title, t.title);
            v.setViewVisibility(R.id.t_tag, t.urgent ? View.VISIBLE : View.GONE);
            v.setTextColor(R.id.t_check, t.urgent ? 0xFFFF6B93 : 0xFF9D8CFF);
            Task.Note last = t.lastNote();
            if (last != null) {
                v.setViewVisibility(R.id.t_log, View.VISIBLE);
                v.setTextViewText(R.id.t_log, "↳ " + Task.noteTime(last.t) + "  " + last.text);
            } else {
                v.setViewVisibility(R.id.t_log, View.GONE);
            }
            fill(v, R.id.t_check, "done", t.id);
            fill(v, R.id.t_note, "note", t.id);
            fill(v, R.id.t_row, "open", t.id);
            return v;
        }

        private static void fill(RemoteViews v, int viewId, String act, String taskId) {
            Intent i = new Intent();
            i.putExtra("act", act);
            i.putExtra("id", taskId);
            v.setOnClickFillInIntent(viewId, i);
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public boolean hasStableIds() { return false; }
    }
}
