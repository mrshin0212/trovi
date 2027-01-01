package io.github.mrshin0212.trovi;

import android.Manifest;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import io.github.mrshin0212.trovi.core.Advice;
import io.github.mrshin0212.trovi.core.Assistant;
import io.github.mrshin0212.trovi.core.Brief;
import io.github.mrshin0212.trovi.core.CallType;
import io.github.mrshin0212.trovi.core.Flow;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Đọc tình trạng máy và giữ vài dòng nhật ký của các lần bấm gần đây (chỉ nằm trong máy). */
final class Device {
    static final String GEMINI_PKG = "com.google.android.apps.bard";
    private static final String SPEECH_PKG = "com.google.android.tts";
    private static final String LOG = "nhat_ky", PROBLEM = "loi_gan_nhat", HABIT = "so_lan_phai_danh_thuc", CALL = "cach_goi";
    private static final int LOG_LINES = 10;

    private Device() { }

    static Assistant assistant(Context c) {
        try {
            return Assistant.read(
                    Settings.Secure.getString(c.getContentResolver(), "voice_interaction_service"),
                    Settings.Secure.getString(c.getContentResolver(), "assistant"), true);
        } catch (SecurityException e) {
            return Assistant.read(null, null, false);
        }
    }

    /** Dịch vụ nhận giọng nói của máy, xem {@link Assistant#recognizer}. */
    private static String recognizer(Context c) {
        String s;
        try {
            s = Settings.Secure.getString(c.getContentResolver(), "voice_recognition_service");
        } catch (SecurityException e) {
            return "máy không cho đọc";
        }
        ComponentName name = s == null ? null : ComponentName.unflattenFromString(s);
        boolean installed = name != null;
        try {
            if (installed) c.getPackageManager().getServiceInfo(name, 0);
        } catch (PackageManager.NameNotFoundException e) {
            installed = false;
        }
        return Assistant.recognizer(s, installed);
    }

