# Research: Rôle « Chef d'équipe »

**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md) | **Date**: 2026-12-06

The spec has no `NEEDS CLARIFICATION` left (Clarifications 2026-12-06: full Administrateur rights on the five pages,
no notion of team). The decisions below settle what the spec leaves to planning. Code read for them:
`entity/Role`, `entity/UserEntity`, `configuration/SecurityConfig`, `configuration/ConformityAuthorSchemaUpgrade`,
`service/UserService`, `service/ReaderService`, `service/RecordService`, `service/RegistrationService`,
`security/AccessMatrixSecurityTest`, `front/auth.js`, `front/login.html`, `front/users.html`, `front/index.html`,
`front/reader.html`, `front/tags.html`, `front/activities.html`, `api.yaml` (`Role`).

## R1 — The role value: `CHEF_EQUIPE`

- **Decision**: add `CHEF_EQUIPE` to `entity/Role` and to the `Role` schema of `api.yaml`
  (`enum: [ADMINISTRATEUR, CHEF_EQUIPE, OPERATEUR]`). Spring authority `ROLE_CHEF_EQUIPE`. Displayed label
  « Chef d'équipe ».
- **Rationale**: same convention as the two existing values (French, upper case, no accent, ASCII for the
  `ROLE_` authority and the database). 11 characters, within `app_user.role`'s `length = 20`.
- **Alternatives considered**: `CHEF` (ambiguous with a future « chef de ligne »); `TEAM_LEADER` (the other two
  values are French).

## R2 — The database refuses a third value: a startup schema upgrade

- **Finding**: `app_user.role` is `@Enumerated(STRING)`. Checked on a copy of the dev database (2026-12-06):
  Hibernate created it on H2 with the native type `ENUM('ADMINISTRATEUR','OPERATEUR')`, so inserting `CHEF_EQUIPE`
  fails. On PostgreSQL, Hibernate 6 creates `varchar(20)` with an inline `check (role in (…))`, which PostgreSQL
  names `app_user_role_check` (spec 015, research R1, same expectation, not verified there). `ddl-auto: update`
  never widens either (`CLAUDE.md`). Tests are unaffected (in-memory H2, schema created from the current enum).
- **Decision**: new `configuration/RoleColumnSchemaUpgrade` (`ApplicationRunner`, like
  `ConformityAuthorSchemaUpgrade`), run at every startup, idempotent, value list built from `Role.values()` so a
  future role needs no new code:
  - H2: `ALTER TABLE app_user ALTER COLUMN role SET DATA TYPE ENUM('ADMINISTRATEUR','CHEF_EQUIPE','OPERATEUR')`
    (keeps `NOT NULL` and the stored values).
  - PostgreSQL: `ALTER TABLE app_user DROP CONSTRAINT IF EXISTS app_user_role_check`, then
    `ALTER TABLE app_user ADD CONSTRAINT app_user_role_check CHECK (role IN (…))`, in one transaction.
  - The database is told apart by `DatabaseMetaData.getDatabaseProductName()`; any other product logs a warning and
    does nothing. A failure stops startup (as `ConformityAuthorSchemaUpgrade`) rather than answering `500` when an
    Administrateur creates the first Chef d'équipe.
- **To verify during implementation**: the PostgreSQL constraint name on a schema that Hibernate created (Postgres.app
  is installed locally; or the `db` service of `deploy/docker-compose.yml`). If Hibernate named it otherwise, look the
  constraint up in `pg_constraint` (check constraints of `app_user` whose definition mentions `role`) instead of by
  name.
- **Checked during implementation (2026-12-06, T006)**: on PostgreSQL 14.19 (Postgres.app, scratch server), the
  `dev` version (`514874d`) created `app_user.role` as `character varying(20)` with
  `"app_user_role_check" CHECK (role::text = ANY (ARRAY['ADMINISTRATEUR', 'OPERATEUR']))`: the expected name. This
  branch, started twice on that database with the `prod` profile, logged the upgrade both times and left
  `app_user_role_check` with the three values; inserting `CHEF_EQUIPE` succeeds, an unknown value is still refused.
- **Alternatives considered**: `@Enumerated(STRING)` + `columnDefinition = "varchar(20)"` (Hibernate still adds the
  check on PostgreSQL, and `update` does not change an existing H2 column); a `data_upgrade` one-off run
  (`OffListTagPurge` pattern: would not cover a fresh restore of an older dump, and the idempotent DDL is cheap);
  Flyway (out of scope, `CLAUDE.md`).

## R3 — Server rules: extend the user chain's matrix, no new service checks

