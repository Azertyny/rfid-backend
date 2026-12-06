---

description: "Task list for feature 019 — rôle Chef d'équipe"
---

# Tasks: Rôle « Chef d'équipe »

**Input**: Design documents from `.specify/specs/019-role-chef-equipe/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md), [data-model.md](data-model.md), [contracts/access-matrix.md](contracts/access-matrix.md), [quickstart.md](quickstart.md)

**Tests**: included. The spec's SC-001 asks for automated tests of the whole access matrix, research R5 names the test classes to extend, and every earlier feature ships with its tests.

**Organization**: one phase per user story of the spec:
- US1 (P1): the Chef d'équipe manages the day's harvest on the five pages and the dashboard;
- US2 (P1): the pages and actions reserved to the Administrateur stay closed;
- US3 (P2): the Administrateur creates and manages Chef d'équipe accounts;
- US4 (P3): the Chef d'équipe keeps the Opérateur's rights.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Which user story this task belongs to
- Paths are relative to the repository root

## Path Conventions

Single Spring Boot project: `src/main/java/com/rfidback/…`, `src/main/resources/…`, `src/test/java/com/rfidback/…`; static front in `front/`. Generated OpenAPI code lands in `target/generated-sources/openapi` and is never edited by hand: change `src/main/resources/openapi/api.yaml`, then run `mvn generate-sources`. Role abbreviations as in research R3: A = Administrateur, C = Chef d'équipe, O = Opérateur.

---

## Phase 1: Setup

**Purpose**: green starting point on the feature branch.

- [X] T001 Create branch `019-role-chef-equipe` from `dev` (the untracked folder `.specify/specs/019-role-chef-equipe/` comes along), then run `mvn clean test` from the repository root and confirm all tests pass before any change. If it fails with `NoClassDefFoundError` on a class name without its package or "Unresolved compilation problem", it is the VS Code Java extension racing Maven (`CLAUDE.md`): rerun.

---

## Phase 2: Foundational

**Purpose**: the role value exists in the code, the API and the database. It is still closed everywhere (no rule grants it anything yet). Blocks all stories.

- [X] T002 In `src/main/resources/openapi/api.yaml`, change `components.schemas.Role.enum` to `[ADMINISTRATEUR, CHEF_EQUIPE, OPERATEUR]` and give the schema a `description` listing the three roles with their French labels (Administrateur, Chef d'équipe, Opérateur, spec 019). Run `mvn generate-sources` and check that `com.rfidback.generated.model.Role` has `CHEF_EQUIPE`.
- [X] T003 [P] In `src/main/java/com/rfidback/entity/Role.java`, add `CHEF_EQUIPE` between `ADMINISTRATEUR` and `OPERATEUR`, with a comment: « Chef d'équipe » (spec 019): Opérateur rights plus pickers, work hours, activities, tags and packets; never users, readers, scan settings or anomalies.
- [X] T004 [P] Create `src/test/java/com/rfidback/configuration/RoleColumnSchemaUpgradeTest.java`, modelled on `ConformityAuthorSchemaUpgradeTest` (plain `DriverManagerDataSource` on `jdbc:h2:mem:role-upgrade-<uuid>;DB_CLOSE_DELAY=-1`, no Spring context):
  - create `app_user (id uuid primary key, role enum('ADMINISTRATEUR','OPERATEUR') not null)` and insert an `OPERATEUR` row;
  - run the upgrade, then assert that inserting a `CHEF_EQUIPE` row succeeds, that the `OPERATEUR` row is still there, and that inserting `null` as role still fails (`NOT NULL` kept);
  - run the upgrade a second time without exception.
  It fails until T005.
- [X] T005 Create `src/main/java/com/rfidback/configuration/RoleColumnSchemaUpgrade.java` (`@Slf4j @Component @RequiredArgsConstructor`, `implements ApplicationRunner`, constructor-injected `JdbcTemplate`), as in research R2:
  - build the quoted value list from `Role.values()` (`'ADMINISTRATEUR','CHEF_EQUIPE','OPERATEUR'`);
  - read the product name with `jdbcTemplate.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName())`;
  - on `H2`, run `ALTER TABLE app_user ALTER COLUMN role SET DATA TYPE ENUM(<list>)`;
  - on `PostgreSQL`, run `ALTER TABLE app_user DROP CONSTRAINT IF EXISTS app_user_role_check` then `ALTER TABLE app_user ADD CONSTRAINT app_user_role_check CHECK (role IN (<list>))`, both in one `TransactionTemplate` (or a `@Transactional` method called through the proxy);
  - on any other product, log a warning and do nothing;
  - log one `info` line with the allowed values; let any SQL failure propagate so startup stops.
  Header comment in the style of `ConformityAuthorSchemaUpgrade`: why `ddl-auto: update` cannot widen the column, idempotent, remove once a migration tool manages the schema. Inject `TransactionTemplate` (Spring Boot provides one) if you use it, and update the test of T004 accordingly. Run `mvn clean test -Dtest=RoleColumnSchemaUpgradeTest`: green.
- [X] T006 Verify the upgrade on PostgreSQL (research R2, "to verify during implementation"). Start a local PostgreSQL (Postgres.app is installed: `/Applications/Postgres.app/Contents/Versions/latest/bin/psql`; or `docker compose -f deploy/docker-compose.yml up db` if Docker runs). Create an empty database, then:
  1. from a worktree of `dev` (`git worktree add <dir> dev`), start the app once with `SPRING_PROFILES_ACTIVE=prod` and `DB_URL`/`DB_USERNAME`/`DB_PASSWORD` pointing at it, plus the bootstrap variables, so Hibernate creates `app_user` with two roles. Then run `\d app_user` and note the check constraint's name;
  2. start this branch on the same database: startup succeeds and `\d app_user` shows `app_user_role_check` with the three values.
  If step 1 shows another constraint name, change T005 to look the constraint up in `pg_constraint` (`conrelid = 'app_user'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%role%'`) and drop it by that name. Record the outcome in [research.md](research.md) R2 ("Checked during implementation …"). If no PostgreSQL can be run, say so in R2 and in the PR description; do not claim it was checked.
