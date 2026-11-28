# SeatLock — architecture

SeatLock is a movie-ticket booking system built around one hard problem: many people click the same seat at the
same moment, and exactly one of them gets it. This page explains how, in the order a booking happens.

## System

```mermaid
flowchart LR
    B["Browser<br/>React + Vite (Vercel)"]
    API["Spring Boot API<br/>Java 21 (Render, Docker)"]
    PG[("PostgreSQL<br/>Neon")]
    R[("Redis<br/>Upstash")]
    RZ["Razorpay<br/>test mode"]

    B -- "REST: browse, lock, checkout, verify" --> API
    API -- "STOMP over WebSocket:<br/>live seat changes" --> B
    B -- "Checkout popup" --> RZ
    RZ -- "signed webhook" --> API
    API -- "orders, refunds" --> RZ
    API -- "movies, shows, seats,<br/>bookings, payments, tickets" --> PG
    API -- "seat locks (5 min expiry),<br/>rate-limit counters" --> R
```

| Part | Responsibility |
|---|---|
| **Postgres** | Everything permanent, and the final authority on who owns a seat. |
| **Redis** | Short-lived coordination: seat locks that expire by themselves, rate-limit counters. Losing Redis can never cause a double booking. |
| **WebSocket** | Every lock, release, sale and expired lock is pushed to every open seat map. |
| **Razorpay** | Payments in test mode. The server checks every signature; the browser's "paid" is never trusted. |

Packages: `catalog` (movies, cinemas, screens, demo data), `show` (seat maps), `hold` (seat locks), `booking`
(checkout, lifecycle, expiry job), `payment` (gateways, verification, webhooks, refunds), `ticket` (QR tickets),
`live` (WebSocket), `ratelimit`, `config`.

## Data model

```mermaid
erDiagram
    movies ||--o{ shows : "is shown in"
    cinemas ||--|{ screens : has
    screens ||--|{ screen_seats : "physical seats"
    screens ||--o{ shows : hosts
    shows ||--|{ seats : "sellable seats"
    screen_seats ||--o{ seats : "copied into each show"
    shows ||--o{ bookings : ""
    bookings ||--o{ booking_seats : "owns (while PENDING/CONFIRMED)"
    seats ||--o| booking_seats : "PK seat_id"
    bookings ||--o| payments : "one order"
    bookings ||--o| tickets : "when CONFIRMED"
```

* A **physical seat** (`screen_seats`: Audi 1, row J, seat 3, recliner) exists once. Every **show** gets its own
  sellable copy in `seats`, with its own price, `status` (AVAILABLE/SOLD) and `version`. The same physical seat can
  be sold for one show and free for another.
* `booking_seats.seat_id` is a **primary key**: a seat can belong to at most one *active* booking. Rows are deleted
  when a booking expires or is cancelled, which is what frees the seat.
* Unique keys: `bookings.booking_reference`, `bookings.idempotency_key`, `payments.booking_id`,
  `payments.gateway_order_id`, `payments.gateway_payment_id`, `payment_events.event_id`, `tickets.ticket_reference`.
* Schema changes are Flyway migrations `V1`–`V5`; Hibernate only validates that the entities match.

## Booking lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING: checkout (seats locked by this guest)
    PENDING --> CONFIRMED: verified payment, in time
    PENDING --> EXPIRED: 5 minutes passed (expiry job)
    PENDING --> CANCELLED: guest gave up
    PENDING --> REFUND_PENDING: payment arrived too late
    EXPIRED --> REFUND_PENDING: payment arrived too late
    CANCELLED --> REFUND_PENDING: payment arrived too late
    REFUND_PENDING --> REFUNDED: refund done (retried every minute until it is)
    CONFIRMED --> [*]
```

Every arrow is **one conditional SQL update** (`UPDATE bookings SET status = ? WHERE id = ? AND status IN (...)`).
If two requests try to move the same booking at once, the database lets exactly one through; the other sees
"0 rows changed" and answers like a repeat.

## From click to ticket

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser
    participant A as API
    participant R as Redis
    participant P as Postgres
    participant Z as Razorpay

    B->>A: POST /api/shows/{id}/locks {seatIds}
    A->>R: Lua: if no seat is someone else's, SET all with PX 300000
    A-->>B: 200 locked until …  (or 409 "Seat F7 was just taken")
    A--)B: WebSocket: seats HELD (to everyone)
    B->>A: POST /api/bookings + Idempotency-Key {seats, name, email, phone}
    A->>P: INSERT booking PENDING + booking_seats (PK seat_id)
    A->>Z: create order (amount in paise)
    A-->>B: booking reference + order id
    B->>Z: Razorpay Checkout
    Z-->>B: payment id + signature
    B->>A: POST /api/payments/verify
    A->>A: HMAC-SHA256(order|payment, key secret) == signature?
    A->>P: one transaction: claim payment, booking CONFIRMED, seats SOLD, ticket
    A-->>B: CONFIRMED + ticket reference
    A--)B: WebSocket: seats SOLD (to everyone)
    Z->>A: webhook payment.captured (signed, may repeat)
    A->>P: event id seen? -> "duplicate"; else same confirm path (already done -> no-op)
```

