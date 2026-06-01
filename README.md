# RTB Engine

**Version:** 0.0.1-SNAPSHOT

A mini **Real-Time Bidding (RTB) Demand-Side Platform (DSP)** built with Java 21 and Spring Boot.

---

## 1. Introduction

### What is this project?

**RTB Engine** accepts **OpenRTB-style** bid requests, evaluates them against campaign budgets and targeting rules, returns bid responses within a millisecond-scale SLA, and records auction outcomes for reporting and win notification.

When a user visits a website or app, ad inventory is sold in **real-time auctions**. A **Supply-Side Platform (SSP)** sends a **bid request** to multiple DSPs. Each DSP must respond within a strict time limit (often **100 ms**). The highest valid bid wins.

This project simulates that flow:

- **Non-blocking bid ingress** (Java NIO / Netty)
- **Low-latency state** in **Redis** (budgets, bid cache)
- **Event-driven persistence** via **Apache Kafka**
- **Durable storage** in **PostgreSQL** (Hibernate/JPA)

### Why was it created?

1. Demonstrate RTB/DSP engineering — OpenRTB JSON, SLA-aware bidding, HTTP 204 no-bid.
2. Showcase modern Java patterns — Spring Boot 3, feature packages, interface/impl services, concurrent budgets.
3. Reflect production architecture — hot path (bid) vs cold path (Kafka → DB), caching, Actuator.
4. Support portfolios and interviews — runnable with Docker, clear module boundaries.

It is **not** a full commercial DSP (no ML, fraud stack, or UI). It is a **focused reference implementation**.

---

## 2. Tech Stack

| Layer | Technology | Notes |
|-------|------------|-------|
| Language | Java | 21 |
| Framework | Spring Boot | 3.4.5 |
| REST API | Spring Web MVC | Port 8081 |
| Bid ingress | Netty | 4.1.x — Port 8080 |
| ORM | Spring Data JPA / Hibernate | 6.x |
| Database | PostgreSQL | Local instance |
| Cache | Redis | Lettuce |
| Messaging | Apache Kafka | Spring Kafka 3.3.x |
| Build | Maven | `mvnw` included |
| Utilities | Lombok | DTOs, logging |
| Observability | Spring Boot Actuator | Health, metrics |
| Containers | Docker Compose | Redis, Kafka, app |

---

## 3. Project Modules

Base package: `com.rtb.rtb_engine`

```
com.rtb.rtb_engine/
├── config/           Cross-cutting (Kafka, Redis, Netty)
├── openrtb/          Shared JSON models (no controller)
├── bid/              controller + service/impl + internal helpers (SLA, idempotency)
├── win/              controller + service/impl
├── auctionlog/       entity + repository + service/impl + controller
├── campaign/         controller + dto + service/impl (Redis — no JPA)
├── event/            producer + consumer (no controller)
└── netty/            Netty server + handler (port 8080)
```

### When is a controller required?

| Package | Controller? | Why |
|---------|-------------|-----|
| `bid`, `win`, `auctionlog`, `campaign` | Yes | HTTP APIs for clients / ops |
| `campaign` → `CampaignTargetingService` | **No** | Internal logic called by `BiddingServiceImpl` on every bid |
| `bid` → `AuctionIdempotencyService`, `BidDeadline` | **No** | Internal hot-path helpers |
| `event` | **No** | Kafka messaging only |
| `openrtb` | **No** | Shared DTOs, not a feature boundary |

**Rule:** Controller = something you expose over HTTP. Service without controller = internal domain logic used by other services.

| Module | Responsibility |
|--------|----------------|
| `bid` | `BiddingServiceImpl` orchestrates bid; `BidController` + Netty |
| `campaign` | Targeting + Redis budgets; `CampaignController` for budgets/preview |
| `win` | Win notices |
| `auctionlog` | Persisted audit trail (`auction_log`) |
| `event` | Async Kafka pipeline |

Seeded campaigns: `camp-001`, `camp-002`, `camp-003`.

---

## 4. Architecture

```
POST /bid (:8080 Netty or :8081 Spring)
    │
    ▼
BiddingServiceImpl
    ├── AuctionIdempotencyService (Redis)     ← internal, no controller
    ├── CampaignTargetingService              ← internal, no controller
    ├── CampaignBudgetService (Redis Lua)     ← internal; ops API on /campaigns
    ├── BidDeadline (100ms SLA)               ← internal
    └── Kafka → consumer → PostgreSQL

GET/POST /campaigns/*  → preview targeting & view budgets (ops only)
POST /win, GET /auctions  → Spring :8081
```

**Design:** Targeting and budget deduction run **inside** `POST /bid`, not via separate HTTP calls. That keeps latency under 100ms.

---

## 5. API Reference

**Base URLs**

| Service | Base URL |
|---------|----------|
| Netty (bid) | `http://localhost:8080` |
| Spring (bid, win, auctions, actuator) | `http://localhost:8081` |

| Header | Value |
|--------|--------|
| `Content-Type` | `application/json` (POST with body) |

---

### 5.1 POST /bid — Netty (primary)

| | |
|---|---|
| **Method** | `POST` |
| **URL** | `http://localhost:8080/bid` |

| Status | When | Body |
|--------|------|------|
| `200` | Bid placed | `BidResponse` JSON |
| `204` | No bid / SLA exceeded | empty |
| `400` | Validation / bad JSON | `{"error":...}` |
| `409` | Duplicate `id` (no cache) | `{"error":"duplicate_auction",...}` |

