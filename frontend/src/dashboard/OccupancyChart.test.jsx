import { render, screen } from "@testing-library/react";
import { expect, test } from "vitest";
import OccupancyChart from "./OccupancyChart";

const chartStart = "2026-12-07T06:00:00-05:00";
const chartEnd = "2026-12-07T23:00:00-05:00";
const data = {
  timezone: "America/New_York", chartStart, chartEnd,
  measured: [{ time: chartStart, totalCount: 12, unavailableFloorIds: [] }],
  predicted: [
    { time: chartStart, expectedCount: 13, sampleDays: 4 },
    { time: "2026-12-07T06:30:00-05:00", expectedCount: 20, sampleDays: 4 },
  ],
};

test("renders the 6 AM–11 PM chart with a visible isolated measurement", () => {
  const { container } = render(<OccupancyChart data={data} showMeasured emptyMessage="No history" />);
  expect(screen.getByText("6 AM–11 PM · Pittsburgh time")).toBeVisible();
  expect(screen.getByText("6 AM", { exact: true })).toBeInTheDocument();
  expect(screen.getByText("11 PM", { exact: true })).toBeInTheDocument();
  expect(container.querySelector("circle[fill='#003594']")).toBeInTheDocument();
  expect(container.querySelector("path[stroke-dasharray='7 5']")).toBeInTheDocument();
});

test("renders expected occupancy alone in the trend view", () => {
  const { container } = render(<OccupancyChart data={{ ...data, measured: [] }} emptyMessage="No history" />);
  expect(screen.getByText("Expected trend")).toBeVisible();
  expect(screen.queryByText("Measured")).not.toBeInTheDocument();
  expect(container.querySelector("path[stroke-dasharray='7 5']")).toBeInTheDocument();
});

test("shows an empty state when no series has a usable reading", () => {
  render(<OccupancyChart data={{ ...data, measured: [], predicted: [] }} emptyMessage="No history" />);
  expect(screen.getByText("No history")).toBeVisible();
});
