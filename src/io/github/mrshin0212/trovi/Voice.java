package io.github.mrshin0212.trovi;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.app.NotificationManager;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import io.github.mrshin0212.trovi.core.Assistant;
import io.github.mrshin0212.trovi.core.Journal;
import io.github.mrshin0212.trovi.core.MicOpen;
import io.github.mrshin0212.trovi.core.VivoAssistant;
import io.github.mrshin0212.trovi.core.VoiceSetup;
import io.github.mrshin0212.trovi.core.Wait;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Cài đặt, tình trạng và sổ ghi của phần gọi bằng giọng nói (chỉ nằm trong máy). Chỉ dùng trên luồng giao diện. */
final class Voice {
    private static final String ON = "giong_bat", WAIT = "giong_doi", LOG = "giong_so", CALLS = "giong_so_lan",
            BLOCKED = "giong_bi_chan", LEARNED = "giong_micro", GEMINI = "giong_micro_gemini", KEPT = "giong_dang_do",
            SEEN = "giong_thay_micro_tren", FRAME = "giong_qua_khung", LOCKED = "giong_khoa_may", STAY = "giong_giu_thuc", STAY_ASKED = "giong_da_xin_nen", WAKES = "giong_so_lan_danh_thuc", WOKEN = "giong_danh_thuc_luc";
    /** Sổ giữ chừng này việc. Đoạn chẩn đoán gộp các việc cách nhau dưới ONE_CALL_MS vào một dòng và chỉ lấy vài dòng mới nhất. */
    private static final int LOG_LINES = 80, REPORT_LINES = 8;
    private static final long ONE_CALL_MS = 10_000;
    /** App chạy chưa được chừng này mà bị chuông gọi thì chính cái chuông đó bật nó lên. */
    private static final long FRESH_MS = 3000;
    /**
     * Kiểu mở micro của app Google 17.85, cũng là kiểu thường gặp ở các app nghe giọng nói. Dùng khi chưa thấy Gemini
     * mở micro lần nào: trợ lý mà chỉ có đúng kiểu này làm dấu hiệu thì ai đọc chính tả cũng làm Gemini bật lên.
     */
    private static final String GEMINI_USUAL = "6/16000/1|";
    /** Nơi vivo ghi app nào được 后台弹出界面, 自启动 và 锁屏显示, theo các bài chỉ dẫn lập trình của Trung Quốc; máy có thể không cho xem. */
    private static final String VIVO = "content://com.vivo.permissionmanager.provider.permission/", POPUPS = "start_bg_activity",
            STARTS = "bg_start_up_apps", ON_LOCK_SCREEN = "control_locked_screen_action";

    /** Màn hình "Gọi bằng giọng nói" đang mở thì đặt việc vẽ lại vào đây; null là không mở. */
    static Runnable screen;

    /** App nào là trợ lý: nhớ lại để khỏi hỏi hệ thống ở mỗi thông báo. */
    private static final Map<String, Boolean> known = new HashMap<>();

    private Voice() { }

    static boolean on(Context c) {
        return Device.prefs(c).getBoolean(ON, true);
    }

    static void turn(Context c, boolean on) {
        Device.prefs(c).edit().putBoolean(ON, on).apply();
        Watch.get(c).settle();
        log(c, on ? "bật lại" : "tắt");
    }

    /** Có cần canh trợ lý không. Ai chỉ dùng icon thì không cho đọc thông báo, và app không làm gì ở nền cả. */
    static boolean wanted(Context c) {
        return on(c) && mayRead(c);
    }

    /** Giữ app luôn thức bằng một thông báo treo sẵn. */
    static boolean stay(Context c) {
        return Device.prefs(c).getBoolean(STAY, false);
    }

    static void stay(Context c, boolean stay) {
        Device.prefs(c).edit().putBoolean(STAY, stay).apply();
        Watch.get(c).settle();
        log(c, stay ? "bật giữ app thức" : "tắt giữ app thức");
    }

    /** Đã xin cho chạy nền một lần; máy có đồng ý hay không thì hỏi máy. */
    static void stayAsked(Context c) {
        Device.prefs(c).edit().putBoolean(STAY_ASKED, true).apply();
    }

