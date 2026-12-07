package com.treyhutson.gym_occupancy.collector;

import com.treyhutson.gym_occupancy.config.OccupancyProperties;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;

@Service
public class ExternalFacilityService {
    private static final int MAX_FACILITIES = 100;
    private static final int MAX_NAME_LENGTH = 255;

    private final RestTemplate restTemplate;
    private final OccupancyProperties properties;

    public ExternalFacilityService(RestTemplate restTemplate, OccupancyProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public List<Facility> fetchOccupancyData() {
        if (!StringUtils.hasText(properties.getApiUrl())) {
            throw new UpstreamServiceException("OCCUPANCY_API_URL is not configured");
        }
        try {
            Facility[] body = restTemplate.getForObject(properties.getApiUrl(), Facility[].class);
            if (body == null || body.length == 0) {
                throw new UpstreamServiceException("The occupancy service returned no facilities");
            }
            if (body.length > MAX_FACILITIES) {
                throw new UpstreamServiceException("The occupancy service returned too many facilities");
            }
            for (Facility facility : body) {
                validate(facility);
            }
            return List.of(body);
        } catch (RestClientException exception) {
            throw new UpstreamServiceException("The occupancy service request failed", exception);
        }
    }

    private void validate(Facility facility) {
        if (facility == null
                || !StringUtils.hasText(facility.getLocationName())
                || !StringUtils.hasText(facility.getLastUpdated())
                || facility.getLocationName().length() > MAX_NAME_LENGTH
                || (facility.getFacilityName() != null && facility.getFacilityName().length() > MAX_NAME_LENGTH)
                || facility.getLastCount() == null
                || facility.getLastCount() < 0
                || facility.getTotalCapacity() < 0
                || (facility.getTotalCapacity() > 0 && facility.getLastCount() > facility.getTotalCapacity())) {
            throw new UpstreamServiceException("The occupancy service returned a malformed facility");
        }
    }
}
