package kr.gongdori.callmemo;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** 앱을 닫아 둬도, 정리 못 한 통화를 뒤에서 다시 정리해요. */
public class AiJob extends JobService {
    static final int JOB_ID = 92;

    static void schedule(Context c, long delayMs) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, AiJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setMinimumLatency(delayMs)
                    .setBackoffCriteria(5L * 60 * 1000, JobInfo.BACKOFF_POLICY_LINEAR)
                    .build());
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                int left = Ai.auto(AiJob.this) ? Ai.runPending(AiJob.this, null) : 0;
                // 남은 게 있으면 몇 분 뒤에 다시 불러 달라고 해요.
                jobFinished(params, left > 0);
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
