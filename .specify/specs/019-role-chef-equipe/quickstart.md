# Quickstart: valider le rôle « Chef d'équipe »

**Feature**: [spec.md](spec.md) | Matrix: [contracts/access-matrix.md](contracts/access-matrix.md)

## Automated

```zsh
mvn clean test -Dtest='AccessMatrixSecurityTest,ReaderTokenVisibilityTest,UserManagementSecurityTest,RoleColumnSchemaUpgradeTest'
mvn clean test        # whole suite, nothing else changes (SC-001)
```

Expected: every route of the matrix answers the expected code for the Chef d'équipe profile, and the existing
profiles' expectations are unchanged.

## Schema upgrade on an existing database

1. Start the app on the existing dev database (`./data/rfidbackdb.mv.db`, created with two roles):
   `APP_BOOTSTRAP_ADMIN_USERNAME=admin APP_BOOTSTRAP_ADMIN_PASSWORD=change-me mvn spring-boot:run`.
   The log shows the role column upgrade; startup succeeds.
2. Restart: the upgrade runs again without error.
3. On PostgreSQL (local Postgres.app or the `db` service of `deploy/docker-compose.yml`), start once with the
   previous version (schema created with two roles), then with this one, `prod` profile: startup succeeds and
   `\d app_user` shows `app_user_role_check` with the three values (research R2).

## Manual (front)

1. As Administrateur, `users.html`: create `chef1` with the role « Chef d'équipe ». The list shows « Chef d'équipe ».
2. Log in as `chef1`: you land on the dashboard. The menu shows Tableau de bord, Cueilleurs, Heures, Activités, Tags,
   Paquets only.
3. Create a picker, enter their hours for today, create an activity and associate it with a line, register tags on
   a packet (a reader in registration mode is needed), assign the packet to the picker, delete a test packet: all
   succeed.
4. Dashboard: Doublon / perdu and Cheat figures are shown, not clickable.
5. Open `readers.html`, `users.html`, `settings.html`, `anomalies.html` by URL: « Accès refusé ».
6. `reader.html` for a line: toggle a Conforme record; a Doublon / perdu or Cheat record cannot be changed.
7. As Administrateur, change `chef1` to Opérateur: `chef1`'s next request goes to the login page; after logging in
   again, Cueilleurs is « Accès refusé ».
