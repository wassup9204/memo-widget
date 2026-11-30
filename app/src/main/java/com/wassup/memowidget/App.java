package com.wassup.memowidget;

import android.app.Application;
import android.content.Context;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 앱이 갑자기 꺼지면 원인(오류 기록)을 저장해 두었다가 다음 실행 때 보여줌. */
public class App extends Application {
    static final String PREF = "crash";

    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((th, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String text = "v1." + Updater.currentBuild(this) + " · "
                        + new SimpleDateFormat("M/d HH:mm:ss", Locale.KOREA).format(new Date())
                        + " · " + th.getName() + "\n" + sw;
                getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                        .putString("last", text.length() > 6000 ? text.substring(0, 6000) : text).commit();
            } catch (Throwable ignored) {
            }
            if (prev != null) prev.uncaughtException(th, e);
        });
    }
}
