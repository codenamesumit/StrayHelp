@docs/ENGINEERING.md

## Build mode
- Follow docs/SPEC.md phase by phase, in order.
- One branch per phase.
- Run `./mvnw clean verify` (in backend/) before committing; fix until it passes.
- Never push.
- Never change the database via SQL (Supabase MCP is read-only, inspect only).
- When a phase adds new tables, list them so the user can enable Row Level Security manually.
