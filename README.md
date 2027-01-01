# ShopMesh — Microservices E-Commerce Platform with Generative AI

[![ShopMesh CI](https://github.com/Disha0222/Microservices_e-commerce/actions/workflows/ci.yml/badge.svg)](https://github.com/Disha0222/Microservices_e-commerce/actions/workflows/ci.yml)
[![Storefront Pages](https://img.shields.io/badge/Live%20Frontend-GitHub%20Pages-10b981)](https://disha0222.github.io/Microservices_e-commerce/)

**ShopMesh** is a production-structured Java 21 / Spring Boot 4.2 microservices e-commerce platform covering the complete customer lifecycle **from catalog search and ordering through mock payment and live shipment delivery tracking**, enriched with a dedicated **Spring AI Generative AI microservice** (description copywriter, natural language catalog search, and RAG shopping assistant).

---

## Problem Statement

Monolithic e-commerce backends tightly couple identity, catalog inventory, payment processing, order fulfillment, and AI capabilities in a single deployable. **ShopMesh** isolates each bounded context into an independent Spring Boot service with its own MySQL schema, declarative OpenFeign communication, Resilience4j fault tolerance, centralized JWT verification at the API Gateway, and containerized one-command orchestration.

---

## Key Features

### Core E-Commerce Lifecycle (Ordering to Delivering)
- **Authentication & RBAC (`user-service`, `:8081`)**: Customer registration (`POST /api/auth/register`), BCrypt password hashing, JWT issuance, rate limiting, and profile lookup (`GET /api/users/me`).
- **Product Catalog & Atomic Inventory (`product-service`, `:8082`)**: Public search, category/price filters, pagination, `ADMIN` CRUD with soft delete, and atomic SQL stock reservation (`UPDATE products SET stock = stock - ? WHERE id = ? AND active = true AND stock >= ?`).
- **Order Orchestration & Compensation (`order-service`, `:8083`)**: Price/name snapshots using `BigDecimal`, stock reservation via OpenFeign, Resilience4j timeouts & circuit breakers (`503` when downstream services fail), automatic stock compensation on payment decline (`FAILED`), and cancellation rollback.
- **Mock Payment Processing (`payment-service`, `:8084`)**: Idempotent payment execution, forced-failure simulation for testing stock restoration, refunds on cancellation, and owner/admin receipt lookup.
- **Shipment & Delivery Tracking (`delivery-service`, `:8086`)**: Automatic shipment creation upon `PAID` orders, tracking numbers (`SM-<orderId>-...`), multi-step timeline events (`CONFIRMED -> PACKED -> SHIPPED -> OUT_FOR_DELIVERY -> DELIVERED`), and status sync back to `order-service`.

### Generative AI Features (`ai-service`, `:8085`)
- **Admin Product Description Generator (`POST /api/ai/product-description`)**: Converts product name, category, and raw features into validated JSON (`title`, `description`, and 5 sanitized tags) with response caching.
- **Natural Language Search (`POST /api/ai/search`)**: Translates natural queries like `"black running shoes under 2000"` into allow-listed, bounds-clamped JSON filters (`category`, `minPrice`, `maxPrice`, `keywords[]`) and calls `product-service`'s REST API (never raw SQL).
- **RAG Shopping Assistant (`POST /api/ai/assistant`)**: Indexes catalog products into Spring AI's file-backed `SimpleVectorStore`, retrieves top-4 matching documents, treats product text strictly as untrusted data, and answers solely from catalog context (replying `"I don't know based on our current product catalog."` for off-topic questions).
- **Configurable `AiProvider`**: Supports **Google Gemini API** (`google-genai`), **Ollama** (`ollama`), and an offline **`demo`** fallback mode via `AI_PROVIDER`, `AI_MODEL`, and `AI_API_KEY`.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| Language & Runtime | Java 21 (LTS) |
| Framework | Spring Boot 4.2.1, Spring Cloud 2026.0.1 |
| Service Discovery & Gateway | Netflix Eureka, Spring Cloud Gateway (WebFlux) |
| Inter-Service & Resilience | OpenFeign (`feign-hc5`), Resilience4j (Circuit Breaker + TimeLimiter) |
| GenAI & RAG | Spring AI 2.1.1 (Google GenAI, Ollama, `SimpleVectorStore`) |
| Persistence & Migrations | Spring Data JPA, MySQL 8, Flyway |
| Security & API Docs | Spring Security, JJWT 0.13.0, BCrypt, `springdoc-openapi` (Swagger UI) |
| Testing & CI | JUnit 5, Mockito, MockMvc/WebTestClient, Testcontainers MySQL, GitHub Actions |
| Containers & Hosting | Docker, Docker Compose, Caddy HTTPS reverse proxy, Render Blueprint (`render.yaml`) |

---

## Architecture

![ShopMesh Architecture](docs/architecture.svg)

### Trust & Network Assumptions
1. **Database per service**: For demo simplicity, all five schemas (`user_db`, `product_db`, `order_db`, `payment_db`, `delivery_db`) live on a single MySQL 8 container initialized by `init-db.sql`, with strict schema isolation (no cross-schema joins or reads).
2. **Gateway-trusted headers**: `api-gateway` strips incoming `X-User-Id` and `X-User-Role` headers, validates the JWT, and injects verified headers downstream. Internal services sit on a private Docker network (`shopmesh-net`) and are not exposed publicly; services still enforce role and ownership checks internally.
3. **Internal paths blocked**: `api-gateway` rejects any external request to `/internal/**` with `403 Forbidden`.

---

## One-Command Local Run (Docker Compose)

1. Copy the environment template and set your values (never commit `.env`):
   ```bash
   cp .env.example .env
   ```
2. Start the entire stack (MySQL 8, Eureka, Gateway, 6 microservices, and Static Frontend):
   ```bash
   docker compose up --build
   ```
3. Access endpoints:
   - **Storefront & Admin UI**: `http://localhost:3000` (or open `frontend/index.html` via static server)
   - **API Gateway**: `http://localhost:8080`
   - **Eureka Dashboard**: `http://localhost:8761`
   - **Swagger UI per service** (when ports mapped locally): `http://localhost:<service-port>/swagger-ui.html`
4. Seeded demo credentials (dev/docker profile only; disabled in `prod`):
   - **Admin**: configured via `DEMO_ADMIN_EMAIL` / `DEMO_ADMIN_PASSWORD` in `.env` (see `.env.example` / `docker-compose.yml`).
   - **Customer**: register via UI or `POST /api/auth/register`.

---

## Environment Variables

| Variable | Default / Example | Description |
| :--- | :--- | :--- |
| `DB_ROOT_PASSWORD` | `change_me_root_password` | MySQL root password |
| `DB_HOST` / `DB_PORT` | `mysql` / `3306` | MySQL host & port |
| `DB_USER` / `DB_PASSWORD` | `shop` / `change_me_db_password` | Shared demo MySQL user |
| `JWT_SECRET` | *(32+ char secret)* | HMAC-SHA256 signing & verification secret |
| `JWT_EXPIRATION_MS` | `86400000` | JWT lifetime in milliseconds |
| `ALLOWED_ORIGINS` | `http://localhost:3000,...` | CORS allowed origins on `api-gateway` |
| `AI_PROVIDER` | `demo` | `demo`, `google-genai`, or `ollama` |
| `AI_MODEL` | `gemini-2.5-flash` | Chat model name |
| `AI_EMBEDDING_MODEL` | `gemini-embedding-001` | Embedding model name |
| `AI_API_KEY` | *(empty in demo)* | Google Gemini API key (keep secret!) |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | Ollama daemon URL when `AI_PROVIDER=ollama` |

---

## API Reference (Through Gateway `:8080`)

| Service | Method | Endpoint | Auth |
| :--- | :--- | :--- | :--- |
| `user-service` | `POST` | `/api/auth/register` | Public |
| `user-service` | `POST` | `/api/auth/login` | Public |
| `user-service` | `GET` | `/api/users/me` | Authenticated |
| `user-service` | `GET/POST/PUT/DELETE` | `/api/users/me/addresses` | Authenticated |
| `product-service` | `GET` | `/api/products?q=&category=&minPrice=&maxPrice=&page=&size=` | Public |
| `product-service` | `GET` | `/api/products/{id}` | Public |
| `product-service` | `POST` | `/api/products` | `ADMIN` |
| `product-service` | `PUT` | `/api/products/{id}` | `ADMIN` |
| `product-service` | `DELETE` | `/api/products/{id}` | `ADMIN` (soft delete) |
| `order-service` | `POST` | `/api/orders` | Authenticated |
| `order-service` | `GET` | `/api/orders` | Authenticated (own orders) |
| `order-service` | `GET` | `/api/orders/{id}` | Owner or `ADMIN` |
| `order-service` | `POST` | `/api/orders/{id}/cancel` | Owner |
| `payment-service` | `POST` | `/api/payments/upi/intent` | Authenticated (UPI QR + deep links) |
| `payment-service` | `GET` | `/api/payments/order/{orderId}` | Owner or `ADMIN` |
| `delivery-service` | `GET` | `/api/deliveries/order/{orderId}` | Owner or `ADMIN` |
| `delivery-service` | `GET` | `/api/deliveries/{id}` | Owner or `ADMIN` |
| `delivery-service` | `GET` | `/api/deliveries` | `ADMIN` |
| `delivery-service` | `PATCH` | `/api/deliveries/{id}/status` | `ADMIN` |
| `ai-service` | `POST` | `/api/ai/product-description` | `ADMIN` |
| `ai-service` | `POST` | `/api/ai/search` | Public |
| `ai-service` | `POST` | `/api/ai/assistant` | Authenticated |
| `ai-service` | `POST` | `/api/ai/admin/reindex` | `ADMIN` |

All services return uniform JSON errors `{timestamp, status, error, message, path}` via `@RestControllerAdvice`.
Postman collection: [`postman/ShopMesh.postman_collection.json`](postman/ShopMesh.postman_collection.json).

---

## Live Deployment Options

- **Live Storefront UI (GitHub Pages)**: https://disha0222.github.io/Microservices_e-commerce/
- **GitHub Actions CI**: https://github.com/Disha0222/Microservices_e-commerce/actions *(runs `mvn -B test` including Testcontainers MySQL + packages all 8 services on every push to `main`)*

### Option 1: Single VM (Oracle Cloud Always Free / VPS, `shopmesh.com`) — Recommended for Live Backend
Runs all 8 Java containers + MySQL + Caddy automatic HTTPS (`Caddyfile`):
1. Point your DNS `A` records (`shopmesh.com` and `www.shopmesh.com`) to your server's public IP.
2. In `.env`, set production secrets (`DB_ROOT_PASSWORD`, `DB_PASSWORD`, strong 32+ char `JWT_SECRET`), `DOMAIN=shopmesh.com`, `CADDY_ADDRESS="shopmesh.com, www.shopmesh.com"`, and `ALLOWED_ORIGINS="https://shopmesh.com,https://www.shopmesh.com"`.
3. Start the production stack:
```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
```
- Only ports `80` and `443` are exposed publicly via Caddy (automatic Let's Encrypt HTTPS for `https://shopmesh.com`).
- JVM heap limits (`-Xmx192m` / `-Xmx256m`) keep container memory footprints predictable.
- Schedule daily backups via cron: `mysqldump -u root -p"$DB_ROOT_PASSWORD" --all-databases > backup.sql`.

### Option 2: Render Blueprint + GitHub Pages
- [`render.yaml`](render.yaml) defines Render services for `eureka-server`, `api-gateway`, core services, and `ai-service` using an external managed MySQL host (`DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASSWORD`).
- Note: Render's free tier does not include a persistent MySQL database or private Docker Compose mesh for 8 Spring Boot services, so free-tier testing works best with an external MySQL database (e.g. Aiven/TiDB Cloud) or a reduced core stack (`eureka-server`, `api-gateway`, `user-service`, `product-service`, `order-service`).
- `frontend/` is pure static HTML/CSS/JS and can be hosted directly on **GitHub Pages** (auto-detects `http://localhost:8080` locally, same-origin behind Caddy, or any remote Gateway via `?api=https://your-gateway-url`).

---

## Limitations & Future Work

- **Synchronous Compensation vs Saga**: Order cancellation and payment failure compensation execute synchronously via OpenFeign. Moving to **RabbitMQ or Kafka with a Transactional Outbox** would guarantee eventual consistency even across mid-flight network partitions.
- **External Payment & Carrier APIs**: `payment-service` and `delivery-service` simulate payment authorization and courier progression; real Stripe/Razorpay webhooks and shipping carrier APIs are intentionally out of scope.
- **Vector Store Scale**: `ai-service` persists embeddings in `SimpleVectorStore` (`vector-store.json`) for zero-infra portability; production scale can swap cleanly to `pgvector`, Qdrant, or Redis via Spring AI's `VectorStore` abstraction.
