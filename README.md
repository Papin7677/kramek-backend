# Krámek

[![ci](https://github.com/Papin7677/kramek-backend/actions/workflows/ci.yml/badge.svg)](https://github.com/Papin7677/kramek-backend/actions/workflows/ci.yml)

A Czech coffee e-shop built to show production-grade e-commerce backend work: stock that can't be oversold, payments that survive duplicates and outages, and Czech integrations (QR Platba, GoPay, Packeta, Heureka).

[![Krámek showcase: shopping, card and transfer payments, and the admin](docs/showcase.gif)](docs/showcase.mp4?raw=true)

[Download the sharper video](docs/showcase.mp4?raw=true) (69 seconds, 4 MB, no sound).

This repository holds the backend (Java 21, Spring Boot 4, PostgreSQL 18) and the browser tests. The React frontend lives in [kramek-frontend](https://github.com/Papin7677/kramek-frontend).

## Run it

You need Git and Docker. The two repositories must sit next to each other in folders named `backend` and `frontend`:

```bash
mkdir kramek && cd kramek
git clone https://github.com/Papin7677/kramek-backend.git backend
git clone https://github.com/Papin7677/kramek-frontend.git frontend
cd backend
docker compose --profile shop up -d --build
```

| Address | What |
| --- | --- |
| http://localhost:5173 | The shop |
| http://localhost:5173/admin | The admin: `admin@kramek.example` / `change-me-now`, or read-only `demo@kramek.example` / `demo` |
| http://localhost:8025 | Mailpit, where the emails land |

No accounts are needed. Card payments go to a fake gateway page served by WireMock, and Packeta is a mock.

## Interesting problems

- **Overselling.** One conditional `UPDATE` per SKU checks and reserves stock in the same statement. [`StockRaceTest`](src/test/java/cz/kramek/checkout/StockRaceTest.java) sends 20 buyers after 5 bags at the same instant; exactly 5 succeed.
- **Payments.** An order is paid only on a state this server read from GoPay. Duplicate notifications, a second payment for the same order, timeouts and failed refunds each have a test in [`GoPayFlowTest`](src/test/java/cz/kramek/payment/GoPayFlowTest.java).
- **Late payments.** Money that arrives after the reservation expired gets its stock back if it is still free, and is refunded if not.
- **Double clicks.** Checkout carries an idempotency key, so a retry returns the same order.
- **Money.** Whole haléře everywhere, VAT per line, shipping VAT split by each rate's share of the goods ([ADR 2](docs/adr/0002-money-in-halere.md)).
- **Side effects.** Emails, packets and refunds run from events after the commit. Failed ones stay in the database and are retried.
- **A demo open to strangers.** Emails are stored instead of sent, old orders are deleted nightly, and the read-only login, whose password is public, sees no personal data.

## Architecture

One deployable application split into modules ([ADR 1](docs/adr/0001-modular-monolith.md)). [`ModularityTest`](src/test/java/cz/kramek/ModularityTest.java) fails the build when a module touches another's internals or two depend on each other.

```mermaid
flowchart TD
  admin --> order & payment & shipping & catalog & notification
  feed --> checkout
  checkout --> cart & payment & shipping & order & catalog
  payment -. listens .-> order
  shipping -. listens .-> order
  notification -. listens .-> order
  order --> catalog
  cart --> catalog
```

`shared` (money, VAT, paging) is left out of the picture.

## Develop

```bash
docker compose up -d                                        # PostgreSQL (port 5433), Mailpit, WireMock
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev       # API docs: http://localhost:8080/swagger-ui.html
```

| Tests | Command |
| --- | --- |
| Unit and integration, against a real PostgreSQL in Testcontainers | `./mvnw test` |
| Browser: whole orders, accessibility (WCAG 2.2 AA) and layout, against the running shop | `cd e2e && npm ci && npx playwright install chromium && npm test` |

Settings come from environment variables or a `.env` file; [`.env.example`](.env.example) lists them.

**A real GoPay sandbox payment.** Fill the sandbox values into `.env`, run `cloudflared tunnel --url http://localhost:5173`, put its address into `PUBLIC_BASE_URL`, restart the backend and order through that address. GoPay can't reach `localhost`, hence the tunnel.

## Deploy

1. On a server with Docker, create `~/kramek` with [`deploy/compose.prod.yml`](deploy/compose.prod.yml) and a `.env` made from [`deploy/env.example`](deploy/env.example). Point the domain's A record at the server and open ports 80 and 443; Caddy gets the certificate by itself.
2. In **both** GitHub repositories set the variable `DEPLOY_HOST` and the secrets `DEPLOY_KEY` and `DEPLOY_KNOWN_HOSTS`. In this one also set the variable `FRONTEND_REPO` to `owner/name`, which turns on the browser tests in CI.
3. Push to `main`. When every test has passed, CI publishes the image and updates the server. To roll back, set `API_TAG` or `WEB_TAG` in `.env` to an older commit hash.

## Honest limits

- Packeta's live client is written against its documentation and tested against a stub. It has never talked to the real service, which needs a business account.
- GoPay runs in its sandbox at most; no real money moves.
- The rate limit counts in memory, so it fits one server.
- The VAT handling is for demonstration, not tax advice.
