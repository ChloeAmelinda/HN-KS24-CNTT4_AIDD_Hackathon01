# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 09
- **Họ và tên:** Vũ Thu Trang
- **Lớp:** CNTT4
- **Link repository GitHub:** https://github.com/ChloeAmelinda/HN-KS24-CNTT4_AIDD_Hackathon01
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 17 (Gradle toolchain) / Java 25, Node.js v22.18.0

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp xuất kho khi không đủ tồn kho (mục 4.3):

```text
- Quy ước dự án cho agent: docs/AGENT_CONVENTIONS.md
- Đặc tả nghiệp vụ (công thức, trường hợp biên, phạm vi không làm): docs/SPECIFICATION.md
  + Trường hợp biên (Edge Cases): docs/SPECIFICATION.md — Mục 4
  + Phạm vi không làm (Out-of-Scope): docs/SPECIFICATION.md — Mục 5
  + Quyết định tự chọn cho trường hợp xuất kho khi không đủ tồn kho (mục 4.3):
    docs/SPECIFICATION.md — Mục 3 ("3. Quy tắc tự quyết Mục 4.3 — Xuất kho khi không đủ tồn kho")
    (Gồm đầy đủ: Câu hỏi, Quyết định không xuất một phần & trả 409 Conflict giữ nguyên APPROVED/tồn kho, 4 Lý do và Ca kiểm chứng trên đơn #8).
- Kế hoạch chia bước nhỏ & cách kiểm chứng: docs/IMPLEMENTATION_PLAN.md
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Tạo yêu cầu, lọc theo tháng, duyệt)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: tạo yêu cầu sai quy cách, lọc tháng `2026-12`, tháng sai, duyệt yêu cầu đã qua ngày cần, duyệt yêu cầu không tồn tại).

*(Ghi chú môi trường: Đã nạp lại `database/init.sql` gốc vào MySQL 8. Do dịch vụ hệ thống `MTAgentService` trên máy chiếm cổng `8080`, Backend được khởi chạy bằng `.\gradlew.bat bootRun --args="--server.port=8090"`, vẫn giữ nguyên `server.port=8080` trong `application.properties`.)*

```shell
# 0. Kiểm tra health & TODAY
curl.exe -s -w "`nHTTP:%{http_code}`n" http://localhost:8090/api/health

# 1. Tạo yêu cầu sai quy cách (vật tư #2 quy cách 10, nhập 25 -> 400)
'{"materialId":2,"departmentName":"Nhan su","neededDate":"2026-12-22","quantity":25}' | curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests -H "Content-Type: application/json" --data-binary '@-'

# 2. Tạo yêu cầu đúng bội số quy cách (vật tư #2 quy cách 10, nhập 30 -> 201)
'{"materialId":2,"departmentName":"Nhan su","neededDate":"2026-12-22","quantity":30}' | curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests -H "Content-Type: application/json" --data-binary '@-'

# 3. Tạo yêu cầu vượt tồn kho (vật tư #8 tồn kho 12, nhập 13 -> 409)
'{"materialId":8,"departmentName":"Phong IT","neededDate":"2026-12-22","quantity":13}' | curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests -H "Content-Type: application/json" --data-binary '@-'

# 4. Lọc tháng 2026-12 kết hợp status=APPROVED (đúng cả năm, chỉ trả #4, #5, #8)
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8090/api/requests?month=2026-12&status=APPROVED"

# 5. Lọc tháng sai (2026-13 -> 400)
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8090/api/requests?month=2026-13"

# 6. Duyệt yêu cầu PENDING có ngày cần đúng TODAY (#1: 2026-12-18 -> 200)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/1/approve

# 7. Duyệt yêu cầu đã qua ngày cần (#3: 2026-12-17 < TODAY -> 409)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/3/approve

# 8. Duyệt yêu cầu sai trạng thái (#4 đã APPROVED -> 409)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/4/approve

# 9. Duyệt yêu cầu không tồn tại (#999 -> 404)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/999/approve
```

```text
=== HEALTH ===
{"ok":true,"today":"2026-12-18"}
HTTP_STATUS:200

