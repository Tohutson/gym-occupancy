package com.treyhutson.gym_occupancy.dashboard;

public class FacilityNotFoundException extends RuntimeException {
    public FacilityNotFoundException(String facilityId) {
        super("No measurements exist for the requested facility");
    }
}
