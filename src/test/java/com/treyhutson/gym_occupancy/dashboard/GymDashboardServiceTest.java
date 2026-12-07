package com.treyhutson.gym_occupancy.dashboard;

import com.treyhutson.gym_occupancy.config.OccupancyProperties;
import com.treyhutson.gym_occupancy.persistence.FacilityCount;
import com.treyhutson.gym_occupancy.persistence.FacilityCountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GymDashboardServiceTest {
    private static final String FLOOR_2 = "RWC Floor 2";
    private static final String FLOOR_3 = "RWC Floor 3";
    private static final String FLOOR_5 = "RWC Floor 5";
    private static final String LAP_POOL = "RWC Lap Pool";
    private static final String SPA = "RWC SPA";
    private static final String OPEN_SWIM = "RWC Open Swim Area";
    private static final Instant NOW = Instant.parse("2026-08-24T10:43:00Z");
    private final FacilityCountRepository repository = mock(FacilityCountRepository.class);
    private final OccupancyProperties properties = new OccupancyProperties();
    private final List<FacilityCount> history = new ArrayList<>();
    private GymDashboardService service;

    @BeforeEach
    void setUp() {
        properties.setGymFloorIds(List.of(FLOOR_2, FLOOR_3));
        service = new GymDashboardService(repository, properties, Clock.fixed(NOW, ZoneId.of("UTC")));
        when(repository.findFloorReadings(anyList(), any(), any())).thenAnswer(call -> {
            List<String> floors = call.getArgument(0);
            Instant start = call.getArgument(1);
            Instant end = call.getArgument(2);
            return history.stream()
                    .filter(value -> floors.contains(value.getFacilityId()))
                    .filter(value -> !value.getLastUpdatedDateAndTime().isBefore(start))
                    .filter(value -> !value.getLastUpdatedDateAndTime().isAfter(end))
                    .sorted(Comparator.comparing(FacilityCount::getLastUpdatedDateAndTime))
                    .toList();
        });
    }

    @Test
    void givesEveryConfiguredFloorADistinctLiveStatus() {
        String floor4 = "RWC Floor 4";
        String floor6 = "RWC Floor 6";
        properties.setGymFloorIds(List.of(FLOOR_2, FLOOR_3, floor4, FLOOR_5, floor6));
        when(repository.findLatestPerFacilityAt(NOW)).thenReturn(List.of(
                reading(FLOOR_2, "2026-08-24T10:13:00Z", 25, false),
                reading(FLOOR_3, "2026-08-24T10:12:59Z", 40, false),
                reading(floor4, "2026-08-24T10:41:00Z", 99, true),
                reading(FLOOR_5, "2026-08-24T10:41:00Z", 13, false, 0)));

        var floors = service.overview().floors();

        assertEquals(List.of(GymOverview.FloorStatus.OPEN, GymOverview.FloorStatus.STALE,
                        GymOverview.FloorStatus.CLOSED, GymOverview.FloorStatus.UNKNOWN_CAPACITY,
                        GymOverview.FloorStatus.MISSING, GymOverview.FloorStatus.MISSING,
                        GymOverview.FloorStatus.MISSING, GymOverview.FloorStatus.MISSING),
                floors.stream().map(GymOverview.FloorOccupancy::status).toList());
        assertEquals(25.0, floors.get(0).percentOfCapacity());
        assertNull(floors.get(1).count());
        assertNull(floors.get(1).percentOfCapacity());
        assertEquals(0, floors.get(2).count());
        assertEquals(13, floors.get(3).count());
        assertNull(floors.get(3).percentOfCapacity());
    }

    @Test
    void discoversOnlyRwcFloorsAndOrdersThemNumerically() {
        properties.setGymFloorIds(List.of());
        when(repository.findLatestPerFacilityAt(NOW)).thenReturn(List.of(
                reading("RWC Floor 10", "2026-08-24T10:40:00Z", 5, false),
                reading("Another Gym", "2026-08-24T10:40:00Z", 200, false),
                reading(FLOOR_2, "2026-08-24T10:40:00Z", 5, false)));

        assertEquals(List.of(FLOOR_2, "RWC Floor 10", LAP_POOL, SPA, OPEN_SWIM),
                service.overview().floors().stream().map(GymOverview.FloorOccupancy::facilityId).toList());
        assertThrows(FacilityNotFoundException.class, () -> service.floorTrend("Another Gym", DayOfWeek.MONDAY));
    }

    @Test
    void replacesLegacyFloor5InTheTotalOnceAquaticsStartsReporting() {
        properties.setGymFloorIds(List.of(FLOOR_2, FLOOR_5, LAP_POOL));
        history.addAll(List.of(
                reading(FLOOR_2, "2026-08-24T10:00:00Z", 10, false),
                reading(FLOOR_5, "2026-08-24T10:00:00Z", 99, false),
                reading(LAP_POOL, "2026-08-24T10:00:00Z", 6, false),
                reading(SPA, "2026-08-24T10:00:00Z", 2, false),
                reading(OPEN_SWIM, "2026-08-24T10:05:00Z", 3, false)));
        when(repository.findLatestPerFacilityAt(NOW)).thenReturn(history);

        var measured = service.overview().measured();
        assertEquals(List.of(OPEN_SWIM), measured.getFirst().unavailableFloorIds());
        assertEquals(21L, measured.get(1).totalCount());
        assertEquals(FLOOR_5, service.floorTrend(FLOOR_5, DayOfWeek.MONDAY).facilityId());
    }

    @Test
    void forecastsEachAquaticsAreaFromItsOwnWeekdayHistory() {
        for (String time : List.of("2026-08-03T10:00:00Z", "2026-08-10T10:00:00Z", "2026-08-17T10:00:00Z")) {
            history.addAll(List.of(reading(LAP_POOL, time, 6, false), reading(SPA, time, 2, false),
                    reading(OPEN_SWIM, time, 3, false)));
        }

        assertEquals(6.0, service.floorTrend(LAP_POOL, DayOfWeek.MONDAY).predicted().getFirst().expectedCount());
        assertEquals(2.0, service.floorTrend(SPA, DayOfWeek.MONDAY).predicted().getFirst().expectedCount());
        assertEquals(3.0, service.floorTrend(OPEN_SWIM, DayOfWeek.MONDAY).predicted().getFirst().expectedCount());
        assertNull(service.floorTrend(LAP_POOL, DayOfWeek.TUESDAY).predicted().getFirst().expectedCount());
    }

    @Test
    void leavesGapsInTheMeasuredTotalAndNeverUsesReadingsFromTheFuture() {
        history.addAll(List.of(
                reading(FLOOR_2, "2026-08-24T09:59:00Z", 12, false),
                reading(FLOOR_3, "2026-08-24T10:03:00Z", 24, false),
                reading(FLOOR_2, "2026-08-24T10:08:00Z", 99, true),
                reading(FLOOR_3, "2026-08-24T10:44:00Z", 50, false)));

        GymOverview result = service.overview();

        assertEquals(Instant.parse("2026-08-24T10:00:00Z"), result.chartStart());
        assertEquals(Instant.parse("2026-08-25T03:00:00Z"), result.chartEnd());
        var measured = result.measured();
        assertEquals(List.of(FLOOR_3), measured.getFirst().unavailableFloorIds());
        assertNull(measured.getFirst().totalCount());
        assertEquals(36L, measured.get(1).totalCount());
        assertEquals(24L, measured.get(2).totalCount());
        assertEquals(List.of(FLOOR_3), measured.get(7).unavailableFloorIds());
        assertEquals(Instant.parse("2026-08-24T10:40:00Z"), measured.getLast().time());
        assertNull(measured.getLast().totalCount());
    }

    @Test
    void sumsFloorForecastsWithDifferentMatchingDates() {
        history.addAll(List.of(
                reading(FLOOR_2, "2026-08-03T10:00:00Z", 10, false),
                reading(FLOOR_3, "2026-08-03T10:00:00Z", 40, false),
                reading(FLOOR_2, "2026-08-10T10:00:00Z", 20, false),
                reading(FLOOR_3, "2026-08-10T10:00:00Z", 99, true),
                reading(FLOOR_3, "2026-08-17T10:00:00Z", 50, false),
                reading(FLOOR_2, "2026-07-27T10:00:00Z", 60, false),
                reading(FLOOR_2, "2026-08-24T10:00:00Z", 100, false),
                reading(FLOOR_3, "2026-08-24T10:00:00Z", 100, false),
                reading(FLOOR_2, "2026-08-04T10:00:00Z", 90, false),
                reading(FLOOR_3, "2026-08-04T10:00:00Z", 90, false)));

        var predicted = service.overview().predicted();

        assertEquals(35, predicted.size());
        assertEquals(new GymOverview.PredictedPoint(Instant.parse("2026-08-24T10:00:00Z"), 60.0, 3, List.of()),
                predicted.getFirst());
        assertEquals(60.0, predicted.get(2).expectedCount());
        assertNull(predicted.get(3).expectedCount());
    }

    @Test
    void usesTheNearestReadingFromEachOfTheLastSixteenMatchingWeekdays() {
        for (String date : List.of("2026-05-04", "2026-05-18", "2026-06-15")) {
            history.addAll(List.of(
                    reading(FLOOR_2, date + "T09:20:00Z", 90, false),
                    reading(FLOOR_2, date + "T10:20:00Z", 20, false),
                    reading(FLOOR_2, date + "T10:22:00Z", 80, false),
                    reading(FLOOR_3, date + "T09:00:00Z", 30, false),
                    reading(FLOOR_3, date + "T11:00:00Z", 70, false)));
        }
        history.addAll(List.of(
                reading(FLOOR_2, "2026-04-27T10:00:00Z", 100, false),
                reading(FLOOR_3, "2026-04-27T10:00:00Z", 100, false),
                reading(FLOOR_2, "2026-08-03T08:59:00Z", 100, false),
                reading(FLOOR_3, "2026-08-03T11:01:00Z", 100, false)));

        GymOverview result = service.overview();

        assertEquals(new GymOverview.PredictedPoint(result.chartStart(), 50.0, 3, List.of()),
                result.predicted().getFirst());
        assertNull(result.floors().getFirst().weekdayAverage());
        assertNull(service.floorTrend(FLOOR_2, DayOfWeek.MONDAY).predicted().getFirst().expectedCount());
    }

    @Test
    void reportsTheFloorThatPreventsAWholeGymForecast() {
        for (String time : List.of("2026-08-03T10:00:00Z", "2026-08-10T10:00:00Z", "2026-08-17T10:00:00Z")) {
            history.add(reading(FLOOR_2, time, 10, false));
        }
        history.add(reading(FLOOR_3, "2026-08-03T10:00:00Z", 20, false));

        GymOverview result = service.overview();
        var first = result.predicted().getFirst();

        assertEquals(3, result.minimumSampleDays());
        assertNull(first.expectedCount());
        assertEquals(1, first.sampleDays());
        assertEquals(List.of(FLOOR_3), first.insufficientFloorIds());
    }

    @Test
    void comparesLiveCountsWithOpenReadingsAcrossTheWholeWeekday() {
        when(repository.findLatestPerFacilityAt(NOW)).thenReturn(List.of(
                reading(FLOOR_2, "2026-08-24T10:40:00Z", 35, false, 0),
                reading(FLOOR_3, "2026-08-24T10:40:00Z", 40, false)));
        history.addAll(List.of(
                reading(FLOOR_2, "2026-08-03T08:00:00Z", 10, false),
                reading(FLOOR_2, "2026-08-03T10:30:00Z", 20, false),
                reading(FLOOR_2, "2026-08-04T04:00:00Z", 100, false),
                reading(FLOOR_2, "2026-08-10T17:00:00Z", 30, false),
                reading(FLOOR_2, "2026-08-10T18:00:00Z", 99, true),
                reading(FLOOR_2, "2026-08-17T22:00:00Z", 40, false),
                reading(FLOOR_2, "2026-08-24T10:40:00Z", 35, false),
                reading(FLOOR_3, "2026-08-03T10:00:00Z", 50, false),
                reading(FLOOR_3, "2026-08-03T11:00:00Z", 50, false),
                reading(FLOOR_3, "2026-08-03T12:00:00Z", 50, false)));

        var floors = service.overview().floors();

        assertEquals(25.0, floors.getFirst().weekdayAverage());
        assertNull(floors.get(1).weekdayAverage());
    }

    @Test
    void predictsTheRequestedWeekdayForOneFloorOnly() {
        history.addAll(List.of(
                reading(FLOOR_2, "2026-08-04T10:00:00Z", 20, false),
                reading(FLOOR_2, "2026-08-11T10:00:00Z", 30, false),
                reading(FLOOR_2, "2026-08-18T10:00:00Z", 40, false),
                reading(FLOOR_2, "2026-08-18T10:15:00Z", 90, false),
                reading(FLOOR_3, "2026-08-18T10:00:00Z", 90, false),
                reading(FLOOR_2, "2026-08-17T10:00:00Z", 90, false)));

        FloorTrend result = service.floorTrend(FLOOR_2, DayOfWeek.TUESDAY);

        assertEquals(FLOOR_2, result.facilityId());
        assertEquals(DayOfWeek.TUESDAY, result.weekday());
        assertEquals(new GymOverview.PredictedPoint(result.chartStart(), 30.0, 3, List.of()), result.predicted().getFirst());
        assertNull(result.predicted().get(2).expectedCount());
        assertEquals(result.chartEnd(), result.predicted().getLast().time());
    }

    private FacilityCount reading(String floor, String measuredAt, int count, boolean closed) {
        return reading(floor, measuredAt, count, closed, 100);
    }

    private FacilityCount reading(String floor, String measuredAt, int count, boolean closed, int capacity) {
        FacilityCount value = new FacilityCount();
        value.setFacilityId(floor);
        value.setLocationName(floor);
        value.setLastUpdatedDateAndTime(Instant.parse(measuredAt));
        value.setRecordedAt(NOW);
        value.setLastCount(count);
        value.setClosed(closed);
        value.setTotalCapacity(capacity);
        return value;
    }
}
