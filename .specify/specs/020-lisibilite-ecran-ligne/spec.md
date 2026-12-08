# Feature Specification: Lisibilité de l'écran de ligne quand les caisses s'enchaînent

**Feature Branch**: `020-lisibilite-ecran-ligne`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "The current reader.html page is not clear when many cagettes are on the line and read on the row"

## Contexte

L'écran de la ligne (kiosque tactile de la ligne, ou l'écran « Contrôle qualité » ouvert par un utilisateur connecté,
specs `004`, `008`, `012`, `015`) montre les dernières lectures du lecteur sous forme de cartes alignées derrière la
zone « SCAN ». L'opérateur s'en sert pour repérer une caisse non conforme et la marquer en touchant sa carte.

Quand peu de caisses passent, cela fonctionne. Quand plusieurs caisses sont lues à la suite, l'écran devient
difficile à suivre :

| Constat aujourd'hui                                                                                              | Conséquence sur la ligne                                                                  |
|------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------|
| **5** cartes côte à côte, toutes de même taille et de même aspect                                                | L'œil ne sait pas où regarder ; la caisse qui vient de passer ne ressort pas              |
| Chaque nouvelle lecture **décale toutes les cartes** d'un cran, jusqu'à plusieurs fois par seconde               | L'œil perd la carte qu'il suivait ; la carte change sous le doigt au moment du toucher    |
| Rien sur la caisse physique ne la rattache à une carte : seul **l'ordre de passage** permet de les associer, et l'écran ne le rend pas évident | Deux caisses lues dans la même seconde sont indiscernables ; on ne sait pas laquelle toucher |
| Une nouvelle lecture n'est **pas signalée** autrement que par le décalage                                       | On ne voit pas qu'une caisse vient d'être lue                                             |

Cette fonctionnalité rend l'écran lisible et sûr à toucher pendant une rafale de lectures : moins de cartes, plus
grandes, dont l'ordre suit celui des caisses sur le convoyeur. Elle ne change ni les règles de lecture (spec `015`),
ni qui peut basculer la conformité ou lever une anomalie (specs `008`, `015`, `019`).

## Clarifications

### Session 2026-12-07

- Q: Quel repère l'opérateur voit-il sur la caisse physique pour la rattacher à une carte ? → A: Aucun. L'opérateur
  rattache une caisse à sa carte uniquement par l'ordre de passage ; l'écran doit rendre cet ordre évident et n'a pas
  à afficher de numéro de paquet ni de nom de cueilleur.
- Q: Combien de dernières caisses l'écran doit-il garder visibles ? → A: 3, au lieu de 5 aujourd'hui : moins de
  cartes, plus grandes et lisibles de loin. Une caisse plus ancienne que les 3 dernières n'est plus corrigeable depuis
  cet écran.
- Q: Faut-il une couleur différente pour chaque caisse ? → A: Non. La couleur d'une carte est réservée à son statut
  (spec `015`) ; une couleur par caisse brouillerait ce code et ne correspond à rien sur la caisse physique. L'ordre de
  passage se montre par la position, la taille, la luminosité et un libellé de rang.
- Q: Pendant que le doigt de l'opérateur est sur une carte, les nouvelles caisses peuvent-elles encore faire glisser
  les cartes ? → A: Oui : aucun maintien, ni pendant le toucher ni après. L'écran se met à jour normalement en
  permanence ; un toucher agit toujours sur la caisse de la carte touchée, même si la carte glisse pendant le toucher.
  Le maintien de 3 s après un toucher, prévu un temps, n'est pas retenu.

### Session 2026-12-08

- Q: Quelle taille pour la carte de l'avant-dernière caisse par rapport à la plus récente ? → A: Plus grande que la
  plus récente : la carte « Avant-dernière » est la plus grande de l'écran. La plus récente reste contre la zone SCAN,
  plus petite qu'elle ; la « Précédente » reste la plus petite et la plus atténuée.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Rattacher chaque caisse à sa carte par l'ordre de passage (Priority: P1)

Plusieurs caisses passent devant le lecteur à quelques secondes, voire dans la même seconde. Rien sur la caisse ne la
désigne : l'opérateur sait seulement qu'elle est « celle qui vient de passer », « l'avant-dernière » ou
« l'antépénultième ». L'écran présente les 3 dernières caisses dans l'ordre du convoyeur, la plus récente contre la
zone SCAN et signalée comme nouvelle, l'avant-dernière à sa suite en plus grand, la précédente ensuite en plus petit. L'opérateur retrouve la carte d'une caisse sans
hésiter.

**Why this priority**: c'est le cœur du problème : tant que l'ordre n'est pas évident, l'opérateur ne peut pas marquer
la bonne caisse, et une rafale rend toute correction hasardeuse.

**Independent Test**: faire lire 3 caisses en moins de 2 secondes ; un opérateur à qui l'on désigne l'une des trois
caisses physiques (« celle du milieu ») touche la bonne carte du premier coup.

**Acceptance Scenarios**:

