# Implementation Plan: Rôle « Chef d'équipe »

**Branch**: `019-role-chef-equipe` | **Date**: 2026-12-06 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `.specify/specs/019-role-chef-equipe/spec.md`

## Summary

Add a third user role, `CHEF_EQUIPE` (« Chef d'équipe »), between Opérateur and Administrateur. It has every
Opérateur right, plus the Administrateur's rights on pickers, work hours, activities (including their
association with lines), tag registration and packets, for the whole site. Users, readers, scan settings,
anomalies and conformity history stay Administrateur only.

Technical approach:
- add the value to `entity/Role` and to the OpenAPI `Role` schema (research R1);
- add a startup schema upgrade, because the database column only accepts the two existing values on H2 and on
  PostgreSQL (R2);
- add `CHEF_EQUIPE` to the user chain's rules in `SecurityConfig`, with one new matcher for
  `PUT /api/readers/{id}/activities` (R3). The service checks are already strict "is Administrateur" tests, so the
  services don't change;
- add a generic `data-roles` attribute for links in the front, and add the role to the page guards, the login
  landing page and the users page (R4);
- extend the access-matrix tests (R5).

## Technical Context

**Language/Version**: Java 21; plain HTML/JS front (no build)

**Primary Dependencies**: Spring Boot 3.5.7 (Web, Security, Data JPA / Hibernate 6), openapi-generator-maven-plugin
(delegate pattern), Bootstrap 5 front

**Storage**: H2 file (dev), PostgreSQL (prod), `ddl-auto: update`; no migration tool, so the role column is widened by
a startup `ApplicationRunner` (R2)

**Testing**: JUnit 5, Spring Boot Test, MockMvc, `spring-security-test` (`user(...).roles(...)`), in-memory H2
(`test` profile)

**Target Platform**: Linux VPS (Docker: `rfid-backend` + Caddy `rfid-web`), browsers on site PCs and line kiosks

**Project Type**: web service + static web front

**Performance Goals**: no change (one more role in the authorization rules)

**Constraints**: the server must enforce every refusal (FR-005); never expose a reader token to a non-Administrateur
(FR-008); existing profiles' access must not change (SC-001); startup must succeed on existing dev and prod databases

**Scale/Scope**: 1 enum value, 1 new config class, about 12 security rules, 11 front pages (navbar), about 6 test
classes

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` is still the unfilled template: there are no ratified principles and so no gates.
The project conventions in `CLAUDE.md` are followed instead:
- the API is changed in `api.yaml` first (enum value only);
- the route × role matrix stays in `SecurityConfig`'s `authorizeHttpRequests`;
- schema changes that `ddl-auto` cannot make run at startup, idempotently (`ConformityAuthorSchemaUpgrade` pattern);
- tests run on the `test` profile.

**Post-design re-check**: still no violation and no complexity to justify.

## Project Structure

### Documentation (this feature)

```text
.specify/specs/019-role-chef-equipe/
├── spec.md
├── plan.md                    # this file
├── research.md                # R1–R5
├── data-model.md
├── quickstart.md
├── contracts/
│   └── access-matrix.md       # routes × roles, OpenAPI and page changes
├── checklists/requirements.md
└── tasks.md                   # /speckit-tasks (not created here)
```

### Source Code (repository root)

```text
src/main/resources/openapi/api.yaml                 # Role enum + descriptions (R1)
src/main/java/com/rfidback/
├── entity/Role.java                                # + CHEF_EQUIPE (R1)
├── configuration/
│   ├── RoleColumnSchemaUpgrade.java                # new: widens app_user.role on H2 / PostgreSQL (R2)
│   └── SecurityConfig.java                         # user chain rules (R3)
src/test/java/com/rfidback/
├── configuration/RoleColumnSchemaUpgradeTest.java  # new (R5)
└── security/
    ├── AccessMatrixSecurityTest.java               # + CHEF_EQUIPE profile (SC-001)
    ├── ReaderTokenVisibilityTest.java              # no apitoken for the Chef d'équipe (SC-003)
    └── UserManagementSecurityTest.java             # create / change role / last-admin rule
src/test/java/com/rfidback/controller/RecordApiTest.java   # anomaly PATCH 403, normal toggle OK
front/
├── auth.js                                         # data-roles handling (R4)
├── login.html                                      # landing page for CHEF_EQUIPE
├── users.html                                      # role option + label
├── index.html, reader.html                         # CHEF_EQUIPE allowed
├── pickers.html, work-hours.html, activities.html,
│   tags.html, buckets.html                         # requireRole + CHEF_EQUIPE; tags empty-state link
└── *.html (navbar of every page)                   # five links: data-roles="ADMINISTRATEUR CHEF_EQUIPE"
CLAUDE.md                                           # three roles, the role upgrade
```

**Structure Decision**: the existing single Spring Boot project plus the static `front/`. No new package, and only
one new production class.

## Complexity Tracking

No constitution violations to justify.
