package io.github.mrshin0212.trovi;

import android.Manifest;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import io.github.mrshin0212.trovi.core.Assistant;
import io.github.mrshin0212.trovi.core.VivoAssistant;
import io.github.mrshin0212.trovi.core.VoiceSetup;
import io.github.mrshin0212.trovi.core.VoiceSetup.Hero;
import io.github.mrshin0212.trovi.core.VoiceSetup.Mark;
import io.github.mrshin0212.trovi.core.VoiceSetup.Step;
import io.github.mrshin0212.trovi.core.VoiceSetup.Tone;
import io.github.mrshin0212.trovi.core.Wait;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình "Gọi bằng giọng nói": ô lớn nói đang chạy hay còn thiếu bước nào, bên dưới là các quyền và
 * cài đặt. Đủ hết thì mỗi mục chỉ là một dòng; câu chỉ dẫn chỉ hiện ở dòng nào còn thiếu. Sổ ghi không nằm ở đây.
 */
public class VoiceActivity extends Screen {
    private static final String ON_LOCK_SCREEN = "Vào Quyền, bật 锁屏显示 (hiện trên màn hình khóa)";

    private Card permissions, hearing, lock;
    private Row read, open, stay, lockApp, lockGoogle, keep, pause, power, again, copy;
    private final List<Row> notices = new ArrayList<>();
    /** Vừa mở màn hình ra: thẻ nào đang gập mà có mục còn thiếu thì mở sẵn. */
    private boolean arriving;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        build(R.string.voice);
        menu(new String[] {"Nhật ký", getString(R.string.check)}, this::openLog, () -> startActivity(new Intent(this, CheckActivity.class)));

        permissions = card("quyen", R.drawable.ic_shield, "Quyền ứng dụng");
        read = permissions.row(R.drawable.ic_bell, "Đọc thông báo", () -> act(Step.READ));
        open = permissions.row(R.drawable.ic_layers, "Hiện trên ứng dụng khác", () -> act(Step.OPEN));
        stay = permissions.row(R.drawable.ic_cycle, "Chạy nền", () -> act(Step.STAY));
        permissions.row(R.drawable.ic_info, "Thông tin app Trovi", () -> act(Step.POPUP));

