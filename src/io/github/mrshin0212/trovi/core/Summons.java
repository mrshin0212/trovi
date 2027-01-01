package io.github.mrshin0212.trovi.core;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * Nghe câu gọi ("Hi, Jovi") là việc của trợ lý có sẵn trong máy vivo. Nó thức dậy thì để lộ dấu hiệu: treo một thông báo, hoặc
 * mở micro. Lớp này xét dấu hiệu đó có phải là một lời gọi mới, tức là có nên mở Gemini đè lên không. Thời gian là mili giây của
 * đồng hồ máy; mỗi thông báo hay mỗi lần mở micro có một tên riêng (key).
 */
public final class Summons {
    public enum Verdict {
        CALL,
        /** Thông báo đang treo sẵn, chỉ đổi nội dung. */
        UPDATED,
        /** Tới tay ta quá trễ: máy vừa cho app ngủ, giờ mới giao. Mở Gemini lúc này là mở không đúng lúc. */
        LATE,
        /** Vẫn là lần gọi vừa rồi. */
        RESTING,
        /** Không phải trợ lý mở micro mà là app khác, thường là Gemini. */
        OTHER,
        /** Gemini đang hiện và đang nghe rồi, gọi nữa là nó làm lại từ đầu. */
        BUSY,
        /** Gọi quá dày, tạm dừng để khỏi thành vòng lặp với trợ lý kia. */
        PAUSED,
        OFF
    }

    /** Thông báo tới trễ hơn chừng này thì bỏ. */
    public static final long LATE = 5000;
    /** Gọi xong thì nghỉ ít nhất chừng này: một lần thức dậy trợ lý có thể để lộ hai dấu hiệu. */
    public static final long REST = 4000;
    /** Trợ lý gỡ dấu hiệu cũ rồi đưa cái mới ra trong chừng này thì vẫn là lần gọi cũ. */
    public static final long QUIET = 1500;
    /** Dấu hiệu của lần gọi trước còn nguyên thì chưa có lần gọi mới, nhưng chỉ tới chừng này: nó có thể bị bỏ quên. */
    public static final long LONGEST = 60000;
    /** Gọi tới chừng này lần trong một phút thì tạm dừng. */
    public static final int MANY = 8;
    public static final long PAUSE = 120000;
    /** Mở Gemini xong thì trong chừng này nó mở micro. */
    public static final long GEMINI = 6000;
    private static final long MINUTE = 60000;
    private static final String MIC = "micro ", FRAME = "khung";

    private final Set<String> present = new HashSet<>();
    /** Các dấu hiệu thuộc lần gọi gần nhất, và lúc cái cuối cùng biến mất. */
    private final Set<String> last = new HashSet<>();
    private long lastOver;
    /** Dấu hiệu làm ta gọi Gemini lần gần nhất: chắc chắn là của trợ lý. */
    private String called;
    private final Deque<Long> calls = new ArrayDeque<>();
    private long pausedAt = -1;
    private long geminiAt = Long.MIN_VALUE / 2;
    /** Đã mở Gemini mà chưa thấy app nào mở micro. */
    private boolean awaited;
    /** Lần mở micro của Gemini mà chưa tắt, null nếu không có hoặc không rõ. */
    private String gemini;

    /** Vừa nối (lại) với hệ thống: lúc này chỉ còn đúng những dấu hiệu này, và chúng không phải là lời gọi mới. */
    public void reset(Collection<String> keys) {
        present.clear();
        present.addAll(keys);
        last.retainAll(present);
        if (!present.contains(gemini)) gemini = null;
    }

    /** Tên của một lần mở micro. */
    public static String micKey(int session) {
        return MIC + session;
    }

    /** Dấu hiệu này đã xét rồi và chưa hết. */
    public boolean knows(String key) {
        return present.contains(key) || key.equals(gemini);
    }

    /** Những gì phải nhớ nếu máy tắt hẳn app, mỗi thứ một dòng. */
    public String save() {
        StringBuilder s = new StringBuilder();
        s.append(geminiAt).append('\n').append(awaited).append('\n').append(gemini).append('\n').append(called).append('\n');
        for (long at : calls) s.append(at).append(' ');
        for (String key : last) s.append('\n').append(key);
        return s.toString();
    }

    /**
     * App vừa chạy lại từ đầu vì máy đã tắt nó: nhớ lại như chưa hề bị tắt.
     *
     * @param open những lần mở micro còn đang mở lúc này
     */
    public void restore(String saved, Collection<String> open) {
        if (saved.isEmpty()) return;
        String[] lines = saved.split("\n", -1);
        geminiAt = Long.parseLong(lines[0]);
        awaited = Boolean.parseBoolean(lines[1]);
        if (open.contains(lines[2])) gemini = lines[2];
        called = lines[3];
        for (String at : lines[4].split(" ")) if (!at.isEmpty()) calls.addLast(Long.parseLong(at));
        for (int i = 5; i < lines.length; i++) {
            // Thông báo nào còn treo thì chưa biết, lát nữa máy nối với app mới hỏi được.
            if (!lines[i].startsWith(MIC) || open.contains(lines[i])) last.add(lines[i]);
        }
        present.addAll(last);
    }