1. **Given** trois caisses lues dans la même seconde, **When** l'opérateur regarde l'écran, **Then** les trois cartes
   apparaissent dans leur ordre de passage, la plus récente à côté de la zone SCAN, et cet ordre se lit sans ambiguïté.
2. **Given** une nouvelle caisse lue, **When** l'écran se met à jour, **Then** sa carte prend la place contre la zone SCAN
   avec le signal de nouvelle lecture ; la carte « Avant-dernière » est la plus grande de l'écran, et la
   « Précédente » la plus petite et légèrement atténuée ; chaque carte porte son libellé de rang.
4. **Given** trois caisses de même statut, **When** l'opérateur regarde l'écran, **Then** les trois cartes ont la même
   couleur et se distinguent seulement par leur position, leur taille et leur libellé de rang.
3. **Given** une 4ᵉ caisse lue, **When** l'écran se met à jour, **Then** la plus ancienne des trois sort de l'écran et
   seules les 3 dernières restent.

---

### User Story 2 - Un toucher qui agit toujours sur la bonne caisse, des cartes qu'on suit des yeux (Priority: P1)

Pendant une rafale, l'écran ne doit pas faire « sauter » les cartes à chaque lecture : elles glissent d'une place à
la suivante. Quand l'opérateur pose le doigt sur une carte, c'est bien cette lecture-là qui change de conformité, même
si d'autres caisses sont lues au même instant et que la carte glisse pendant le toucher. L'écran ne se fige jamais.

**Why this priority**: un toucher qui bascule la mauvaise caisse fausse la conformité d'un cueilleur à son insu ; c'est
une erreur silencieuse, plus grave que la gêne de lecture. Avec 3 cartes seulement, une carte quitte l'écran vite :
le risque de toucher une carte qui change est plus grand.

**Independent Test**: lancer une lecture toutes les 0,5 s pendant 10 s et, pendant ce temps, toucher une carte
désignée : seule la lecture désignée change de conformité, aucune autre.

**Acceptance Scenarios**:

1. **Given** une rafale de lectures en cours, **When** l'opérateur touche une carte, **Then** la conformité basculée
   est celle de la lecture affichée sur cette carte au moment du toucher, jamais celle d'une autre.
2. **Given** l'opérateur touche une carte pendant une rafale, **When** de nouvelles lectures arrivent pendant ou juste
   après le toucher, **Then** l'écran continue de se mettre à jour sans pause, la carte touchée garde son nouveau
   statut en glissant avec les autres, et ce statut n'est jamais remplacé, même un instant, par l'ancien.
3. **Given** de nouvelles lectures arrivent, **When** l'écran se met à jour, **Then** les cartes déjà affichées se
   déplacent de façon suivable par l'œil (pas de saut instantané), et la nouvelle carte est signalée comme nouvelle
   pendant un court instant.

---

### User Story 3 - Des cartes lisibles de loin (Priority: P2)

Avec 3 cartes au lieu de 5, chaque carte occupe plus de place. Son statut (Conforme, Non conforme, Doublon / perdu,
Cheat) se lit de loin, depuis le poste de travail, sans s'approcher de l'écran.

**Why this priority**: utile une fois l'ordre évident (US1) et l'écran stable (US2) ; c'est ce qui rend le passage de 5
à 3 cartes profitable.

**Independent Test**: afficher les 4 statuts sur l'écran du kiosque de ligne et les faire lire à un opérateur placé
à 2 mètres.

**Acceptance Scenarios**:

1. **Given** des statuts différents à l'écran, **When** l'opérateur regarde depuis son poste, **Then** chaque statut
   est reconnaissable par sa couleur et son libellé, avec les codes couleur de la spec `015`.
2. **Given** l'écran du kiosque de ligne, **When** 3 cartes sont affichées, **Then** elles tiennent toutes à l'écran
   sans défilement.

---

### Edge Cases

- La carte touchée glisse ou quitte l'écran pendant le toucher : le toucher agit sur sa lecture (FR-004) ; si la
  carte est déjà en train de sortir, il n'a aucun effet.
- Une carte change de statut sous les yeux de l'opérateur (Conforme devenue Cheat quand le second tag de la caisse est
  lu, anomalie levée par l'Administrateur) : ce que fait un toucher suit le statut affiché à cet instant (FR-009).
- Rafale de plus de 3 caisses : les plus anciennes quittent l'écran et ne sont plus corrigeables depuis l'écran de
  ligne ; c'est accepté (voir Clarifications). Leur correction passe par les écrans existants hors de la ligne.
- Deux tags d'une même caisse lus en même temps (Cheat, spec `015`) : une seule carte, au statut Cheat, comme
  aujourd'hui.
- Une lecture déjà affichée change de statut ailleurs (Administrateur sur l'écran des anomalies, autre utilisateur
  sur un autre écran) : sa carte se met à jour sur place, sans changer de position.
- Coupure de liaison pendant une rafale : l'écran le signale comme aujourd'hui ; au retour, il affiche les 3 dernières
  lectures dans leur ordre de passage.
