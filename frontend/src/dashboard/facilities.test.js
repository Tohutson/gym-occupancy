import { expect, test } from "vitest";
import { floorReading } from "./facilities";

test.each([
  [84, "quiet", "Below average"], [85, "moderate", "Near average"],
  [115, "moderate", "Near average"], [116, "busy", "Above average"],
])("compares a live count of %s with the full weekday average", (count, tone, comparison) => {
  expect(floorReading({ status: "OPEN", count, weekdayAverage: 100 }, false))
    .toEqual({ label: `${count} people`, tone, comparison });
});

test.each([
  ["STALE", "Stale", "stale"], ["CLOSED", "Closed", "closed"],
  ["MISSING", "No data", "missing"],
])("uses a neutral state for %s", (status, label, tone) => {
  expect(floorReading({ status }, false)).toEqual({ label, tone });
});

test("compares open readings without capacity and accepts zero as a weekday average", () => {
  expect(floorReading({ status: "UNKNOWN_CAPACITY", count: 1, weekdayAverage: 0 })).toMatchObject({ tone: "busy" });
  expect(floorReading({ status: "OPEN", count: 10, weekdayAverage: null }))
    .toEqual({ label: "10 people", tone: "unknown", comparison: "No weekday average" });
});
