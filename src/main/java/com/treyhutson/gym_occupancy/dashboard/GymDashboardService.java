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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
    private static final Duration GYM_FORECAST_RADIUS = Duration.ofHours(1);
    private static final ForecastWindow GYM_FORECAST =
            new ForecastWindow(Duration.ofDays(112), GYM_FORECAST_RADIUS, GYM_FORECAST_RADIUS);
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
        List<String> displayIds = Stream.concat(floorIds.stream(), AQUATICS_IDS.stream()).distinct().toList();
        var history = historicalSamples(displayIds, today, today.getDayOfWeek(), GYM_FORECAST);

        return new GymOverview(now, properties.getSourceZone().getId(), chart.start(), chart.end(),
                properties.getBaselineMinimumDays(),
                displayIds.stream().map(id -> floorOccupancy(id, latest.get(id), now, history.weekday().get(id))).toList(),
                measuredPoints(totalIds, today, now),
                predict(totalIds, today, history.byTime()));
    }

    public FloorTrend floorTrend(String facilityId, DayOfWeek weekday) {
        Instant now = clock.instant();
        if (!AQUATICS_IDS.contains(facilityId) && !floorIds(latestReadings(now)).contains(facilityId)) {
            throw new FacilityNotFoundException(facilityId);
        }
        LocalDate today = now.atZone(properties.getSourceZone()).toLocalDate();
        LocalDate chartDate = today.with(TemporalAdjusters.previousOrSame(weekday));
        ChartBounds chart = chartBounds(chartDate);
        var floorForecast = new ForecastWindow(properties.getBaselineLookback(), properties.getStaleAfter(), Duration.ZERO);

        return new FloorTrend(facilityId, weekday, properties.getSourceZone().getId(), chart.start(), chart.end(),
                predict(List.of(facilityId), chartDate,
                        historicalSamples(List.of(facilityId), today, weekday, floorForecast).byTime()));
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

    private FloorOccupancy floorOccupancy(String id, FacilityCount reading, Instant now,
                                          WeekdayCounts weekday) {
        if (reading == null) {
            return new FloorOccupancy(id, id, FloorStatus.MISSING, null, null, null, null, null);
        }
        String name = reading.getLocationName();
        int capacity = reading.getTotalCapacity();
        Instant measuredAt = reading.getLastUpdatedDateAndTime();
        if (!isFresh(reading, now)) {
            return new FloorOccupancy(id, name, FloorStatus.STALE, null, capacity, null, measuredAt, null);
        }
        if (reading.isClosed()) {
            return new FloorOccupancy(id, name, FloorStatus.CLOSED, 0, capacity, null, measuredAt, null);
        }
        int count = reading.getLastCount();
        Double weekdayAverage = weekday != null && hasEnoughDays(weekday.days)
                ? (double) weekday.total / weekday.readings : null;
        if (capacity <= 0) {
            return new FloorOccupancy(id, name, FloorStatus.UNKNOWN_CAPACITY, count, capacity, null, measuredAt, weekdayAverage);
        }
        return new FloorOccupancy(id, name, FloorStatus.OPEN, count, capacity, count * 100.0 / capacity, measuredAt, weekdayAverage);
    }

    private List<MeasuredPoint> measuredPoints(List<String> floorIds, LocalDate date, Instant asOf) {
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
        List<MeasuredPoint> points = new ArrayList<>();
        Map<String, FacilityCount> latestByFloor = new HashMap<>();
        int nextReading = 0;
        for (Instant time = chart.start(); !time.isAfter(end); time = time.plus(MEASURED_INTERVAL)) {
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

    private HistoricalData historicalSamples(List<String> floorIds, LocalDate today, DayOfWeek weekday,
                                             ForecastWindow window) {
        Map<LocalTime, Map<String, HistoricalCounts>> history = new HashMap<>();
        Map<String, WeekdayCounts> weekdayCounts = new HashMap<>();
        var zone = properties.getSourceZone();
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant forecastStart = dayStart.minus(window.lookback());
        Instant baselineStart = dayStart.minus(properties.getBaselineLookback());
        Instant historyStart = forecastStart.isBefore(baselineStart) ? forecastStart : baselineStart;
        for (LocalDate date = today.with(TemporalAdjusters.previous(weekday));
             date.plusDays(1).atStartOfDay(zone).toInstant().isAfter(historyStart);
             date = date.minusWeeks(1)) {
            ChartBounds chart = chartBounds(date);
            Instant midnight = date.atStartOfDay(zone).toInstant();
            Instant nextMidnight = date.plusDays(1).atStartOfDay(zone).toInstant();
            List<FacilityCount> readings = repository.findFloorReadings(floorIds, midnight, nextMidnight);
            addWeekdayReadings(readings, baselineStart, nextMidnight, weekdayCounts);
            if (chart.end().isBefore(forecastStart)) {
                continue;
            }
            Map<String, List<FacilityCount>> byFloor = readings.stream()
                    .filter(reading -> reading.getLastUpdatedDateAndTime().isBefore(nextMidnight))
                    .collect(Collectors.groupingBy(FacilityCount::getFacilityId));
            byFloor.forEach((id, floorReadings) -> addForecastSamples(
                    id, floorReadings, chart, forecastStart, window, history));
        }
        return new HistoricalData(history, weekdayCounts);
    }

    private void addForecastSamples(String id, List<FacilityCount> readings, ChartBounds chart,
                                    Instant forecastStart, ForecastWindow window,
                                    Map<LocalTime, Map<String, HistoricalCounts>> history) {
        int nextIndex = 0;
        for (Instant time = chart.start(); !time.isAfter(chart.end()); time = time.plus(PREDICTED_INTERVAL)) {
            if (time.isBefore(forecastStart)) {
                continue;
            }
            while (nextIndex < readings.size() && !readings.get(nextIndex).getLastUpdatedDateAndTime().isAfter(time)) {
                nextIndex++;
            }
            FacilityCount previous = nextIndex > 0 ? readings.get(nextIndex - 1) : null;
            FacilityCount next = nextIndex < readings.size() ? readings.get(nextIndex) : null;
            FacilityCount nearest = closestReading(time, previous, next, window);
            if (nearest != null) {
                LocalTime localTime = time.atZone(properties.getSourceZone()).toLocalTime();
                history.computeIfAbsent(localTime, ignored -> new HashMap<>())
                        .computeIfAbsent(id, ignored -> new HistoricalCounts()).add(nearest);
            }
        }
    }

    private static FacilityCount closestReading(Instant time, FacilityCount previous, FacilityCount next,
                                                ForecastWindow window) {
        Duration previousDistance = previous == null ? null : Duration.between(previous.getLastUpdatedDateAndTime(), time);
        boolean previousInWindow = previousDistance != null && previousDistance.compareTo(window.before()) <= 0;
        if (next != null) {
            Duration nextDistance = Duration.between(time, next.getLastUpdatedDateAndTime());
            if (nextDistance.compareTo(window.after()) <= 0
                    && (!previousInWindow || nextDistance.compareTo(previousDistance) < 0)) {
                return next;
            }
        }
        return previousInWindow ? previous : null;
    }

    private void addWeekdayReadings(List<FacilityCount> readings, Instant historyStart, Instant nextMidnight,
                                    Map<String, WeekdayCounts> weekdayCounts) {
        Set<String> reported = new HashSet<>();
        for (FacilityCount reading : readings) {
            Instant time = reading.getLastUpdatedDateAndTime();
            if (reading.isClosed() || time.isBefore(historyStart) || !time.isBefore(nextMidnight)) {
                continue;
            }
            String id = reading.getFacilityId();
            WeekdayCounts counts = weekdayCounts.computeIfAbsent(id, ignored -> new WeekdayCounts());
            counts.total += reading.getLastCount();
            counts.readings++;
            if (reported.add(id)) {
                counts.days++;
            }
        }
    }

    private List<PredictedPoint> predict(List<String> floorIds, LocalDate chartDate,
                                         Map<LocalTime, Map<String, HistoricalCounts>> history) {
        if (floorIds.isEmpty()) {
            return List.of();
        }
        ChartBounds chart = chartBounds(chartDate);
        List<PredictedPoint> points = new ArrayList<>();
        for (Instant time = chart.start(); !time.isAfter(chart.end()); time = time.plus(PREDICTED_INTERVAL)) {
            LocalTime localTime = time.atZone(properties.getSourceZone()).toLocalTime();
            var samples = history.getOrDefault(localTime, Map.of());
            List<String> insufficient = new ArrayList<>();
            double total = 0;
            int sampleDays = Integer.MAX_VALUE;
            for (String id : floorIds) {
                HistoricalCounts counts = samples.get(id);
                int days = counts == null ? 0 : counts.days;
                sampleDays = Math.min(sampleDays, days);
                if (hasEnoughDays(days)) {
                    total += (double) counts.total / days;
                } else {
                    insufficient.add(id);
                }
            }
            points.add(new PredictedPoint(time, insufficient.isEmpty() ? total : null, sampleDays,
                    List.copyOf(insufficient)));
        }
        return List.copyOf(points);
    }

    private boolean hasEnoughDays(int days) {
        return days > 0 && days >= properties.getBaselineMinimumDays();
    }

    private static final class HistoricalCounts {
        private long total;
        private int days;

        private void add(FacilityCount reading) {
            days++;
            if (!reading.isClosed()) {
                total += reading.getLastCount();
            }
        }
    }

    private static final class WeekdayCounts {
        private long total;
        private long readings;
        private int days;
    }

    private record HistoricalData(Map<LocalTime, Map<String, HistoricalCounts>> byTime,
                                  Map<String, WeekdayCounts> weekday) {}

    private record ForecastWindow(Duration lookback, Duration before, Duration after) {}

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
