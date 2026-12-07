package com.treyhutson.gym_occupancy.dashboard;

import com.treyhutson.gym_occupancy.config.OccupancyProperties;
import com.treyhutson.gym_occupancy.persistence.FacilityCount;
import com.treyhutson.gym_occupancy.persistence.FacilityCountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DashboardServiceTest {
    private static final Instant NOW = Instant.parse("2026-08-24T20:00:00Z");
    private FacilityCountRepository repository;
    private HistoricalBaselineService baselineService;
    private DashboardService service;

    @BeforeEach
    void setUp() {
        repository = mock(FacilityCountRepository.class);
        baselineService = mock(HistoricalBaselineService.class);
        service = serviceAt(NOW);
    }

    private DashboardService serviceAt(Instant now) {
        OccupancyProperties properties = new OccupancyProperties();
        properties.setSourceZone(ZoneId.of("America/New_York"));
        properties.setStaleAfter(Duration.ofMinutes(30));
        return new DashboardService(repository, baselineService, properties, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void returnsOneBoundedDashboardPayload() {
        FacilityCount current = measurement("2026-08-24T19:55:00Z", 64);
        current.setRecordedAt(Instant.parse("2026-08-24T19:56:00Z"));
        when(repository.findLatestForFacility(eq("RWC Floor 2"), any(Pageable.class))).thenReturn(List.of(current));
        when(repository.findRecentHistoryForFacility(eq("RWC Floor 2"), any(), any(), any(Pageable.class))).thenReturn(List.of(
                measurement("2026-08-24T18:00:00Z", 40), current));
        when(baselineService.analyze(current, LocalDate.parse("2026-08-24"))).thenReturn(analysis());

        DashboardResponse response = service.dashboard("RWC Floor 2", DashboardRange.TODAY);

        assertEquals(64, response.current().count());
        assertEquals(32.0, response.current().percentOfCapacity(), 0.01);
        assertEquals(40, response.today().minimum());
        assertEquals(64, response.today().maximum());
        assertEquals(2, response.measurements().size());
        assertEquals(8, response.typicalDay().size());
        assertEquals(Instant.parse("2026-08-24T10:00:00Z"), response.chartStart());
        assertEquals(Instant.parse("2026-08-25T03:00:00Z"), response.chartEnd());
        assertEquals(Instant.parse("2026-08-24T21:00:00Z"), response.recommendedVisitWindows().get(0).start());
        assertEquals(List.of(20.0, 25.0, 28.0), response.recommendedVisitWindows().stream()
                .map(DashboardResponse.VisitWindow::expectedCount).toList());
        assertFalse(response.freshness().stale());
        assertEquals(3, response.recommendedVisitWindows().size());
    }

    @Test
    void recommendsAWindowAtItsStartButDropsItOnceUnderway() {
        givenHistoricalData();
        Instant windowStart = Instant.parse("2026-08-24T21:00:00Z");

        var atStart = serviceAt(windowStart).dashboard("RWC Floor 2", DashboardRange.DAYS_7);
        var afterStart = serviceAt(windowStart.plusSeconds(1)).dashboard("RWC Floor 2", DashboardRange.DAYS_7);

        assertEquals(new DashboardResponse.VisitWindow(windowStart, windowStart.plusSeconds(1800), 20.0),
                atStart.recommendedVisitWindows().getFirst());
        assertEquals(List.of(25.0, 28.0, 40.0), afterStart.recommendedVisitWindows().stream()
                .map(DashboardResponse.VisitWindow::expectedCount).toList());
    }

    @Test
    void recommendsNothingWhenThereAreNoUpcomingWindowsToday() {
        givenHistoricalData();

        var afterLastWindow = serviceAt(Instant.parse("2026-08-25T02:31:00Z"))
                .dashboard("RWC Floor 2", DashboardRange.TODAY);

        assertEquals(List.of(), afterLastWindow.recommendedVisitWindows());
    }

    @Test
    void excludesClosedCountsFromTodayStatsButKeepsThemInRawHistory() {
        givenHistoricalData();
        FacilityCount early = measurement("2026-08-24T07:00:00Z", 9);
        FacilityCount open = measurement("2026-08-24T18:00:00Z", 25);
        FacilityCount closed = measurement("2026-08-24T19:00:00Z", 99);
        closed.setClosed(true);
        when(repository.findRecentHistoryForFacility(eq("RWC Floor 2"), any(), any(), any(Pageable.class)))
                .thenReturn(List.of(closed, open, early));

        var response = service.dashboard("RWC Floor 2", DashboardRange.TODAY);

        assertEquals(new DashboardResponse.TodaySummary(9, 25, 17.0, open.getLastUpdatedDateAndTime()), response.today());
        assertEquals(List.of(9, 25, 99), response.measurements().stream()
                .map(DashboardResponse.MeasurementPoint::count).toList());
    }

    @Test
    void returnsEmptyStatsWhenAllReadingsAreClosed() {
        givenHistoricalData();
        FacilityCount closed = measurement("2026-08-24T19:00:00Z", 0);
        closed.setClosed(true);
        when(repository.findRecentHistoryForFacility(eq("RWC Floor 2"), any(), any(), any(Pageable.class)))
                .thenReturn(List.of(closed));

        var response = service.dashboard("RWC Floor 2", DashboardRange.TODAY);

        assertNull(response.today().minimum());
        assertNull(response.today().maximum());
        assertNull(response.today().average());
        assertNull(response.today().peakAt());
    }

    @Test
    void returnsNotFoundForAnUnknownFacility() {
        when(repository.findLatestForFacility(eq("unknown"), any(Pageable.class))).thenReturn(List.of());

        assertThrows(FacilityNotFoundException.class,
                () -> service.dashboard("unknown", DashboardRange.HOURS_24));
    }

    @Test
    void rejectsAnUnsupportedRange() {
        assertThrows(IllegalArgumentException.class, () -> DashboardRange.fromQuery("30d"));
    }

    @Test
    void rejectsInvalidFacilityIdentifiersBeforeQuerying() {
        assertThrows(IllegalArgumentException.class,
                () -> service.dashboard("gym\nheader", DashboardRange.TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> service.dashboard("x".repeat(256), DashboardRange.TODAY));
    }

    private void givenHistoricalData() {
        FacilityCount current = measurement("2026-08-24T19:55:00Z", 64);
        when(repository.findLatestForFacility(eq("RWC Floor 2"), any(Pageable.class))).thenReturn(List.of(current));
        when(baselineService.analyze(current, LocalDate.parse("2026-08-24"))).thenReturn(analysis());
    }

    private HistoricalAnalysis analysis() {
        List<HistoricalAnalysis.BaselineBucket> buckets = List.of(
                new HistoricalAnalysis.BaselineBucket(LocalTime.of(5, 30), 1, 0, 2, 12, 4),
                new HistoricalAnalysis.BaselineBucket(LocalTime.of(6, 0), 5, 0, 10, 12, 4),
                new HistoricalAnalysis.BaselineBucket(LocalTime.of(23, 0), 1, 0, 2, 12, 4),
                new HistoricalAnalysis.BaselineBucket(LocalTime.of(16, 30), 30, 25, 35, 12, 4),
                new HistoricalAnalysis.BaselineBucket(LocalTime.of(17, 0), 20, 15, 25, 12, 4),
                new HistoricalAnalysis.BaselineBucket(LocalTime.of(18, 0), 25, 20, 30, 12, 4),
                new HistoricalAnalysis.BaselineBucket(LocalTime.of(19, 0), 28, 22, 32, 12, 4),
                new HistoricalAnalysis.BaselineBucket(LocalTime.of(22, 30), 40, 35, 45, 12, 4));
        var comparison = new HistoricalAnalysis.OccupancyComparison(
                ComparisonLevel.BUSIER, ComparisonLevel.BUSIER.getLabel(), 50.0, 14.0, 28.0, 4);
        return new HistoricalAnalysis(DayOfWeek.MONDAY, buckets, comparison);
    }

    private FacilityCount measurement(String time, int count) {
        FacilityCount value = new FacilityCount();
        value.setFacilityId("RWC Floor 2");
        value.setFacilityName("Operations");
        value.setLocationName("RWC Floor 2");
        value.setTotalCapacity(200);
        value.setLastCount(count);
        value.setLastUpdatedDateAndTime(Instant.parse(time));
        value.setRecordedAt(Instant.parse(time));
        return value;
    }
}
