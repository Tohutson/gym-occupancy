const API_BASE = (import.meta.env.VITE_API_BASE_URL || import.meta.env.REACT_APP_API_BASE_URL || "").replace(/\/$/, "");
const GYM_PATH = "/api/dashboard/gym";

async function request(path, signal) {
  const response = await fetch(`${API_BASE}${path}`, {
    signal,
    headers: { Accept: "application/json" },
  });
  if (!response.ok) {
    throw new Error(`Request failed with status ${response.status}`);
  }
  return response.json();
}

export function fetchGymOverview(signal) {
  return request(GYM_PATH, signal);
}

export function fetchFloorTrend(facilityId, weekday, signal) {
  const query = new URLSearchParams({ facilityId, weekday: weekday.toLowerCase() });
  return request(`${GYM_PATH}/floor-trend?${query}`, signal);
}
