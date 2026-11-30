package com.wassup.memowidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import java.util.List;

/** 홈 화면 위젯: [일정] [할 일] 탭 + 목록. 탭은 위젯마다 따로 기억. */
public class MemoWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.wassup.memowidget.REFRESH";
    static final String ACTION_TAB = "com.wassup.memowidget.TAB";
    static final String PREF = "widget_prefs";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c, id));
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (ACTION_TAB.equals(a)) {
            int id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
            if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return;
            setTab(c, id, i.getIntExtra("tab", 0));
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            m.updateAppWidget(id, build(c, id));
            m.notifyAppWidgetViewDataChanged(new int[]{id}, R.id.list);
        } else if (ACTION_REFRESH.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            // ↻ 버튼, 또는 앱이 업데이트된 직후: 위젯을 다시 연결하고, 로그인돼 있으면 서버와 맞춤
            updateAll(c);
            if (Sync.loggedIn(c)) {
                final PendingResult pr = goAsync();
                final Context app = c.getApplicationContext();
                new Thread(() -> {
                    try {
                        Sync.syncNow(app);
                        updateAll(app);
                    } catch (Throwable ignored) {
                    }
                    pr.finish();
                }).start();
            }
        }
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        for (int id : ids) c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove("tab_" + id).apply();
    }

    static int getTab(Context c, int id) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt("tab_" + id, 0);
    }

    static void setTab(Context c, int id, int tab) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt("tab_" + id, tab).commit();
    }

    public static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, MemoWidget.class));
        if (ids == null || ids.length == 0) return;
        for (int id : ids) m.updateAppWidget(id, build(c, id));
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }

    static RemoteViews build(Context c, int widgetId) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget);
        int tab = getTab(c, widgetId);
        List<Task> all = Store.load(c);
        List<Task> sched = Store.pendingOf(all, false), todos = Store.pendingOf(all, true);
        int urgent = 0;
        for (Task t : (tab == 1 ? todos : sched)) if (t.urgent) urgent++;

        // 탭 모양
        rv.setTextViewText(R.id.w_tab_s, "일정 " + sched.size());
        rv.setTextViewText(R.id.w_tab_t, "할 일 " + todos.size());
        rv.setInt(R.id.w_tab_s, "setBackgroundResource", tab == 0 ? R.drawable.w_tab_on : R.drawable.w_tab_off);
        rv.setTextColor(R.id.w_tab_s, tab == 0 ? 0xFF1A1A1A : 0xFFFFFFFF);
        rv.setInt(R.id.w_tab_t, "setBackgroundResource", tab == 1 ? R.drawable.w_tab_on_todo : R.drawable.w_tab_off);
        rv.setTextColor(R.id.w_tab_t, tab == 1 ? 0xFF1A1A1A : 0xFFFFFFFF);

        if (urgent > 0) {
            rv.setViewVisibility(R.id.w_sub, View.VISIBLE);
            rv.setTextViewText(R.id.w_sub, "긴급 " + urgent + "건");
        } else {
            rv.setViewVisibility(R.id.w_sub, View.GONE);
        }
        rv.setTextViewText(R.id.empty, tab == 0 ? "처리할 일정 메모가 없어요" : "할 일이 없어요");

        // 탭 누르기
        for (int k = 0; k < 2; k++) {
            Intent ti = new Intent(c, MemoWidget.class).setAction(ACTION_TAB)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .putExtra("tab", k)
                    .setData(Uri.parse("memowidget://tab/" + widgetId + "/" + k));
            PendingIntent pi = PendingIntent.getBroadcast(c, widgetId * 10 + k, ti,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            rv.setOnClickPendingIntent(k == 0 ? R.id.w_tab_s : R.id.w_tab_t, pi);
        }

        // 목록
        Intent svc = new Intent(c, WidgetService.class);
        svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
        rv.setRemoteAdapter(R.id.list, svc);
        rv.setEmptyView(R.id.list, R.id.empty);

        int mutable = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        // 버튼마다 항상 새로 처리되도록 (예전 작업 화면을 다시 꺼내지 않게)
        Intent act = new Intent(c, WidgetActionActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                        | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        PendingIntent tpl = PendingIntent.getActivity(c, 1, act,
                PendingIntent.FLAG_UPDATE_CURRENT | mutable);
        rv.setPendingIntentTemplate(R.id.list, tpl);

        // + : 지금 탭에 맞는 입력칸으로
        Intent openI = new Intent(c, MainActivity.class)
                .putExtra("compose", true)
                .putExtra("todo", tab == 1)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent open = PendingIntent.getActivity(c, 100 + tab, openI,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.w_add, open);

        // 빈칸(배경·목록 아래·탭 옆)을 누르면 앱의 지금 탭 목록으로
        Intent homeI = new Intent(c, MainActivity.class)
                .putExtra("tab", tab)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent home = PendingIntent.getActivity(c, 200 + tab, homeI,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.w_root, home);
        rv.setOnClickPendingIntent(R.id.w_space, home);
        rv.setOnClickPendingIntent(R.id.w_body, home);
        rv.setOnClickPendingIntent(R.id.w_sub, home);
        rv.setOnClickPendingIntent(R.id.empty, home);

        Intent r = new Intent(c, MemoWidget.class).setAction(ACTION_REFRESH);
        rv.setOnClickPendingIntent(R.id.w_refresh, PendingIntent.getBroadcast(c, 3, r,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return rv;
    }
}
