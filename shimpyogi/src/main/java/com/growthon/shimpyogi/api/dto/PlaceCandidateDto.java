package com.growthon.shimpyogi.api.dto;

public record PlaceCandidateDto(
    String kakaoPlaceId,
    String placeName,
    String address,
    double lat,
    double lng
) {}
