package com.termux.app;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Periodic job that creates the automatic backups that are due. */
public class SahraBackupJob extends JobService {
    private volatile Thread mThread;

    @Override
    public boolean onStartJob(final JobParameters params) {
        mThread = new Thread(() -> {
            SahraBackup.runDue(getApplicationContext());
            SahraBackup.reschedule(getApplicationContext());
            jobFinished(params, false);
        });
        mThread.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
