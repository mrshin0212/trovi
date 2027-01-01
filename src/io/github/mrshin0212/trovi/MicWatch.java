package io.github.mrshin0212.trovi;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.AudioRecordingConfiguration;
import android.os.SystemClock;
import io.github.mrshin0212.trovi.core.Ear;
import io.github.mrshin0212.trovi.core.MicOpen;
import io.github.mrshin0212.trovi.core.VivoAssistant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Hệ thống báo cho lớp này mỗi khi có app mở, tắt micro hoặc phát tiếng. App không mở micro và không nghe được gì: Android chỉ cho
 * biết kiểu mở, không nói là app nào.
 */
final class MicWatch {
    interface Listener {
        /** @param muted những lần mở đang bị bịt vì có app khác đang nghe, kể cả chính lần này */
        void opened(int session, MicOpen how, Set<Integer> muted);

        /** @param now true nếu vừa tắt, false nếu đã tắt từ lúc nào không biết */
        void closed(int session, boolean now);

        void sound(String kind);
    }

    private final Context context;
    private final AudioManager audio;
    private final Listener listener;
    private final Ear ear = new Ear();
    private final Set<Integer> open = new HashSet<>();
    /** Trong số đang mở, những lần có từ trước khi theo dõi nên chưa báo, hoặc phải báo lại. */
    private final Set<Integer> old = new HashSet<>();
    private List<AudioPlaybackConfiguration> playing = new ArrayList<>();
    /** Những trợ lý chưa lần nào thấy bị cấm micro lúc nghỉ. */
    private final Set<String> always = new TreeSet<>(VivoAssistant.PACKAGES);
    private boolean micOn, soundOn;

    private final AudioManager.AudioRecordingCallback mic = new AudioManager.AudioRecordingCallback() {
        @Override
        public void onRecordingConfigChanged(List<AudioRecordingConfiguration> then) {
            // App vừa bị máy cho ngủ thì danh sách gửi kèm có thể đã cũ: hỏi lại xem lúc này ai còn đang mở.
            look(false);
        }
    };

    private final AudioManager.AudioPlaybackCallback speaker = new AudioManager.AudioPlaybackCallback() {
        @Override
        public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> now) {
            for (AudioPlaybackConfiguration p : now) {
                if (playing.contains(p)) continue;
                String kind = kind(p);
                ear.sound(kind, SystemClock.elapsedRealtime());
                listener.sound(kind);
            }
            playing = new ArrayList<>(now);
        }
    };

    MicWatch(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
        audio = context.getSystemService(AudioManager.class);
    }

    /** Loại tiếng/loại nội dung, theo số của AudioAttributes. */
    private static String kind(AudioPlaybackConfiguration p) {
        AudioAttributes a = p.getAudioAttributes();
        return a.getUsage() + "/" + a.getContentType();
    }

    /** Những loại tiếng đang phát, kể cả tiếng có từ trước khi theo dõi. */
    List<String> sounds() {
        List<String> out = new ArrayList<>();
        for (AudioPlaybackConfiguration p : playing) out.add(kind(p));
        return out;
    }

    /** Chỉ theo dõi thứ đang cần. */
    void listen(boolean wantMic, boolean wantSound) {
        if (wantMic != micOn) {
            micOn = wantMic;
            if (wantMic) {
                open.clear();
                old.clear();
                old.addAll(active());
                open.addAll(old);
                audio.registerAudioRecordingCallback(mic, null);
            } else audio.unregisterAudioRecordingCallback(mic);
        }
        if (wantSound != soundOn) {
            soundOn = wantSound;
            if (wantSound) {
                playing = new ArrayList<>(audio.getActivePlaybackConfigurations());
                audio.registerAudioPlaybackCallback(speaker, null);
            } else audio.unregisterAudioPlaybackCallback(speaker);
        }
    }

    /**
     * Xem trợ lý nào đang bị cấm dùng micro. Phải xem nhiều lần, vì nó vừa tắt thì Android còn cho dùng thêm khoảng 5 giây; nhưng chỉ cần
     * một lần thấy bị cấm là đủ biết nó không được dùng thường xuyên.
     */
    void noteIdle() {
        always.retainAll(holders());
    }

    Set<String> always() {
        return always;
    }

    /** Những lần mở micro còn đang mở lúc này. */
    Set<Integer> active() {
        Set<Integer> out = new HashSet<>();
        for (AudioRecordingConfiguration c : audio.getActiveRecordingConfigurations()) out.add(c.getClientAudioSessionId());
        return out;
    }

    /** Lần mở này chưa xét xong: còn đang mở thì look(true) tới báo lại. */
    void again(int session) {
        if (open.contains(session)) old.add(session);
    }

    /**
     * Xem lúc này ai đang mở micro, có gì đổi thì báo.
     *
     * @param woken app vừa được đánh thức: báo luôn cả những lần mở có từ trước khi theo dõi
     */
    void look(boolean woken) {
        if (!micOn) return;
        if (woken) {
            open.removeAll(old);
            old.clear();
        }
        Set<Integer> gone = new HashSet<>(open), muted = new HashSet<>();
        List<AudioRecordingConfiguration> fresh = new ArrayList<>();
        open.clear();
        for (AudioRecordingConfiguration c : audio.getActiveRecordingConfigurations()) {
            int session = c.getClientAudioSessionId();
            open.add(session);
            if (c.isClientSilenced()) muted.add(session);
            if (!gone.remove(session)) fresh.add(c);
        }
        old.retainAll(open);
        // Không ai được nghe (người dùng tắt micro cả máy) thì bị bịt không nói lên điều gì.
        if (muted.size() == open.size()) muted.clear();
        // Cái cũ đã tắt mà cái mới cũng đã mở sẵn thì app cũng vừa ngủ dậy: không biết cái cũ tắt từ bao giờ.
        for (int session : gone) listener.closed(session, !woken && fresh.isEmpty());
        for (AudioRecordingConfiguration c : fresh) {
            AudioFormat f = c.getClientFormat();
            listener.opened(c.getClientAudioSessionId(), ear.opened(c.getClientAudioSource() + "/" + f.getSampleRate() + "/" + f.getChannelCount(),
                    holders(), SystemClock.elapsedRealtime()), muted);
        }
    }

    /**
     * Những app trợ lý đang được dùng micro ngay lúc này. App chạy nền chỉ được dùng micro khi nó đang hiện lên hoặc đang chạy dịch vụ
     * nghe, nên câu trả lời thường đổi từ "không" sang "có" đúng lúc trợ lý thức dậy.
     */
    private List<String> holders() {
        AppOpsManager ops = context.getSystemService(AppOpsManager.class);
        List<String> out = new ArrayList<>();
        for (String pkg : VivoAssistant.PACKAGES) {
            try {
                int uid = context.getPackageManager().getPackageUid(pkg, 0);
                if (ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_RECORD_AUDIO, uid, pkg) == AppOpsManager.MODE_ALLOWED) out.add(pkg);
            } catch (PackageManager.NameNotFoundException | SecurityException e) {
                // Máy không có app này, hoặc không cho hỏi.
            }
        }
        return out;
    }
}
