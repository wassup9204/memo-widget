package com.wassup.memowidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.widget.RemoteViews;

import java.util.List;

/** 홈 화면 위젯: 할 일 목록 + 건마다 전화/완료 버튼. */
public class MemoWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.wassup.memowidget.REFRESH";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c, id));
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        // ↻ 버튼, 또는 앱이 업데이트된 직후 위젯을 다시 연결
        if (ACTION_REFRESH.equals(i.getAction())
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) updateAll(c);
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
        List<Task> p = Store.pending(Store.load(c));
        int urgent = 0;
        for (Task t : p) if (t.urgent) urgent++;
        rv.setTextViewText(R.id.w_title, "할 일 " + p.size() + "건");
        rv.setTextViewText(R.id.w_sub, urgent > 0 ? "긴급 " + urgent + "건" : "긴급 없음");

        Intent svc = new Intent(c, WidgetService.class);
        svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
        rv.setRemoteAdapter(R.id.list, svc);
        rv.setEmptyView(R.id.list, R.id.empty);

        int mutable = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        PendingIntent tpl = PendingIntent.getActivity(c, 1,
                new Intent(c, WidgetActionActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | mutable);
        rv.setPendingIntentTemplate(R.id.list, tpl);

        // + 버튼과 제목을 누를 때만 메모 입력 화면으로
        Intent openI = new Intent(c, MainActivity.class)
                .putExtra("compose", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent open = PendingIntent.getActivity(c, 2, openI,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.w_add, open);
        rv.setOnClickPendingIntent(R.id.w_head, open);
        rv.setOnClickPendingIntent(R.id.empty, open);

        Intent r = new Intent(c, MemoWidget.class).setAction(ACTION_REFRESH);
        rv.setOnClickPendingIntent(R.id.w_refresh, PendingIntent.getBroadcast(c, 3, r,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return rv;
    }
}
