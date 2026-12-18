# Kế hoạch triển khai theo từng bước — StockRoom Supply

Mỗi bước dưới đây có phạm vi tệp rõ ràng, tiêu chí nghiệm thu và cách kiểm chứng thực tế trên Backend/MySQL/Frontend trước khi commit.

---

## Bước 0 — Khởi tạo Git gốc & Bộ tài liệu chuẩn bị
- **Công việc:**
  - Khởi tạo Git trong `starter-kit/`, tạo Commit #1 chứa nguyên bản `starter-kit` chưa chỉnh sửa (kiểm tra `.env` bị ignore).
  - Tạo 3 tệp tài liệu trong `docs/`: `AGENT_CONVENTIONS.md`, `SPECIFICATION.md`, `IMPLEMENTATION_PLAN.md`.
  - Tạo Commit #2 cho tài liệu.
- **Cách kiểm chứng:**
  - `git log --oneline` xác nhận Commit #1 nguyên bản, Commit #2 là tài liệu.
  - `git status` không chứa `.env`, `build/`, `.gradle/`, `node_modules/`.
  - Kiểm tra `GET http://localhost:8080/api/health` trả `{"ok":true,"today":"2026-12-18"}`.

---

## Bước 1 — Mục 4.1: Sửa lỗi tạo yêu cầu, Lọc theo tháng & Duyệt yêu cầu
- **Phạm vi tệp:**
  - Backend: `application.properties` (chặn float-as-int), `IssueRequestService.java`, `IssueRequestController.java`.
  - Frontend: `requestsApi.js`, `App.jsx`, `styles.css`.
  - Test: `IssueRequestServiceTest.java`.
- **Cách kiểm chứng:**
  - `POST /api/requests` vật tư `#2` (`packSize=10`), `quantity=25` -> `400`; `quantity=30` -> `201`.
  - `GET /api/requests?month=2026-12&status=APPROVED` -> chỉ trả `#4`, `#5`, `#8` (không lẫn năm 2025/2027).
  - `GET /api/requests?month=2026-13` -> `400`.
  - `POST /api/requests/1/approve` (`neededDate = 2026-12-18 = TODAY`) -> `200` (`APPROVED`).
  - `POST /api/requests/3/approve` (`neededDate = 2026-12-17 < TODAY`) -> `409`.
  - `POST /api/requests/4/approve` (đã `APPROVED`) -> `409`; `POST /api/requests/999/approve` -> `404`.
  - Giao diện React: chọn tháng `2026-12` + trạng thái và bấm nút **Duyệt**, F5 tải lại trạng thái vẫn là `Đã duyệt`.
- **Git Commit #3:** `feat(4.1): fix packSize validation, add month filter and request approval`.

---

## Bước 2 — Mục 4.2: Tăng số lượng có tính phí & Lưu lịch sử MySQL
- **Phạm vi tệp:**
  - Backend: thêm `QuantityIncreaseLog.java`, `QuantityIncreaseLogRepository.java`, `IncreaseQuantityRequest.java`; cập nhật `IssueRequestService.java`, `IssueRequestController.java`.
  - Frontend: cập nhật `requestsApi.js`, `App.jsx`, `styles.css`.
  - Test: bổ sung test phí 1–20, 21–40, 41–60, vượt kho, đúng kho, lần thứ 4, quá hạn, lưu lịch sử vào `IssueRequestServiceTest.java`.
- **Cách kiểm chứng:**
  - Tăng 1–20 đơn vị (VD `#1` từ 20 lên 30, đơn giá `72.000` -> thêm `10`, phí `720.000`).
  - Tăng > 20 đơn vị (VD `#5` vật tư 5 đơn giá `6.000` từ 100 lên 150 -> thêm `50`, phí `20*6000 + 20*5400 + 10*4800 = 276.000`).
  - Tăng bằng đúng tồn kho (`#6` tồn kho `12`: lên `12` -> `200`; hoặc thử lên `13` -> `409`, số lượng giữ nguyên).
  - Tăng lần thứ 4 (`#7` đã có `modifyCount=3` lên `70`) -> `409`.
  - Tăng đơn quá hạn (`#3`) -> `409`; đơn `ISSUED` (`#13`) / `REJECTED` (`#11`) -> `409`; ID `999` -> `404`.
  - Sai `newQuantity` (thiếu, `<= quantity`, sai `packSize`, thêm `> 60`) -> `400`.
  - Gọi `GET /api/requests/{id}/history` và xem trên giao diện React; tải lại trang (F5) lịch sử vẫn còn từ MySQL.
