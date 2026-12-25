# Davatar Share cho Cordova

Mở bảng chia sẻ của Android, iPhone và iPad từ một nút trong ứng dụng Cordova. Người dùng chọn nơi gửi văn bản, đường dẫn, ảnh hoặc tài liệu. Plugin dùng Android Sharesheet và UIKit, có thể dùng độc lập với Cordova File.

## Cài đặt

Trong thư mục plugin chạy `npm pack`. Ví dụ dưới đây giả sử bạn đặt gói vừa tạo vào thư mục gốc của ứng dụng Cordova và chạy lệnh tại đó.

```sh
cordova plugin add cordova-plugin-davatar-share@file:./cordova-plugin-davatar-share-1.0.0-rc.2.tgz
```

Khi phát triển, có thể cài trực tiếp bằng `cordova plugin add /path/to/cordova-plugin-davatar-share`. Từ bản `1.0.0-rc.2`, plugin yêu cầu `cordova-ios >=8.0.0` hoặc `cordova-android >=15.0.0`. App đang dùng Cordova iOS 8.0.x hoặc 8.1.x có thể giữ nguyên phiên bản nền tảng khi cài plugin. Cordova iOS 8.0 hỗ trợ deployment target từ iOS 13 với bộ Xcode tương thích. Với Xcode 27, Cordova iOS 8.2.0 hỗ trợ mức sàn iOS 15. Android dùng min SDK tham chiếu 24. [Cordova iOS 8.0](https://cordova.apache.org/announcements/2025/11/23/cordova-ios-8.0.0.html) · [Cordova iOS 8.2](https://cordova.apache.org/announcements/2026/11/09/cordova-ios-8.2.0.html) · [Cordova Android](https://cordova.apache.org/docs/en/latest/guide/platforms/android/)

## Chia sẻ từ một nút

```html
<button id="share" type="button">Chia sẻ</button>
<p id="share-status" role="status"></p>
```

```js
document.addEventListener('deviceready', function () {
    var button = document.getElementById('share');
    var status = document.getElementById('share-status');
    button.addEventListener('click', function () {
        status.textContent = '';
        cordova.plugins.davatarShare.share({
            text: 'Mình gửi bạn bài viết này.',
            url: 'https://example.com/bai-viet',
            anchor: button
        }).catch(function (err) {
            if (err.code !== 'BUSY') status.textContent = 'Chưa mở được bảng chia sẻ. Vui lòng thử lại.';
        });
    });
});
```

Hàm `share(options)` cần ít nhất một trong ba trường `text`, `url`, `files`. Promise trả về `{ status: 'opened' }` khi Android tiếp nhận lệnh mở hoặc iOS đã hiển thị bảng. Kết quả gửi đến người nhận do ứng dụng đích xử lý. Người dùng có thể đóng bảng và chia sẻ lại khi quay về app.

| Trường | Nội dung |
| --- | --- |
| `text` | Văn bản thuần. Khi có cả lời nhắn và link, Android ghép hai phần bằng xuống dòng. iOS truyền văn bản và đối tượng URL cho ứng dụng nhận. |
| `url` | Đường dẫn HTTP(S) được chia sẻ dưới dạng liên kết. |
| `files` | Mảng `{ uri, name?, mimeType? }`. Dùng một phần tử để gửi một PDF hoặc ảnh, dùng nhiều phần tử để gửi nhiều ảnh. |
| `anchor` | Phần tử HTML vừa được chạm. Trên iPad, popover neo vào phần tử này, hoặc vào giữa vùng hiển thị khi vị trí neo không khả dụng. |

Ví dụ sau dùng `FileEntry.nativeURL` của hai tệp mà app đã lưu. Có thể truyền một URI cục bộ tương đương từ nguồn khác. MIME gợi ý nên khớp với nội dung và phần mở rộng của tên tệp.

```js
await cordova.plugins.davatarShare.share({
    files: [
        { uri: frontEntry.nativeURL, name: 'Mặt trước.jpg', mimeType: 'image/jpeg' },
        { uri: backEntry.nativeURL, name: 'Mặt sau.png', mimeType: 'image/png' }
    ],
    anchor: shareButton
});
```

**Nguồn tệp.** Trên Android dùng `file:///` trong thư mục files hoặc cache của ứng dụng (bao gồm thư mục riêng trên bộ nhớ ngoài), hoặc `content://` mà ứng dụng đang có quyền đọc. Trên iOS dùng `file:///` trong Documents, tmp, Library/Caches, Library/Application Support, Library/NoCloud hoặc Library/Cloud của ứng dụng. Với tệp đang ở trên mạng, truyền URL để chia sẻ liên kết, hoặc tải về cache của app trước để gửi bản đính kèm. Với ảnh nhị phân, dùng URI của tệp để tránh truyền dữ liệu lớn qua JavaScript.

**Quyền đọc và vòng đời.** Plugin chuẩn bị bản sao tạm theo từng yêu cầu trước khi mở bảng. Android cấp quyền đọc tạm thời cho URI do FileProvider của ứng dụng cung cấp. Bản sao cũ được dọn theo tuổi 24 giờ ở lần dọn tiếp theo, để ứng dụng nhận còn thời gian đọc dữ liệu. [AndroidX FileProvider](https://developer.android.com/reference/androidx/core/content/FileProvider)

**Chọn kênh.** Hệ điều hành liệt kê ứng dụng phù hợp với loại nội dung và số lượng tệp. Ví dụ gồm ứng dụng nhắn tin, email, AirDrop hoặc Quick Share. Một ứng dụng nhận có thể bỏ qua lời nhắn đính kèm hoặc chỉ nhận một ảnh. Yêu cầu gửi vào tài khoản, nhóm hoặc Story cụ thể cần xử lý riêng ở ứng dụng đích. [Android Sharesheet](https://developer.android.com/develop/ui/compose/sharing/send) · [Apple UIKit](https://developer.apple.com/documentation/uikit/uiactivityviewcontroller/)

## Xử lý lỗi

| `error.code` | Cách xử lý trong app |
| --- | --- |
| `INVALID_ARGUMENT` | Kiểm tra nội dung, URL, tên tệp và MIME đầu vào. |
| `FILE_UNREADABLE` | Cho người dùng chọn lại tệp. `error.index` là vị trí bắt đầu từ 0 trong mảng `files`. Nếu một tệp lỗi, cả yêu cầu bị từ chối. |
| `BUSY` | Một yêu cầu đang chuẩn bị hoặc bảng chia sẻ còn mở. Có thể bỏ qua lần chạm lặp. |
| `UNAVAILABLE` | Kiểm tra app đang ở foreground, plugin đã cài và đã nhận `deviceready`, sau đó thử lại. |

Với ứng dụng TypeScript đã dùng `@types/cordova`, thêm `cordova-plugin-davatar-share` vào `compilerOptions.types` cùng `cordova`, hoặc tham chiếu bằng `/// <reference types="cordova-plugin-davatar-share" />`. Các kiểu nằm trong `types/index.d.ts`.

## Chạy thử

Trong bản checkout, chạy `npm test` để kiểm tra API JavaScript. Xem [ứng dụng mẫu và hướng dẫn thử trên thiết bị](example/README.md) để chạy năm tình huống với ảnh và PDF có sẵn.

### Kết quả kiểm tra bản RC

| Môi trường | Đã xác minh |
| --- | --- |
| Node.js 22, TypeScript 5.9 | Cả năm bài kiểm tra JavaScript đạt. Một ứng dụng TypeScript biên dịch được với `--strict`, kiểu Cordova và khai báo kiểu của gói. |
| Cordova Android 15.1.0, JDK 17, SDK 36 | Cài plugin từ gói `.tgz`, gỡ, cài lại và build APK debug. |
| Android 7 (API 24), Android 16 (API 36), Android 17 (API 37) trên máy ảo và Samsung SM-A165F chạy Android 16 | Cả bốn môi trường đạt tám ca. Ứng dụng nhận độc lập đọc đúng lời nhắn, URL, tên tệp tiếng Việt, MIME, số lượng và SHA-256 của ảnh/PDF. Đạt cả ba ca bấm trùng rồi đóng/mở lại, tệp lỗi ở vị trí thứ hai và chia sẻ lại URI `content://`. |
| Android 11 (API 30) và Android 13 (API 33) trên máy ảo | Cả hai đạt năm ca chọn lọc gồm PDF tên Unicode, ba ảnh khác nhau, tệp thứ hai bị thiếu, bấm trùng rồi đóng/mở lại và chia sẻ lại `content://`. Nội dung tệp tại ứng dụng nhận khớp với tệp gốc. |
| Cordova iOS 8.0.0, 8.0.1, 8.1.0, 8.1.1 và 8.2.0 trên Windows | Đã cài gói RC.2 vào dự án sạch và chạy thành công `cordova prepare ios` ở cả năm phiên bản. Đã kiểm tra file Swift trong Xcode Compile Sources, dịch vụ native trong config.xml và API JavaScript được Cordova đăng ký. |

Trên Samsung thử nghiệm, Android báo Zalo và Gmail đăng ký nhận văn bản, PDF và nhiều ảnh. Việc nhận nội dung đầu cuối đã được đo bằng một ứng dụng kiểm thử riêng. Cần thử với tài khoản kiểm thử để xác nhận hành vi trong từng dịch vụ.

Trước khi phát hành iOS, cần build trên macOS với Xcode và thử trên iPhone/iPad, gồm điểm neo khi xoay hoặc chia đôi màn hình, đóng và mở lại bảng, VoiceOver và mở tệp từ app nhận. Kiểm tra TalkBack trên Android cũng còn trong danh sách nghiệm thu. [Các mốc nghiệm thu](PLAN.md)