- L'opérateur touche une carte qui sort de l'écran à cet instant : le toucher s'applique à la lecture touchée ou
  n'a aucun effet, jamais à une autre lecture.
- Une lecture Doublon / perdu ou Cheat touchée par le kiosque, l'Opérateur ou le Chef d'équipe : rien ne bascule,
  comme aujourd'hui (spec `015`, FR-010).
- Moins de 3 lectures pour la ligne : seules celles qui existent s'affichent, sans carte vide trompeuse.
- Lecteur désactivé ouvert par un utilisateur connecté : ses 3 dernières lectures restent consultables.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: L'écran MUST afficher les **3** dernières lectures de la ligne, et seulement elles.
- **FR-002**: Les cartes MUST être présentées dans l'ordre de passage des caisses, la plus récente contre la zone SCAN,
  de sorte que l'ordre se lise sans ambiguïté, même pour des lectures de la même seconde.
- **FR-003**: Les tailles des cartes MUST suivre leur rang : la carte « Avant-dernière » est la plus grande de
  l'écran ; la carte la plus récente, contre la zone SCAN, est plus petite qu'elle ; la carte « Précédente » est la
  plus petite et légèrement atténuée. Aucune de ces différences ne change la couleur de statut. Les 3 cartes tiennent
  à l'écran sans se chevaucher ni masquer de libellé.
- **FR-003a**: Chaque carte MUST porter un libellé de rang lisible à 2 mètres (« Dernière », « Avant-dernière »,
  « Précédente », ou 1 · 2 · 3 compté depuis la zone SCAN).
- **FR-003b**: La couleur d'une carte MUST dépendre de son statut seul (spec `015`) : aucune couleur n'est attribuée
  par caisse, par rang ou par cueilleur.
- **FR-004**: Un toucher sur une carte MUST agir sur la lecture affichée sur cette carte au moment du toucher, quelles
  que soient les lectures arrivées entre-temps.
- **FR-005**: L'écran MUST NOT se figer, ni pendant ni après un toucher : les nouvelles lectures s'affichent et les
  cartes glissent comme à l'ordinaire. Le nouveau statut d'une carte touchée MUST s'afficher aussitôt et ne jamais être
  remplacé, même un instant, par l'ancien statut.
- **FR-006**: L'arrivée d'une nouvelle lecture MUST être signalée visuellement sur sa carte pendant un court instant
  (de l'ordre de 2 s), et le déplacement des cartes existantes MUST être progressif, pas un saut instantané.
- **FR-007**: Le statut de chaque carte (Conforme, Non conforme, Doublon / perdu, Cheat) MUST être reconnaissable à
  2 mètres par sa couleur et son libellé, avec les codes couleur de la spec `015`.
- **FR-008**: Une carte déjà affichée dont le statut change MUST se mettre à jour à sa place, sans réordonner l'écran.
- **FR-009**: Les droits restent inchangés : bascule Conforme / Non conforme pour le kiosque, l'Opérateur, le Chef
  d'équipe et l'Administrateur ; levée d'un Doublon / perdu ou d'un Cheat par l'Administrateur seul.
- **FR-010**: Le délai entre la lecture d'une caisse et l'apparition de sa carte MUST rester celui d'aujourd'hui (de
  l'ordre d'une seconde), en toutes circonstances (FR-005).

### Key Entities

- **Lecture (Record)** : ce qu'affiche une carte — instant de lecture, statut, activité ; son rang dans l'ordre de
  passage détermine sa place à l'écran. Aucune donnée nouvelle.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Pendant une rafale de 3 caisses en 2 secondes, un opérateur à qui l'on désigne une des trois caisses
  physiques touche la bonne carte du premier coup dans au moins 95 % des essais.
- **SC-002**: Sur 100 touchers effectués pendant des rafales d'une lecture toutes les 0,5 s, aucun ne bascule une
  autre lecture que celle touchée.
- **SC-003**: Le statut de chaque carte se lit à 2 mètres de l'écran du kiosque de ligne.
- **SC-004**: Les opérateurs de ligne jugent l'écran « clair » pendant les rafales lors d'un essai sur la ligne
  (au moins 4 opérateurs sur 5).

## Assumptions

- L'écran concerné est l'écran « Contrôle qualité » de la ligne (`reader.html`), en mode kiosque comme ouvert par un
  utilisateur connecté ; l'écran de choix de ligne et le choix d'activité ne changent pas.
- Une « rafale » correspond au pire cas actuel : plusieurs caisses par seconde, rafraîchissement de l'écran toutes les
  0,5 s.
- La carte n'affiche ni l'uid du tag, ni le paquet, ni le cueilleur : rien de cela ne figure sur la caisse physique
  (voir Clarifications).
- Le sens de défilement actuel (la plus récente à côté de la zone SCAN, les plus anciennes s'éloignent) est conservé,
  car il suit le sens du convoyeur.
- Aucune nouvelle donnée n'est saisie ni transmise : l'écran utilise les lectures qu'il reçoit déjà.
