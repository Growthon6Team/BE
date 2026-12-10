package com.growthon.shimpyogi.domain.shelter;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ShelterRepository extends JpaRepository<Shelter, Long> {

    @Query(value = """
        SELECT *
        FROM shelters s
        WHERE s.latitude BETWEEN :minLat AND :maxLat
          AND s.longitude BETWEEN :minLng AND :maxLng
          AND ST_Distance_Sphere(
                POINT(s.longitude, s.latitude),
                POINT(:lng, :lat)
              ) <= :radiusMeters
        ORDER BY ST_Distance_Sphere(
                POINT(s.longitude, s.latitude),
                POINT(:lng, :lat)
              ) ASC
        LIMIT :limit
        """, nativeQuery = true)
    List<Shelter> findNearbyShelters(
        @Param("lat") double lat,
        @Param("lng") double lng,
        @Param("minLat") double minLat,
        @Param("maxLat") double maxLat,
        @Param("minLng") double minLng,
        @Param("maxLng") double maxLng,
        @Param("radiusMeters") double radiusMeters,
        @Param("limit") int limit
    );
}
