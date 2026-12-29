# ShopMesh Architecture & Interview Learning Notes

## 1. Service Discovery (Netflix Eureka)
- Each microservice registers its host/port and health heartbeat with `eureka-server` (`:8761`).
- Instead of hardcoding IP addresses, `api-gateway` (`lb://order-service`) and OpenFeign clients (`@FeignClient(name = "product-service")`) resolve live instances from Eureka's client-side registry cache.
- Trade-off: Eureka defaults to eventual consistency (AP in CAP) and caches registry entries locally for 30s, so Spring Cloud Gateway + LoadBalancer can continue routing briefly even if Eureka restarts.

## 2. API Gateway & Trust Model
- `api-gateway` (`:8080`, Spring Cloud Gateway WebFlux) is the single public ingress.
- `JwtAuthGlobalFilter`:
  1. Strips incoming `X-User-Id` and `X-User-Role` headers to prevent client spoofing.
  2. Blocks `/internal` and `/internal/**` with `403 Forbidden`.
  3. Validates HMAC-SHA256 JWT tokens signed by `user-service` using `JWT_SECRET`.
  4. Propagates `X-User-Id`, `X-User-Role`, and `X-Correlation-Id` downstream.
- Defense in depth: downstream services still enforce role (`ADMIN` vs `CUSTOMER`) and resource ownership (`order.userId == X-User-Id`) inside Spring Security + service methods.

## 3. Database Per Service & Snapshots
- Schemas: `user_db`, `product_db`, `order_db`, `payment_db`, `delivery_db` (Flyway-managed, `ddl-auto=validate`).
- Services never query another service's database tables directly; cross-service reads use REST via OpenFeign.
- `order_items` stores `name_snapshot` and `price_snapshot` (`BigDecimal`, never `double`) so catalog edits never rewrite historical receipts.

## 4. Atomic Stock Reservation & Compensation vs Full Saga
- `product-service` executes `UPDATE products SET stock = stock - :qty WHERE id = :id AND active = true AND stock >= :qty`, guaranteeing two concurrent checkouts cannot oversell the final unit.
- `order-service` wraps Feign calls in Resilience4j circuit breakers + timeouts:
  - Business 4xx errors (`404`, `409`) are excluded from tripping the circuit breaker.
  - Downstream outages/timeouts trigger fallback -> clean `503 Service Unavailable`.
  - Payment failures trigger synchronous compensation (`PATCH /internal/products/{id}/stock` with `+qty`) and persist order status `FAILED` in a separate transaction boundary.
- Why not a full Saga? A true distributed saga uses an asynchronous message broker (Kafka/RabbitMQ) + Transactional Outbox for guaranteed eventual retry if compensation itself fails mid-network.

## 5. End-to-End Ordering to Delivery Lifecycle
- Order creation flow: `CREATED` -> stock reserved -> mock payment -> `PAID` -> shipment created in `delivery-service` -> `CONFIRMED` with tracking ID (`SM-<orderId>-...`).
- Fulfillment progression (`delivery-service`): `CONFIRMED -> PACKED -> SHIPPED -> OUT_FOR_DELIVERY -> DELIVERED` (recording `delivery_events` and synchronizing `SHIPPED` / `DELIVERED` back to `order-service`).

## 6. Generative AI & RAG Safeguards (`ai-service`)
- `AiProvider` abstraction supports Google Gemini (`spring-ai-starter-model-google-genai`), Ollama (`spring-ai-starter-model-ollama`), and deterministic local `demo` fallback via `AI_PROVIDER`, `AI_MODEL`, and `AI_API_KEY`.
- **Natural language search**: LLM outputs structured JSON `{category, minPrice, maxPrice, keywords[]}` which is validated against an allow-listed category map, clamped to valid numeric bounds, stripped of non-alphanumeric characters, and executed via `product-service`'s REST API (never raw SQL).
- **RAG shopping assistant**: Products are embedded into Spring AI's file-backed `SimpleVectorStore` (`vector-store.json`), refreshed every 10 minutes via `@Scheduled` and manually via `POST /api/ai/admin/reindex`. At query time, top-4 documents are retrieved; the system prompt treats product text strictly as untrusted data and enforces `"I don't know based on our current product catalog."` when context is insufficient.
