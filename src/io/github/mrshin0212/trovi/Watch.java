package io.github.mrshin0212.trovi;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import io.github.mrshin0212.trovi.core.Frame;
import io.github.mrshin0212.trovi.core.MicLesson;
import io.github.mrshin0212.trovi.core.MicOpen;
import io.github.mrshin0212.trovi.core.Summons;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Trợ lý của vivo nghe câu gọi ("Hi, Jovi") và thức dậy; lớp này nhận ra lúc đó rồi mở Gemini đè lên. Dấu hiệu chính là kiểu mở micro
 * của nó, đã học trên màn hình "Gọi bằng giọng nói". Máy nào không cho thấy trợ lý mở micro (X200 Pro từ khi lên Android 17) thì xét theo
 * khung của nó hiện lên. Thông báo nó treo lên chỉ để dự phòng: có máy không treo, và Android được phép hoãn thông báo của app chạy nền
 * tới 10 giây, lúc hoãn lúc không.
 *
 * Cả app dùng chung một cái, có từ lúc app chạy tới lúc app bị tắt. Máy hay cho app ngủ hoặc tắt hẳn khi nó về nền; WakeJob lo việc
 * đánh thức. App không chạy vòng lặp nào, không mở micro.
 */
final class Watch implements MicWatch.Listener {
    /** Gọi mở cửa sổ mà quá chừng này chưa thấy nó thì máy đã chặn; Android không báo lỗi khi chặn. */
    private static final long OPEN_LIMIT_MS = 2500;
    /** Màn hình "Gọi bằng giọng nói" đang mở thì cứ chừng này xem một lần trợ lý có được dùng micro lúc nghỉ không. */
    private static final long IDLE_MS = 2000;
    /** Micro hay khung đã cho biết trợ lý thức dậy thì thông báo tới trong chừng này là của cùng lần đó. */
    private static final long NOTICE_MS = 15000;

    private static Watch only;

    private final Context context;
    private final Summons summons = new Summons();
    private final Frame frame = new Frame();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MicWatch mic;
    private MicLesson lesson = new MicLesson();
    /** Lần gần nhất biết trợ lý thức dậy: nhờ micro, và nhờ khung của nó. */
    private long micAt = Long.MIN_VALUE / 2, frameAt = Long.MIN_VALUE / 2;
    private long updateNoted;
    /** Bản cất gần nhất của summons. */
    private String kept = "";
    private final Runnable idle = this::noteIdle, noMic = this::noMic;

    private Watch(Context context) {
        this.context = context;
        mic = new MicWatch(context, this);
        summons.restore(Voice.kept(context), keys(mic.active()));
    }

    static Watch get(Context c) {
        if (only == null) {
            only = new Watch(c.getApplicationContext());
            only.settle();
        }
        return only;
    }

    /** Làm theo cài đặt lúc này. Gọi khi app vừa chạy, và mỗi khi quyền, cài đặt hay điều đã học thay đổi. */
    void settle() {
        listen();
        boolean wanted = Voice.wanted(context);
        WakeJob.settle(context, wanted);
        StayService.settle(context, wanted);
    }

    /** Chỉ theo dõi micro và tiếng trong lúc cần. */
    private void listen() {
        boolean screen = Voice.screen != null, wanted = Voice.wanted(context);
        MicOpen learned = Voice.learned(context);
        mic.listen(screen || wanted && learned != null, screen || wanted && (frame.waiting() || learned != null && learned.needsSound()));
    }

    /** Gọi ngay trước khi mở Gemini. */
    void opening() {
        summons.opening(SystemClock.elapsedRealtime());
        keep();
    }

    /**
     * Máy vừa đánh thức app: xem ngay lúc này ai đang mở micro, kể cả micro đã mở từ trước khi app kịp chạy.
     *
     * @param window cài đặt của vivo cho biết khung trợ lý đang hiện hay tắt
     */
    void woken(String window) {
        long now = SystemClock.elapsedRealtime();
        summons.window();
        frame.bell(window, now);
        // Máy này cho thấy micro của trợ lý, hoặc micro vừa mở trước khi chuông kịp kêu: để micro trả lời.
        if (frame.waiting() && (now - micAt < Frame.NEAR || Voice.seesMic(context))) {
            frame.leaveToMic();
            Voice.sawMic(context);
        }
        listen();
        expect(Frame.WAIT);
        // App dậy chậm thì có khi trợ lý đã cất tiếng chào rồi.
        if (frame.waiting()) for (String kind : mic.sounds()) greeted(kind);
        Integer again = frame.again(now);
        if (again != null) mic.again(again);
        mic.look(true);
    }

