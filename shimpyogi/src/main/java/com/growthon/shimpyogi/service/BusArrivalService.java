package com.growthon.shimpyogi.service;

import com.growthon.shimpyogi.api.dto.BusArrivalResponse;
import com.growthon.shimpyogi.api.dto.BusArrivalResponse.BusArrivalItemDto;
import com.growthon.shimpyogi.external.SeoulBusClient;
import com.growthon.shimpyogi.external.SeoulBusClient.NearbyStation;
import com.growthon.shimpyogi.external.SeoulBusClient.RawBusArrival;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class BusArrivalService {

    private final SeoulBusClient seoulBusClient;

    public BusArrivalResponse getArrivals(String stopName, double lat, double lng, List<String> busNames) {
        List<NearbyStation> stations = seoulBusClient.findNearbyStations(lat, lng);
        if (stations.isEmpty()) {
            return new BusArrivalResponse(null, stopName, buildNotFoundList(busNames));
        }

        NearbyStation matched = selectBestStation(stations, stopName);
        List<RawBusArrival> rawArrivals = seoulBusClient.getStationArrivalsByArsId(matched.arsId());

        if (busNames == null || busNames.isEmpty()) {
            List<BusArrivalItemDto> all = rawArrivals.stream()
                .map(r -> new BusArrivalItemDto(
                    r.rtNm(), r.rtNm(), true,
                    r.term(), r.arrmsg1(), r.arrmsg2(),
                    r.lowFloor1(), r.lowFloor2(), r.direction()
                ))
                .toList();
            return new BusArrivalResponse(matched.arsId(), matched.stationName(), all);
        }

        Map<String, RawBusArrival> exactMap = new LinkedHashMap<>();
        Map<String, RawBusArrival> regionStrippedMap = new LinkedHashMap<>();
        for (RawBusArrival r : rawArrivals) {
            String normalized = normalizeBusNumber(r.rtNm());
            exactMap.putIfAbsent(normalized, r);
            if (!normalized.contains("예약")) {
                String base = normalized.replaceFirst("(?<=[0-9A-Z])[가-힣]+$", "");
                regionStrippedMap.putIfAbsent(base, r);
            }
        }

        List<BusArrivalItemDto> filtered = new ArrayList<>();
        for (String reqName : busNames) {
            if (reqName == null || reqName.isBlank()) continue;
            String target = normalizeBusNumber(reqName);
            RawBusArrival hit = exactMap.get(target);
            if (hit == null && !target.contains("예약")) {
                hit = regionStrippedMap.get(target);
            }
            if (hit != null) {
                filtered.add(new BusArrivalItemDto(
                    reqName.trim(), hit.rtNm(), true,
                    hit.term(), hit.arrmsg1(), hit.arrmsg2(),
                    hit.lowFloor1(), hit.lowFloor2(), hit.direction()
                ));
            } else {
                filtered.add(new BusArrivalItemDto(
                    reqName.trim(), target, false,
                    null, null, null, false, false, null
                ));
            }
        }
        return new BusArrivalResponse(matched.arsId(), matched.stationName(), filtered);
    }

    private NearbyStation selectBestStation(List<NearbyStation> stations, String stopName) {
        String target = normalizeStopName(stopName);
        if (target.isEmpty()) {
            return stations.stream().min(Comparator.comparingDouble(NearbyStation::distance)).orElse(stations.get(0));
        }

        return stations.stream()
            .min(Comparator
                .comparingInt((NearbyStation s) -> {
                    String candidate = normalizeStopName(s.stationName());
                    if (candidate.equals(target)) return 0;
                    if (candidate.contains(target) || target.contains(candidate)) return 1;
                    return 2;
                })
                .thenComparingDouble(NearbyStation::distance))
            .orElse(stations.get(0));
    }

    private String normalizeStopName(String name) {
        if (name == null) return "";
        return name.replaceAll("\\([^)]*\\)", "")
            .replaceAll("\\s+", "")
            .trim();
    }

    private String normalizeBusNumber(String routeName) {
        if (routeName == null) return "";
        String trimmed = routeName.trim();
        int colonIdx = trimmed.indexOf(':');
        String num = (colonIdx >= 0) ? trimmed.substring(colonIdx + 1) : trimmed;
        return num.replaceAll("\\s+", "").toUpperCase();
    }

    private List<BusArrivalItemDto> buildNotFoundList(List<String> busNames) {
        if (busNames == null) return List.of();
        return busNames.stream()
            .filter(n -> n != null && !n.isBlank())
            .map(n -> new BusArrivalItemDto(
                n.trim(), normalizeBusNumber(n), false,
                null, null, null, false, false, null
            ))
            .toList();
    }
}
