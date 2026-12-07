import { expect, test } from "vitest";
import { floorReading } from "./facilities";

test.each([
  [0, "0%", "quiet"], [49, "49%", "quiet"], [50, "50%", "moderate"],
  [74, "74%", "moderate"], [74.5, "75%", "busy"], [112, "112%", "busy"],
])("uses the same rounded percentage in the label and color for %s", (percent, label, tone) => {
  expect(floorReading({ status: "OPEN", percentOfCapacity: percent }, false)).toEqual({ label, tone });
});

test.each([
  ["STALE", "Stale", "stale"], ["CLOSED", "Closed", "closed"],
  ["MISSING", "No data", "missing"], ["UNKNOWN_CAPACITY", "No capacity", "unknown"],
])("uses a neutral state for %s", (status, label, tone) => {
  expect(floorReading({ status }, false)).toEqual({ label, tone });
});
