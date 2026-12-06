# Data Model: Rôle « Chef d'équipe »

**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md)

## Role (`entity/Role`, API schema `Role`)

| Value | Label | Since |
|---|---|---|
| `ADMINISTRATEUR` | Administrateur | spec 008 |
| `CHEF_EQUIPE` | Chef d'équipe | **this spec** |
| `OPERATEUR` | Opérateur | spec 008 |

Authority: `ROLE_<value>`. Rights: [contracts/access-matrix.md](contracts/access-matrix.md).

## User (`app_user`, spec 008), unchanged except for the role's values

- `role`: one of the three values above, `NOT NULL`. No new column, no data migration: no existing account changes
  role (spec, Edge Cases).
- Column type after `configuration/RoleColumnSchemaUpgrade` (research R2):
  - H2: `ENUM('ADMINISTRATEUR','CHEF_EQUIPE','OPERATEUR') NOT NULL`
  - PostgreSQL: `varchar(20) NOT NULL` with `app_user_role_check CHECK (role IN ('ADMINISTRATEUR','CHEF_EQUIPE','OPERATEUR'))`

## Rules on users (unchanged, now covering the third value)

- At least one enabled `ADMINISTRATEUR`: changing the last one to `CHEF_EQUIPE` or `OPERATEUR`, or disabling it, is
  refused (`409`).
- Changing a user's role, disabling them or resetting their password expires their open sessions.
- The bootstrap account (`BootstrapAdminRunner`) is always `ADMINISTRATEUR`.

## Authors recorded by existing tables (unchanged)

A Chef d'équipe is an ordinary `app_user`: `record_conformity_change.author_id`,
`line_activity_change` author, `picker_work_day` last change and `registration_session.started_by` refer to them
exactly as to an Administrateur or an Opérateur (FR-010).