    /** Phiên bản của một app, null nếu chưa cài. */
    static String version(Context c, String pkg) {
        try {
            return c.getPackageManager().getPackageInfo(pkg, 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    static CallType callType(Context c) {
        return CallType.saved(prefs(c).getInt(CALL, 0));
    }

    /** Chuyển sang cách gọi kế tiếp và nhớ luôn. */
    static CallType nextCallType(Context c) {
        CallType next = callType(c).next();
        prefs(c).edit().putInt(CALL, next.number).apply();
        return next;
    }

    /** App Google có được dùng micro không; không thì Gemini hiện ra mà micro tắt. */
    private static boolean googleMic(Context c) {
        return c.getPackageManager().checkPermission(Manifest.permission.RECORD_AUDIO, Assistant.GOOGLE_PKG)
                == PackageManager.PERMISSION_GRANTED;
    }

    static List<String> advice(Context c) {
        return Advice.of(assistant(c).kind, version(c, Assistant.GOOGLE_PKG) != null, googleMic(c), version(c, SPEECH_PKG) != null,
                lastProblem(c), volume(c));
    }

    static String report(Context c) {
        Assistant who = assistant(c);
        AudioManager audio = c.getSystemService(AudioManager.class);
        String log = prefs(c).getString(LOG, "");
        return "Trovi " + version(c, c.getPackageName()) + ", " + stamp()
                + "\nMáy: " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + ", " + Build.DISPLAY
                + "\nMáy khởi động lúc: " + stamp("dd/MM HH:mm", System.currentTimeMillis() - SystemClock.elapsedRealtime())
                + "\nTrợ lý mặc định: " + name(who)
                + "\nDịch vụ nhận giọng nói: " + recognizer(c)
                + "\nApp Google: " + orMissing(version(c, Assistant.GOOGLE_PKG))
                + "\nApp Gemini: " + orMissing(version(c, GEMINI_PKG))
                + "\nGiọng nói của Google: " + orMissing(version(c, SPEECH_PKG))
                + "\nQuyền micro của app Google: " + (googleMic(c) ? "có" : "không")
                + "\nCách gọi: " + callType(c).describe()
                + "\nÂm lượng đa phương tiện: " + volume(c) + "/" + audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                + "\nĐánh thức app Google trước khi gọi: " + (wakeFirst(c) ? "có" : "không")
                + "\n\n" + Voice.report(c)
                + "\n\nLần bấm gần đây:\n" + (log.isEmpty() ? "chưa có" : log);
    }

    /** Màn hình khoá đang hiện, hoặc đang bị thứ khác che. */
    static boolean locked(Context c) {
        return c.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    /** Ghi kết quả một lần gọi. */
    static void remember(Context c, Flow flow, boolean byVoice, boolean locked) {
        String s;
        if (flow.guessed()) s = "đã gọi (máy nhận lệnh sau " + flow.acceptedAfter()
                + " ms), không rõ Gemini có hiện không vì màn hình khác đang ở trên";
        else if (flow.shown()) s = "Gemini hiện sau " + flow.shownAfter() + " ms (máy nhận lệnh sau " + flow.acceptedAfter()
                + " ms, gọi " + flow.calls() + " lần)" + (flow.neededWake() ? ", phải đánh thức app Google" : flow.woken() ? ", đánh thức sẵn" : "");
        else if (flow.problem() == Flow.Problem.REFUSED) s = "máy không nhận lệnh";
        else if (flow.problem() == Flow.Problem.NOT_SHOWN) s = "máy nhận lệnh sau " + flow.acceptedAfter()
                + " ms, gọi " + flow.calls() + " lần nhưng Gemini không hiện";
        else if (flow.problem() == Flow.Problem.COVERED) s = "có màn hình khác đang che (thường là Gemini của lần trước), không gọi";
        else s = "bị huỷ giữa chừng" + (flow.acceptedAfter() < 0 ? ", chưa kịp gọi" : ", đã gọi sau " + flow.acceptedAfter() + " ms");
        if (flow.calls() == 0 && assistant(c).kind == Assistant.Kind.GOOGLE_NOT_RUNNING) s += ", dịch vụ trợ lý Google trống";
        s += flow.linkedAfter() < 0 ? ", không nối được app Google" : ", nối app Google sau " + flow.linkedAfter() + " ms";
        s += ", cách gọi số " + callType(c).number;
        write(c, (byVoice ? "giọng nói" + (locked ? " lúc khoá máy: " : ": ") : "") + s, flow.problem());
        prefs(c).edit().putInt(HABIT, flow.habit(prefs(c).getInt(HABIT, 0))).apply();
    }

    /** Máy này hay làm app Google ngủ thì đánh thức nó trước khi gọi, khỏi chờ lần gọi đầu. */
    static boolean wakeFirst(Context c) {
        return Flow.wakeFirst(prefs(c).getInt(HABIT, 0));
    }

    static void rememberNotCalled(Context c, Assistant who) {
        write(c, "không gọi, trợ lý mặc định: " + name(who), Flow.Problem.NONE);
    }

    private static Flow.Problem lastProblem(Context c) {
        return Flow.Problem.valueOf(prefs(c).getString(PROBLEM, Flow.Problem.NONE.name()));
    }

    /** Các lần gọi gần đây, mới nhất ở trên, nói gọn cho người dùng đọc. */
    static List<Brief> calls(Context c) {
        return Brief.of(prefs(c).getString(LOG, ""), stamp("dd/MM"), LOG_LINES);
    }

    private static void write(Context c, String line, Flow.Problem problem) {
        StringBuilder out = new StringBuilder(stamp()).append("  ").append(line);
        String[] old = prefs(c).getString(LOG, "").split("\n");
        for (int i = 0; i < old.length && i < LOG_LINES - 1; i++) if (!old[i].isEmpty()) out.append('\n').append(old[i]);
        prefs(c).edit().putString(LOG, out.toString()).putString(PROBLEM, problem.name()).apply();
    }

    private static String name(Assistant who) {
        switch (who.kind) {
            case GOOGLE: return "Google";
            case GOOGLE_NOT_RUNNING: return "Google, nhưng dịch vụ chưa chạy";
            case OTHER: return who.pkg;
            case NONE: return "chưa chọn";
            default: return "máy không cho đọc";
        }
    }

    private static int volume(Context c) {
        return c.getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_MUSIC);
    }

    private static String orMissing(String version) {
        return version == null ? "chưa cài" : version;
    }

    private static String stamp() {
        return stamp("dd/MM HH:mm:ss");
    }

    static String stamp(String pattern) {
        return stamp(pattern, System.currentTimeMillis());
    }

    static String stamp(String pattern, long time) {
        return new SimpleDateFormat(pattern, Locale.ROOT).format(new Date(time));
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("app", Context.MODE_PRIVATE);
    }

    static Intent geminiApp(Context c) {
        return c.getPackageManager().getLaunchIntentForPackage(GEMINI_PKG);
    }
}
