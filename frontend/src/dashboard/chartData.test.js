import { expect, test } from "vitest";
import { buildChartData } from "./chartData";

const MONDAY = "2026-12-07";

function at(time) {
  return `${MONDAY}T${time}:00-05:00`;
}

test("aligns five-minute totals and half-hour predictions without filling missing observations", () => {
  const points = buildChartData({
    chartStart: at("06:00"), chartEnd: at("07:00"),
    measured: [
      { time: at("06:05"), totalCount: 0, unavailableFloorIds: [] },
      { time: at("06:15"), totalCount: null, unavailableFloorIds: ["floor-2"] },
    ],
    predicted: [
      { time: at("06:00"), expectedCount: 10, sampleDays: 4 },
      { time: at("06:30"), expectedCount: 40, sampleDays: 3 },
      { time: at("07:00"), expectedCount: null, sampleDays: 0 },
    ],
  });

  expect(points).toHaveLength(13);
  expect(points[0]).toMatchObject({ totalCount: null, expectedCount: 10, sampleDays: 4 });
  expect(points[1]).toMatchObject({ totalCount: 0, expectedCount: 15, sampleDays: null });
  expect(points[3]).toMatchObject({ totalCount: null, unavailableFloorIds: ["floor-2"], expectedCount: 25 });
  expect(points[6]).toMatchObject({ expectedCount: 40, sampleDays: 3 });
  expect(points[7].expectedCount).toBeNull();
  expect(points.at(-1).timestamp).toBe(Date.parse(at("07:00")));
});

test("leaves a gap when an entire half-hour prediction is omitted", () => {
  const points = buildChartData({
    chartStart: at("06:00"), chartEnd: at("07:00"),
    predicted: [
      { time: at("06:00"), expectedCount: 10, sampleDays: 3 },
      { time: at("07:00"), expectedCount: 40, sampleDays: 3 },
    ],
  });

  expect(points.slice(1, -1).every(({ expectedCount }) => expectedCount === null)).toBe(true);
});

test("connects floor estimates an hour apart and leaves larger gaps", () => {
  const data = {
    chartStart: at("06:00"), chartEnd: at("08:30"),
    predicted: [
      { time: at("06:00"), expectedCount: 0, sampleDays: 3 },
      { time: at("06:30"), expectedCount: null, sampleDays: 2 },
      { time: at("07:00"), expectedCount: 40, sampleDays: 4 },
      { time: at("08:30"), expectedCount: 25, sampleDays: 3 },
    ],
  };
  const points = buildChartData(data, 60);
  expect(points[6]).toMatchObject({ expectedCount: 20, sampleDays: null });
  expect(points[12]).toMatchObject({ expectedCount: 40, sampleDays: 4 });
  expect(points.slice(13, -1).every(({ expectedCount }) => expectedCount === null)).toBe(true);
  expect(buildChartData(data)[6].expectedCount).toBeNull();
});
