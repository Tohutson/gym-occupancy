import { useEffect, useRef } from "react";
import { fetchGymOverview } from "./api/dashboard";
import FloorTrends from "./dashboard/FloorTrends";
import Overview from "./dashboard/Overview";
import RequestError from "./dashboard/RequestError";
import { formatWeekday } from "./dashboard/format";
import { useDashboardRoute } from "./dashboard/route";
import { REFRESH_INTERVAL_MS, useDashboardRequest } from "./dashboard/useDashboardRequest";
import "./App.css";

const HOURS_URL = "https://www.studentaffairs.pitt.edu/campus-recreation/campus-recreation-hours";

function DashboardContent({ route, data, failed, retry }) {
  if (!data) {
    return failed
      ? <RequestError onRetry={retry}>Occupancy data could not be loaded.</RequestError>
      : <p className="loading-state" role="status">Loading occupancy data…</p>;
  }

  const today = formatWeekday(data.generatedAt, data.timezone);
  return route.showTrends
    ? <FloorTrends floors={data.floors} facilityId={route.facilityId} weekday={route.weekday ?? today} />
    : <Overview data={data} weekday={today} refreshFailed={failed} onRetry={retry} />;
}

export default function App() {
  const route = useDashboardRoute();
  const { showTrends } = route;
  const previousView = useRef(showTrends);
  const main = useRef(null);
  const overview = useDashboardRequest(fetchGymOverview, REFRESH_INTERVAL_MS);

  useEffect(() => {
    if (previousView.current === showTrends) return;
    previousView.current = showTrends;
    main.current.focus();
  }, [showTrends]);

  return (
    <>
      <a className="skip-link" href="#main-content" onClick={(event) => {
        event.preventDefault();
        main.current.focus();
      }}>Skip to content</a>
      <header className="site-header">
        <div className="frame masthead">
          <a className="brand" href="#overview">
            <span className="brand-icon" aria-hidden="true"><i /><i /><i /></span>
            <span>Rec Center <strong>Occupancy</strong></span>
          </a>
          <nav aria-label="Dashboard views">
            <a href="#overview" aria-current={!showTrends ? "page" : undefined}>Overview</a>
            <a href="#trends" aria-current={showTrends ? "page" : undefined}>Floor trends</a>
          </nav>
        </div>
      </header>
      <main id="main-content" tabIndex={-1} ref={main}>
        <header className="page-heading">
          <div className="frame page-heading-content">
            <div>
              <p className="campus">University of Pittsburgh · Campus Recreation</p>
              <h1>{showTrends ? "Floor Trends" : "Recreation & Wellness Center"}</h1>
            </div>
            <a className="hours-link" href={HOURS_URL}>Facility hours <span aria-hidden="true">↗</span></a>
          </div>
        </header>
        <div className="frame dashboard-content">
          <DashboardContent route={route} {...overview} />
        </div>
      </main>
      <footer className="site-footer">
        <div className="frame">
          <span>Independent occupancy tracker</span>
          <a href="https://www.studentaffairs.pitt.edu/campus-recreation">Pitt Campus Recreation <span aria-hidden="true">↗</span></a>
        </div>
      </footer>
    </>
  );
}
