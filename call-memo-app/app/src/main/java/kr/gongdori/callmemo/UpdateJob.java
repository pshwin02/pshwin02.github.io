package kr.gongdori.callmemo;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** 예약된 시간에 조용히 새 버전을 확인해요. */
public class UpdateJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                Updater.checkNow(UpdateJob.this, false);
                jobFinished(params, false);
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
