import { formatCount } from "./format";

export const AQUATICS_AREAS = [
  { facilityId: "RWC Lap Pool", name: "Lap Pool" },
  { facilityId: "RWC SPA", name: "Spa" },
  { facilityId: "RWC Open Swim Area", name: "Open Swim" },
];

export function floorNumber(facilityId) {
  const match = /^RWC Floor ([0-9]+)$/i.exec(facilityId);
  return match ? Number(match[1]) : null;
}

export function floorName(floor) {
  const area = AQUATICS_AREAS.find(({ facilityId }) => facilityId === floor.facilityId);
  if (area) return area.name;
  const number = floorNumber(floor.facilityId);
  return number == null ? floor.name : `Floor ${number}`;
}

export function unavailableReadings(facilityIds = [], names) {
  if (facilityIds.length === 0) return null;
  const labels = facilityIds.map((id) => names?.get(id) ?? id);
  return `Missing or stale: ${labels.join(", ")}`;
}

export function floorReading(floor, refreshFailed) {
  if (refreshFailed) return { label: "Refresh failed", tone: "stale" };
  switch (floor.status) {
    case "OPEN":
    case "UNKNOWN_CAPACITY": {
      const label = `${formatCount(floor.count)} people`;
      const average = floor.weekdayAverage;
      if (average == null) return { label, tone: "unknown", comparison: "No weekday average" };
      const difference = floor.count - average;
      const tolerance = average * 0.15;
      if (difference < -tolerance) return { label, tone: "quiet", comparison: "Below average" };
      if (difference > tolerance) return { label, tone: "busy", comparison: "Above average" };
      return { label, tone: "moderate", comparison: "Near average" };
    }
    case "CLOSED": return { label: "Closed", tone: "closed" };
    case "STALE": return { label: "Stale", tone: "stale" };
    default: return { label: "No data", tone: "missing" };
  }
}