- [X] T007 In `src/test/java/com/rfidback/security/AccessMatrixSecurityTest.java`, add `CHEF_EQUIPE` to `enum Profile` (between `OPERATEUR` and `ADMINISTRATEUR`) and leave every route's allowed set unchanged: the matrix now proves the Chef d'équipe gets `403` on every protected route. Run `mvn clean test`: everything green (the dev database is not used by tests).

**Checkpoint**: a `CHEF_EQUIPE` account can exist in every database; it can log in (`GET /api/auth/me` answers `CHEF_EQUIPE`) but reaches nothing else.

---

## Phase 3: User Story 1 — Gérer la récolte du jour en Chef d'équipe (Priority: P1) 🎯 MVP

**Goal**: on the dashboard and the pages Cueilleurs, Heures, Activités, Tags and Paquets, the Chef d'équipe does everything the Administrateur does (FR-003, FR-004, FR-009).

**Independent Test**: create a Chef d'équipe account (SQL or US3's page), log in, use the six pages (quickstart, Manual, steps 2–4); `AccessMatrixSecurityTest` passes with the new rows.

### Tests for User Story 1

- [X] T008 [US1] In `src/test/java/com/rfidback/security/AccessMatrixSecurityTest.java`, add `private static final Set<Profile> ADMIN_AND_CHEF = EnumSet.of(Profile.CHEF_EQUIPE, Profile.ADMINISTRATEUR);` and switch these routes from `ADMIN_ONLY` to `ADMIN_AND_CHEF`:
  - `POST /api/pickers`, `PUT/DELETE /api/pickers/{id}`;
  - `GET/PUT /api/work-hours`;
  - `PUT /api/readers/{id}/activities`;
  - `POST /api/activities`, `PATCH/DELETE /api/activities/{id}`;
  - `POST /api/tags/buckets/9999`, the four `/api/tags/registration-sessions…` routes;
  - the five `/api/buckets…` routes.
  Also change `LOGGED_IN` to `EnumSet.of(Profile.OPERATEUR, Profile.CHEF_EQUIPE, Profile.ADMINISTRATEUR)`: T009 opens every `LOGGED_IN` row to the Chef d'équipe (`GET /api/pickers…`, `GET /api/readers`, `GET /api/activities`, the line current-activity routes, `/api/records/stats`, `/api/records/readers/{id}`, the conformity PATCH, `/api/auth/**`), so the matrix must expect it in the same step. The widened rows fail until T009.

### Implementation for User Story 1

