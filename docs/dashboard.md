# Dashboard

## Overview

**Whole gym** shows the measured total and the forecast from 6 a.m. to 11 p.m. in the facility time zone. The line has a break where data is unavailable.

**Right now** shows occupancy by floor in a diagram of the building. Floor 5 has one block each for **Lap Pool**, **Spa**, and **Open Swim**. Select a floor or aquatics area with a link to open its trend for the current local weekday.

| Display | Status |
| --- | --- |
| Green | Below 50% of capacity. |
| Amber | From 50% to 74% of capacity. |
| Red | At or above 75% of capacity. |
| Gray | Closed. |
| Stripes | The reading exceeds the age limit, or the capacity is unknown. |
| Dark | No reading is available. |

The colors use the rounded capacity percentage. The dashboard sends a request for new data at five-minute intervals. If a request fails, the dashboard keeps the last chart and marks the live view unavailable. Select **Try again** to send the request again.

## Floor trends

1. Open **Floor trends**.
2. Select a **Floor or area**.
3. Select a **Day of week**.

The chart shows the forecast for the selected floor or area and weekday. Each aquatics area has its own trend. A **Floor 5** trend is also available if the source reports that ID or the ID is in the configuration.

The URL contains the selected floor and weekday. Use the URL to share the view. If the number of sample dates is below the minimum, the dashboard shows a message without a forecast.

Select **Facility hours** for operating hours. See [occupancy calculations](occupancy-analysis.md) for the forecast rules.
