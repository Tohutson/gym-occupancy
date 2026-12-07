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
    case "OPEN": {
      const percentage = Math.round(floor.percentOfCapacity);
      return {
        label: `${formatCount(percentage)}%`,
        tone: percentage >= 75 ? "busy" : percentage >= 50 ? "moderate" : "quiet",
      };
    }
    case "CLOSED": return { label: "Closed", tone: "closed" };
    case "STALE": return { label: "Stale", tone: "stale" };
    case "UNKNOWN_CAPACITY": return { label: "No capacity", tone: "unknown" };
    default: return { label: "No data", tone: "missing" };
  }
}