- [X] T009 [US1] In `src/main/java/com/rfidback/configuration/SecurityConfig.java`, add `private static final String CHEF_EQUIPE = Role.CHEF_EQUIPE.name();` and, in the user chain (`@Order(3)`), apply research R3:
  - `/api/pickers/**`, `/api/work-hours`, `/api/tags/**`, `/api/buckets/**` and `/api/activities/**` become `hasAnyRole(ADMINISTRATEUR, CHEF_EQUIPE)`;
  - add `.requestMatchers(path(HttpMethod.PUT, "/api/readers/*/activities")).hasAnyRole(ADMINISTRATEUR, CHEF_EQUIPE)` right before the `/api/readers/**` rule, with a `// spec 019: linking activities to lines` comment;
  - add `CHEF_EQUIPE` to the `hasAnyRole` of `GET /api/pickers`, `GET /api/pickers/*`, `GET /api/readers`, `GET /api/activities`, `LINE_ACTIVITY_PATH` (`/api/lines/{uid}/current-activity`, US4) and `/api/records/**` (the dashboard's `GET /api/records/stats`, the pages' reads and `reader.html` need them).
  `/api/users/**`, `/api/scan-settings`, `/api/readers/**`, conformity history and anomalies stay `hasRole(ADMINISTRATEUR)`. Keep the rule order. Update the class's or chain's comment on the role matrix to mention spec 019. Run `mvn clean test -Dtest=AccessMatrixSecurityTest`: green, given T008.
- [X] T010 [US1] In `front/auth.js`, in `requireRole`, after the `data-admin-only` removal, remove every `[data-roles]` element whose space-separated `data-roles` value does not contain `user.role` (cosmetic, the API enforces access; say so in the comment, as the existing one does). `data-admin-only` keeps working unchanged.
- [X] T011 [P] [US1] In the navbar of every page that has it (`front/index.html`, `front/pickers.html`, `front/work-hours.html`, `front/readers.html`, `front/activities.html`, `front/tags.html`, `front/buckets.html`, `front/users.html`, `front/settings.html`, `front/anomalies.html`: five links each, `login.html` and `reader.html` have none), replace `data-admin-only` by `data-roles="ADMINISTRATEUR CHEF_EQUIPE"` on the links to `pickers.html`, `work-hours.html`, `activities.html`, `tags.html` and `buckets.html` only. The links to `readers.html`, `users.html`, `settings.html` keep `data-admin-only`. Check with `grep -c 'data-roles="ADMINISTRATEUR CHEF_EQUIPE"' front/*.html` (5 per page above).
- [X] T012 [P] [US1] Change the page guards to `requireRole('ADMINISTRATEUR', 'CHEF_EQUIPE')` in `front/pickers.html`, `front/work-hours.html`, `front/activities.html`, `front/tags.html`, `front/buckets.html`, and to `requireRole('ADMINISTRATEUR', 'CHEF_EQUIPE', 'OPERATEUR')` in `front/index.html`. In `front/index.html` keep `isAdmin = user.role === 'ADMINISTRATEUR'` (the anomaly figures link only for the Administrateur, spec 019 US1 scenario 3).
- [X] T013 [P] [US1] In `front/login.html`, add `CHEF_EQUIPE: 'index.html'` to `DEFAULT_PAGE_BY_ROLE`.
- [X] T014 [P] [US1] In `front/tags.html`, the empty state (« Aucun lecteur actif n'est en mode enregistrement. Passez le lecteur … depuis la page <a href="readers.html">Lecteurs</a>. ») must not send a Chef d'équipe to a page they cannot open: keep the sentence with the link inside a `<span data-admin-only>`, and add a `<span data-roles="CHEF_EQUIPE">` alternative « Demandez à un Administrateur de passer le lecteur du poste en mode enregistrement. ».
- [X] T015 [US1] In `src/main/resources/openapi/api.yaml`, update the descriptions that name only the Administrateur for a route now open to the Chef d'équipe: `/work-hours` (get and put), `WorkHours…` `updatedBy` field (« Username of the Administrateur or Chef d'équipe who last changed the hours »), `/tags/registration-sessions/{sessionId}` (« Only the user who started the session can read it »), the session's `startedBy` field, and the work-hours mention in `/records/stats` (« entered by the Administrateur or Chef d'équipe »). No path, schema or status code change. Run `mvn generate-sources`.

**Checkpoint**: US1 works end to end (quickstart, Manual, steps 2–4) with an account created by SQL or by the API.

---

## Phase 4: User Story 2 — Les pages et actions réservées restent fermées (Priority: P1)

**Goal**: everything outside FR-003/FR-004 stays refused by the server for the Chef d'équipe, reader tokens are never sent to them, anomalies are never lifted by them (FR-005, FR-007, FR-008).

