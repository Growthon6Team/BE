# 🌿 쉼표길 (Shimpyogil) — Backend

> 이동 약자 및 시니어 사용자를 위한 **쉼터 연계 맞춤형 길찾기 · 실시간 대중교통 · 하이브리드 OCR 안내 서비스** 백엔드 서버입니다.

- **Production Base URL:** `https://shimpyogil-api.duckdns.org`
- **Swagger UI:** `https://shimpyogil-api.duckdns.org/swagger-ui/index.html`

---

## 1. 핵심 기능

1. **맞춤형 경로 탐색 (`POST /api/v1/routes/search`)**
   - **도보 (`WALK`):** `CompletableFuture` 기반 3종 경로 병렬 탐색 및 동일 경로 중복 제거
     - `NO_STAIRS` (계단 피하는 길, TMAP option `30`)
     - `REST_STOP` (중간 지점 쉼터 경유, Bounding Box + 반경 공간 조회 기반 경유지 선정)
     - `MAIN_ROAD` (큰길 우선인 길, TMAP option `0`)
     - 경로선 주변 반경 **150m** 내 쉼터(야외 벤치·정자, 실내 기후동행·한파·무더위 쉼터) 좌표 및 운영시간(`openHours`) 반환
   - **대중교통 (`TRANSIT`):**
     - 한국 시각(`Asia/Seoul`) 기준 `searchDttm` 반영 및 후보 8건 조회 후 최대 3건 선별
     - 노선 유형(`routeType`), 표준 HEX 색상(`color`, `textColor`), 대체 버스(`otherBusNames`), 경유 정류장·역 좌표(`stops`) 및 정거장 수(`stationCount`) 제공
     - 서울시 실시간 버스 도착 API와 연계하여 **운행종료·운행중지 버스 구간 자동 제외** 및 대체 버스 대표 노선 승격 (서울 외 구간·API 오류·심야 전 구간 종료 시 원본 유지 Fallback 적용)
2. **실시간 버스 도착 · 배차간격 조회 (`GET /api/v1/buses/arrivals`)**
   - 좌표·정류장명 기반 최적 정류장(`arsId`) 매칭 후 실시간 도착 메시지, 배차간격, 저상버스 여부 반환
   - 서울·경기/인천 경계 경유 버스(`88부천`, `M6427김포` 등) 지역명 제거 정규식 Fallback 매칭 지원
3. **수도권 지하철 실시간 도착 · 배차간격 조회 (`GET /api/v1/subways/arrivals`)**
   - 서울 열린데이터광장 실시간 도착정보 연동 및 역명 정규화
   - 같은 호선·방면의 1·2번째 열차 도착 예정 시간 차이로 `REALTIME` 배차간격 산출, 미제공 시 호선·출퇴근 시간대별 `ESTIMATED` 평균 배차간격 보완
4. **하이브리드 OCR 목적지 검색 (`POST /api/v1/ocr/search`)**
   - NAVER CLOVA OCR + Gemini Vision 2차 보정을 통한 문서/사진 텍스트 추출 및 목적지 검색
   - 업로드 이미지는 서버 디스크에 저장하지 않고 메모리에서 즉시 처리 후 폐기
5. **장소 키워드 검색 (`GET /api/v1/places/search`)**
   - Kakao Local API 기반 목적지 검색 및 좌표 변환

---

## 2. 배포 아키텍처

```mermaid
flowchart TB
    subgraph Client["Client"]
        FE["Frontend Web / App<br/>(Mobile Browser)"]
    end

    subgraph CICD["CI/CD"]
        GH["GitHub Repository<br/>(main branch)"]
        GA["GitHub Actions<br/>(Gradle Build & Deploy)"]
        GH --> GA
    end

    subgraph AWS["AWS Cloud (ap-northeast-2, Seoul)"]
        subgraph EC2["EC2 (Ubuntu)"]
            NGINX["Nginx<br/>Reverse Proxy & HTTPS<br/>(DuckDNS + Certbot)"]
            APP["Spring Boot Server<br/>(Java / Gradle, :8080)<br/>Caffeine Cache"]
            NGINX --> APP
        end
        RDS[("AWS RDS (MySQL)<br/>shimpyogil_back<br/>shelters (8,188) / route_histories")]
        APP --> RDS
    end

    subgraph External["External APIs"]
        TMAP["TMAP API<br/>보행자 · 대중교통 경로"]
        KAKAO["Kakao Local API<br/>장소 키워드 검색"]
        OCR["CLOVA OCR + Gemini<br/>하이브리드 OCR"]
        BUS["공공데이터포털<br/>서울시 실시간 버스 도착"]
        SUBWAY["서울 열린데이터광장<br/>수도권 실시간 지하철 도착"]
    end

    FE -->|"HTTPS (REST API)"| NGINX
    GA -->|"JAR 배포 & 서버 재시작"| EC2
    APP --> TMAP
    APP --> KAKAO
    APP --> OCR
    APP --> BUS
    APP --> SUBWAY
```

