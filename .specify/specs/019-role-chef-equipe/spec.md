# Feature Specification: Rôle « Chef d'équipe »

**Feature Branch**: `019-role-chef-equipe`

**Created**: 2026-12-06

**Status**: Draft

**Input**: User description: "I want to add a new role like "chef d'équipe" that would have access to dashboard, cueilleurs, heures, activités, tags, et paquets"

## Contexte

L'application connaît aujourd'hui deux rôles (spec `008`) : l'**Administrateur**, qui peut tout faire, et
l'**Opérateur**, qui consulte les lectures, bascule la conformité et voit le tableau de bord, sans rien gérer. Sur le
terrain, le chef d'équipe organise la récolte au quotidien : il inscrit les cueilleurs, saisit leurs heures, prépare
les paquets (enregistrement des tags, affectation aux cueilleurs) et choisit les activités des lignes. Aujourd'hui il
lui faut un compte Administrateur pour cela, ce qui lui donne aussi la main sur les comptes utilisateurs, les
lecteurs, les paramètres de scan et la levée des anomalies, qui ne relèvent pas de son métier.

Cette fonctionnalité ajoute un troisième rôle, **Chef d'équipe**, entre les deux : il a accès au tableau de bord et
aux pages Cueilleurs, Heures, Activités, Tags et Paquets, et à rien d'autre de ce qui est réservé à l'Administrateur.

## Clarifications

### Session 2026-12-06

- Q: Sur les pages Cueilleurs, Heures, Activités, Tags et Paquets, le Chef d'équipe a-t-il tous les droits de l'Administrateur ou une partie seulement ? → A: Tous les droits de l'Administrateur sur ces cinq pages, suppressions comprises.
- Q: Un Chef d'équipe gère-t-il tout le site ou seulement sa propre équipe ? → A: Tout le site : aucune notion d'équipe, chaque Chef d'équipe voit et gère tous les cueilleurs, heures, paquets, activités et lignes.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Gérer la récolte du jour en Chef d'équipe (Priority: P1)

Un Chef d'équipe se connecte. Le menu lui propose Tableau de bord, Cueilleurs, Heures, Activités, Tags et Paquets.
Sur chacune de ces pages, il fait ce que la page permet à un Administrateur (FR-004), sans voir ni atteindre
Lecteurs, Utilisateurs, Paramètres ni Anomalies.

**Why this priority**: c'est l'objet de la demande ; sans cela le chef d'équipe reste Administrateur ou ne peut pas
travailler.

**Independent Test**: créer un compte Chef d'équipe, se connecter avec, parcourir les six pages et y effectuer
chaque action permise ; vérifier que le menu ne montre pas les quatre autres entrées.

**Acceptance Scenarios**:

1. **Given** un Chef d'équipe connecté, **When** il ouvre n'importe quelle page, **Then** le menu montre Tableau de
   bord, Cueilleurs, Heures, Activités, Tags et Paquets, et ne montre ni Lecteurs, ni Utilisateurs, ni Paramètres.
2. **Given** un Chef d'équipe connecté, **When** il ouvre la page Cueilleurs, Heures, Activités, Tags ou Paquets,
   **Then** la page s'affiche et fonctionne (pas de « Accès refusé »).
3. **Given** un Chef d'équipe connecté sur le tableau de bord, **When** des lectures Doublon / perdu ou Cheat
   existent, **Then** il voit leurs totaux mais aucun lien vers la page Anomalies.
4. **Given** un Chef d'équipe connecté, **When** il saisit les heures d'un cueilleur, **Then** elles sont
   enregistrées et apparaissent au tableau de bord comme si un Administrateur les avait saisies.
5. **Given** un Chef d'équipe connecté, **When** il enregistre des tags sur un paquet puis affecte ce paquet à un
   cueilleur, **Then** les deux opérations réussissent.

---

### User Story 2 - Les pages et actions réservées restent fermées (Priority: P1)

Un Chef d'équipe qui saisit directement l'adresse d'une page réservée, ou dont le navigateur appelle une action
réservée, est refusé par le serveur, pas seulement par l'interface.

**Why this priority**: le rôle n'a de sens que si sa limite est réelle ; c'est la condition de sécurité de la
fonctionnalité.

**Independent Test**: pour chaque action de la matrice d'accès (FR-005), l'appeler en Chef d'équipe et vérifier la
réponse attendue (autorisé ou « accès refusé »).

**Acceptance Scenarios**:

1. **Given** un Chef d'équipe connecté, **When** il ouvre l'adresse de la page Lecteurs, Utilisateurs, Paramètres ou
   Anomalies, **Then** il voit « Accès refusé ».
