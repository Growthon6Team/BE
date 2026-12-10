package com.growthon.shimpyogi.domain.shelter;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "shelters", indexes = {
    @Index(name = "idx_shelters_location", columnList = "latitude, longitude")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shelter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shelter_type", nullable = false, length = 30)
    private String shelterType;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 30)
    private String district;

    @Column(nullable = false, length = 255)
    private String address;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "operating_hours", length = 100)
    private String operatingHours;

    @Builder
    public Shelter(String shelterType, String name, String district, String address,
                   BigDecimal latitude, BigDecimal longitude, String operatingHours) {
        this.shelterType = shelterType;
        this.name = name;
        this.district = district;
        this.address = address;
        this.latitude = latitude;
        this.longitude = longitude;
        this.operatingHours = operatingHours;
    }
}
