package com.growthon.shimpyogi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.growthon.shimpyogi.api.dto.BusArrivalResponse;
import com.growthon.shimpyogi.api.dto.BusArrivalResponse.BusArrivalItemDto;
import com.growthon.shimpyogi.api.dto.RouteSearchRequest;
import com.growthon.shimpyogi.api.dto.RouteSearchResponse;
import com.growthon.shimpyogi.api.dto.RouteSearchResponse.*;
import com.growthon.shimpyogi.domain.history.RouteHistory;
import com.growthon.shimpyogi.domain.history.RouteHistoryRepository;
import com.growthon.shimpyogi.domain.shelter.Shelter;
import com.growthon.shimpyogi.domain.shelter.ShelterRepository;
import com.growthon.shimpyogi.external.TmapClient;
import com.growthon.shimpyogi.global.error.BusinessException;
import com.growthon.shimpyogi.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class RouteSearchService {

    private static final String[] TRANSIT_CRITERIA = {"NO_STAIRS", "REST_STOP", "MAIN_ROAD"};
    private static final String[] TRANSIT_TITLES = {"계단 피하는 길", "쉬어가는 길", "큰길 우선인 길"};

    private final TmapClient tmapClient;
    private final ShelterRepository shelterRepository;
    private final RouteHistoryRepository routeHistoryRepository;
    private final BusArrivalService busArrivalService;

    public RouteSearchResponse searchRoutes(RouteSearchRequest req) {
        if (!"WALK".equals(req.mode()) && !"TRANSIT".equals(req.mode())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "이동 수단은 WALK 또는 TRANSIT만 가능합니다.");
        }

        List<RouteOptionDto> routes;
        try {
            if ("WALK".equals(req.mode())) {
                routes = searchWalkRoutesParallel(req);
            } else {
                routes = searchTransitRoutes(req);
            }
        } catch (BusinessException e) {
            saveHistory(req, 0, "ERROR");
            throw e;
        }

        if (routes.isEmpty()) {
            saveHistory(req, 0, "NOT_FOUND");
            throw new BusinessException(ErrorCode.ROUTE_NOT_FOUND);
        }

        saveHistory(req, routes.size(), "SUCCESS");
        return new RouteSearchResponse(req.mode(), routes);
    }

    private List<RouteOptionDto> searchWalkRoutesParallel(RouteSearchRequest req) {
        CompletableFuture<RouteOptionDto> noStairsFuture = CompletableFuture.supplyAsync(() ->
            buildWalkOption(req, "NO_STAIRS", "계단 피하는 길", "계단을 피해서 가요", "30", null)
        );

        CompletableFuture<RouteOptionDto> restStopFuture = CompletableFuture.supplyAsync(() -> {
            Shelter midShelter = findBestMidpointShelter(req.startLat(), req.startLng(), req.destLat(), req.destLng());
            if (midShelter == null) return null;
            String passList = midShelter.getLongitude() + "," + midShelter.getLatitude();
            return buildWalkOption(req, "REST_STOP", "쉬어가는 길", "쉬어갈 곳 1곳을 지나가요", "30", passList);
        });

        CompletableFuture<RouteOptionDto> mainRoadFuture = CompletableFuture.supplyAsync(() ->
            buildWalkOption(req, "MAIN_ROAD", "큰길 우선인 길", "큰길을 우선해서 가요", "0", null)
        );

        CompletableFuture.allOf(noStairsFuture, restStopFuture, mainRoadFuture).join();

        List<RouteOptionDto> raw = new ArrayList<>();
        if (noStairsFuture.join() != null) raw.add(noStairsFuture.join());
        if (restStopFuture.join() != null) raw.add(restStopFuture.join());
        if (mainRoadFuture.join() != null) raw.add(mainRoadFuture.join());

        return deduplicateRoutes(raw);
    }

    private RouteOptionDto buildWalkOption(RouteSearchRequest req, String criterion, String title,
                                           String summary, String searchOption, String passList) {
        JsonNode root = tmapClient.requestPedestrianRoute(
            req.startLat(), req.startLng(), req.destLat(), req.destLng(), searchOption, passList
        );
        if (root == null || !root.has("features")) return null;

        int totalDistance = 0;
        int totalTime = 0;
        List<LatLngDto> path = new ArrayList<>();
        List<GuideDto> guides = new ArrayList<>();

        for (JsonNode feature : root.get("features")) {
            JsonNode props = feature.path("properties");
            if (props.has("totalDistance")) {
                totalDistance = props.path("totalDistance").asInt();
                totalTime = props.path("totalTime").asInt();
            }

            JsonNode geometry = feature.path("geometry");
            String geoType = geometry.path("type").asText();
            JsonNode coords = geometry.path("coordinates");

            if ("LineString".equals(geoType) && coords.isArray()) {
                for (JsonNode pt : coords) {
                    path.add(new LatLngDto(pt.get(1).asDouble(), pt.get(0).asDouble()));
                }
            } else if ("Point".equals(geoType) && props.has("description")) {
                int turnType = props.path("turnType").asInt(0);
                int dist = props.path("distance").asInt(0);
                String desc = props.path("description").asText("");
                if (!desc.isBlank()) {
                    guides.add(new GuideDto(turnType, dist, desc));
                }
            }
        }

        List<ShelterDto> nearbyShelters = findSheltersAlongPath(path);
        LegDto walkLeg = new LegDto(
            "WALK", totalDistance, totalTime,
            null, null, null, null, List.of(),
            null, null, null, null, null,
            List.of(),
            path, guides, nearbyShelters
        );

        return new RouteOptionDto(
            criterion, title, summary,
            totalTime, totalDistance, totalTime,
            0, nearbyShelters.size(), List.of(walkLeg)
        );
    }

    private List<RouteOptionDto> searchTransitRoutes(RouteSearchRequest req) {
        JsonNode root = tmapClient.requestTransitRoute(req.startLat(), req.startLng(), req.destLat(), req.destLng());
        JsonNode itineraries = root.path("metaData").path("plan").path("itineraries");
        if (!itineraries.isArray() || itineraries.isEmpty()) return List.of();

        List<RouteOptionDto> activeRoutes = new ArrayList<>();
        List<RouteOptionDto> fallbackRoutes = new ArrayList<>();

        for (int i = 0; i < itineraries.size(); i++) {
            if (activeRoutes.size() >= 3) {
                break;
            }

            JsonNode it = itineraries.get(i);
            int totalTime = it.path("totalTime").asInt();
            int totalDistance = it.path("totalDistance").asInt();
            int walkTime = it.path("totalWalkTime").asInt();
            int transferCount = it.path("transferCount").asInt();

            List<LegDto> legs = new ArrayList<>();
            int totalShelters = 0;
            boolean hasSuspendedBusLeg = false;

            for (JsonNode legNode : it.path("legs")) {
                String mode = legNode.path("mode").asText("WALK");
                int dist = legNode.path("distance").asInt();
                int time = legNode.path("sectionTime").asInt();
                List<LatLngDto> path = parseTransitLineString(legNode.path("passShape").path("linestring").asText(""));

                if ("WALK".equals(mode)) {
                    List<ShelterDto> shelters = findSheltersAlongPath(path);
                    totalShelters += shelters.size();
                    legs.add(new LegDto(
                        "WALK", dist, time,
                        null, null, null, null, List.of(),
                        null, null, null, null, null,
                        List.of(),
                        path, List.of(), shelters
                    ));
                } else {
                    String routeName = legNode.path("route").asText(null);
                    Integer routeType = extractRouteType(legNode);
                    List<String> otherBusNames = extractOtherBusNames(mode, legNode, routeName);
                    String startStop = legNode.path("start").path("name").asText(null);
                    String endStop = legNode.path("end").path("name").asText(null);

                    List<StopDto> stops = ("BUS".equals(mode) || "SUBWAY".equals(mode))
                        ? parseStops(legNode)
                        : List.of();
                    Integer stationCount = stops.isEmpty() ? null : stops.size();

                    if ("BUS".equals(mode) && routeName != null && !routeName.isBlank()) {
                        BusFilterResult filterResult = filterSuspendedBuses(
                            startStop, legNode, stops, path, routeName, otherBusNames
                        );
                        if (filterResult.allSuspended()) {
                            hasSuspendedBusLeg = true;
                        } else {
                            routeName = filterResult.primaryBus();
                            otherBusNames = filterResult.otherBuses();
                        }
                    }

                    TransitColorMapper.ColorPair colorPair = TransitColorMapper.resolve(mode, routeType, routeName);

                    legs.add(new LegDto(
                        mode, dist, time,
                        routeName, routeType, colorPair.color(), colorPair.textColor(), otherBusNames,
                        null, startStop, null, endStop, stationCount,
                        stops,
                        path, List.of(), List.of()
                    ));
                }
            }

            RouteOptionDto option = new RouteOptionDto(
                "", "",
                "도보 " + Math.max(1, walkTime / 60) + "분 · 환승 " + transferCount + "회",
                totalTime, totalDistance, walkTime, transferCount, totalShelters, legs
            );

            if (fallbackRoutes.size() < 3) {
                fallbackRoutes.add(option);
            }
            if (!hasSuspendedBusLeg) {
                activeRoutes.add(option);
            }
        }

        List<RouteOptionDto> selected = activeRoutes.isEmpty() ? fallbackRoutes : activeRoutes;
        List<RouteOptionDto> labeled = new ArrayList<>();
        for (int i = 0; i < Math.min(3, selected.size()); i++) {
            RouteOptionDto r = selected.get(i);
            labeled.add(new RouteOptionDto(
                TRANSIT_CRITERIA[i], TRANSIT_TITLES[i],
                r.summaryText(), r.totalTime(), r.totalDistance(),
                r.walkTime(), r.transferCount(), r.shelterCount(), r.legs()
            ));
        }
        return labeled;
    }

    private record BusFilterResult(boolean allSuspended, String primaryBus, List<String> otherBuses) {}

    private BusFilterResult filterSuspendedBuses(String startStop, JsonNode legNode,
                                                 List<StopDto> stops, List<LatLngDto> path,
                                                 String primaryBus, List<String> otherBuses) {
        double[] coords = resolveBoardingCoords(legNode, stops, path);
        if (coords == null) {
            return new BusFilterResult(false, primaryBus, otherBuses);
        }

        List<String> candidates = new ArrayList<>();
        candidates.add(primaryBus);
        if (otherBuses != null) {
            candidates.addAll(otherBuses);
        }

        try {
            BusArrivalResponse arrivalRes = busArrivalService.getArrivals(startStop, coords[0], coords[1], candidates);
            if (arrivalRes == null || arrivalRes.buses() == null || arrivalRes.buses().isEmpty()) {
                return new BusFilterResult(false, primaryBus, otherBuses);
            }

            List<String> active = new ArrayList<>();
            for (BusArrivalItemDto item : arrivalRes.buses()) {
                if (!isBusSuspended(item)) {
                    active.add(item.requestedName());
                }
            }

            if (active.isEmpty()) {
                log.info("운행종료 버스 구간 제외: stop={}, buses={}", startStop, candidates);
                return new BusFilterResult(true, primaryBus, otherBuses);
            }

            String newPrimary = active.get(0);
            List<String> newOthers = active.size() > 1 ? active.subList(1, active.size()) : List.of();
            return new BusFilterResult(false, newPrimary, new ArrayList<>(newOthers));
        } catch (Exception e) {
            log.warn("실시간 버스 운행 상태 확인 생략 (stop={}): {}", startStop, e.getMessage());
            return new BusFilterResult(false, primaryBus, otherBuses);
        }
    }

    private boolean isBusSuspended(BusArrivalItemDto item) {
        if (item == null || !item.found()) {
            return false;
        }
        String m1 = item.arrivalMsg1();
        String m2 = item.arrivalMsg2();
        return isEndedMessage(m1) && (m2 == null || m2.isBlank() || isEndedMessage(m2));
    }

    private boolean isEndedMessage(String msg) {
        if (msg == null) return false;
        return msg.contains("운행종료") || msg.contains("운행중지");
    }

    private double[] resolveBoardingCoords(JsonNode legNode, List<StopDto> stops, List<LatLngDto> path) {
        if (stops != null && !stops.isEmpty()) {
            return new double[]{stops.get(0).lat(), stops.get(0).lng()};
        }
        if (path != null && !path.isEmpty()) {
            return new double[]{path.get(0).lat(), path.get(0).lng()};
        }
        JsonNode start = legNode.path("start");
        if (start.hasNonNull("lat") && start.hasNonNull("lon")) {
            return new double[]{start.path("lat").asDouble(), start.path("lon").asDouble()};
        }
        return null;
    }

    private List<StopDto> parseStops(JsonNode legNode) {
        JsonNode passStopList = legNode.path("passStopList");
        JsonNode stationList = passStopList.path("stationList");
        if (!stationList.isArray() || stationList.isEmpty()) {
            stationList = passStopList.path("stations");
        }
        if (!stationList.isArray() || stationList.isEmpty()) {
            return List.of();
        }

        List<StopDto> stops = new ArrayList<>();
        int fallbackIndex = 0;
        for (JsonNode st : stationList) {
            String latStr = st.path("lat").asText("").trim();
            String lonStr = st.path("lon").asText("").trim();
            if (lonStr.isEmpty()) {
                lonStr = st.path("lng").asText("").trim();
            }
            if (latStr.isEmpty() || lonStr.isEmpty()) {
                continue;
            }
            try {
                int index = st.hasNonNull("index") ? st.path("index").asInt(fallbackIndex) : fallbackIndex;
                String id = st.path("stationID").asText(null);
                String name = st.path("stationName").asText("");
                double lat = Double.parseDouble(latStr);
                double lng = Double.parseDouble(lonStr);

                stops.add(new StopDto(index, id, name, lat, lng));
                fallbackIndex++;
            } catch (NumberFormatException ignored) {
                // 좌표가 숫자로 변환되지 않는 항목은 제외
            }
        }
        return stops;
    }

    private Integer extractRouteType(JsonNode legNode) {
        JsonNode typeNode = legNode.get("type");
        if (typeNode == null || typeNode.isNull()) {
            return null;
        }
        if (typeNode.isInt()) {
            return typeNode.asInt();
        }
        try {
            return Integer.parseInt(typeNode.asText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private List<String> extractOtherBusNames(String mode, JsonNode legNode, String routeName) {
        if (!"BUS".equals(mode)) {
            return List.of();
        }

        JsonNode laneArray = legNode.path("Lane");
        if (!laneArray.isArray()) {
            laneArray = legNode.path("lane");
        }
        if (!laneArray.isArray() || laneArray.isEmpty()) {
            return List.of();
        }

        String primary = (routeName == null) ? "" : routeName.trim();
        Set<String> others = new LinkedHashSet<>();
        for (JsonNode lane : laneArray) {
            String candidate = lane.path("route").asText("").trim();
            if (candidate.isEmpty()) {
                candidate = lane.path("name").asText("").trim();
            }
            if (!candidate.isEmpty() && !candidate.equals(primary)) {
                others.add(candidate);
            }
        }
        return new ArrayList<>(others);
    }

    private Shelter findBestMidpointShelter(double startLat, double startLng, double destLat, double destLng) {
        double midLat = (startLat + destLat) / 2.0;
        double midLng = (startLng + destLng) / 2.0;
        double totalDist = haversineMeters(startLat, startLng, destLat, destLng);

        double searchRadius = Math.max(150.0, Math.min(600.0, totalDist * 0.35));
        double latDelta = searchRadius / 111000.0;
        double lngDelta = searchRadius / (111000.0 * Math.cos(Math.toRadians(midLat)));

        List<Shelter> candidates = shelterRepository.findNearbyShelters(
            midLat, midLng,
            midLat - latDelta, midLat + latDelta,
            midLng - lngDelta, midLng + lngDelta,
            searchRadius, 20
        );

        return candidates.stream()
            .min(Comparator.comparingInt(s -> "BENCH".equals(s.getShelterType()) ? 0 : 1))
            .orElse(null);
    }

    private List<ShelterDto> findSheltersAlongPath(List<LatLngDto> path) {
        if (path.isEmpty()) return List.of();
        Map<Long, ShelterDto> unique = new LinkedHashMap<>();

        int step = Math.max(1, path.size() / 8);
        for (int i = 0; i < path.size(); i += step) {
            LatLngDto pt = path.get(i);
            double radius = 150.0;
            double dLat = radius / 111000.0;
            double dLng = radius / (111000.0 * Math.cos(Math.toRadians(pt.lat())));

            List<Shelter> found = shelterRepository.findNearbyShelters(
                pt.lat(), pt.lng(),
                pt.lat() - dLat, pt.lat() + dLat,
                pt.lng() - dLng, pt.lng() + dLng,
                radius, 3
            );
            for (Shelter s : found) {
                unique.putIfAbsent(s.getId(), new ShelterDto(
                    s.getId(), s.getShelterType(), s.getName(),
                    s.getLatitude().doubleValue(), s.getLongitude().doubleValue(),
                    s.getOperatingHours()
                ));
            }
        }
        return new ArrayList<>(unique.values());
    }

    private List<LatLngDto> parseTransitLineString(String linestring) {
        if (linestring == null || linestring.isBlank()) return List.of();
        List<LatLngDto> list = new ArrayList<>();
        for (String pair : linestring.split(" ")) {
            if (pair.isBlank()) continue;
            String[] xy = pair.split(",");
            if (xy.length == 2) {
                list.add(new LatLngDto(Double.parseDouble(xy[1]), Double.parseDouble(xy[0])));
            }
        }
        return list;
    }

    private List<RouteOptionDto> deduplicateRoutes(List<RouteOptionDto> routes) {
        Set<String> seen = new HashSet<>();
        List<RouteOptionDto> result = new ArrayList<>();
        for (RouteOptionDto r : routes) {
            String sig = r.totalDistance() + "_" + r.totalTime() + "_" + r.legs().size();
            if (seen.add(sig)) result.add(r);
        }
        return result;
    }

    private void saveHistory(RouteSearchRequest req, int count, String status) {
        routeHistoryRepository.save(RouteHistory.builder()
            .transportMode(req.mode())
            .startLat(BigDecimal.valueOf(req.startLat()))
            .startLng(BigDecimal.valueOf(req.startLng()))
            .destLat(BigDecimal.valueOf(req.destLat()))
            .destLng(BigDecimal.valueOf(req.destLng()))
            .routeCount(count)
            .status(status)
            .build());
    }

    private double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
            * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
