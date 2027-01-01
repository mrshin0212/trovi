package io.github.mrshin0212.trovi.core;

/** Phần gọi bằng giọng nói đang ra sao và còn thiếu gì. Điền các ô rồi hỏi hero() cho ô lớn đầu màn hình, và nhãn của từng dòng. */
public final class VoiceSetup {
    /** Câu gọi trợ lý của vivo. Máy đặt câu khác (ví dụ “小V小V”) thì nói câu đó, app nhận ra như nhau. */
    public static final String PHRASE = "“Hi, Jovi”";
    private static final String WAKE = "Cụm từ đánh thức";

    /** Đang bật; trợ lý mặc định là Google. */
    public boolean on, google;
    /** Được đọc thông báo; và máy đã nối với app. */
    public boolean mayRead, listening;
    /** Được hiện trên app khác. */
    public boolean mayOpen;
    /** Được chạy nền; và đã bấm xin rồi. */
    public boolean mayStay, stayAsked;
    /** Mục riêng của vivo 后台弹出界面: đã cho, chưa cho, hoặc null khi máy không cho xem. */
    public Boolean vivoMayOpen;
    /** Lần gần nhất gọi mà cửa sổ của app không mở được. */
    public boolean blocked;
    /** Số lần đã gọi Gemini bằng giọng nói. */
    public int calls;
    /** Đã gọi thử mấy lần mà chưa học được kiểu mở micro của trợ lý. */
    public int tries;
    /** Đã học được kiểu mở micro của trợ lý; và Gemini cũng mở y hệt nên không dùng được. */
    public boolean byMic, clash;
    /** Đã gọi được nhờ thấy khung của trợ lý hiện lên, khỏi cần học cách nó mở micro. */
    public boolean byFrame;
    /** Mục riêng của vivo 锁屏显示 (hiện trên màn hình khoá) của app này và của app Google; null như trên. */
    public Boolean lockedOk, googleLockedOk;
    public Locked locked = Locked.NONE;

    /** Lần gần nhất gọi lúc máy đang khoá. Tên các mục nằm trong cài đặt đã lưu của bản cũ, đừng đổi. */
    public enum Locked {
        /** Chưa gọi lần nào, hoặc không chắc. */
        NONE,
        /** Gemini hiện được trên màn hình khoá. */
        SHOWN,
        /** Cửa sổ của app này bị chặn. */
        APP,
        /** Gemini mở ra mà bị màn hình khoá che. */
        GEMINI;

        /** Lần gọi vừa xong cho biết gì. */
        public static Locked of(Flow flow) {
            return flow.blocked() ? APP : flow.shown() && !flow.guessed() ? SHOWN : NONE;
        }

        public static Locked saved(String name) {
            for (Locked l : values()) if (l.name().equals(name)) return l;
            return NONE;
        }
    }

    public enum Tone { GOOD, TODO, OFF }

    /** Việc cần làm ngay, kèm chữ trên nút. */
    public enum Step {
        NONE(""), TURN_ON("Bật lại"), GOOGLE("Xem cách sửa"), READ("Mở quyền này"), OPEN("Mở quyền này"), POPUP("Mở Thông tin app"),
        STAY("Cho phép"), COPY("Sao chép chẩn đoán");

        public final String button;

        Step(String button) {
            this.button = button;
        }
    }

    /** Nhãn ở cuối một dòng. */
    public enum Mark {
        YES("Đã cho phép"), NO("Chưa cho"), PART("Còn thiếu"), BLOCKED("Bị chặn"), UNKNOWN("Chưa rõ");

        public final String label;

        Mark(String label) {
            this.label = label;
        }

        /** Có việc phải làm; "chưa rõ" thì không, vì vivo không cho xem chứ chưa chắc là thiếu. */
        public boolean missing() {
            return this == NO || this == PART || this == BLOCKED;
        }
    }

    /** Ô lớn đầu màn hình: tình trạng, câu chính, lời giải thích (rỗng là không có) và việc cần làm ngay. */
    public static final class Hero {
        public final Tone tone;
        public final Step step;
        public final String pill, label, title, detail;

        Hero(Tone tone, Step step, String pill, String label, String title, String detail) {
            this.tone = tone;
            this.step = step;
            this.pill = pill;
            this.label = label;
            this.title = title;
            this.detail = detail;
        }
    }