## Three lines of defence against double booking

| Line | What it stops | How |
|---|---|---|
| 1. Redis lock | Two guests locking the same seat | One Lua script checks and sets all seats of a selection; Redis runs a script as one step. All seats or none. |
| 2. `booking_seats` primary key | Two active bookings for one seat, even if Redis let both through | The second INSERT fails; the guest gets 409. |
| 3. Conditional updates | Double confirmation, double payment processing | `... WHERE status = 'PENDING'` and `... WHERE status IN ('CREATED','FAILED')` can only succeed once; seats go `AVAILABLE -> SOLD` with `version + 1` and the whole confirmation rolls back if any seat wasn't available. |

The proof is `ConcurrencyProofTest`: 500 parallel HTTP requests, run on Postgres 16 + Redis 7 in CI on every push.

| Attack (500 parallel requests) | Result |
|---|---|
| 500 guests lock and pay for one seat | 1 booking, 499 × 409 |
| One guest, 500 checkouts with different keys (Redis lets all through) | 1 booking, 499 × 409 from the database |
| One payment reported 500 times | 1 confirmation, 499 × "already confirmed" |
| 250 webhooks + 250 browser reports of one payment | 1 confirmation, 1 ticket |

## Payments (Razorpay test mode)

* **Signatures**: checkout callback `HMAC-SHA256(order_id + "|" + payment_id, key_secret)`; webhook
  `HMAC-SHA256(raw body, webhook_secret)`; compared in constant time. The webhook body is read as raw text so the
  exact signed bytes are checked.
* **Idempotency**: one order per booking (`payments.booking_id` unique); the first verified payment claims the order;
  webhook event ids are stored once (`payment_events`). Repeats get the same answer as the first time.
* **Late payment**: if money arrives after the booking expired, the seats are *not* handed out (they may already be
  someone else's). The payment is recorded, the booking becomes `REFUND_PENDING`, and a full refund is issued; a job
  retries failed refunds every minute.
* **Failed payment**: the booking stays `PENDING`, so the guest can try again until the lock ends.
* **No keys configured** (local runs, tests, a fresh deploy): a simulated gateway signs fake payments with the same
  HMAC code, so the exact same verification and confirmation path runs.

## Timing and clean-up

* Seat locks: 5 minutes, enforced by Redis key expiry. A timer per lock announces "available again" over WebSocket.
* Bookings: a PENDING booking ends with its lock. `BookingExpiryJob` runs every 15 s and is idempotent. The countdown
  in the browser is only a display; the server decides.
* Demo catalog: `CatalogSeeder` keeps 4 days of shows ahead and removes unbooked shows older than 2 days, nightly.

## Edge cases handled

| Case | Behaviour |
|---|---|
| Seat sold between "is it free?" and "lock it" | Re-checked after locking; the lock is released and 409 returned. |
| Guest changes the selection | Locking a new selection releases the guest's other seats for that show. |
| Double click / retry of checkout | Same `Idempotency-Key` returns the same booking and order; the browser keeps the key per selection. |
| Same key reused for different seats | 422. |
| Redis down | Locks and the rate limit fail; confirmations still only happen through Postgres, so nothing is sold twice. |
| Payment window closed / card declined | Booking stays PENDING; seats stay locked until the timer ends. |
| Someone guesses booking references | References are random (30^8 ≈ 656 billion); lookup needs the guest's id or the booking's email; same 404 either way; rate limited. |
| QR code leaks | It only contains a link with a random ticket reference; the ticket page shows no email or phone number. |

## API

Interactive documentation: **`/swagger-ui.html`** on the API (spec at `/v3/api-docs`). Errors are RFC 9457 problem
details (`{"status":409,"detail":"Seat F7 was just taken by someone else"}`). Guests send a random UUID as
`X-Guest-Id`; checkout also needs an `Idempotency-Key`.

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/movies?q=&genre=&language=` | Films, newest first |
| GET | `/api/movies/{slug}` | Film + showtimes by day and cinema |
| GET | `/api/cinemas` | Cinemas |
| GET | `/api/shows/{showId}` | Seat map (AVAILABLE / HELD / SOLD, seat types, prices) |
| POST / DELETE | `/api/shows/{showId}/locks` | Lock a selection for 5 minutes (all or none) / release |
| GET | `/api/shows/{showId}/holds/mine` | Seats this guest has locked |
| POST | `/api/bookings` | Checkout: PENDING booking + payment order |
| GET | `/api/bookings/mine` | This guest's bookings |
| GET | `/api/bookings/{reference}?email=` | Find a booking (guest or email) |
| GET | `/api/bookings/{reference}/checkout` | Resume checkout |
| DELETE | `/api/bookings/{reference}` | Cancel while pending |
| POST | `/api/payments/verify` | Razorpay Checkout result (signature checked) |
| POST | `/api/payments/simulate` | Demo payment when Razorpay isn't configured |
| POST | `/api/payments/webhook` | Razorpay webhook (signature checked, deduplicated) |
| GET | `/api/tickets/{ticketReference}` and `/qr.svg` | Public ticket and its QR code |
