# Quy ước dự án StockRoom Supply (Agent Conventions)

Tài liệu này định nghĩa các quy ước kỹ thuật bắt buộc, cụ thể và kiểm chứng được cho toàn bộ quá trình sửa lỗi và phát triển ứng dụng `stockroom-supply` (Backend Spring Boot 3 + MySQL 8, Frontend React + Vite).

---

## 1. Quy ước đặt tên & Cấu trúc mã nguồn
- **Ngôn ngữ định danh:** Mọi tên tệp, lớp (`class`/`enum`), biến, phương thức, bảng CSDL, cột CSDL và đường dẫn API mới phải đặt bằng **tiếng Anh có nghĩa**, tuân theo quy ước hiện có:
  - Java class / enum: `UpperCamelCase` (VD: `QuantityIncreaseLog`, `IncreaseQuantityRequest`, `IssueSupplyRequest`).
  - Java field / method / JSON property: `lowerCamelCase` (VD: `newQuantity`, `deliveryType`, `handlingFee`, `totalAmount`).
  - MySQL table / column: `snake_case` (VD: `quantity_increase_logs`, `request_id`, `old_quantity`, `added_quantity`).
- **Tách tầng rõ ràng ở Backend:**
  - `controller/`: chỉ định tuyến HTTP, đọc tham số và trả phản hồi JSON; không viết logic nghiệp vụ.
  - `service/`: chứa toàn bộ kiểm tra quy tắc nghiệp vụ, công thức tính phí và giao dịch `@Transactional`.
  - `repository/`: giao tiếp CSDL qua Spring Data JPA.
  - `model/` & `dto/`: tách rõ Entity CSDL và DTO đầu vào/đầu ra.

## 2. Quy ước nghiệp vụ & Dữ liệu bất biến
- **Ngày hiện tại hệ thống:** Luôn đọc từ `IssueRequestService.getToday()` (cấu hình `STOCKROOM_TODAY=2026-12-18` trong `.env`). **Cấm** gọi `LocalDate.now()` hoặc viết cứng ngày trong logic nghiệp vụ.
- **Tiền tệ:** Số nguyên VND (`int` lưu trữ, dùng `long` cho các phép nhân/chia trung gian trước khi ép kiểu nhằm tránh tràn số nguyên với dữ liệu giá trị lớn).
- **Không viết cứng dữ liệu mẫu:** Không hardcode ID vật tư, ID yêu cầu, tên phòng ban, đơn giá hay ngày từ `init.sql`. Mã nguồn phải hoạt động chính xác trên bất kỳ bộ dữ liệu `init.sql` nào cùng cấu trúc bảng.
- **Khả năng tái tạo CSDL sạch:** Không phụ thuộc vào việc sửa `database/init.sql` để tạo bảng mới. Mọi bảng mới (như `quantity_increase_logs`) phải được khai báo bằng JPA `@Entity` để Hibernate (`spring.jpa.hibernate.ddl-auto=update`) tự tạo ngay khi Backend khởi động trên một CSDL vừa reset bằng `init.sql` gốc.

## 3. Quy ước phản hồi API & Xử lý lỗi
- **Định dạng lỗi duy nhất:** Mọi lỗi nghiệp vụ hoặc dữ liệu đầu vào phải ném `ApiException` để `GlobalExceptionHandler` trả JSON dạng `{ "error": "..." }`:
  - `400 Bad Request`: thiếu trường bắt buộc, sai định dạng ngày/tháng (`YYYY-MM-DD`, `YYYY-MM`), sai kiểu số nguyên (cấu hình `spring.jackson.deserialization.accept-float-as-int=false`), sai quy cách `packSize`, tăng vượt 60 đơn vị/lần, `deliveryType` không hợp lệ.
  - `404 Not Found`: không tìm thấy vật tư hoặc yêu cầu xuất kho theo `id`. Tuyệt đối không dùng `Optional.get()` trần gây lỗi `500`.
  - `409 Conflict`: vi phạm trạng thái yêu cầu, `neededDate < TODAY` (khi duyệt hoặc tăng số lượng), vượt số lần tăng tối đa (`modifyCount >= 3`), hoặc vượt tồn kho hiện tại.
- **Toàn vẹn giao dịch:** Mọi thao tác cập nhật nhiều bảng (`increaseQuantity`: cập nhật `issue_requests` + thêm `quantity_increase_logs`; `issueRequest`: cập nhật `issue_requests` + trừ tồn kho `materials`) bắt buộc gắn `@Transactional`.

## 4. Quy ước phạm vi sửa đổi, Kiểm chứng & Git
- **Tệp cấm chỉnh sửa / cấm commit:**
  - **Không sửa** `sample-agent.diff` và không thay đổi `STOCKROOM_TODAY=2026-12-18`.
  - **Không commit** `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`.
- **Không phá vỡ tính năng cũ:** Sau mỗi bước phải kiểm chứng các chức năng sẵn có (`GET /api/materials`, `GET /api/requests?status=`, `POST /api/requests` hợp lệ và chặn vượt tồn kho) vẫn hoạt động đúng.
- **Tiêu chí kiểm chứng bắt buộc cho mỗi bước:**
  - Backend biên dịch & chạy test JUnit pass (`.\gradlew.bat test`).
  - Gọi API thực tế bằng `curl.exe` cho cả ca thành công lẫn ca lỗi trên MySQL thật.
  - Frontend build không lỗi (`npm.cmd run build`) và không có lỗi đỏ trên Console trình duyệt.
- **Quy ước Git:** Commit đầu tiên là `starter-kit` nguyên bản chưa chỉnh sửa; sau đó tối thiểu 3 commit tách rõ theo tiến độ (`docs`, `4.1`, `4.2`, `4.3`, `submission`).
