import FloorCutaway from "./FloorCutaway";
import OccupancyChart from "./OccupancyChart";
import RequestError from "./RequestError";
import { floorName, unavailableReadings } from "./facilities";
import { formatCount, formatDate, formatTime } from "./format";

export default function Overview({ data, weekday, refreshFailed, onRetry }) {
  const latest = data.measured.at(-1);
  const names = new Map(data.floors.map((floor) => [floor.facilityId, floorName(floor)]));
  const total = latest?.totalCount;
  const measurementDescription = total != null
    ? `Measured at ${formatTime(latest.time, data.timezone)}`
    : unavailableReadings(latest?.unavailableFloorIds, names) ?? "No measured totals yet.";

  return (
    <>
      {refreshFailed && (
        <RequestError onRetry={onRetry}>Live update failed. The chart shows the last successful response.</RequestError>
      )}
      <div className="overview-grid">
        <section className="chart-panel" aria-labelledby="gym-chart">
          <header className="chart-header">
            <div>
              <h2 id="gym-chart">Whole gym</h2>
              <p>{formatDate(data.generatedAt, data.timezone)}</p>
            </div>
            {total != null && (
              <div className="latest-count">
                <strong>{formatCount(total)}</strong>
                <span>people</span>
              </div>
            )}
          </header>
          <p className="measurement-note">{measurementDescription}</p>
          <OccupancyChart
            data={data}
            names={names}
            showMeasured
            emptyMessage="No complete gym totals or expected counts are available yet."
          />
          <p className="chart-note">The expected trend averages past {weekday}s. Gaps in the measured line indicate incomplete floor data.</p>
        </section>
        <FloorCutaway
          floors={data.floors} weekday={weekday} timezone={data.timezone} refreshFailed={refreshFailed}
        />
      </div>
    </>
  );
}