        hearing = card("nhan_dien", R.drawable.ic_sparkles, "Nhận diện trợ lý");
        again = hearing.row(R.drawable.ic_wave, "Học lại", this::askLearnAgain);
        // Chỉ cần khi phải trông vào thông báo của trợ lý.
        for (String pkg : VivoAssistant.PACKAGES) {
            if (Device.version(this, pkg) == null) continue;
            notices.add(hearing.row(R.drawable.ic_bell, "Thông báo của " + Voice.named(this, pkg), () -> openFirst(null,
                    new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg), appInfo(pkg))));
        }

        lock = card("man_khoa", R.drawable.ic_lock, "Màn hình khóa");
        lockApp = lock.row(R.drawable.ic_sparkle, "Trovi", () -> openFirst(ON_LOCK_SCREEN, appInfo(getPackageName())));
        lockGoogle = lock.row(R.drawable.ic_search, "Ứng dụng Google", () -> openFirst(ON_LOCK_SCREEN, appInfo(Assistant.GOOGLE_PKG)));
        lock.row(R.drawable.ic_gear, "Cài đặt trong Gemini", this::tellGeminiSetting);

        Card vivo = card("vivo", R.drawable.ic_phone, "Tối ưu vivo");
        vivo.row(R.drawable.ic_battery, "Pin: chạy nền không hạn chế", () -> openFirst("Tìm Trovi, bật 允许后台高耗电",
                screen("com.vivo.abe", "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity"),
                screen("com.iqoo.powersaving", "com.iqoo.powersaving.PowerSavingManagerActivity"),
                new Intent(Intent.ACTION_POWER_USAGE_SUMMARY), appInfo(getPackageName())));
        keep = vivo.row(R.drawable.ic_zz, "Giữ app luôn thức", this::toggleStay);
        vivo.row(R.drawable.ic_power, "Tự khởi động", () -> openFirst("Tìm Trovi, bật 自启动",
                screen("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                screen("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
                appInfo(getPackageName())));

        Card other = card("khac", R.drawable.ic_gear, "Cài đặt khác");
        pause = other.row(R.drawable.ic_clock, "", this::choosePause);
        copy = other.row(R.drawable.ic_copy, "Sao chép chẩn đoán", () -> act(Step.COPY));
        power = other.row(R.drawable.ic_power, "", () -> Voice.turn(this, !Voice.on(this))).accent();
        for (Card c : new Card[] {permissions, lock, vivo, other}) c.tidy();
    }

    private void act(Step step) {
        String me = getPackageName();
        switch (step) {
            case TURN_ON:
                Voice.turn(this, true);
                break;
            case GOOGLE:
                startActivity(new Intent(this, CheckActivity.class));
                break;
            case READ:
                openFirst(null, new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, new ComponentName(this, AssistantWatcher.class).flattenToString()),
                        new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), new Intent(Settings.ACTION_SETTINGS));
                break;
            case OPEN:
                openFirst(null, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", me, null)), appInfo(me));
                break;
            case POPUP:
                openFirst(null, appInfo(me));
                break;
            case STAY:
                Voice.stayAsked(this);
                openFirst(null, new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", me, null)),
                        new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), appInfo(me));
                break;
            case COPY:
                copyReport(copy);
                break;
            default:
        }
    }

    private void toggleStay() {
        // Phải xin trước rồi mới bật: treo thông báo lúc chưa được phép thì máy bỏ luôn, sau đó có cho phép nó cũng không hiện ra.
        if (!Voice.stay(this) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 0);
        } else Voice.stay(this, !Voice.stay(this));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] what, int[] answers) {
        Voice.stay(this, true);
    }

    private void askLearnAgain() {
        open(new Sheet(this, "Học lại cách nhận ra trợ lý?")
                .text("App sẽ quên cách nhận ra trợ lý của máy. Sau đó để màn hình này mở rồi nói " + VoiceSetup.PHRASE
                        + ", một hay hai lần tuỳ máy, cho app nhớ lại.")
                .button("Thôi", false, () -> { })
                .button("Học lại", true, () -> Voice.learnAgain(this)));
    }

    private void choosePause() {
        Sheet s = new Sheet(this, "Đợi trợ lý chào")
                .text("Trợ lý của máy hiện lên rồi thì đợi bao lâu mới mở Gemini. Gemini nghe nhầm tiếng chào của nó thì chọn lâu hơn.");
        for (Wait w : Wait.values()) {
            s.choice(w.label, w == Voice.pause(this), () -> {
                Voice.pause(this, w);
                refresh();
            });
        }
        open(s);
    }

    private void tellGeminiSetting() {
        Sheet s = new Sheet(this, "Cài đặt trong Gemini")
                .text("Để Gemini trả lời cả lúc khóa máy. Bật rồi thì ai cầm máy cũng gọi được Gemini.");
        s.line(0, "1.", "Mở app Gemini, bấm ảnh hồ sơ ở góc trên.");
        s.line(0, "2.", "Vào Cài đặt, chọn Gemini trên màn hình khoá.");
        s.line(0, "3.", "Bật Sử dụng Gemini mà không cần mở khoá.");
        Intent app = Device.geminiApp(this);
        open(app == null ? s.button("Đóng", false, () -> { })
                : s.button("Đóng", false, () -> { }).button("Mở app Gemini", true, () -> startActivity(app)));
    }

    @Override
    protected void onStart() {
        super.onStart();
        arriving = true;
        Voice.screen = this::refresh;
        Watch.get(this).screenChanged();
        AssistantWatcher.mend(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        copy.noChip();
        refresh();
    }

    @Override
    protected void onStop() {
        super.onStop();
        Voice.screen = null;
        Watch.get(this).screenChanged();
    }

    private static Intent screen(String pkg, String name) {
        return new Intent().setClassName(pkg, name);
    }

    private void refresh() {
        VoiceSetup s = Voice.setup(this);
        Hero h = s.hero();
        boolean good = h.tone == Tone.GOOD;
        banner.show(h.tone, h.pill, h.label, h.title, h.detail);
        banner.button(h.step.button, () -> act(h.step));
        // Chỉ cho bấm khi app đã biết phân biệt trợ lý với Gemini; chưa biết mà gọi Gemini từ đây thì app học nhầm micro của Gemini.
        banner.orb(good ? BannerArt.Orb.WIDE : BannerArt.Orb.SIDE, good && s.known() ? this::callGemini : null);

        read.mark(s.read()).hint(s.read() == Mark.YES ? null
                : "Máy báo bị hạn chế thì vào Thông tin app, bấm ⋮ ở góc trên, cho phép cài đặt bị hạn chế, rồi làm lại.");
        open.mark(s.open()).hint(s.open() == Mark.PART ? "Còn mục 后台弹出界面 trong Thông tin app, phần Quyền." : null);
        stay.mark(s.stay()).hint(s.stay() == Mark.YES ? null : "Thiếu mục này thì về màn hình chính gọi lúc được lúc không.");
        again.visible(s.byMic || s.byFrame);
        for (Row r : notices) r.visible(!s.known());
        lockApp.mark(s.lockedApp()).hint(s.lockedApp().missing() ? "Thông tin app, phần Quyền, bật 锁屏显示." : null);
        lockGoogle.mark(s.lockedGoogle()).hint(s.lockedGoogle().missing() ? "Thông tin app, phần Quyền, bật 锁屏显示." : null);
        keep.on(Voice.stay(this));
        pause.label("Đợi trợ lý chào: " + Voice.pause(this).label);
        power.label(s.on ? "Tắt gọi bằng giọng nói" : "Bật lại gọi bằng giọng nói");
        hearing.tidy();
        if (!arriving) return;
        arriving = false;
        if (s.permissionsMissing()) permissions.open(true);
        if (s.lockMissing()) lock.open(true);
    }
}
