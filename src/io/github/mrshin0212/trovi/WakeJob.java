package io.github.mrshin0212.trovi;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

/**
 * Chuông đánh thức app. Về màn hình chính là máy vivo cho app ngủ, có lúc tắt hẳn (đo trên X200 Pro), nên phải nhờ Android
 * canh hộ: khung của trợ lý hiện hay tắt thì vivo đổi một cài đặt của máy, và hễ cài đặt đó đổi thì Android chạy việc này. Chuông chỉ
 * để đánh thức; có phải lời gọi hay không thì Watch xét, qua micro hoặc qua chính cái khung đó.
 */
public class WakeJob extends JobService {
    private static final String BELL = "current_window_type";
    /** Hai số hiệu thay phiên nhau: chuông vừa kêu thì đặt ngay cái kia, để lúc nào cũng có một cái đang chờ. */
    private static final int FIRST = 1, SECOND = 2;
    /** Chuông đang ở đâu: chờ cài đặt kia đổi; hoặc đã kêu và máy đang gọi app dậy. */
    private static final int WAITING = JobScheduler.PENDING_JOB_REASON_CONSTRAINT_CONTENT_TRIGGER,
            STARTING = JobScheduler.PENDING_JOB_REASON_EXECUTING;
    /**
     * Đã kêu mà bị bắt hoãn. Máy không gọi dậy được app thì lần hỏng đầu nó báo OPTIMIZATION, từ lần hai mới báo LATENCY (đo trên Android
     * 16). OPTIMIZATION còn là khi máy gom việc của app nền lại, đợi chạy chung một lượt.
     */
    private static final int LATENCY = JobScheduler.PENDING_JOB_REASON_CONSTRAINT_MINIMUM_LATENCY,
            OPTIMIZATION = JobScheduler.PENDING_JOB_REASON_JOB_SCHEDULER_OPTIMIZATION;
    /** Khung trợ lý hiện ra rồi thì chậm lắm chừng này nó mở micro. */
    private static final long MIC_MS = 3000;
    /** Không gọi dậy được app thì Android nghỉ chừng này rồi mới canh lại; đây là mức ngắn nhất nó cho đặt. */
    private static final long RETRY_MS = 10000;

    /** Chuông đang kêu, tức là app vừa bị đánh thức và đang chờ xem trợ lý có mở micro không; 0 là không có. */
    private static int ringing;

    private final Handler handler = new Handler(Looper.getMainLooper());

    static boolean ringing() {
        return ringing != 0;
    }

    /** Lo cho lúc nào cũng có một cái chuông đang chờ, hoặc gỡ hết. */
    static void settle(Context c, boolean wanted) {
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        if (!wanted) {
            jobs.cancelAll();
            return;
        }
        boolean ready = false;
        for (JobInfo job : jobs.getAllPendingJobs()) {
            if (job.getId() == ringing) continue;
            int why = why(jobs, job);
            // Chỉ bỏ cái đang bị bắt hoãn. Cái còn tốt mà gỡ ra đặt lại đúng lúc nó kêu thì lỡ mất lời gọi.
            if (why == LATENCY || why == OPTIMIZATION) jobs.cancel(job.getId());
            else ready = true;
            if (why != WAITING && why != STARTING) Voice.log(c, "chuông đang bị máy giữ lại (" + why + ")");
        }
        if (!ready) set(jobs, c);
    }

    private static void set(JobScheduler jobs, Context c) {
        int id = ringing == FIRST ? SECOND : FIRST;
        // Gỡ cả hai, trừ cái đang kêu. Không gỡ mà đặt đè thì cái mới kêu ngay vì những lần đổi đã báo rồi.
        if (ringing != FIRST) jobs.cancel(FIRST);
        if (ringing != SECOND) jobs.cancel(SECOND);
        JobInfo.Builder job = new JobInfo.Builder(id, new ComponentName(c, WakeJob.class))
                .addTriggerContentUri(new JobInfo.TriggerContentUri(Settings.Secure.getUriFor(BELL), 0))
                .setTriggerContentUpdateDelay(0).setTriggerContentMaxDelay(0)
                .setBackoffCriteria(RETRY_MS, JobInfo.BACKOFF_POLICY_LINEAR);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) job.setPriority(JobInfo.PRIORITY_HIGH);
        jobs.schedule(job.build());
    }

    /** Vì sao việc này chưa chạy, theo số của JobScheduler.getPendingJobReason. Android cũ không cho biết. */
    private static int why(JobScheduler jobs, JobInfo job) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ? jobs.getPendingJobReason(job.getId()) : WAITING;
    }

    /** Cho đoạn chẩn đoán. */
    static String state(Context c) {
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        StringBuilder s = new StringBuilder();
        for (JobInfo job : jobs.getAllPendingJobs()) s.append(s.length() == 0 ? "đã đặt" : " và").append(" (").append(why(jobs, job)).append(')');
        return s.length() == 0 ? "chưa đặt" : s.toString();
    }

    @Override
    public boolean onStartJob(JobParameters job) {
        if (!Voice.wanted(this)) return false;
        ringing = job.getJobId();
        handler.removeCallbacksAndMessages(null);
        set(getSystemService(JobScheduler.class), this);
        String window = value();
        Voice.woken(this, window);
        Watch.get(this).woken(window);
        AssistantWatcher.mend(this);
        // Giữ app thức thêm một lúc: đủ để trợ lý mở micro, rồi đủ để mở Gemini.
        handler.postDelayed(() -> {
            ringing = 0;
            jobFinished(job, false);
        }, MIC_MS + Voice.pause(this).ms);
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters job) {
        return false;
    }

    private String value() {
        try {
            return Settings.Secure.getString(getContentResolver(), BELL);
        } catch (SecurityException e) {
            return "máy không cho đọc";
        }
    }
}
