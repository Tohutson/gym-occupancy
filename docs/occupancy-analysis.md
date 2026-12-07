# Occupancy Calculations

The app uses the configured facility time zone for local dates and times. The default is `America/New_York`.

## Whole-gym and floor charts

For each elapsed five-minute point, the whole-gym chart uses the latest source reading at or before that point for each floor. The app uses zero for a closed floor if its reading is within the age limit. For an open floor, it uses a count within the age limit regardless of capacity. The total is unavailable if a floor has no reading or its reading exceeds the age limit.

Forecasts use 30-minute points. The app takes one sample at each local time from each matching weekday before today. A whole-gym sample requires a complete total. A floor sample requires a reading within the age limit for that floor. Closed floors contribute zero to both forecasts.

The app calculates the mean if there are sufficient sample dates. The defaults are a lookback of 56 days and a minimum of three dates. The chart joins adjacent forecast points that have estimates.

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