2. **Given** un Chef d'équipe connecté, **When** il tente de créer un utilisateur, de créer, désactiver ou supprimer
   un lecteur, de renouveler son jeton, de modifier les paramètres de scan ou de consulter la liste des anomalies,
   **Then** le serveur refuse (`403`) et rien ne change.
3. **Given** un Chef d'équipe connecté, **When** il demande la liste des lecteurs, **Then** elle ne contient aucun
   jeton de lecteur.
4. **Given** une lecture Doublon / perdu ou Cheat, **When** un Chef d'équipe tente d'en changer la conformité,
   **Then** le serveur refuse (`403`), comme pour un Opérateur (spec `015`, FR-010).

---

### User Story 3 - Créer et gérer des comptes Chef d'équipe (Priority: P2)

L'Administrateur choisit le rôle Chef d'équipe à la création d'un compte, ou change le rôle d'un compte existant
vers ou depuis Chef d'équipe, depuis la page Utilisateurs.

**Why this priority**: indispensable pour que le rôle serve, mais simple extension de la gestion des comptes
existante (spec `008`).

**Independent Test**: en Administrateur, créer un Chef d'équipe, se connecter avec ; passer un Opérateur en Chef
d'équipe et vérifier qu'il doit se reconnecter et qu'il a ensuite les nouveaux accès.

**Acceptance Scenarios**:

1. **Given** un Administrateur sur la page Utilisateurs, **When** il crée un compte, **Then** il peut choisir parmi
   Administrateur, Chef d'équipe et Opérateur, et la liste affiche le rôle de chaque compte en français.
2. **Given** un Chef d'équipe connecté, **When** un Administrateur change son rôle, **Then** ses sessions ouvertes
   sont fermées (comme aujourd'hui pour tout changement de rôle) et sa prochaine connexion porte le nouveau rôle.
3. **Given** le seul Administrateur actif, **When** on tente de le passer en Chef d'équipe, **Then** le refus actuel
   s'applique (il doit toujours rester au moins un Administrateur actif).

---

### User Story 4 - Le Chef d'équipe garde ce que peut faire un Opérateur (Priority: P3)

Le Chef d'équipe consulte les lectures d'une ligne et bascule leur conformité, comme un Opérateur, et choisit
l'activité courante d'une ligne.

**Why this priority**: évite de lui donner deux comptes ; ces droits existent déjà pour l'Opérateur.

**Independent Test**: en Chef d'équipe, ouvrir l'écran des lectures d'une ligne, basculer une lecture Conforme en
Non conforme, changer l'activité courante de la ligne.

**Acceptance Scenarios**:

1. **Given** un Chef d'équipe connecté, **When** il ouvre l'écran des lectures d'une ligne, **Then** il voit les
   lectures et peut basculer la conformité d'une lecture Conforme ou Non conforme ; la modification lui est
   attribuée dans l'historique.
2. **Given** un Chef d'équipe connecté, **When** il choisit l'activité courante d'une ligne, **Then** elle est
   appliquée et le changement lui est attribué.

---

### Edge Cases

- Un compte Chef d'équipe désactivé ne peut plus se connecter et ses sessions ouvertes sont fermées (comportement
  actuel de la désactivation, inchangé).
- Un Chef d'équipe déjà connecté dont le rôle passe à Opérateur ne garde pas, même un instant, ses anciens accès :
  sa session est fermée au changement.
- Le Chef d'équipe, sur la page Tags, doit pouvoir choisir le lecteur d'enregistrement d'une session sans que la
  liste des lecteurs lui révèle leurs jetons.
- Le Chef d'équipe, sur la page Activités, voit les lignes (lecteurs) pour leur associer des activités, sans pouvoir
  créer, modifier, désactiver ni supprimer un lecteur.
- Un compte Chef d'équipe ne peut pas être le compte créé au démarrage (le compte de démarrage est toujours un
  Administrateur).
- Les comptes et les historiques existants ne changent pas : aucun compte ne devient Chef d'équipe sans action d'un
  Administrateur.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Le système DOIT connaître un troisième rôle, **Chef d'équipe**, en plus d'Administrateur et
  d'Opérateur. Un compte a toujours exactement un rôle.
- **FR-002**: Un Administrateur DOIT pouvoir créer un compte Chef d'équipe et changer le rôle d'un compte vers ou
  depuis Chef d'équipe, avec les règles actuelles de la gestion des comptes (fermeture des sessions au changement de
  rôle, au moins un Administrateur actif).
- **FR-003**: Le Chef d'équipe DOIT avoir accès au tableau de bord et aux pages Cueilleurs, Heures, Activités, Tags
  et Paquets, et à aucune autre page réservée à l'Administrateur (Lecteurs, Utilisateurs, Paramètres, Anomalies).
