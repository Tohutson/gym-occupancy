import { render, screen } from "@testing-library/react";
import "@testing-library/jest-dom";
import OccupancyChart from "./OccupancyChart";

jest.mock("recharts", () => ({
  Area: () => <div data-testid="area" />,
  CartesianGrid: () => null,
  ComposedChart: ({ children }) => <div data-testid="chart">{children}</div>,
  Line: ({ dataKey, dot, data }) => (
    <div data-testid={`line-${dataKey}`} data-dot-radius={dot?.r ?? "none"} data-points={JSON.stringify(data)} />
  ),
  ResponsiveContainer: ({ children }) => <div data-testid="responsive-container">{children}</div>,
  Tooltip: () => null,
  XAxis: ({ domain }) => <div data-testid="x-axis" data-domain={JSON.stringify(domain)} />,
  YAxis: () => null,
}));

function dashboard(measurements) {
  return {
    range: "HOURS_24",
    timezone: "America/New_York",
    facility: { capacity: 200 },
    measurements,
    typicalDay: [],
  };
}

test("renders one stored measurement as a visible point", () => {
  render(<OccupancyChart dashboard={dashboard([
    { time: "2026-08-24T10:00:00Z", count: 12 },
  ])} />);

  expect(screen.getByTestId("responsive-container")).toBeInTheDocument();
  expect(screen.getByTestId("line-count")).toHaveAttribute("data-dot-radius", "3");
});

test("renders the measured series for multiple stored measurements", () => {
  render(<OccupancyChart dashboard={dashboard([
    { time: "2026-08-24T10:00:00Z", count: 12 },
    { time: "2026-08-24T10:05:00Z", count: 18 },
  ])} />);

  expect(screen.getByTestId("chart")).toBeInTheDocument();
  expect(screen.getByTestId("line-count")).toBeInTheDocument();
});

test("renders an empty state when no valid measurements exist", () => {
  render(<OccupancyChart dashboard={dashboard([])} />);

  expect(screen.getByText("No measurements exist in this time range.")).toBeInTheDocument();
  expect(screen.queryByTestId("chart")).not.toBeInTheDocument();
});

test("shows the entire typical day without measurements and fixes the Today bounds", () => {
  const value = {
    ...dashboard([]),
    range: "TODAY",
    chartStart: "2026-08-24T10:00:00Z",
    chartEnd: "2026-08-25T03:00:00Z",
    typicalDay: [
      { time: "2026-08-24T10:00:00Z", average: 10, lowerQuartile: 5, upperQuartile: 15 },
      { time: "2026-08-25T03:00:00Z", average: 20, lowerQuartile: 15, upperQuartile: 25 },
    ],
  };
  render(<OccupancyChart dashboard={value} />);
  expect(screen.getByTestId("chart")).toBeInTheDocument();
  expect(JSON.parse(screen.getByTestId("x-axis").dataset.domain)).toEqual([
    Date.parse(value.chartStart), Date.parse(value.chartEnd),
  ]);
  expect(JSON.parse(screen.getByTestId("line-expected").dataset.points)).toHaveLength(2);
});
