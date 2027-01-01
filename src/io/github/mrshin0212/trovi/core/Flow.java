package io.github.mrshin0212.trovi.core;

/**
 * Trình tự một lần bấm: chờ cửa sổ có tiêu điểm, gọi trợ lý, chờ Gemini che lên, rồi đóng.
 * App hỏi tick() đều đặn và làm theo Step trả về. Thời gian là mili giây của đồng hồ máy.
 *
 * App Google bị máy tắt nền hoặc đóng băng thì nhận lệnh rồi âm thầm bỏ qua ("No eligible invocation client", đo trên
 * máy ảo). Vì vậy lúc bấm, app nối ngay vào một dịch vụ của app Google để nó chạy và khỏi ngủ (linked), gọi rồi
 * mà chưa thấy gì thì gọi lại. Máy không cho nối thì phải mở lướt một màn hình của app Google để đánh thức nó (WAKE).
 */
public final class Flow {
    public enum Step { WAIT, WAKE, CALL, CLOSE, REPORT }

    public enum Problem {
        NONE,
        /** Hệ thống không nhận lệnh gọi trợ lý. */
        REFUSED,
        /** Đã nhận lệnh nhưng không có gì hiện lên. */
        NOT_SHOWN,
        /** Có màn hình khác che từ đầu tới hạn, thường là chính Gemini của lần bấm trước. Không phải hỏng. */
        COVERED
    }

    /**
     * Hạn để hệ thống nhận lệnh, tính từ lúc bấm (hoặc từ lúc đánh thức). Dịch vụ trợ lý vừa bị tắt thì hệ thống bật lại
     * sau 1–3 giây. Lúc máy đang khoá, có khi Android giữ cửa sổ của ta đúng 5 giây mới cho hiện ("BLASTSyncEngine: Sync group
     * timeout", đo trên máy ảo) và từ chối mọi lệnh gọi trong lúc đó. Hạn này phải dài hơn cả hai.
     */
    public static final long ACCEPT_LIMIT = 7000;
    /** Hạn để Gemini hiện, tính từ lần gọi đầu được nhận. */
    public static final long SHOW_LIMIT = 20000;
    /**
     * Gọi rồi mà chừng này chưa thấy gì thì gọi lại; mỗi lần sau chờ lâu gấp đôi. Đừng gọi dồn: app Google khởi động
     * nguội mất vài giây, gọi chen vào thì nó làm lại từ đầu (đo trên máy ảo).
     */
    public static final long CALL_AGAIN = 3000;
    /**
     * Chờ tiêu điểm tối đa chừng này rồi cứ gọi: hệ thống tự xét ta có đang ở trên cùng không. Cần cho lúc khung Gemini
     * lần trước còn che, lúc khung của trợ lý vivo giữ tiêu điểm, và cho máy không báo tiêu điểm.
     */
    public static final long FOCUS_WAIT = 1000;
    /** Gọi hoặc đánh thức xong mà quá chừng này vẫn không có tiêu điểm, thì thứ đang che ta là Gemini. */
    public static final long FOCUS_BACK = 1500;
    /** Tiêu điểm về ta và ở yên chừng này thì Gemini đã tắt; ngắn hơn thì có thể nó chỉ đang đổi khung. */
    public static final long GONE_AFTER = 800;
    /**
     * Màn hình riêng của Gemini mở đè lên ta chừng này mà ta chưa bị dừng hẳn thì nó hiện được trên màn hình khoá. App Google vừa bị tắt
     * thì màn hình đó mất vài giây mới vẽ xong, lúc đó Android mới dừng ta (máy ảo chậm: hơn 3 giây).
     */
    public static final long OWN_SCREEN_AFTER = 8000;
    /** Chờ quá chừng này thì cho hiện chữ "Đang gọi". */
    public static final long SLOW_AFTER = 900;

    /** Bao nhiêu lần liền phải đánh thức thì thành thói quen, và dùng bao nhiêu lần thì thử lại xem còn cần không. */
    private static final int HABIT = 2, RETRY_AFTER = 10;

    private final long start;
    private final boolean wakeFirst;
    private long acceptedAt = -1, lastCallAt = -1, wokenAt = -1, awakeAt = -1, shownAt = -1, linkedAt = -1, focusedAt;
    private int calls;
    private boolean focused, seen, dead, guessed;
    private Problem problem = Problem.NONE;

    /** @param wakeFirst đánh thức app Google trước lần gọi đầu, xem {@link #habit}. */
    public Flow(long now, boolean wakeFirst) {
        start = now;
        this.wakeFirst = wakeFirst;
    }

    public void focus(boolean has, long now) {
        if (!has && focused) covered(now);
        if (has && !focused) focusedAt = now;
        focused = has;
        seen |= has;
    }

    /** Cửa sổ của ta bị che kín. Gemini mở nhanh thì việc này tới trước cả khi ta có lại tiêu điểm. */
    public void stopped(long now) {
        covered(now);
    }

    /**
     * Bị che chỉ có nghĩa là Gemini hiện nếu lệnh đã được nhận, không phải màn hình đánh thức đang che, và chưa báo lỗi
     * (báo lỗi rồi thì chính màn hình Kiểm tra che lên). Bấm Home lúc đang chờ cũng rơi vào đây, không phân biệt được.
     */
    private void covered(long now) {
        if (acceptedAt >= 0 && !waking() && shownAt < 0 && problem == Problem.NONE) shownAt = now;
    }

    public void called(boolean accepted, long now) {
        if (!accepted) return;
        calls++;
        lastCallAt = now;
        if (acceptedAt < 0) acceptedAt = now;
    }

