# Gửi email từ MyHug trên localhost

MyHug gửi email qua SMTP của nhà cung cấp. Web vẫn chạy tại `localhost`; email được gửi thật đến hộp thư ngoài khi SMTP đã cấu hình. Chưa có cấu hình thì thông báo trong web vẫn hoạt động như cũ.

## Gmail

1. Dùng một tài khoản Gmail dành riêng cho việc gửi email demo.
2. Bật Xác minh 2 bước, sau đó tạo **App Password** cho ứng dụng. Không dùng mật khẩu đăng nhập Gmail thông thường.
3. Trong Eclipse mở **Run Configurations → Spring Boot App → Environment** và thêm:

   | Tên biến | Giá trị |
   | --- | --- |
   | `MAIL_ENABLED` | `true` |
   | `MAIL_HOST` | `smtp.gmail.com` |
   | `MAIL_PORT` | `587` |
   | `MAIL_USERNAME` | Email Gmail gửi đi |
   | `MAIL_PASSWORD` | App Password của Gmail |
   | `MAIL_FROM` | Cùng địa chỉ Gmail gửi đi |
   | `MYHUG_BASE_URL` | `http://localhost:8080` |

   Với cổng khác, đổi `MYHUG_BASE_URL` cho khớp cổng ứng dụng.

4. Đăng nhập bằng sinh viên có địa chỉ email thật trong hồ sơ, rồi tạo yêu cầu hỗ trợ, cập nhật hồ sơ hoặc đặt lịch tư vấn để nhận thông báo kiểm tra.

Gmail dùng `smtp.gmail.com:587` với STARTTLS. Google yêu cầu App Password khi dùng phương thức này; tài khoản có chính sách tổ chức có thể chặn App Password. [Tài liệu SMTP Gmail](https://developers.google.com/workspace/gmail/imap/imap-smtp) · [Tạo App Password](https://support.google.com/mail/answer/185833).

App Password phù hợp cho lần chạy thử trên máy cá nhân. Trước khi đưa hệ thống lên môi trường thật, nên dùng OAuth hoặc nhà cung cấp email giao dịch và xác minh địa chỉ người nhận.

## An toàn và hành vi

- Email chỉ gửi cho sinh viên; địa chỉ demo như `@myhug.demo`, `@example.com`, `.test` sẽ bị bỏ qua.
- Email chỉ gửi sau khi thay đổi dữ liệu đã commit; lỗi SMTP không làm hỏng thao tác trong web.
- Nội dung email là thông báo ngắn và đường dẫn quay lại MyHug. Trao đổi chat không bị gửi email từng tin.
- Giữ `MAIL_PASSWORD` trong Run Configuration hoặc biến môi trường máy cá nhân. Không ghi vào mã nguồn, file cấu hình được commit hay gửi trong chat.
- Link localhost chỉ mở được trên máy đang chạy ứng dụng.