=== 4.1.1 CREATE_BAD_PACK ===
{"error":"quantity must be a multiple of packSize (10)"}
HTTP_STATUS:400

=== 4.1.2 CREATE_OK ===
{"request":{"id":23,"material":{"id":2,"name":"But bi Thien Long","category":"OFFICE","unit":"cay","packSize":10,"unitPrice":4000,"stockQuantity":300},"departmentName":"Nhan su","neededDate":"2026-12-22","quantity":30,"unitPrice":4000,"baseAmount":120000,"status":"PENDING","modifyCount":0,"addedAmount":0,"deliveryType":null,"handlingFee":0,"deliveryFee":0,"totalAmount":0,"issuedDate":null}}
HTTP_STATUS:201

=== 4.1.3 CREATE_OVER_STOCK ===
{"error":"Not enough stock for this material"}
HTTP_STATUS:409

=== 4.1.4 FILTER_MONTH_STATUS ===
{"requests":[{"id":4,"material":{"id":7,"name":"Chuot khong day","category":"IT","unit":"cai","packSize":1,"unitPrice":250000,"stockQuantity":25},"departmentName":"Phong IT","neededDate":"2026-12-21","quantity":10,"unitPrice":250000,"baseAmount":2500000,"status":"APPROVED","modifyCount":0,"addedAmount":0,"deliveryType":null,"handlingFee":0,"deliveryFee":0,"totalAmount":0,"issuedDate":null},{"id":5,"material":{"id":5,"name":"Giay ve sinh cuon","category":"CLEANING","unit":"cuon","packSize":10,"unitPrice":6000,"stockQuantity":400},"departmentName":"Hanh chinh","neededDate":"2026-12-23","quantity":100,"unitPrice":6000,"baseAmount":600000,"status":"APPROVED","modifyCount":0,"addedAmount":0,"deliveryType":null,"handlingFee":0,"deliveryFee":0,"totalAmount":0,"issuedDate":null},{"id":8,"material":{"id":6,"name":"Gang tay cao su","category":"CLEANING","unit":"doi","packSize":2,"unitPrice":18000,"stockQuantity":30},"departmentName":"Marketing","neededDate":"2026-12-24","quantity":40,"unitPrice":18000,"baseAmount":720000,"status":"APPROVED","modifyCount":0,"addedAmount":0,"deliveryType":null,"handlingFee":0,"deliveryFee":0,"totalAmount":0,"issuedDate":null}]}
HTTP_STATUS:200

=== 4.1.5 FILTER_BAD_MONTH ===
{"error":"month is not a valid month"}
HTTP_STATUS:400

=== 4.1.6 APPROVE_TODAY_OK ===
{"request":{"id":1,"material":{"id":1,"name":"Giay A4 Double A","category":"OFFICE","unit":"ram","packSize":5,"unitPrice":72000,"stockQuantity":150},"departmentName":"Ke toan","neededDate":"2026-12-18","quantity":20,"unitPrice":72000,"baseAmount":1440000,"status":"APPROVED","modifyCount":0,"addedAmount":0,"deliveryType":null,"handlingFee":0,"deliveryFee":0,"totalAmount":0,"issuedDate":null}}
HTTP_STATUS:200

=== 4.1.7 APPROVE_PAST_DATE ===
{"error":"The neededDate has passed"}
HTTP_STATUS:409

=== 4.1.8 APPROVE_WRONG_STATUS ===
{"error":"Only PENDING requests can be approved"}
HTTP_STATUS:409

=== 4.1.9 APPROVE_NOT_FOUND ===
{"error":"Request not found"}
HTTP_STATUS:404
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Tăng số lượng và lịch sử)

Ghi các ca: thêm 1–20 đơn vị, thêm từ 21 đơn vị, tăng vượt tồn kho, tăng bằng đúng tồn kho, tăng lần thứ 4, số lượng mới sai, yêu cầu đã qua ngày cần, xem lịch sử.

