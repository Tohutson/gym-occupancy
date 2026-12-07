import { act, render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import App from "./App";
import { REFRESH_INTERVAL_MS } from "./dashboard/useDashboardRequest";

const chartStart = "2026-12-07T06:00:00-05:00";
const chartEnd = "2026-12-07T23:00:00-05:00";
const timezone = "America/New_York";
const measuredAt = "2026-12-07T09:05:00-05:00";

function floor(level, status, count, weekdayAverage) {
  return { facilityId: `RWC Floor ${level}`, status, count, weekdayAverage, measuredAt };
}

const overview = {
  chartStart, chartEnd, timezone, generatedAt: measuredAt,
  floors: [
    floor(9, "OPEN", 0, 10),
    floor(8, "OPEN", 55, 55),
    floor(7, "OPEN", 75, 60),
    floor(6, "STALE", null, null),
    floor(5, "CLOSED", null, null),
    { facilityId: "RWC Lap Pool", status: "OPEN", count: 9, weekdayAverage: 5, measuredAt },
    { facilityId: "RWC SPA", status: "STALE", measuredAt },
    { facilityId: "RWC Open Swim Area", status: "OPEN", count: 2, weekdayAverage: 6, measuredAt },
  ],
  measured: [{ time: measuredAt, totalCount: 0, unavailableFloorIds: [] }],
  predicted: [{ time: chartStart, expectedCount: 10, sampleDays: 3 }],
};

const emptyTrend = { chartStart, chartEnd, timezone, predicted: [] };
const response = (data) => ({ ok: true, json: async () => data });
const overviewUrl = "/api/dashboard/gym";
const initialTrend = "/api/dashboard/gym/floor-trend?facilityId=RWC+Floor+9&weekday=monday";
const fetchMock = vi.fn();

beforeEach(() => {
  window.history.replaceState(null, "", "/");
  fetchMock.mockReset();
  fetchMock.mockImplementation(async (url) => response(url === overviewUrl ? overview : emptyTrend));
  vi.stubGlobal("fetch", fetchMock);
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

test("shows today's total and each physical floor with readable status labels", async () => {
  render(<App />);

  expect(await screen.findByRole("heading", { name: "Whole gym" })).toBeVisible();
  expect(screen.getByText("Monday, December 7")).toBeVisible();
  expect(screen.getByText("people", { exact: true }).parentElement).toHaveTextContent(/^0people$/);
  expect(screen.getByText("Measured at 9:05 AM")).toBeVisible();
  expect(screen.getByText("Measured")).toBeVisible();
  expect(screen.getByText("Expected trend")).toBeVisible();

  const building = within(screen.getByRole("list", { name: /center floors/i }));
  expect(building.getAllByRole("listitem")).toHaveLength(9);
  expect(building.getByRole("link", { name: /Floor 9.*0 people.*Below average/ })).toHaveClass("floor-band--quiet");
  expect(building.getByRole("link", { name: /Floor 8.*55 people.*Near average/ })).toHaveClass("floor-band--moderate");
  expect(building.getByRole("link", { name: /Floor 7.*75 people.*Above average/ })).toHaveClass("floor-band--busy");
  expect(building.getByRole("link", { name: /Floor 6.*Stale/ })).toHaveClass("floor-band--stale");
  expect(building.getAllByText("Untracked")).toHaveLength(4);
});

test("divides Floor 5 into three areas and aligns Floors 4 through 6", async () => {
  render(<App />);

  const floorFiveBand = (await screen.findByText("Floor 5", { exact: true })).closest("li");
  const aquatics = within(floorFiveBand);
  expect(aquatics.getByRole("link", { name: /Lap Pool.*9 people.*Above average/ })).toHaveClass("floor-band--busy");
  expect(aquatics.getByRole("link", { name: /Spa.*Stale/ })).toHaveClass("floor-band--stale");
  expect(aquatics.getByRole("link", { name: /Open Swim.*2 people.*Below average/ })).toHaveClass("floor-band--quiet");

  for (const label of ["Floor 4", "Floor 6"]) {
    const band = screen.getByText(label, { exact: true }).closest("li");
    expect(band.style.getPropertyValue("--floor-offset"))
      .toBe(floorFiveBand.style.getPropertyValue("--floor-offset"));
    expect(band.style.getPropertyValue("--floor-width"))
      .toBe(floorFiveBand.style.getPropertyValue("--floor-width"));
  }
});

test.each([
  ["Lap Pool", "RWC+Lap+Pool"],
  ["Spa", "RWC+SPA"],
  ["Open Swim", "RWC+Open+Swim+Area"],
])("opens an independent weekday trend for %s", async (name, id) => {
  const user = userEvent.setup();
  render(<App />);
  await user.click(await screen.findByRole("link", { name: new RegExp(`${name}.*View trend`) }));

  expect(await screen.findByRole("heading", { name: `${name} on Mondays` })).toBeVisible();
  expect(screen.getByLabelText("Floor or area")).toHaveDisplayValue(name);
  expect(await screen.findByText(`There isn’t enough history to show a Monday trend for ${name}.`)).toBeVisible();
  expect(fetchMock).toHaveBeenLastCalledWith(
    `/api/dashboard/gym/floor-trend?facilityId=${id}&weekday=monday`, expect.any(Object),
  );
});

test("lists incomplete floors when the latest gym total is unavailable", async () => {
  fetchMock.mockResolvedValue(response({
    ...overview,
    measured: [{ time: measuredAt, totalCount: null, unavailableFloorIds: ["RWC Floor 6"] }],
  }));
  render(<App />);
  expect(await screen.findByText("Missing or stale: Floor 6")).toBeVisible();
  expect(screen.queryByText("people", { exact: true })).not.toBeInTheDocument();
});

test("explains missing forecast coverage even when measured totals are available", async () => {
  fetchMock.mockResolvedValue(response({
    ...overview,
    minimumSampleDays: 3,
    predicted: [
      { expectedCount: null, insufficientFloorIds: ["RWC Floor 6", "RWC SPA"] },
      { expectedCount: null, insufficientFloorIds: ["RWC SPA"] },
    ],
  }));
  render(<App />);
  expect(await screen.findByText(/at least 3 past Mondays.*need more history: Spa/)).toBeVisible();
  expect(screen.getByText("Measured at 9:05 AM")).toBeVisible();
});

test("opens trends from the cutaway and updates the selected weekday and floor", async () => {
  const user = userEvent.setup();
  render(<App />);
  await user.click(await screen.findByRole("link", { name: /Floor 9.*View trend/ }));

  expect(await screen.findByRole("heading", { name: "Floor 9 on Mondays" })).toBeVisible();
  expect(screen.getByRole("link", { name: "Floor trends" })).toHaveAttribute("aria-current", "page");
  expect(await screen.findByText(/enough history to show a Monday trend/)).toBeVisible();
  expect(fetchMock).toHaveBeenCalledWith(initialTrend, expect.any(Object));

  await user.selectOptions(screen.getByLabelText("Day of week"), "Saturday");
  await screen.findByRole("heading", { name: "Floor 9 on Saturdays" });
  await user.selectOptions(screen.getByLabelText("Floor or area"), "RWC Floor 8");
  expect(await screen.findByRole("heading", { name: "Floor 8 on Saturdays" })).toBeVisible();
  expect(fetchMock).toHaveBeenLastCalledWith(
    "/api/dashboard/gym/floor-trend?facilityId=RWC+Floor+8&weekday=saturday", expect.any(Object),
  );
  expect(window.location.hash).toBe("#trends?floor=RWC+Floor+8&day=Saturday");
});

test("draws a line and keeps both dots when floor forecasts are an hour apart", async () => {
  window.history.replaceState(null, "", "#trends?floor=RWC+Floor+9&day=Monday");
  fetchMock.mockImplementation(async (url) => response(url === overviewUrl ? overview : {
    ...emptyTrend,
    predicted: [
      { time: chartStart, expectedCount: 10, sampleDays: 3 },
      { time: "2026-12-07T06:30:00-05:00", expectedCount: null, sampleDays: 2 },
      { time: "2026-12-07T07:00:00-05:00", expectedCount: 30, sampleDays: 3 },
    ],
  }));
  render(<App />);

  const chart = await screen.findByRole("application", { name: "Expected floor occupancy" });
  expect(chart.querySelector('path[stroke-dasharray="7 5"]')).toHaveAttribute("d", expect.stringContaining("L"));
  expect(chart.querySelectorAll('circle[fill="#a76500"]')).toHaveLength(2);
});

test("loads a deep link and ignores an outdated trend response after changing floors", async () => {
  window.history.replaceState(null, "", "#trends?floor=RWC+Floor+9&day=Monday");
  let finishOldRequest;
  let oldSignal;
  fetchMock.mockImplementation((url, { signal }) => {
    if (url === initialTrend) {
      oldSignal = signal;
      return new Promise((resolve) => { finishOldRequest = resolve; });
    }
    return Promise.resolve(response(url === overviewUrl ? overview : emptyTrend));
  });

  const user = userEvent.setup();
  render(<App />);
  expect(await screen.findByText("Loading floor trend…")).toBeVisible();
  await user.selectOptions(screen.getByLabelText("Floor or area"), "RWC Floor 8");
  await screen.findByText(/enough history to show a Monday trend/);

  expect(oldSignal.aborted).toBe(true);
  await act(() => finishOldRequest(response({
    ...emptyTrend, predicted: [{ time: chartStart, expectedCount: 15, sampleDays: 4 }],
  })));
  expect(screen.getByText(/enough history to show a Monday trend/)).toBeVisible();
});

test("clears live coloring after a failed refresh and restores it after retry", async () => {
  vi.useFakeTimers();
  fetchMock.mockResolvedValueOnce(response(overview)).mockRejectedValueOnce(new Error("Network error"));

  await act(async () => render(<App />));
  expect(screen.getByRole("link", { name: /Floor 9.*Below average/ })).toHaveClass("floor-band--quiet");

  await act(() => vi.advanceTimersByTimeAsync(REFRESH_INTERVAL_MS));
  expect(screen.getByRole("alert")).toHaveTextContent("Live update failed");
  expect(screen.getByRole("link", { name: /Floor 9.*Refresh failed/ })).toHaveClass("floor-band--stale");

  await act(async () => screen.getByRole("button", { name: "Try again" }).click());
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  expect(screen.getByRole("link", { name: /Floor 9.*Below average/ })).toHaveClass("floor-band--quiet");
});
