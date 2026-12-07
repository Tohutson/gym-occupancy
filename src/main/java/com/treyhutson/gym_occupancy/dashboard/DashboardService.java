package com.treyhutson.gym_occupancy.dashboard;

import com.treyhutson.gym_occupancy.dashboard.HistoricalAnalysis.BaselineBucket;
import com.treyhutson.gym_occupancy.config.OccupancyProperties;
import com.treyhutson.gym_occupancy.persistence.FacilityCount;
import com.treyhutson.gym_occupancy.persistence.FacilityCountRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;

@Service
public class DashboardService {
    static final int MAX_DASHBOARD_MEASUREMENTS = 2_500;
    private static final LocalTime DAY_START = LocalTime.of(6, 0);
    private static final LocalTime DAY_END = LocalTime.of(23, 0);
    private static final Duration VISIT_WINDOW_LENGTH = Duration.ofMinutes(30);

    private final FacilityCountRepository repository;
    private final HistoricalBaselineService baselineService;
    private final OccupancyProperties properties;
    private final Clock clock;

    public DashboardService(FacilityCountRepository repository, HistoricalBaselineService baselineService,
                            OccupancyProperties properties, Clock clock) {
        this.repository = repository;
        this.baselineService = baselineService;
        this.properties = properties;
        this.clock = clock;
    }

    public List<FacilityOption> facilities() {
        return repository.findLatestPerFacility().stream()
                .sorted(Comparator.comparing(FacilityCount::getLocationName))
                .map(value -> new FacilityOption(value.getFacilityId(), value.getFacilityName(), value.getLocationName(),
                        value.getTotalCapacity(), value.getLastUpdatedDateAndTime()))
                .toList();
    }

    public DashboardResponse dashboard(String facilityId, DashboardRange range) {
        if (facilityId == null || facilityId.isBlank()) {
            throw new IllegalArgumentException("facilityId is required");
        }
        if (facilityId.length() > 255) {
            throw new IllegalArgumentException("facilityId must be at most 255 characters");
        }
        if (facilityId.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("facilityId contains invalid characters");
        }
        if (range == null) {
            throw new IllegalArgumentException("range is required");
        }
        FacilityCount current = repository.findLatestForFacility(facilityId, PageRequest.of(0, 1)).stream()
                .findFirst()
                .orElseThrow(() -> new FacilityNotFoundException(facilityId));

        Instant now = clock.instant();
        ZonedDateTime localNow = now.atZone(properties.getSourceZone());
        LocalDate today = localNow.toLocalDate();
        Instant todayStart = today.atStartOfDay(localNow.getZone()).toInstant();
        Instant rangeStart = range.getDuration() == null ? todayStart : now.minus(range.getDuration());
        List<FacilityCount> measurements = boundedHistory(facilityId, rangeStart, now.plusSeconds(1));
        List<FacilityCount> todayMeasurements = range == DashboardRange.TODAY
                ? measurements
                : boundedHistory(facilityId, todayStart, now.plusSeconds(1));
        HistoricalAnalysis analysis = baselineService.analyze(current, today);

        long ageSeconds = Math.max(0, Duration.between(current.getRecordedAt(), now).getSeconds());
        double percent = current.getTotalCapacity() <= 0 ? 0 : current.getLastCount() * 100.0 / current.getTotalCapacity();

        return new DashboardResponse(
                now,
                properties.getSourceZone().getId(),
                range.name(),
                today.atTime(DAY_START).atZone(localNow.getZone()).toInstant(),
                today.atTime(DAY_END).atZone(localNow.getZone()).toInstant(),
                new DashboardResponse.Facility(current.getFacilityId(), current.getFacilityName(), current.getLocationName(), current.getTotalCapacity()),
                new DashboardResponse.CurrentOccupancy(current.getLastCount(), percent, current.isClosed(), current.getLastUpdatedDateAndTime()),
                analysis.comparison(),
                new DashboardResponse.Freshness(current.getRecordedAt(), ageSeconds, ageSeconds > properties.getStaleAfter().toSeconds()),
                summarize(todayMeasurements),
                measurements.stream().map(value -> new DashboardResponse.MeasurementPoint(value.getLastUpdatedDateAndTime(), value.getLastCount())).toList(),
                baselinePoints(today, analysis.baseline()),
                recommendedWindows(localNow, analysis.baseline()));
    }

    private List<FacilityCount> boundedHistory(String facilityId, Instant start, Instant end) {
        List<FacilityCount> newestFirst = repository.findRecentHistoryForFacility(
                facilityId, start, end, PageRequest.of(0, MAX_DASHBOARD_MEASUREMENTS));
        return newestFirst.stream()
                .sorted(Comparator.comparing(FacilityCount::getLastUpdatedDateAndTime))
                .toList();
    }

    private DashboardResponse.TodaySummary summarize(List<FacilityCount> measurements) {
        List<FacilityCount> openMeasurements = measurements.stream().filter(value -> !value.isClosed()).toList();
        if (openMeasurements.isEmpty()) {
            return new DashboardResponse.TodaySummary(null, null, null, null);
        }
        FacilityCount peak = openMeasurements.stream().max(Comparator.comparingInt(FacilityCount::getLastCount)).orElseThrow();
        int minimum = openMeasurements.stream().mapToInt(FacilityCount::getLastCount).min().orElse(0);
        double average = openMeasurements.stream().mapToInt(FacilityCount::getLastCount).average().orElse(0);
        return new DashboardResponse.TodaySummary(minimum, peak.getLastCount(), average, peak.getLastUpdatedDateAndTime());
    }

    private List<DashboardResponse.BaselinePoint> baselinePoints(LocalDate date, List<BaselineBucket> baseline) {
        return baseline.stream().map(bucket -> new DashboardResponse.BaselinePoint(
                date.atTime(bucket.start()).atZone(properties.getSourceZone()).toInstant(),
                bucket.average(), bucket.lowerQuartile(), bucket.upperQuartile(), bucket.sampleDays())).toList();
    }

    private List<DashboardResponse.VisitWindow> recommendedWindows(ZonedDateTime now, List<BaselineBucket> baseline) {
        Instant requestTime = now.toInstant();
        return baseline.stream()
                .filter(bucket -> !bucket.start().isBefore(DAY_START) && bucket.start().isBefore(DAY_END))
                .map(bucket -> {
                    Instant start = now.toLocalDate().atTime(bucket.start()).atZone(now.getZone()).toInstant();
                    return new DashboardResponse.VisitWindow(start, start.plus(VISIT_WINDOW_LENGTH), bucket.average());
                })
                .filter(window -> !window.start().isBefore(requestTime))
                .sorted(Comparator.comparingDouble(DashboardResponse.VisitWindow::expectedCount)
                        .thenComparing(DashboardResponse.VisitWindow::start))
                .limit(3)
                .sorted(Comparator.comparing(DashboardResponse.VisitWindow::start))
                .toList();
    }
}
