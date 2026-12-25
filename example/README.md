# Thử bảng chia sẻ trên điện thoại

Ứng dụng mẫu có năm nút để thử lời nhắn, lời nhắn kèm link, một ảnh JPG, ba ảnh JPG/PNG và một biên nhận PDF. Tất cả ảnh và PDF nằm trong `www/assets`. Ứng dụng mẫu dùng `cordova-plugin-file` để sao chép chúng vào cache riêng và lấy file URL cho plugin chia sẻ. Ứng dụng đã có đường dẫn tệp phù hợp có thể gọi Davatar Share trực tiếp. [Cordova File](https://cordova.apache.org/docs/en/latest/reference/cordova-plugin-file/)

## Cài đặt

Trong thư mục gốc của repo, chạy `npm pack` và ghi lại tên gói `.tgz` được in ra. Từ thư mục `example`, cài bản đóng gói bằng các lệnh dưới đây. Thay tên ở dòng cuối nếu `npm pack` in tên khác.

```sh
cordova plugin add cordova-plugin-file
cordova plugin add cordova-plugin-davatar-share@file:../cordova-plugin-davatar-share-1.0.0-rc.2.tgz
```

Với Android, bật USB debugging trên điện thoại đã kết nối rồi chạy các lệnh sau từ `example`.

```sh
cordova platform add android@15.1.0
cordova run android --device
```

Với iPhone hoặc iPad, thực hiện trên macOS có Xcode, kết nối thiết bị và cấu hình nhóm ký ứng dụng trong Xcode nếu hệ thống yêu cầu.

```sh
cordova platform add ios@8.2.0
cordova run ios --device
```

Để thử mức tối thiểu trong một app mẫu mới, thay dòng thêm nền tảng bằng `cordova platform add ios@8.0.0` và dùng bản Xcode tương thích. Với app đã cài Cordova iOS 8.x, có thể giữ lại nền tảng hiện tại.

Trong lần thử tiếp theo, có thể dùng `cordova run android` hoặc `cordova run ios` trên máy ảo để kiểm tra thao tác mở và đóng bảng. Thử gửi tới Zalo, Messenger hoặc email bằng thiết bị có cài ứng dụng nhận và tài khoản thử.

## Đối chiếu kết quả trên thiết bị

Các hàng dưới đây là ca cần chạy. Ghi model, phiên bản hệ điều hành, phiên bản ứng dụng nhận và kết quả thực tế cho từng lần thử.

| Nút | Đối chiếu tại ứng dụng nhận |
| --- | --- |
| Chia sẻ lời nhắn | Văn bản hiển thị đủ dấu tiếng Việt, bắt đầu bằng “Hẹn gặp bạn”. |
| Chia sẻ lời nhắn kèm liên kết | Lời nhắn còn nguyên và URL có phần `?lang=en`. Mở link dẫn tới tài liệu Cordova. |
| Chia sẻ một ảnh JPG | Mở được ảnh hình tròn xanh lục có số 01. |
| Chia sẻ ba ảnh | Có đủ hình tròn 01, hình vuông 02 và hình tam giác 03. |
| Chia sẻ biên nhận PDF | Mở được một trang có mã DV-001 và số tiền 120.000 VND. Kiểm tra tên tệp “Biên nhận DV-001.pdf” ở ứng dụng cho xem tên gốc. |

1. Thử năm nút ở phiên bản Android/iOS mới và ít nhất một máy ở mức sàn của từng nền tảng. Ưu tiên Zalo, Messenger và Gmail. Ghi riêng trường hợp ứng dụng nhận vắng mặt khỏi bảng cho loại nội dung đang thử.
2. Bấm một nút hai lần thật nhanh, đóng bằng Back trên Android hoặc vuốt đóng trên iPhone, rồi bấm lại. Xác nhận chỉ có một bảng tại mỗi thời điểm và có thể mở lại ngay.
3. Trên iPad, thử đứng, ngang và chia đôi màn hình. Bảng bật ra gần nút vừa chạm. Chạm ngoài bảng để đóng.
4. Bật TalkBack hoặc VoiceOver, tìm từng nút theo tên, kích hoạt, đóng bảng và thử nút kế tiếp. Phóng to chữ để kiểm tra nhãn dài vẫn đọc được.
5. Với một ứng dụng nhận cho phép lưu nháp, đính kèm ảnh và PDF trong các lần thử riêng. Quay về ứng dụng mẫu rồi mở lại bản nháp để kiểm tra nội dung tệp.
6. Trên iOS 13, thử chia sẻ PDF với `name: 'Biên nhận'` và `mimeType: 'application/pdf'`. Kiểm tra app nhận hiển thị `Biên nhận.pdf` và mở được tài liệu.
