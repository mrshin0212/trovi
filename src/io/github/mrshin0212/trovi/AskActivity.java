package io.github.mrshin0212.trovi;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import io.github.mrshin0212.trovi.core.Advice;
import io.github.mrshin0212.trovi.core.Assistant;
import io.github.mrshin0212.trovi.core.Flow;
import io.github.mrshin0212.trovi.core.VoiceSetup;

/**
 * Bấm icon là mở cửa sổ trong suốt này, gọi trợ lý mặc định bằng showAssist() rồi tự đóng khi Gemini hiện.
 * Vì sao không dùng lệnh VOICE_COMMAND như app lối tắt cũ: app Google bản mới chỉ nhận lệnh đó từ app của Google.
 */
public class AskActivity extends Activity {
    /** Gọi dù trợ lý mặc định trông không phải Google (nút "Gọi thử"). */
    static final String FORCE = "force";
    /** Do trợ lý của vivo hiện lên mà gọi, không phải bấm icon. */
    static final String VOICE = "voice";
    /** Lần gần nhất gọi Gemini, và lần đó là do giọng nói hay do bấm icon. */
    static long openedAt = Long.MIN_VALUE / 2;
    static boolean openedByVoice;

    /**
     * Dịch vụ Google làm sẵn cho app khác nối vào, chạy trong tiến trình ":search" (nơi nhận lệnh gọi Gemini). Ta không hỏi
     * nó gì cả: chỉ cần còn nối thì ":search" phải chạy, không ngủ, và không tự tắt giữa chừng.
     */
    private static final String LINK_ACTION = "com.google.android.googlequicksearchbox.SEARCH_ACTION_VERIFICATION_SERVICE";
    private static final String LINK_SERVICE = "com.google.android.search.verification.api.SearchActionVerificationService";

    /**
     * Đường dự phòng khi máy không cho nối: màn hình phụ của app Google, tự đóng ngay và không hiện gì. Mở lướt nó thì
     * ":search" cũng được bật lại hoặc tan băng.
     */
    private static final String WAKE_SCREEN = "com.google.android.apps.gsa.assistant.handoff.AssistantHandoffActivity";

    private static final int WAKE_REQUEST = 1;
    /** Màn hình đánh thức thường tự đóng ngay; quá chừng này thì ta đóng nó. */
    private static final long WAKE_LIMIT_MS = 4000;
    private static final long TICK_MS = 80;
    /** Đóng chậm một nhịp để hệ thống kịp lấy xong thông tin màn hình cho trợ lý. */
    private static final long CLOSE_MS = 400;
    /** Gọi quá chừng này mới bị che thì không phải do Gemini: có thể là cuộc gọi đến. */
    private static final long COVERED_WITHIN_MS = 15000;
    /** Gọi bằng giọng nói mà hỏng thì chữ nói lý do ở lại chừng này rồi tự đóng. Khung của trợ lý vivo có thể còn che nó trong mấy giây đầu. */
    private static final long REASON_MS = 15000;
    /** Chờ mở khoá máy để vào Kiểm tra. Bình thường máy báo lại ngay khi mở khoá xong hoặc thôi không mở nữa. */
    private static final long UNLOCK_MS = 60000;