```shell
# 1. Thêm 1-20 đơn vị (#1: 20 -> 30, thêm 10, đơn giá 72.000 -> phí 720.000)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/1/increase -H "Content-Type: application/json" -d '{\"newQuantity\":30}'

# 2. Thêm từ 21 đơn vị trở lên (#5: 100 -> 150, thêm 50, đơn giá 6.000 -> phí 276.000)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/5/increase -H "Content-Type: application/json" -d '{\"newQuantity\":150}'

# 3. Tăng vượt tồn kho (#6 vật tư 8 tồn kho 12: lên 13 -> 409, số lượng giữ nguyên 6)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/6/increase -H "Content-Type: application/json" -d '{\"newQuantity\":13}'

# 4. Tăng bằng đúng tồn kho (#6 vật tư 8 tồn kho 12: lên 12 -> 200)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/6/increase -H "Content-Type: application/json" -d '{\"newQuantity\":12}'

# 5. Tăng lần thứ 4 (#7 đã modifyCount=3: lên 70 -> 409)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/7/increase -H "Content-Type: application/json" -d '{\"newQuantity\":70}'

# 6. Số lượng mới sai quy cách (#2 packSize=10: lên 55 -> 400) và thêm quá 60 (50 -> 120 -> 400)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/2/increase -H "Content-Type: application/json" -d '{\"newQuantity\":55}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/2/increase -H "Content-Type: application/json" -d '{\"newQuantity\":120}'

# 7. Yêu cầu đã qua ngày cần (#3 neededDate=2026-12-17 -> 409) và không tồn tại (#999 -> 404)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/3/increase -H "Content-Type: application/json" -d '{\"newQuantity\":12}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/999/increase -H "Content-Type: application/json" -d '{\"newQuantity\":20}'

# 8. Xem lịch sử qua API và kiểm tra trực tiếp bảng MySQL quantity_increase_logs
curl.exe -s -w "`nHTTP:%{http_code}`n" http://localhost:8090/api/requests/5/history
mysql -u root -p stockroom_db -e "SELECT * FROM quantity_increase_logs;"
```