    /** Thiếu gì thì nói đúng một việc phải làm trước; đủ rồi thì nói câu gọi. */
    public Hero hero() {
        if (!on) return new Hero(Tone.OFF, Step.TURN_ON, "Đang tắt", WAKE, PHRASE, "Nói câu này thì Gemini không mở nữa. Bấm icon vẫn mở như thường.");
        if (!google) return todo(Step.GOOGLE, "Chưa dùng được", "Chưa chọn Google làm trợ lý", "Chưa chọn thì không mở được Gemini.");
        if (read() != Mark.YES) return step(1, Step.READ, "Cho app đọc thông báo",
                "Nhờ quyền này máy giữ cho app chạy. App không đọc nội dung thông báo và không có quyền mạng.");
        if (open() == Mark.NO) return step(2, Step.OPEN, "Cho app hiện trên ứng dụng khác", "Có mục này Gemini mới tự mở đè lên thứ đang xem.");
        if (open() == Mark.PART) return step(2, Step.POPUP, "Bật thêm một mục của vivo",
                "Trong Thông tin app, vào Quyền, bật 后台弹出界面 (Background pop-ups).");
        if (!mayStay && !stayAsked) return step(3, Step.STAY, "Cho app chạy nền", "Thiếu mục này thì về màn hình chính gọi lúc được lúc không.");
        if (!listening) return todo(Step.READ, "Đang chờ máy", "Máy chưa nối với app",
                "Chờ vài giây. Không được thì tắt rồi bật lại quyền Đọc thông báo.");
        if (!known()) {
            if (clash) return todo(Step.COPY, "Có lúc không ăn", "Khó nhận ra trợ lý",
                    "Gemini và trợ lý kia mở micro giống hệt nhau nên app chỉ còn dựa vào thông báo của nó. Sao chép chẩn đoán rồi báo lỗi ở trang GitHub của app.");
            if (tries > 0) return speak("Nói lần nữa", (tries == 1 ? "App đã thấy trợ lý mở micro." : "Hai lần vừa rồi chưa giống nhau.")
                    + " Đợi nó tắt rồi nói lần nữa cho chắc.");
            if (calls == 0) return speak("Nói thử", "Cứ để màn hình này mở rồi nói, hoặc nói câu gọi mà máy đang dùng. App sẽ nhớ cách nhận ra trợ lý.");
        }
        return new Hero(Tone.GOOD, Step.NONE, "Đang hoạt động", WAKE, PHRASE,
                calls > 0 ? "" : "Đã nhận ra trợ lý. Về màn hình chính nói thử.");
    }

    private static Hero todo(Step step, String pill, String title, String detail) {
        return new Hero(Tone.TODO, step, pill, "", title, detail);
    }

    private static Hero step(int number, Step step, String title, String detail) {
        return todo(step, "Bước " + number + " trên 4", title, detail);
    }

    private static Hero speak(String label, String detail) {
        return new Hero(Tone.TODO, Step.NONE, "Bước 4 trên 4", label, PHRASE, detail);
    }

    /** Đã phân biệt được trợ lý với Gemini. */
    public boolean known() {
        return byFrame || byMic && !clash;
    }

    public Mark read() {
        return mayRead ? Mark.YES : Mark.NO;
    }

    public Mark open() {
        return !mayOpen ? Mark.NO : blocked || Boolean.FALSE.equals(vivoMayOpen) ? Mark.PART : Mark.YES;
    }

    public Mark stay() {
        return mayStay ? Mark.YES : Mark.NO;
    }

    /** App này có được hiện trên màn hình khoá không. Gemini mà còn mở ra được thì cửa sổ của app này đã hiện được. */
    public Mark lockedApp() {
        return allowed(lockedOk, locked == Locked.APP, locked == Locked.SHOWN || locked == Locked.GEMINI);
    }

    public Mark lockedGoogle() {
        return allowed(googleLockedOk, locked == Locked.GEMINI, locked == Locked.SHOWN);
    }

    /** Máy cho xem thì tin máy; không thì xét lần gọi gần nhất. */
    private static Mark allowed(Boolean said, boolean blocked, boolean worked) {
        if (Boolean.FALSE.equals(said)) return Mark.NO;
        if (blocked) return Mark.BLOCKED;
        return said != null || worked ? Mark.YES : Mark.UNKNOWN;
    }

    public boolean permissionsMissing() {
        return read().missing() || open().missing() || stay().missing();
    }

    public boolean lockMissing() {
        return lockedApp().missing() || lockedGoogle().missing();
    }
}
