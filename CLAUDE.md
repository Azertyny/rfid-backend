# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

RFID Back — a Spring Boot 3.5.7 (Java 21) backend for tracking fruit-harvest logistics via RFID. Domain
(entities/docs use French terms):

- **Picker** (cueilleur) — a harvester
- **Bucket** (paquet, formerly seau) — container of RFID tags assigned to a picker
- **Tag** — RFID tag attached to a bucket
- **Reader** (lecteur) — RFID reader device that scans tags; authenticates via its own token, not a user login
- **Record** — a scan event linking tag/bucket/picker, with a status (spec 015): Conforme / Non conforme (the
  `conformity` flag, revisable later) or, set only by the scan, Doublon / perdu or Cheat (`record.anomaly`, always
  with `conformity = false`); only an Administrateur lifts an anomaly
- **Activity** (activité) — product type a production line runs; the Administrateur or the Chef d'équipe associates
  activities with lines, the line's kiosk chooses the current one, and each record carries the one current at scan time (spec 012)
- **Work hours** (heures de travail) — hours a picker worked on a station day, entered by the Administrateur or the
  Chef d'équipe on `front/work-hours.html` (`GET/PUT /api/work-hours`, spec 014)

## Commands

```zsh
mvn clean install     # full build check (also regenerates OpenAPI sources)
mvn clean test        # run all tests
mvn clean test -Dtest=TagServiceTest            # run a single test class
mvn clean test -Dtest=TagServiceTest#methodName # run a single test method
APP_BOOTSTRAP_ADMIN_USERNAME=admin APP_BOOTSTRAP_ADMIN_PASSWORD=change-me mvn spring-boot:run
                      # run locally (dev profile, port 8080); the variables create the first Administrateur
```

If tests fail with `NoClassDefFoundError` on a class name without its package (e.g. `TagRepository`) or an
"Unresolved compilation problem", it is not the code: the VS Code Java extension compiles into the same
`target/classes` and races Maven's build. Rerun `mvn clean test`, pause the extension, or build in a copy of the repo.

Tests run on the `test` profile (`src/test/resources/application-test.yml`, in-memory H2), never on `dev`, whose
H2 database is a file in the repo.

Frontend (`/front`) is plain static HTML/JS with no build step — served in production by Caddy in the `rfid-web` image
(`deploy/web/`), same origin as the API, or opened directly; talks to the backend through `front/config.js`.

## Architecture

### API-first via OpenAPI codegen — this is the part that isn't obvious from browsing controllers

`src/main/resources/openapi/api.yaml` is the source of truth for the REST API. The `openapi-generator-maven-plugin`
(configured in `pom.xml`, runs on `generate-sources`) generates, into `target/generated-sources/openapi`:
- `com.rfidback.generated.api.*ApiDelegate` interfaces (one per OpenAPI tag: Reader, Picker, Tag, Bucket, Record,
  Auth, User, Registration)
- `com.rfidback.generated.model.*` request/response DTOs

Hand-written controllers in `src/main/java/com/rfidback/controller` implement the generated `*ApiDelegate`
interfaces (delegate pattern) rather than using `@RequestMapping` directly. **To change or add an endpoint, edit
`api.yaml` first**, then implement/update the corresponding method in the delegate-implementing controller — the
generated interface is what defines the method signature. Run `mvn generate-sources` (or any `mvn` build) to
regenerate before the IDE/compiler will recognize a changed signature.

### Layering

Standard layered structure under `src/main/java/com/rfidback/`:
`controller` (implements generated delegates) → `service` → `repository` (Spring Data JPA) → `entity`.
`configuration` holds `SecurityConfig`, `PasswordConfig` and `CorsConfig`; `security` holds the authentication pieces.

### Security: two kinds of callers, three filter chains

