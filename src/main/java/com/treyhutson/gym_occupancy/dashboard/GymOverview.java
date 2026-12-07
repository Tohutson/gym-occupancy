package com.treyhutson.gym_occupancy.dashboard;

import java.time.Instant;
import java.util.List;

public record GymOverview(
        Instant generatedAt,
        String timezone,
        Instant chartStart,
        Instant chartEnd,
        int minimumSampleDays,
        List<FloorOccupancy> floors,
        List<MeasuredPoint> measured,
        List<PredictedPoint> predicted
) {
    public enum FloorStatus {
        OPEN, CLOSED, STALE, MISSING, UNKNOWN_CAPACITY
    }

    public record FloorOccupancy(
            String facilityId,
            String name,
            FloorStatus status,
            Integer count,
            Integer capacity,
            Double percentOfCapacity,
            Instant measuredAt,
            Double weekdayAverage
    ) {}

    public record MeasuredPoint(Instant time, Long totalCount, List<String> unavailableFloorIds) {}

    public record PredictedPoint(Instant time, Double expectedCount, int sampleDays, List<String> insufficientFloorIds) {}
}
