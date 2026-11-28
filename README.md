# SeatLock

[![CI](https://github.com/Devisri4/seatlock/actions/workflows/ci.yml/badge.svg)](https://github.com/Devisri4/seatlock/actions/workflows/ci.yml)

Movie ticket booking built around one hard problem:
**many people click the same seat at the same moment, and exactly one of them gets it.**

**Live demo: https://seatlock-lake.vercel.app** <sub>(free hosting — the first request can take a minute while the server wakes up)</sub>
Open it in two browsers and pick the same seat: the other browser sees it turn yellow within a second.
**API docs:** https://seatlock-api-rtwk.onrender.com/swagger-ui.html

## The proof

A JUnit test fires **500 parallel HTTP requests at one seat** and checks the result. It runs on every push against
real Postgres 16 and Redis 7 (Testcontainers in GitHub Actions):

| Attack | Result | What stops it |
|---|---|---|
| 500 guests lock and pay for the same seat | 1 booking · 499 × `409 Conflict` | Atomic Redis lock (Lua) |
| One guest fires 500 checkouts with different keys | 1 booking · 499 × `409` | `booking_seats` primary key |
| One payment reported 500 times | 1 confirmation · 499 × "already confirmed" | Conditional "claim payment" update |
| 250 Razorpay webhooks + 250 browser reports at once | 1 confirmation · 1 ticket | Event dedupe + the same claim |

## Features

- **Browse** — 6 films now showing, 2 coming soon, 3 cinemas in Hyderabad, showtimes by day; search and language filters.
- **Live seat map** — available, selected, locked by others and booked seats, updated in every open browser (WebSockets).
- **5-minute lock** — the whole selection is locked at once (all seats or none), with a countdown.
- **Guest checkout** — name, email and phone; no account. A random booking reference like `SL-7K3PQ9XD`.
- **Real payment flow** — Razorpay in **test mode** (no real money): server-side signature checks, signed webhooks,
  duplicate-safe processing, and an automatic full refund if money arrives after the seats were released.
- **QR tickets** — printable ticket; the QR code only holds a link with a random ticket reference.
- **Find my booking** — reference + email from any device; "My bookings" in the same browser.

## How it works

Redis coordinates, Postgres decides. A seat lock is one Lua script in Redis that expires by itself; a booking is a
Postgres row whose seats are protected by a primary key, and every status change is one conditional SQL update that
only one request can win. Full write-up with diagrams: **[docs/architecture.md](docs/architecture.md)**.

```
lock seats   Redis   Lua: if no seat is someone else's, SET them all PX 300000      all or none, expires by itself
checkout     Postgres INSERT booking PENDING + booking_seats (seat_id PK)           one active booking per seat
pay          Razorpay → HMAC-SHA256 checked → one transaction:
                 claim payment (WHERE status IN ('CREATED','FAILED'))               a payment counts once
                 booking CONFIRMED (WHERE status = 'PENDING' AND not expired)
                 seats SOLD (WHERE status = 'AVAILABLE', version + 1), ticket
live         WebSocket /topic/shows/{id}/seats → every open browser
```

## Tech stack

| | |
|---|---|
| Backend | Java 21, Spring Boot 3.5, Spring Data JPA, Flyway, Spring WebSocket (STOMP), Lettuce, ZXing, springdoc-openapi |
| Data | PostgreSQL on Neon, Redis on Upstash (H2 and in-memory stores locally, no setup) |
| Payments | Razorpay test mode (simulated gateway with the same signature checks when no keys are set) |
| Frontend | React 18, React Router, Vite 5, Tailwind CSS, STOMP.js |
| Testing | JUnit 5, Testcontainers (Postgres + Redis), MockRestServiceServer, Vitest, Testing Library |
| CI/CD and hosting | GitHub Actions, Docker, Render (API), Vercel (page) |

Security: Razorpay signatures checked on the server (constant-time), per-visitor rate limit that a fake
`X-Forwarded-For` can't dodge, CORS locked to the site, security headers, unguessable references, keys only from
environment variables, non-root Docker image.

## Run it locally

```bash
cd backend && ./mvnw spring-boot:run            # API on :8080 with the demo catalog, in-memory DB, simulated payments
cd ../frontend && npm install && npm run dev    # page on :5173
```

Environment variables (all optional locally): `DATABASE_URL`, `REDIS_URL`, `FRONTEND_ORIGIN`, `RAZORPAY_KEY_ID`,
`RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` (API) and `VITE_API_URL` (page). See `backend/.env.example`.

### Razorpay test mode

1. Sign up at razorpay.com (free), stay in **Test Mode**, create API keys (`rzp_test_...`).
2. Set `RAZORPAY_KEY_ID` and `RAZORPAY_KEY_SECRET` on the API.
3. Webhooks → add `https://<api>/api/payments/webhook` with events `payment.captured`, `payment.failed`, `order.paid`,
   and set the same secret as `RAZORPAY_WEBHOOK_SECRET`.
4. Pay with Razorpay's test cards or test UPI ID `success@razorpay`. No real money moves.
