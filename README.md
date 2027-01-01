# Trovi

Gọi Gemini trên điện thoại vivo bản nội địa Trung Quốc, không cần Tasker. [English below](#english)

- **Bấm icon:** Gemini mở ra, micro bật sẵn, không hiện bàn phím.
- **Nói câu gọi trợ lý của vivo** ("Hi, Jovi", hoặc câu máy đang dùng): trợ lý vừa hiện lên thì Gemini mở đè lên và nghe luôn.

App không tự nghe gì. Việc nghe câu gọi vẫn do trợ lý có sẵn trong máy làm, app chỉ nhận ra lúc trợ lý đó thức dậy. App không có quyền mạng và không có quyền micro.

<p>
<img src="docs/con-thieu-quyen.jpg" width="265" alt="Màn hình Gọi bằng giọng nói lúc mới cài: Bước 1 trên 4, cho app đọc thông báo">
<img src="docs/dang-hoat-dong.jpg" width="265" alt="Cùng màn hình đó khi đã đủ quyền: Đang hoạt động, cụm từ đánh thức Hi, Jovi">
<img src="docs/man-hinh-khoa.jpg" width="265" alt="Thẻ Màn hình khóa và thẻ Tối ưu vivo">
</p>

Hình chụp trên máy ảo Android.

## Tải

**[Mở trang Releases](https://github.com/mrshin0212/trovi/releases/latest)**, bấm tệp `.apk` ở mục Assets, tải xong thì mở ra cài. Tệp nặng khoảng 120 KB, cần Android 12 trở lên. Máy hỏi thì cho phép cài app từ nguồn này.

Mới dùng thật trên đúng một máy: vivo X200 Pro bản nội địa, OriginOS 6, Android 16. Lên Android 17 thì cần bản 1.9 trở đi. Phần đó đã thử trên máy ảo, chưa dùng lâu trên máy thật. Máy khác có thể khác tên mục, khác trợ lý, hoặc không chạy.

## Cài đặt

Cần có trước:

- App Google và app Gemini, đã đăng nhập. App Google được dùng micro.
- Trợ lý mặc định của máy là Google: nhấn giữ icon Trovi > **Kiểm tra** > **Chọn trợ lý mặc định**. Đổi sang Google rồi thì câu gọi của vivo vẫn dùng được.

Chỉ cần bấm icon thì tới đây là xong.

Muốn gọi bằng giọng nói thì trợ lý của vivo phải đang bật đánh thức bằng giọng nói. [Trang hỗ trợ của vivo](https://www.vivo.com.cn/service/questions/all?categoryId=192&questionId=1877) ghi đường vào là 设置 > 蓝心智能 > 蓝心小V > 语音唤醒. Sau đó nhấn giữ icon Trovi, chọn **Gọi bằng giọng nói**, rồi làm theo ô đầu màn hình:

1. **Đọc thông báo.** Nhờ quyền này Android ưu tiên giữ app chạy. Máy báo cài đặt bị hạn chế thì vào Thông tin app, bấm ⋮ ở góc trên, cho phép cài đặt bị hạn chế, rồi làm lại.
2. **Hiện trên ứng dụng khác.** Máy vivo còn một mục riêng, cũng phải bật: Thông tin app > Quyền > **后台弹出界面** (Background pop-ups).
3. **Chạy nền.** Thiếu mục này thì ra màn hình chính gọi lúc được lúc không.
4. **Nói thử**, vẫn để màn hình đó mở. Có máy nói một lần là Gemini lên luôn. Có máy phải nói hai lần, để app nhớ cách trợ lý mở micro mà phân biệt nó với app khác.

### Gọi lúc máy đang khoá

Bật thêm ba chỗ:

1. Trovi: Thông tin app > Quyền > **锁屏显示** (Display on lock screen).
2. App Google: cũng đúng mục đó.
3. App Gemini: ảnh hồ sơ > Cài đặt > Gemini trên màn hình khoá > bật Sử dụng Gemini mà không cần mở khoá ([hướng dẫn của Google](https://support.google.com/gemini/answer/14576209?hl=vi)).

Bật rồi thì ai cầm máy đang khoá cũng hỏi được Gemini, tới mức Google cho phép.

## Khi Gemini không lên

- **Hiện chữ "Trợ lý Google chưa chạy"**, hay gặp sau khi khởi động lại máy: chạm vào chữ đó, bấm Chọn trợ lý mặc định, chọn "Không có", rồi chọn lại Google.
- **Gemini hiện ra mà micro tắt:** xem app Google đã được dùng micro chưa. Được rồi thì vào Kiểm tra, bấm Đổi cách gọi, rồi Gọi thử.
- **Ra màn hình chính là lúc được lúc không:** máy đang cho app ngủ. Bật Chạy nền trước. Vẫn vậy thì thử lần lượt trong thẻ Tối ưu vivo: Pin: chạy nền không hạn chế (允许后台高耗电), Giữ app luôn thức, Tự khởi động (自启动).
- **Gemini nghe nhầm tiếng chào của trợ lý vivo:** tăng mục Đợi trợ lý chào trong thẻ Cài đặt khác.

Vẫn không được thì [mở một issue](https://github.com/mrshin0212/trovi/issues), kèm đoạn lấy từ nút **Sao chép chẩn đoán**. Issue ai cũng đọc được, nên xem lại đoạn đó trước khi dán. Trong đó có đời máy, bản Android, giờ khởi động máy, dịch vụ nhận giọng nói đang chọn, bản của app Google, Gemini và trợ lý vivo, các quyền đã bật, giờ của những lần gọi và những lần có app mở micro gần đây, có thể có tên vài app hệ thống.

## App biết gì về máy

- **Mạng:** không có quyền, nên không gửi được gì ra ngoài.
- **Micro:** không có quyền, nên không nghe được gì. Android chỉ cho biết có app vừa mở micro, mở kiểu gì, và trợ lý của vivo có đang dùng micro không.
- **Loa:** Android chỉ cho biết có app đang phát loại tiếng gì (nhạc, chuông, tiếng của trợ lý). App không nghe được tiếng đó.
- **Thông báo:** Android giao mọi thông báo cho app nào có quyền này. App chỉ xem tên app gửi để tìm trợ lý của vivo, và tên kênh nếu đúng là trợ lý đó. App không đọc nội dung.
- **Nhật ký:** chỉ nằm trong máy, gỡ app là mất.

## Nó chạy thế nào

| Việc | Cách làm | Xem ở |
|---|---|---|
| Mở Gemini ở chế độ nghe | Gọi trợ lý mặc định bằng `showAssist()`, kèm `invocation_type` là 2 | `AskActivity`, `core/CallType`, `core/Flow` |
| Nhận ra trợ lý của vivo | `AudioRecordingCallback` báo có app mở micro và mở kiểu gì, app so với kiểu đã nhớ lúc nói thử | `MicWatch`, `core/Summons` |
| Nhận ra trợ lý khi máy không báo nó mở micro | Khung của trợ lý hiện lên mà chờ một chút không thấy micro thì xét theo khung, và theo tiếng nó chào (`AudioPlaybackCallback`) | `Watch`, `core/Frame` |
| Tự thức dậy | `JobScheduler` canh cài đặt `current_window_type`, vivo đổi nó mỗi khi khung trợ lý hiện hay tắt | `WakeJob`, `core/Frame` |
| Gọi lúc khoá máy | Cửa sổ của app hiện trên màn hình khoá, nằm lại dưới Gemini tới khi Gemini tắt | `AskActivity`, `core/Flow` |

App không chạy vòng lặp nào ở nền.

## Tự dựng

Cần JDK 17, Python 3, và Android SDK có `build-tools;34.0.0` với `platforms;android-34`. Không cần Gradle.

```bash
export ANDROID_HOME=/duong/dan/toi/Android/Sdk
bash build.sh
```

Tệp cài nằm ở `out/`. Script chạy `test/CoreTest.java` trước, có bài hỏng thì dừng. Lần đầu nó tự tạo một khoá ký trong `keys/`. Khoá đó khác khoá của bản tải ở đây, nên máy đã cài bản tải thì phải gỡ ra trước.

Mới dựng trên Windows, bằng Git Bash.

## Chỗ chưa chắc

- Lên Android 17, có máy vivo không còn báo lúc trợ lý mở micro. Từ bản 1.9, gặp máy như vậy thì app nhận ra trợ lý qua khung của nó. Phần này đã thử trên máy ảo, chưa dùng lâu trên máy thật.
- Gọi lúc khoá máy từng lúc được lúc không: một bản trước đây ghi 4 lần được, 5 lần hỏng. Chỗ đó đã sửa, nhưng dùng chưa đủ lâu để nói là hết hẳn.
- Thử trên máy ảo đang tải nặng, có một lần Gemini hiện lên lúc khoá máy rồi tắt ngay. Chưa rõ vì sao.
- Google đổi app thì phần mở Gemini có thể hỏng.
- Giao diện chỉ có tiếng Việt.

Code do [Claude Code](https://claude.com/claude-code) viết. App không liên quan tới Google hay vivo.

Giấy phép: [MIT](LICENSE).

## English

Trovi opens Gemini on China-ROM vivo phones, already listening, without Tasker:

- tap the icon, or
- say the wake phrase of the built-in vivo assistant ("Hi, Jovi", or whatever your phone uses). Gemini opens on top of it.

The app never listens by itself. It has no internet permission and no microphone permission. It uses `AudioRecordingCallback` to notice that the vivo assistant has just opened the microphone. On phones that do not report this, it goes by the assistant's window appearing instead.

You need Android 12 or later, the Google and Gemini apps, and Google as the default assistant. Get the APK from [Releases](https://github.com/mrshin0212/trovi/releases/latest), long-press its icon, choose "Gọi bằng giọng nói" and follow the steps at the top of the screen:

1. Allow notification access.
2. Allow display over other apps. On OriginOS also turn on 后台弹出界面 in the app's permissions.
3. Allow it to run in the background.
4. Say the wake phrase while that screen stays open. Some phones need it twice.

To call it from the lock screen, turn on 锁屏显示 for both this app and the Google app, and let Gemini answer on the lock screen in Gemini's own settings.

It has been used on one real phone so far, a vivo X200 Pro with OriginOS 6 and Android 16. Android 17 needs version 1.9 or later. That part has been tested on emulators, but not yet used for long on a real phone. The interface is in Vietnamese only.

Written by Claude Code. Not affiliated with Google or vivo. MIT license.
