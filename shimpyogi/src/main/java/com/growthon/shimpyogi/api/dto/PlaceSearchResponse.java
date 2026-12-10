package com.growthon.shimpyogi.api.dto;

import java.util.List;

public record PlaceSearchResponse(
    List<PlaceCandidateDto> candidates
) {}
