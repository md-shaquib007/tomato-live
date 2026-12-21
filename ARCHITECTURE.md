# Tomato Live — Architecture

## System Architecture

```mermaid
flowchart LR
    Client["Customer / Restaurant / Rider / Eval"] -->|HTTPS + JWT| API["Spring MVC Controllers"]
    Stripe["Payment Provider"] -->|X-Signature HMAC| Webhook["PaymentWebhookController"]
    API --> AppSvc["Application Services"]
    Webhook --> PaySvc["PaymentWebhookService"]
    AppSvc --> State["OrderStateMachine & Domain Services"]
    State --> DAO["Explicit DAO Interfaces & Impls"]
    DAO --> PG[("PostgreSQL + Flyway")]
    DAO --> Redis[("Redis GEO + Heartbeats")]
    AppSvc -->|Outbox + AfterCommit| RMQ["RabbitMQ (tomato.dispatch.ready)"]
    RMQ --> Worker["DispatchWorker"]
    Worker --> DispatchSvc["DispatchService"]
    DispatchSvc --> DAO
    AppSvc -->|Events| SSE["SseTrackingService"]
    SSE -->|text/event-stream| Client
```

## Order State Machine

```mermaid
stateDiagram-v2
    [*] --> PLACED
    PLACED --> ACCEPTED: payment_status == SUCCEEDED (RESTAURANT)
    PLACED --> CANCELLED: CUSTOMER / ADMIN
    ACCEPTED --> READY: RESTAURANT
    ACCEPTED --> CANCELLED: CUSTOMER / ADMIN
    READY --> PICKED_UP: Assigned RIDER
    PICKED_UP --> DELIVERED: Assigned RIDER
```

## Dispatch Sequence

```mermaid
sequenceDiagram
    participant R as Restaurant
    participant O as OrderApplicationService
    participant DB as PostgreSQL
    participant Q as RabbitMQ
    participant W as DispatchWorker
    participant Geo as Redis GEO
    participant D as Rider

    R->>O: POST /api/orders/{id}/status (READY)
    O->>DB: Update order + insert outbox_event (commit)
    O->>Q: Publish OrderReadyEvent (afterCommit)
    Q->>W: Consume OrderReadyEvent
    W->>Geo: GEOSEARCH nearby riders within radius
    W->>DB: Create ACTIVE DispatchOffer (30s TTL)
    D->>O: POST /api/riders/{id}/offers/{offerId}/accept
    O->>DB: Lock Offer -> Lock Order -> Lock Rider -> Validate -> Assign
```

## Concurrency & Double-Assignment Prevention

1. **Pessimistic Row Locks**: `acceptOffer` acquires `SELECT ... FOR UPDATE` in deterministic order (`DispatchOffer` -> `Order` -> `Rider`) to prevent deadlocks and serialize competing acceptance transactions.
2. **Optimistic Versioning**: `@Version` on `OrderEntity`, `RiderEntity`, and `DispatchOfferEntity` provides a secondary guard against lost updates.
3. **Database Partial Unique Index**: `uq_assignments_active_order` on `assignments (order_id) WHERE status = 'ACTIVE'` guarantees at the database level that an order can never have two active assignments.
4. **Transactional Re-validation**: Inside the locked transaction, `expires_at`, `offer.status`, `order.assigned_rider_id`, `rider.online`, and `rider.current_load < rider.capacity` are all rechecked before committing.

## Redis Location Strategy

- `riders:geo` (Redis GEOSET) stores live `(longitude, latitude)` for fast `GEOSEARCH` radius queries.
- `rider:heartbeat:{riderId}` stores a TTL key (`RIDER_OFFLINE_SECONDS=60`). Riders without pings for 60s are treated as offline by `RiderOfflineScheduler` and `DispatchCandidateSelector`.
- `rider:location:{riderId}` (Redis Hash) holds the latest snapshot for low-latency `GET /api/orders/{id}` and ETA reads.
- Relational `rider_locations` history is persisted asynchronously (`@Async`) so 5-second location pings never block the HTTP thread.

## ETA Formula

```text
ETA (minutes) =
    ceil(haversine_distance_meters / speed_meters_per_minute)
  + (prep_buffer_minutes if status != PICKED_UP else 0)
  + (stale_location_buffer_minutes if location_age > stale_location_seconds else 0)
```

Returns `null` (unavailable) if no rider location has been recorded.

## Scaling Plan (50,000 Orders/Day)

- **Database**: Partition `rider_locations` and `payment_events` by month; add read replicas for `GET /api/orders/{id}` and `SupportService`.
- **Redis**: Use Redis Cluster or sharded GEO keys by city/geohash prefix to keep `GEOSEARCH` sub-millisecond.
- **RabbitMQ**: Scale `DispatchWorker` concurrency and prefetch count; dead-letter queue (`tomato.dispatch.dlq`) isolates poison messages.
- **SSE**: Offload fan-out to Redis Pub/Sub across multiple stateless Spring Boot instances so any node can push updates to connected clients.
