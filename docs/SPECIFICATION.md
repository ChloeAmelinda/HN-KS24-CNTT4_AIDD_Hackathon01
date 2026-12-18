# Đặc tả Nghiệp vụ & Kỹ thuật — StockRoom Supply (Đề 09)

## 1. Tổng quan hệ thống & Quy ước nền
- **Hệ thống:** Ứng dụng quản lý yêu cầu xuất kho vật tư nội bộ `stockroom-supply` gồm Backend Java 17 + Spring Boot 3 + MySQL 8 (cổng `8080`) và Frontend React + Vite (cổng `5173`).
- **Ngày hiện tại hệ thống:** `TODAY = 2026-12-18` (đọc từ biến môi trường `STOCKROOM_TODAY`).
- **Trạng thái yêu cầu (`RequestStatus`):** `PENDING` (chờ duyệt), `APPROVED` (đã duyệt), `ISSUED` (đã xuất kho), `REJECTED` (bị từ chối).
- **Quy cách (`packSize`):** Số lượng yêu cầu lúc tạo và số lượng mới `newQuantity` lúc tăng bắt buộc là bội số nguyên dương của `material.packSize` (`quantity % packSize == 0`).
- **Tồn kho (`stockQuantity`):**
  - Chỉ trừ tồn kho khi yêu cầu chuyển sang `ISSUED`.
  - Yêu cầu `PENDING` và `APPROVED` chưa trừ tồn kho và không giữ chỗ tồn kho của các yêu cầu khác.
  - Tồn kho không bao giờ âm (`stockQuantity >= 0`).
- **Đơn giá & Tiền hàng:**
  - `unitPrice` của yêu cầu là đơn giá vật tư tại thời điểm tạo.
  - `baseAmount = quantity_lúc_tạo * unitPrice` (cố định, không thay đổi khi tăng số lượng về sau).
  - Phí tăng số lượng cộng dồn vào `addedAmount`.

---

## 2. Đặc tả chi tiết các nhóm chức năng

### 2.1. Mục 4.1 — Sửa lỗi tạo yêu cầu, Lọc theo tháng và Duyệt yêu cầu

#### a) Sửa lỗi tạo yêu cầu (`POST /api/requests`)
- Giữ nguyên các kiểm tra đã có (`departmentName` không rỗng, `materialId` tồn tại -> `404`, `neededDate` đúng định dạng `YYYY-MM-DD` và `>= TODAY`, `quantity` là số nguyên `>= 1`).
- **Sửa lỗi:** Kiểm tra `quantity % material.packSize != 0` -> trả `400 Bad Request` (`{ "error": "quantity must be a multiple of packSize (...)" }`).
- Kiểm tra `quantity > material.stockQuantity` -> `409 Conflict`. Bằng đúng tồn kho (`== stockQuantity`) vẫn tạo thành công (`201 Created`).

#### b) Lọc yêu cầu theo tháng cần (`GET /api/requests?status=&month=`)
- Tham số `month` (tuỳ chọn) có định dạng nghiêm ngặt `YYYY-MM` (VD `2026-12`).
- Nếu `month` khác rỗng nhưng sai định dạng hoặc không phải tháng hợp lệ (VD `2026-13`, `2026-00`, `2026-1`, `abc`) -> `400 Bad Request`.
- Điều kiện lọc: `YearMonth.from(request.neededDate).equals(targetMonth)` (khớp **đúng cả năm và tháng**).
- Khi truyền đồng thời cả `status` và `month` -> lọc giao (`AND`) cả hai điều kiện, sắp xếp tăng dần theo `id`.
- Giao diện React: bổ sung ô chọn tháng (`type="month"`) kết hợp với ô chọn trạng thái sẵn có và nút xoá bộ lọc.

#### c) Duyệt yêu cầu (`POST /api/requests/{id}/approve`)
- Chuyển trạng thái yêu cầu từ `PENDING` sang `APPROVED`.
- Quy tắc kiểm tra:
  1. Không tồn tại yêu cầu `id` -> `404 Not Found`.
  2. `status != PENDING` (`APPROVED`, `ISSUED`, `REJECTED`) -> `409 Conflict`.
  3. `neededDate < TODAY` -> `409 Conflict`. Nếu `neededDate == TODAY` vẫn duyệt thành công.
- **Không kiểm tra tồn kho và không trừ tồn kho** khi duyệt.
- Phản hồi `200 OK`: `{ "request": { ... } }`.
- Giao diện React: có nút **Duyệt** cho yêu cầu `PENDING`.

---

### 2.2. Mục 4.2 — Tăng số lượng có tính phí và Lưu lịch sử

