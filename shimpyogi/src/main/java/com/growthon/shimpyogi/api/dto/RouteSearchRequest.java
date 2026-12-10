package com.growthon.shimpyogi.api.dto;

import jakarta.validation.constraints.NotNull;

public record RouteSearchRequest(
    @NotNull String mode,
    @NotNull Double startLat,
    @NotNull Double startLng,
    @NotNull Double destLat,
    @NotNull Double destLng
) {}
