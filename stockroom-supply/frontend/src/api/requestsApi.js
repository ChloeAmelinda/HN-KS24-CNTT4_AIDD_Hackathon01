async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchMaterials() {
  return parseResponse(await fetch("/api/materials"));
}

export async function fetchRequests({ status = "", month = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (month) params.set("month", month);
  const query = params.toString();
  return parseResponse(await fetch(`/api/requests${query ? `?${query}` : ""}`));
}

export async function createRequest(payload) {
  return parseResponse(
    await fetch("/api/requests", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function approveRequest(requestId) {
  return parseResponse(
    await fetch(`/api/requests/${encodeURIComponent(requestId)}/approve`, {
      method: "POST",
    })
  );
}

export async function increaseRequestQuantity(requestId, newQuantity) {
  return parseResponse(
    await fetch(`/api/requests/${encodeURIComponent(requestId)}/increase`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ newQuantity }),
    })
  );
}

export async function fetchRequestHistory(requestId) {
  return parseResponse(await fetch(`/api/requests/${encodeURIComponent(requestId)}/history`));
}

export async function issueRequest(requestId, deliveryType) {
  return parseResponse(
    await fetch(`/api/requests/${encodeURIComponent(requestId)}/issue`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ deliveryType }),
    })
  );
}

export async function fetchMonthlyReport(month) {
  const params = new URLSearchParams();
  if (month) params.set("month", month);
  return parseResponse(await fetch(`/api/reports/monthly?${params.toString()}`));
}