#### a) API Tăng số lượng (`POST /api/requests/{id}/increase`)
- Đầu vào JSON: `{ "newQuantity": <số nguyên> }`.
- Thứ tự và quy tắc kiểm tra:
  1. Không tồn tại yêu cầu `id` -> `404 Not Found`.
  2. `status` không phải `PENDING` hoặc `APPROVED` (`ISSUED`, `REJECTED`) -> `409 Conflict`.
  3. `neededDate < TODAY` -> `409 Conflict` (`neededDate == TODAY` vẫn tăng được).
  4. `modifyCount >= 3` -> `409 Conflict` (tối đa 3 lần tăng cho mỗi yêu cầu).
  5. `newQuantity` thiếu (`null`), không phải số nguyên, `newQuantity <= currentQuantity`, `(newQuantity - currentQuantity) > 60`, hoặc `newQuantity % material.packSize != 0` -> `400 Bad Request`.
  6. `newQuantity > material.stockQuantity` -> `409 Conflict`, giữ nguyên dữ liệu yêu cầu. Bằng đúng tồn kho (`== stockQuantity`) vẫn hợp lệ.
- **Công thức tính phí tăng số lượng** (tính riêng cho từng lần tăng, theo `request.unitPrice`, làm tròn đến đồng):
  - Gọi `added = newQuantity - oldQuantity` (`1 <= added <= 60`):
    - Đơn vị thêm thứ `1` đến `20`: `100%` của `unitPrice`.
    - Đơn vị thêm thứ `21` đến `40`: `90%` của `unitPrice`.
    - Từ đơn vị thêm thứ `41` trở đi: `80%` của `unitPrice`.
  - Tính trên kiểu `long`: `weightedPercent = 100L * tier1 + 90L * tier2 + 80L * tier3`; `fee = (int) Math.round((weightedPercent * unitPrice) / 100.0)`.
- **Cập nhật trong 1 giao dịch `@Transactional`:**
  - Cập nhật `quantity = newQuantity`, `modifyCount = modifyCount + 1`, `addedAmount = addedAmount + fee`. Giữ nguyên `status` và `baseAmount`.
  - Lưu 1 bản ghi mới vào bảng `quantity_increase_logs` (`request_id`, `old_quantity`, `new_quantity`, `added_quantity`, `fee`, `created_date = TODAY`).
- Phản hồi `200 OK`: `{ "request": { ... }, "fee": <int>, "history": [ ... ] }`.

#### b) API Xem lịch sử tăng số lượng (`GET /api/requests/{id}/history`)
- Kiểm tra yêu cầu `id` tồn tại -> không tồn tại trả `404 Not Found`.
- Trả `200 OK`: `{ "requestId": <id>, "history": [ ... ] }` sắp xếp tăng dần theo `id`.
- Giao diện React: có nút **Tăng SL** và nút **Lịch sử** trên từng yêu cầu; tải lại trang (F5) vẫn đọc lịch sử từ MySQL.

---

### 2.3. Mục 4.3 — Xuất kho, Tính phí quản lý, Phí giao hàng và Báo cáo tháng

#### a) API Xuất kho (`POST /api/requests/{id}/issue`)
- Đầu vào JSON (không bắt buộc): `{ "deliveryType": "PICKUP" | "DOOR" }`.
  - Nếu bỏ trống body, `deliveryType == null` hoặc chuỗi rỗng -> mặc định `PICKUP`.
  - Giá trị khác `PICKUP` và `DOOR` -> `400 Bad Request`.
- Quy tắc kiểm tra:
  1. Không tồn tại yêu cầu `id` -> `404 Not Found`.
  2. `status != APPROVED` (`PENDING`, `ISSUED`, `REJECTED`) -> `409 Conflict`.
  3. Kiểm tra `deliveryType` -> giá trị sai trả `400 Bad Request`.
  4. Kiểm tra tồn kho (`request.quantity > material.stockQuantity`) -> xử lý theo **Quy tắc tự quyết ở mục 3 bên dưới (`409 Conflict`)**.
- **Công thức tính tiền:**
  - `subtotal = (long) baseAmount + addedAmount`
  - `handlingFee`: `2%` của `subtotal`, làm tròn xuống đến hàng nghìn (bỏ phần lẻ dưới `1.000`), tối thiểu `10.000`:
    `rawHandling = (subtotal * 2) / 100`, `flooredHandling = (rawHandling / 1000) * 1000`, `handlingFee = (int) Math.max(10000L, flooredHandling)`.
  - `deliveryFee`:
    - `PICKUP`: `0`.
    - `DOOR`: nếu `subtotal >= 1_500_000` thì `0` (miễn phí), ngược lại `30_000`.
  - `totalAmount = (int) (subtotal + handlingFee + deliveryFee)`.
