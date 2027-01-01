import io.github.mrshin0212.trovi.core.Advice;
import io.github.mrshin0212.trovi.core.Assistant;
import io.github.mrshin0212.trovi.core.Brief;
import io.github.mrshin0212.trovi.core.CallType;
import io.github.mrshin0212.trovi.core.Ear;
import io.github.mrshin0212.trovi.core.Flow;
import io.github.mrshin0212.trovi.core.Journal;
import io.github.mrshin0212.trovi.core.Frame;
import io.github.mrshin0212.trovi.core.MicLesson;
import io.github.mrshin0212.trovi.core.MicOpen;
import io.github.mrshin0212.trovi.core.Summons;
import io.github.mrshin0212.trovi.core.Summons.Verdict;
import io.github.mrshin0212.trovi.core.VivoAssistant;
import io.github.mrshin0212.trovi.core.VoiceSetup;
import io.github.mrshin0212.trovi.core.VoiceSetup.Hero;
import io.github.mrshin0212.trovi.core.VoiceSetup.Locked;
import io.github.mrshin0212.trovi.core.VoiceSetup.Mark;
import io.github.mrshin0212.trovi.core.VoiceSetup.Step;
import io.github.mrshin0212.trovi.core.VoiceSetup.Tone;
import io.github.mrshin0212.trovi.core.Wait;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Thử phần quyết định bằng java thường (không cần Android). In "SỐ BÀI: n, HỎNG: m" ở cuối. */
public class CoreTest {
    static int total, failed;

    /** Micro vừa mở, xét đúng thứ tự như Watch.opened(). */
    static Verdict mic(Summons s, String key, List<String> muted, boolean on, long now) {
        return s.gemini(key, now) ? Verdict.OTHER : s.mic(key, muted, on, now);
    }

    /** App bị tắt hẳn rồi chạy lại, lúc đó chỉ còn những micro này đang mở. */
    static Summons again(Summons before, String... open) {
        Summons after = new Summons();
        after.restore(before.save(), Arrays.asList(open));
        return after;
    }

    static void eq(String name, Object want, Object got) {
        total++;
        if (want == null ? got == null : want.equals(got)) return;
        failed++;
        System.out.println("HỎNG: " + name + " | muốn " + want + " | được " + got);
    }

    static void has(String name, List<String> lines, String part, boolean want) {
        boolean found = false;
        for (String s : lines) found |= s.contains(part);
        eq(name, want, found);
    }

    static final String GSA = "com.google.android.googlequicksearchbox/com.google.android.voiceinteraction.GsaVoiceInteractionService";
    static final String VIVO = "com.vivo.assistant/.VoiceService";

    public static void main(String[] a) {
        // --- Trợ lý mặc định đang là ai ---
        eq("Google là trợ lý", Assistant.Kind.GOOGLE, Assistant.read(GSA, GSA, true).kind);
        eq("tên gói Google", "com.google.android.googlequicksearchbox", Assistant.read(GSA, GSA, true).pkg);
        eq("dịch vụ là Google dù dòng kia trống", Assistant.Kind.GOOGLE, Assistant.read(GSA, null, true).kind);
        eq("chọn Google nhưng dịch vụ trống", Assistant.Kind.GOOGLE_NOT_RUNNING, Assistant.read("", GSA, true).kind);
        eq("chọn Google nhưng dịch vụ null", Assistant.Kind.GOOGLE_NOT_RUNNING, Assistant.read(null, GSA, true).kind);
        eq("chưa chọn ai (trống)", Assistant.Kind.NONE, Assistant.read("", "", true).kind);
        eq("chưa chọn ai (null)", Assistant.Kind.NONE, Assistant.read(null, null, true).kind);
        eq("app khác", Assistant.Kind.OTHER, Assistant.read(VIVO, VIVO, true).kind);
        eq("tên gói app khác", "com.vivo.assistant", Assistant.read(VIVO, VIVO, true).pkg);
        eq("dịch vụ của app khác thắng dòng trợ lý", Assistant.Kind.OTHER, Assistant.read(VIVO, GSA, true).kind);
        eq("app khác không có dịch vụ thoại", Assistant.Kind.OTHER, Assistant.read(null, VIVO, true).kind);
        eq("gói tên na ná Google không phải Google", Assistant.Kind.OTHER,
                Assistant.read("com.google.android.googlequicksearchbox.gia/.X", null, true).kind);
        eq("máy không cho đọc", Assistant.Kind.UNREADABLE, Assistant.read(null, null, false).kind);

        // --- Có nên gọi không: chỉ dừng khi biết chắc là gọi nhầm người ---
        eq("gọi khi là Google", true, Assistant.read(GSA, GSA, true).worthCalling());
        eq("gọi khi không đọc được", true, Assistant.read(null, null, false).worthCalling());
        eq("vẫn gọi khi Google chưa chạy", true, Assistant.read("", GSA, true).worthCalling());
        eq("không gọi khi chưa chọn ai", false, Assistant.read("", "", true).worthCalling());
        eq("không gọi khi là app khác", false, Assistant.read(VIVO, VIVO, true).worthCalling());

        // --- Cách gọi: con số này quyết định Gemini mở ra để nghe hay để gõ ---
        // Mã app Google 17.85: số 2 luôn bật micro; số 7 và 10 luôn mở bàn phím; 1, 5, 6 tuỳ máy; 3, 8, 9 dẫn sang thứ khác.
        CallType head = CallType.saved(0);
        eq("chưa lưu gì thì gọi bằng số 2, số luôn bật micro", 2, head.number);
        eq("số lạ trong sổ thì về số 2", 2, CallType.saved(99).number);
        eq("bản 1.0 không lưu gì, nhưng số 7 cũng phải về số 2", 2, CallType.saved(7).number);
        Set<CallType> seen = EnumSet.noneOf(CallType.class);
        CallType t = head;
        do {
            seen.add(t);
            eq("đọc lại đúng cách đã lưu: " + t, t, CallType.saved(t.number));
            eq("không bao giờ dùng số luôn mở bàn phím hay mở thứ khác: " + t, false,
                    t.number == 7 || t.number == 8 || t.number == 10 || t.number == 3 || t.number == 9);
            t = t.next();
        } while (t != head && seen.size() < 20);
        eq("bấm đổi mãi thì đi hết mọi cách rồi về cách đầu", EnumSet.allOf(CallType.class), seen);
        eq("có bốn cách để thử", 4, seen.size());
        eq("mô tả cách đầu", "1/4, bóp máy (số 2)", head.describe());
        eq("mô tả cách hai", "2/4, giữ nút nguồn (số 6)", head.next().describe());

        // --- Trình tự một lần bấm ---
        Flow f = new Flow(1000, false);
        eq("chưa có tiêu điểm thì chờ", Flow.Step.WAIT, f.tick(1000));
        f.focus(true, 1050);
        eq("có tiêu điểm thì gọi", Flow.Step.CALL, f.tick(1050));
        f.called(false, 1051);
        eq("hệ thống chưa nhận thì gọi lại", Flow.Step.CALL, f.tick(1150));
        f.called(true, 1151);
        eq("nhận rồi thì chờ, không gọi lần hai", Flow.Step.WAIT, f.tick(1250));
        eq("chưa xong khi Gemini chưa hiện", false, f.shown());
        f.focus(false, 1800);
        eq("Gemini hiện thì đóng", Flow.Step.CLOSE, f.tick(1800));
        eq("hiện ngay thì không phải nhờ đánh thức", false, f.neededWake());
        eq("đã hiện", true, f.shown());
        eq("mốc nhận", 151L, f.acceptedAfter());
        eq("mốc hiện", 800L, f.shownAfter());
        eq("không lỗi", Flow.Problem.NONE, f.problem());

        // Mất tiêu điểm TRƯỚC khi được nhận (kéo bảng thông báo xuống) thì không phải Gemini hiện.
        f = new Flow(0, false);
        f.focus(true, 10);
        f.focus(false, 20);
        eq("mất tiêu điểm sớm thì chờ", Flow.Step.WAIT, f.tick(30));
        eq("mất tiêu điểm sớm không tính là đã hiện", false, f.shown());
        f.focus(true, 40);
        eq("lấy lại tiêu điểm thì gọi", Flow.Step.CALL, f.tick(40));

        // Hệ thống từ chối mãi.
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(false, 1);
        eq("sát hạn nhận vẫn gọi", Flow.Step.CALL, f.tick(Flow.ACCEPT_LIMIT - 1));
        f.called(false, Flow.ACCEPT_LIMIT - 1);
        eq("tới hạn nhận thì báo", Flow.Step.REPORT, f.tick(Flow.ACCEPT_LIMIT));
        eq("lỗi: hệ thống từ chối", Flow.Problem.REFUSED, f.problem());
        eq("mốc nhận khi chưa nhận", -1L, f.acceptedAfter());

        // Có màn hình khác che từ đầu, thường là chính Gemini của lần bấm trước: hệ thống không nhận lệnh.
        // Phải lặng lẽ đóng; bật màn hình Kiểm tra lúc này là đè lên Gemini.
        f = new Flow(0, false);
        f.called(false, Flow.FOCUS_WAIT);
        eq("bị che thì vẫn thử tới hạn", Flow.Step.CALL, f.tick(Flow.ACCEPT_LIMIT - 1));
        eq("bị che tới hạn thì đóng, không báo", Flow.Step.CLOSE, f.tick(Flow.ACCEPT_LIMIT));
        eq("lý do: bị che", Flow.Problem.COVERED, f.problem());
        eq("bị che không tính là đã hiện", false, f.shown());
        eq("vẫn đòi đóng ở nhịp sau", Flow.Step.CLOSE, f.tick(Flow.ACCEPT_LIMIT + 80));
        eq("bị che thì giữ nguyên thói quen", 1, f.habit(1));

        // Máy đang khoá thì có lúc Android giữ cửa sổ của ta đúng 5 giây mới cho hiện, và trong lúc đó từ chối mọi lệnh gọi.
        f = new Flow(0, false);
        for (long at = 0; at <= 5400 && f.calls() == 0; at += 80) if (f.tick(at) == Flow.Step.CALL) f.called(at >= 5100, at);
        eq("cửa sổ bị giữ 5 giây thì gọi được ngay sau đó", 1, f.calls());

        // Bấm icon lần nữa khi lần trước còn đang chạy thì để nó chạy tiếp, không làm lại từ đầu.
        f = new Flow(0, true);
        eq("vừa bấm xong là đang chạy", true, f.underway());
        f.focus(true, 0);
        f.woke(1);
        eq("đang đánh thức là đang chạy", true, f.underway());
        f.awake(200);
        f.called(true, 300);
        eq("gọi rồi, chờ hiện là đang chạy", true, f.underway());
        f.focus(false, 900);
        eq("Gemini vừa hiện, đang đóng: vẫn là lần này", true, f.underway());
        f.focus(true, 5000);
        eq("Gemini tắt rồi mà bấm nữa thì là lần mới", false, f.underway());
        f = new Flow(0, false);
        f.focus(true, 0);
        f.tick(Flow.ACCEPT_LIMIT);
        eq("báo lỗi rồi mà bấm nữa thì là lần mới", false, f.underway());

        // Máy đang khoá thì phải ở lại bên dưới tới khi Gemini tắt; không khoá thì đóng ngay như thường.
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 100);
        f.focus(false, 900);
        eq("không khoá: Gemini hiện là đóng được", true, f.mayLeave(false, -1, 900));
        eq("khoá: Gemini đang hiện thì ở lại", false, f.mayLeave(true, -1, 900));
        eq("khoá: hiện bao lâu cũng ở lại", false, f.mayLeave(true, -1, 600000));
        f.focus(true, 700000);
        eq("khoá: tiêu điểm vừa về thì chưa chắc Gemini đã tắt", false, f.mayLeave(true, -1, 700000 + Flow.GONE_AFTER - 1));
        f.focus(true, 700500);
        eq("khoá: máy báo lại lần nữa vẫn tính từ lúc tiêu điểm về", true, f.mayLeave(true, -1, 700000 + Flow.GONE_AFTER));
        f.focus(false, 701000);
        eq("khoá: Gemini chỉ đổi khung thì vẫn ở lại", false, f.mayLeave(true, -1, 750000));
        f.focus(true, 760000);
        eq("khoá: tiêu điểm về lần sau thì đếm lại từ đầu", false, f.mayLeave(true, -1, 760000 + Flow.GONE_AFTER - 1));
        eq("khoá: Gemini tắt hẳn thì đóng được", true, f.mayLeave(true, -1, 760000 + Flow.GONE_AFTER));
        f.focus(false, 770000);
        eq("khoá: Gemini vừa mở ra cả một màn hình thì đợi xem nó có bị che không", false, f.mayLeave(true, Flow.OWN_SCREEN_AFTER - 1, 770000));
        eq("khoá: màn hình đó đứng được thì không cần ta nữa", true, f.mayLeave(true, Flow.OWN_SCREEN_AFTER, 770000));
        eq("đang ở lại mà máy được mở khoá thì đóng được ngay", true, f.mayLeave(false, -1, 760000));