- **FR-004**: Sur les pages Cueilleurs, Heures, Activités, Tags et Paquets, le Chef d'équipe DOIT pouvoir faire
  toutes les actions que la page permet à un Administrateur : créer, modifier et supprimer des cueilleurs, saisir
  les heures, créer, modifier, désactiver et supprimer des activités et les associer aux lignes, enregistrer des tags
  sur un paquet, affecter, désaffecter et supprimer des paquets.
- **FR-005**: Le système DOIT appliquer les droits du Chef d'équipe côté serveur, action par action, selon la
  matrice d'accès de la spec `008` complétée d'une colonne Chef d'équipe : autorisé pour les actions de FR-003 et
  FR-004, refusé (`403`) pour toutes les autres actions réservées à l'Administrateur. Masquer un lien dans
  l'interface ne suffit pas.
- **FR-006**: Le Chef d'équipe DOIT garder tous les droits de l'Opérateur : consultation des lectures, bascule de la
  conformité d'une lecture Conforme ou Non conforme, choix de l'activité courante d'une ligne, tableau de bord.
- **FR-007**: Le Chef d'équipe NE DOIT PAS pouvoir lever une anomalie (changer la conformité d'une lecture
  Doublon / perdu ou Cheat), ni consulter la liste des anomalies ou l'historique de conformité d'une lecture, qui
  restent réservés à l'Administrateur.
- **FR-008**: Aucune réponse destinée à un Chef d'équipe NE DOIT contenir le jeton d'un lecteur.
- **FR-009**: Le menu de chaque page DOIT montrer au Chef d'équipe les seules entrées auxquelles il a accès (FR-003),
  et une page qu'il n'a pas le droit d'ouvrir DOIT afficher « Accès refusé ».
- **FR-010**: Les actions d'un Chef d'équipe qui sont aujourd'hui attribuées à leur auteur (modification de
  conformité, changement d'activité courante d'une ligne) DOIVENT lui être attribuées de la même façon qu'à un autre
  utilisateur.
- **FR-011**: Partout où un rôle est affiché (page Utilisateurs notamment), le rôle DOIT
  s'afficher « Chef d'équipe ».

### Key Entities

- **Utilisateur** (spec `008`) : son rôle peut désormais valoir Administrateur, Chef d'équipe ou Opérateur. Rien
  d'autre ne change.
- **Rôle Chef d'équipe** : ensemble de droits : ceux de l'Opérateur, plus les pages Cueilleurs, Heures, Activités,
  Tags et Paquets (FR-004) ; jamais les comptes, les lecteurs, les paramètres de scan ni les anomalies.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100 % des actions de la matrice d'accès renvoient la réponse attendue pour un Chef d'équipe (autorisé
  ou refusé), vérifié par des tests automatisés, sans changement de réponse pour les profils existants (anonyme,
  Opérateur, Administrateur, kiosque).
- **SC-002**: Un chef d'équipe fait sa journée (inscrire un cueilleur, enregistrer et affecter des paquets, choisir
  les activités, saisir les heures, consulter le tableau de bord) sans jamais avoir besoin d'un compte Administrateur.
- **SC-003**: Aucun jeton de lecteur n'apparaît dans une réponse destinée à un Chef d'équipe.
- **SC-004**: Un Administrateur crée un compte Chef d'équipe en moins d'une minute depuis la page Utilisateurs, et ce
  compte atteint le tableau de bord dès sa première connexion.

## Assumptions

- Le Chef d'équipe est un sur-ensemble de l'Opérateur (FR-006) : il n'a pas besoin d'un second compte pour consulter
  les lectures et basculer leur conformité.
- La page Anomalies et la levée des anomalies restent réservées à l'Administrateur : elles ne sont pas dans la liste
  demandée, et la spec `015` les réserve explicitement.
- « Activités » comprend la création des activités et leur association aux lignes ; pour cette association, le Chef
  d'équipe voit la liste des lignes (lecteurs) sans jetons, mais ne gère pas les lecteurs eux-mêmes.
- « Tags » comprend les sessions d'enregistrement des tags sur un paquet ; le choix du lecteur d'enregistrement se
  fait dans la liste des lecteurs, sans jetons.
- Pas de notion d'équipe : un Chef d'équipe voit et gère tout le site (tous les cueilleurs, heures, paquets,
  activités et lignes, tableau de bord complet), comme l'Administrateur sur ces pages. Plusieurs Chefs d'équipe ont
  exactement les mêmes droits. Le rattachement de cueilleurs à une équipe est hors périmètre.
- Un seul rôle par compte, pas de droits configurables à la carte : les droits du Chef d'équipe sont fixés par cette
  spec et changent par une nouvelle version.
- Le kiosque tactile d'une ligne (jeton du lecteur) n'est pas concerné.
- Le nom technique du rôle et la façon de le stocker relèvent du plan ; le libellé affiché est « Chef d'équipe ».
