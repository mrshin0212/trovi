package io.github.mrshin0212.trovi.core;

/**
 * Khung của trợ lý vivo hiện lên hay tắt đi, biết được nhờ chuông đánh thức. Nó giúp hai việc. Có lúc trợ lý mở micro mà máy không nêu
 * tên nó (đo trên X200 Pro lúc khoá máy): khung vừa hiện lên là bằng chứng thay cho cái tên. Và có máy không cho biết trợ lý mở micro
 * nữa (X200 Pro từ khi lên Android 17): chờ một chút mà không thấy micro thì xét theo chính cái khung và tiếng trợ lý chào.
 */
public final class Frame {
    /** Khung hiện và micro mở cách nhau không quá chừng này thì là cùng một lần gọi. Trên máy thật chưa tới 0,7 giây. */
    public static final long NEAR = 3000;
    /** Khung hiện rồi thì chờ trợ lý mở micro lâu nhất chừng này. */
    public static final long WAIT = 1200;
    /** Trợ lý cất tiếng chào thì chừng này nữa là nó bắt đầu nghe (X200 Pro: 0,3 đến 0,4 giây), khỏi chờ hết WAIT. */
    public static final long GREETING = 350;
    /** Chưa biết máy này có cho thấy micro không thì chờ thêm chừng này, kẻo micro sắp hiện ra mà đã vội xét theo khung. */
    public static final long UNSURE = 400;
    private static final long NEVER = Long.MIN_VALUE / 2;
    /** Loại khung X200 Pro dùng mỗi khi trợ lý nghe thấy câu gọi. Máy khác có thể dùng số khác, khi đó phải nghe nó chào mới chắc. */
    private static final String SUMMONED = "2";
    /** Android xếp tiếng của các trợ lý vào loại này (AudioAttributes.USAGE_ASSISTANT). */
    private static final String ASSISTANT = "16/";

    private long shownAt = NEVER, doubtAt = NEVER;
    private int doubt;
    private boolean waiting, summoned, greeted;

    /** @param value cài đặt của vivo: số khác 0 là khung đang hiện */
    public void bell(String value, long now) {
        waiting = value != null && value.matches("[1-9][0-9]*");
        shownAt = waiting ? now : NEVER;
        summoned = SUMMONED.equals(value);
        greeted = false;
    }

    /** Khung vừa hiện lên. */
    public boolean fresh(long now) {
        return now - shownAt <= NEAR;
    }

    /** Khung đang hiện và còn chờ xem trợ lý có mở micro không. */
    public boolean waiting() {
        return waiting;
    }

    /**
     * Lần khung hiện này để micro trả lời: trợ lý vừa mở nó, hoặc đã biết máy này cho thấy nó.
     *
     * @return true nếu đang chờ đúng chuyện đó
     */
    public boolean leaveToMic() {
        boolean was = waiting;
        waiting = false;
        return was;
    }

    /**
     * Có app vừa phát tiếng.
     *
     * @param kind loại tiếng/loại nội dung, theo số của Android
     * @return true nếu đó là tiếng trợ lý chào của lần khung hiện này
     */
    public boolean greeted(String kind) {
        if (!waiting || greeted || !kind.startsWith(ASSISTANT)) return false;
        greeted = true;
        return true;
    }

    /** Hết giờ chờ mà không thấy micro: chỉ nhìn khung thì có phải lời gọi không. Mỗi lần khung hiện chỉ trả lời một lần. */
    public boolean call() {
        return leaveToMic() && (summoned || greeted);
    }

    /** Có lần mở micro đúng kiểu trợ lý mà thiếu tên, khung thì chưa thấy hiện: nhớ lại chờ chuông. */
    public void doubt(int session, long now) {
        doubt = session;
        doubtAt = now;
    }

    /** Chuông vừa kêu: lần mở micro nào phải xét lại, null là không có. */
    public Integer again(long now) {
        return fresh(now) && now - doubtAt <= NEAR ? doubt : null;
    }
}
