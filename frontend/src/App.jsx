import { useEffect, useState } from "react";
import "./App.css";
import OccupancyChart from "./OccupancyChart";
import { fetchDashboard, fetchFacilities } from "./api/facilities";
import { comparisonTone, formatRelativeAge } from "./dashboardUtils";

const RANGES = [
  ["today", "Today"],
  ["24h", "24 hours"],
  ["7d", "7 days"],
];
const REFRESH_INTERVAL_MS = 5 * 60 * 1000;

function formatNumber(value) {
  return value == null ? "—" : Math.round(value).toLocaleString();
}

function formatTime(value, timezone) {
  if (!value) return "—";
  return new Intl.DateTimeFormat("en-US", {
    timeZone: timezone,
    hour: "numeric",
    minute: "2-digit",
  }).format(new Date(value));
}

function formatWeekday(value, timezone) {
  return new Intl.DateTimeFormat("en-US", {
    timeZone: timezone,
    weekday: "long",
  }).format(new Date(value));
}

function App() {
  const [facilities, setFacilities] = useState(null);
  const [facilityId, setFacilityId] = useState("");
  const [range, setRange] = useState("today");
  const [error, setError] = useState("");

  useEffect(() => {
    const controller = new AbortController();
    fetchFacilities(controller.signal)
      .then((items) => {
        if (controller.signal.aborted) return;
        setFacilities(items);
        setFacilityId(items[0]?.id ?? "");
      })
      .catch((requestError) => {
        if (!controller.signal.aborted) setError(requestError.message);
      });
    return () => controller.abort();
  }, []);

  if (error) return <main className="app-shell"><LoadError message={error} /></main>;
  if (!facilities) return <main className="app-shell"><Loading /></main>;
  if (!facilities.length) {
    return <main className="app-shell"><div className="empty-state">No facility measurements are available.</div></main>;
  }

  return (
    <main className="app-shell">
      <header className="topbar">
        <div>
          <p className="eyebrow">Campus recreation</p>
          <h1>Gym occupancy</h1>
        </div>
        <label className="facility-control">
          <span>Facility</span>
          <select value={facilityId} onChange={(event) => setFacilityId(event.target.value)}>
            {facilities.map((facility) => (
              <option key={facility.id} value={facility.id}>{facility.locationName}</option>
            ))}
          </select>
        </label>
      </header>
      <Dashboard
        key={facilityId}
        facilityId={facilityId}
        range={range}
        setRange={setRange}
      />
    </main>
  );
}

function Loading() {
  return <div className="loading-state" role="status">Loading occupancy data…</div>;
}

function LoadError({ message }) {
  return (
    <div className="error-state" role="alert">
      <h2>Occupancy data is unavailable</h2>
      <p>{message}</p>
      <button onClick={() => window.location.reload()}>Try again</button>
    </div>
  );
}

function Dashboard({ facilityId, range, setRange }) {
  const [response, setResponse] = useState(null);
  const dashboard = response?.data;
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    const controller = new AbortController();
    let requestPending = false;

    async function load(background = false) {
      if (requestPending) return;
      requestPending = true;
      setError("");
      setRefreshing(background);
      try {
        const data = await fetchDashboard(facilityId, range, controller.signal);
        if (!controller.signal.aborted) setResponse({ data, range });
      } catch (requestError) {
        if (!controller.signal.aborted) setError(requestError.message);
      } finally {
        requestPending = false;
        if (!controller.signal.aborted) setRefreshing(false);
      }
    }

    load();
    const interval = window.setInterval(() => load(true), REFRESH_INTERVAL_MS);
    return () => {
      controller.abort();
      window.clearInterval(interval);
    };
  }, [facilityId, range]);

  if (error && !dashboard) return <LoadError message={error} />;
  if (!dashboard) return <Loading />;

  const tone = comparisonTone(dashboard.comparison.level);
  const expected = dashboard.comparison.expectedCount;

  return (
    <>
      <section className="current-section" aria-labelledby="current-heading">
        <div className="current-copy">
          <p id="current-heading" className="section-label">Right now</p>
          <div className="occupancy-value">
            <strong>{dashboard.current.closed ? "Closed" : dashboard.current.count}</strong>
            {!dashboard.current.closed && <span>of {dashboard.facility.capacity}</span>}
          </div>
          {!dashboard.current.closed && (
            <div className="capacity-track" aria-label={`${Math.round(dashboard.current.percentOfCapacity)} percent occupied`}>
              <span style={{ width: `${Math.min(100, dashboard.current.percentOfCapacity)}%` }} />
            </div>
          )}
          {!dashboard.current.closed && (
            <div className={`comparison comparison--${tone}`}>
              <strong>{dashboard.comparison.label}</strong>
              {expected != null && <span>Typical now: about {Math.round(expected)}</span>}
            </div>
          )}
          <p className={`freshness ${dashboard.freshness.stale ? "freshness--stale" : ""}`}>
            {dashboard.freshness.stale ? "Data may be stale" : "Updated"} {formatRelativeAge(dashboard.freshness.ageSeconds)}
            {refreshing && " · Refreshing"}
          </p>
        </div>

        <div className="current-context">
          <p>Today at a glance</p>
          <dl className="summary-list">
            <div><dt>Low</dt><dd>{formatNumber(dashboard.today.minimum)}</dd></div>
            <div><dt>Average</dt><dd>{formatNumber(dashboard.today.average)}</dd></div>
            <div><dt>Peak</dt><dd>{formatNumber(dashboard.today.maximum)}</dd></div>
          </dl>
          {dashboard.today.peakAt && (
            <p className="peak-time">Today’s peak was at {formatTime(dashboard.today.peakAt, dashboard.timezone)}.</p>
          )}
        </div>
      </section>

      {error && <div className="inline-error" role="status">Refresh failed: {error}. Showing the last response.</div>}

      <section className="chart-section" aria-labelledby="trend-heading">
        <div className="section-heading-row">
          <div>
            <p className="section-label">Occupancy trend</p>
            <h2 id="trend-heading">{dashboard.facility.locationName}</h2>
          </div>
          <div className="range-control" aria-label="Chart time range">
            {RANGES.map(([value, label]) => (
              <button
                key={value}
                className={range === value ? "active" : ""}
                onClick={() => setRange(value)}
                aria-pressed={range === value}
              >{label}</button>
            ))}
          </div>
        </div>
        {response.range !== range && !error && <p role="status">Loading chart range…</p>}
        <OccupancyChart dashboard={dashboard} />
        <div className="chart-legend">
          <span><i className="legend-line legend-line--actual" />Measured</span>
          {dashboard.range === "TODAY" && <span><i className="legend-line legend-line--typical" />Typical {formatWeekday(dashboard.generatedAt, dashboard.timezone)} and usual range</span>}
        </div>
      </section>

      <section className="visit-section" aria-labelledby="visit-heading">
        <div>
          <p className="section-label">Plan a visit</p>
          <h2 id="visit-heading">Quieter times today</h2>
          <p>Up to three upcoming 30-minute periods between 6 am and 11 pm, based on historical occupancy for this weekday.</p>
        </div>
        {dashboard.recommendedVisitWindows.length ? (
          <ol className="visit-times">
            {dashboard.recommendedVisitWindows.map((visitWindow) => (
              <li key={visitWindow.start}>
                <strong>{formatTime(visitWindow.start, dashboard.timezone)}</strong>
                <span>about {Math.round(visitWindow.expectedCount)} people</span>
              </li>
            ))}
          </ol>
        ) : (
          <p className="insufficient">No quiet times to suggest for the rest of today.</p>
        )}
      </section>
    </>
  );
}

export default App;
