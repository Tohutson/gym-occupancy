# Occupancy Calculations

The app uses the configured facility time zone for local dates and times. The default is `America/New_York`.

## Whole-gym and floor charts

For each elapsed five-minute point, the whole-gym chart uses the latest source reading at or before that point for each floor. The app uses zero for a closed floor if its reading is within the age limit. For an open floor, it uses a count within the age limit regardless of capacity. The total is unavailable if a floor has no reading or its reading exceeds the age limit.

Forecasts use 30-minute points. For each floor and each point, the app takes at most one sample from each past date with the same weekday. Closed floors contribute zero.

The whole-gym forecast uses up to 16 weeks of history. It uses the nearest reading up to 60 minutes before or after each point. If two readings are equally near, it uses the earlier reading.

The floor chart uses the latest reading at or before each point. It uses the configured lookback and age limit. The defaults are 56 days and 30 minutes.

The app calculates the floor mean if there are sufficient sample dates. The default minimum is three dates. The whole-gym forecast adds the floor means if all floors have a mean for that time. Each floor can use different sample dates. If the chart has no forecast, the dashboard shows which floors need more history at the time with the best coverage.

The whole-gym chart connects forecast points up to 30 minutes apart. The floor chart connects forecast points up to 60 minutes apart.

## Live floor colors

The app calculates a mean of all open readings from the full day on past dates with the current local weekday. It uses the configured lookback and minimum number of dates. The floor color shows how the latest count compares with this weekday mean. See the [dashboard color key](dashboard.md#overview).

## Individual facility API

The [individual facility API](dashboard-api.md#individual-facility-api) groups open readings from matching weekdays into local 30-minute periods. It calculates a mean and two quartiles for each period with sufficient sample dates.

The current comparison uses the period of the latest source reading. The comparison gives `INSUFFICIENT_DATA` if the latest reading is closed. It gives the same result if the number of sample dates is below the minimum.

The comparison spread is the largest of four persons, 15% of the mean, and the difference between the two quartiles.

| Difference from the mean | Comparison |
| --- | --- |
| At most one spread | About normal |
| More than one spread and less than two | Quieter or busier than usual |
| Two spreads or more | Much quieter or much busier than usual |

The API selects up to three 30-minute visit periods with the lowest expected counts. Each period starts at or after the request time. Each period also starts at or after 6 a.m. and ends at or before 11 p.m. If counts are equal, the API selects the period with the earlier start time. It returns the periods from earliest to latest.
