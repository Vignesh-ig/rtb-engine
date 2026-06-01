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
├── RtbEngineApplication.java
├── config/          Kafka, Redis, Netty bootstrap
├── openrtb/        BidRequest, BidResponse models
├── bid/             Bid evaluation (controller, service, impl)
├── win/             Win notification
├── auctionlog/      Entity, repository, service, GET API
├── campaign/        Redis campaign budgets (Lua script)
├── event/           Kafka producer & consumer
└── netty/           NettyBidServer, BidHttpHandler
```

| Module | Responsibility |
|--------|----------------|
| `config` | `KafkaConfig`, `RedisConfig`, `NettyServerConfig` |
| `openrtb` | OpenRTB JSON DTOs |
| `bid` | `BiddingServiceImpl` — pricing, Redis, Kafka publish |
| `win` | `WinServiceImpl` — WIN events |
| `auctionlog` | JPA `auction_log`, `GET /auctions/{id}` |
| `campaign` | Seed budgets; atomic deduct in Redis |
| `event` | `AuctionEvent` → Kafka → DB consumer |
| `netty` | `POST /bid` on port 8080 |

Seeded campaigns: `camp-001`, `camp-002`, `camp-003`.

---

## 4. Architecture

```
SSP / Client
    │ POST /bid
    ▼
:8080 Netty ──► BiddingService ──► Redis (budget, cache)
                      │
                      └──► Kafka (rtb.auction.events)
                                │
                                ▼
                      Consumer ──► PostgreSQL (auction_log)

:8081 Spring ── POST /win ──► Kafka ──► DB
              GET /auctions ◄── JPA read
```

**Design:** The bid HTTP path does **not** wait for database writes. Kafka consumer persists asynchronously.

---

## 5. API Endpoints

### POST /bid — Submit bid (primary: Netty)

| | |
|---|---|
| **URL** | `http://localhost:8080/bid` (Netty) or `http://localhost:8081/bid` (REST) |
| **Method** | POST |
| **Content-Type** | `application/json` |

**Why:** Main DSP interface — what an SSP calls during an auction.

**Request example:**

```json
{
  "id": "auction-001",
  "imp": [{
    "id": "1",
    "banner": { "w": 300, "h": 250 },
    "bidfloor": 0.5
  }],
  "site": { "domain": "example.com", "page": "https://example.com/news" },
  "user": { "id": "user-123" },
  "tmax": 120
}
```

| HTTP | Meaning |
|------|---------|
| 200 | Bid placed — `BidResponse` JSON |
| 204 | No bid — empty body |
| 400 | Invalid JSON |

**Side effects:** Redis budget deduct, bid cache, Kafka `BID` or `NO_BID`.

---

### POST /win/{auctionId} — Win notification

| | |
|---|---|
| **URL** | `http://localhost:8081/win/auction-001?price=1.10` |
| **Response** | `202 Accepted` |

**Why:** SSP notifies the winning DSP of the clearing price for spend and reporting.

**Side effects:** Kafka `WIN` → consumer updates `auction_log`.

---

### GET /auctions/{auctionId} — Auction log

| | |
|---|---|
| **URL** | `http://localhost:8081/auctions/auction-001` |
| **200** | Latest `AuctionLog` JSON |
| **404** | Not found yet (wait after bid / check Kafka) |

**Why:** Verify Kafka → DB pipeline without SQL.

---

### Actuator (port 8081)

| Endpoint | Purpose |
|----------|---------|
| `GET /actuator/health` | Liveness (used by Docker) |
| `GET /actuator/metrics` | Micrometer metrics |
| `GET /actuator/prometheus` | Prometheus scrape |

---

## 6. Database

| Setting | Value |
|---------|--------|
| URL | `jdbc:postgresql://localhost:5432/postgres` |
| User / password | `postgres` / `root` |
| Table | `auction_log` (auto-created by Hibernate) |

```sql
SELECT * FROM auction_log ORDER BY created_at DESC;
```

Rows appear **1–2 seconds after bid** (Kafka consumer). Status: `BID`, `NO_BID`, `WIN`.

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
