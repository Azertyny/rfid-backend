# Contract: access matrix with the Chef d'équipe

Extends the matrix of spec 008 (`.specify/specs/008-authentification-roles/spec.md`, « Matrice d'accès cible ») and
the later rows of specs 002, 005, 011, 012, 014, 015. Only human-user routes are listed; reader-token routes
(`POST /api/tags/scan`, `POST /api/tags/registration-reads`, kiosk) are unchanged. `401` anonymous, `403` other role.

| Route | Opérateur | Chef d'équipe | Administrateur |
|---|---|---|---|
| `GET /api/auth/me`, `POST /api/auth/logout` | ✓ | ✓ | ✓ |
| `GET /api/pickers`, `GET /api/pickers/{id}` | ✓ | ✓ | ✓ |
| `POST/PUT/DELETE /api/pickers/**` | — | ✓ | ✓ |
| `GET/PUT /api/work-hours` | — | ✓ | ✓ |
| `GET/PUT /api/scan-settings` | — | — | ✓ |
| `GET /api/readers` | ✓ without `apitoken` | ✓ without `apitoken` | ✓ with `apitoken` |
| `PUT /api/readers/{id}/activities` | — | ✓ | ✓ |
| `POST /api/readers`, `PATCH/DELETE /api/readers/{id}`, `POST /api/readers/{id}/token` | — | — | ✓ |
| `GET /api/activities` | ✓ | ✓ | ✓ |
| `POST /api/activities`, `PATCH/DELETE /api/activities/{id}` | — | ✓ | ✓ |
| `GET/PUT /api/lines/{uid}/current-activity` | ✓ | ✓ | ✓ |
| `POST /api/tags/buckets/{n}`, `/api/tags/registration-sessions/**` | — | ✓ | ✓ |
| `/api/buckets/**` | — | ✓ | ✓ |
| `GET /api/records/stats`, `GET /api/records/readers/{id}` | ✓ | ✓ | ✓ |
| `PATCH /api/records/{id}/conformity` on Conforme / Non conforme | ✓ | ✓ | ✓ |
| `PATCH /api/records/{id}/conformity` on Doublon / perdu or Cheat | `403` | `403` | ✓ |
| `GET /api/records/{id}/conformity-history` | — | — | ✓ |
| `GET /api/records/anomalies` | — | — | ✓ |
| `/api/users/**` | — | — | ✓ |

## OpenAPI changes (`src/main/resources/openapi/api.yaml`)

- `components.schemas.Role.enum`: `[ADMINISTRATEUR, CHEF_EQUIPE, OPERATEUR]`. Used by `User`, `CreateUser`,
  `UpdateUser`, `CurrentUser` (`GET /api/auth/me`): additive, no signature change in the generated delegates.
- Descriptions that say « Administrateur » for a route now open to the Chef d'équipe (work hours, registration
  sessions, `updatedBy` / `startedBy` fields) say « Administrateur or Chef d'équipe ». No path, parameter or status
  code changes.

## Pages (`front/`)

| Page | Opérateur | Chef d'équipe | Administrateur |
|---|---|---|---|
| `index.html` (tableau de bord) | ✓ (no anomaly link) | ✓ (no anomaly link) | ✓ |
| `reader.html` (lectures d'une ligne) | ✓ | ✓ (cannot lift anomalies) | ✓ |
| `pickers.html`, `work-hours.html`, `activities.html`, `tags.html`, `buckets.html` | Accès refusé | ✓ | ✓ |
| `readers.html`, `users.html`, `settings.html`, `anomalies.html` | Accès refusé | Accès refusé | ✓ |

Landing page after login: Opérateur `reader.html`, Chef d'équipe and Administrateur `index.html`.