**Independent Test**: `mvn clean test -Dtest='AccessMatrixSecurityTest,ReaderTokenVisibilityTest,RecordApiTest'`; quickstart, Manual, step 5.

### Tests for User Story 2

- [X] T016 [P] [US2] In `src/test/java/com/rfidback/security/ReaderTokenVisibilityTest.java`, add `chefEquipe_seesReadersWithoutTokens()`, a copy of `operator_seesReadersWithoutTokens` with `user("chef").roles("CHEF_EQUIPE")` (SC-003).
- [X] T017 [P] [US2] In `src/test/java/com/rfidback/controller/RecordApiTest.java`, add `patch_asChefEquipe_onACheat_returns403AndChangesNothing()`, modelled on `patch_asOperator_onADoublon_returns403AndChangesNothing` with `RecordAnomaly.CHEAT` and the `asChefEquipe()` helper described in T026 (saved user `record-chef`, `.roles("CHEF_EQUIPE")`; whichever task runs first adds it), and `history_asChefEquipe_returns403()` next to `history_asOperator_returns403`. In `src/test/java/com/rfidback/service/RecordServiceTest.java`, add `updateConformity_asChefEquipe_onAnAnomaly_throws403_writesNothing()` next to the Opérateur one.
- [X] T018 [US2] Review `src/test/java/com/rfidback/security/AccessMatrixSecurityTest.java` after T008: the rows `/api/scan-settings`, `POST /api/readers`, `PATCH/DELETE /api/readers/{id}`, `POST /api/readers/{id}/token`, `GET /api/records/{id}/conformity-history`, `GET /api/records/anomalies` and the four `/api/users…` rows must still be `ADMIN_ONLY`. Add a one-line comment above `ADMIN_ONLY`: Administrateur only, the Chef d'équipe included in the refusal (spec 019, FR-005).

### Implementation for User Story 2

- [X] T019 [US2] No production change is expected (research R3: `ReaderService.currentUserIsAdministrator` and `RecordService.isAdministrateur` are strict). Run `mvn clean test -Dtest='AccessMatrixSecurityTest,ReaderTokenVisibilityTest,RecordApiTest,RecordServiceTest'`: green. If any test fails, fix the strict check in the service named by the failure, not the test.
- [X] T020 [P] [US2] Check the pages that stay Administrateur only: `front/readers.html`, `front/users.html`, `front/settings.html`, `front/anomalies.html` still call `requireRole('ADMINISTRATEUR')` (unchanged), and `front/reader.html` keeps `canLiftAnomalies = user.role === 'ADMINISTRATEUR'`. No edit expected; fix only if a previous task touched them.

**Checkpoint**: US1 + US2 make the role safe to ship, as long as accounts can be created (US3 or SQL).

---

## Phase 5: User Story 3 — Créer et gérer des comptes Chef d'équipe (Priority: P2)

**Goal**: the Administrateur chooses « Chef d'équipe » when creating an account or changing a role, with the existing rules (FR-002, FR-011).

**Independent Test**: `mvn clean test -Dtest='UserManagementSecurityTest,UserServiceTest'`; quickstart, Manual, steps 1 and 7.

### Tests for User Story 3

- [X] T021 [P] [US3] In `src/test/java/com/rfidback/security/UserManagementSecurityTest.java`, add:
  - `createChefEquipe_canLogIn_andMeAnswersTheRole()`: `createUser("chef1", <password>, "CHEF_EQUIPE")` → `201` with `$.role == CHEF_EQUIPE`; `login("chef1", …)`; `GET /api/auth/me` with that session → `$.role == CHEF_EQUIPE`;
  - `changingRoleToChefEquipe_closesTheirSessions()`: as `changingRole_closesTheirSessions`, with `{"role":"CHEF_EQUIPE"}`;
  - in `lastEnabledAdministrator_cannotBeDisabledOrDemoted`, add `updateUser(adminId, "{\"role\":\"CHEF_EQUIPE\"}")` → `409`.