    /** Đã nối được vào app Google: nó đang chạy, không ngủ, và không bị tắt chừng nào ta còn nối. */
    public void linked(long now) {
        if (linkedAt < 0) linkedAt = now;
    }

    /** Dịch vụ trợ lý của Google có đang mất không, xem {@link Assistant.Kind#GOOGLE_NOT_RUNNING}. Mất thì vẫn cứ gọi, phòng khi nó chạy lại. */
    public void dead(boolean is) {
        dead = is;
    }

    /** Vừa mở màn hình đánh thức của app Google. */
    public void woke(long now) {
        wokenAt = now;
    }

    /** Màn hình đánh thức đã đóng. */
    public void awake(long now) {
        awakeAt = now;
    }

    /** Màn hình đánh thức còn đang mở: nó che ta là bình thường. */
    public boolean waking() {
        return wokenAt > awakeAt;
    }

    public Step tick(long now) {
        if (shownAt >= 0 || problem == Problem.COVERED) return Step.CLOSE;
        if (problem != Problem.NONE || waking()) return Step.WAIT;
        if (acceptedAt < 0) {
            long ready = Math.max(start, awakeAt);
            if (now - ready >= ACCEPT_LIMIT) {
                // Dịch vụ trợ lý đã mất thì thứ đang che ta không thể là Gemini.
                if (focused || dead) return report(Problem.REFUSED);
                problem = Problem.COVERED;
                return Step.CLOSE;
            }
            if (!focused) return now - ready >= FOCUS_WAIT ? Step.CALL : Step.WAIT;
            return wakeFirst && linkedAt < 0 && !woken() ? Step.WAKE : Step.CALL;
        }
        if (!focused) {
            long since = Math.max(lastCallAt, awakeAt);
            if (now - since < FOCUS_BACK) return Step.WAIT;
            shownAt = since;
            guessed = true;
            return Step.CLOSE;
        }
        // Chỉ báo khi chính ta đang có tiêu điểm: nếu không thì màn hình Kiểm tra có thể đè lên Gemini.
        if (now - acceptedAt >= SHOW_LIMIT) return report(Problem.NOT_SHOWN);
        if (wokenAt > lastCallAt) return Step.CALL;
        if (now - lastCallAt < CALL_AGAIN << (calls - 1)) return Step.WAIT;
        return linkedAt >= 0 ? Step.CALL : Step.WAKE;
    }

    private Step report(Problem p) {
        problem = p;
        return Step.REPORT;
    }

    public boolean shown() {
        return shownAt >= 0;
    }

    /** "Đã hiện" chỉ là đoán: ta không có tiêu điểm lúc nào từ khi gọi, nên thứ đang che ta có thể không phải Gemini. */
    public boolean guessed() {
        return guessed;
    }

    /** Lần bấm này còn đang chạy, bấm icon nữa thì cứ để nó chạy tiếp. Hết là khi đã báo, hoặc Gemini hiện rồi tắt. */
    public boolean underway() {
        return problem == Problem.NONE && !(shown() && focused);
    }

    public boolean slow(long now) {
        return !shown() && now - start >= SLOW_AFTER;
    }

    /** Số lần gọi đã được hệ thống nhận. */
    public int calls() {
        return calls;
    }

    /** Không gọi được lần nào, mà cửa sổ của ta cũng chưa lúc nào lên trên cùng: máy chặn nó. Dịch vụ trợ lý đã mất thì chưa nói được vậy. */
    public boolean blocked() {
        return calls == 0 && !seen && !dead;
    }

    /** Lần bấm này có mở màn hình đánh thức. */
    public boolean woken() {
        return wokenAt >= 0;
    }

    /** Gọi lần đầu không ra gì, đánh thức rồi mới hiện (nhờ gọi lại, hoặc nhờ nó tỉnh dậy và nhận lệnh cũ). */
    public boolean neededWake() {
        return shown() && !wakeFirst && woken();
    }

    /**
     * Số lần liền nhau phải đánh thức, tính thêm lần bấm này. Đánh thức sẵn từ đầu thì không biết có cần không, nên
     * dùng 10 lần thì lùi lại một nấc để lần sau thử không đánh thức.
     */
    public int habit(int before) {
        if (!shown()) return before;
        if (!woken()) return 0;
        return !wakeFirst || before + 1 < HABIT + RETRY_AFTER ? before + 1 : HABIT - 1;
    }

    public static boolean wakeFirst(int habit) {
        return habit >= HABIT;
    }

    /** Số mili giây từ lúc bấm, -1 nếu chưa tới. */
    public long acceptedAfter() {
        return acceptedAt < 0 ? -1 : acceptedAt - start;
    }

    public long linkedAfter() {
        return linkedAt < 0 ? -1 : linkedAt - start;
    }

    public long shownAfter() {
        return shownAt < 0 ? -1 : shownAt - start;
    }

    /**
     * Xong việc rồi thì cửa sổ của ta đóng được chưa. Máy đang khoá mà Gemini chỉ là một khung của trợ lý thì ta đóng là màn hình khoá hiện
     * lại, và Android tắt luôn khung đó (đo trên Android 16): phải ở lại bên dưới tới khi Gemini tắt.
     *
     * @param above màn hình riêng của Gemini mở đè lên ta đã bao lâu, âm là không có. Màn hình đó tự đứng được thì không cần ta nữa.
     */
    public boolean mayLeave(boolean locked, long above, long now) {
        return !locked || above >= OWN_SCREEN_AFTER || focused && now - focusedAt >= GONE_AFTER;
    }

    public Problem problem() {
        return problem;
    }
}