    /** Dấu hiệu này vừa hết. */
    public void removed(String key, long now) {
        if (last.contains(key)) lastOver = now;
        forget(key);
    }

    /** Dấu hiệu này đã hết từ lúc nào không biết, vì máy cho app ngủ: đừng tính là vừa mới hết. */
    public void forget(String key) {
        present.remove(key);
        last.remove(key);
        if (key.equals(gemini)) gemini = null;
    }

    /** Khung của trợ lý vừa hiện hay vừa tắt: dấu hiệu tới sau lúc này không còn là của lần gọi trước đưa ra lại. */
    public void window() {
        lastOver = Long.MIN_VALUE / 2;
        forget(FRAME);
    }

    /** Khung của trợ lý hiện mà máy không cho biết nó mở micro: chính cái khung là dấu hiệu, và mỗi lần hiện là một lần gọi mới. */
    public Verdict frame(boolean on, long now) {
        window();
        last.clear();
        return posted(FRAME, 0, on, now);
    }

    /** @param age dấu hiệu này có từ bao lâu trước khi tới tay ta */
    public Verdict posted(String key, long age, boolean on, long now) {
        boolean fresh = present.add(key);
        if (!on) return Verdict.OFF;
        if (!fresh) return Verdict.UPDATED;
        if (age > LATE) return Verdict.LATE;
        if (pausedAt >= 0) {
            if (now - pausedAt < PAUSE) return Verdict.PAUSED;
            pausedAt = -1;
            calls.clear();
        }
        if (sameCall(now)) {
            last.add(key);
            return Verdict.RESTING;
        }
        last.clear();
        last.add(key);
        called = key;
        while (!calls.isEmpty() && now - calls.peekFirst() >= MINUTE) calls.removeFirst();
        calls.addLast(now);
        if (calls.size() >= MANY) pausedAt = now;
        return Verdict.CALL;
    }

    /** Ta vừa mở Gemini, do bấm icon hay do trợ lý thức dậy. */
    public void opening(long now) {
        geminiAt = now;
        awaited = true;
    }

    /** Hỏi trước tiên, mỗi khi có app mở micro: phải của Gemini không? Nó hiện lên là mở micro, nên lần đầu sau khi mở nó là của nó. */
    public boolean gemini(String key, long now) {
        boolean first = awaited && now - geminiAt < GEMINI;
        awaited = false;
        if (first) gemini = key;
        return first;
    }

    /**
     * Micro vừa mở đúng kiểu của trợ lý. Gemini có thể mở y hệt, và micro của nó còn mở thêm vài giây sau khi bị tắt. Mỗi lúc Android
     * chỉ cho một app nghe, nên nhìn cái nào đang bị bịt thì biết cái nào của ai.
     *
     * @param muted những lần mở đang bị bịt vì có app khác đang nghe, kể cả chính lần này
     */
    public Verdict mic(String key, Collection<String> muted, boolean on, long now) {
        boolean heard = !muted.contains(key);
        if (on && heard && !Collections.disjoint(last, muted)) {
            // Vừa giành micro của trợ lý thì không phải là trợ lý.
            if (now - geminiAt < GEMINI || muted.contains(called)) {
                gemini = key;
                return Verdict.OTHER;
            }
            last.removeAll(muted);
        }
        if (on && gemini != null && heard == muted.contains(gemini)) {
            // Micro của Gemini và lần mở này, chỉ một cái được nghe.
            if (!heard) {
                last.add(key);
                return Verdict.BUSY;
            }
            if (resting(now)) {
                // Chưa thể có lời gọi mới: hoá ra cái trước là của trợ lý, cái này mới là của Gemini.
                last.add(gemini);
                gemini = key;
                return Verdict.OTHER;
            }
            // Trợ lý vừa thức dậy, và Gemini không còn nghe được nữa: không cần xét trợ lý đã nghỉ đủ lâu chưa.
            last.clear();
            lastOver = now - QUIET;
        }
        return posted(key, 0, on, now);
    }

    /** Vừa gọi xong, chưa thể có lời gọi mới. */
    private boolean resting(long now) {
        return !calls.isEmpty() && now - calls.peekLast() < REST;
    }

    private boolean sameCall(long now) {
        return resting(now) || !calls.isEmpty() && now - calls.peekLast() < LONGEST && (!last.isEmpty() || now - lastOver < QUIET);
    }
}