```text
=== 4.2.1 INCREASE_1_TO_20 ===
{"history":[{"id":1,"requestId":1,"oldQuantity":20,"newQuantity":30,"addedQuantity":10,"fee":720000,"createdDate":"2026-12-18"}],"request":{"id":1,"material":{"id":1,"name":"Giay A4 Double A","category":"OFFICE","unit":"ram","packSize":5,"unitPrice":72000,"stockQuantity":150},"departmentName":"Ke toan","neededDate":"2026-12-18","quantity":30,"unitPrice":72000,"baseAmount":1440000,"status":"APPROVED","modifyCount":1,"addedAmount":720000,"deliveryType":null,"handlingFee":0,"deliveryFee":0,"totalAmount":0,"issuedDate":null},"fee":720000}
HTTP_STATUS:200

=== 4.2.2 INCREASE_50_TIERED ===
{"history":[{"id":2,"requestId":5,"oldQuantity":100,"newQuantity":150,"addedQuantity":50,"fee":276000,"createdDate":"2026-12-18"}],"request":{"id":5,"material":{"id":5,"name":"Giay ve sinh cuon","category":"CLEANING","unit":"cuon","packSize":10,"unitPrice":6000,"stockQuantity":400},"departmentName":"Hanh chinh","neededDate":"2026-12-23","quantity":150,"unitPrice":6000,"baseAmount":600000,"status":"APPROVED","modifyCount":1,"addedAmount":276000,"deliveryType":null,"handlingFee":0,"deliveryFee":0,"totalAmount":0,"issuedDate":null},"fee":276000}
HTTP_STATUS:200

=== 4.2.3 INCREASE_OVER_STOCK ===
{"error":"Not enough stock for the new quantity"}
HTTP_STATUS:409

=== 4.2.4 INCREASE_EXACT_STOCK ===
{"history":[{"id":3,"requestId":6,"oldQuantity":6,"newQuantity":12,"addedQuantity":6,"fee":6900000,"createdDate":"2026-12-18"}],"request":{"id":6,"material":{"id":8,"name":"Muc in HP 05A","category":"IT","unit":"hop","packSize":1,"unitPrice":1150000,"stockQuantity":12},"departmentName":"Ke toan","neededDate":"2026-12-28","quantity":12,"unitPrice":1150000,"baseAmount":6900000,"status":"PENDING","modifyCount":1,"addedAmount":6900000,"deliveryType":null,"handlingFee":0,"deliveryFee":0,"totalAmount":0,"issuedDate":null},"fee":6900000}
HTTP_STATUS:200

=== 4.2.5 INCREASE_4TH_TIME ===
{"error":"Maximum increase limit (3) reached"}
HTTP_STATUS:409

=== 4.2.6 INCREASE_BAD_PACK ===
{"error":"newQuantity must be a multiple of packSize (10)"}
HTTP_STATUS:400

=== 4.2.7 INCREASE_OVER_60 ===
{"error":"Each increase can add at most 60 units"}
HTTP_STATUS:400

=== 4.2.8 INCREASE_PAST_DATE ===
{"error":"The neededDate has passed"}
HTTP_STATUS:409

=== 4.2.9 INCREASE_NOT_FOUND ===
{"error":"Request not found"}
HTTP_STATUS:404

=== 4.2.10 HISTORY_REQ_5 ===
{"history":[{"id":2,"requestId":5,"oldQuantity":100,"newQuantity":150,"addedQuantity":50,"fee":276000,"createdDate":"2026-12-18"}],"requestId":5}
HTTP_STATUS:200

=== MYSQL_HISTORY_TABLE ===
id	added_quantity	created_date	fee	new_quantity	old_quantity	request_id
1	10	2026-12-18	720000	30	20	1
2	50	2026-12-18	276000	150	100	5
3	6	2026-12-18	6900000	12	6	6
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Xuất kho và báo cáo)

Ghi các ca: phí quản lý làm tròn xuống, phí quản lý tối thiểu, giao tận nơi có phí và được miễn phí, tồn kho giảm sau khi xuất, cách giao sai, xuất yêu cầu chưa duyệt, xuất khi không đủ tồn kho (theo quyết định của bạn), báo cáo một tháng, báo cáo sai tham số.

```shell
# 1. Phí quản lý làm tròn xuống + giao DOOR có phí 30.000 + trừ tồn kho (#5: tạm tính 876.000 -> 2% = 17.520 -> 17.000, giao 30.000, tổng 923.000, kho #5: 400 -> 250)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/5/issue -H "Content-Type: application/json" -d '{\"deliveryType\":\"DOOR\"}'

# 2. Giao DOOR miễn phí từ 1.500.000 + trừ tồn kho (#4: tạm tính 2.500.000 -> QL 50.000, giao 0, tổng 2.550.000, kho #7: 25 -> 15)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/4/issue -H "Content-Type: application/json" -d '{\"deliveryType\":\"DOOR\"}'

# 3. Phí quản lý tối thiểu 10.000 + mặc định PICKUP khi bỏ trống body (duyệt #23 tạm tính 120.000 rồi xuất -> QL 10.000, giao 0, tổng 130.000, kho #2: 300 -> 270)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/23/approve
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/23/issue

# 4. Kiểm tra tồn kho vật tư sau khi xuất
curl.exe -s -w "`nHTTP:%{http_code}`n" http://localhost:8090/api/materials

# 5. Không tăng số lượng, không duyệt được sau ISSUED (#4 -> 409)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/4/increase -H "Content-Type: application/json" -d '{\"newQuantity\":12}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/4/approve

# 6. Cách giao sai (#1 EXPRESS -> 400), xuất đơn chưa duyệt (#2 PENDING -> 409), không tồn tại (#999 -> 404)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/1/issue -H "Content-Type: application/json" -d '{\"deliveryType\":\"EXPRESS\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/2/issue -H "Content-Type: application/json" -d '{\"deliveryType\":\"PICKUP\"}'
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/999/issue -H "Content-Type: application/json" -d '{\"deliveryType\":\"PICKUP\"}'

