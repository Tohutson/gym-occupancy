import { act, fireEvent, render, screen } from "@testing-library/react";
import "@testing-library/jest-dom";
import App from "./App";
import { fetchDashboard, fetchFacilities } from "./api/facilities";

jest.mock("./api/facilities");
jest.mock("./OccupancyChart", () => () => null);

function dashboard(locationName, closed = false) {
  return {
    generatedAt: "2026-08-25T12:00:00Z",
    range: "TODAY",
    timezone: "America/New_York",
    facility: { locationName, capacity: 100 },
    current: { count: 42, closed, measuredAt: "2026-08-25T03:00:00Z" },
    comparison: { level: "NORMAL", label: "About normal", expectedCount: 42 },
    freshness: { stale: false, ageSeconds: 30 },
    today: {},
    recommendedVisitWindows: [],
  };
}

test("drops the prior facility's data and ignores requests that finish after switching", async () => {
  fetchFacilities.mockResolvedValue([
    { id: "a", locationName: "Facility A" },
    { id: "b", locationName: "Facility B" },
    { id: "c", locationName: "Facility C" },
  ]);
  let finishB;
  let finishC;
  fetchDashboard.mockImplementation((id) => {
    if (id === "a") return Promise.resolve(dashboard("Facility A"));
    return new Promise((resolve) => {
      if (id === "b") finishB = resolve;
      if (id === "c") finishC = resolve;
    });
  });

  render(<App />);
  expect(await screen.findByRole("heading", { name: "Facility A" })).toBeInTheDocument();
  const selector = screen.getByRole("combobox", { name: "Facility" });
  fireEvent.change(selector, { target: { value: "b" } });

  expect(screen.getByRole("status")).toHaveTextContent("Loading occupancy data");
  expect(screen.queryByRole("heading", { name: "Facility A" })).not.toBeInTheDocument();

  fireEvent.change(selector, { target: { value: "c" } });
  await act(async () => finishC(dashboard("Facility C", true)));
  await act(async () => finishB(dashboard("Facility B")));

  expect(screen.getByRole("heading", { name: "Facility C" })).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Facility B" })).not.toBeInTheDocument();
  expect(screen.getByText("Closed")).toBeInTheDocument();
  expect(screen.queryByText("About normal")).not.toBeInTheDocument();
  expect(screen.getByText("Typical Tuesday and usual range")).toBeInTheDocument();
});

test("keeps the range control focused while loading a new range", async () => {
  fetchFacilities.mockResolvedValue([{ id: "a", locationName: "Facility A" }]);
  let finishRange;
  fetchDashboard.mockImplementation((id, range) => {
    if (range === "today") return Promise.resolve(dashboard("Facility A"));
    return new Promise((resolve) => { finishRange = resolve; });
  });

  render(<App />);
  const rangeButton = await screen.findByRole("button", { name: "7 days" });
  rangeButton.focus();
  fireEvent.click(rangeButton);

  expect(rangeButton).toHaveFocus();
  expect(screen.getByRole("status")).toHaveTextContent("Loading chart range");
  await act(async () => finishRange({ ...dashboard("Facility A"), range: "DAYS_7" }));

  expect(rangeButton).toHaveFocus();
  expect(screen.queryByRole("status")).not.toBeInTheDocument();
});