---

## 3. 기술 스택

| 구분 | 기술 |
| :--- | :--- |
| **Language & Framework** | Java, Spring Boot (Web, Data JPA, Validation), Gradle |
| **Database** | MySQL (AWS RDS, `shimpyogil_back`) |
| **Cache & HTTP Client** | Caffeine Cache, Spring `RestClient` |
| **API Docs** | Springdoc OpenAPI (Swagger UI) |
| **External APIs** | TMAP, Kakao Local, NAVER CLOVA OCR, Gemini Vision, 공공데이터포털(서울 버스), 서울 열린데이터광장(지하철) |
| **Infra & CI/CD** | AWS EC2, AWS RDS, Nginx, Certbot (HTTPS), DuckDNS, GitHub Actions |

---

## 4. API 명세 요약

상세 요청/응답 스키마와 실시간 테스트는 [운영 Swagger UI](https://shimpyogil-api.duckdns.org/swagger-ui/index.html)에서 확인할 수 있습니다.

| Method | Endpoint | 설명 | 비고 |
| :---: | :--- | :--- | :--- |
| `POST` | `/api/v1/ocr/search` | 이미지 OCR 추출 및 목적지 검색 | `multipart/form-data` (`file`, 최대 10MB) |
| `GET` | `/api/v1/places/search` | 키워드 기반 장소 검색 | Kakao Local API |
| `POST` | `/api/v1/routes/search` | 도보(`WALK`) / 대중교통(`TRANSIT`) 맞춤형 경로 탐색 | 쉼터·노선색상·`stops`·운행종료 버스 제외 |
| `GET` | `/api/v1/buses/arrivals` | 승차 정류장 실시간 버스 도착·배차간격·저상버스 조회 | 30초 캐시, 경기·인천 버스 지역명 Fallback |
| `GET` | `/api/v1/subways/arrivals` | 승차 지하철역 실시간 도착·배차간격 조회 | 30초 캐시, `REALTIME`/`ESTIMATED` |

---

## 5. 아키텍처 · 데이터베이스 · 안정성 설계

### 데이터베이스 설계 및 공간 조회 최적화
- **쉼터 공공데이터 대량 적재 (`shelters`, 총 8,188건):**
  - 야외 벤치·정자 (`BENCH`): **3,205건**
  - 실내 쉼터 (`CLIMATE_SHELTER`, 기후동행·무더위·한파 쉼터): **4,983건**
- **공간 쿼리 최적화:** 위도/경도 Bounding Box 1차 필터링 후 MySQL `ST_Distance_Sphere`로 정밀 반경 거리를 계산하여 전체 테이블 스캔을 방지했습니다.
- **탐색 이력 관리 (`route_histories`):** 경로 탐색 결과(`SUCCESS`, `NOT_FOUND`, `ERROR`)와 반환 경로 수를 기록해 운영 상태를 추적합니다.

### 캐싱 전략 (`CacheConfig` — Caffeine)
| 캐시 이름 | 적용 계층 | TTL | 최대 크기 | 목적 |
| :--- | :--- | :---: | :---: | :--- |
| `routeCache` | `TmapClient` | 30분 | 500 | TMAP 호출 쿼터 절감 + 실시간 버스 운행종료 필터링은 매 요청마다 분리 실행 |
| `busStationCache` | `SeoulBusClient` | 24시간 | 1,000 | 좌표 기반 정류장(`arsId`) 반복 조회 최소화 |
| `busArrivalCache` | `SeoulBusClient` | 30초 | 500 | 실시간 버스 도착 정보 과호출 방지 |
| `subwayArrivalCache` | `SeoulSubwayClient` | 30초 | 500 | 실시간 지하철 도착 정보 과호출 방지 |

### 예외 처리 · 보안 · 배포 안정화
- **예외 처리 & Rate Limit 방어:** `GlobalExceptionHandler` + `BusinessException`으로 에러 응답을 표준화하고, `TmapQuotaGuard`와 외부 API 타임아웃으로 장애·과금을 사전 방어합니다.
- **시크릿 격리 & HTTPS:** `application-secret.yml`, `.env`를 `.gitignore`로 차단하고 운영 키는 GitHub Actions Secrets로 주입하며, Nginx + Certbot으로 전 구간 HTTPS를 적용했습니다.
- **CI/CD 포트 충돌 방지:** `deploy.yml`에서 배포 시 기존 8080 포트 점유 프로세스 종료(`fuser -k 8080/tcp || true`) 후 새 JAR를 실행하도록 구성했습니다.

---

## 6. 주요 트러블슈팅

1. **TMAP 경유 정류장(`stops`) 및 `stationCount` 누락 해결**
   - TMAP 대중교통 응답의 경유 정류장 키가 `passStopList.stationList` / `passStopList.stations`로 혼재되어 `stationCount`가 `0`으로 계산되던 문제를 확인했습니다.
   - `stationList` 우선 조회 후 `stations` Fallback 파싱 및 문자열 좌표의 `double` 변환을 적용해 지도 마커와 정거장 수 정합성을 맞췄습니다.
2. **운행종료 버스 경로 노출 및 캐시 충돌 해결**
   - 정적 경로만 반환 시 막차 종료·예약버스 등 운행중지 노선이 안내되는 문제가 있었습니다.
   - TMAP 요청에 KST `searchDttm` 및 `count=8`을 추가하고, 30분 캐시를 `RouteSearchService`에서 `TmapClient`로 내려 실시간 버스 API 기반 운행종료 필터링은 매 요청마다 동작하도록 분리했습니다.
3. **서울·경기 경계 버스 매칭 실패(`found: false`) 해결**
   - TMAP은 `88`, `광역:M6427`처럼 지역명 없이 내려주는 반면 서울시 API는 `88부천`, `M6427김포` 형태로 반환해 매칭이 실패하던 문제를 정규식 기반 지역명 제거 Fallback 맵으로 해결했습니다.
4. **공원·도보 경로 주변 쉼터 누락 개선**
   - 기존 경로선 주변 조회 반경(60m)이 좁아 공원·보행로 인근 쉼터가 누락되던 문제를 확인하고, 조회 반경을 150m로 확대 및 중간 쉼터 후보군을 20건으로 늘려 쉼터 탐색률을 개선했습니다.

---

## 7. 프로젝트 구조

```text
shimpyogi/src/main/java/com/growthon/shimpyogi
├── api             # REST Controllers & Request/Response DTOs
├── service         # 경로 탐색, OCR, 장소 검색, 버스/지하철 실시간 서비스, 노선 색상 매퍼
├── external        # TMAP, Kakao, CLOVA, Gemini, 서울시 버스·지하철 Client
├── domain          # JPA Entity & Repository (shelter, history)
└── global          # Config (Cache, CORS, QuotaGuard, RestClient, Swagger), GlobalExceptionHandler
```

---

## 8. 로컬 실행 방법

1. **MySQL 데이터베이스 생성**
   ```sql
   CREATE DATABASE shimpyogil_back CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```
2. **시크릿 설정 파일 생성** (`shimpyogi/src/main/resources/application-secret.yml`)
   ```yaml
   DB_USERNAME: root
   DB_PASSWORD: your_mysql_password
   TMAP_APP_KEY: your_tmap_app_key
   KAKAO_REST_API_KEY: your_kakao_rest_api_key
   CLOVA_OCR_INVOKE_URL: your_clova_invoke_url
   CLOVA_OCR_SECRET_KEY: your_clova_secret_key
   SEOUL_SUBWAY_API_KEY: your_seoul_subway_api_key
   ```
   *(사용 중인 공공데이터 버스 API 키 및 Gemini API 키 환경변수도 함께 입력)*
3. **빌드 및 실행**
   ```bash
   cd shimpyogi
   ./gradlew bootRun
   ```

---

## 📊 부하테스트 결과 (k6)

- **테스트 대상**: `POST https://shimpyogil-api.duckdns.org/api/v1/routes/search` (`WALK`, 운영 EC2 + RDS)
- **결론**: 서버 에러 없이 **최대 500명** 동시 접속 처리 가능, 쾌적 응답(`p95 < 2s`) 기준 **200명 이상 안정**

| 구분 | 최대 동시 접속 (VUs) | 총 요청 수 | 처리량 (RPS) | 에러율 | 평균 응답 (`avg`) | `p95` 응답 | 최대 응답 (`max`) |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **1차 테스트** | 200명 | 5,693건 | 66.29 req/s | 0.00% | 299.14ms | **1.09s** | 1.82s |
| **2차 테스트** | 500명 | 8,948건 | 104.13 req/s | 0.00% | 1.44s | **3.19s** | 4.46s |

> 상세 테스트 스크립트 및 리포트: [`load-test/README.md`](./load-test/README.md)