    /** Việc đang dở của Summons, cất từ trước khi app bị tắt. Máy đã khởi động lại thì bỏ: đồng hồ và tên các lần mở micro đếm lại từ đầu. */
    static String kept(Context c) {
        String s = Device.prefs(c).getString(KEPT, ""), boot = boot(c);
        return s.startsWith(boot) ? s.substring(boot.length()) : "";
    }

    static void keep(Context c, String s) {
        Device.prefs(c).edit().putString(KEPT, boot(c) + s).apply();
    }

    /** Lần khởi động thứ mấy của máy. */
    private static String boot(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0) + "\n";
    }

    /** Chuông vừa đánh thức app. */
    static void woken(Context c, String bell) {
        SharedPreferences p = Device.prefs(c);
        p.edit().putInt(WAKES, p.getInt(WAKES, 0) + 1).putString(WOKEN, Device.stamp("dd/MM HH:mm:ss")).apply();
        boolean fresh = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() < FRESH_MS;
        String lock = !Device.locked(c) ? "" : c.getSystemService(PowerManager.class).isInteractive() ? ", đang khoá" : ", đang khoá, màn hình tắt";
        log(c, (fresh ? "máy bật lại app" : "máy đánh thức app") + " (khung trợ lý: " + bell + lock + ")");
    }

    static Wait pause(Context c) {
        return Wait.saved(Device.prefs(c).getInt(WAIT, 0));
    }

    static void pause(Context c, Wait w) {
        Device.prefs(c).edit().putInt(WAIT, w.ms).apply();
    }

    static boolean isAssistant(Context c, String pkg) {
        Boolean is = known.get(pkg);
        if (is == null) known.put(pkg, is = VivoAssistant.is(pkg, label(c, pkg)));
        return is;
    }

    /** Tên app, null nếu máy không cho xem. */
    static String label(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    static String named(Context c, String pkg) {
        String label = label(c, pkg);
        return label == null ? pkg : label;
    }

    /** Kiểu mở micro của trợ lý, null nếu chưa học. */
    static MicOpen learned(Context c) {
        return MicOpen.saved(Device.prefs(c).getString(LEARNED, ""));
    }

    static void learn(Context c, MicOpen how) {
        Device.prefs(c).edit().putString(LEARNED, how.save()).apply();
        sawMic(c);
        log(c, "từ giờ nhận ra trợ lý qua micro: " + how.save());
    }

    static void learnAgain(Context c) {
        Device.prefs(c).edit().remove(LEARNED).remove(SEEN).remove(FRAME).putInt(CALLS, 0).apply();
        Watch.get(c).learnAgain();
        log(c, "học lại cách nhận ra trợ lý");
    }

    /** Kiểu mở micro của chính Gemini, thấy được sau mỗi lần bấm icon. */
    static void rememberGemini(Context c, MicOpen how) {
        Device.prefs(c).edit().putString(GEMINI, how.save()).apply();
        tell();
    }

    static MicOpen gemini(Context c) {
        return MicOpen.saved(Device.prefs(c).getString(GEMINI, GEMINI_USUAL));
    }

    /** Gemini cũng mở micro đúng kiểu đã học: dùng nó thì mỗi lần Gemini nghe tiếp là bị gọi lại từ đầu. */
    static boolean clash(Context c) {
        MicOpen learned = learned(c);
        return learned != null && learned.clash(gemini(c));
    }

    /** Biết cách nhận ra trợ lý qua micro. Máy có còn cho thấy micro của nó không thì xem seesMic. */
    static boolean byMic(Context c) {
        return learned(c) != null && !clash(c);
    }

    /** Đã thấy trợ lý mở micro trên đúng bản máy này: chỉ cần trông vào micro. */
    static boolean seesMic(Context c) {
        return byMic(c) && makeup(c).equals(Device.prefs(c).getString(SEEN, ""));
    }

    /** Vừa nhận ra trợ lý qua micro. */
    static void sawMic(Context c) {
        if (!seesMic(c)) Device.prefs(c).edit().putString(SEEN, makeup(c)).remove(FRAME).apply();
    }

    /** Bản của máy và của các trợ lý. Cái nào lên bản mới cũng có thể làm app không còn thấy micro, như X200 Pro khi lên Android 17. */
    private static String makeup(Context c) {
        StringBuilder s = new StringBuilder().append(Build.VERSION.SDK_INT).append(' ').append(Build.DISPLAY);
        for (String pkg : VivoAssistant.PACKAGES) s.append(' ').append(Device.version(c, pkg));
        return s.toString();
    }

    /** Không thấy micro của trợ lý, đang nhận ra nó qua khung của nó. */
    static boolean byFrame(Context c) {
        return Device.prefs(c).getBoolean(FRAME, false);
    }

    /** Vừa nhận ra trợ lý qua khung của nó. */
    static void sawFrame(Context c) {
        Device.prefs(c).edit().putBoolean(FRAME, true).apply();
    }

    static boolean mayRead(Context c) {
        return c.getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(new ComponentName(c, AssistantWatcher.class));
    }

    private static Boolean vivoAllows(Context c, String what, String pkg) {
        try (Cursor q = c.getContentResolver().query(Uri.parse(VIVO + what), null, "pkgname = ?", new String[] {pkg}, null)) {
            if (q == null || !q.moveToFirst()) return null;
            int state = q.getColumnIndex("currentstate");
            return state < 0 ? null : q.getInt(state) == 0;
        } catch (RuntimeException e) {
            // Lỗi do phía vivo trả về, không biết trước là loại nào: coi như không cho xem.
            return null;
        }
    }

    static VoiceSetup setup(Context c) {
        VoiceSetup s = new VoiceSetup();
        s.on = on(c);
        s.google = Device.assistant(c).worthCalling();
        s.mayRead = mayRead(c);
        s.listening = AssistantWatcher.connected();
        s.mayOpen = Settings.canDrawOverlays(c);
        s.vivoMayOpen = vivoAllows(c, POPUPS, c.getPackageName());
        s.lockedOk = vivoAllows(c, ON_LOCK_SCREEN, c.getPackageName());
        s.googleLockedOk = vivoAllows(c, ON_LOCK_SCREEN, Assistant.GOOGLE_PKG);
        s.locked = VoiceSetup.Locked.saved(Device.prefs(c).getString(LOCKED, ""));
        s.mayStay = c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName());
        s.stayAsked = Device.prefs(c).getBoolean(STAY_ASKED, false);
        s.blocked = Device.prefs(c).getBoolean(BLOCKED, false);
        s.calls = Device.prefs(c).getInt(CALLS, 0);
        s.tries = Watch.get(c).tries();
        s.byMic = learned(c) != null;
        s.clash = clash(c);
        s.byFrame = byFrame(c);
        return s;
    }

    /** Cửa sổ gọi Gemini đã mở được. */
    static void opened(Context c) {
        Device.prefs(c).edit().putBoolean(BLOCKED, false).putInt(CALLS, Device.prefs(c).getInt(CALLS, 0) + 1).apply();
        tell();
    }

    static void blocked(Context c) {
        boolean locked = Device.locked(c);
        if (locked) lockedCall(c, VoiceSetup.Locked.APP);
        else Device.prefs(c).edit().putBoolean(BLOCKED, true).apply();
        log(c, "máy chặn, cửa sổ gọi Gemini không mở được" + (locked ? " lúc khoá máy" : ""));
    }

    /** Vừa gọi lúc máy đang khoá: Gemini có hiện được không, hay màn hình khoá chặn mất cái gì. */
    static void lockedCall(Context c, VoiceSetup.Locked what) {
        Device.prefs(c).edit().putString(LOCKED, what.name()).apply();
        tell();
    }

    static void log(Context c, String line) {
        Device.prefs(c).edit().putString(LOG, Journal.add(events(c), Device.stamp("dd/MM HH:mm:ss.SSS"), line, LOG_LINES)).apply();
        tell();
    }

    /** Các việc vừa xảy ra, mới nhất ở trên. */
    static String events(Context c) {
        return Device.prefs(c).getString(LOG, "");
    }

    private static void tell() {
        if (screen != null) screen.run();
    }

    static String report(Context c) {
        VoiceSetup s = setup(c);
        StringBuilder who = new StringBuilder();
        for (String pkg : VivoAssistant.PACKAGES) {
            String version = Device.version(c, pkg);
            if (version != null) who.append("\n  ").append(named(c, pkg)).append(" (").append(pkg).append(") ").append(version);
        }
        SharedPreferences p = Device.prefs(c);
        String events = events(c), learned = p.getString(LEARNED, ""), gemini = p.getString(GEMINI, "");
        ActivityManager system = c.getSystemService(ActivityManager.class);
        StringBuilder ends = new StringBuilder();
        for (ApplicationExitInfo end : system.getHistoricalProcessExitReasons(null, 0, 6)) {
            ends.append("\n  ").append(Device.stamp("dd/MM HH:mm:ss", end.getTimestamp())).append(" lý do ").append(end.getReason())
                    .append(end.getDescription() == null ? "" : ", " + end.getDescription());
        }
        Set<String> always = Watch.get(c).always();
        return "Gọi bằng giọng nói: " + (s.on ? "bật" : "tắt") + ", đã gọi " + s.calls + " lần, đợi " + pause(c).label
                + "\nĐọc thông báo: " + yes(s.mayRead) + ", đang nối: " + yes(s.listening)
                + "\nHiện trên app khác: " + yes(s.mayOpen) + ", 后台弹出界面: "
                + yes(s.vivoMayOpen) + (s.blocked ? ", lần gần nhất bị chặn" : "")
                + "\nLúc khoá máy, 锁屏显示: " + yes(s.lockedOk) + ", của app Google: " + yes(s.googleLockedOk)
                + (s.locked == VoiceSetup.Locked.APP ? ", lần gần nhất bị chặn" : s.locked == VoiceSetup.Locked.GEMINI ? ", lần gần nhất Gemini bị che"
                        : s.locked == VoiceSetup.Locked.SHOWN ? ", lần gần nhất Gemini hiện được" : "")
                + "\nChạy nền: " + (s.mayStay ? "đã cho" : s.stayAsked ? "đã xin, chưa cho" : "chưa xin") + ", giữ app thức: "
                + (!stay(c) ? "tắt" : c.getSystemService(NotificationManager.class).areNotificationsEnabled() ? "bật" : "bật mà bị chặn thông báo")
                + ", 自启动: " + yes(vivoAllows(c, STARTS, c.getPackageName()))
                + ", nhóm " + c.getSystemService(UsageStatsManager.class).getAppStandbyBucket()
                + (system.isBackgroundRestricted() ? ", máy đang hạn chế app" : "")
                + "\nChuông đánh thức: " + WakeJob.state(c) + ", đã kêu " + p.getInt(WAKES, 0) + " lần"
                + (p.contains(WOKEN) ? ", lần cuối " + p.getString(WOKEN, "") : "")
                + "\nTrợ lý của vivo: " + (who.length() == 0 ? "không thấy" : who)
                + "\nNhận ra trợ lý qua: " + (s.byFrame ? "khung của nó" : byMic(c) ? "micro " + learned : "thông báo hoặc khung của nó")
                + (s.clash ? " (micro " + learned + " trùng với Gemini)" : "")
                + "\nGemini mở micro kiểu: " + (gemini.isEmpty() ? "chưa thấy" : gemini)
                + "\nTrợ lý được dùng micro cả lúc nghỉ: " + (always.isEmpty() ? "không" : always)
                + "\nMáy tắt app gần đây:" + (ends.length() == 0 ? " không có" : ends)
                + "\nApp thấy gì, mới nhất ở trên:\n" + (events.isEmpty() ? "chưa ghi gì" : Journal.grouped(events, ONE_CALL_MS, REPORT_LINES));
    }

    private static String yes(Boolean b) {
        return b == null ? "không xem được" : b ? "có" : "không";
    }
}
