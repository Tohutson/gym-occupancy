package com.treyhutson.gym_occupancy.dashboard;

import com.treyhutson.gym_occupancy.config.OccupancyProperties;
import com.treyhutson.gym_occupancy.dashboard.GymOverview.FloorOccupancy;
import com.treyhutson.gym_occupancy.dashboard.GymOverview.FloorStatus;
import com.treyhutson.gym_occupancy.dashboard.GymOverview.MeasuredPoint;
import com.treyhutson.gym_occupancy.dashboard.GymOverview.PredictedPoint;
import com.treyhutson.gym_occupancy.persistence.FacilityCount;
import com.treyhutson.gym_occupancy.persistence.FacilityCountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class GymDashboardService {
    private static final LocalTime CHART_START = LocalTime.of(6, 0);
    private static final LocalTime CHART_END = LocalTime.of(23, 0);
    private static final Duration MEASURED_INTERVAL = Duration.ofMinutes(5);
    private static final Duration PREDICTED_INTERVAL = Duration.ofMinutes(30);
    private static final Pattern RWC_FLOOR = Pattern.compile("RWC Floor ([0-9]{1,3})", Pattern.CASE_INSENSITIVE);
    private static final String FLOOR_5 = "RWC Floor 5";
    private static final List<String> AQUATICS_IDS = List.of("RWC Lap Pool", "RWC SPA", "RWC Open Swim Area");

    private final FacilityCountRepository repository;
    private final OccupancyProperties properties;
    private final Clock clock;

    public GymDashboardService(FacilityCountRepository repository, OccupancyProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    public GymOverview overview() {
        Instant now = clock.instant();
        LocalDate today = now.atZone(properties.getSourceZone()).toLocalDate();
        Map<String, FacilityCount> latest = latestReadings(now);
        List<String> floorIds = floorIds(latest);
        boolean hasAquatics = AQUATICS_IDS.stream().anyMatch(latest::containsKey);
        List<String> totalIds = floorIds.stream()
                .flatMap(id -> hasAquatics && FLOOR_5.equalsIgnoreCase(id) ? AQUATICS_IDS.stream() : Stream.of(id))
                .distinct()
                .toList();
        ChartBounds chart = chartBounds(today);

        return new GymOverview(now, properties.getSourceZone().getId(), chart.start(), chart.end(),
                Stream.concat(floorIds.stream(), AQUATICS_IDS.stream())
                        .distinct().map(id -> floorOccupancy(id, latest.get(id), now)).toList(),
                sampleDay(totalIds, today, now, MEASURED_INTERVAL),
                predict(totalIds, today, today.getDayOfWeek(), today));
    }

    public FloorTrend floorTrend(String facilityId, DayOfWeek weekday) {
        Instant now = clock.instant();
        if (!AQUATICS_IDS.contains(facilityId) && !floorIds(latestReadings(now)).contains(facilityId)) {
            throw new FacilityNotFoundException(facilityId);
        }
        LocalDate today = now.atZone(properties.getSourceZone()).toLocalDate();
        LocalDate chartDate = today.with(TemporalAdjusters.previousOrSame(weekday));
        ChartBounds chart = chartBounds(chartDate);

        return new FloorTrend(facilityId, weekday, properties.getSourceZone().getId(), chart.start(), chart.end(),
                predict(List.of(facilityId), today, weekday, chartDate));
    }

    private Map<String, FacilityCount> latestReadings(Instant now) {
        return repository.findLatestPerFacilityAt(now).stream()
                .collect(Collectors.toMap(FacilityCount::getFacilityId, Function.identity()));
    }

    private List<String> floorIds(Map<String, FacilityCount> latest) {
        List<String> configured = properties.getGymFloorIds().stream()
                .map(String::strip)
                .filter(id -> !id.isEmpty())
                .distinct()
                .toList();
        if (!configured.isEmpty()) {
            return configured;
        }
        Stream<String> numberedFloors = latest.keySet().stream().filter(id -> RWC_FLOOR.matcher(id).matches());
        Stream<String> aquatics = AQUATICS_IDS.stream().anyMatch(latest::containsKey) ? AQUATICS_IDS.stream() : Stream.empty();
        return Stream.concat(numberedFloors, aquatics)
                .sorted(Comparator.comparingInt(GymDashboardService::floorNumber).thenComparing(Comparator.naturalOrder()))
                .toList();
    }

    private static int floorNumber(String id) {
        return AQUATICS_IDS.contains(id) ? 5 : Integer.parseInt(id.substring(id.lastIndexOf(' ') + 1));
    }

    private FloorOccupancy floorOccupancy(String id, FacilityCount reading, Instant now) {
        if (reading == null) {
            return new FloorOccupancy(id, id, FloorStatus.MISSING, null, null, null, null);
        }
        String name = reading.getLocationName();
        int capacity = reading.getTotalCapacity();
        Instant measuredAt = reading.getLastUpdatedDateAndTime();
        if (!isFresh(reading, now)) {
            return new FloorOccupancy(id, name, FloorStatus.STALE, null, capacity, null, measuredAt);
        }
        if (reading.isClosed()) {
            return new FloorOccupancy(id, name, FloorStatus.CLOSED, 0, capacity, null, measuredAt);
        }
        int count = reading.getLastCount();
        if (capacity <= 0) {
            return new FloorOccupancy(id, name, FloorStatus.UNKNOWN_CAPACITY, count, capacity, null, measuredAt);
        }
        return new FloorOccupancy(id, name, FloorStatus.OPEN, count, capacity, count * 100.0 / capacity, measuredAt);
    }

    private List<MeasuredPoint> sampleDay(List<String> floorIds, LocalDate date, Instant asOf, Duration interval) {
        ChartBounds chart = chartBounds(date);
        if (floorIds.isEmpty() || asOf.isBefore(chart.start())) {
            return List.of();
        }
        Instant end = asOf.isBefore(chart.end()) ? asOf : chart.end();
        Instant midnight = date.atStartOfDay(properties.getSourceZone()).toInstant();
        Instant start = chart.start().minus(properties.getStaleAfter());
        if (start.isBefore(midnight)) {
            start = midnight;
        }
        List<FacilityCount> readings = repository.findFloorReadings(floorIds, start, end);
        Map<String, FacilityCount> latestByFloor = new HashMap<>();
        List<MeasuredPoint> points = new ArrayList<>();
        int nextReading = 0;
        for (Instant time = chart.start(); !time.isAfter(end); time = time.plus(interval)) {
            while (nextReading < readings.size() && !readings.get(nextReading).getLastUpdatedDateAndTime().isAfter(time)) {
                FacilityCount reading = readings.get(nextReading++);
                latestByFloor.put(reading.getFacilityId(), reading);
            }
            points.add(totalAt(time, floorIds, latestByFloor));
        }
        return List.copyOf(points);
    }

    private MeasuredPoint totalAt(Instant time, List<String> floorIds, Map<String, FacilityCount> latest) {
        List<String> unavailable = new ArrayList<>();
        long total = 0;
        for (String id : floorIds) {
            FacilityCount reading = latest.get(id);
            if (reading == null || !isFresh(reading, time)) {
                unavailable.add(id);
            } else if (!reading.isClosed()) {
                total += reading.getLastCount();
            }
        }
        return new MeasuredPoint(time, unavailable.isEmpty() ? total : null, List.copyOf(unavailable));
    }

    private List<PredictedPoint> predict(List<String> floorIds, LocalDate today, DayOfWeek weekday, LocalDate chartDate) {
        if (floorIds.isEmpty()) {
            return List.of();
        }
        Map<LocalTime, Map<LocalDate, Long>> totalsByTime = new HashMap<>();
        Instant historyStart = today.atStartOfDay(properties.getSourceZone()).toInstant()
                .minus(properties.getBaselineLookback());
        for (LocalDate date = today.with(TemporalAdjusters.previous(weekday));
             !chartBounds(date).end().isBefore(historyStart);
             date = date.minusWeeks(1)) {
            for (MeasuredPoint point : sampleDay(floorIds, date, chartBounds(date).end(), PREDICTED_INTERVAL)) {
                if (point.totalCount() != null && !point.time().isBefore(historyStart)) {
                    LocalTime time = point.time().atZone(properties.getSourceZone()).toLocalTime();
                    totalsByTime.computeIfAbsent(time, ignored -> new HashMap<>())
                            .putIfAbsent(date, point.totalCount());
                }
            }
        }

        ChartBounds chart = chartBounds(chartDate);
        List<PredictedPoint> points = new ArrayList<>();
        for (Instant time = chart.start(); !time.isAfter(chart.end()); time = time.plus(PREDICTED_INTERVAL)) {
            LocalTime localTime = time.atZone(properties.getSourceZone()).toLocalTime();
            Map<LocalDate, Long> samples = totalsByTime.getOrDefault(localTime, Map.of());
            Double average = null;
            if (!samples.isEmpty() && samples.size() >= properties.getBaselineMinimumDays()) {
                average = samples.values().stream().mapToLong(Long::longValue).average().orElseThrow();
            }
            points.add(new PredictedPoint(time, average, samples.size()));
        }
        return List.copyOf(points);
    }

    private boolean isFresh(FacilityCount reading, Instant time) {
        Duration age = Duration.between(reading.getLastUpdatedDateAndTime(), time);
        return !age.isNegative() && age.compareTo(properties.getStaleAfter()) <= 0;
    }

    private ChartBounds chartBounds(LocalDate date) {
        return new ChartBounds(date.atTime(CHART_START).atZone(properties.getSourceZone()).toInstant(),
                date.atTime(CHART_END).atZone(properties.getSourceZone()).toInstant());
    }

    private record ChartBounds(Instant start, Instant end) {}
}
