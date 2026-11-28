# SeatLock — notes for Claude

Personal portfolio project by Devi (GitHub: Devisri4), built to get SDE / Java / Full Stack roles.
The plan, decisions and step status live in [docs/PLAN.md](docs/PLAN.md) — read it first and update the
status column when a step is finished.

## How to work here
- One step at a time. Explain simply; don't add work that isn't in the plan.
- Verify before saying something works (run the build/tests and show the result).
- One commit per finished step. Tell Devi when to push; Devi pushes (gh: switch to Devisri4 first).
- Commits are authored by Devi only: NO `Co-Authored-By` or any other Claude/AI attribution line in
  commit messages or PR descriptions.
- Free tools only. Never commit keys — they come from environment variables / git-ignored `.env`.
- Keep this project fully separate from any employer code.
- Devi's other projects (Downloads\vehicle-store, Downloads\ECOMMERCE-APP, Downloads\reposcout) are READ-ONLY
  references: read them for style and patterns, never change any file in them.
- Match the style of Devi's RepoScout project (Downloads\reposcout): same stack versions, CI layout,
  Docker + Render setup, README style.
- UI: professional level, built on Devi's vehicle-store design system structure (Downloads\vehicle-store: Tailwind 3,
  Inter, brand colour scale, `shadow-card` cards, sticky blurred navbar, shared `components/ui.jsx`) plus
  ECOMMERCE-APP's `@layer components` classes. From Phase 2 the look is a **dark cinematic theme**
  (black/charcoal, purple + electric-blue accents), decided 2026-11-28. Seat colours live in
  `frontend/tailwind.config.js` (`seat-*`).
- Phase 2 (see PLAN.md): stay on Java/Spring Boot (no Node rewrite); payments via Razorpay **test mode** only.

## Build
- Company laptop: nothing can be installed. No Node.js and no local Docker.
- Java 21 is at `C:\Java\jdk-21.0.12.1+1` (PATH default is Java 17):
  `$env:JAVA_HOME='C:\Java\jdk-21.0.12.1+1'; cd backend; .\mvnw.cmd verify`
- Tests needing Postgres/Redis (Testcontainers) and the React build run in GitHub Actions CI.
