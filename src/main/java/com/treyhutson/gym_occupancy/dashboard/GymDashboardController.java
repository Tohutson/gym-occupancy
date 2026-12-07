package com.treyhutson.gym_occupancy.dashboard;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.util.Locale;

@RestController
@RequestMapping("/api/dashboard/gym")
@Validated
public class GymDashboardController {
    private final GymDashboardService dashboardService;

    public GymDashboardController(GymDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    public GymOverview overview() {
        return dashboardService.overview();
    }

    @GetMapping("/floor-trend")
    public FloorTrend floorTrend(
            @RequestParam @NotBlank @Size(max = 255) @Pattern(regexp = "[^\\p{Cntrl}]+") String facilityId,
            @RequestParam String weekday
    ) {
        DayOfWeek day;
        try {
            day = DayOfWeek.valueOf(weekday.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("weekday must be a full weekday name");
        }
        return dashboardService.floorTrend(facilityId, day);
    }
}
