package com.wassup.memowidget;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** 주기적으로(약 15분) 동기화해서 위젯에 PC에서 바꾼 내용이 보이게 함. */
public class SyncJob extends JobService {
    static final int ID = 7001;

    @Override
    public boolean onStartJob(JobParameters p) {
        new Thread(() -> {
            try {
                if (Sync.syncNow(getApplicationContext())) MemoWidget.updateAll(getApplicationContext());
            } catch (Exception ignored) {
            }
            jobFinished(p, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        return true;
    }
}