`SecurityConfig` defines three `SecurityFilterChain`s:
- **Reader devices** (`@Order(1)`, only `POST /api/tags/scan` and `POST /api/tags/registration-reads`): stateless,
  `x-api-token` header checked by `ReaderApiTokenAuthenticationFilter`. The second route is for ENREGISTREMENT readers
  only (`403` otherwise): a batch of up to 100 tags into the open registration session (spec 011). Controllers acting
  for a reader take it from `SecurityContextHolder` as a `ReaderAuthentication` (`controller/AuthenticatedReader`). This filter is a `@Component` whose automatic servlet
  registration is disabled on purpose, so it only runs inside the reader chains.
- **Line kiosk** (`@Order(2)`, any other `/api/**` request carrying `x-api-token`): `reader.html` on a line's touch
  screen, with that reader's token (given by the kiosk launcher in the URL fragment, `front/auth.js`). Stateless, no
  CSRF; only `GET /api/records/readers/{uid}`, `PATCH /api/records/{id}/conformity` and `GET/PUT
  /api/lines/{uid}/current-activity` (spec 012), everything else `403`.
  `RecordService` and `LineActivityService` limit them to the token's own reader and credit conformity and activity
  changes to the reader (`record_conformity_change.author_reader_id`, `line_activity_change.author_reader_id`).
  On a Doublon / perdu or Cheat record the PATCH is Administrateur only: `RecordService` answers `403` to the kiosk
  and to an Opérateur or a Chef d'équipe, a check that depends on the record, not on the route (spec 015, FR-010).
  The page shows the line's 3 latest records in order of passage, one element kept per record id; colour means
  status only, and a tap acts on the touched card without ever pausing the screen (spec 020).
- **Human users** (`@Order(3)`, everything else): server-side session opened by `POST /api/auth/login`
  (`AuthService`), with three roles `ADMINISTRATEUR` / `CHEF_EQUIPE` / `OPERATEUR` (`entity/Role`, users in table
  `app_user`). The Chef d'équipe (spec 019) has the Opérateur's rights plus pickers, work hours, activities and their
  lines, tags and packets; never users, readers, scan settings, anomalies or conformity history. The route × role
  matrix lives in this chain's `authorizeHttpRequests` (spec `.specify/specs/008-*/spec.md`, Chef d'équipe column in
  `.specify/specs/019-*/contracts/access-matrix.md`); unlisted routes are denied. In `front/`, a link carries
  `data-admin-only` or `data-roles="…"` (`auth.js` removes it for other roles; cosmetic, the API enforces access). Writes need CSRF: the `XSRF-TOKEN` cookie echoed as the `X-XSRF-TOKEN` header, which
  `front/auth.js` (`apiFetch`) does for every page.

The first Administrateur is created at startup from `APP_BOOTSTRAP_ADMIN_USERNAME` / `APP_BOOTSTRAP_ADMIN_PASSWORD`
(`BootstrapAdminRunner`) when no enabled Administrateur exists; others are managed through `/api/users`. Disabling
a user, changing their role or resetting their password expires their open sessions (`SessionRegistry`).

### Persistence

