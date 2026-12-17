# StrayHelp MVP Spec
Source of truth for building the MVP. Build one phase at a time, in order.

## Phase 2 — Finish Pet
- PUT /api/pets/{id}: full update, body = PetRequest (@Valid), returns 200 + PetResponse, 404 if missing
- PATCH /api/pets/{id}/status: body {"status": "VERIFIED"}, returns 200 + PetResponse
- GET /api/pets: optional filters status, species (exact, case-insensitive), location (contains, case-insensitive); pagination page (default 0), size (default 10, max 50); sorted by createdAt desc; returns PageResponse
- Bad enum / bad JSON / bad param -> 400 with clear message

## Phase 3 — User
- User entity (table app_user): id UUID, name, email (unique), passwordHash, phone, role enum (USER, ADMIN), createdAt, updatedAt
- POST /api/auth/register: BCrypt password, 201, duplicate email -> 409

## Phase 4 — Security + JWT
- Spring Security + JWT, stateless
- POST /api/auth/login -> returns JWT
- Public: GET /api/pets/**, /api/auth/**, /actuator/health
- Logged-in only: POST/PUT/PATCH/DELETE on pets

## Phase 5 — Ownership + Admin
- Pet.reportedBy -> User (ManyToOne), set from logged-in user on create
- Only owner or ADMIN can edit/delete a pet
- GET /api/pets/mine
- Only ADMIN can PATCH status to VERIFIED or CLOSED

## Phase 6 — Next.js frontend (plain JS + Tailwind)
- Pages: home, browse, pet detail, post pet, login/register, profile

## Phase 7 — Cloudinary
- Image upload from frontend directly to Cloudinary (signed upload); API stores imageUrl only

## Security rules (all phases)
- Every new table: enable Row Level Security (user runs SQL manually in Supabase)
- No secrets in Git; config via environment variables