- [X] T022 [P] [US3] In `src/test/java/com/rfidback/service/UserServiceTest.java`, add a test that creating a `CHEF_EQUIPE` user stores `Role.CHEF_EQUIPE` and that demoting the only enabled Administrateur to `CHEF_EQUIPE` throws the same exception as demoting it to `OPERATEUR` (copy that existing test's setup).

### Implementation for User Story 3

- [X] T023 [US3] No backend change is expected: `UserService` maps the role with `Role.valueOf(request.getRole().name())` and counts only `ADMINISTRATEUR` for the last-admin rule. Run the tests of T021–T022: green.
- [X] T024 [US3] In `front/users.html`:
  - add `<option value="CHEF_EQUIPE">Chef d'équipe</option>` between the Opérateur and Administrateur options of `#newRole`, so the create form lists Opérateur, Chef d'équipe, Administrateur;
  - set `ROLE_LABELS = { OPERATEUR: 'Opérateur', CHEF_EQUIPE: "Chef d'équipe", ADMINISTRATEUR: 'Administrateur' }`: each row's role select is built from this object in key order, so it shows the same order as the create form;
  - change the subtitle to « Comptes Administrateur, Chef d'équipe et Opérateur ».

**Checkpoint**: an Administrateur creates and manages Chef d'équipe accounts from the UI.

---

## Phase 6: User Story 4 — Le Chef d'équipe garde ce que peut faire un Opérateur (Priority: P3)

**Goal**: the Chef d'équipe reads a line's records, toggles Conforme / Non conforme, chooses the line's current activity, credited to them (FR-006, FR-010).

**Independent Test**: `mvn clean test -Dtest='AccessMatrixSecurityTest,RecordApiTest,LineActivityApiTest'`; quickstart, Manual, step 6.

### Tests for User Story 4

- [X] T025 [US4] Check `src/test/java/com/rfidback/security/AccessMatrixSecurityTest.java`: `LOGGED_IN` (widened to the three roles in T008) covers the Opérateur rights the Chef d'équipe keeps: `GET /api/lines/unknown-reader/current-activity`, `PUT` of the same route, `GET /api/records/readers/unknown-reader` and `PATCH /api/records/{id}/conformity`. No edit expected; these rows pass given T009.
- [X] T026 [P] [US4] In `src/test/java/com/rfidback/controller/RecordApiTest.java`, add `patchConformity_asChefEquipe_returns204_andRecordsChange()`, modelled on `patchConformity_differentValue_returns204_andRecordsChange`. A conformity change looks its author up by username, so the author must exist in `app_user`: in `setUp`, save `appUser("record-chef", Role.CHEF_EQUIPE)` next to `record-admin` and `record-op`, and add `asChefEquipe()` returning `user("record-chef").roles("CHEF_EQUIPE")` next to `asOperator()` (T017 uses the same helper: whichever task runs first adds it). PATCH `isCompliant=false` on a Conforme record with `asChefEquipe()` → `204`; one change, author `record-chef`.
- [X] T027 [P] [US4] In `src/test/java/com/rfidback/controller/LineActivityApiTest.java`, add `chefEquipe_choosesOnAnyLine_creditedToTheUser()`, a copy of `operator_choosesOnAnyLine_creditedToTheUser` with a saved `CHEF_EQUIPE` user (`LineActivityService.currentUser()` looks the author up with `userRepository.findByUsername`) and `.roles("CHEF_EQUIPE")`: same expectations (`200`, the line's current activity changes, the `line_activity_change` row has `author_type = USER` and that user as author).

### Implementation for User Story 4

- [X] T028 [US4] In `front/reader.html`, change the guard to `requireRole('ADMINISTRATEUR', 'CHEF_EQUIPE', 'OPERATEUR')`. Keep `canLiftAnomalies = user.role === 'ADMINISTRATEUR'`. Run the tests of T025–T027: green.

**Checkpoint**: all four stories work; the full matrix of [contracts/access-matrix.md](contracts/access-matrix.md) is covered.

---

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T029 [P] Update `CLAUDE.md`:
  - "Security" section, human users chain: three roles `ADMINISTRATEUR` / `CHEF_EQUIPE` / `OPERATEUR` (spec 019: the Chef d'équipe has the Opérateur's rights plus pickers, work hours, activities and their lines, tags and packets; never users, readers, scan settings or anomalies);
  - "Persistence": `configuration/RoleColumnSchemaUpgrade` widens `app_user.role` to every `Role` value at startup, next to the mention of `ConformityAuthorSchemaUpgrade`;
  - "Project" list: work hours "entered by the Administrateur or the Chef d'équipe".
- [X] T030 [P] In `.specify/specs/008-authentification-roles/spec.md`, under « Matrice d'accès cible », add one line: « Étendue par la spec `019` : colonne Chef d'équipe, voir `.specify/specs/019-role-chef-equipe/contracts/access-matrix.md`. » (same style as the « Étendu par la spec `012` » note of FR-005a).
- [X] T031 Run `mvn clean install` (full build, regenerates OpenAPI sources) and `mvn clean test`: all green. Then run the quickstart's "Schema upgrade on an existing database" steps 1–2 on the dev database: startup logs the role upgrade and succeeds twice.
- [ ] T032 Walk through the quickstart's "Manual (front)" steps 1–7 in a browser against the local app, and fix anything that differs. Mark the spec's status « Delivered (date) — see plan.md and tasks.md » once done.
  - *2026-12-06, partial*: the same steps were run at API level with `curl` (session, CSRF) on a scratch database: a Chef d'équipe is created (`201`), logs in (`GET /api/auth/me` → `CHEF_EQUIPE`), creates a picker, enters hours (`updatedBy` is them), creates an activity and links it to a line, lists packets, gets readers without `apitoken`, reads the dashboard, sets a line's activity; users, scan settings, anomalies, reader creation and token rotation answer `403`; after a change to Opérateur the old session gets `401` and a new one `403` on `POST /api/pickers`. Still to do in a browser: menus, « Accès refusé » pages, `users.html`, `tags.html` empty state, `reader.html`.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies.
- **Foundational (Phase 2)**: depends on Setup; blocks every story. T002 → T003 (the enum must match the API's for `Role.valueOf` / `fromValue`); T004 → T005 → T006; T007 after T003.
- **US1 (Phase 3)**: depends on Foundational. T008 → T009; T010 before checking T011's result in a browser; T011–T014 in parallel with each other; T015 any time after T002.
- **US2 (Phase 4)**: depends on T009 (its tests assert the edges of the rules T009 writes). T016, T017 in parallel; T018 after T008. T017 and T026 share the `asChefEquipe()` helper and the `record-chef` user of `RecordApiTest`.
- **US3 (Phase 5)**: depends only on Foundational (account creation already accepts any API `Role` value). Can run in parallel with US1/US2.
- **US4 (Phase 6)**: depends on T009 (which already opens `LINE_ACTIVITY_PATH` and `/api/records/**` to the Chef d'équipe) and T008 (`LOGGED_IN` already widened).
- **Polish (Phase 7)**: after the stories you ship.

### Within Each User Story

- Tests are written first and fail before the implementation task of the same story, except where research R3 shows no production change is needed (T019, T023): there the tests pass right away and lock the behaviour.

### Parallel Opportunities

- Phase 2: T003 and T004.
- US1: T011, T012, T013, T014 (different files); T015 (api.yaml) alongside them.
- US2: T016, T017, T020.
- US3: T021, T022, then T024 — and the whole phase alongside US1/US2.
- US4: T026, T027 (T026 after T017 or before it, not at the same time: same file).
- Polish: T029, T030.

---

## Parallel Example: User Story 1

```text
# After T009 (SecurityConfig) and T010 (auth.js):
Task: "T011 Navbar data-roles on the five links in front/*.html"
Task: "T012 requireRole guards in front/pickers.html, work-hours.html, activities.html, tags.html, buckets.html, index.html"
Task: "T013 DEFAULT_PAGE_BY_ROLE in front/login.html"
Task: "T014 Empty state of front/tags.html"
```

## Parallel Example: User Story 2

```text
Task: "T016 chefEquipe_seesReadersWithoutTokens in ReaderTokenVisibilityTest.java"
Task: "T017 Chef d'équipe anomaly PATCH and history 403 in RecordApiTest.java / RecordServiceTest.java"
```

---

## Implementation Strategy

### MVP First (User Stories 1 and 2)

1. Phase 1 and Phase 2 (the role exists, closed everywhere, database upgraded: T006 is the one risky step).
2. Phase 3 (US1): open the five pages and the dashboard.
3. Phase 4 (US2): lock the closed edges with tests.
4. **Stop and validate**: create a Chef d'équipe by API (`POST /api/users` with `"role":"CHEF_EQUIPE"` as Administrateur) and run quickstart steps 2–5.

### Incremental Delivery

1. Foundational → US1 + US2 → shippable (accounts created through the API).
2. Add US3 → the Administrateur creates accounts from `users.html`.
3. Add US4 → the Chef d'équipe also works on `reader.html`.
4. Polish → docs and the full manual walkthrough.

---

## Notes

- One PR to `dev` for the whole feature (`--base dev`); the stories are small enough not to need separate PRs.
- Never edit `target/generated-sources/openapi`.
- Tests must not rely on the `XSRF-TOKEN` cookie after another class used `csrf()` (`CLAUDE.md`, `AuthFlowSecurityTest`).
- Don't commit anything from `data/` (the dev database); T006 and T031 use it or a scratch PostgreSQL database, never production.