- **Git Commit #4:** `feat(4.2): implement tiered quantity increase fee and MySQL history log`.

---

## Bước 3 — Mục 4.3: Xuất kho, Tính phí quản lý/giao hàng & Báo cáo tháng
- **Phạm vi tệp:**
  - Backend: thêm `IssueSupplyRequest.java`, `MonthlyReportResponse.java`, `CategoryReportItem.java`, `ReportController.java`; cập nhật `IssueRequestService.java`, `IssueRequestController.java`.
  - Frontend: cập nhật `requestsApi.js`, `App.jsx`, `styles.css`.
  - Test: bổ sung test phí quản lý làm tròn xuống, sàn tối thiểu `10.000`, `DOOR` có phí / miễn phí `>= 1.500.000`, trừ tồn kho, chặn thiếu hàng `#8` -> `409`, chặn sau `ISSUED`, báo cáo tháng đúng năm & đủ 3 dòng.
- **Cách kiểm chứng:**
  - Xuất kho `#4` (`baseAmount = 2.500.000`, `DOOR`) -> `handlingFee = 50.000`, `deliveryFee = 0` (miễn phí `>= 1.500.000`), tồn kho vật tư `#7` giảm từ `25` xuống `15`, `issuedDate = 2026-12-18`.
  - Xuất kho đơn tạm tính thấp (VD `#5` `600.000`, `DOOR` -> `2% = 12.000`, `deliveryFee = 30.000`; hoặc tạo+duyệt đơn tạm tính `360.000` -> `handlingFee = 10.000` sàn tối thiểu; đơn tạm tính `1.234.000` hoặc `#22` / đơn lẻ -> kiểm chứng làm tròn xuống nghìn).
  - Xuất kho khi thiếu hàng (`#8` cần `40`, tồn kho `30`) -> `409 Conflict`, giữ nguyên `APPROVED` và tồn kho `30` (đúng quy tắc tự quyết).
  - Cách giao sai (`{"deliveryType":"FAST"}`) -> `400`; xuất đơn chưa duyệt (`#2`) -> `409`; không tồn tại (`#999`) -> `404`.
  - Sau khi `#4` đã `ISSUED`: gọi tăng số lượng hoặc duyệt lại `#4` -> `409`.
  - Báo cáo `GET /api/reports/monthly?month=2026-12` trả đủ 3 dòng `OFFICE`, `CLEANING`, `IT` và tổng tháng chính xác; `month` thiếu hoặc `2026-13` -> `400`.
  - Giao diện React: thực hiện xuất kho, xem tồn kho giảm ngay, xem báo cáo tháng và F5 tải lại dữ liệu vẫn còn.
- **Git Commit #5:** `feat(4.3): implement stock issue billing, inventory deduction, and monthly report`.

---

## Bước 4 — Kiểm thử toàn diện, Phản biện `sample-agent.diff`, Build & Hoàn thiện `submission.md`
- **Công việc:**
  - Dừng Backend, nạp lại `database/init.sql` gốc, bật lại Backend.
  - Chạy trọn bộ lệnh `curl.exe` cho mục `4.1`, `4.2`, `4.3` (cả ca thành công và ca lỗi) để lấy bằng chứng chạy thật trung thực.
  - Chạy `.\gradlew.bat test` và `npm.cmd run build` trong `frontend/` đảm bảo 0 lỗi.
  - Kiểm tra UI trực tiếp trên trình duyệt (không lỗi đỏ Console, F5 giữ nguyên dữ liệu).
  - Điền đầy đủ [submission.md](../submission.md) gồm: đường dẫn tài liệu (mục 1), bằng chứng chạy thật (mục 2, 3, 4), bảng 3 lỗi của `sample-agent.diff` (mục 5), kết quả `git log --oneline`, `git diff --stat`, `git status`, `npm run build` và nhận xét phạm vi sửa (mục 6).
  - Chạy Review độc lập (`web-code-reviewer` + `web-security-reviewer`).
- **Git Commit #6:** `docs(submission): add verified test evidence, diff critique, and git report`.