# 7. Xuất khi không đủ tồn kho theo Quy tắc tự quyết (#8 APPROVED cần 40, kho #6 chỉ còn 30 -> 409, giữ nguyên APPROVED & tồn kho 30)
curl.exe -s -w "`nHTTP:%{http_code}`n" -X POST http://localhost:8090/api/requests/8/issue -H "Content-Type: application/json" -d '{\"deliveryType\":\"PICKUP\"}'

# 8. Báo cáo xuất kho tháng 2026-12 (đủ 3 dòng OFFICE, CLEANING, IT, đúng cả năm) và sai/thiếu tham số (-> 400)
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8090/api/reports/monthly?month=2026-12"
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8090/api/reports/monthly?month=2026-13"
curl.exe -s -w "`nHTTP:%{http_code}`n" "http://localhost:8090/api/reports/monthly"
```

```text
=== 4.3.1 ISSUE_FLOOR_AND_DOOR_FEE ===
{"request":{"id":5,"material":{"id":5,"name":"Giay ve sinh cuon","category":"CLEANING","unit":"cuon","packSize":10,"unitPrice":6000,"stockQuantity":250},"departmentName":"Hanh chinh","neededDate":"2026-12-23","quantity":150,"unitPrice":6000,"baseAmount":600000,"status":"ISSUED","modifyCount":1,"addedAmount":276000,"deliveryType":"DOOR","handlingFee":17000,"deliveryFee":30000,"totalAmount":923000,"issuedDate":"2026-12-18"}}
HTTP_STATUS:200

=== 4.3.2 ISSUE_DOOR_FREE ===
{"request":{"id":4,"material":{"id":7,"name":"Chuot khong day","category":"IT","unit":"cai","packSize":1,"unitPrice":250000,"stockQuantity":15},"departmentName":"Phong IT","neededDate":"2026-12-21","quantity":10,"unitPrice":250000,"baseAmount":2500000,"status":"ISSUED","modifyCount":0,"addedAmount":0,"deliveryType":"DOOR","handlingFee":50000,"deliveryFee":0,"totalAmount":2550000,"issuedDate":"2026-12-18"}}
HTTP_STATUS:200

=== 4.3.3a APPROVE_REQ_23 ===
{"request":{"id":23,"material":{"id":2,"name":"But bi Thien Long","category":"OFFICE","unit":"cay","packSize":10,"unitPrice":4000,"stockQuantity":300},"departmentName":"Nhan su","neededDate":"2026-12-22","quantity":30,"unitPrice":4000,"baseAmount":120000,"status":"APPROVED","modifyCount":0,"addedAmount":0,"deliveryType":null,"handlingFee":0,"deliveryFee":0,"totalAmount":0,"issuedDate":null}}
HTTP_STATUS:200

=== 4.3.3b ISSUE_MIN_HANDLING_DEFAULT_PICKUP ===
{"request":{"id":23,"material":{"id":2,"name":"But bi Thien Long","category":"OFFICE","unit":"cay","packSize":10,"unitPrice":4000,"stockQuantity":270},"departmentName":"Nhan su","neededDate":"2026-12-22","quantity":30,"unitPrice":4000,"baseAmount":120000,"status":"ISSUED","modifyCount":0,"addedAmount":0,"deliveryType":"PICKUP","handlingFee":10000,"deliveryFee":0,"totalAmount":130000,"issuedDate":"2026-12-18"}}
HTTP_STATUS:200