    private Flow flow;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = this::tick;
    private final Runnable wakeTooLong = () -> {
        finishActivity(WAKE_REQUEST);
        flow.awake(now());
    };
    private final ServiceConnection link = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            linked = true;
            if (flow != null) flow.linked(now());
        }

        @Override
        public void onNullBinding(ComponentName name) {
            // Dịch vụ không đưa gì cho ta, nhưng app Google đang chạy và vẫn được giữ: vậy là đủ.
            onServiceConnected(name, null);
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            // Hệ thống tự nối lại.
        }
    };
    private boolean linked, noted, locked;
    /** Máy đang khoá nên còn ở lại bên dưới Gemini, từ lúc nào; 0 là không. */
    private long stayedAt;
    /** Có màn hình khác mở đè lên từ lúc nào; 0 là không. Khung của trợ lý hiện lên thì ta chỉ mất tiêu điểm, không tính. */
    private long aboveAt;
    private TextView hint;
    /** Chữ đang hiện nói sai ở đâu, chứ không phải "Đang gọi": chạm vào là tới chỗ sửa. */
    private boolean broken;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(this);
        // Chạm để huỷ, nhưng chỉ khi đã hiện chữ: người bấm liền hai cái vào icon thì cái thứ hai rơi vào đây.
        root.setOnClickListener(v -> {
            if (hint.getVisibility() == View.VISIBLE || stayedAt != 0) finish();
        });
        root.addView(hint = hint(), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        setContentView(root);
        linkGoogle();
        begin();
        AssistantWatcher.mend(this);
    }

    private void linkGoogle() {
        try {
            bindService(new Intent(LINK_ACTION).setClassName(Assistant.GOOGLE_PKG, LINK_SERVICE), link,
                    BIND_AUTO_CREATE | BIND_IMPORTANT);
        } catch (SecurityException e) {
            // Máy không cho nối: còn đường màn hình đánh thức.
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (flow == null || !flow.underway() || stayedAt != 0) begin();
    }

    private void begin() {
        note();
        handler.removeCallbacksAndMessages(null);
        hint.setVisibility(View.INVISIBLE);
        openedAt = now();
        openedByVoice = byVoice();
        Watch.get(this).opening();
        stayedAt = 0;
        locked = Device.locked(this);
        // Máy đang khoá mà cửa sổ này nằm dưới màn hình khoá thì Android không cho gọi trợ lý.
        setShowWhenLocked(openedByVoice);
        setTurnScreenOn(openedByVoice);
        if (openedByVoice) Voice.opened(this);
        Assistant who = Device.assistant(this);
        if (!who.worthCalling() && !getIntent().getBooleanExtra(FORCE, false)) {
            Device.rememberNotCalled(this, who);
            flow = null;
            fail(who.kind, Flow.Problem.NONE);
            return;
        }
        flow = new Flow(now(), Device.wakeFirst(this));
        noted = false;
        flow.focus(hasWindowFocus(), now());
        if (linked) flow.linked(now());
        handler.post(ticker);
    }

    private void tick() {
        Assistant.Kind who = Device.assistant(this).kind;
        flow.dead(who == Assistant.Kind.GOOGLE_NOT_RUNNING);
        switch (flow.tick(now())) {
            case WAKE:
                wakeGoogle();
                break;
            case CALL:
                flow.called(showAssist(invocation()), now());
                break;
            case CLOSE:
                note();
                hint.setVisibility(View.INVISIBLE);
                handler.postDelayed(this::leave, CLOSE_MS);
                return;
            case REPORT:
                note();
                fail(who, flow.problem());
                return;
            default:
        }
        if (flow.slow(now())) say(who, Flow.Problem.NONE);
        handler.postDelayed(ticker, TICK_MS);
    }

    /** Gemini hiện rồi thì đóng; máy đang khoá thì đợi nó tắt đã, xem {@link Flow#mayLeave}. */
    private void leave() {
        if (isFinishing()) return;
        boolean stillLocked = Device.locked(this);
        if (flow.mayLeave(stillLocked, aboveAt == 0 ? -1 : now() - aboveAt, now())) {
            if (stillLocked && aboveAt != 0) end("Gemini mở thành màn hình riêng trên màn hình khoá");
            finish();
            return;
        }
        if (stayedAt == 0) stayedAt = now();
        handler.postDelayed(this::leave, CLOSE_MS);
    }

    /** Ghi vào sổ việc Gemini hiện trên màn hình khoá kết thúc ra sao, thay cho câu ở {@link #onDestroy}. */
    private void end(String how) {
        Voice.log(this, how);
        stayedAt = 0;
    }

    private void wakeGoogle() {
        flow.woke(now());
        try {
            // Mở dạng "chờ kết quả" để hệ thống báo cho ta đúng lúc nó đóng.
            startActivityForResult(new Intent().setClassName(Assistant.GOOGLE_PKG, WAKE_SCREEN)
                    .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION), WAKE_REQUEST);
            handler.postDelayed(wakeTooLong, WAKE_LIMIT_MS);
        } catch (ActivityNotFoundException | SecurityException e) {
            // Bản app Google khác không có màn hình này: coi như xong, vẫn gọi lại như thường.
            flow.awake(now());
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != WAKE_REQUEST || flow == null || !flow.waking()) return;
        handler.removeCallbacks(wakeTooLong);
        flow.awake(now());
    }

    private Bundle invocation() {
        Bundle b = new Bundle();
        b.putInt("invocation_type", Device.callType(this).number);
        b.putLong("invocation_time_ms", now());
        return b;
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (flow != null) flow.focus(has, now());
    }

    @Override
    protected void onPause() {
        super.onPause();
        aboveAt = now();
    }

    @Override
    protected void onResume() {
        super.onResume();
        aboveAt = 0;
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (flow != null) {
            // Đang đánh thức thì bị che trong chốc lát là bình thường.
            if (flow.waking()) return;
            flow.stopped(now());
            note();
            if (covered()) {
                Voice.lockedCall(this, VoiceSetup.Locked.GEMINI);
                end("Gemini mở ra mà bị màn hình khoá che");
            }
        }
        if (!isFinishing() && !isChangingConfigurations()) finish();
    }

    /** Vừa gọi được lúc khoá máy mà ta đã bị dừng hẳn, màn hình thì vẫn sáng: Gemini mở ra nhưng không được hiện trên màn hình khoá. */
    private boolean covered() {
        return locked && !isFinishing() && flow.calls() > 0 && now() - openedAt < COVERED_WITHIN_MS && Device.locked(this)
                && getSystemService(PowerManager.class).isInteractive();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        note();
        if (stayedAt != 0) Voice.log(this, "Gemini ở trên màn hình khoá " + (now() - stayedAt) / 1000 + " giây");
        try {
            unbindService(link);
        } catch (IllegalArgumentException e) {
            // Chưa từng nối được.
        }
        Watch.get(this).settle();
        super.onDestroy();
    }

    /**
     * Ghi kết quả lần bấm này vào sổ, một lần, ngay khi biết kết quả. Đợi tới lúc cửa sổ này bị huỷ là muộn: màn hình Kiểm tra
     * hiện lên (hoặc có lại tiêu điểm) trước lúc đó, và sẽ thiếu đúng lần bấm vừa hỏng.
     */
    private void note() {
        if (flow == null || noted) return;
        noted = true;
        Device.remember(this, flow, byVoice(), locked);
        if (locked) Voice.lockedCall(this, VoiceSetup.Locked.of(flow));
    }

    private boolean byVoice() {
        return getIntent().getBooleanExtra(VOICE, false);
    }

    /**
     * Bấm icon mà hỏng thì mở màn hình Kiểm tra. Gọi bằng giọng nói thì chỉ để lại chữ nói sai ở đâu, đừng che thứ đang xem. Đừng thay bằng Toast:
     * lúc khoá máy, cửa sổ này đóng là màn hình tắt theo, không kịp đọc gì (đo trên máy ảo).
     */
    private void fail(Assistant.Kind who, Flow.Problem problem) {
        if (!byVoice()) {
            check();
            return;
        }
        say(who, problem);
        handler.postDelayed(this::finish, REASON_MS);
    }

    private void check() {
        startActivity(new Intent(this, CheckActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    /** Chạm vào chữ nói sai ở đâu: sang màn hình Kiểm tra, máy đang khoá thì mời mở khoá trước. */
    private void repair() {
        handler.removeCallbacksAndMessages(null);
        note();
        if (!Device.locked(this)) {
            check();
            return;
        }
        handler.postDelayed(this::finish, UNLOCK_MS);
        getSystemService(KeyguardManager.class).requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override
            public void onDismissSucceeded() {
                check();
            }

            @Override
            public void onDismissCancelled() {
                finish();
            }

            @Override
            public void onDismissError() {
                finish();
            }
        });
    }

    /** Chữ ở cuối màn hình: sai ở đâu nếu đã biết, không thì "Đang gọi". */
    private void say(Assistant.Kind who, Flow.Problem problem) {
        String reason = Advice.reason(who, problem);
        broken = reason != null;
        String text = broken ? reason + ".\nChạm vào đây để sửa." : "Đang gọi Gemini…";
        if (!text.contentEquals(hint.getText())) hint.setText(text);
        hint.setVisibility(View.VISIBLE);
    }

    private TextView hint() {
        float dp = getResources().getDisplayMetrics().density;
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding((int) (20 * dp), (int) (12 * dp), (int) (20 * dp), (int) (12 * dp));
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0xCC202124);
        pill.setCornerRadius(24 * dp);
        t.setBackground(pill);
        t.setTranslationY(-96 * dp);
        t.setVisibility(View.INVISIBLE);
        // Còn hiện chữ thì đừng để màn hình tắt.
        t.setKeepScreenOn(true);
        t.setOnClickListener(v -> {
            if (broken) repair();
            else finish();
        });
        return t;
    }

    private static long now() {
        return SystemClock.elapsedRealtime();
    }
}