H2 by default (dev), file-based at `./data/rfidbackdb.mv.db`; production (`prod` profile) uses PostgreSQL, dumped daily
and before every deployment to external storage (`deploy/vps/backup.sh`). `spring.jpa.hibernate.ddl-auto: update` — there is no migration tool (Flyway/Liquibase) yet, so schema
changes happen by editing entities and letting Hibernate update the schema at boot. `ddl-auto` never relaxes an existing
constraint nor widens an enum column: such changes run at startup, idempotently: `author_id` nullable (spec 008
kiosk) in `configuration/ConformityAuthorSchemaUpgrade`, and `app_user.role` rebuilt from every `Role` value (native
`ENUM` on H2, `app_user_role_check` on PostgreSQL, spec 019) in `configuration/RoleColumnSchemaUpgrade`. A new value
in another enum column (`reader.mode`, `record.anomaly`, …) needs the same. Readers are never physically deleted: `DELETE /api/readers/{id}` (a disabled reader only) sets `reader.deleted_at`,
which hides the reader from every list and line but keeps its uid taken and its records (spec 002, FR-008).
A production scan takes the tag out of its bucket: `tag.counted_record_id` points at the record that counted it, and
registering the tag into a bucket again clears it. `TagService.registerScan` applies five rules in order (spec 015,
research R3): the same pass (same reader, `app.scan.duplicate-window`); two tags of one bucket read by one reader
within the Cheat gap, one record turned Cheat; a counted tag read again by any reader within the re-read delay of
its last read (`tag.last_read_at`), ignored; a counted tag read again later, on any day, a new Doublon / perdu record
with no picker; else a new record. The re-read delay and the Cheat gap are set by the Administrateur on
`front/settings.html` (`GET/PUT /api/scan-settings`, table `scan_setting`, read at every scan; no row = the
`app.scan.reread-window` / `app.scan.crate-window` default). Doublon / perdu records are not crates: every
`GET /api/records/stats` total leaves them out and counts them apart (`duplicates`); `GET /api/records/anomalies`
(Administrateur, `front/anomalies.html`) lists a period's Doublon / perdu and Cheat records for correction.
Deleting a bucket (`DELETE /api/buckets/{id}`, spec 006) frees its tags and unlinks its records (`record.bucket_id`),
which keep their picker; the number can be used again.
Work hours live in `picker_work_day`, one row per picker and station day in whole minutes (no row = not entered);
`GET /api/records/stats` sums them per picker next to the crates per activity, only without a reader (hours are not
per line). Pickers are never physically deleted: `DELETE /api/pickers/{id}` sets `picker.deleted_at`, which hides them from the lists, bucket assignment and hour entry but keeps their name taken and their records and hours on the dashboard (spec 001, FR-010).
One-off data changes also run at startup, recorded in table
`data_upgrade` so they run once (`configuration/OffListTagPurge`: deleted the tags not in the reference list stored
before spec 010's revision).
`APP_STATION_TIME_ZONE` (default `Europe/Paris`) is the zone of the dashboard's days and hours (`GET /api/records/stats`,
spec 007) and of the midnight reset of every line's current activity (spec 012: `service/ActivityDailyReset` at midnight
and at startup, plus the rule on read in `service/LineActivityService`, so a choice from a previous day is never
stamped on a record). The reset gives a line its only associated active activity, else none, and an Administrateur
change that leaves a line without activity gives it the one that remains (`startNewDay` / `applyDefaultIfNone`);
`reader.current_activity_set_at` dates the line's state, "no activity" included, which tells a restart during the day
from a new day. Startup fails for a zone whose offset is not a whole number of hours. The reference tag list (spec 010) is
`src/main/resources/tags/rfid_tag_list.csv`, loaded at startup by `service/ReferenceTagList` (startup fails on a missing,
empty or malformed file); a uid is matched on its last 12 characters only (the readers send `E28069150000…` where
the file has `E28069152000…`). A uid not in it is never stored: its scans and registration reads are ignored
(`200`), a bucket registration with it is refused (`400`). Changing the list means shipping a new version. Config is split across
`application.yml` (activates the `dev` profile) plus `application-dev.yml` / `application-prod.yml`.

### Deployment

`.github/workflows/ci.yml` tests every PR and push to `dev`/`main` (test classes run in alphabetical order, as on CI),
then publishes the images `ghcr.io/azertyny/rfid-backend` and `rfid-web` tagged `<branch>-<7-char sha>`. Production is
`https://vegelink.apolog.fr` on one VPS, changed only by the manual `deploy.yml` workflow (a `main-*` tag). Runbook:
`deploy/INSTALL.md`; design: `.specify/specs/009-deploiement-vps/`. Tests must not rely on the `XSRF-TOKEN` cookie after
another class used `spring-security-test`'s `csrf()`: it swaps the shared CSRF repository (see `AuthFlowSecurityTest`).

### Docs

`/doc` has PlantUML diagrams (principle diagram, tag lifecycle, DB diagram) and `20251116-use_cases.md`
(French use-case specs for picker/tag/bucket management) — check these before assuming behavior for a flow that
isn't obvious from code alone.
