const countFormatter = new Intl.NumberFormat("en-US");

export function formatTime(value, timezone) {
  return new Intl.DateTimeFormat("en-US", {
    timeZone: timezone,
    hour: "numeric",
    minute: "2-digit",
  }).format(new Date(value));
}

export function formatWeekday(value, timezone) {
  return new Intl.DateTimeFormat("en-US", { timeZone: timezone, weekday: "long" }).format(new Date(value));
}

export function formatDate(value, timezone) {
  return new Intl.DateTimeFormat("en-US", {
    timeZone: timezone,
    weekday: "long",
    month: "long",
    day: "numeric",
  }).format(new Date(value));
}

export function formatCount(value) {
  return countFormatter.format(Math.round(value));
}