**Required JSON fields:** `id` (unique, max 128), `imp[]` (min 1), `imp[].id`. Optional: `bidfloor`, `banner`, `site`, `device`, `tmax` (SLA = `min(tmax, 100)` ms).

---

### 5.2 POST /bid — Spring (fallback)

| | |
|---|---|
| **Method** | `POST` |
| **URL** | `http://localhost:8081/bid` |

Same request/response rules as §5.1.

---

### 5.3 POST /win/{auctionId}

| | |
|---|---|
| **Method** | `POST` |
| **URL** | `http://localhost:8081/win/{auctionId}?price={clearingPrice}` |
| **Example** | `http://localhost:8081/win/auction-001?price=1.10` |

| Status | Body |
|--------|------|
| `202 Accepted` | empty |

---

### 5.4 GET /auctions/{auctionId}

| | |
|---|---|
| **Method** | `GET` |
| **URL** | `http://localhost:8081/auctions/{auctionId}` |

| Status | Body |
|--------|------|
| `200` | `AuctionLog` JSON (`status`: `BID`, `NO_BID`, `WIN`) |
| `404` | empty (wait 1–2s after bid if Kafka is still processing) |

---

### 5.5 Campaign ops (Spring only)

Not used by SSPs during auctions — for debugging and demos.

| Method | URL | Purpose |
|--------|-----|---------|
| `GET` | `/campaigns/budgets` | List remaining Redis budgets |
| `GET` | `/campaigns/{campaignId}/budget` | One campaign budget |
| `POST` | `/campaigns/targeting/preview` | Dry-run targeting (same rules as bid path) |

**POST /campaigns/targeting/preview** — same body as bid request. **Output `200`:**

```json
{
  "auctionId": "auction-001",
  "eligibleCampaignsInOrder": ["camp-001", "camp-002", "camp-003"],
  "note": "Preview only — does not deduct budget or publish Kafka events"
}
```

---

### 5.6 Actuator

| Method | URL |
|--------|-----|
| `GET` | `http://localhost:8081/actuator/health` |
| `GET` | `http://localhost:8081/actuator/metrics` |
| `GET` | `http://localhost:8081/actuator/prometheus` |

---

## 6. Database

| Setting | Value |
|---------|--------|
| URL | `jdbc:postgresql://localhost:5432/postgres` |
| User / password | `postgres` / `root` |
| Table | `auction_log` (auto-created by Hibernate) |

**`auction_id` is unique** (constraint `uk_auction_log_auction_id`). One row per auction; win updates that row.

Rows appear **1–2 seconds after bid** (Kafka consumer). Status: `BID`, `NO_BID`, `WIN`.

| Feature | Behavior |
|---------|----------|
| **100ms SLA** | Budget = `min(tmax, rtb.bid.sla-ms)`; checked during targeting/budget loop |
| **SLA exceeded** | HTTP **204** + Kafka `NO_BID` (`sla_exceeded`) |
| **Duplicate auctionId** | Redis idempotency; returns cached bid or **409 Conflict** |
| **Targeting** | Domain/device/floor rules order campaigns before budget deduct |

---

## 7. How to Run

### Prerequisites

- JDK 21, Maven (`mvnw`), Docker Desktop
- PostgreSQL on `localhost:5432` (`postgres` / `root`)
- Ports: 8080, 8081, 6379, 9092

### Docker (recommended)

Uses **local PostgreSQL**. Compose runs Redis, Kafka, and the app.

```bash
docker compose up --build -d
curl http://localhost:8081/actuator/health
```

**Test:**

```bash
curl -X POST http://localhost:8080/bid \
  -H "Content-Type: application/json" \
  -d '{"id":"auction-001","imp":[{"id":"1","banner":{"w":300,"h":250},"bidfloor":0.5}],"site":{"domain":"example.com"},"tmax":120}'

curl -X POST "http://localhost:8081/win/auction-001?price=1.10"

curl http://localhost:8081/auctions/auction-001
```

```bash
docker compose down
```

### IntelliJ

```bash
docker compose up -d redis kafka
```

Run `RtbEngineApplication` with `-Xms256m -Xmx512m`. Do **not** run Docker app and IntelliJ together.

### Maven

```bash
docker compose up -d redis kafka
./mvnw spring-boot:run
```

---

## 8. Troubleshooting

| Problem | Fix |
|---------|-----|
| API OK, DB empty | Query DB `postgres`, table `auction_log`; ensure Kafka is up |
| Kafka errors at startup | `docker compose up -d kafka`, wait 30s |
| JVM `hs_err` crash | Low RAM — use Docker **or** IntelliJ only; `-Xmx512m` |
| 404 on GET /auctions | Wait 2s after bid; bid must return 200 first |

---

## 9. Summary

**RTB Engine** is a Java mini-DSP that:

- Accepts OpenRTB-style bids on **Netty (8080)** with REST fallback **(8081)**.
- Uses **Redis** for atomic budgets and caching.
- Publishes **BID / NO_BID / WIN** events to **Kafka**.
- Persists to **PostgreSQL** via an async **Kafka consumer**.
- Exposes win notification, auction lookup, and Actuator health.

The **low-latency bid path** is separated from **event-driven persistence**, matching how production ad-tech systems are built.

---

## Project structure

```
rtb-engine/
├── src/main/java/com/rtb/rtb_engine/
├── src/main/resources/application.yaml
├── docker-compose.yml
├── Dockerfile
├── pom.xml
└── README.md
```