    /** Khung trợ lý đang hiện: chờ nó mở micro thêm chừng này nữa. */
    private void expect(long wait) {
        handler.removeCallbacks(noMic);
        if (frame.waiting()) handler.postDelayed(noMic, Voice.byFrame(context) ? wait : wait + Frame.UNSURE);
    }

    /** Tiếng vừa phát có phải trợ lý chào không. Nó chào rồi thì chỉ chờ micro thêm một chút nữa. */
    private boolean greeted(String kind) {
        if (!frame.greeted(kind)) return false;
        expect(Frame.GREETING);
        log("tiếng " + kind + ", trợ lý chào");
        return true;
    }

    /** Hết giờ chờ. Micro không trả lời thì xét theo khung. */
    private void noMic() {
        boolean waiting = frame.waiting(), call = frame.call();
        listen();
        if (!waiting) return;
        String what = "khung trợ lý hiện, không thấy nó mở micro";
        if (!call) {
            log(what + " cũng không nghe nó chào: chưa gọi");
            return;
        }
        long now = SystemClock.elapsedRealtime();
        frameAt = now;
        Summons.Verdict verdict = summons.frame(Voice.on(context), now);
        if (verdict == Summons.Verdict.CALL) Voice.sawFrame(context);
        take(what, verdict, now);
        keep();
    }

    /** Cất lại phòng khi máy tắt hẳn app bất cứ lúc nào. */
    private void keep() {
        String now = summons.save();
        if (now.equals(kept)) return;
        kept = now;
        Voice.keep(context, now);
    }

    /** Gọi khi màn hình "Gọi bằng giọng nói" vừa mở hay vừa đóng. */
    void screenChanged() {
        settle();
        handler.removeCallbacks(idle);
        idle.run();
    }

    private void noteIdle() {
        mic.noteIdle();
        if (Voice.screen != null) handler.postDelayed(idle, IDLE_MS);
    }

    /** Đã gọi thử mấy lần mà chưa nhận ra trợ lý. */
    int tries() {
        return lesson.tries();
    }

    /** Những trợ lý được dùng micro cả lúc nghỉ, cho đoạn chẩn đoán. */
    Set<String> always() {
        return mic.always();
    }

    /** Quên kiểu mở micro đã học, học lại từ đầu. */
    void learnAgain() {
        lesson = new MicLesson();
        settle();
    }

    /** Máy vừa nối với app: từ giờ báo khi có thông báo. Trợ lý đang treo sẵn những cái này. */
    void connected(List<String> hanging) {
        List<String> now = new ArrayList<>(hanging);
        for (String key : keys(mic.active())) if (summons.knows(key)) now.add(key);
        summons.reset(now);
        keep();
        settle();
    }

    /** Trợ lý vừa treo thông báo. */
    void notice(String what, String key, long age) {
        long now = SystemClock.elapsedRealtime();
        if (now - Math.max(micAt, frameAt) >= NOTICE_MS) take(what, summons.posted(key, age, Voice.on(context), now), now);
        else if (Voice.screen != null) log(what + ": đã biết từ trước, bỏ qua");
        keep();
    }

    void noticeGone(String key) {
        summons.removed(key, SystemClock.elapsedRealtime());
        keep();
    }

    @Override
    public void opened(int session, MicOpen how, Set<Integer> muted) {
        String key = Summons.micKey(session);
        // App vừa chạy lại mà còn nhớ lần mở này thì nó đã được xét rồi.
        if (summons.knows(key)) return;
        judge(session, key, how, muted);
        keep();
    }

