import { useCallback } from "react";
import { fetchFloorTrend } from "../api/dashboard";
import OccupancyChart from "./OccupancyChart";
import RequestError from "./RequestError";
import { floorName } from "./facilities";
import { trendLink, WEEKDAYS } from "./route";
import { useDashboardRequest } from "./useDashboardRequest";

function SelectedTrend({ facilityId, name, weekday }) {
  const request = useCallback(
    (signal) => fetchFloorTrend(facilityId, weekday, signal),
    [facilityId, weekday],
  );
  const { data, failed, retry } = useDashboardRequest(request);
  if (failed) return <RequestError onRetry={retry}>The floor trend could not be loaded.</RequestError>;
  if (!data) return <p className="loading-state" role="status">Loading floor trend…</p>;
  return (
    <OccupancyChart data={data} emptyMessage={`There isn’t enough history to show a ${weekday} trend for ${name}.`} />
  );
}

export default function FloorTrends({ floors, facilityId, weekday }) {
  const floor = floors.find((item) => item.facilityId === facilityId) ?? floors[0];
  if (!floor) return <p className="notice" role="status">Floor trends will be available once floor readings are reported.</p>;
  const name = floorName(floor);

  return (
    <section className="chart-panel trend-panel" aria-labelledby="floor-trend-heading">
      <header className="trend-header">
        <div>
          <h2 id="floor-trend-heading">{name} on {weekday}s</h2>
          <p>Expected people based on past {weekday}s.</p>
        </div>
        <div className="trend-controls">
          <div className="trend-field">
            <label htmlFor="trend-floor">Floor or area</label>
            <select
              id="trend-floor"
              value={floor.facilityId}
              onChange={(event) => { window.location.hash = trendLink(event.target.value, weekday); }}
            >
              {floors.map((item) => (
                <option key={item.facilityId} value={item.facilityId}>{floorName(item)}</option>
              ))}
            </select>
          </div>
          <div className="trend-field">
            <label htmlFor="trend-weekday">Day of week</label>
            <select
              id="trend-weekday"
              value={weekday}
              onChange={(event) => { window.location.hash = trendLink(floor.facilityId, event.target.value); }}
            >
              {WEEKDAYS.map((day) => <option key={day}>{day}</option>)}
            </select>
          </div>
        </div>
      </header>
      <SelectedTrend
        key={trendLink(floor.facilityId, weekday)}
        facilityId={floor.facilityId}
        name={name}
        weekday={weekday}
      />
    </section>
  );
}
