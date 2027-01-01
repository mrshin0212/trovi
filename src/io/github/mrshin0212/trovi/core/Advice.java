package io.github.mrshin0212.trovi.core;

import java.util.ArrayList;
import java.util.List;

/** Việc cần làm, suy ra từ tình trạng máy. */
public final class Advice {
    /** Câu duy nhất khi không có gì phải sửa. */
    public static final String FINE = "Chưa thấy gì sai.";

    private static final String NOT_GOOGLE = "Trợ lý mặc định chưa phải là Google", NOT_RUNNING = "Trợ lý Google chưa chạy",
            NOT_SHOWN = "Đã gọi nhưng Gemini không hiện";

    private Advice() { }

    /** Sai ở đâu, nói gọn cho chữ hiện ngay lúc gọi; null là chưa biết. Lời khuyên đầy đủ ở {@link #of} mở đầu bằng đúng câu này. */
    public static String reason(Assistant.Kind who, Flow.Problem problem) {
        if (who == Assistant.Kind.NONE || who == Assistant.Kind.OTHER) return NOT_GOOGLE;
        if (who == Assistant.Kind.GOOGLE_NOT_RUNNING || problem == Flow.Problem.REFUSED) return NOT_RUNNING;
        return problem == Flow.Problem.NOT_SHOWN ? NOT_SHOWN : null;
    }

    public static List<String> of(Assistant.Kind who, boolean googleApp, boolean googleMic, boolean googleSpeech, Flow.Problem last,
            int volume) {
        List<String> out = new ArrayList<>();
        if (!googleApp) out.add("Chưa cài app Google. Cài app Google rồi thử lại.");
        else if (!googleMic) {
            out.add("App Google chưa có quyền micro nên Gemini hiện ra mà không nghe. Bấm \"Quyền của app Google\", vào mục Quyền, "
                    + "chọn Micro rồi cho phép khi dùng ứng dụng.");
        }
        if (who == Assistant.Kind.NONE || who == Assistant.Kind.OTHER) {
            out.add(NOT_GOOGLE + ". Bấm \"Chọn trợ lý mặc định\" rồi chọn Google.");
        } else if (who == Assistant.Kind.GOOGLE_NOT_RUNNING || last == Flow.Problem.REFUSED) {
            out.add(NOT_RUNNING + ", hay gặp sau khi khởi động lại máy. Bấm \"Chọn trợ lý mặc định\", "
                    + "chọn \"Không có\", rồi chọn lại Google.");
            if (!googleSpeech) {
                out.add("Nếu lần nào khởi động lại cũng bị: cài thêm \"Speech Recognition & Synthesis\" của Google trên CH Play.");
            }
        }
        if (last == Flow.Problem.NOT_SHOWN) {
            out.add(NOT_SHOWN + ". Vào phần quyền của app Google, bật hiện cửa sổ khi chạy nền "
                    + "(后台弹出界面) nếu máy có mục này, rồi thử lại.");
        }
        if (volume == 0) {
            out.add("Âm lượng đa phương tiện đang ở mức 0, sẽ không nghe được Gemini trả lời. Tăng lên một nấc.");
        }
        if (out.isEmpty()) out.add(FINE);
        return out;
    }
}
