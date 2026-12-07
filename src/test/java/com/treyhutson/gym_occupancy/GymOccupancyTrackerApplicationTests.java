package com.treyhutson.gym_occupancy;

import com.treyhutson.gym_occupancy.persistence.FacilityCount;
import com.treyhutson.gym_occupancy.persistence.FacilityCountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class GymOccupancyTrackerApplicationTests {
	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private FacilityCountRepository repository;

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

    private FacilityCount measurement(String name, String measuredAt, Instant recordedAt) {
        FacilityCount count = new FacilityCount();
        count.setFacilityId("test-gym");
        count.setLocationName(name);
        count.setLastUpdatedDateAndTime(Instant.parse(measuredAt));
        count.setRecordedAt(recordedAt);
        return count;
    }

}
