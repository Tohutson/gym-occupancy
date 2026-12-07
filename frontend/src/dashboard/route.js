import { useSyncExternalStore } from "react";

export const WEEKDAYS = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"];

function subscribe(callback) {
  window.addEventListener("hashchange", callback);
  return () => window.removeEventListener("hashchange", callback);
}

function currentHash() {
  return window.location.hash;
}

export function useDashboardRoute() {
  const hash = useSyncExternalStore(subscribe, currentHash);
  const [view, query] = hash.slice(1).split("?", 2);
  const parameters = new URLSearchParams(query);
  const day = parameters.get("day")?.toLowerCase();

  return {
    showTrends: view === "trends",
    facilityId: parameters.get("floor"),
    weekday: WEEKDAYS.find((weekday) => weekday.toLowerCase() === day),
  };
}

export function trendLink(facilityId, weekday) {
  const query = new URLSearchParams({ floor: facilityId, day: weekday });
  return `#trends?${query}`;
}
