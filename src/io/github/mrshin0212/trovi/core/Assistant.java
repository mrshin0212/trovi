package io.github.mrshin0212.trovi.core;

/** Trợ lý mặc định của máy đang là ai, đọc từ hai dòng cài đặt "voice_interaction_service" và "assistant". */
public final class Assistant {
    public enum Kind {
        GOOGLE,
        /** Đã chọn Google nhưng dịch vụ trống: hay gặp trên máy vivo sau khi khởi động lại. */
        GOOGLE_NOT_RUNNING,
        NONE, OTHER,
        /** Máy không cho app đọc cài đặt này. */
        UNREADABLE
    }

    public static final String GOOGLE_PKG = "com.google.android.googlequicksearchbox";

    public final Kind kind;
    /** Tên gói của trợ lý, chuỗi rỗng nếu không có. */
    public final String pkg;

    private Assistant(Kind kind, String pkg) {
        this.kind = kind;
        this.pkg = pkg;
    }

    /** Dịch vụ thoại là thứ hệ thống thật sự gọi, nên nó được xét trước dòng "assistant". */
    public static Assistant read(String service, String assistant, boolean readable) {
        if (!readable) return new Assistant(Kind.UNREADABLE, "");
        String svc = pkgOf(service), chosen = pkgOf(assistant);
        if (svc.equals(GOOGLE_PKG)) return new Assistant(Kind.GOOGLE, svc);
        if (!svc.isEmpty()) return new Assistant(Kind.OTHER, svc);
        if (chosen.equals(GOOGLE_PKG)) return new Assistant(Kind.GOOGLE_NOT_RUNNING, chosen);
        if (!chosen.isEmpty()) return new Assistant(Kind.OTHER, chosen);
        return new Assistant(Kind.NONE, "");
    }

    /** Chỉ dừng khi biết chắc sẽ gọi nhầm người; không đọc được thì cứ gọi. */
    public boolean worthCalling() {
        return kind != Kind.NONE && kind != Kind.OTHER;
    }

    /**
     * Dịch vụ nhận giọng nói của máy (dòng cài đặt "voice_recognition_service"), để ghi vào đoạn chẩn đoán. Android khởi động mà thấy dòng này trống
     * hoặc trỏ tới thứ không còn thì xoá luôn dịch vụ trợ lý của app Google, thành {@link Kind#GOOGLE_NOT_RUNNING}; bỏ chọn rồi chọn lại
     * Google thì trợ lý chạy lại nhưng dòng này vẫn y nguyên (đo trên máy ảo Android 16).
     */
    public static String recognizer(String setting, boolean installed) {
        if (pkgOf(setting).isEmpty()) return "trống";
        return installed ? setting : setting + ", không thấy trong máy";
    }

    private static String pkgOf(String component) {
        if (component == null) return "";
        int slash = component.indexOf('/');
        return slash < 0 ? component : component.substring(0, slash);
    }
}
