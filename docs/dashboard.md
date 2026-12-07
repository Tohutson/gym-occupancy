# Dashboard

The dashboard is a single-page React application. It uses the dashboard API and refreshes the selected facility every five minutes.

## Information order

The page shows information in this order:

1. Current occupancy and capacity.
2. Historical comparison and data freshness.
3. Today's minimum, average, and peak occupancy.
4. The selected occupancy time range.
5. Quieter expected periods later today.

For open facilities with insufficient historical data, the page shows the API label. Closed facilities omit the live comparison. Today’s summary includes open readings since local midnight.

## Chart behavior

Use the range control to select Today, 24 hours, or 7 days.

The Today chart spans 6 a.m. to 11 p.m. in the source timezone. The [campus recreation schedule](https://www.studentaffairs.pitt.edu/campus-recreation/campus-recreation-hours) lists actual facility hours. The chart shows these series:

- The measured occupancy line with one visible marker per stored measurement.
- The typical weekday line.
- The historical lower-to-upper quartile range.

The 24-hour and 7-day views show measured occupancy only. The measured series includes raw readings recorded while closed. The chart inserts a break when two measurements are more than 75 minutes apart. The break prevents the chart from representing missing data as a continuous measurement.

The backend selects upcoming visit windows from the historical baseline for the local weekday. The frontend refreshes those results with the dashboard.

## Local development

The React development server proxies `/api` requests to `http://localhost:8080`.

1. Start the Spring Boot application.
2. Run `npm install` in `frontend`.
3. Run `npm start` in `frontend`.
4. Open `http://localhost:3000`.

Set `REACT_APP_API_BASE_URL` only when the frontend and API use different origins. Use the same origin in production when possible.
