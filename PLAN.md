# Kế hoạch triển khai cordova-plugin-davatar-share

Ngày lập kế hoạch: 03/12/2026.

Người dùng chạm **Chia sẻ** trên một bài viết, ảnh hoặc tài liệu và chọn nơi gửi trong bảng chia sẻ quen thuộc của điện thoại. Ứng dụng Cordova dùng cùng một hàm trên Android, iPhone và iPad. Hệ điều hành chọn các đích phù hợp với kiểu nội dung và những ứng dụng đã cài. [Android Sharesheet](https://developer.android.com/develop/ui/compose/sharing/send) · [Apple UIKit](https://developer.apple.com/documentation/uikit/uiactivityviewcontroller/)

Bản checkout hiện chỉ có thư mục `.git` và chưa có commit. Kế hoạch lấy việc viết mới làm cơ sở. Nếu ứng dụng đang dùng một plugin cũ, việc đầu tiên là đối chiếu tên plugin, cách gọi JavaScript, cách xử lý callback và vài URI tệp thực tế trong ứng dụng đó. Các ví dụ này sẽ quyết định có cần một hàm tương thích để nâng cấp ứng dụng hay không.

## Phạm vi bản 1.0

| Tình huống | Trải nghiệm cần đạt |
| --- | --- |
| Chia sẻ bài viết | Một lần chạm mở bảng hệ thống. Ứng dụng nhận hỗ trợ văn bản đọc được lời nhắn tiếng Việt và đường dẫn có thể mở. |
| Chia sẻ ảnh hoặc PDF | Tệp đính kèm có tên và kiểu phù hợp. Người nhận mở được tệp, kể cả khi ứng dụng tạo tệp trong bộ nhớ riêng. |
| Chia sẻ nhiều ảnh | Chọn một ứng dụng hỗ trợ nhận nhiều ảnh và nhận đủ số ảnh trong cùng một lần chia sẻ. |
| Đóng bảng hoặc bấm liên tiếp | Đóng bảng đưa người dùng về đúng màn hình. Hai lần chạm nhanh chỉ mở một bảng. Người dùng có thể chia sẻ lại ngay sau khi quay về. |

Dùng nút có biểu tượng và nhãn “Chia sẻ” trong app mẫu. Trên iPad, bảng bật ra từ nút vừa chạm. Bản xem trước, ngôn ngữ của bảng và thứ tự ứng dụng do hệ điều hành quản lý. Khi một tệp báo lỗi, app hiển thị nguyên nhân ngay tại màn hình đang dùng. Chia sẻ thẳng vào một ứng dụng cụ thể, tải URL về thành tệp và nhận nội dung từ app khác là các tính năng có thể đánh giá sau 1.0.

## Hệ điều hành và công cụ build

| Nền tảng | Cấu hình tham chiếu | Phạm vi xác nhận trước phát hành |
| --- | --- | --- |
| Android | `cordova-android@15.1.0`, mặc định min SDK 24 và target SDK 36. Plugin dùng cấu hình SDK của app. | Mục tiêu từ Android 7. Chạy bộ ca chính trên Android 16 và 17 (API 36, 37), thử sàn API 24 và các mốc 30, 33 cho chia sẻ tệp. Việc chạy app trên API 37 được kiểm tra độc lập với việc app chọn target SDK 37. [Cấu hình Cordova](https://raw.githubusercontent.com/apache/cordova-android/rel/15.1.0/framework/cdv-gradle-config-defaults.json) · [Android 17](https://developer.android.com/about/versions/17) |
| iOS và iPadOS | `cordova-ios@8.2.0`, build trên macOS với Xcode 27, deployment target 15. | Ưu tiên iPhone và iPad chạy 27.x ổn định. Kiểm tra thêm 15, 18 và 26. Với mốc 15, chuẩn bị thiết bị chạy bản build đã ký hoặc Xcode tương thích vì simulator của Xcode 27 bắt đầu từ iOS 17. [Cordova iOS 8.2.0](https://cordova.apache.org/announcements/2026/11/09/cordova-ios-8.2.0.html) · [Bảng hỗ trợ Xcode](https://developer.apple.com/xcode/system-requirements/) |

## API đề xuất cho ứng dụng

Sau sự kiện Cordova `deviceready`, màn hình có thể gọi hàm này từ nút Chia sẻ.

```js
await cordova.plugins.davatarShare.share({
  text: 'Mình gửi bạn bài viết này.',
  url: 'https://example.com/bai-viet'
})
```

- Cần ít nhất một trong ba trường `text`, `url`, `files`. Trường `url` là liên kết HTTP(S) để người nhận mở. Mỗi phần tử trong `files` có `uri` và có thể thêm `name`, `mimeType`. Bản đầu nhận file URL trong vùng tệp của app và URI `content://` mà app có quyền đọc trên Android.
- Tham số tùy chọn `anchor` nhận phần tử HTML của nút. Lớp JavaScript gửi tọa độ sang iOS. Nếu gọi từ menu hoặc nút đã biến mất, iPad dùng một điểm neo hợp lệ trong cửa sổ hiện tại.
- Promise trả `{ status: 'opened' }` khi Android chấp nhận lệnh mở hoặc khi iOS đã trình bày bảng. Cách gọi này phục vụ thao tác **mở bảng**. App để người dùng tự hoàn tất ở ứng dụng đích và bỏ qua thông báo “đã gửi”. Việc người dùng đóng bảng là thao tác bình thường.
- Dữ liệu rỗng, tệp không đọc được, yêu cầu trùng lúc đang mở và lỗi trình bày có mã riêng để ứng dụng xử lý. Kiểm tra toàn bộ danh sách tệp trước khi mở. Một tệp lỗi trong nhóm phải được chỉ rõ để người dùng có thể chọn lại.

## Triển khai native

**Android.** Viết adapter Java dùng `ACTION_SEND` cho văn bản, link hoặc một tệp, `ACTION_SEND_MULTIPLE` cho nhiều tệp, rồi mở bằng `Intent.createChooser()`. Khi có cả lời nhắn và URL, ghép chúng bằng xuống dòng vào `EXTRA_TEXT`. Với tệp, đặt MIME phù hợp, cung cấp URI qua `EXTRA_STREAM` và `ClipData`, cấp quyền đọc tạm thời. Tệp riêng của ứng dụng được chia sẻ qua `FileProvider` giới hạn ở thư mục cache riêng cho plugin. Dọn các bản sao cũ theo tuổi để ứng dụng đích còn thời gian đọc sau khi bảng đóng. Luồng chia sẻ này chỉ dùng quyền đọc của app đối với các tệp đầu vào. [Android Sharesheet](https://developer.android.com/develop/ui/compose/sharing/send) · [AndroidX FileProvider](https://developer.android.com/reference/androidx/core/content/FileProvider)

**iOS và iPadOS.** Viết adapter Swift tạo `UIActivityViewController` với văn bản, đối tượng URL và file URL đúng kiểu. Trình bày trên main thread từ màn hình Cordova của cửa sổ đang hoạt động. Trên iPad, chuyển tọa độ nút từ WebView sang `sourceView` và đặt `sourceRect` trong vùng nhìn thấy. Xử lý đóng bảng để giải phóng trạng thái cho lần chia sẻ tiếp theo. [Apple UIKit](https://developer.apple.com/documentation/uikit/uiactivityviewcontroller/)

## Lộ trình

Ước lượng cho một lập trình viên đã có môi trường Cordova, máy Mac và thiết bị kiểm thử.

| Mốc | Thời gian | Kết quả để kiểm tra |
| --- | --- | --- |
| 1. Chốt API và nhu cầu tương thích | 0,5 ngày | Có mẫu lời gọi chia sẻ link, PDF và nhiều ảnh. Đối chiếu với ứng dụng đang tích hợp nếu có. |
| 2. Làm lát cắt đầu tiên trên cả hai nền tảng | 1 ngày | App Cordova mẫu cài được plugin, gọi cùng hàm JavaScript để mở bảng và chia sẻ một đường dẫn, kể cả trên iPad. |
| 3. Hoàn thiện tệp và vòng đời | 2–3 ngày | Chia sẻ được PDF và nhiều ảnh, app đích đọc được tệp, xử lý tệp lỗi, bấm lặp, quay lại và dọn cache. |
| 4. Nghiệm thu và đóng gói | 2–3 ngày | Build Android/iOS từ gói đóng bằng `npm pack` trong app sạch. Có bảng phiên bản đã thử, README, kiểu TypeScript và ví dụ tích hợp. |

Tổng dự kiến **5,5–7,5 ngày công**. Nếu cần giữ API cũ, ước lượng phần tương thích sau khi chạy thử các lệnh gọi hiện có.

## Tiêu chí nghiệm thu

- **Đúng nội dung.** Kiểm tra lời nhắn tiếng Việt, link có query, PDF có tên Unicode và ba ảnh. Ở app nhận phù hợp, mở link hoặc đối chiếu tên, số lượng và nội dung thực của tệp. Thử với ít nhất một ứng dụng nhắn tin và một ứng dụng email hoặc lưu tệp.
- **Đúng thao tác.** Kiểm tra quay lại bằng Back trên Android, vuốt đóng trên iPhone, bấm ngoài popover trên iPad, bấm hai lần nhanh và chia sẻ lại. Trên iPad thử cả xoay ngang và chia đôi màn hình. Trên thiết bị thật dùng TalkBack hoặc VoiceOver để tìm nút và mở bảng.
- **Đúng khi có lỗi.** Payload rỗng, tệp đã xóa, Android URI hết quyền và app đang ở nền đều có kết quả xác định. Mỗi lần gọi chỉ hoàn tất Promise một lần. Thử đọc tệp từ app đích sau khi quay về app nguồn.
- **Cài được như người dùng cuối.** Kiểm tra cài gói vào app sạch, build trên hai nền tảng và cài lại. Ghi rõ phiên bản thiết bị, hệ điều hành và bộ công cụ đã thử trong README trước khi công bố mức hỗ trợ.
