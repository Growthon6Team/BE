package com.growthon.shimpyogi.api.dto;

import java.util.List;

public record OcrSearchResponse(
    String rawText,
    List<PlaceCandidateDto> candidates
) {}
