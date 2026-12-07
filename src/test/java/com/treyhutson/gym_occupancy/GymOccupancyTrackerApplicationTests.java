package com.treyhutson.gym_occupancy;

import com.treyhutson.gym_occupancy.persistence.FacilityCount;
import com.treyhutson.gym_occupancy.persistence.FacilityCountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "OCCUPANCY_GYM_FLOOR_IDS=RWC Floor 2,RWC Floor 3")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class GymOccupancyTrackerApplicationTests {
	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private FacilityCountRepository repository;

	@MockitoBean
	private Clock clock;

	@Test
	void contextLoads() {
	}

	@Test
	void exposesHealthProbesWithoutDetails() throws Exception {
		mockMvc.perform(get("/actuator/health/liveness"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.components").doesNotExist());

		mockMvc.perform(get("/actuator/health/readiness"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value("DOWN"))
				.andExpect(jsonPath("$.components").doesNotExist());
	}

	@Test
	void doesNotExposeSensitiveActuatorEndpoints() throws Exception {
		mockMvc.perform(get("/actuator/env"))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/actuator/configprops"))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/actuator/heapdump"))
				.andExpect(status().isNotFound());
	}

    @Test
    @Transactional
    void listsOneOptionPerFacilityUsingTheNewestSourceReading() throws Exception {
        Instant collectedAt = Instant.parse("2026-08-24T15:00:00Z");
        repository.saveAllAndFlush(List.of(
                measurement("Newest", "2026-08-24T14:55:00Z", collectedAt),
                measurement("Older", "2026-08-24T14:50:00Z", collectedAt.plusSeconds(10)),
                measurement("Oldest", "2026-08-24T14:45:00Z", collectedAt.plusSeconds(10))));

        mockMvc.perform(get("/api/dashboard/facilities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("test-gym"))
                .andExpect(jsonPath("$[0].locationName").value("Newest"));
    }

    @Test
    @Transactional
    void servesTheGymOverviewAndWeekdayTrendsWithTheConfiguredFloorRoster() throws Exception {
        Instant now = Instant.parse("2026-08-24T10:05:00Z");
        when(clock.instant()).thenReturn(now);
        FacilityCount current = measurement("RWC Floor 2", "2026-08-24T10:00:00Z", now);
        current.setFacilityId("RWC Floor 2");
        current.setTotalCapacity(80);
        current.setLastCount(40);
        FacilityCount future = measurement("RWC Floor 2", "2026-08-24T10:06:00Z", now);
        future.setFacilityId("RWC Floor 2");
        future.setLastCount(60);
        repository.saveAllAndFlush(List.of(current, future));

        mockMvc.perform(get("/api/dashboard/gym"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chartStart").value("2026-08-24T10:00:00Z"))
                .andExpect(jsonPath("$.floors[0].facilityId").value("RWC Floor 2"))
                .andExpect(jsonPath("$.floors[0].percentOfCapacity").value(50.0))
                .andExpect(jsonPath("$.floors[1].status").value("MISSING"))
                .andExpect(jsonPath("$.measured.length()").value(2))
                .andExpect(jsonPath("$.measured[0].unavailableFloorIds[0]").value("RWC Floor 3"));

        mockMvc.perform(get("/api/dashboard/gym/floor-trend")
                        .param("facilityId", "RWC Floor 3").param("weekday", "sunday"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weekday").value("SUNDAY"))
                .andExpect(jsonPath("$.predicted.length()").value(35))
                .andExpect(jsonPath("$.predicted[0].sampleDays").value(0));

        mockMvc.perform(get("/api/dashboard/gym/floor-trend")
                        .param("facilityId", "RWC Floor 3").param("weekday", "weekend"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/dashboard/gym/floor-trend")
                        .param("facilityId", "unknown").param("weekday", "sunday"))
                .andExpect(status().isNotFound());
    }

    private FacilityCount measurement(String name, String measuredAt, Instant recordedAt) {
        FacilityCount count = new FacilityCount();
        count.setFacilityId("test-gym");
        count.setLocationName(name);
        count.setLastUpdatedDateAndTime(Instant.parse(measuredAt));
        count.setRecordedAt(recordedAt);
        return count;
    }

}