- **Cập nhật trong 1 giao dịch `@Transactional`:**
  - Trừ tồn kho: `material.stockQuantity = material.stockQuantity - request.quantity`.
  - Lưu `deliveryType`, `handlingFee`, `deliveryFee`, `totalAmount`, đổi `status = ISSUED`, ghi `issuedDate = TODAY`.
- Phản hồi `200 OK`: `{ "request": { ... } }`.
- Sau khi `ISSUED`, mọi thao tác Duyệt (`4.1`), Tăng số lượng (`4.2`), hoặc Xuất lại (`4.3`) đều trả `409 Conflict`.

#### b) API Báo cáo xuất kho theo tháng (`GET /api/reports/monthly?month=YYYY-MM`)
- Tham số `month` bắt buộc, định dạng `YYYY-MM`. Thiếu `month` hoặc tháng sai -> `400 Bad Request`.
- Lọc các yêu cầu có `status == ISSUED` và `issuedDate != null` có `YearMonth.from(issuedDate).equals(targetMonth)` (đúng cả năm và tháng, tính theo **`issuedDate`**).
- Nhóm theo loại vật tư: luôn trả đủ 3 dòng cố định `OFFICE`, `CLEANING`, `IT` (loại không có yêu cầu thì `requestCount = 0`, `totalQuantity = 0`, `totalAmount = 0`).
- Phản hồi `200 OK`:
  ```json
  {
    "month": "2026-12",
    "categories": [
      { "category": "OFFICE", "requestCount": 2, "totalQuantity": 100, "totalAmount": 3187000 },
      { "category": "CLEANING", "requestCount": 2, "totalQuantity": 220, "totalAmount": 1599000 },
      { "category": "IT", "requestCount": 2, "totalQuantity": 6, "totalAmount": 3396000 }
    ],
    "totalRequests": 6,
    "totalAmount": 8182000
  }
  ```
- Giao diện React: có khu vực Báo cáo xuất kho theo tháng (chọn tháng `YYYY-MM`, hiển thị bảng 3 loại vật tư và dòng tổng cộng cả tháng).

---

## 3. Quy tắc tự quyết Mục 4.3 — Xuất kho khi không đủ tồn kho

### Câu hỏi nghiệp vụ
Khi kho thực hiện xuất hàng cho một yêu cầu đã ở trạng thái `APPROVED`, nhưng tồn kho hiện tại nhỏ hơn số lượng yêu cầu (`request.quantity > material.stockQuantity`, do các yêu cầu khác đã được xuất trước đó sau khi yêu cầu này được duyệt — ví dụ yêu cầu `#8` cần `40` đôi găng tay nhưng kho chỉ còn `30` đôi), hệ thống có cho phép xuất kho một phần hay không? Nếu không hoặc có thì trạng thái yêu cầu, số lượng tồn kho và các khoản phí được xử lý như thế nào?

### Quyết định
- **KHÔNG xuất kho một phần (All-or-Nothing Issue).**
- Khi `request.quantity > material.stockQuantity`, hệ thống **từ chối thao tác xuất kho và trả về HTTP `409 Conflict`** với thông báo `{ "error": "Not enough stock to issue this request" }`.
- Trạng thái yêu cầu **giữ nguyên `APPROVED`**, tồn kho `material.stockQuantity` **giữ nguyên không đổi**, không tính `handlingFee` / `deliveryFee` / `totalAmount` và không ghi `issuedDate`.

### Lý do
1. **Bảo toàn toàn vẹn dữ liệu tài chính và đối soát:** Bảng `issue_requests` lưu `baseAmount` (tiền hàng lúc tạo) và `addedAmount` (phí luỹ tiến từ các lần tăng số lượng) nhưng không có cột `issued_quantity` hay trạng thái `PARTIALLY_ISSUED`. Nếu tự ý cắt giảm `quantity` khi xuất một phần sẽ phá vỡ mối quan hệ bất biến giữa `quantity`, `baseAmount`, `addedAmount` và lịch sử `quantity_increase_logs`.
2. **Tránh phát sinh chi phí bất lợi cho phòng ban:** Xuất một phần có thể làm giảm tạm tính xuống dưới ngưỡng miễn phí giao hàng `1.500.000 VND` hoặc làm phát sinh nhiều lần phí quản lý tối thiểu `10.000 VND` và phí giao `DOOR` `30.000 VND`.
3. **Nhất quán quy tắc nền toàn hệ thống:** Mọi vi phạm về tồn kho (lúc tạo yêu cầu, lúc tăng số lượng và lúc xuất kho) đều thống nhất chặn bằng mã `409 Conflict` và đảm bảo tồn kho không bao giờ âm.
4. **Hợp lý về vận hành kho:** Phiếu giữ nguyên `APPROVED` để nhân viên kho chờ nhập thêm hàng rồi mới xuất đủ số lượng đã được duyệt.

