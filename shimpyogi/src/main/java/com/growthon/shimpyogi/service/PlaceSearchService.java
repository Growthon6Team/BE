package com.growthon.shimpyogi.service;

import com.growthon.shimpyogi.api.dto.PlaceCandidateDto;
import com.growthon.shimpyogi.api.dto.PlaceSearchResponse;
import com.growthon.shimpyogi.external.KakaoLocalClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PlaceSearchService {

    private final KakaoLocalClient kakaoLocalClient;

    public PlaceSearchResponse search(String query, Double lat, Double lng) {
        List<PlaceCandidateDto> candidates = kakaoLocalClient.searchPlaces(query, lat, lng);
        return new PlaceSearchResponse(candidates);
    }
}
