package com.treyhutson.gym_occupancy.dashboard;

import java.time.DayOfWeek;
import java.time.Instant;
import java.util.List;

public record FloorTrend(
        String facilityId,
        DayOfWeek weekday,
        String timezone,
        Instant chartStart,
        Instant chartEnd,
        List<GymOverview.PredictedPoint> predicted
) {}
