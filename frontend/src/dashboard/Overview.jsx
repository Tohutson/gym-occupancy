import FloorCutaway from "./FloorCutaway";
import OccupancyChart from "./OccupancyChart";
import RequestError from "./RequestError";
import { floorName, unavailableReadings } from "./facilities";
import { formatCount, formatDate, formatTime } from "./format";

function forecastNote(predicted, minimumDays, weekday, names) {
  if (predicted.some((point) => point.expectedCount != null)) {
    return `The expected trend combines floor averages from past ${weekday}s.`;
  }
  const fewestMissing = predicted.reduce((fewest, { insufficientFloorIds: ids }) => (
    ids?.length > 0 && (fewest == null || ids.length < fewest.length) ? ids : fewest
  ), null);
  if (!fewestMissing) return "No whole-gym forecast is available yet.";
  const labels = fewestMissing.map((id) => names.get(id) ?? id).join(", ");
  const required = minimumDays ? `at least ${minimumDays} past ${weekday}s` : `enough past ${weekday}s`;
  return `The forecast needs readings for every floor at the same time of day on ${required}. Even at the time with the best coverage, these areas need more history: ${labels}.`;
}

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
          <p className="chart-note">{forecastNote(data.predicted, data.minimumSampleDays, weekday, names)}</p>
        </section>
        <FloorCutaway
          floors={data.floors} weekday={weekday} timezone={data.timezone} refreshFailed={refreshFailed}
        />
      </div>
    </>
  );
}
