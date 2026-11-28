# SeatLock — Plan

SeatLock is a ticket booking system for shows and events, built around one hard problem:
**many people trying to book the same seat at the same moment, and only one of them getting it.**

## Features

| Feature | What the user sees | Engineering behind it |
|---|---|---|
| Browse shows | List of events, show times, seat map | REST API, Postgres |
| Live seat map | A seat turns grey for everyone the moment someone holds it | WebSockets (STOMP) |
| Seat hold with timer | Seats are held for 5 minutes, then released automatically | Redis `SET NX EX` (atomic, expires by itself) |
| No double booking | A seat can only ever be sold once | DB transaction + unique constraint + optimistic locking |
| Safe "Pay" button | Clicking Pay twice never books or charges twice | Idempotency key stored with the booking |
| My bookings | List of confirmed tickets | REST API |
| Rate limit | One visitor can't flood the API | Redis counter per visitor |

Payment is **simulated** (no real money, no Stripe) — the point is the booking flow, not payments.

## Architecture

```
React (Vercel)
   |  REST: browse, hold, pay        |  WebSocket: live seat updates
   v                                 v
Spring Boot API (Render)
   |                         |
   v                         v
Postgres (Neon)          Redis (Upstash)
shows, seats, bookings,  seat holds with expiry,
idempotency keys         rate-limit counters
```

## Key decisions (interview talking points)

| Decision | Why |
|---|---|
| Holds live in Redis, bookings in Postgres | Holds are short-lived and very frequent; Redis expiry removes them for free. Bookings are permanent and need transactions. |
| Redis `SET key value NX EX 300` for a hold | One atomic command: "take this seat only if nobody has it, and forget it after 5 minutes". No race between check and set. |
| Unique constraint on (show, seat) for confirmed bookings | Last line of defence: even if two requests slip past Redis, the database refuses the second one. |
| Idempotency key on payment | Network retries and double clicks are normal; the same key returns the same booking instead of a new one. |
| Concurrency test as proof | A JUnit test fires 500 parallel requests at one seat and asserts exactly 1 booking. This number goes in the README. |
| Guest sessions instead of full sign-up | Keeps scope small; auth was already shown in other projects. |
| Free tools only | Neon, Upstash Redis, Render, Vercel free tiers; Testcontainers for Postgres/Redis in CI. |

## Build steps

| # | Step | Done when | Status |
|---|---|---|---|
| 1 | Repo, Spring Boot + React skeletons, CI, Flyway schema (shows, seats, bookings) | Build + tests green in CI | Done |
| 2 | Shows and seat map API (read-only), seed demo data | API tests pass | Done |
| 3 | Seat hold in Redis: hold, release, auto-expire (Testcontainers Redis in tests) | Tests pass | Done |
| 4 | Booking + payment: transaction, unique constraint, idempotency key | Tests pass | Done |
| 5 | Concurrency proof: 500 parallel requests on one seat -> exactly 1 booking | Test passes in CI | Done |
| 6 | WebSockets: live seat updates to every open browser | Two browsers see each other's holds | Done |
| 7 | React UI: show list, seat map, hold timer, checkout, my bookings | Works in the browser | Done (live bookings made on the deployed site) |
| 8 | Rate limit, deploy (Neon + Upstash + Render + Vercel), README, screenshots | Live demo link | Done: https://seatlock-lake.vercel.app (screenshots pending) |

Done when the live site lets two people fight over one seat, only one gets it, and CI proves it with the
500-request test.

## Phase 2 — cinema booking (decided 2026-11-28)

Devi's extended spec (movies, cinemas, real payments, tickets), built on the existing system.

| Decision | Why |
|---|---|
| Keep Java + Spring Boot, extend it (no Node/Express rewrite) | The hard parts (atomic Redis locks, idempotency, 500-request proof) already work and are live; Java fits the SDE / Java roles this project targets. |
| Dark cinematic theme (black/charcoal, purple + electric-blue accents) | Devi's spec; looks like a commercial movie-booking site. Same component structure, new look. |
| Razorpay in **test mode** | Free, no card, no real money, but real server-side signature checks, webhooks and refunds. Never trust the browser's "payment succeeded". |
| Original poster art, no real movie posters | Real posters are copyrighted. |
| No customer login; no admin panel for now | Guest checkout with a non-guessable booking reference; seed data replaces admin screens (admin can come last if time allows). |

| # | Step | Done when | Status |
|---|---|---|---|
| 9 | Cinema catalog: movies, cinemas, screens, physical seats, showtimes, per-show seats (`show_seats`); Flyway V2 keeps existing data; dark theme; home (Now Showing), movie details, showtime picker | API + UI tests pass, live site shows movies | Done (local tests green; CI + live check on push) |
| 10 | Checkout: all-or-nothing multi-seat lock (one Lua script), PENDING booking with expiry, guest name/email/phone, non-guessable booking reference, scheduled expiry job (idempotent) | Tests pass, incl. partial-failure and expiry | Done (local tests green; CI + live check on push) |
| 11 | Razorpay test mode: create order, verify signature on the server, signed webhook, payments table with unique gateway ids, duplicate-webhook safety, late payment -> refund | Tests with signed fake payloads pass; a real test payment works live | Done (local tests green; CI + live check on push) |
| 12 | Tickets: QR code (ZXing) with ticket reference, printable ticket, find booking by reference + email | Tests pass, ticket scannable | Done (local tests green; CI + live check on push) |
| 13 | Docs and proof: Swagger API docs, architecture + booking-lifecycle diagrams, 500-request proof on the new flow, README screenshots | Live demo + docs link | Done (local tests green; CI + live check on push) |