        // Có máy không báo tiêu điểm, hoặc khung Gemini lần trước còn che: chờ một nhịp rồi cứ gọi, hệ thống tự xét.
        f = new Flow(0, false);
        eq("chưa có tiêu điểm thì chờ một nhịp", Flow.Step.WAIT, f.tick(Flow.FOCUS_WAIT - 1));
        eq("quá nhịp thì cứ gọi", Flow.Step.CALL, f.tick(Flow.FOCUS_WAIT));
        f.called(true, Flow.FOCUS_WAIT);
        eq("gọi xong vẫn không có tiêu điểm thì chờ", Flow.Step.WAIT, f.tick(Flow.FOCUS_WAIT + Flow.FOCUS_BACK - 1));
        eq("vẫn bị che thì đó là Gemini", Flow.Step.CLOSE, f.tick(Flow.FOCUS_WAIT + Flow.FOCUS_BACK));
        eq("mốc hiện là lúc gọi", Flow.FOCUS_WAIT, f.shownAfter());
        f = new Flow(0, true);
        eq("không có tiêu điểm thì bỏ bước đánh thức sẵn", Flow.Step.CALL, f.tick(Flow.FOCUS_WAIT));

        // Nhận rồi mà Gemini không hiện. Hạn tính từ lúc nhận, không từ lúc bấm.
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 2000);
        eq("sát hạn hiện chưa báo lỗi", false, f.tick(2000 + Flow.SHOW_LIMIT - 1) == Flow.Step.REPORT);
        eq("tới hạn hiện thì báo", Flow.Step.REPORT, f.tick(2000 + Flow.SHOW_LIMIT));
        eq("lỗi: Gemini không hiện", Flow.Problem.NOT_SHOWN, f.problem());
        eq("mốc hiện khi chưa hiện", -1L, f.shownAfter());

        // Báo rồi thì thôi, không báo lần hai.
        eq("báo một lần", Flow.Step.WAIT, f.tick(2000 + Flow.SHOW_LIMIT + 1));

        // App Google bị máy tắt nền hoặc đóng băng: lần gọi đầu không ra gì. Đánh thức nó rồi gọi lại.
        final long w = 100 + Flow.CALL_AGAIN;
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 100);
        eq("chưa tới nhịp gọi lại thì chờ", Flow.Step.WAIT, f.tick(w - 1));
        eq("tới nhịp thì đánh thức trước", Flow.Step.WAKE, f.tick(w));
        f.woke(w);
        eq("đang đánh thức", true, f.waking());
        eq("màn hình đánh thức chưa đóng thì chưa gọi", Flow.Step.WAIT, f.tick(w + 80));
        f.awake(w + 300);
        eq("đóng rồi là hết đánh thức", false, f.waking());
        eq("đóng rồi thì gọi lại", Flow.Step.CALL, f.tick(w + 300));
        f.called(false, w + 300);
        eq("còn bị che thì thử lại ngay", Flow.Step.CALL, f.tick(w + 380));
        f.called(true, w + 380);
        eq("gọi lại xong thì chờ", Flow.Step.WAIT, f.tick(w + 381));
        eq("đếm số lần gọi", 2, f.calls());
        eq("mốc nhận là của lần gọi đầu", 100L, f.acceptedAfter());
        eq("lần đánh thức sau cũng chờ lâu gấp đôi", Flow.Step.WAIT, f.tick(w + 380 + 2 * Flow.CALL_AGAIN - 1));
        eq("vẫn chưa hiện thì đánh thức lần nữa", Flow.Step.WAKE, f.tick(w + 380 + 2 * Flow.CALL_AGAIN));
        eq("gọi lại không dời hạn báo lỗi", Flow.Step.REPORT, f.tick(100 + Flow.SHOW_LIMIT));

        // Tới hạn đúng lúc đang bị che (màn hình đánh thức, hoặc Gemini vừa hiện) thì chưa được báo:
        // báo là bật màn hình Kiểm tra đè lên Gemini (gặp trên máy ảo Android 16 chậm).
        final long end = 100 + Flow.SHOW_LIMIT;
        for (boolean back : new boolean[]{false, true}) {
            f = new Flow(0, false);
            f.focus(true, 0);
            f.called(true, 100);
            f.woke(end - 500);
            f.focus(false, end - 400);
            eq("tới hạn lúc đang đánh thức thì chờ", Flow.Step.WAIT, f.tick(end));
            f.awake(end + 300);
            eq("đánh thức xong, chưa biết ai che thì chờ", Flow.Step.WAIT, f.tick(end + 300 + Flow.FOCUS_BACK - 1));
            if (back) {
                f.focus(true, end + 300 + Flow.FOCUS_BACK);
                eq("quá hạn mà tiêu điểm về ta thì báo", Flow.Step.REPORT, f.tick(end + 300 + Flow.FOCUS_BACK));
                eq("lỗi: không hiện", Flow.Problem.NOT_SHOWN, f.problem());
            } else {
                eq("quá hạn mà tiêu điểm không về thì là Gemini", Flow.Step.CLOSE, f.tick(end + 300 + Flow.FOCUS_BACK));
                eq("không có lỗi", Flow.Problem.NONE, f.problem());
            }
        }

        // Màn hình đánh thức che bao lâu cũng không được nhầm là Gemini (máy chậm nó che vài giây).
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 100);
        f.woke(w);
        f.focus(false, w + 50);
        eq("bị che lâu vẫn chờ", Flow.Step.WAIT, f.tick(w + 3500));
        eq("bị che lâu vẫn chưa tính là hiện", false, f.shown());
        f.awake(w + 3600);
        eq("vừa đóng, chưa có lại tiêu điểm thì chờ", Flow.Step.WAIT, f.tick(w + 3610));
        f.focus(true, w + 3700);
        eq("có lại tiêu điểm thì gọi lại", Flow.Step.CALL, f.tick(w + 3700));
        f.called(true, w + 3701);
        f.focus(false, w + 4100);
        eq("sau đó mất tiêu điểm là Gemini hiện", Flow.Step.CLOSE, f.tick(w + 4100));
        eq("lần này nhờ đánh thức", true, f.neededWake());

        // App Google tỉnh dậy và nhận luôn lệnh cũ: màn hình đánh thức đóng rồi mà tiêu điểm không về ta nữa.
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 100);
        f.woke(w);
        f.focus(false, w + 50);
        f.awake(w + 300);
        eq("chưa đủ lâu thì chờ", Flow.Step.WAIT, f.tick(w + 300 + Flow.FOCUS_BACK - 1));
        eq("tiêu điểm không về thì là Gemini đang che", Flow.Step.CLOSE, f.tick(w + 300 + Flow.FOCUS_BACK));
        eq("mốc hiện là lúc màn hình đánh thức đóng", w + 300, f.shownAfter());
        eq("hiện trong lúc đánh thức cũng là nhờ đánh thức (lệnh cũ được nhận lúc nó tỉnh)", true, f.neededWake());

        // Nối được với app Google (nó đang chạy, không ngủ, và được giữ cho khỏi tắt): không cần màn hình đánh thức.
        f = new Flow(0, false);
        eq("mốc nối khi chưa nối", -1L, f.linkedAfter());
        f.focus(true, 10);
        eq("không chờ nối, gọi ngay", Flow.Step.CALL, f.tick(10));
        f.called(true, 10);
        f.linked(60);
        f.linked(900);
        eq("mốc nối là lần đầu", 60L, f.linkedAfter());
        eq("chưa tới nhịp thì chờ", Flow.Step.WAIT, f.tick(10 + Flow.CALL_AGAIN - 1));
        final long c2 = 10 + Flow.CALL_AGAIN;
        eq("đã nối thì gọi lại luôn, không đánh thức", Flow.Step.CALL, f.tick(c2));
        f.called(true, c2);
        eq("lần gọi lại sau chờ lâu gấp đôi", Flow.Step.WAIT, f.tick(c2 + 2 * Flow.CALL_AGAIN - 1));
        eq("đủ gấp đôi thì gọi nữa", Flow.Step.CALL, f.tick(c2 + 2 * Flow.CALL_AGAIN));
        f.focus(false, c2 + 500);
        eq("hiện", Flow.Step.CLOSE, f.tick(c2 + 500));
        eq("hiện mà không phải đánh thức", false, f.neededWake());
        eq("không phải đánh thức thì xoá thói quen", 0, f.habit(1));

        // Quen phải đánh thức, nhưng lần này nối được thì thôi khỏi đánh thức, và bỏ luôn thói quen.
        f = new Flow(0, true);
        f.linked(5);
        f.focus(true, 10);
        eq("nối được thì khỏi đánh thức sẵn", Flow.Step.CALL, f.tick(10));
        f.called(true, 11);
        f.focus(false, 400);
        eq("bỏ thói quen", 0, f.habit(5));
        eq("không đánh thức thì đừng ghi là có", false, f.woken());

        // Gemini mở kín màn hình ngay khi màn hình đánh thức vừa đóng: ta bị dừng mà chưa kịp có lại tiêu điểm.
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 100);
        f.woke(w);
        f.focus(false, w + 50);
        f.stopped(w + 100);
        eq("bị dừng vì màn hình đánh thức thì chưa phải Gemini", false, f.shown());
        f.awake(w + 300);
        f.stopped(w + 700);
        eq("bị che kín sau khi gọi là Gemini hiện", true, f.shown());
        eq("mốc hiện là lúc bị che", w + 700, f.shownAfter());
        eq("nhờ đánh thức", true, f.neededWake());
        f = new Flow(0, false);
        f.focus(true, 0);
        f.stopped(300);
        eq("chưa gọi được mà bị che kín thì không tính", false, f.shown());

        // Máy đã quen phải đánh thức: làm ngay từ đầu.
        f = new Flow(0, true);
        eq("chưa có tiêu điểm thì chưa đánh thức", Flow.Step.WAIT, f.tick(5));
        f.focus(true, 10);
        eq("đánh thức trước khi gọi", Flow.Step.WAKE, f.tick(10));
        f.woke(10);
        eq("đang đánh thức thì chưa gọi", Flow.Step.WAIT, f.tick(300));
        f.focus(false, 40);
        f.awake(600);
        eq("vừa đánh thức xong thì chờ tiêu điểm về", Flow.Step.WAIT, f.tick(600 + Flow.FOCUS_WAIT - 1));
        eq("tiêu điểm không về thì cứ gọi", Flow.Step.CALL, f.tick(600 + Flow.FOCUS_WAIT));
        eq("chưa gọi lần nào thì không tính là hiện", false, f.shown());
        f.focus(true, 2700);
        eq("có lại tiêu điểm thì gọi", Flow.Step.CALL, f.tick(2700));
        eq("hạn nhận tính từ lúc đánh thức xong", Flow.Step.CALL, f.tick(600 + Flow.ACCEPT_LIMIT - 1));
        f.called(true, 2701);
        f.focus(false, 2900);
        eq("hiện", Flow.Step.CLOSE, f.tick(2900));
        eq("đánh thức sẵn thì không biết có cần hay không", false, f.neededWake());
        eq("có đánh thức", true, f.woken());

        // Nhớ thói quen: hai lần liền cần đánh thức thì từ lần sau đánh thức sẵn; lâu lâu thử lại không đánh thức.
        Flow need = new Flow(0, false), fast = new Flow(0, false), first = new Flow(0, true), fail = new Flow(0, false);
        need.focus(true, 0); need.called(true, 1); need.woke(3000); need.awake(3100); need.called(true, 3200); need.focus(false, 3500);
        fast.focus(true, 0); fast.called(true, 1); fast.focus(false, 300);
        first.focus(true, 0); first.woke(1); first.awake(200); first.called(true, 300); first.focus(false, 500);
        eq("lần đầu cần đánh thức", 1, need.habit(0));
        eq("lần hai cần đánh thức", 2, need.habit(1));
        eq("nhanh thì xoá thói quen", 0, fast.habit(1));
        eq("không hiện thì giữ nguyên", 1, fail.habit(1));
        eq("một lần thì chưa", false, Flow.wakeFirst(1));
        eq("hai lần thì có", true, Flow.wakeFirst(2));
        int h = 2, uses = 0;
        while (Flow.wakeFirst(h) && uses < 100) { h = first.habit(h); uses++; }
        eq("đánh thức sẵn 10 lần rồi thử lại một lần không đánh thức", 10, uses);
        eq("thử lại mà vẫn cần thì bật lại ngay", true, Flow.wakeFirst(need.habit(h)));
        eq("thử lại mà không cần thì thôi hẳn", 0, fast.habit(h));

        // Đang chuyển sang Gemini (mất tiêu điểm) thì không được gọi chồng lên.
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 100);
        f.focus(false, 100 + Flow.CALL_AGAIN - 1);
        eq("mất tiêu điểm thì đóng, không gọi lại", Flow.Step.CLOSE, f.tick(100 + Flow.CALL_AGAIN));

        // Gọi lại mà hệ thống không nhận thì vẫn giữ hạn cũ, thử tiếp ở nhịp sau.
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 100);
        f.woke(w);
        f.awake(w + 100);
        f.called(false, w + 200);
        eq("gọi lại bị từ chối thì thử ngay nhịp kế", Flow.Step.CALL, f.tick(w + 201));
        eq("bị từ chối không tính là một lần gọi", 1, f.calls());

        // Đã báo lỗi rồi thì màn hình Kiểm tra che lên không được tính là Gemini hiện.
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 100);
        f.tick(100 + Flow.SHOW_LIMIT);
        f.focus(false, 200 + Flow.SHOW_LIMIT);
        eq("báo lỗi rồi thì không tính là đã hiện", false, f.shown());
        eq("báo lỗi rồi thì không đòi đóng", Flow.Step.WAIT, f.tick(300 + Flow.SHOW_LIMIT));
        eq("lỗi vẫn giữ nguyên", Flow.Problem.NOT_SHOWN, f.problem());

        // Máy chậm: chữ "Đang gọi" chỉ hiện khi đã chờ lâu.
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 100);
        eq("chưa hiện chữ chờ", false, f.slow(Flow.SLOW_AFTER - 1));
        eq("hiện chữ chờ", true, f.slow(Flow.SLOW_AFTER));
        f.focus(false, Flow.SLOW_AFTER + 1);
        eq("Gemini hiện rồi thì bỏ chữ chờ", false, f.slow(Flow.SLOW_AFTER + 2));

        // Trợ lý của vivo có thể giữ tiêu điểm suốt: vẫn gọi, nhưng không dám nói chắc là Gemini đã hiện.
        f = new Flow(0, false);
        eq("chưa có tiêu điểm thì chờ", Flow.Step.WAIT, f.tick(Flow.FOCUS_WAIT - 1));
        eq("chờ quá hạn thì gọi", Flow.Step.CALL, f.tick(Flow.FOCUS_WAIT));
        f.called(true, Flow.FOCUS_WAIT);
        eq("được nhận rồi thì chờ", Flow.Step.WAIT, f.tick(Flow.FOCUS_WAIT + 80));
        eq("chưa đóng thì chưa đoán gì", false, f.guessed());
        eq("không bao giờ có tiêu điểm thì đóng", Flow.Step.CLOSE, f.tick(Flow.FOCUS_WAIT + Flow.FOCUS_BACK));
        eq("nhưng Gemini đã hiện chỉ là đoán", true, f.guessed());
        f = new Flow(0, false);
        f.called(true, 80);
        f.focus(true, 90);
        eq("có tiêu điểm rồi mất thì chưa đoán", Flow.Step.WAIT, f.tick(100));
        f.focus(false, 300);
        eq("mất tiêu điểm là Gemini hiện", true, f.shown());
        eq("thấy tận mắt thì không phải đoán", false, f.guessed());

        // Dịch vụ trợ lý đã mất thì không thể là Gemini đang che: khung của trợ lý vivo giữ tiêu điểm suốt cũng phải báo hỏng, đừng lặng lẽ đóng.
        f = new Flow(0, false);
        f.dead(true);
        eq("dịch vụ mất vẫn cứ gọi, phòng khi nó chạy lại", Flow.Step.CALL, f.tick(Flow.ACCEPT_LIMIT - 1));
        f.called(false, Flow.ACCEPT_LIMIT - 1);
        eq("dịch vụ mất mà bị che tới hạn thì báo", Flow.Step.REPORT, f.tick(Flow.ACCEPT_LIMIT));
        eq("lỗi: máy từ chối", Flow.Problem.REFUSED, f.problem());
        f = new Flow(0, false);
        f.dead(true);
        f.dead(false);
        f.called(true, 3000);
        f.focus(true, 3010);
        f.focus(false, 3400);
        eq("dịch vụ chạy lại giữa chừng thì Gemini hiện như thường", Flow.Step.CLOSE, f.tick(3480));
        eq("và không có lỗi nào", Flow.Problem.NONE, f.problem());

        // --- Gọi lúc khoá máy xong thì biết được gì: chỉ nói app này bị chặn khi cửa sổ của nó chưa lần nào lên trên cùng ---
        f = new Flow(0, false);
        eq("chưa lên trên cùng, chưa gọi được: cửa sổ bị chặn", VoiceSetup.Locked.APP, VoiceSetup.Locked.of(f));
        f.focus(true, 100);
        f.focus(false, 200);
        eq("đã có lúc lên trên cùng thì không phải bị chặn", VoiceSetup.Locked.NONE, VoiceSetup.Locked.of(f));
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(false, Flow.ACCEPT_LIMIT - 1);
        f.tick(Flow.ACCEPT_LIMIT);
        eq("máy từ chối lệnh gọi cũng không phải bị chặn", VoiceSetup.Locked.NONE, VoiceSetup.Locked.of(f));
        f = new Flow(0, false);
        f.dead(true);
        eq("dịch vụ mất thì chưa kết luận được gì về màn hình khoá", VoiceSetup.Locked.NONE, VoiceSetup.Locked.of(f));
        f = new Flow(0, false);
        f.focus(true, 0);
        f.called(true, 100);
        eq("gọi rồi mà chưa thấy hiện: không chắc", VoiceSetup.Locked.NONE, VoiceSetup.Locked.of(f));
        f.focus(false, 300);
        eq("Gemini hiện", VoiceSetup.Locked.SHOWN, VoiceSetup.Locked.of(f));
        f = new Flow(0, false);
        f.called(true, 100);
        f.tick(100 + Flow.FOCUS_BACK);
        eq("Gemini hiện mà chỉ là đoán: không chắc", VoiceSetup.Locked.NONE, VoiceSetup.Locked.of(f));

        // --- Lời khuyên ---
        List<String> l = Advice.of(Assistant.Kind.GOOGLE, true, true, true, Flow.Problem.NONE, 5);
        eq("mọi thứ ổn: một dòng", 1, l.size());
        has("mọi thứ ổn", l, "Chưa thấy gì sai", true);
        l = Advice.of(Assistant.Kind.GOOGLE, false, true, true, Flow.Problem.NONE, 5);
        has("thiếu app Google", l, "Chưa cài app Google", true);
        l = Advice.of(Assistant.Kind.NONE, true, true, true, Flow.Problem.NONE, 5);
        has("chưa chọn trợ lý", l, "chọn Google", true);
        l = Advice.of(Assistant.Kind.OTHER, true, true, true, Flow.Problem.NONE, 5);
        has("trợ lý là app khác", l, "chọn Google", true);
        l = Advice.of(Assistant.Kind.GOOGLE, true, true, true, Flow.Problem.REFUSED, 5);
        has("từ chối: chọn lại", l, "chọn lại Google", true);
        has("từ chối nhưng đã có gói giọng nói", l, "Speech Recognition", false);
        l = Advice.of(Assistant.Kind.GOOGLE_NOT_RUNNING, true, true, false, Flow.Problem.NONE, 5);
        has("Google chưa chạy: chọn lại", l, "chọn lại Google", true);
        has("Google chưa chạy và thiếu gói giọng nói", l, "Speech Recognition", true);
        l = Advice.of(Assistant.Kind.GOOGLE, true, true, true, Flow.Problem.NOT_SHOWN, 5);
        has("không hiện: quyền cửa sổ nền", l, "后台弹出界面", true);
        l = Advice.of(Assistant.Kind.GOOGLE, true, true, true, Flow.Problem.COVERED, 5);
        has("bị che không phải là hỏng", l, "Chưa thấy gì sai", true);
        l = Advice.of(Assistant.Kind.GOOGLE, true, true, true, Flow.Problem.NONE, 0);
        has("âm lượng 0", l, "Âm lượng", true);
        has("âm lượng 0 thì không nghe được trả lời", l, "không nghe được", true);
        has("âm lượng 0 không phải lý do micro tắt", l, "micro", false);
        has("âm lượng 0 thì không nói là ổn", l, "Chưa thấy gì sai", false);
        l = Advice.of(Assistant.Kind.GOOGLE, true, true, true, Flow.Problem.NONE, 1);
        has("âm lượng 1 thì không nhắc", l, "Âm lượng", false);

        l = Advice.of(Assistant.Kind.GOOGLE, true, false, true, Flow.Problem.NONE, 5);
        has("app Google thiếu quyền micro", l, "quyền micro", true);
        has("chỉ đúng nút cần bấm", l, "Quyền của app Google", true);
        has("thiếu quyền micro thì không nói là ổn", l, "Chưa thấy gì sai", false);
        l = Advice.of(Assistant.Kind.GOOGLE, true, true, true, Flow.Problem.NONE, 5);
        has("đủ quyền micro thì không nhắc", l, "quyền micro", false);
        l = Advice.of(Assistant.Kind.GOOGLE, false, false, true, Flow.Problem.NONE, 5);
        has("chưa cài app Google thì khỏi nhắc quyền micro", l, "quyền micro", false);

        // --- Chữ hiện ngay lúc gọi hỏng: nói sai ở đâu, chưa biết thì thôi ---
        eq("đang gọi bình thường thì chưa có lý do gì", null, Advice.reason(Assistant.Kind.GOOGLE, Flow.Problem.NONE));
        eq("máy không cho đọc thì không đoán", null, Advice.reason(Assistant.Kind.UNREADABLE, Flow.Problem.NONE));
        eq("bị che không phải là hỏng", null, Advice.reason(Assistant.Kind.GOOGLE, Flow.Problem.COVERED));
        reason("dịch vụ trống thì biết ngay, khỏi đợi hết hạn", "Trợ lý Google chưa chạy", Assistant.Kind.GOOGLE_NOT_RUNNING, Flow.Problem.NONE);
        reason("cài đặt vẫn đúng mà máy từ chối", "Trợ lý Google chưa chạy", Assistant.Kind.GOOGLE, Flow.Problem.REFUSED);
        reason("nhận lệnh mà không hiện", "Đã gọi nhưng Gemini không hiện", Assistant.Kind.GOOGLE, Flow.Problem.NOT_SHOWN);
        reason("chưa chọn trợ lý", "Trợ lý mặc định chưa phải là Google", Assistant.Kind.NONE, Flow.Problem.NONE);
        reason("trợ lý là app khác", "Trợ lý mặc định chưa phải là Google", Assistant.Kind.OTHER, Flow.Problem.NONE);
        reason("đổi sang app khác sau lần bị từ chối", "Trợ lý mặc định chưa phải là Google", Assistant.Kind.OTHER, Flow.Problem.REFUSED);

        // --- Dòng chẩn đoán về dịch vụ nhận giọng nói: Android khởi động mà thấy nó trống hay trỏ sai thì xoá dịch vụ trợ lý ---
        eq("nhận giọng nói: null", "trống", Assistant.recognizer(null, false));
        eq("nhận giọng nói: chuỗi rỗng", "trống", Assistant.recognizer("", false));
        eq("nhận giọng nói: còn dùng được", GSA, Assistant.recognizer(GSA, true));
        eq("nhận giọng nói: trỏ tới thứ không còn", VIVO + ", không thấy trong máy", Assistant.recognizer(VIVO, false));

        voice();

        System.out.println("SỐ BÀI: " + total + ", HỎNG: " + failed);
        if (failed > 0) System.exit(1);
    }

    /** Lý do phải đúng, và phải là câu mở đầu của lời khuyên ở màn hình Kiểm tra: chạm vào chữ là sang đó, đừng nói hai chuyện khác nhau. */
    static void reason(String name, String want, Assistant.Kind who, Flow.Problem problem) {
        eq(name, want, Advice.reason(who, problem));
        eq(name + ": Kiểm tra nói cùng chuyện", true, Advice.of(who, true, true, true, problem, 5).get(0).startsWith(want));
    }

    /** Gọi bằng giọng nói: trợ lý của vivo treo thông báo thì mở Gemini đè lên. */
    static void voice() {
        // --- Thông báo nào là của trợ lý ---
        eq("gói thoại của vivo", true, VivoAssistant.is("com.vivo.agent", ""));
        eq("gói 蓝心小V", true, VivoAssistant.is("com.vivo.ai.copilot", ""));
        eq("gói vivo khác nhưng mang tên BlueLM", true, VivoAssistant.is("com.vivo.moi", "Trợ lý ảo BlueLM"));
        eq("gói vivo khác nhưng mang tên 小V", true, VivoAssistant.is("com.vivo.moi", "蓝心小V"));
        eq("app của người ngoài mang tên BlueLM thì không", false, VivoAssistant.is("com.example.x", "BlueLM"));
        eq("Jovi 助手 chỉ gợi ý việc, không phải trợ lý thoại", false, VivoAssistant.is("com.vivo.assistant", "Jovi 助手"));
        eq("app thường", false, VivoAssistant.is("com.zing.zalo", "Zalo"));
        eq("không đọc được tên app thì xét theo gói", false, VivoAssistant.is("com.vivo.moi", null));

        // --- Lời gọi mới hay không ---
        long t = 1_000_000;
        Summons s = new Summons();
        eq("trợ lý vừa hiện thì gọi", Verdict.CALL, s.posted("a", 40, true, t));
        eq("thông báo đó đổi chữ thì thôi", Verdict.UPDATED, s.posted("a", 40, true, t + 500));
        eq("đổi chữ sau một phút cũng thôi", Verdict.UPDATED, s.posted("a", 40, true, t + 60_000));
        s.removed("a", t + 60_000);
        eq("trợ lý tắt rồi hiện lại thì gọi", Verdict.CALL, s.posted("a", 40, true, t + 70_000));

        s = new Summons();
        s.posted("a", 0, true, t);
        eq("một lần gọi mà treo hai thông báo thì chỉ gọi một lần", Verdict.RESTING, s.posted("b", 0, true, t + 300));
        s.removed("a", t + 400); s.removed("b", t + 400);
        eq("chưa hết nghỉ", Verdict.RESTING, s.posted("a", 0, true, t + Summons.REST - 1));
        s.removed("a", t + Summons.REST - 1);
        eq("nghỉ đủ dài để qua một lần Gemini mở, đủ ngắn để gọi lại ngay", true, Summons.REST >= 3000 && Summons.REST <= 5000);
        s = new Summons();
        s.posted("a", 0, true, t);
        s.removed("a", t + 1000);
        eq("trợ lý tắt sớm, vừa hết nghỉ thì gọi", Verdict.CALL, s.posted("a", 0, true, t + Summons.REST));

        // Đang nói chuyện với Gemini mà gọi thêm lần nữa thì Gemini làm lại từ đầu. Trợ lý kia chưa tắt hẳn thì vẫn là lần gọi cũ.
        s = new Summons();
        s.posted("a", 0, true, t);
        eq("trợ lý còn hiện, treo thêm thông báo sau 20 giây: vẫn là lần gọi cũ", Verdict.RESTING, s.posted("b", 0, true, t + 20_000));
        s.removed("a", t + 21_000);
        eq("còn một thông báo của lần gọi cũ thì vẫn chưa gọi", Verdict.RESTING, s.posted("c", 0, true, t + 30_000));
        s.removed("b", t + 31_000); s.removed("c", t + 31_000);
        eq("vừa gỡ cái cũ là treo ngay cái mới: vẫn là lần gọi cũ", Verdict.RESTING, s.posted("d", 0, true, t + 31_000 + Summons.QUIET - 1));
        s.removed("d", t + 33_000);
        eq("tắt hẳn rồi thì là lần gọi mới", Verdict.CALL, s.posted("a", 0, true, t + 33_000 + Summons.QUIET));
        eq("im đủ để nối hai thông báo, ngắn hơn một lần nói lại câu gọi", true, Summons.QUIET >= 1000 && Summons.QUIET <= 2000);
        s = new Summons();
        s.posted("a", 0, true, t);
        eq("thông báo cũ quên gỡ thì chỉ giữ chỗ một phút", Verdict.RESTING, s.posted("b", 0, true, t + Summons.LONGEST - 1));
        s.removed("b", t + Summons.LONGEST - 1);
        eq("quá một phút thì gọi", Verdict.CALL, s.posted("b", 0, true, t + Summons.LONGEST));
        s.removed("b", t + Summons.LONGEST + 5000);
        eq("cái bị bỏ quên từ lần gọi trước nữa thì hết cản", Verdict.CALL, s.posted("c", 0, true, t + Summons.LONGEST + 10_000));
        s = new Summons();
        s.reset(Arrays.asList("cũ"));
        eq("thông báo có sẵn từ trước không cản lời gọi", Verdict.CALL, s.posted("a", 0, true, t));
        s.removed("a", t + 5_000);
        eq("và cũng không cản lời gọi sau", Verdict.CALL, s.posted("a", 0, true, t + 10_000));

        // Micro của Gemini mở đúng kiểu của trợ lý. Mở Gemini xong thì lần mở micro đầu tiên là của nó; ngoài ra, mỗi lúc Android chỉ cho
        // một app nghe, nên nhìn cái nào bị bịt thì biết cái nào của ai.
        List<String> nobody = Arrays.asList();
        s = new Summons();
        eq("micro của trợ lý mở thì gọi", Verdict.CALL, mic(s, "a", nobody, true, t));
        s.opening(t + 1100);
        eq("Gemini hiện lên, giành micro của trợ lý", Verdict.OTHER, mic(s, "g", Arrays.asList("a"), true, t + 3000));
        s.removed("a", t + 5000);
        eq("vừa tắt Gemini, micro của nó còn mở: gọi lại vẫn ăn", Verdict.CALL, mic(s, "b", Arrays.asList("g"), true, t + 6900));
        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        mic(s, "g", Arrays.asList("a"), true, t + 3000);
        s.removed("a", t + 5000);
        s.removed("g", t + 7900);
        eq("micro của Gemini vừa tắt xong: gọi lại vẫn ăn", Verdict.CALL, mic(s, "b", nobody, true, t + 8000));
        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        eq("Gemini mở rất chậm vẫn biết là nó, vì trợ lý đang nghe mà bị bịt", Verdict.OTHER, mic(s, "g", Arrays.asList("a"), true, t + 17_000));

        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.removed("a", t + 900);
        eq("trợ lý mở micro lần hai để nghe lệnh", Verdict.RESTING, mic(s, "a2", nobody, true, t + 1000));
        s.opening(t + 1100);
        eq("Gemini giành micro của lần hai đó", Verdict.OTHER, mic(s, "g", Arrays.asList("a2"), true, t + 3000));
        s.removed("g", t + 4500);
        eq("Gemini tắt rồi mở lại micro, trợ lý vẫn còn nghe: cũng là của Gemini", Verdict.OTHER, mic(s, "g2", Arrays.asList("a2"), true, t + 5000));
        s.removed("a2", t + 5100);
        eq("rồi gọi lại vẫn ăn", Verdict.CALL, mic(s, "b", Arrays.asList("g2"), true, t + 8000));

        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        s.removed("a", t + 2000);
        eq("trợ lý tắt micro rồi Gemini mới mở: vẫn biết là của Gemini", Verdict.OTHER, mic(s, "g", nobody, true, t + 3900));
        s.removed("g", t + 10_200);
        eq("micro của Gemini vừa tắt mà gọi lại thì vẫn ăn", Verdict.CALL, mic(s, "b", nobody, true, t + 11_300));
        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        s.removed("a", t + 2000);
        mic(s, "g", nobody, true, t + 3000);
        eq("gọi lại liền tay, micro của Gemini còn mở: vẫn ăn", Verdict.CALL, mic(s, "b", Arrays.asList("g"), true, t + 5000));

        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.removed("a", t + 2000);
        s.opening(t + 7000);
        eq("vừa dùng trợ lý xong mà bấm icon: Gemini mở micro thì đừng gọi thêm", Verdict.OTHER, mic(s, "g", nobody, true, t + 7000 + Summons.GEMINI - 1));
        eq("bấm icon xong mà gọi bằng giọng nói thì vẫn gọi", Verdict.CALL, mic(s, "b", Arrays.asList("g"), true, t + 14_000));
        s = new Summons();
        s.opening(t);
        eq("mở Gemini đã lâu thì lần mở micro tới không phải của nó nữa", Verdict.CALL, mic(s, "a", nobody, true, t + Summons.GEMINI));
        s = new Summons();
        s.opening(t);
        mic(s, "g", nobody, true, t + 1500);
        s.opening(t + 2000);
        eq("mở Gemini thêm lần nữa thì lại đợi micro của nó", Verdict.OTHER, mic(s, "g2", nobody, true, t + 3500));
        eq("Gemini nghe sau chừng một, hai giây, máy chậm thì bốn giây", true, Summons.GEMINI >= 5000 && Summons.GEMINI <= 8000);

        // Gemini đang hiện thì Android để nó nghe, trợ lý mở micro cũng bị bịt.
        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        mic(s, "g", Arrays.asList("a"), true, t + 2000);
        s.removed("a", t + 4000);
        eq("Gemini đang nghe mà trợ lý tự mở lại micro: đừng gọi, kẻo cắt ngang câu đang nói", Verdict.BUSY, mic(s, "a2", Arrays.asList("a2"), true, t + 6000));
        s.removed("g", t + 9000);
        s.removed("a2", t + 9500);
        eq("trợ lý lại tắt rồi mở ngay: vẫn là lần gọi cũ", Verdict.RESTING, mic(s, "a3", nobody, true, t + 9800));
        s.removed("a3", t + 12_000);
        eq("Gemini không còn nghe, app khác bịt micro của trợ lý: vẫn gọi", Verdict.CALL, mic(s, "b", Arrays.asList("b"), true, t + 14_000));
        s = new Summons();
        s.opening(t);
        mic(s, "g", nobody, true, t + 1500);
        eq("Gemini với trợ lý đều bị app khác bịt: vẫn gọi", Verdict.CALL, mic(s, "a", Arrays.asList("a", "g"), true, t + 9000));
        s = new Summons();
        s.opening(t);
        mic(s, "g", nobody, true, t + 1500);
        s.reset(Collections.<String>emptyList());
        eq("đối chiếu lại, micro của Gemini đã tắt: vẫn gọi", Verdict.CALL, mic(s, "a", Arrays.asList("a"), true, t + 9000));
        s = new Summons();
        s.opening(t);
        mic(s, "g", nobody, true, t + 1500);
        s.reset(Arrays.asList("thông báo", "g"));
        eq("đối chiếu lại, micro của Gemini còn mở: vẫn nhớ nó là của Gemini", Verdict.BUSY, mic(s, "a", Arrays.asList("a"), true, t + 9000));
        s = new Summons();
        s.opening(t);
        mic(s, "g", nobody, true, t + 1500);
        eq("đang tắt thì cũng không xét", Verdict.OFF, mic(s, "a", Arrays.asList("a"), false, t + 9000));

        // Trợ lý thức dậy lúc nó còn đang nghe từ lần trước: nó tắt micro rồi mở lại ngay.
        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        mic(s, "g", Arrays.asList("a"), true, t + 2000);
        s.removed("a", t + 6000);
        eq("vừa tắt Gemini mà gọi lại, trợ lý giành micro của nó: vẫn ăn", Verdict.CALL, mic(s, "b", Arrays.asList("g"), true, t + 6300));

        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        mic(s, "g", Arrays.asList("a"), true, t + 2000);
        eq("kể cả khi lần nghe trước của trợ lý chưa tắt", Verdict.CALL, mic(s, "b", Arrays.asList("g"), true, t + 6300));

        // Trợ lý mở micro lần hai đúng lúc ta vừa gọi mà Gemini chưa kịp hiện.
        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.removed("a", t + 900);
        s.opening(t + 1100);
        eq("tưởng là của Gemini", Verdict.OTHER, mic(s, "a2", nobody, true, t + 1200));
        eq("cái sau giành micro của nó mới là của Gemini", Verdict.OTHER, mic(s, "g", Arrays.asList("a2"), true, t + 2000));
        s.removed("a2", t + 6000);
        eq("nên Gemini đang nghe thì biết là đang nghe", Verdict.BUSY, mic(s, "a3", Arrays.asList("a3"), true, t + 9000));
        s.removed("a3", t + 9100);
        s.removed("g", t + 12_000);
        eq("và nó vừa tắt mà gọi lại thì vẫn ăn", Verdict.CALL, mic(s, "b", nobody, true, t + 12_200));
        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.removed("a", t + 900);
        s.opening(t + 1100);
        mic(s, "a2", nobody, true, t + 1200);
        mic(s, "g", Arrays.asList("a2"), true, t + 2000);
        s.removed("g", t + 3000);
        s.removed("a2", t + 5000);
        eq("cái trước là của trợ lý: nó tắt rồi mở lại ngay thì vẫn là lần gọi cũ", Verdict.RESTING, mic(s, "a3", nobody, true, t + 5500));

        // Gemini nghe câu thứ hai trong lúc trợ lý chưa tắt.
        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        mic(s, "g", Arrays.asList("a"), true, t + 2000);
        s.removed("g", t + 6000);
        eq("giành micro của trợ lý: là của Gemini", Verdict.OTHER, mic(s, "g2", Arrays.asList("a"), true, t + 9000));
        s.removed("a", t + 9500);
        eq("nên biết nó đang nghe", Verdict.BUSY, mic(s, "a2", Arrays.asList("a2"), true, t + 12_000));

        // Gemini mở micro quá muộn, lúc trợ lý đã tắt: không biết là của nó.
        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        s.removed("a", t + 7000);
        eq("trợ lý vừa tắt micro thì mở lại: chưa biết của ai", Verdict.RESTING, mic(s, "g", nobody, true, t + 8000));
        eq("trợ lý mở lại, giành micro của nó: hoá ra nó là Gemini", Verdict.CALL, mic(s, "b", Arrays.asList("g"), true, t + 12_000));
        s.removed("g", t + 12_100);
        s.removed("b", t + 15_000);
        eq("và Gemini tắt micro không làm lần sau bị bỏ qua", Verdict.CALL, mic(s, "c", nobody, true, t + 19_000 + Summons.QUIET));

        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        mic(s, "g", Arrays.asList("a"), true, t + 3000);
        s.removed("a", t + 5000);
        eq("Gemini đang nghe rồi mà gọi thêm: khỏi gọi, cứ nói với nó", Verdict.BUSY, mic(s, "b", Arrays.asList("b"), true, t + 12_000));
        s = new Summons();
        eq("lần gọi đầu tiên mà bị app khác bịt micro cũng vậy", Verdict.CALL, mic(s, "a", Arrays.asList("a"), true, t));
        s = new Summons();
        mic(s, "a", nobody, true, t);
        s.opening(t + 1100);
        mic(s, "g", Arrays.asList("a"), true, t + 3000);
        eq("trợ lý mở thêm một lần trong lúc lần đầu còn mở, cả hai bị Gemini bịt", Verdict.BUSY,
                mic(s, "a2", Arrays.asList("a", "a2"), true, t + 9000));
        s.removed("a", t + 10_000);
        eq("lần mở thêm đó còn thì chưa có lần gọi mới", Verdict.RESTING, mic(s, "a3", nobody, true, t + 20_000));
        s = new Summons();
        s.posted("thông báo", 0, true, t);
        mic(s, "a", nobody, true, t + 1000);
        s.opening(t + 1100);
        eq("biết nhờ thông báo thì vẫn nhận ra Gemini", Verdict.OTHER, mic(s, "g", Arrays.asList("a"), true, t + 3000));
        s = new Summons();
        eq("đang tắt thì micro cũng không gọi", Verdict.OFF, mic(s, "a", nobody, false, t));
        s = new Summons();
        mic(s, "a", nobody, true, t);
        eq("vừa gọi xong thì tắt: không xét ai bịt ai nữa", Verdict.OFF, mic(s, "g", Arrays.asList("a"), false, t + 3000));
        eq("kể cả khi chính nó bị bịt", Verdict.OFF, mic(s, "b", Arrays.asList("b"), false, t + 5000));

        s = new Summons();
        eq("đang tắt thì không gọi", Verdict.OFF, s.posted("a", 0, false, t));
        eq("bật lại mà thông báo cũ còn treo thì chưa phải lời gọi mới", Verdict.UPDATED, s.posted("a", 0, true, t + 10));
        s.removed("a", t + 15);
        eq("lần bị tắt không tính là đã gọi, khỏi phải nghỉ", Verdict.CALL, s.posted("a", 0, true, t + 20));

        s = new Summons();
        eq("tới đúng hạn vẫn gọi", Verdict.CALL, s.posted("a", Summons.LATE, true, t));
        s = new Summons();
        eq("máy cho app ngủ, giờ mới giao: bỏ", Verdict.LATE, s.posted("a", Summons.LATE + 1, true, t));
        s.removed("a", t + 5);
        eq("lần tới trễ không tính là đã gọi", Verdict.CALL, s.posted("a", 0, true, t + 10));
        s = new Summons();
        eq("đồng hồ máy vừa chỉnh lùi thì vẫn gọi", Verdict.CALL, s.posted("a", -90_000, true, t));

        s = new Summons();
        s.reset(Arrays.asList("cũ"));
        eq("thông báo có từ trước khi nối thì không gọi", Verdict.UPDATED, s.posted("cũ", 0, true, t));
        eq("nối xong có thông báo mới thì gọi", Verdict.CALL, s.posted("a", 0, true, t));
        s.reset(Collections.<String>emptyList());
        eq("nối lại, thông báo cũ đã hết: lời gọi tiếp theo vẫn phải chờ nghỉ", Verdict.RESTING, s.posted("a", 0, true, t + 100));
        s = new Summons();
        s.posted("a", 0, true, t);
        s.reset(Collections.<String>emptyList());
        eq("nối lại, thông báo cũ đã hết thì nó không cản nữa", Verdict.CALL, s.posted("b", 0, true, t + 20_000));
        s.reset(Arrays.asList("b"));
        eq("nối lại, thông báo của lần gọi cũ còn treo thì vẫn là lần đó", Verdict.RESTING, s.posted("c", 0, true, t + 40_000));

        // Máy tắt hẳn app rồi lại đánh thức nó: phải nhớ micro nào là của lần gọi trước, micro nào là của Gemini, như chưa hề bị tắt.
        String m1 = Summons.micKey(101), g1 = Summons.micKey(102), m2 = Summons.micKey(103);
        s = again(new Summons());
        eq("chưa từng gọi thì không nhớ gì", false, s.knows(m1));
        eq("và gọi được", Verdict.CALL, mic(s, m1, nobody, true, t));
        eq("biết micro đó rồi", true, s.knows(m1));
        s = again(s, m1);
        eq("bị tắt rồi chạy lại vẫn nhớ micro của lần gọi trước", true, s.knows(m1));
        eq("nó còn mở thì vẫn là lần gọi đó", Verdict.RESTING, mic(s, m2, nobody, true, t + 20_000));
        s = new Summons();
        mic(s, m1, nobody, true, t);
        s = again(s);
        eq("micro đó tắt trong lúc app bị tắt thì quên nó", false, s.knows(m1));
        eq("nhưng vẫn phải nghỉ cho đủ", Verdict.RESTING, mic(s, m2, nobody, true, t + Summons.REST - 1));
        s = new Summons();
        mic(s, m1, nobody, true, t);
        s = again(s);
        eq("nghỉ đủ rồi thì gọi được ngay, dù mới gọi vài giây trước", Verdict.CALL, mic(s, m2, nobody, true, t + Summons.REST));

        s = new Summons();
        mic(s, m1, nobody, true, t);
        s.opening(t + 1000);
        s = again(s, m1);
        eq("vừa mở Gemini thì bị tắt: micro mở đầu tiên sau đó vẫn là của nó", Verdict.OTHER, mic(s, g1, nobody, true, t + 2000));
        s = again(s, m1, g1);
        eq("bị tắt lần nữa vẫn nhớ micro của Gemini", true, s.knows(g1));
        eq("và không chờ thêm cái nào của nó nữa", Verdict.CALL, mic(again(s, g1), m2, Arrays.asList(g1), true, t + 6000));
        eq("Gemini còn đang nghe thì không gọi chen", Verdict.BUSY, mic(again(s, g1), m2, Arrays.asList(m2), true, t + 20_000));
        eq("micro của Gemini đã tắt thì gọi", Verdict.CALL, mic(again(s), m2, Arrays.asList(m2), true, t + 20_000));
        s = new Summons();
        mic(s, m1, nobody, true, t);
        s = again(s, m1);
        eq("chạy lại vẫn nhớ micro nào chắc chắn là của trợ lý: ai giành của nó thì là Gemini", Verdict.OTHER,
                mic(s, g1, Arrays.asList(m1), true, t + 20_000));
        s = new Summons();
        s.restore("", nobody);
        eq("chưa cất gì bao giờ thì vẫn chạy", Verdict.CALL, mic(s, m1, nobody, true, t));

        s = new Summons();
        s.posted("0|com.vivo.agent|1|null|10123", 0, true, t);
        s = again(s);
        eq("lần gọi biết qua thông báo cũng nhớ, vì chưa hỏi được máy thông báo còn treo không", Verdict.RESTING, mic(s, m2, nobody, true, t + 20_000));
        s = new Summons();
        for (int i = 1; i < Summons.MANY; i++) {
            s.posted("k" + i, 0, true, t + i * Summons.REST);
            s.removed("k" + i, t + i * Summons.REST);
        }
        s = again(s);
        eq("đã gọi dồn gần tới hạn rồi bị tắt: lần này còn gọi", Verdict.CALL, mic(s, m1, nobody, true, t + Summons.MANY * Summons.REST));
        s.removed(m1, t + Summons.MANY * Summons.REST);
        eq("lần sau thì tạm dừng, vì vẫn đếm cả những lần trước khi bị tắt", Verdict.PAUSED,
                mic(s, m2, nobody, true, t + (Summons.MANY + 1) * Summons.REST));

        // Máy cho app ngủ, trong lúc đó micro của lần gọi trước đã tắt từ bao giờ không biết.
        s = new Summons();
        mic(s, m1, nobody, true, t);
        s.forget(m1);
        eq("tỉnh dậy đã thấy micro khác thì là lần gọi mới, đừng tưởng trợ lý vừa tắt rồi mở lại", Verdict.CALL, mic(s, m2, nobody, true, t + 10_000));
        s = new Summons();
        s.opening(t);
        mic(s, g1, nobody, true, t + 1000);
        s.forget(g1);
        eq("micro của Gemini cũng quên", false, s.knows(g1));
        s = new Summons();
        mic(s, m1, nobody, true, t);
        s.forget(m1);
        eq("quên rồi thì vẫn phải nghỉ đủ lâu", Verdict.RESTING, mic(s, m2, nobody, true, t + Summons.REST - 1));

        // Khung của trợ lý hiện hay tắt là hết lần gọi trước: micro vừa tắt xong mà mở lại thì không phải là nó mở lại cho lần cũ.
        s = new Summons();
        mic(s, m1, nobody, true, t);
        s.removed(m1, t + 10_000);
        s.window();
        eq("khung vừa hiện, micro trước vừa tắt thì vẫn là lần gọi mới", Verdict.CALL, mic(s, m2, nobody, true, t + 10_330));
        s = new Summons();
        mic(s, m1, nobody, true, t);
        s.window();
        eq("micro của lần trước còn mở thì chưa phải lần gọi mới", Verdict.RESTING, mic(s, m2, nobody, true, t + 10_000));
        s = new Summons();
        mic(s, m1, nobody, true, t);
        s.removed(m1, t + 1000);
        s.window();
        eq("khung vừa hiện mà mới gọi xong thì vẫn nghỉ", Verdict.RESTING, mic(s, m2, nobody, true, t + Summons.REST - 1));

        // --- Máy không cho biết trợ lý mở micro (X200 Pro từ Android 17): chính cái khung hiện lên là dấu hiệu ---
        s = new Summons();
        eq("khung hiện thì gọi", Verdict.CALL, s.frame(true, t));
        eq("khung chớp thêm lần nữa ngay sau đó thì vẫn là lần gọi ấy", Verdict.RESTING, s.frame(true, t + Summons.REST - 1));
        eq("lần sau khung hiện lại là lần gọi mới, không phải chờ hết một phút", Verdict.CALL, s.frame(true, t + Summons.REST));
        s = new Summons();
        eq("đang tắt thì không gọi", Verdict.OFF, s.frame(false, t));
        eq("bật lại thì gọi được ngay", Verdict.CALL, s.frame(true, t + 10));
        s = new Summons();
        s.frame(true, t);
        s = again(s);
        eq("máy tắt app sau khi gọi: khung hiện lần nữa thì vẫn gọi", Verdict.CALL, s.frame(true, t + 10_000));
        s = new Summons();
        s.frame(true, t);
        eq("micro của trợ lý tới sau khung một chút thì vẫn là lần gọi ấy", Verdict.RESTING, mic(s, m1, nobody, true, t + 500));
        s = new Summons();
        s.frame(true, t);
        s.window();
        eq("lần sau máy lại cho thấy micro thì vẫn gọi", Verdict.CALL, mic(s, m1, nobody, true, t + 10_000));
        s = new Summons();
        mic(s, m1, nobody, true, t);
        eq("micro lần trước còn mở mà khung hiện lần nữa thì là lần gọi mới", Verdict.CALL, s.frame(true, t + 10_000));
        s = new Summons();
        mic(s, m1, nobody, true, t);
        s.removed(m1, t + 9500);
        eq("micro lần trước vừa tắt cũng vậy", Verdict.CALL, s.frame(true, t + 10_000));
        s = new Summons();
        s.posted("thông báo", 0, true, t);
        eq("thông báo của trợ lý đã gọi rồi thì khung không gọi thêm", Verdict.RESTING, s.frame(true, t + 1000));
        s = new Summons();
        for (int i = 0; i < Summons.MANY; i++) eq("khung hiện dồn lần " + (i + 1), Verdict.CALL, s.frame(true, t + i * Summons.REST));
        eq("dồn quá thì tạm dừng như với micro", Verdict.PAUSED, s.frame(true, t + Summons.MANY * Summons.REST));

        // Hai app giằng nhau thì có thể thành vòng lặp: Gemini mở, trợ lý kia tắt rồi hiện lại, Gemini mở tiếp...
        s = new Summons();
        long n = t;
        for (int i = 1; i <= Summons.MANY; i++) {
            eq("gọi dồn lần " + i + " vẫn gọi", Verdict.CALL, s.posted("k" + i, 0, true, n));
            s.removed("k" + i, n + 1000);
            n += Summons.REST;
        }
        eq("quá nhiều lần trong một phút thì tạm dừng", Verdict.PAUSED, s.posted("x1", 0, true, n));
        long last = n - Summons.REST;
        s.removed("x1", n + 1000);
        eq("còn trong lúc tạm dừng", Verdict.PAUSED, s.posted("x2", 0, true, last + Summons.PAUSE - 1));
        eq("hết tạm dừng thì gọi lại được", Verdict.CALL, s.posted("x3", 0, true, last + Summons.PAUSE));
        s.removed("x3", last + Summons.PAUSE + 100);
        eq("rồi lại phải nghỉ như thường", Verdict.RESTING, s.posted("x4", 0, true, last + Summons.PAUSE + Summons.REST - 1));
        s = new Summons();
        n = t;
        for (int i = 1; i <= Summons.MANY * 3; i++) {
            eq("thử đi thử lại 10 giây một lần thì không bao giờ bị tạm dừng, lần " + i, Verdict.CALL, s.posted("k" + i, 0, true, n));
            s.removed("k" + i, n + 6000);
            n += 10_000;
        }

        mic();

        // --- Đợi trợ lý chào xong ---
        eq("chưa chọn thì đợi 1 giây", 1000, Wait.saved(0).ms);
        eq("số lạ thì về 1 giây", 1000, Wait.saved(777).ms);
        for (int i = 0; i < Wait.values().length; i++) {
            Wait x = Wait.values()[i];
            eq("đọc lại đúng mức đã chọn: " + x, x, Wait.saved(x.ms));
            eq("danh sách xếp từ ngắn tới dài: " + x, true, i == 0 || x.ms > Wait.values()[i - 1].ms);
        }
        for (Wait x : Wait.values()) eq("mức " + x + " có tên đọc được", true, x.label.endsWith("giây"));

        // --- Sổ ghi ---
        eq("dòng đầu", "07:00  a", Journal.add("", "07:00", "a", 3));
        eq("mới nằm trên", "07:01  b\n07:00  a", Journal.add("07:00  a", "07:01", "b", 3));
        eq("giữ đúng số dòng", "4  d\n3  c\n2  b", Journal.add("3  c\n2  b\n1  a", "4", "d", 3));
        eq("trùng dòng trên cùng thì đếm", "07:01  a (2 lần)", Journal.add("07:00  a", "07:01", "a", 3));
        eq("đếm tiếp", "07:02  a (3 lần)\n06:00  z", Journal.add("07:01  a (2 lần)\n06:00  z", "07:02", "a", 3));
        eq("trùng dòng ở dưới thì không gộp", "3  a\n2  b\n1  a", Journal.add("2  b\n1  a", "3", "a", 5));
        eq("đếm tới 10 vẫn đúng", "9  a (10 lần)", Journal.add("8  a (9 lần)", "9", "a", 3));
        eq("đếm quá 10 vẫn đúng", "9  a (11 lần)", Journal.add("8  a (10 lần)", "9", "a", 3));

        // --- Ô lớn đầu màn hình: đang chạy, hay còn thiếu gì và bấm vào đâu ---
        VoiceSetup v = ready();
        v.calls = 3;
        hero("đủ hết và đã chạy", v, Tone.GOOD, Step.NONE, "Đang hoạt động", "Cụm từ đánh thức", "“Hi, Jovi”");
        eq("đang chạy tốt thì không nói thêm gì", "", v.hero().detail);
        v.calls = 0;
        hero("đủ quyền, chưa thử", v, Tone.TODO, Step.NONE, "Bước 4 trên 4", "“Hi, Jovi”", "để màn hình này mở");
        v.vivoMayOpen = Boolean.TRUE;
        hero("vivo báo đã cho bật lên", v, Tone.TODO, Step.NONE, "Bước 4 trên 4", "“Hi, Jovi”");
        v.tries = 1;
        hero("thấy trợ lý mở micro lần đầu thì xin gọi thêm lần nữa", v, Tone.TODO, Step.NONE, "Bước 4 trên 4", "lần nữa");
        v.calls = 3;
        hero("từng chạy bằng thông báo rồi cũng vậy", v, Tone.TODO, Step.NONE, "Bước 4 trên 4", "lần nữa");
        v.tries = 2;
        hero("hai lần không giống nhau thì nói là chưa giống", v, Tone.TODO, Step.NONE, "Bước 4 trên 4", "chưa giống");
        v.tries = 0;
        v.byMic = true;
        hero("đã nhận ra qua micro, đã chạy", v, Tone.GOOD, Step.NONE, "Đang hoạt động");
        v.calls = 0;
        hero("vừa nhận ra qua micro, chưa gọi lần nào", v, Tone.GOOD, Step.NONE, "Đang hoạt động", "“Hi, Jovi”", "Đã nhận ra trợ lý. Về màn hình chính nói thử.");
        v.clash = true;
        hero("Gemini mở micro y hệt trợ lý kia thì nói chỉ còn dựa vào thông báo", v, Tone.TODO, Step.COPY, "chỉ còn dựa vào thông báo");
        v.calls = 3;
        hero("từng chạy rồi mới thấy trùng cũng nói", v, Tone.TODO, Step.COPY, "chỉ còn dựa vào thông báo");
        v.byFrame = true;
        hero("micro trùng nhau mà nhận ra được qua khung thì vẫn là đang chạy", v, Tone.GOOD, Step.NONE, "Đang hoạt động", "“Hi, Jovi”");
        v.byMic = v.clash = false;
        v.tries = 1;
        hero("nhận ra qua khung rồi thì khỏi đòi nói thêm cho nhớ micro", v, Tone.GOOD, Step.NONE, "Đang hoạt động");
        v.tries = v.calls = 0;
        hero("nhận ra qua khung mà cửa sổ chưa mở được lần nào", v, Tone.GOOD, Step.NONE, "Đang hoạt động", "Đã nhận ra trợ lý. Về màn hình chính nói thử.");
        v.byFrame = false;
        hero("chưa nhận ra qua đâu cả thì mời nói thử, không hứa là qua micro", v, Tone.TODO, Step.NONE, "Nói thử", "App sẽ nhớ cách nhận ra trợ lý.");
        v.calls = 3;
        v.byMic = v.clash = false;
        v.mayStay = false;
        hero("từng chạy mà chưa được chạy nền thì chỉ bước 3", v, Tone.TODO, Step.STAY, "Bước 3 trên 4", "Cho app chạy nền");
        v.listening = false;
        hero("chưa nối thì cũng cho chạy nền trước", v, Tone.TODO, Step.STAY, "Bước 3 trên 4");
        v.listening = v.stayAsked = true;
        hero("đã xin mà máy vẫn báo chưa cho: thôi, đừng nhắc mãi", v, Tone.GOOD, Step.NONE, "Đang hoạt động");
        v.stayAsked = false;
        v.calls = 0;
        v.vivoMayOpen = Boolean.FALSE;
        hero("vivo báo chưa cho bật lên", v, Tone.TODO, Step.POPUP, "Bước 2 trên 4", "后台弹出界面");
        v.vivoMayOpen = null;
        v.blocked = true;
        hero("lần gần nhất bị chặn", v, Tone.TODO, Step.POPUP, "Bước 2 trên 4", "后台弹出界面");
        v.calls = 3;
        hero("từng chạy mà giờ bị chặn", v, Tone.TODO, Step.POPUP, "后台弹出界面");
        v.vivoMayOpen = Boolean.TRUE;
        hero("bị chặn dù vivo báo đã cho: vẫn chỉ chỗ đó", v, Tone.TODO, Step.POPUP, "后台弹出界面");
        v.mayOpen = false;
        hero("chưa cho hiện trên app khác", v, Tone.TODO, Step.OPEN, "Bước 2 trên 4", "hiện trên ứng dụng khác");
        v.listening = false;
        hero("chưa nối thì chưa cần nói khi còn thiếu quyền", v, Tone.TODO, Step.OPEN, "Bước 2 trên 4");
        v.mayRead = false;
        hero("thiếu hai quyền thì chỉ bước đầu trước", v, Tone.TODO, Step.READ, "Bước 1 trên 4", "đọc thông báo", "không đọc nội dung thông báo");
        v.google = false;
        hero("trợ lý mặc định không phải Google thì sửa cái đó trước", v, Tone.TODO, Step.GOOGLE, "Google");
        v.on = false;
        hero("đang tắt thì chỉ nói đang tắt", v, Tone.OFF, Step.TURN_ON, "Đang tắt", "“Hi, Jovi”", "Bấm icon vẫn mở như thường");
        v = ready();
        v.listening = false;
        hero("đủ quyền mà máy chưa nối", v, Tone.TODO, Step.READ, "chưa nối");
        // Mỗi việc cần làm phải có tên nút; không có việc gì thì không có nút.
        for (Step step : Step.values()) eq("nút của việc " + step, step != Step.NONE, !step.button.isEmpty());

        // --- Đã có cách phân biệt trợ lý với Gemini chưa ---
        v = ready();
        eq("chưa học gì", false, v.known());
        v.byMic = true;
        eq("qua micro", true, v.known());
        v.clash = true;
        eq("micro trùng với Gemini thì không tính", false, v.known());
        v.byFrame = true;
        eq("qua khung thì micro trùng cũng không sao", true, v.known());
        v.byMic = v.clash = false;
        eq("chỉ qua khung", true, v.known());

        // --- Nhãn của từng dòng ---
        v = ready();
        eq("đọc thông báo: đã cho", Mark.YES, v.read());
        eq("hiện trên ứng dụng khác: đã cho", Mark.YES, v.open());
        eq("chạy nền: đã cho", Mark.YES, v.stay());
        v.mayRead = v.mayOpen = v.mayStay = false;
        eq("đọc thông báo: chưa cho", Mark.NO, v.read());
        eq("hiện trên ứng dụng khác: chưa cho", Mark.NO, v.open());
        eq("chạy nền: chưa cho", Mark.NO, v.stay());
        v.stayAsked = true;
        eq("đã xin chạy nền mà máy chưa cho thì dòng đó vẫn nói thật", Mark.NO, v.stay());
        v = ready();
        v.vivoMayOpen = Boolean.FALSE;
        eq("thiếu mục riêng của vivo", Mark.PART, v.open());
        v.vivoMayOpen = null;
        v.blocked = true;
        eq("lần gần nhất bị chặn thì cũng là còn thiếu", Mark.PART, v.open());
        v.mayOpen = false;
        eq("chưa cho mục đầu thì nói chưa cho", Mark.NO, v.open());
        for (Mark m : Mark.values()) eq("nhãn " + m + " có chữ", false, m.label.isEmpty());

        // --- Gọi lúc khoá máy: vivo có mục riêng cho từng app được hiện trên màn hình khoá ---
        v = ready();
        v.calls = 3;
        locks("máy không cho xem, chưa gọi lúc khoá lần nào: chưa rõ cả hai", v, Mark.UNKNOWN, Mark.UNKNOWN);
        v.lockedOk = Boolean.TRUE;
        locks("một app đã cho", v, Mark.YES, Mark.UNKNOWN);
        v.googleLockedOk = Boolean.FALSE;
        locks("app Google chưa cho", v, Mark.YES, Mark.NO);
        v.lockedOk = v.googleLockedOk = Boolean.TRUE;
        locks("cả hai đã cho", v, Mark.YES, Mark.YES);
        v.locked = Locked.APP;
        locks("vivo báo đã cho mà lần gần nhất vẫn bị chặn thì nói thật", v, Mark.BLOCKED, Mark.YES);
        v.lockedOk = Boolean.FALSE;
        locks("chưa cho và đã bị chặn", v, Mark.NO, Mark.YES);
        v.lockedOk = Boolean.TRUE;
        v.locked = Locked.GEMINI;
        locks("cả hai đã cho mà Gemini mở ra vẫn bị che", v, Mark.YES, Mark.BLOCKED);
        v.lockedOk = v.googleLockedOk = null;
        locks("máy không cho xem mà Gemini bị che", v, Mark.YES, Mark.BLOCKED);
        v.locked = Locked.APP;
        locks("máy không cho xem mà chính app này bị chặn", v, Mark.BLOCKED, Mark.UNKNOWN);
        v.locked = Locked.SHOWN;
        locks("lần gần nhất gọi lúc khoá máy mà Gemini hiện được thì cả hai mục đang bật", v, Mark.YES, Mark.YES);
        v.lockedOk = Boolean.FALSE;
        locks("vivo ghi rõ là chưa cho thì tin nó", v, Mark.NO, Mark.YES);
        eq("chuyện khoá máy không đụng tới ô lớn", Tone.GOOD, v.hero().tone);

        // --- Mục nào cần mở sẵn ra cho thấy ---
        v = ready();
        eq("đủ hết thì mục quyền không thiếu gì", false, v.permissionsMissing());
        eq("đủ hết thì mục màn hình khoá không thiếu gì", false, v.lockMissing());
        v.mayStay = false;
        eq("thiếu quyền chạy nền", true, v.permissionsMissing());
        v = ready();
        v.mayRead = false;
        eq("thiếu quyền đọc thông báo", true, v.permissionsMissing());
        v = ready();
        v.mayOpen = false;
        eq("thiếu quyền hiện trên ứng dụng khác", true, v.permissionsMissing());
        v = ready();
        v.blocked = true;
        eq("còn thiếu mục riêng của vivo", true, v.permissionsMissing());
        v = ready();
        v.locked = Locked.APP;
        eq("app này bị chặn lúc khoá máy", true, v.lockMissing());
        v.locked = Locked.GEMINI;
        eq("Gemini bị màn hình khoá che", true, v.lockMissing());
        v.locked = Locked.NONE;
        v.googleLockedOk = Boolean.FALSE;
        eq("app Google chưa được hiện trên màn hình khoá", true, v.lockMissing());

        // --- Lần gọi gần nhất lúc khoá máy, đọc từ cái đã lưu ---
        eq("chưa lưu gì", Locked.NONE, Locked.saved(""));
        eq("chữ lạ", Locked.NONE, Locked.saved("abc"));
        eq("bản 1.5 ghi NONE cả khi không chắc Gemini có hiện, nên chưa coi là đã được", Locked.NONE, Locked.saved("NONE"));
        eq("bản 1.5: app bị chặn", Locked.APP, Locked.saved("APP"));
        eq("bản 1.5: Gemini bị che", Locked.GEMINI, Locked.saved("GEMINI"));
        for (Locked x : Locked.values()) eq("ghi ra đọc lại: " + x, x, Locked.saved(x.name()));

        brief();
    }

    /** Đã đủ mọi quyền. */
    static VoiceSetup ready() {
        VoiceSetup v = new VoiceSetup();
        v.on = v.mayRead = v.listening = v.mayOpen = v.mayStay = v.google = true;
        return v;
    }

    static void hero(String name, VoiceSetup v, Tone tone, Step step, String... parts) {
        Hero h = v.hero();
        eq(name + ": màu", tone, h.tone);
        eq(name + ": việc cần làm", step, h.step);
        String all = h.pill + "\n" + h.label + "\n" + h.title + "\n" + h.detail;
        for (String part : parts) eq(name + ": có \"" + part + "\"", true, all.contains(part));
    }

    static void locks(String name, VoiceSetup v, Mark app, Mark google) {
        eq(name + " (app này)", app, v.lockedApp());
        eq(name + " (app Google)", google, v.lockedGoogle());
    }

    /** Sổ gọn: cho người đọc trên máy, và cho đoạn chẩn đoán gửi đi. */
    static void brief() {
        // --- Mỗi lần gọi một dòng, lời dễ hiểu ---
        String log = "16/03 21:16:01  giọng nói lúc khoá máy: Gemini hiện sau 1210 ms (máy nhận lệnh sau 95 ms, gọi 1 lần), nối app Google sau 60 ms, cách gọi số 2"
                + "\n16/03 21:15:20  giọng nói: Gemini hiện sau 900 ms (máy nhận lệnh sau 90 ms, gọi 1 lần), đánh thức sẵn, nối app Google sau 55 ms, cách gọi số 2"
                + "\n16/03 09:01:02  Gemini hiện sau 800 ms (máy nhận lệnh sau 80 ms, gọi 1 lần), không nối được app Google, cách gọi số 2"
                + "\n15/03 23:59:59  máy không nhận lệnh, nối app Google sau 55 ms, cách gọi số 6"
                + "\n15/03 22:00:00  giọng nói: máy nhận lệnh sau 90 ms, gọi 3 lần nhưng Gemini không hiện, nối app Google sau 55 ms, cách gọi số 2"
                + "\n15/03 21:00:00  có màn hình khác đang che (thường là Gemini của lần trước), không gọi, nối app Google sau 5 ms, cách gọi số 2"
                + "\n15/03 20:00:00  bị huỷ giữa chừng, chưa kịp gọi, không nối được app Google, cách gọi số 2"
                + "\n15/03 19:00:00  không gọi, trợ lý mặc định: com.vivo.assistant"
                + "\n15/03 18:00:00  giọng nói: đã gọi (máy nhận lệnh sau 90 ms), không rõ Gemini có hiện không vì màn hình khác đang ở trên, nối app Google sau 1 ms, cách gọi số 2"
                + "\n15/03 17:00:00  câu của một bản sau này, có thêm thứ gì đó (xem kỹ)";
        List<Brief> all = Brief.of(log, "16/03", 10);
        eq("mười dòng ra mười dòng", 10, all.size());
        brief("gọi lúc khoá máy", all.get(0), "21:16", "Giọng nói, lúc khóa máy", "Gemini hiện", Brief.End.GOOD);
        brief("gọi bằng giọng nói", all.get(1), "21:15", "Giọng nói", "Gemini hiện", Brief.End.GOOD);
        brief("bấm icon", all.get(2), "09:01", "Bấm gọi", "Gemini hiện", Brief.End.GOOD);
        brief("hôm khác thì có ngày", all.get(3), "15/03 23:59", "Bấm gọi", "máy không nhận lệnh", Brief.End.BAD);
        brief("gọi mà không hiện", all.get(4), "15/03 22:00", "Giọng nói", "Gemini không hiện", Brief.End.BAD);
        brief("Gemini của lần trước còn đó", all.get(5), "15/03 21:00", "Bấm gọi", "đang có màn hình che", Brief.End.UNSURE);
        brief("huỷ", all.get(6), "15/03 20:00", "Bấm gọi", "đã huỷ", Brief.End.UNSURE);
        brief("trợ lý mặc định không phải Google", all.get(7), "15/03 19:00", "Bấm gọi", "chưa chọn Google", Brief.End.BAD);
        brief("không biết có hiện không", all.get(8), "15/03 18:00", "Giọng nói", "đã gọi, không rõ có hiện không", Brief.End.UNSURE);
        brief("câu lạ thì lấy phần đầu", all.get(9), "15/03 17:00", "Bấm gọi", "câu của một bản sau này", Brief.End.UNSURE);
        eq("chỉ lấy đúng số dòng xin", 3, Brief.of(log, "16/03", 3).size());
        eq("câu có nhắc Gemini hiện mà không mở đầu bằng nó thì chưa phải là được", Brief.End.UNSURE,
                Brief.of("16/03 10:00:00  bị huỷ trước khi Gemini hiện, cách gọi số 2", "16/03", 1).get(0).end);
        brief("máy từ chối vì dịch vụ trống", Brief.of("16/03 10:00:00  giọng nói lúc khoá máy: máy không nhận lệnh, dịch vụ trợ lý Google trống, nối app Google sau 5 ms, cách gọi số 2",
                "16/03", 1).get(0), "10:00", "Giọng nói, lúc khóa máy", "máy không nhận lệnh", Brief.End.BAD);
        eq("sổ trống", 0, Brief.of("", "16/03", 10).size());
        eq("dòng hỏng thì bỏ qua", 1, Brief.of("linh tinh\n16/03 21:16:01  máy không nhận lệnh, cách gọi số 2", "16/03", 10).size());

        // --- Đoạn chẩn đoán: các việc liền nhau gộp một dòng, không mất chữ nào ---
        String raw = "16/03 21:16:05.500  Gemini ở trên màn hình khoá 7 giây"
                + "\n16/03 21:15:58.700  micro mở 1/16000/1|: gọi Gemini (2 lần)"
                + "\n16/03 21:15:58.250  máy đánh thức app (khung trợ lý: 2, đang khoá)"
                + "\n16/03 21:10:00.000  bật lại"
                + "\n16/03 21:00:00.000  tắt";
        eq("gộp các việc cách nhau dưới 10 giây, trong dòng thì cũ trước mới sau",
                "16/03 21:15:58.250  máy đánh thức app (khung trợ lý: 2, đang khoá); +0,45 micro mở 1/16000/1|: gọi Gemini (2 lần); +7,25 Gemini ở trên màn hình khoá 7 giây"
                + "\n16/03 21:10:00.000  bật lại\n16/03 21:00:00.000  tắt", Journal.grouped(raw, 10_000, 9));
        eq("quá số dòng thì bỏ bớt cái cũ và nói đã bỏ mấy việc",
                "16/03 21:15:58.250  máy đánh thức app (khung trợ lý: 2, đang khoá); +0,45 micro mở 1/16000/1|: gọi Gemini (2 lần); +7,25 Gemini ở trên màn hình khoá 7 giây"
                + "\n(bỏ bớt 2 việc cũ hơn)", Journal.grouped(raw, 10_000, 1));
        eq("cách nhau lâu hơn thì không gộp", 5, Journal.grouped(raw, 100, 9).split("\n").length);
        eq("đúng ngưỡng thì chưa gộp", 2, Journal.grouped("16/03 10:00:01.000  b\n16/03 10:00:00.000  a", 1000, 9).split("\n").length);
        eq("dưới ngưỡng một chút thì gộp", "16/03 10:00:00.001  a; +0,99 b",
                Journal.grouped("16/03 10:00:01.000  b\n16/03 10:00:00.001  a", 1000, 9));
        eq("qua nửa đêm vẫn gộp đúng", "15/03 23:59:59.900  a; +0,20 b",
                Journal.grouped("16/03 00:00:00.100  b\n15/03 23:59:59.900  a", 1000, 9));
        eq("đồng hồ máy bị chỉnh lùi thì không gộp", 2, Journal.grouped("16/03 10:00:00.000  b\n16/03 11:00:00.000  a", 10_000, 9).split("\n").length);
        eq("sổ trống", "", Journal.grouped("", 1000, 9));
        eq("ngày cuối tháng 31 ngày và mồng một không bị coi là cùng ngày", 2,
                Journal.grouped("01/11 10:00:01.000  b\n31/10 10:00:00.000  a", 10_000, 9).split("\n").length);
        eq("hai dòng liền đều không có giờ cũng để nguyên", "x\ny", Journal.grouped("x\ny", 1000, 9));
        eq("dòng không có giờ thì để nguyên", "linh tinh\n16/03 10:00:00.000  a", Journal.grouped("linh tinh\n16/03 10:00:00.000  a", 1000, 9));
    }

    static void brief(String name, Brief b, String when, String how, String result, Brief.End end) {
        eq(name + ": giờ", when, b.when);
        eq(name + ": cách gọi", how, b.how);
        eq(name + ": kết quả", result, b.result);
        eq(name + ": tốt hay hỏng", end, b.end);
    }

    /** Trợ lý không treo thông báo thì nhận ra nó qua kiểu mở micro. */
    static void mic() {
        // --- Một lần mở micro ---
        List<String> vivo = Arrays.asList("com.vivo.agent"), none = Collections.emptyList();
        MicOpen o = new MicOpen("6/16000/1", vivo, "16/4");
        eq("ghi lại đủ ba phần", "6/16000/1@com.vivo.agent|16/4", o.save());
        eq("ghi ra rồi đọc lại y nguyên", o.save(), MicOpen.saved(o.save()).save());
        MicOpen bare = new MicOpen("6/16000/1", none, "");
        eq("không có tên, không có tiếng", "6/16000/1|", bare.save());
        eq("đọc lại loại trơ trụi", bare.save(), MicOpen.saved(bare.save()).save());
        eq("hai chủ thì xếp theo tên", "1/48000/2@a@b|", new MicOpen("1/48000/2", Arrays.asList("b", "a"), "").save());
        eq("chưa lưu gì", null, MicOpen.saved(""));

        eq("y hệt thì khớp", true, o.fits(o));
        eq("khác kiểu mở thì không", false, new MicOpen("1/16000/1", vivo, "16/4").fits(o));
        eq("đã học có tên trợ lý, lần này trợ lý không dùng micro: app khác mở", false, new MicOpen("6/16000/1", none, "16/4").fits(o));
        eq("đã học có tiếng báo, lần này không có tiếng", false, new MicOpen("6/16000/1", vivo, "").fits(o));
        eq("đã học có tiếng báo, lần này tiếng khác", false, new MicOpen("6/16000/1", vivo, "1/2").fits(o));
        eq("đã học không cần tiếng thì có tiếng cũng khớp", true, o.fits(new MicOpen("6/16000/1", vivo, "")));
        eq("đã học không có tên thì có tên cũng khớp", true, o.fits(bare));
        eq("đã học một tên, lần này hai app cùng được dùng micro thì vẫn khớp", true,
                new MicOpen("6/16000/1", Arrays.asList("com.vivo.agent", "com.vivo.ai.copilot"), "16/4").fits(o));

        eq("hai lần khác kiểu thì không có gì chung", null, o.common(new MicOpen("1/16000/1", vivo, "16/4")));
        eq("tiếng khác nhau thì thôi xét tiếng", "6/16000/1@com.vivo.agent|", o.common(new MicOpen("6/16000/1", vivo, "16/2")).save());
        eq("một lần không có tên thì thôi xét tên", "6/16000/1|16/4", o.common(new MicOpen("6/16000/1", none, "16/4")).save());

        // Trợ lý và Gemini mở micro y hệt nhau: có tên trợ lý thì phân biệt được, không có thì chịu.
        MicOpen named = new MicOpen("6/16000/1", vivo, ""), ring = new MicOpen("6/16000/1", none, "16/4");
        eq("khớp dấu hiệu có tên trợ lý: đúng là trợ lý", true, o.surely(named));
        eq("lúc đó trợ lý không được dùng micro: không phải", false, bare.surely(named));
        eq("dấu hiệu đã học không có tên thì khớp cũng chưa chắc", false, o.surely(bare));
        eq("có tên trợ lý thì không lẫn với Gemini", false, named.clash(named));
        eq("chỉ có kiểu mở mà Gemini mở y hệt: lẫn", true, bare.clash(bare));
        eq("chỉ có kiểu mở, Gemini mở y hệt lúc trợ lý còn dùng micro: vẫn lẫn", true, bare.clash(named));
        eq("Gemini mở kiểu khác: không lẫn", false, bare.clash(new MicOpen("1999/16000/1", none, "")));
        eq("có tiếng báo mà Gemini không kêu tiếng đó: không lẫn", false, ring.clash(bare));
        eq("bỏ tên app lúc nào cũng được dùng micro", "6/16000/1|16/4", o.without(vivo).save());
        eq("bỏ tên không có trong đó thì không đổi", o.save(), o.without(Arrays.asList("x")).save());
        eq("có tiếng báo thì phải nghe loa", true, o.needsSound());
        eq("không có tiếng báo thì khỏi nghe loa", false, bare.needsSound());

        // Đo trên X200 Pro: lúc khoá máy có khi chính trợ lý mở micro mà máy không nêu tên nó. 5 lần như vậy, bản cũ không gọi được lần nào.
        MicOpen real = new MicOpen("1/16000/1", Arrays.asList("com.vivo.ai.copilot"), ""), lost = new MicOpen("1/16000/1", none, "16/1"),
                usual = new MicOpen("6/16000/1", none, "");
        eq("đúng kiểu của trợ lý, chỉ thiếu tên", true, lost.nameless(real, usual));
        eq("nêu tên một trợ lý khác thì vẫn là thiếu", true, new MicOpen("1/16000/1", vivo, "").nameless(real, usual));
        eq("có tên rồi thì không thiếu", false, real.nameless(real, usual));
        eq("khác kiểu thì không phải trợ lý", false, new MicOpen("1/48000/1", none, "").nameless(real, usual));
        eq("Gemini cũng mở kiểu đó thì không dám ngờ là trợ lý", false, lost.nameless(real, new MicOpen("1/16000/1", none, "")));
        eq("điều đã học vốn không có tên thì không có gì để thiếu", false,
                new MicOpen("1/16000/1", none, "").nameless(new MicOpen("1/16000/1", none, "16/1"), usual));
        eq("điền tên vào", "1/16000/1@com.vivo.ai.copilot|16/1", lost.vouched(real).save());
        eq("điền rồi thì chắc chắn là trợ lý", true, lost.vouched(real).surely(real));
        eq("tên đang có thì giữ", "1/16000/1@com.vivo.agent@com.vivo.ai.copilot|", new MicOpen("1/16000/1", vivo, "").vouched(real).save());
        eq("điền tên không đụng tới lần mở gốc", "1/16000/1|16/1", lost.save());

        // --- Khung của trợ lý vừa hiện là bằng chứng thay cho cái tên ---
        Frame f = new Frame();
        eq("chưa có chuông nào thì chưa thấy khung", false, f.fresh(0));
        eq("và không có gì phải xét lại", null, f.again(0));
        f.bell("2", 10_000);
        eq("chuông báo khung hiện", true, f.fresh(10_000));
        eq("micro mở đúng hạn thì cùng một lần gọi", true, f.fresh(10_000 + Frame.NEAR));
        eq("khung hiện đã lâu thì micro mở là chuyện khác", false, f.fresh(10_001 + Frame.NEAR));
        f.bell("2", 20_000);
        f.bell("0", 21_000);
        eq("khung tắt rồi thì thôi", false, f.fresh(21_000));
        for (String odd : new String[] {null, "", "máy không cho đọc", "00", "-1"}) {
            f.bell("2", 22_000);
            f.bell(odd, 22_000);
            eq("không đọc được cài đặt (" + odd + ") thì coi như không thấy khung", false, f.fresh(22_000));
        }
        f.bell("12", 23_000);
        eq("số nào khác 0 cũng là đang hiện", true, f.fresh(23_000));

        // Micro mở trước khi chuông kịp kêu: chờ chuông rồi xét lại.
        f = new Frame();
        f.doubt(77, 30_000);
        eq("chuông chưa kêu thì chưa xét lại", null, f.again(30_100));
        f.bell("0", 30_200);
        eq("chuông báo khung tắt thì cũng không", null, f.again(30_200));
        f.bell("2", 30_300);
        eq("chuông báo khung hiện thì xét lại lần mở đó", 77, f.again(30_300));
        f.doubt(78, 40_000);
        f.bell("2", 40_000 + Frame.NEAR);
        eq("chuông tới đúng hạn", 78, f.again(40_000 + Frame.NEAR));
        f.doubt(79, 50_000);
        f.bell("2", 50_001 + Frame.NEAR);
        eq("micro mở đã lâu rồi khung mới hiện: của app khác, đang ghi âm chẳng hạn", null, f.again(50_001 + Frame.NEAR));
        f.doubt(80, 60_000);
        f.doubt(81, 60_100);
        f.bell("2", 60_200);
        eq("có hai lần thì xét lần sau cùng", 81, f.again(60_200));

        // --- Khung hiện mà máy không cho thấy trợ lý mở micro: chờ một chút rồi xét theo khung và tiếng chào ---
        f = new Frame();
        eq("chưa có khung nào thì không chờ gì", false, f.waiting());
        eq("và không có gì là lời gọi", false, f.call());
        f.bell("2", 10_000);
        eq("khung hiện thì chờ xem có micro không", true, f.waiting());
        eq("hết giờ mà không thấy: khung loại 2 là lúc trợ lý nghe, đo trên X200 Pro", true, f.call());
        eq("xét rồi thì thôi chờ", false, f.waiting());
        eq("và không tính thành hai lần gọi", false, f.call());
        f.bell("2", 20_000);
        eq("micro của trợ lý mở trong lúc chờ: máy này vẫn cho thấy nó", true, f.leaveToMic());
        eq("micro đã trả lời thì khỏi xét theo khung", false, f.waiting() || f.call());
        eq("không có khung nào đang chờ thì micro mở không chứng tỏ điều gì", false, f.leaveToMic());
        f.bell("2", 30_000);
        f.bell("0", 30_500);
        eq("khung tắt trước khi hết giờ thì không phải lời gọi", false, f.waiting() || f.call());
        f.bell("máy không cho đọc", 40_000);
        eq("không đọc được cài đặt thì không đoán", false, f.waiting() || f.call());
        f.bell("1", 50_000);
        eq("khung loại khác cũng chờ", true, f.waiting());
        eq("mà im lặng thì chưa chắc là lời gọi", false, f.call());
        f.bell("1", 60_000);
        eq("trợ lý cất tiếng chào", true, f.greeted("16/1"));
        eq("chào thêm tiếng nữa thì không tính lại giờ", false, f.greeted("16/1"));
        eq("khung loại khác mà trợ lý chào thì là lời gọi", true, f.call());
        f.bell("1", 70_000);
        eq("tiếng chào lần trước không tính cho lần này", false, f.call());
        eq("không chờ gì thì tiếng chào cũng không nói lên gì", false, f.greeted("16/1"));
        f.bell("2", 80_000);
        for (String odd : new String[] {"1/2", "4/4", "1/16", "160/1", "6/16"}) eq("tiếng " + odd + " là của nhạc, chuông, app khác", false, f.greeted(odd));
        eq("loại nội dung nào cũng được, miễn là tiếng của trợ lý", true, f.greeted("16/4"));
        eq("chờ tiếng chào xong vẫn nhanh hơn chờ hết giờ khi trợ lý chào đúng lúc như trên X200 Pro", true, 610 + Frame.GREETING < Frame.WAIT);

        // --- Ghép tiếng báo với lần mở micro ngay sau nó ---
        Ear e = new Ear();
        eq("không có tiếng nào trước đó", "k|", e.opened("k", none, 1000).save());
        e.sound("16/4", 1000);
        eq("tiếng vừa kêu xong", "k|16/4", e.opened("k", none, 1400).save());
        eq("tiếng kêu đúng hạn", "k|16/4", e.opened("k", none, 1000 + Ear.BEFORE).save());
        eq("tiếng kêu lâu rồi thì không tính", "k|", e.opened("k", none, 1001 + Ear.BEFORE).save());
        e.sound("1/2", 5000);
        e.sound("16/4", 5100);
        eq("nhiều tiếng thì lấy tiếng sát nhất", "k|16/4", e.opened("k", none, 5200).save());

        // --- Học qua hai lần gọi thử ---
        MicLesson l = new MicLesson();
        eq("chưa thử lần nào", 0, l.tries());
        eq("lần mở đầu tiên của một lần gọi thử", true, l.opened("m1", o, 0));
        eq("mở thêm trong cùng lần gọi thử", false, l.opened("m2", o, 0));
        eq("mới một lần thì chưa đủ", null, l.finish(none));
        eq("đã thử một lần", 1, l.tries());
        eq("lần gọi thử thứ hai", true, l.opened("m3", o, 0));
        eq("hai lần giống nhau thì học được; biết đích danh rồi thì khỏi xét tiếng báo, kẻo lúc nó không kêu lại không nhận ra",
                "6/16000/1@com.vivo.agent|", save(l.finish(none)));
        eq("học xong thì đếm lại từ đầu", 0, l.tries());

        l = new MicLesson();
        l.opened("m4", o, 0);
        l.finish(none);
        l.opened("m5", new MicOpen("1/48000/2", none, ""), 0);
        eq("lần hai khác hẳn thì chưa học", null, l.finish(none));
        eq("đã thử hai lần", 2, l.tries());
        l.opened("m6", o, 0);
        eq("chỉ so với lần liền trước", null, l.finish(none));
        l.opened("m7", o, 0);
        eq("rồi giống lần liền trước thì học", "6/16000/1@com.vivo.agent|", save(l.finish(none)));
        l = new MicLesson();
        l.opened("m8", ring, 0);
        l.finish(none);
        l.opened("m9", ring, 0);
        eq("không biết đích danh thì tiếng báo là dấu hiệu, phải giữ", ring.save(), save(l.finish(none)));

        // Nghe xong câu gọi, máy có thể mở micro một lần để soát lại câu đó, rồi trợ lý mới mở để nghe lệnh.
        MicOpen check = new MicOpen("1999/16000/1", none, ""), hear = new MicOpen("1/16000/2", none, "");
        l = new MicLesson();
        l.opened("m10", check, 0); l.opened("m11", hear, 0);
        l.finish(none);
        l.opened("m12", check, 0); l.opened("m13", hear, 0);
        eq("mở hai lần thì lấy lần sau, là lúc trợ lý đã hiện", hear.save(), save(l.finish(none)));
        l = new MicLesson();
        l.opened("m14", named, 0); l.opened("m15", hear, 0);
        l.finish(none);
        l.opened("m16", named, 0); l.opened("m17", hear, 0);
        eq("có lần mở biết đích danh trợ lý thì lấy lần đó", named.save(), save(l.finish(none)));
        l = new MicLesson();
        l.opened("m18", named, 0); l.opened("m19", hear, 0);
        l.finish(vivo);
        l.opened("m20", named, 0); l.opened("m21", hear, 0);
        eq("trợ lý lúc nào cũng được dùng micro thì tên nó không nói lên gì", hear.save(), save(l.finish(vivo)));

        // Trợ lý vừa tắt, máy mở lại bộ nghe câu gọi: đó không phải là một lần gọi thử mới.
        l = new MicLesson();
        l.opened("m22", check, 1000); l.opened("m23", named, 1500);
        l.finish(none);
        l.closed("m23", 8000);
        eq("micro mở lại ngay sau khi vừa tắt thì không tính là lần gọi thử mới", false, l.opened("m24", check, 7999 + Summons.QUIET));
        eq("vẫn là đã thử một lần", 1, l.tries());
        eq("im đủ lâu rồi mới mở thì là lần mới", true, l.opened("m25", check, 8000 + Summons.QUIET));
        l.closed("m25", 9600);
        eq("đang giữa một lần gọi thử thì cái trước tắt, cái sau mở vẫn tính", false, l.opened("m26", named, 9700));
        eq("nên vẫn học được đích danh trợ lý", named.save(), save(l.finish(none)));

        // Chỉ xét lúc trợ lý tắt micro. App khác vừa tắt thì không liên quan: lúc này hay là micro của Gemini, hoặc chính bộ nghe câu gọi.
        l = new MicLesson();
        l.closed("gemini", 5000);
        eq("micro của Gemini vừa tắt mà gọi thử thì vẫn tính", true, l.opened("a", o, 5300));
        l.finish(none);
        l.closed("a", 8000);
        eq("trợ lý tắt, máy mở lại bộ nghe câu gọi", false, l.opened("dò", check, 8300));
        l.closed("dò", 20_000);
        eq("bộ nghe đó tắt để nhường trợ lý: là lần gọi thử thứ hai", true, l.opened("b", o, 20_100));
        eq("nên học được", "6/16000/1@com.vivo.agent|", save(l.finish(none)));
    }

    static String save(MicOpen o) {
        return o == null ? null : o.save();
    }
}