### Ca kiểm chứng (Test Case)
- **Dữ liệu ban đầu (`init.sql`):** Yêu cầu `#8` (Phòng Marketing, vật tư `#6` - `Gang tay cao su`, `status = APPROVED`, `quantity = 40`), trong khi vật tư `#6` có `stockQuantity = 30`.
- **Thao tác:** Gọi `POST /api/requests/8/issue` với body `{"deliveryType": "PICKUP"}`.
- **Kết quả kỳ vọng:**
  - HTTP `409 Conflict` với body `{ "error": "Not enough stock to issue this request" }`.
  - Gọi lại `GET /api/requests`: yêu cầu `#8` vẫn có `status = "APPROVED"`, `handlingFee = 0`, `deliveryFee = 0`, `totalAmount = 0`, `issuedDate = null`.
  - Gọi lại `GET /api/materials`: vật tư `#6` vẫn giữ nguyên `stockQuantity = 30`.

---

## 4. Các trường hợp biên (Edge Cases)
1. **Ngày cần đúng bằng hôm nay (`neededDate == TODAY = 2026-12-18`):** Tạo yêu cầu, Duyệt (VD `#1`) và Tăng số lượng đều **hợp lệ**. Chỉ khi `neededDate < TODAY` (VD `#3` ngày `2026-12-17`) mới bị chặn (`400` khi tạo, `409` khi duyệt hoặc tăng số lượng).
2. **Xuất kho đơn `APPROVED` đã qua `neededDate`:** Hệ thống **cho phép xuất kho** vì đơn đã được duyệt trước đó và thực tế có thể giao trễ sau ngày cần (nhất quán với dòng mẫu `#17` trong `init.sql`: `needed_date = 2026-12-11`, `issued_date = 2026-12-12`).
3. **Số lượng bằng đúng tồn kho (`quantity == stockQuantity` hoặc `newQuantity == stockQuantity`):** **Hợp lệ** (VD `#6` vật tư 8 tồn kho `12`: tăng lên `12` thành công, tăng lên `13` -> `409`).
4. **Ngưỡng miễn phí giao hàng `DOOR`:** Tạm tính bằng đúng `1.500.000` -> `deliveryFee = 0`; tạm tính `1.499.999` -> `deliveryFee = 30.000`.
5. **Làm tròn và sàn phí quản lý:** `2%` của `1.234.000` = `24.680` -> làm tròn xuống `24.000`; `2%` của `420.000` = `8.400` -> `8.000` -> áp sàn tối thiểu `10.000`.
6. **Lọc tháng & Báo cáo khác năm:** Tháng `2026-12` **không** được lẫn bản ghi của `2025-12` (`#20`, `#21`) hay `2027-01` (`#9`, `#10`). Lọc danh sách (4.1) theo `neededDate`, còn báo cáo (4.3) theo `issuedDate`.
7. **Số lượng thêm tối đa 60 đơn vị/lần:** `newQuantity - oldQuantity == 60` hợp lệ; `== 61` trả `400`.
8. **Số thực hoặc dữ liệu sai kiểu JSON:** Gửi `{"newQuantity": 30.5}` hoặc `{"newQuantity": "abc"}` trả `400 Bad Request`.
9. **Báo cáo tháng không có đơn xuất:** Vẫn trả `200 OK` với đủ 3 dòng `OFFICE`, `CLEANING`, `IT` có các số liệu bằng `0`, `totalRequests = 0`, `totalAmount = 0`.

---

## 5. Phạm vi KHÔNG làm (Out-of-Scope)
- Không xây dựng chức năng Từ chối (`REJECT`), Huỷ, Xoá yêu cầu hay Chỉnh sửa phòng ban/ngày cần.
- Không xây dựng CRUD quản lý danh mục vật tư hoặc chức năng nhập thêm tồn kho.
- Không xây dựng xác thực người dùng (Authentication / Authorization).
- Không hỗ trợ xuất kho một phần (Partial Issue) hay tách phiếu con.
- Không sửa tệp `sample-agent.diff`, không thay đổi `STOCKROOM_TODAY=2026-12-18`, không thay đổi cấu trúc 2 bảng sẵn có trong `database/init.sql`.