- **Decision**: in `SecurityConfig`'s user chain, add `CHEF_EQUIPE` to the rules below and nowhere else. Order is
  kept; one new matcher is needed because the line ↔ activity association lives under `/api/readers/**`:

  | Rule (in chain order) | Before | After |
  |---|---|---|
  | `/api/users/**` | A | A |
  | `GET /api/pickers`, `GET /api/pickers/*` | A, O | A, C, O |
  | `/api/pickers/**` | A | A, C |
  | `/api/work-hours` | A | A, C |
  | `/api/scan-settings` | A | A |
  | `GET /api/readers` | A, O | A, C, O |
  | **new** `PUT /api/readers/*/activities` (before `/api/readers/**`) | (A via the next rule) | A, C |
  | `/api/readers/**` | A | A |
  | `/api/tags/**` | A | A, C |
  | `/api/buckets/**` | A | A, C |
  | `GET /api/records/*/conformity-history` | A | A |
  | `GET /api/records/anomalies` | A | A |
  | `GET /api/activities` | A, O | A, C, O |
  | `/api/activities/**` | A | A, C |
  | `/api/lines/{uid}/current-activity` | A, O | A, C, O |
  | `/api/records/**` | A, O | A, C, O |

  (A = Administrateur, C = Chef d'équipe, O = Opérateur.)
- **Rationale**: every Administrateur-only check inside services is already a strict "is Administrateur" test, which
  is what the spec wants for the Chef d'équipe: `ReaderService.currentUserIsAdministrator` hides `apitoken`
  (FR-008), `RecordService.isAdministrateur` refuses lifting an anomaly (FR-007). `RegistrationService` ties a
  registration session to the user who started it, whatever the role. `UserService`'s "at least one enabled
  Administrateur" rule counts only `ADMINISTRATEUR` (US3, scenario 3). Work hours, line activity changes and
  conformity changes record the username, whatever the role (FR-010). So no service changes.
- **Alternatives considered**: a role hierarchy (`ADMINISTRATEUR > CHEF_EQUIPE > OPERATEUR` via `RoleHierarchy`):
  shorter rules, but it would also make every `hasRole(ADMINISTRATEUR)`-style check in services wrong for nobody
  and right only by accident, and the matrix would no longer be readable rule by rule; rejected.

## R4 — Front: one attribute for links by role

- **Decision**: in `front/auth.js` `requireRole`, after the role check, remove every element carrying
  `data-roles` whose space-separated list does not contain the user's role. Keep `data-admin-only` working
  (= `data-roles="ADMINISTRATEUR"`) so untouched markup stays correct. In the navbar of every page, the five links
  Cueilleurs, Heures, Activités, Tags, Paquets get `data-roles="ADMINISTRATEUR CHEF_EQUIPE"` instead of
  `data-admin-only`. The five pages call `requireRole('ADMINISTRATEUR', 'CHEF_EQUIPE')`; `index.html` and
  `reader.html` add `'CHEF_EQUIPE'` to their list.
- **Other front changes**:
  - `login.html`: `DEFAULT_PAGE_BY_ROLE.CHEF_EQUIPE = 'index.html'`.
  - `users.html`: option and label « Chef d'équipe », subtitle « Comptes Administrateur, Chef d'équipe et
    Opérateur ».
  - `index.html` (anomaly figures link only for `ADMINISTRATEUR`) and `reader.html` (`canLiftAnomalies` only for
    `ADMINISTRATEUR`): already strict, unchanged.
  - `tags.html` empty state links to `readers.html` to switch a reader to registration mode: the link gets
    `data-admin-only`, and a Chef d'équipe reads « demandez à un Administrateur » instead.
- **Rationale**: one generic attribute instead of a `data-chef-allowed` per role; the server still enforces access,
  the attribute is cosmetic (`auth.js` comment).
- **Alternatives considered**: a shared navbar generated by `auth.js` (bigger change of eleven pages for no
  functional gain).

## R5 — Tests

- `AccessMatrixSecurityTest`: `Profile.CHEF_EQUIPE`; new sets `ADMIN_AND_CHEF` and `LOGGED_IN` (now three roles);
  each route of R3 gets its new set. This is SC-001.
- `ReaderTokenVisibilityTest`: a Chef d'équipe gets `GET /api/readers` without `apitoken` (SC-003).
- `RecordApiTest` (or `RecordServiceTest`): a Chef d'équipe gets `403` on the PATCH of a Doublon / perdu or Cheat
  record and can toggle a Conforme / Non conforme one, credited to them.
- `UserManagementSecurityTest` / `UserServiceTest`: create a Chef d'équipe, log in, `GET /api/auth/me` answers
  `CHEF_EQUIPE`; changing the role of the last enabled Administrateur to `CHEF_EQUIPE` is `409`; a role change
  expires the sessions.
- `RoleColumnSchemaUpgradeTest`: on an H2 table created with the old `ENUM('ADMINISTRATEUR','OPERATEUR')`, the
  upgrade lets a `CHEF_EQUIPE` row in and can run twice.
