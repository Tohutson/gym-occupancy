import { expect, test } from "vitest";
import { formatWeekday } from "./format";

test("uses Pittsburgh's weekday near midnight UTC", () => {
  expect(formatWeekday("2026-12-08T01:00:00Z", "America/New_York")).toBe("Monday");
});