=== 4.3.4 CHECK_MATERIALS_STOCK (tồn kho #5 giảm còn 250, #7 còn 15, #2 còn 270, #6 giữ nguyên 30) ===
{"materials":[{"id":1,"name":"Giay A4 Double A","category":"OFFICE","unit":"ram","packSize":5,"unitPrice":72000,"stockQuantity":150},{"id":2,"name":"But bi Thien Long","category":"OFFICE","unit":"cay","packSize":10,"unitPrice":4000,"stockQuantity":270},{"id":3,"name":"Bang keo trong","category":"OFFICE","unit":"cuon","packSize":6,"unitPrice":9000,"stockQuantity":96},{"id":4,"name":"Nuoc lau san","category":"CLEANING","unit":"chai","packSize":4,"unitPrice":52000,"stockQuantity":60},{"id":5,"name":"Giay ve sinh cuon","category":"CLEANING","unit":"cuon","packSize":10,"unitPrice":6000,"stockQuantity":250},{"id":6,"name":"Gang tay cao su","category":"CLEANING","unit":"doi","packSize":2,"unitPrice":18000,"stockQuantity":30},{"id":7,"name":"Chuot khong day","category":"IT","unit":"cai","packSize":1,"unitPrice":250000,"stockQuantity":15},{"id":8,"name":"Muc in HP 05A","category":"IT","unit":"hop","packSize":1,"unitPrice":1150000,"stockQuantity":12}]}
HTTP_STATUS:200

=== 4.3.5a INCREASE_AFTER_ISSUED ===
{"error":"Only PENDING or APPROVED requests can be increased"}
HTTP_STATUS:409

=== 4.3.5b APPROVE_AFTER_ISSUED ===
{"error":"Only PENDING requests can be approved"}
HTTP_STATUS:409

=== 4.3.6 ISSUE_BAD_DELIVERY ===
{"error":"deliveryType must be PICKUP or DOOR"}
HTTP_STATUS:400

=== 4.3.7 ISSUE_PENDING ===
{"error":"Only APPROVED requests can be issued"}
HTTP_STATUS:409

=== 4.3.8 ISSUE_NOT_FOUND ===
{"error":"Request not found"}
HTTP_STATUS:404

=== 4.3.9 ISSUE_INSUFFICIENT_STOCK_CUSTOM_RULE ===
{"error":"Not enough stock to issue this request"}
HTTP_STATUS:409

=== 4.3.10 REPORT_2026_12 ===
{"month":"2026-12","categories":[{"category":"OFFICE","requestCount":3,"totalQuantity":130,"totalAmount":3317000},{"category":"CLEANING","requestCount":3,"totalQuantity":370,"totalAmount":2522000},{"category":"IT","requestCount":3,"totalQuantity":16,"totalAmount":5946000}],"totalRequests":9,"totalAmount":11785000}
HTTP_STATUS:200

=== 4.3.11 REPORT_BAD_MONTH ===
{"error":"month is not a valid month"}
HTTP_STATUS:400

=== 4.3.12 REPORT_MISSING_MONTH ===
{"error":"month must be a valid YYYY-MM month"}
HTTP_STATUS:400
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `IssueRequestService.java` (trong `listRequests`, dòng 231–233 của `sample-agent.diff`): `.filter(r -> r.getNeededDate().getMonthValue() == targetMonth.getMonthValue())` | Chỉ so sánh số thứ tự tháng (`1..12`), bỏ qua năm, vi phạm quy tắc mục 4.1 ("đúng cả năm và tháng"). Ví dụ với `init.sql`, gọi `GET /api/requests?month=2026-12` sẽ trả lẫn cả yêu cầu `#20` (`neededDate = 2025-12-10`) và `#21` (`neededDate = 2025-12-19`) của năm 2025. | So sánh cả năm và tháng bằng `YearMonth`: `.filter(r -> YearMonth.from(r.getNeededDate()).equals(targetMonth))` |
| 2 | `IssueRequestService.java` (trong `increaseQuantity`, dòng 285 của `sample-agent.diff`): `IssueRequest request = issueRequestRepository.findById(requestId).get();` | Gọi `.get()` trực tiếp trên `Optional` mà không xử lý trường hợp rỗng, vi phạm quy tắc mục 3 & 4.2 ("Yêu cầu không tồn tại → 404" dạng `{ "error": "..." }`). Ví dụ với `init.sql` (chỉ có ID `#1`..`#22`), gọi `POST /api/requests/999/increase` với `{"newQuantity": 20}` sẽ ném `NoSuchElementException` làm API trả lỗi `500 Internal Server Error` thay vì `404 Not Found`. | Dùng phương thức `findRequest(requestId)` (hoặc `.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Request not found"))`) và đặt kiểm tra tồn tại trước khi xử lý tiếp. |
| 3 | `IssueRequestService.java` (trong `increaseQuantity`, dòng 306 của `sample-agent.diff`): `if (request.getModifyCount() > MAX_INCREASE_COUNT)` (`MAX_INCREASE_COUNT = 3`) | Dùng toán tử `>` thay vì `>=`, vi phạm quy tắc mục 4.2 ("mỗi yêu cầu tăng số lượng tối đa 3 lần. Tăng thêm → 409"). Khi đã tăng đủ 3 lần (`modifyCount == 3`), `3 > 3` là `false` nên vẫn cho phép tăng lần thứ 4. Ví dụ với `init.sql`, yêu cầu `#7` (vật tư `#5`, `quantity = 60`, đã có `modify_count = 3`): gọi `POST /api/requests/7/increase` với `{"newQuantity": 70}` vẫn thành công (`200`, `modifyCount` lên `4`) thay vì chặn bằng `409 Conflict`. | Đổi điều kiện thành `if (request.getModifyCount() >= MAX_INCREASE_COUNT)` để chặn ngay từ lần tăng thứ 4 bằng HTTP `409`. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
=== git log --oneline ===
a6a2abb fix: harden locking, validation, error handling, and frontend state
5e7bf7d feat(4.3): implement stock issue billing, inventory deduction, and monthly report
97b1564 feat(4.2): implement tiered quantity increase fee and MySQL history log
860aa53 feat(4.1): fix packSize validation, add month filter and request approval
2327a19 docs: add project conventions, specification, and step-by-step plan
a4865bb chore: initial untouched starter-kit
(Sau commit này sẽ thêm 1 commit cuối cập nhật submission.md)

=== git diff --stat a4865bb HEAD ===
 docs/AGENT_CONVENTIONS.md                          |  40 +++
 docs/IMPLEMENTATION_PLAN.md                        |  78 +++++
 docs/SPECIFICATION.md                              | 166 ++++++++++
 .../controller/IssueRequestController.java         |  34 +-
 .../com/stockroom/controller/ReportController.java |  24 ++
 .../java/com/stockroom/dto/CategoryReportItem.java |  24 ++
 .../com/stockroom/dto/IncreaseQuantityRequest.java |   9 +
 .../com/stockroom/dto/IssueSupplyRequest.java      |   9 +
 .../com/stockroom/dto/MonthlyReportResponse.java   |  24 ++
 .../exception/GlobalExceptionHandler.java          |  18 ++
 .../com/stockroom/model/QuantityIncreaseLog.java   |  54 ++++
 .../repository/IssueRequestRepository.java         |   9 +
 .../stockroom/repository/MaterialRepository.java   |   9 +
 .../repository/QuantityIncreaseLogRepository.java  |  10 +
 .../com/stockroom/service/IssueRequestService.java | 243 ++++++++++++++-
 .../src/main/resources/application.properties      |   3 +
 .../stockroom/service/IssueRequestServiceTest.java | 346 +++++++++++++++++++++
 stockroom-supply/frontend/src/App.jsx              | 334 +++++++++++++++++++-
 stockroom-supply/frontend/src/api/requestsApi.js   |  41 ++-
 stockroom-supply/frontend/src/styles.css           |  22 ++
 20 files changed, 1484 insertions(+), 13 deletions(-)

=== git status (sau khi commit submission.md) ===
On branch main
nothing to commit, working tree clean

=== npm run build (trong stockroom-supply/frontend/) ===
> stockroom-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
transforming...
✓ 32 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-BG5LJ122.css    1.37 kB │ gzip:  0.59 kB
dist/assets/index-o_WgEMop.js   154.27 kB │ gzip: 49.19 kB
✓ built in 997ms

Nhận xét phạm vi sửa: Toàn bộ thay đổi nằm gọn trong tài liệu chuẩn bị (`docs/`), phiếu nộp bài (`submission.md`), và các tệp Backend/Frontend trực tiếp phục vụ mục 4.1–4.3. Không có tệp nào bị sửa ngoài phạm vi: `sample-agent.diff`, `database/init.sql`, `vite.config.js` giữ nguyên bản gốc; `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/` không bị theo dõi hay commit vào Git.
```
