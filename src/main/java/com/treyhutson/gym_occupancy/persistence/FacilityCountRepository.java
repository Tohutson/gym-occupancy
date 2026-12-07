package com.treyhutson.gym_occupancy.persistence;

import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface FacilityCountRepository extends JpaRepository<FacilityCount, Long> {
    @Query("""
        SELECT fc FROM FacilityCount fc
        WHERE fc.lastUpdatedDateAndTime = (
            SELECT MAX(fc2.lastUpdatedDateAndTime)
            FROM FacilityCount fc2
            WHERE fc2.facilityId = fc.facilityId
        )
        """)
    List<FacilityCount> findLatestPerFacility();

    @Transactional
    @Modifying
    @Query(value = """
        INSERT INTO facility_counts
            (facility_id, facility_name, location_name, total_capacity, last_count, is_closed, last_updated_date_and_time, recorded_at)
        VALUES
            (:facilityId, :facilityName, :locationName, :totalCapacity, :lastCount, :isClosed, :lastUpdatedDateAndTime, :recordedAt)
        ON CONFLICT (facility_id, last_updated_date_and_time) DO NOTHING
        """, nativeQuery = true)
    int insertIgnoreDuplicates(
            @Param("facilityId") String facilityId,
            @Param("facilityName") String facilityName,
            @Param("locationName") String locationName,
            @Param("totalCapacity") int totalCapacity,
            @Param("lastCount") int lastCount,
            @Param("isClosed") boolean isClosed,
            @Param("lastUpdatedDateAndTime") Instant lastUpdatedDateAndTime,
            @Param("recordedAt") Instant recordedAt
    );

    @Query("""
            SELECT fc FROM FacilityCount fc
            WHERE fc.facilityId = :facilityId
              AND fc.lastUpdatedDateAndTime >= :start
              AND fc.lastUpdatedDateAndTime < :end
            ORDER BY fc.lastUpdatedDateAndTime
            """)
    List<FacilityCount> findHistoryForFacility(
            @Param("facilityId") String facilityId,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    @Query("""
            SELECT fc FROM FacilityCount fc
            WHERE fc.facilityId = :facilityId
              AND fc.lastUpdatedDateAndTime >= :start
              AND fc.lastUpdatedDateAndTime < :end
            ORDER BY fc.lastUpdatedDateAndTime DESC
            """)
    List<FacilityCount> findRecentHistoryForFacility(
            @Param("facilityId") String facilityId,
            @Param("start") Instant start,
            @Param("end") Instant end,
            Pageable pageable
    );

    @Query("""
            SELECT fc FROM FacilityCount fc
            WHERE fc.facilityId IN :floorIds
              AND fc.lastUpdatedDateAndTime BETWEEN :start AND :end
            ORDER BY fc.lastUpdatedDateAndTime
            """)
    List<FacilityCount> findFloorReadings(
            @Param("floorIds") List<String> floorIds,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    @Query(value = """
            SELECT fc.*
            FROM facility_counts fc
            JOIN (
                SELECT facility_id, MAX(last_updated_date_and_time) AS measured_at
                FROM facility_counts
                WHERE last_updated_date_and_time <= :at
                GROUP BY facility_id
            ) latest ON latest.facility_id = fc.facility_id AND latest.measured_at = fc.last_updated_date_and_time
            """, nativeQuery = true)
    List<FacilityCount> findLatestPerFacilityAt(@Param("at") Instant at);

    @Query("SELECT fc FROM FacilityCount fc WHERE fc.facilityId = :facilityId ORDER BY fc.lastUpdatedDateAndTime DESC")
    List<FacilityCount> findLatestForFacility(@Param("facilityId") String facilityId, Pageable pageable);

    @Query("SELECT MAX(fc.recordedAt) FROM FacilityCount fc")
    Instant findLatestCollectedAt();

    @Transactional
    @Modifying
    int deleteByRecordedAtBefore(Instant cutoff);
}
