import { useEffect, useState } from "react";
import {
  approveRequest,
  createRequest,
  fetchHealth,
  fetchMaterials,
  fetchMonthlyReport,
  fetchRequestHistory,
  fetchRequests,
  increaseRequestQuantity,
  issueRequest,
} from "./api/requestsApi";

const INITIAL_FORM = {
  materialId: "1",
  departmentName: "",
  neededDate: "2026-12-24",
  quantity: "10",
};

const STATUS_LABELS = {
  PENDING: "Chờ duyệt",
  APPROVED: "Đã duyệt",
  ISSUED: "Đã xuất",
  REJECTED: "Từ chối",
};

const CATEGORY_LABELS = {
  OFFICE: "Văn phòng phẩm",
  CLEANING: "Vệ sinh",
  IT: "Thiết bị tin học",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [materials, setMaterials] = useState([]);
  const [requests, setRequests] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", month: "" });
  const [banner, setBanner] = useState(null);
  const [increaseTarget, setIncreaseTarget] = useState(null);
  const [newQuantityInput, setNewQuantityInput] = useState("");
  const [historyState, setHistoryState] = useState(null);
  const [issueTarget, setIssueTarget] = useState(null);
  const [deliveryTypeInput, setDeliveryTypeInput] = useState("PICKUP");
  const [reportMonth, setReportMonth] = useState("2026-12");
  const [monthlyReport, setMonthlyReport] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, requestsData, materialsData] = await Promise.all([
        fetchHealth(),
        fetchRequests(nextFilters),
        fetchMaterials(),
      ]);
      setToday(healthData.today);
      setRequests(requestsData.requests);
      setMaterials(materialsData.materials);
      if (materialsData.materials.length > 0) {
        setForm((prev) => {
          const exists = materialsData.materials.some((m) => String(m.id) === String(prev.materialId));
          return exists ? prev : { ...prev, materialId: String(materialsData.materials[0].id) };
        });
      }
      return healthData;
    } catch (err) {
      setBanner({ type: "err", text: err.message });
      return null;
    }
  }

  async function loadReport(month = reportMonth) {
    try {
      const data = await fetchMonthlyReport(month);
      setMonthlyReport(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList().then((healthData) => {
      const defaultMonth = healthData?.today ? healthData.today.slice(0, 7) : "2026-12";
      setReportMonth(defaultMonth);
      loadReport(defaultMonth);
    });
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    if (submitting) return;
    setSubmitting(true);
    try {
      const data = await createRequest({ ...form, materialId: Number(form.materialId), quantity: Number(form.quantity) });
      setBanner({ type: "ok", text: `Đã tạo yêu cầu #${data.request.id}` });
      setForm((prev) => ({
        ...INITIAL_FORM,
        materialId: materials[0] ? String(materials[0].id) : prev.materialId,
        neededDate: today && today !== "..." ? today : INITIAL_FORM.neededDate,
      }));
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setSubmitting(false);
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  async function handleApprove(requestId) {
    if (submitting) return;
    setSubmitting(true);
    try {
      await approveRequest(requestId);
      setBanner({ type: "ok", text: `Đã duyệt yêu cầu #${requestId}` });
      setIncreaseTarget(null);
      setIssueTarget(null);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setSubmitting(false);
    }
  }

  function openIncreasePanel(request) {
    setIssueTarget(null);
    setIncreaseTarget(request);
    setNewQuantityInput(String(request.quantity + (request.material?.packSize || 1)));
  }

  async function handleIncreaseSubmit(event) {
    event.preventDefault();
    if (!increaseTarget || submitting) return;
    setSubmitting(true);
    try {
      const parsed = Number(newQuantityInput);
      const data = await increaseRequestQuantity(increaseTarget.id, parsed);
      setBanner({
        type: "ok",
        text: `Đã tăng số lượng yêu cầu #${increaseTarget.id} lên ${data.request.quantity} (phí tăng: ${money(data.fee)})`,
      });
      setHistoryState({ request: data.request, history: data.history });
      setIncreaseTarget(null);
      setIssueTarget(null);
      setNewQuantityInput("");
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setSubmitting(false);
    }
  }

  async function handleViewHistory(request) {
    try {
      const data = await fetchRequestHistory(request.id);
      setHistoryState({ request, history: data.history });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openIssuePanel(request) {
    setIncreaseTarget(null);
    setIssueTarget(request);
    setDeliveryTypeInput("PICKUP");
  }

  async function handleIssueSubmit(event) {
    event.preventDefault();
    if (!issueTarget || submitting) return;
    setSubmitting(true);
    try {
      const data = await issueRequest(issueTarget.id, deliveryTypeInput);
      const issued = data.request;
      setBanner({
        type: "ok",
        text: `Đã xuất kho yêu cầu #${issued.id} (${issued.deliveryType}) — Phí quản lý: ${money(
          issued.handlingFee
        )}, Phí giao: ${money(issued.deliveryFee)}, Tổng tiền: ${money(issued.totalAmount)}`,
      });
      setIssueTarget(null);
      setIncreaseTarget(null);
      await refreshList();
      if (reportMonth) {
        await loadReport(reportMonth);
      }
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div>
      <h1>StockRoom</h1>
      <div className="meta">Quản lý xuất kho vật tư · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Vật tư trong kho</h3>
        <table>
          <thead>
            <tr><th>ID</th><th>Vật tư</th><th>Loại</th><th>Quy cách</th><th>Đơn giá</th><th>Tồn kho</th></tr>
          </thead>
          <tbody>
            {materials.map((material) => (
              <tr key={material.id}>
                <td>{material.id}</td>
                <td>{material.name}</td>
                <td>{CATEGORY_LABELS[material.category] || material.category}</td>
                <td>{material.packSize} {material.unit}</td>
                <td>{money(material.unitPrice)}</td>
                <td>{material.stockQuantity} {material.unit}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="card">
        <h3>Tạo yêu cầu xuất kho</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.materialId} onChange={(e) => setForm({ ...form, materialId: e.target.value })}>
            {materials.map((material) => (
              <option key={material.id} value={material.id}>
                {material.name} (quy cách {material.packSize})
              </option>
            ))}
          </select>
          <input
            placeholder="Phòng ban"
            maxLength={100}
            value={form.departmentName}
            onChange={(e) => setForm({ ...form, departmentName: e.target.value })}
          />
          <span />
          <label>
            Ngày cần <input type="date" value={form.neededDate} onChange={(e) => setForm({ ...form, neededDate: e.target.value })} />
          </label>
          <label>
            Số lượng <input type="number" min="1" value={form.quantity} onChange={(e) => setForm({ ...form, quantity: e.target.value })} />
          </label>
          <button type="submit" disabled={submitting}>Tạo yêu cầu</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <input
            type="month"
            aria-label="Lọc theo tháng cần"
            value={filters.month}
            onChange={(e) => changeFilter("month", e.target.value)}
          />
          {(filters.status || filters.month) && (
            <button
              type="button"
              className="secondary"
              onClick={() => {
                const cleared = { status: "", month: "" };
                setFilters(cleared);
                refreshList(cleared);
              }}
            >
              Xoá lọc
            </button>
          )}
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Vật tư</th><th>Phòng ban</th><th>Ngày cần</th><th>Số lượng</th><th>Tiền hàng</th><th>Trạng thái</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {requests.map((request) => (
              <tr key={request.id}>
                <td>{request.id}</td>
                <td>{request.material?.name}</td>
                <td>{request.departmentName}</td>
                <td>{request.neededDate}</td>
                <td>{request.quantity}</td>
                <td>
                  <div>{money(request.baseAmount + request.addedAmount)}</div>
                  {request.status === "ISSUED" && (
                    <div className="muted">
                      Tổng: {money(request.totalAmount)} ({request.deliveryType}, QL: {money(request.handlingFee)},
                      Giao: {money(request.deliveryFee)}, xuất: {request.issuedDate})
                    </div>
                  )}
                </td>
                <td>{STATUS_LABELS[request.status] || request.status}</td>
                <td>
                  <div className="action-group">
                    {request.status === "PENDING" && (
                      <button type="button" className="small" disabled={submitting} onClick={() => handleApprove(request.id)}>
                        Duyệt
                      </button>
                    )}
                    {(request.status === "PENDING" || request.status === "APPROVED") && (
                      <button
                        type="button"
                        className="small secondary"
                        onClick={() => openIncreasePanel(request)}
                      >
                        Tăng SL ({request.modifyCount}/3)
                      </button>
                    )}
                    {request.status === "APPROVED" && (
                      <button type="button" className="small" onClick={() => openIssuePanel(request)}>
                        Xuất kho
                      </button>
                    )}
                    <button
                      type="button"
                      className="small secondary"
                      onClick={() => handleViewHistory(request)}
                    >
                      Lịch sử
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>

        {issueTarget && (
          <div className="subpanel">
            <div className="subpanel-header">
              <strong>
                Xuất kho yêu cầu #{issueTarget.id} — {issueTarget.material?.name} (SL: {issueTarget.quantity}, Tạm
                tính: {money(issueTarget.baseAmount + issueTarget.addedAmount)})
              </strong>
              <button type="button" className="small secondary" onClick={() => setIssueTarget(null)}>
                Đóng
              </button>
            </div>
            <form className="inline-form" onSubmit={handleIssueSubmit}>
              <label>
                Cách giao{" "}
                <select value={deliveryTypeInput} onChange={(e) => setDeliveryTypeInput(e.target.value)}>
                  <option value="PICKUP">PICKUP (Tự nhận tại kho — 0 VND)</option>
                  <option value="DOOR">DOOR (Giao tận phòng ban — 30.000 VND, miễn phí từ 1.500.000)</option>
                </select>
              </label>
              <button type="submit" disabled={submitting}>Xác nhận xuất kho</button>
            </form>
          </div>
        )}

        {increaseTarget && (
          <div className="subpanel">
            <div className="subpanel-header">
              <strong>
                Tăng số lượng yêu cầu #{increaseTarget.id} — {increaseTarget.material?.name} (hiện tại:{" "}
                {increaseTarget.quantity}, quy cách: {increaseTarget.material?.packSize}, đã tăng:{" "}
                {increaseTarget.modifyCount}/3)
              </strong>
              <button type="button" className="small secondary" onClick={() => setIncreaseTarget(null)}>
                Đóng
              </button>
            </div>
            <form className="inline-form" onSubmit={handleIncreaseSubmit}>
              <label>
                Số lượng mới{" "}
                <input
                  type="number"
                  min={increaseTarget.quantity + 1}
                  value={newQuantityInput}
                  onChange={(e) => setNewQuantityInput(e.target.value)}
                />
              </label>
              <button type="submit" disabled={submitting}>Xác nhận tăng</button>
            </form>
          </div>
        )}

        {historyState && (
          <div className="subpanel">
            <div className="subpanel-header">
              <strong>
                Lịch sử tăng số lượng yêu cầu #{historyState.request.id} — {historyState.request.material?.name} (tổng
                số lần tăng: {historyState.request.modifyCount}, tổng tiền tăng:{" "}
                {money(historyState.request.addedAmount)})
              </strong>
              <button type="button" className="small secondary" onClick={() => setHistoryState(null)}>
                Đóng
              </button>
            </div>
            {historyState.history.length === 0 ? (
              <div className="muted">Chưa có bản ghi lịch sử tăng số lượng nào trong bảng lịch sử.</div>
            ) : (
              <table>
                <thead>
                  <tr>
                    <th>Lần</th><th>SL cũ</th><th>SL mới</th><th>Số thêm</th><th>Phí tăng</th><th>Ngày thực hiện</th>
                  </tr>
                </thead>
                <tbody>
                  {historyState.history.map((item, idx) => (
                    <tr key={item.id}>
                      <td>{idx + 1}</td>
                      <td>{item.oldQuantity}</td>
                      <td>{item.newQuantity}</td>
                      <td>+{item.addedQuantity}</td>
                      <td>{money(item.fee)}</td>
                      <td>{item.createdDate}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        )}
      </div>

      <div className="card">
        <h3>Báo cáo xuất kho theo tháng</h3>
        <div className="filter-row">
          <input
            type="month"
            aria-label="Tháng báo cáo"
            value={reportMonth}
            onChange={(e) => setReportMonth(e.target.value)}
          />
          <button type="button" onClick={() => loadReport(reportMonth)}>
            Xem báo cáo
          </button>
        </div>
        {monthlyReport && (
          <table>
            <thead>
              <tr>
                <th>Loại vật tư</th><th>Số yêu cầu đã xuất</th><th>Tổng số lượng đã xuất</th><th>Tổng tiền</th>
              </tr>
            </thead>
            <tbody>
              {monthlyReport.categories.map((row) => (
                <tr key={row.category}>
                  <td>{CATEGORY_LABELS[row.category] || row.category} ({row.category})</td>
                  <td>{row.requestCount}</td>
                  <td>{row.totalQuantity}</td>
                  <td>{money(row.totalAmount)}</td>
                </tr>
              ))}
              <tr>
                <td><strong>Tổng cộng tháng {monthlyReport.month}</strong></td>
                <td><strong>{monthlyReport.totalRequests}</strong></td>
                <td>—</td>
                <td><strong>{money(monthlyReport.totalAmount)}</strong></td>
              </tr>
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