    private void judge(int session, String key, MicOpen how, Set<Integer> muted) {
        long now = SystemClock.elapsedRealtime();
        MicOpen learned = Voice.learned(context);
        String what = "micro mở " + how.save();
        boolean nameless = learned != null && how.nameless(learned, Voice.gemini(context));
        if (nameless && frame.fresh(now)) {
            how = how.vouched(learned);
            what += ", máy không nêu tên nhưng khung trợ lý vừa hiện";
        }
        boolean screen = Voice.screen != null, sure = learned != null && how.surely(learned), gemini = summons.gemini(key, now);
        if (!sure && (gemini || !nameless) && !AskActivity.openedByVoice && now - AskActivity.openedAt < Summons.GEMINI) {
            Voice.rememberGemini(context, how);
            gemini = true;
        }
        if (gemini) {
            if (screen || sure) log(what + ": của Gemini");
        } else if (learned == null) {
            if (!screen) return;
            log(what);
            // Đã nhận ra trợ lý qua khung của nó thì thôi học: micro nào mở ra lúc này cũng là của Gemini hay app khác.
            if (Voice.byFrame(context)) return;
            frame.leaveToMic();
            micAt = now;
            if (lesson.opened(key, how, now)) handler.postDelayed(this::finishTry, MicLesson.CALL);
        } else if (nameless && !sure) {
            frame.doubt(session, now);
            log(what + ": giống trợ lý nhưng chưa thấy khung của nó, chưa gọi");
        } else if (!how.fits(learned)) {
            // Lúc khác thì không ghi: cả ngày có bao nhiêu app dùng micro, ghi hết là trôi mất phần đáng xem.
            if (screen || WakeJob.ringing()) log(what + ": không phải trợ lý");
        } else if (Voice.clash(context)) {
            if (screen) log(what + ": giống Gemini, bỏ qua");
        } else {
            Set<String> quiet = keys(muted);
            Summons.Verdict verdict = summons.mic(key, quiet, Voice.on(context), now);
            if (verdict != Summons.Verdict.OTHER) {
                micAt = now;
                // Khung vừa hiện thì thấy nó mở micro: trên bản máy này chỉ cần trông vào micro.
                if (frame.leaveToMic()) Voice.sawMic(context);
            }
            take(what + (quiet.contains(key) ? ", đang bị bịt" : ""), verdict, now);
        }
    }

    @Override
    public void closed(int session, boolean justNow) {
        long now = SystemClock.elapsedRealtime();
        String key = Summons.micKey(session);
        lesson.closed(key, now);
        if (justNow) summons.removed(key, now);
        else summons.forget(key);
        if (Voice.screen != null) log("micro tắt");
    }

    @Override
    public void sound(String kind) {
        if (!greeted(kind) && Voice.screen != null) log("tiếng " + kind);
    }

    private static Set<String> keys(Set<Integer> sessions) {
        Set<String> out = new HashSet<>();
        for (int session : sessions) out.add(Summons.micKey(session));
        return out;
    }

    /** Hết một lần gọi thử: đủ để nhận ra trợ lý qua micro chưa. */
    private void finishTry() {
        MicOpen learned = lesson.finish(mic.always());
        if (learned != null) {
            Voice.learn(context, learned);
            settle();
        } else log("gọi thử lần " + lesson.tries() + " xong, cần thêm một lần giống vậy");
    }

    /** Đã xét xong một dấu hiệu của trợ lý: ghi sổ, và nếu là lời gọi mới thì gọi. */
    private void take(String what, Summons.Verdict verdict, long now) {
        if (verdict == Summons.Verdict.UPDATED) {
            // Thông báo có thể đổi chữ liên tục: ghi thưa thôi.
            if (now - updateNoted < 1000) return;
            updateNoted = now;
        }
        log(what + ": " + say(verdict));
        if (verdict == Summons.Verdict.CALL) handler.postDelayed(this::call, Voice.pause(context).ms);
    }

    private void call() {
        long asked = SystemClock.elapsedRealtime();
        context.startActivity(new Intent(context, AskActivity.class).putExtra(AskActivity.VOICE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        handler.postDelayed(() -> {
            if (AskActivity.openedAt < asked) Voice.blocked(context);
        }, OPEN_LIMIT_MS);
    }

    private void log(String line) {
        Voice.log(context, line);
    }

    private static String say(Summons.Verdict v) {
        switch (v) {
            case CALL: return "gọi Gemini";
            case UPDATED: return "chỉ đổi nội dung, bỏ qua";
            case LATE: return "tới trễ, bỏ qua";
            case RESTING: return "vẫn là lần gọi vừa rồi, bỏ qua";
            case OTHER: return "app khác vừa giành micro của trợ lý, chắc là Gemini, bỏ qua";
            case BUSY: return "Gemini đang nghe rồi, bỏ qua";
            case PAUSED: return "gọi quá dày, tạm dừng " + Summons.PAUSE / 60000 + " phút";
            default: return "đang tắt";
        }
    }
}
