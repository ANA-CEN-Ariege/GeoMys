# Lot 9 : Explorer, Maps Manager, cartes MBTiles

*19 octobre 2026. Portage depuis GeoMys-Android `cdd5196`, dont aucun commit suivant ne touche ces écrans. Allure iOS reprise de GeoMys-IOS `5fda84c`. La logique est dans `core`, les écrans dans `ui`.*

Le lot 9 porte les derniers écrans de GeoMys-Android (`INVENTAIRE.md` § 10) :
- l'**Explorer** : les observations de la synthèse GeoNature sur la zone visible, regroupées en cellules d'environ 110 m, filtrées par groupe taxonomique, et la liste d'une cellule ;
- le **Maps Manager** : la zone visible d'un fond téléchargée pour le hors-ligne, l'occupation et le vidage du cache, le ciblage des sites d'un protocole ;
- les **cartes MBTiles** : import, liste et suppression, et leur choix comme fond sur tous les écrans-cartes ;
- l'**attribution des fonds**, que ni GeoMys-Android ni GeoMys-IOS n'affichaient (défaut n° 8).

Les écrans suivent la décision 15 ([`LOT-5.md`](LOT-5.md) § 2) : l'allure de GeoMys-Android sous Android, celle de GeoMys-IOS sous iOS ; les éléments, les textes et les comportements de GeoMys-Android sur les deux.

**État.** Tout le contenu du lot est porté. À la demande de l'utilisateur, tous les fonds se téléchargent, OpenStreetMap compris, et un téléchargement s'annule (§ 5). La mise à jour intégrée par GitHub (`MiseAJour`) attend le lot 10, puisqu'elle dépend du canal de distribution (décision 14). L'écran d'attente des lots à venir disparaît : plus aucune entrée de l'accueil n'y mène. Les tests du socle passent de 987 à 1 016 sur la JVM et de 977 à 1 010 sur le simulateur iOS ; ceux des écrans de 29 à 55 sur la JVM (§ 7).

**Critère de sortie** (recette sur les téléphones) : **à faire**. Les écrans ont été essayés sur l'émulateur (Pixel 10) et sur le simulateur (iPhone 17 Pro), avec des données d'essai (§ 6).

## 1. Ce qui est porté

| GeoMys-Android | GeoMys-IOS (`5fda84c`) | GeoMys |
|---|---|---|
| `ExplorerFragment.kt`, `fragment_explorer.xml`, `bottom_sheet_obs_explorer.xml`, `item_obs_explorer.xml` | `ExplorerView.swift`, `TaxonMarker` (`Map/MapView.swift`) | `ui/…/explorer/ExplorerScreen.kt` et `ExplorerViewModel.kt` ; `core/…/explorer/Explorer.kt` |
| `CacheManagerFragment.kt`, `fragment_cache_manager.xml` | `CacheManagerView.swift`, `CartesMbtilesView.swift` | `ui/…/cartes/MapsManagerScreen.kt` et `MapsManagerViewModel.kt` ; `core/…/carte/ZoneHorsLigne.kt`, `CiblageProtocole.kt`, `core/…/geo/TuileMath.kt` |
| téléchargement (`CacheManager` d'osmdroid), `store/MapTileCache.kt` | `TelechargeurTuiles`, `MapTileCache.swift` | `ui/…/carte/ZonesHorsLigne.kt` : les paquets hors ligne et le cache de MapLibre |
| `store/MbtilesStore.kt` | `MbtilesStore.swift` | `core/…/carte/CartesMbtiles.kt`, `LecteurMbtilesSqlite.kt` (SQLite du système, par androidx.sqlite) |
| `MapUtils.kt` : `appliquerFond` (une carte MBTiles), `choisirFondCarte` (les cartes importées dans le menu) | `menuFondCarte` | `ui/…/carte/FondsCartes.kt` : `rememberStyleFond`, `DialogueChoixFond`, `AttributionFond` |
| `ActivityResultContracts.OpenDocument` | `fileImporter` | `rememberSelecteurCarte` (`ui/…/composants/Fichiers.kt`) |
| `CompassView` passive de l'Explorer | `BoussoleBouton(actif: false)` | `rememberCapAppareil` (`ui/…/carte/Boussole.kt`) |
| `android.app.AlertDialog`, `DialogueProgression` (Maps Manager) | — | `DialogueSystemeAndroid` (`ui/…/composants`, § 2) |
| `nav_graph.xml` : l'Explorer et le Maps Manager | — | `ui/…/navigation/NavigationGeoMys.kt` (§ 3) |

La requête de la synthèse (`GeoNatureBrowse.recupererObsExplorer`) et la profondeur d'historique du serveur viennent du lot 2.

## 2. Deux allures

| Élément | Android | iOS |
|---|---|---|
| Barre des groupes (Explorer) | flottante à 96 dp du haut ; dix `MaterialButton` de 88 × 48 dp au moins (quatre et demi visibles), icône de 24 dp | sous le bandeau ; boutons de 36 pt espacés de 8, icône de 22 pt |
| Marqueurs | disque de 42 dp moins 2 px ; effectif de 21, 17 ou 13 dp (moins de 10, de 100, au-delà) | disque plein de 42 pt ; effectif de 17, 13 ou 11 pt (selon le nombre de chiffres) |
| Compteur et messages | compteur à 12 dp du bas, chargement et messages à 32 dp | une seule pastille, au-dessus de la rangée des boutons |
| Liste d'une cellule | `BottomSheetDialog` de Material 3 (coins de 28 dp, `surfaceContainerLow`) | feuille à mi-hauteur (`.medium`), sa poignée, liste simple à filets |
| Panneau du Maps Manager | `bg_accueil` ; « Charger les tuiles » en `Button` de Material 3, « Cartes hors-ligne (MBTiles)… » en bouton texte blanc | dégradé ; bouton bleu aux coins de 10, estompé à 35 % s'il est inactif ; lien de 14 pt demi-gras |
| Corbeille du cache | disque blanc de 48 dp, `ic_delete` #C62828 | disque blanc de 44 pt, symbole SF `trash` rouge foncé |
| Dialogues du Maps Manager | `AlertDialog` du **système** : Android le dessine lui-même (boutons orange en capitales, coins du système) ; progression avec le `LinearProgressIndicator` de Material 3, et « ANNULER » pendant le téléchargement | alertes du système ; feuille d'actions pour les protocoles ; `DialogueMaterial` pour les cartes MBTiles et le téléchargement (barre verte, `colorSecondary`, « Annuler » en blanc 70 %) ; voile sombre pour l'import |
| Sites d'un protocole ciblé | orange, traits de 4 et 6 px, `ic_location_pin` teinté ; leur nom en bulle au toucher | orange, traits de 4 et 6 pt, goutte orange ; leur nom en bulle au toucher |
| Retour | bouton ou geste Retour | balayage depuis le bord désactivé, comme dans GeoMys-IOS : la maison du bandeau ramène à l'accueil |

**Le dialogue du système.** Le Maps Manager est le seul écran de GeoMys-Android à employer `android.app.AlertDialog`, et non celui d'AppCompat que les autres écrans reproduisent en Compose. `DialogueSystemeAndroid` montre donc un vrai `AlertDialog` du système, construit comme dans `CacheManagerFragment` (liste à corbeilles, `DialogueProgression`). Pour qu'il ait les couleurs de GeoMys-Android, le thème de l'activité reçoit celles que le thème Material 3 y pose (`textColorPrimary`, `textColorSecondary`, `textColorAlertDialogListItem`, voile à 32 %). Les `DatePickerDialog` et `TimePickerDialog` des détails d'un relevé, qui les lisent aussi, s'en rapprochent de l'original.

**Composants nouveaux ou étendus** : `DialogueSystemeAndroid` ; `rememberSelecteurCarte` (le fichier choisi, lu en flux, avec son nom) ; `CarteGeoMys` gagne `bornesZoom` ; `rememberCapAppareil` ; `collectionGeometries` (sortie de la carte des Suivis, pour servir aussi au Maps Manager).

## 3. Navigation

- **Routes typées.** `RouteExplorer(essai)` et `RouteMapsManager(essai)`, ouvertes par le menu de l'accueil. `RouteAVenir` et l'écran d'attente sont retirés.
- **Fond de carte.** Les cinq écrans-cartes des lots 6 à 8 (carte multi-taxons, saisie mono-taxon, détail d'une saisie, carte OccHab, carte des Suivis) proposent maintenant les cartes importées dans leur menu « Fond de carte », comme l'Explorer et le Maps Manager. Une carte importée disparue cède la place à OpenStreetMap.

## 4. La logique sort des écrans

- `Explorer` : la garde de largeur (100 km), le regroupement par cellule de 0,001°, le filtre, le compteur et sa durée, le titre et le détail d'une observation, les textes ;
- `ZoneHorsLigne` : l'estimation de la zone visible (surface, niveaux, tuiles, poids), ses plafonds, l'occupation du cache et les textes du Maps Manager ; `TuileMath` : tuiles et surface d'une emprise ;
- `CartesMbtiles` : l'import validé avant de remplacer une carte de même nom, la liste, le nom affiché, les métadonnées lues une fois ;
- `CiblageProtocole` : les sites d'un protocole, leurs géométries et leur emprise.

Les ViewModels gardent l'état des écrans : requêtes de l'Explorer (délai de 800 ms après le dernier mouvement, la précédente abandonnée), dialogues et téléchargement du Maps Manager.

**Les niveaux de zoom.** MapLibre zoome en tuiles de 512 px : son zoom vaut le niveau de tuile de 256 px d'osmdroid moins un. Le panneau du Maps Manager compte en niveaux de tuiles, comme GeoMys-Android : au zoom de carte 14, il annonce « zooms 15–17 », et le paquet téléchargé couvre bien les niveaux 15 à 17. Le départ, le recadrage sur la position et les bornes de la carte du Maps Manager sont pris un cran plus bas (zooms de carte 11, 14, et 1 à 16), pour que le panneau affiche les mêmes niveaux qu'Android aux mêmes moments.

## 5. Écarts assumés

**Demandes de l'utilisateur (19 octobre) :**
- **tous les fonds se téléchargent par zones, OpenStreetMap compris**, comme sous GeoMys-Android : la décision 13 de l'inventaire (exclure OSM, que sa politique d'usage interdit de télécharger en masse) est écartée. Seule une carte importée n'a rien à télécharger ;
- **un téléchargement s'annule** : « Annuler » dans son dialogue l'arrête (GeoMys-Android ne le permettait pas). Retour et le voile restent sans effet, pour ne pas le perdre par mégarde. Le paquet de MapLibre est mis en pause : les tuiles déjà reçues restent en cache, et « Téléchargement annulé : les tuiles reçues restent en cache. » le dit.

**Défauts d'Android corrigés** (inventaire, § 8.2 ; décision 5) :
- **l'attribution des fonds s'affiche** (n° 8) : une ligne discrète au bas de chaque carte, entre les boutons, au-dessus des panneaux (« © OpenStreetMap contributors », « © OpenTopoMap (CC-BY-SA) · © OpenStreetMap contributors », « © IGN », la mention d'Esri). Rien pour une carte importée ;
- **la profondeur d'historique** (n° 10) : le compteur de l'Explorer et le titre d'une liste disent celle du serveur (`area_observation_duration`), « 12 mois » pour les 365 jours par défaut, et non « 12 mois » en dur.

**Le téléchargement passe par MapLibre** (paquets hors ligne, au lieu du `CacheManager` d'osmdroid) :
- la progression dit « 120 / 380 » (ressources reçues sur attendues) : MapLibre ne détaille pas les niveaux (« Zoom 15 · 120 / 380 » sous Android) ;
- une zone téléchargée n'expire pas ; seul « Vider le cache » la supprime, avec le cache des tuiles vues en ligne. Le cache d'osmdroid se purgeait au-delà de 800 Mo ;
- l'occupation compte les zones téléchargées, sur le même budget affiché d'1 Go ;
- au-delà du nombre de tuiles que MapLibre accepte, « Téléchargement incomplet » le dit (cas nouveau).

**Choix du portage :**
- **Explorer.** Pendant un chargement, la pastille « Chargement des observations… » remplace un message devenu périmé ; sous Android, le message restait affiché par-dessus elle. Le compteur s'efface tant qu'un message d'erreur est affiché ; sous Android, ils se chevauchaient.
- **Cartes MBTiles.** Une table `tiles` qui est une vue (schéma de mbutil et de MOBAC) est acceptée ; Android exigeait une table.
- **Sites d'un protocole.** Leur nom s'affiche dans la bulle des relevés de l'appli (sombre sous Android), et non dans la bulle blanche par défaut d'osmdroid.

**Comportements d'Android sous iOS :**
- le téléchargement se suit dans un dialogue que seul « Annuler » ferme, puis son issue s'affiche en alerte ; GeoMys-IOS les montrait dans le panneau ;
- une carte importée ne se choisit pas en touchant sa ligne : on la choisit dans « Fond de carte », comme sous Android ;
- les textes d'Android, dont le message du vidage et ceux des cartes MBTiles.

## 6. Données et essais

- `ecran=explorer-essai` : l'Explorer près de Foix, sur des observations **fictives** générées autour du centre de la zone demandée (dix cellules, une par groupe, de 1 à 150 observations), sans serveur ;
- `ecran=maps-manager`, avec `action=cartes-essai` : la carte MBTiles de test du prototype (tuiles colorées autour de Foix, zooms 10 à 16) importée comme par le sélecteur de fichiers ;
- `ecran=maps-cartes` : la liste des cartes MBTiles ouverte ; `ecran=maps-telechargement` : un téléchargement **simulé**, sans réseau, arrêté à 40 %, que « Annuler » interrompt.

Émulateur et simulateur seulement, jamais sur les téléphones.

## 7. Tests

**Socle : 29 cas de plus** sur la JVM, **33** sur le simulateur iOS. **Écrans : 26 cas de plus**, sur la JVM.

| Origine | Cas | Fichiers |
|---|---|---|
| Portés de GeoMys-Android | 5 | `CartesMbtilesSqliteTest` (3, iosTest : les cas de `MbtilesStoreTest`, sur le vrai SQLite du simulateur) ; `CartesMbtilesTest` (2, qui réécrivent sur le vrai système de fichiers les trois cas MBTiles de `DefautsPariteLot2Test`) |
| Écrits pour le portage, socle | 28 | `TuileMathTest` (6), `ZoneHorsLigneTest` (8, dont tous les fonds téléchargeables), `CartesMbtilesTest` (4), `CiblageProtocoleTest` (3), `ExplorerTest` (6, dont la durée du serveur), `CartesMbtilesSqliteTest` (1, iosTest : la table `tiles` en vue) |
| Écrits pour le portage, écrans | 26 | `ExplorerViewModelTest` (10) et `MapsManagerViewModelTest` (16, dont l'annulation), sur les vrais services, avec une source d'observations, des paquets MapLibre et un lecteur MBTiles factices |

GeoMys-Android n'a aucun test de ces deux écrans. Les tests des écrans ont été éprouvés par onze mutations du code, toutes détectées, dont une réponse de la synthèse arrivée sans attente et trois sur l'annulation.

**Essais d'affichage**, jamais sur les téléphones :
- émulateur Pixel 10 : Explorer (marqueurs, filtre, liste d'une cellule) ; Maps Manager (zone trop large, liste des cartes MBTiles en dialogue du système, téléchargement simulé puis annulé, ciblage du protocole des mares d'essai, bulle d'un site touché) ; l'attribution sur les sept écrans-cartes ;
- simulateur iPhone 17 Pro : les mêmes écrans, la liste des cartes MBTiles et le téléchargement (avec « Annuler ») dans leur `DialogueMaterial` ; l'attribution sur les sept écrans-cartes.

**Corrigé en cours de lot.** Sur l'émulateur, l'essai de l'Explorer plantait : la réponse d'essai, rendue sans attente, terminait la requête avant que `launch` ne rende la main, sur le répartiteur principal immédiat de l'appli. La requête la plus récente se reconnaît maintenant à son numéro (`ExplorerViewModelTest`).

## 8. Critère de sortie : la recette sur les téléphones

À faire sur le Galaxy A12 et l'iPhone 16, avec la configuration et les données chargées aux lots 2 et 5. L'utilisateur saisit lui-même ses identifiants ; aucune donnée d'essai n'est chargée sur les téléphones.

1. **Explorer** : observations de la zone, compteur et durée du serveur, filtre par groupe, liste d'une cellule, « Zoomez… » au-delà de 100 km, recentrage, boussole, fond.
2. **Maps Manager** : estimation (surface, niveaux, tuiles), téléchargement d'une petite zone (OSM compris), puis la carte de cette zone **en mode avion** sur un écran de saisie ; un téléchargement annulé en cours de route ; « Vider le cache ».
3. **Cartes MBTiles** : import d'un fichier `.mbtiles` depuis le téléphone, choix comme fond sur un écran de saisie, hors ligne, puis suppression (le fond repasse sur OSM).
4. **Cibler un protocole** : cadrage sur ses sites, nom d'un site touché, téléchargement de la zone.
5. **Partout** : l'attribution au bas des cartes, sans gêner les boutons ; sous Android, l'allure des dialogues du Maps Manager face à GeoMys-Android.

## 9. Reste à faire

- **La recette** (§ 8), avec celles des lots 6 à 8.
- **Lot 10** : la distribution. La mise à jour intégrée hors Google Play (`MiseAJour` de la variante GitHub de GeoMys-Android) n'est pas reprise (décision du 21 octobre, § 18).

## 10. Outils

- **Paramètres de lancement** (essais d'affichage) : `ecran=explorer`, `explorer-essai`, `maps-manager`, `maps-cartes`, `maps-telechargement` ; `action=cartes-essai` (§ 6).

## 11. Décisions du 20 octobre

Prises par l'utilisateur après le commit du lot, sur les divergences du § 8.3 de l'inventaire :
- **Liste des protocoles : le cache d'abord**, comme GeoMys-IOS. L'écran des Suivis et « Cibler un protocole » du Maps Manager lisent la liste que la dernière synchro a mise en cache, sans requête. GeoMys-Android l'interrogeait à chaque ouverture ; « Charger les données » la rafraîchit (`MonitoringModules.chargerModulesDepuisCache`, un cas de plus dans `ChargerModulesTest`). Le repli sur le serveur avant toute synchro a disparu avec la décision suivante.
- **Jeu de données et `id_digitiser` des formulaires des Suivis : GeoMys-Android fait référence**, ce que GeoMys faisait déjà : un jeu de données seul est choisi d'office, sinon l'utilisateur choisit ; `id_digitiser`, le compte connecté, est posé à l'envoi.
- **Boussole : le nord magnétique**, comme GeoMys-Android. Sous Android, le cap de maplibre-compose l'était déjà (capteur de rotation, sans déclinaison). Sous iOS, il passait au nord géographique dès que la position était connue (`CLHeading.trueHeading`), contrairement à ce qu'annonçait le lot 6 : la boussole et la carte qui suit le cap lisent maintenant `CLHeading.magneticHeading` (`rememberFournisseurCap`). L'écart, la déclinaison, est d'environ 1 à 2° en Ariège ; il reste à constater sur l'iPhone 16, puisque le simulateur n'a pas de compas.

- **Rien n'est téléchargé hors synchro** (« le cache d'abord. De façon générale, rien ne doit être téléchargé du serveur geonature et tout doit être pris dans le cache. Si des modifs ont été faites sur le serveur, ce sera pris en compte à la prochaine synchro. Si des modifs sont faites dans l'appli, elles doivent être répercutées dans le cache. ») — prise sur la lenteur d'ouverture d'un protocole, qui redemandait au serveur tous ses sites, son schéma et les listes de libellés. Les écrans lisent le cache que remplit la synchro, et rien d'autre ; cache vide, un message invite à « Recharger les données ».
  - **Suivis** : chaque chargement a sa lecture du cache (`lireEnfants`, `lireObjet`, `lireSchemaProtocole`, `lireOptionsDatalist`, `lireResolveurLabels`, `chargerModulesDepuisCache`), et le téléchargement (`charger…`) reste à la synchro. Le résolveur des libellés lit les listes que la synchro met déjà en cache (observateurs, options des nomenclatures et des jeux de données des formulaires, jeux OccTax et OccHab) au lieu de demander les nomenclatures et tous les jeux de l'instance. La synchro met en plus en cache les jeux de données de chaque protocole (`keyDatasetsModule` : liste taxonomique d'une nouvelle saisie, jeu d'une visite envoyée) et les listes d'observateurs propres à un champ. Les pictos ne sont plus téléchargés à l'affichage, d'où la fin de leur cache négatif.
  - **Historique** : la synchro ne charge que les objets structurels (sites, groupes), pas les visites passées (accord de l'utilisateur). La fiche d'une visite absente du cache est reconstituée depuis sa ligne chez son site (`lireObjetDepuisParent`, `MonitoringObjet.enfantsConnus`). Seule exception à la règle, à la demande de l'utilisateur (« quand on va dans une visite et s'il y a du réseau, télécharger les infos ») : la fiche d'une saisie (visite, observation : `MonitoringSync.estSaisie`) s'affiche depuis le cache, puis se met à jour depuis le serveur s'il répond, et reste en cache ; hors réseau, une note invite à la rouvrir avec du réseau (`FicheObjetViewModel`, `FicheVisiteEnLigneTest`). Les fiches de visites mises en cache par la navigation des versions précédentes sont ainsi rafraîchies à leur ouverture.
  - **Report des envois** : une visite ou une observation envoyée est écrite dans le cache, sa fiche et sa ligne sous son parent (`MonitoringObjets.reporterObjetCree`, appelé par `OutboxEnvoi`) ; une station OccHab l'était déjà (`StationsServeurCache.upsert`).
  - **OccHab** : la carte lit les stations du serveur dans le cache de la synchro (le message en donne la date). Les altitudes du MNT (`/api/geo/info`) ne sont plus demandées au dessin mais à l'envoi, pour la station qui n'en a aucune (`EnvoiOccHab.avecAltitudes`) ; un changement de géométrie efface les précédentes.
  - **Habitats** : la recherche ne lit que le cache HABREF de la synchro (`HabitatService`), sans repli sur le serveur.
  - **Restent en ligne** : la synchro, les envois et leurs contrôles anti-doublon, l'Explorer (la synthèse autour de soi, par nature), et dans Paramètres le test de connexion et la version de TaxHub.
  - **Lenteur** : la liste d'un protocole se prépare hors du fil de l'interface, et le schéma n'est plus analysé à chaque ligne pour le libellé « Nouvelle visite » (2 s pour 300 sites sous iOS, mesuré le 20 octobre).
- **Topologie partagée de la carte OccHab** (« pour un polygone d'une station avec un sommet qui est aimanté sur le sommet d'une autre station, si je déplace ce sommet, le sommet de l'autre station doit suivre. Du coup, l'autre station doit aussi être mise à jour sur le serveur. De même, si une arête est commune à 2 stations et que j'ajoute un sommet sur cette arête, le même sommet doit être ajouté aux 2 stations ») : celle de GeoMys-Android du 30 août (v1.3.14), retirée le 18 octobre (cdd5196), revient. Au relâcher, les sommets des voisines confondus avec le sommet déplacé le suivent ; un sommet inséré sur une arête commune s'ajoute aux deux contours (`TopologiePolygone`, `CarteOccHab.voisineDeplacee`, `CarteOccHabViewModel.propagerAuxVoisines`). Elle s'étend aux stations de toutes les saisies et du serveur, et non plus de la seule saisie : une voisine du serveur sans copie locale est importée dans la saisie courante ; une voisine déjà envoyée repasse « à envoyer », en mise à jour ; celles d'autres saisies partent avec l'envoi de la saisie courante (`SessionOccHab.voisinesAEnvoyer`, `EnvoiOccHab` limité à ces stations). Contours extérieurs seulement, comme sous Android ; une voisine en plusieurs parties n'est pas touchée, avec un message. « Annuler » ne défait toujours que la station éditée (décision du 17 octobre).

Tests : 1 025 sur la JVM (dont `LectureCacheSuivisTest`), 55 tests d'écran sur la JVM et 4 sur le simulateur.

## 12. Corrections après l'audit du 20 octobre

Audit complet de l'appli le 20 octobre (`AUDIT-2026-10-20.md`, fichier local que git ignore). Corrigés le même jour, à la demande de l'utilisateur :
- **« Centrer » coupait le suivi GPS sous Android** (C1, hérité de GeoMys-Android).
  - La mesure ponctuelle prenait l'écouteur du suivi continu, et Android remplaçait l'un par l'autre. La trace et la position se figeaient ; en mono-taxon, les observations suivantes partaient à la dernière position reçue.
  - La mesure ponctuelle a maintenant son propre écouteur (`SourcePositionsAndroid`). Défaut et correction constatés sur l'émulateur, avec `dumpsys location`.
  - Sous iOS, `requestLocation()` ne fait rien quand le suivi tourne (documentation d'Apple) : rien à corriger.
- **Mise à jour d'une station OccHab fusionnée avec le serveur** (C2).
  - Le défaut : une station importée, rééditée ou voisine déplacée par la topologie partagée repartait avec la version de la dernière synchro. Le serveur supprimait alors un habitat ajouté sur le web entre-temps.
  - La station garde sa version d'origine (`OccHabStation.origineJson`), figée à l'import, à la remise en édition et au déplacement d'une voisine.
  - À l'envoi, `OccHabUpload` relit la station sur le serveur (`GET /stations/<id>/`). `FusionStation` garde ce que l'appli a changé ; le reste vient du serveur. Une voisine ne renvoie ainsi que sa géométrie.
  - Une station supprimée sur le web n'est pas recréée.
  - Après un envoi, les habitats prennent les ids que le serveur leur a donnés (`avecIdsHabitats`), et la version partie devient la copie locale et l'état du cache.
- **Sauvegardes iOS** (M1).
  - Le défaut : l'exclusion des caches HABREF et des stations du serveur visait la racine des données. Elle retirait aussi des sauvegardes de l'iPhone les saisies non envoyées et leurs médias.
  - Ces caches vont désormais dans `filesDir/caches`, seul dossier exclu. Au lancement, la racine est rendue aux sauvegardes, et les fichiers des installations existantes sont rangés dans `caches`.
  - Sous iOS, les cartes MBTiles importées sont exclues, comme sous Android et dans GeoMys-IOS.
  - Sous Android, `caches` rejoint les exclusions des règles de sauvegarde. La base de MapLibre est dans le dossier cache, qu'Android ne sauvegarde pas.
- **Envois iOS gardés de la mise en veille** (M6). Les trois envois (OccTax, Suivis, OccHab) passent par `ExecutionLongue.pendant`, une tâche d'arrière-plan sous iOS, comme dans GeoMys-IOS. Rien ne change sous Android, comme dans GeoMys-Android.
- **Gardes de sortie des formulaires** (M9, M11).
  - Écrans concernés : caractérisation, dénombrement, habitat OccHab, Détails intercalés.
  - Modifiés, ces écrans demandent « Quitter sans enregistrer ? » au retour système, au balayage depuis le bord et à la maison (`rememberGardeSortie`). Intacts, ils se quittent aussitôt.
  - Le fil d'Ariane et la maison du formulaire d'une visite passent par sa garde (`allerVers`). « Enregistrer et quitter » mène au niveau choisi.
  - Les médias retirés d'un dénombrement ne s'effacent qu'à sa validation. Ceux importés s'effacent si l'on quitte sans enregistrer.
  - Les Détails du relevé s'enregistrent dès leur validation.
  - « Vider le cache » demande confirmation.
  - Sous iOS, ces écrans acceptent de nouveau le balayage, désormais gardé ; GeoMys-IOS l'avalait.
- **Android 7** (M18).
  - Désucrage des bibliothèques Java (`desugar_jdk_libs` 2.1.5), dont kotlinx-datetime a besoin pour `java.time`.
  - Garde de version de la vibration.
  - Vérifié dans le code Dalvik de l'APK et par Lint ; faute d'appareil Android 7, pas d'essai réel.

## 13. Vérification des champs proposés (20 octobre)

Demande de l'utilisateur : « verifie que tous les champs proposés dans les saisies et dans monitoring soient exactement ceux fournis ar le serveur et/ou lié au protocle selectionné ». Référence : le formulaire web de GeoNature 2.17.5 (version du serveur de l'ANA), gn_module_monitoring 1.3.2 et pypnnomenclature 1.6.6. Presque tous les écarts venaient de GeoMys-Android.

- **Suivis.**
  - Champs : ceux du schéma qui ont un `type_widget`, specific puis generic, `medias` et `types_site` à la fin, puis l'ordre de `display_properties` (`ordreDesChamps`). Plus de liste de champs exclus par leur nom (`observers_txt`, `nb_observations` redéfinis visibles par un protocole sont proposés) ; un widget inconnu est écarté et signalé, plus saisi en texte.
  - Listes : restriction `cd_nomenclatures`, `params` de la requête, `filters` sur toute clé dans leur ordre, `orderBy`, libellé `label_fr` des nomenclatures, `code_list` des observateurs. Une liste vide reçue du serveur fait foi : plus de jeux de données sans le filtre `create`, ni de jeux OccTax du module.
  - Valeurs initiales du web : la `value` du schéma (cd_nom d'un champ espèce compris), l'option unique d'une liste ou d'un jeu de données requis (le champ reste affiché), le `default` d'une datalist seulement s'il porte la clé de valeur, la date du jour dans les seules dates de visite, l'utilisateur connecté dans le seul champ `observers`. Plus de date ni d'heure du moment dans les autres champs.
  - Les propriétés `hidden: true` partent avec leur `value` (`FormulairePrepare.valeursFixes`) : le cd_nom fixe d'un protocole mono-espèce, une nomenclature fixe résolue par le cache, le jeu de données unique requis.
  - Règles : une règle `change` qui pose un taxon le pose (POPAmphibien « Amphibiens ») ; `change` accepté en une chaîne ; une case à cocher vaut `false` une fois touchée ; `meta.dataset` (jeu de données masqué quand il n'y en a qu'un) ; comparaisons d'ordre à la JavaScript (un champ vide vaut 0).
  - Envoi : plus de jeu de données inventé (premier jeu du module, puis celui d'OccTax), qui partait aussi dans les données spécifiques d'une observation. La synchro ne met donc plus en cache les jeux de données de chaque protocole (`keyDatasetsModule`, § 11), qui ne servaient qu'à ces replis et à la liste taxonomique d'un jeu.
- **OccTax.**
  - Listes : plus de « Non renseigné » ajouté qui masquait la vraie valeur du serveur ; toutes ses valeurs, sans dédoublonnage ; une entrée vide distincte (« — Non renseigné — ») ; aucune liste de repli inventée. Les listes requises du web (technique d'observation, état biologique, objet du dénombrement, stade, sexe) bloquent la validation vides. Une valeur hors de la liste du taxon reste tant qu'on n'y touche pas.
  - Filtre taxonomique du serveur : règne, groupe 2 et groupe 3 réels du taxon, sur une même ligne ; une valeur sans ligne est exclue ; `ENABLE_NOMENCLATURE_TAXONOMIC_FILTERS` lu. Le groupe 3 des taxons est désormais en cache.
  - Champs additionnels : ceux du jeu de données du relevé (« Détails » les recalcule au changement de jeu), sans filtre par `id_list` ; dans l'ordre du serveur ; une nomenclature enregistre son `label_default` ; défaut = `default_value` seul ; `cd_nomenclatures`, `min` et `max`, `hidden` lus ; un bloc `html` n'est plus un champ ; des cases multiples requises en veulent une cochée. Une liste vide du serveur remplace le cache.
  - Preuves d'existence affichées et exigées seulement pour « Oui », adresse exigée (`digital_proof_validator`) ; médias selon `ENABLE_MEDIAS` ; effectif 0 permis ; heures envoyées seulement si le formulaire les montre ; technique d'observation vide = défaut du serveur (et non « Vu ») ; `form_fields` absent = défauts du schéma (10 champs masqués), et gardé si la synchro échoue ; profondeur max avec la profondeur min ; comportement seul pas ouvert si `behaviour` est masqué ; défauts de nomenclature gardés si leur appel échoue ; observateur par défaut à l'envoi celui que propose « Détails ».
- **OccHab.**
  - Champs ajoutés : profondeurs, exposition, type de sol (défaut du serveur). Les profondeurs s'ouvrent comme sur le web, par un « ＋ » au bout de la dernière altitude, offert si le serveur en montre une (`depth_min`, `depth_max`) ; le bloc est replié à chaque ouverture et garde ses valeurs, et le « ＋ » le referme.
  - Observateurs : texte libre si `OBSERVER_AS_TXT`, sinon la liste `OBSERVER_LIST_ID` (celle d'OccTax jusqu'à la synchro suivante).
  - « — Non renseigné — » vide la valeur d'un habitat ; une mise à jour envoie les valeurs vidées en null, comme le web (une création les omet, pour les défauts du serveur) ; une valeur absente de la liste en cache est gardée.
  - Défauts d'un nouvel habitat : type de détermination et technique de collecte seulement ; recouvrement masqué par défaut ; date de fin avant le début refusée ; jeu de données mémorisé repris seulement s'il est encore proposé.
- **Recharger les données** : `VERSION_DONNEES_REQUISE` passe à 2, pour que la synchro lise tout cela.
- **Gardé, contre le web** (décisions de la vérification) : un champ masqué par une condition n'est pas envoyé (audit du 14 septembre) ; `visit_date_max` copiée de `visit_date_min` ; les formats d'envoi ; observateurs OccHab en choix multiple ; listes de taxons des Paramètres ; libellés et ordre des blocs de GeoMys-Android ; défaut sans organisme ; un champ requis masqué ne bloque pas.
- **Non repris** : les widgets additionnels date, choix multiple, taxon et observateurs restent saisis en texte ; altitudes OccTax du MNT (réseau) ; clés `observers_txt`, `DATE_FORM_WITH_TODAY`, `EXPANDED_TAXON_ADVANCED_DETAILS`, `CD_TYPO_HABITAT`, `id_taxon_list` d'OccTax.

Tests : 1 062 sur la JVM et 1 058 sur le simulateur pour le module commun, 73 et 5 pour l'interface ; 17 mutations des nouvelles règles, plus 3 pour le « ＋ » des profondeurs, toutes détectées. Essayé sur l'émulateur (détails d'une station OccHab, caractérisation sans nomenclature en cache, nouvelle visite des Suivis) ; installé sur l'A12 et l'iPhone 16.

## 14. Alignement des formulaires sur le web (20 octobre)

Demandes de l'utilisateur : « Il faut respecter entierement ce que fournit le serveur », puis « supprime tous ces écarts pour s'aligner sur le web ». Les formulaires d'OccTax, d'OccHab et des Suivis suivent désormais le web (GeoNature 2.17.5, gn_module_monitoring 1.3.2) en tout : champs, libellés, ordre, valeurs, contrôles et envoi. L'allure reste celle de GeoMys-Android sous Android et de GeoMys-IOS sous iOS. Cette section remplace les lignes « Gardé, contre le web » et « Non repris » du § 13.

- **OccTax, relevé.**
  - Ordre et libellés du web : précision, nom du lieu, observateurs, « Jeux de données », « Date début » et son « ＋ » (date fin, « Heure début », « Heure fin » au format « hh:mm », facultatives), altitudes, profondeurs, regroupement, nature de l'objet, technique de collecte, habitat (« Tapez les premières lettres... », « Aucun élement trouvé », recherche à 400 ms, filtrée par `CD_TYPO_HABITAT`), commentaire, puis les champs additionnels sans titre. Plus de ligne « Géométrie ».
  - Contrôles du web : jeu de données et observateurs requis, dates et heures inversées, heure de début sans heure de fin, altitudes et profondeurs inversées (0 ne compte pas), nombres signés, dates du 1ᵉʳ janvier 1735 à aujourd'hui ; `date_min` masquée reste exigée.
  - Défauts du web : l'utilisateur connecté comme observateur (ou son nom complet, « NOM Prénom », en texte libre si `observers_txt`) et comme déterminateur ; défauts de nomenclature de son organisme (`defaultNomenclatures?organism=`, organisme et nom complet lus à la connexion).
  - Altitudes : celles du MNT du serveur (`/geo/altitude`) quand aucune n'est saisie, demandées à l'envoi (rien n'est téléchargé pendant la saisie) ; un relevé déplacé perd les siennes, que le web recalcule.
  - Liste de taxons d'un relevé : celle de son jeu de données, sinon `OCCTAX.id_taxon_list` (synchronisée), sinon toutes ; elle suit un changement de jeu dans « Détails ».
  - Erreur 409 d'un cadre d'acquisition fermé traduite (« Cadre d'acquisition fermé, action impossible »).
- **OccTax, espèce et dénombrement.**
  - Libellés du fr.json d'OccTax, orthographe comprise : « Technique de collecte du relevé (Campanule) », « Statut source », « Floutage », « Etat biologique », « Naturalite », « Preuve numérique », « Stade de vie » aussi pour une plante, « Dénombrement #N ». Section « Avancé » (ouverte d'emblée si `EXPANDED_TAXON_ADVANCED_DETAILS`), commentaire sans libellé.
  - Listes de nomenclatures : `label_fr`, triées par `label_default`, sans entrée vide (le libellé en invite, une croix vide le choix) ; statut d'observation, statut source et floutage non filtrés par taxon.
  - Messages du web : « Veuillez indiquer la technique d'observation », « … l'état biologique », « … l'objet du dénombrement », « … le stade de vie », « … le sexe », preuves (« Si 'preuve d'existence = Oui', … »), et « Le dénombrement maximum ne peut pas être inférieur au dénombrement minimum » (plus de correction silencieuse des effectifs, requis).
  - Ordre du dénombrement : objet, type, effectifs, stade, sexe, champs additionnels, médias.
  - Taxon déjà dans le relevé : la confirmation du web (« Le taxon saisi est déjà dans la liste des taxons enregistrés… Voulez-vous continuer ? »).
  - « TAXREF - Nom valide » sous le taxon choisi si `display_nom_valide` (`nom_valide` mis en cache à la synchro).
- **Champs additionnels d'OccTax** (`ChampsAdditionnels`, `ChampsAdditionnelsVue`) : les widgets du formulaire dynamique du web (texte, zone de texte, nombre, date, heure, select avec « - », radio et bool_radio décochables, cases, bool_checkbox, multiselect, nomenclature, datalist, taxon, observateurs, observers-text, bloc html mis en forme) ; un widget que le web ne rend pas n'est pas montré, sa valeur par défaut part. Valeurs avec leur type JSON (`valeursBrutes`), `help` sous le champ, `definition` derrière « ⓘ », plus de « * » ni de description. Contrôles du web, champs masqués compris : requis, `pattern` et `pattern_message`, `max_length`, bornes. Champs globaux puis ceux du jeu de données. À l'envoi, chaque champ du formulaire part, avec sa valeur par défaut s'il n'a jamais été ouvert, `null` s'il est vide.
- **Paramètres** : plus de choix de la liste de taxons ni de l'observateur par défaut, devenus sans objet ; seul le jeu de données par défaut reste, parmi ceux que propose le web.
- **OccHab** : libellés et ordre du web, jeux de données (OCCHAB, créables), observateur unique effaçable, dates recopiées et bornées, nature requise, `label_fr`, entrée vide seulement pour l'intérêt communautaire et l'abondance, « N°. nom cité » des habitats, stations du serveur non modifiables (droits, cadre fermé) refusées avec le texte du web.
- **Suivis** : champs masqués envoyés et contrôlés ; une propriété masquée requise sans valeur (`id_dataset` de pyrales et suivi_nardaie avec plusieurs jeux) bloque l'enregistrement, comme sur le web ; options avec leur type JSON ; dates `aaaa-m-j` bornées ; vides du web (« "" » pour un texte ou une heure vidés, « [] » pour une liste vidée, sans retirer d'espaces) ; `pattern`, `max_length` ; « - » d'un select, « -- Aucun -- » d'une datalist à `nullDefault`, croix des nomenclatures, observateurs et jeux de données ; valeur hors liste d'un select gardée grisée ; libellés sans « * », `help` sous le champ, `definition` derrière « ⓘ », `rows` ; observers-text d'une ligne, « Observateurs » ; bloc html mis en forme (gras, liens) ; l'utilisateur connecté posé même hors de la liste ; jeux triés par nom ; recherche d'espèce dès 3 lettres, 20 propositions ; listes taxonomiques propres à un champ synchronisées.
- **Gardé, et pourquoi.**
  - Hors ligne : saisie « à compléter » des visites, médias envoyés après l'objet (titre, auteur et description automatiques), recherche de taxon dans le cache, taxon inconnu bloquant, altitudes demandées à l'envoi plutôt qu'au dessin, date du jour locale (le web la prend en UTC).
  - Décisions de terrain de l'utilisateur : station précédente comme défauts et station sans habitat (OccHab), parcours et flux d'OccTax (relevé puis espèces, mono-taxon, palette des groupes, écran intercalé, relevé d'absence, caractérisation « comportement » des nicheurs).
  - Défauts du web non repris : `Releve.GroupType` et `Taxon.NonDigitalProof` (clés absentes du fr.json, le web affiche la clé brute), case à cocher seule envoyée `[null]`, date d'un champ de dénombrement envoyée en objet.
- **Recharger les données** : `VERSION_DONNEES_REQUISE` passe à 3.

Tests : 1 080 sur la JVM et 1 076 sur le simulateur pour le module commun, 79 et 5 pour l'interface. Essayé sur l'émulateur (détails du relevé, caractérisation, dénombrement, protocoles et nouvelle visite des Suivis) et sur le simulateur (les mêmes écrans, détails d'une station OccHab) ; deux défauts trouvés ainsi et corrigés : l'invite des observateurs du relevé (« Observateur(s) » du web) et, sous iOS, la croix d'une date ou d'une heure remplie (Suivis, champs additionnels), que le sélecteur repoussait hors de la ligne. Installé sur l'A12 et l'iPhone 16.

## 15. Réponses du 20 octobre : sélections, barre rouge, Suivis

Réponses de l'utilisateur aux questions du § 14 : « 1. pas de de données par défaut. 2. non. 3. oui. 4. oui. 4. coorige. » (la seconde « 4. » répond à la question 5), avec trois demandes de plus : le bloc « Sélections par défaut » des Paramètres n'apparaît qu'à la fin du chargement des données ; « Aucune valeurs par défaut pour le LDD et la liste. Observateur par défaut : utilisateur connecté » ; « certaines champs obligatoires ne sont plus marqués avec le barre rouge, corrige ça ». Précisé ensuite : trois sélections, jeu de données et liste vides ; la barre rouge partout, comme le web ; puis « dans paramètres, les champs dans selections par défaut sont obligatoires ».

- **Paramètres, « Sélections par défaut »** (remplace la ligne « Paramètres » du § 14).
  - Le bloc n'apparaît qu'une fois des données chargées, et se cache pendant un chargement (`sectionDonneesVisible`).
  - Trois choix obligatoires, comme sous GeoMys-Android : le jeu de données, parmi ceux que propose le web ; la liste de taxons, celle qu'impose le jeu choisi, sinon toutes ; l'observateur par défaut.
  - Aucune valeur d'office pour le jeu et la liste : vides, ils portent la barre rouge, et la coche refuse de quitter les Paramètres (« Configuration incomplète : … puis choisissez jeu de données / liste / observateur. »). L'observateur est l'utilisateur connecté tant qu'on n'en choisit pas un autre.
  - Une liste imposée par le jeu choisi suffit ; sans aucune liste en cache, il n'y a rien à exiger (`GeoNatureConfig.listeParDefautValide`, `observateurParDefautValide`, `saisieOcctaxValide`).
  - Sous Android, plus de croix d'effacement : on change de choix en touchant le champ. Sous iOS, la croix de la pastille reste, comme dans GeoMys-IOS : elle vide le choix, et la barre revient.
  - À la mise à jour, le jeu, la liste et l'observateur des versions précédentes, qui pouvaient avoir été posés d'office, sont vidés une fois (`viderSelectionsParDefautUneFois`) : ils sont à choisir de nouveau. Les relevés en attente gardent le jeu figé à leur enregistrement.
  - Relevé sans jeu de données (filet de sécurité, le jeu des Paramètres étant obligatoire) : « Détails du relevé » s'ouvre d'office, et le relevé ne se termine pas sans jeu (« Choisissez un jeu de données »). Même règle en mono-taxon.
  - Jeu d'un relevé : celui choisi, sinon celui du relevé précédent de la saisie, sinon celui des Paramètres. Liste de taxons : celle du jeu, sinon celle des Paramètres, sinon `OCCTAX.id_taxon_list`.
  - Envoi : OccHab ne se rabat plus sur le jeu d'OccTax. Un jeu manquant arrête l'envoi, avec un message qui dit où le choisir.
  - L'observateur par défaut sert aussi de déterminateur et d'auteur des médias, comme l'utilisateur connecté sur le web.
- **Barre rouge des champs obligatoires, partout** (`BarreObligatoire.kt`). Comme le `ng-invalid` du web, elle marque dès l'ouverture chaque champ requis vide ou refusé. Sous Android, 3 dp de rouge collés au champ ; sous iOS, 3 pt de rouge foncé à 8 pt du champ.
  - Suivis : champs requis vides, valeurs refusées (motif, longueur, bornes), titre d'une photo.
  - OccTax : jeu de données, observateurs et heures mal formées des détails du relevé ; nomenclatures requises de la caractérisation et du dénombrement ; effectifs vides ; champs additionnels requis vides ou refusés.
  - OccHab : observateurs, jeu de données, dates et nature de la station ; habitat, technique de collecte et sa précision.
  - Écran intercalé : « Les champs marqués d'une barre rouge sont obligatoires. »
- **Fautes du web corrigées** : « État biologique », « Naturalité », « Habitat d'intérêt communautaire », « Aucun élément trouvé », « Privilégiez », « Enchaîner les saisies ». Elles remplacent l'orthographe du web citée au § 14.
- **Inchangés** (réponses 2 et 3) : le `nom_cite` d'OccTax reste le nom choisi. Une station OccHab du serveur saisie à plusieurs ne garde que le premier observateur une fois modifiée, comme sur le web.
- **Suivis, droits de création** (`DroitsSuivis`).
  - La synchro lit le C du CRUVED de chaque protocole et de ses objets de permission (`/api/gn_commons/modules`, `MONITORINGS.PERMISSION_LEVEL`).
  - Sans ce droit, le « + » est grisé ; touché, il affiche le message du web, « Vous n'avez pas les permissions nécessaires ». « Nouveau passage » sur la carte donne le même message, et le formulaire refuse la création.
  - Tant qu'aucune synchro ne les a lus, rien n'est bloqué : le serveur tranche à l'envoi.
- **Suivis, boutons et enchaînement du web.**
  - Interrupteur « Enchaîner les saisies » quand le type le permet (`chained`).
  - Boutons « Valider et saisir des … » (enfant unique, en création), « Annuler » et « Valider ». Ce dernier devient « Valider et enchaîner les saisies » quand l'interrupteur est mis.
  - Après l'enregistrement : le formulaire de l'enfant ; ou un nouveau formulaire du même type, qui reprend les champs `keep` ; sinon la fiche du parent.
  - Le mode chaîné de GeoMys-Android et son bouton « Terminer » disparaissent ; la saisie « à compléter » hors ligne reste.
- **Suivis, médias** : chaque photo a son titre (requis, barre rouge tant qu'il est vide), sa description et son auteur, envoyés tels quels à gn_commons. Les photos des saisies plus anciennes gardent le titre automatique. Seules les photos sont proposées : ni type de média, ni adresse URL.
- **Suivis, listes alimentées par une API** (`datalist` à `api`) : adresse de TaxHub, de GeoNature ou absolue ; requête POST avec `data` ; clés `value` et `label` par défaut ; options mises en cache par la synchro. Une datalist de taxons de TaxHub reste un champ espèce.
- **Défauts trouvés en route, corrigés.**
  - Une synchro qui échouait sur les jeux de données créables les vidait, et plus aucun jeu n'était proposé. `chargerIdsDatasetsCreables` rend désormais null en échec, et la liste précédente est gardée.
  - La caractérisation plantait sur un bloc html des champs additionnels.
- **Essais** : les données d'essai portent des droits (visites du STOM permises, passages des mares refusés), une photo sans titre, `chained`, `keep` et `redirect_to_parent`. `-ecran parametres-selections` ouvre les Paramètres sur leurs sélections.
- **Recharger les données** : `VERSION_DONNEES_REQUISE` passe à 4, pour que la synchro lise les droits et les listes alimentées par une API.

Tests : 1 095 sur la JVM et 1 091 sur le simulateur pour le module commun, 82 et 6 pour l'interface ; après le passage des sélections en obligatoires, 1 097 et 85 sur la JVM (dont `SelectionsObligatoiresTest`, trois mutations détectées), sans essai sur l'émulateur ni le simulateur, à la demande de l'utilisateur. Essayé sur l'émulateur : sélections des Paramètres, détails du relevé, caractérisation, dénombrement, nouvelle visite avec enchaînement, « + » grisé et messages du suivi des mares, champs d'une photo, station et habitat OccHab. Sur le simulateur, les mêmes écrans, sans les gestes ; les champs d'une photo sous iOS sont vérifiés par un test de mise en page, dont la contre-épreuve échoue comme prévu. Installé sur l'A12 et l'iPhone 16.

## 16. Retouches du 21 octobre

Demandes de l'utilisateur, essayées par lui sur les téléphones (pas d'essai sur l'émulateur ni le simulateur) :
- **Listes de choix sans clavier sous 20 valeurs** (`SEUIL_RECHERCHE_LISTE`) : le champ ne se tape plus, le toucher déroule toute la liste. À partir de 20 valeurs, rien ne change : on tape pour filtrer. Cela vaut pour le jeu de données et les observateurs des détails d'un relevé et d'une station OccHab, et pour les trois sélections des Paramètres. Sous iOS, la ligne de choix et le menu du système remplacent alors le champ de recherche.
- **Jeu de données des détails sous iOS** : à partir de 20 valeurs, toute la liste filtrée défile sous le champ. On n'en voyait que les cinq premières.
- **Détails en écran plein**, comme la caractérisation et le dénombrement, et non plus en dialogue (`FormulaireEnEcranPlein`) : le bandeau du flux, la coche de validation en haut à droite et la même garde de sortie (« Détails non enregistrés »). Le retour (bouton d'Android, balayage sous iOS) les annule, la maison les annule puis mène à l'accueil. Cela vaut pour les détails du relevé, ceux de la saisie mono-taxon, les détails communs (`EcranDetailsReleve`) et, demandé ensuite, les détails et les informations obligatoires d'une station OccHab (`EcranDetailsStation`). Le dialogue des informations obligatoires ne se fermait que par « Annuler » ; l'écran se quitte par le retour.
- **Bouton « Détails » d'une station OccHab sous iOS** : la pilule au contour jaune très arrondi du relevé OccTax (`BoutonDetailsIos`), au lieu du cadre aux coins de 8 pt.
- **Paramètres sous iOS** : la liste d'une sélection s'affiche au-dessus de son champ, que le clavier ne cache plus.

Tests : 1 097 sur la JVM pour le module commun, 87 pour l'interface (dont les gardes des détails d'un relevé et d'une station, mutations détectées) ; le test iOS du jeu de données à filtrer est adapté (25 valeurs, défilement), compilé mais pas lancé.

## 17. Réinstaller sans rien avoir à faire (21 octobre)

Demande de l'utilisateur : « avec geomys android, qd je réinstallais, tous les parametres etaient preservés […] et je n'avais rien à faire. De plus, recharger les données ne doit recharger taxref que si sa version a changé sur le serveur ». GeoMys-Android n'a jamais relevé sa version des données (restée à 1) ; GeoMys l'a relevée trois fois le 20 octobre (2, 3, 4), et chaque relèvement imposait un rechargement complet, TaxRef compris.
- **Plus de rechargement forcé après une mise à jour** : `armerRechargementSiRequis`, le drapeau `rechargementRequisApresMaj` et la purge de SyncRunner sont retirés. Une installation en retard n'est ni bloquée ni purgée ; ses données servent. Paramètres suggère seulement, sans rien bloquer, de recharger les données (« L'application reste utilisable d'ici là ») ; la synchro suivante efface ce bandeau.
- **TaxRef n'est retéléchargé que si nécessaire** : sa version a changé sur le serveur, son cache est vide, une liste à charger y manque ou y est restée incomplète, ou le format de son cache a changé (`TaxRefCache.VERSION_FORMAT`, 1 : groupes 3 et noms valides). Ce format remplace, pour TaxRef, le relèvement de la version des données ; un TaxRef chargé par une version qui lisait déjà les groupes 3 et les noms valides (données en version 3 ou plus) est tenu pour à jour. L'appui long sur « Recharger les données » force toujours le rechargement complet.
- **Les réglages sont gardés** : le vidage unique des sélections par défaut (`viderSelectionsParDefautUneFois`) est retiré.

- **Paramètres s'affiche sans attendre TaxRef** (constaté ensuite sur l'A12 : l'écran restait sans ses données ni ses sélections). Il savait qu'il y avait des données en chargeant tout le cache, de 10 à 30 s sur un téléphone d'entrée de gamme, et plus en version de débogage : jusque-là, depuis qu'aucun rechargement forcé ne le mettait en mémoire, l'écran restait vide. La présence du fichier suffit désormais (`TaxRefCache.aDesDonnees`) ; seuls les compteurs et le message de la liste attendent le chargement, à part, sans retenir le reste de l'écran ni le suivi de la synchro.

- **TaxRef se lit à la main, comme sous GeoMys-Android** (« je n'avais pas ce problème avec geomys-android ») : son gros fichier (`cache_v3.json`) était décodé en flux par kotlinx-serialization ; GeoMys-Android le parcourt champ par champ avec le JsonReader de Gson. `LecteurCacheTaxRef` fait de même sur les octets du fichier, sans arbre intermédiaire ni String géante : 15 ms au lieu de 59 pour 75 000 noms, 65 au lieu de 175 pour 225 000 (JVM, 21 octobre). Les compteurs de Paramètres et les premières propositions d'espèces arrivent d'autant plus tôt. La version installée sur l'A12 pour les essais était celle de débogage, plus lente qu'une version publiée comme celle de GeoMys-Android : depuis le 21 octobre, c'est la version optimisée `mesure` (R8, non débogable, clé de debug, qui remplace la précédente en gardant les données), avec l'accord de l'utilisateur.

Tests : 1 100 sur la JVM pour le module commun (dont TaxRef gardé à version égale après une mise à jour, retéléchargé pour un format ancien, l'application utilisable et le bandeau, la présence des données sans chargement, et le lecteur de TaxRef, qui relit à l'identique ce qu'écrit la synchro, noms difficiles compris ; trois mutations détectées), 87 pour l'interface.

## 18. Décisions du 21 octobre (suite)

Demandes de l'utilisateur : « Il ne doit pas y avoir de déterminateur par défaut », « un taxon déjà présent dans le relevé ne doit pas demandé confirmation », « Ne met pas en place la mise a jour has google play », et, pour les essais, de revenir à la version de débogage.
- **Déterminateur par défaut : l'utilisateur connecté.** Retiré d'abord (« Il ne doit pas y avoir de déterminateur par défaut »), il revient le même jour (« remet le déterminateur par défaut sur l'utilisateur connecté ») : son nom complet, comme le web (`currentUser.nom_complet`), sinon son identifiant (`determinateurParDefaut`), et non plus l'observateur par défaut des Paramètres (§ 15), comme GeoMys-Android. En relevé comme en saisie mono-taxon ; la caractérisation garde celui déjà saisi.
- **Un taxon déjà dans le relevé s'ajoute sans confirmation** : la question du web (« Le taxon saisi est déjà dans la liste des taxons enregistrés… Voulez-vous continuer ? », § 14) est retirée.
- **Pas de mise à jour hors Google Play** : la mise à jour intégrée de la variante GitHub de GeoMys-Android (`MiseAJour`) n'est pas reprise ; la distribution passera par Google Play.
- **Essais sur l'A12** : la version de débogage revient, à la place de la version optimisée `mesure` (§ 17).

Tests : 1 100 sur la JVM pour le module commun, 88 pour l'interface (dont le déterminateur par défaut, l'utilisateur connecté et non l'observateur par défaut, mutation détectée, et le taxon ajouté deux fois sans question) ; l'attente du test des sélections obligatoires, sensible au fil sur lequel l'écran reprend sous le dispatcher de test, est corrigée.

## 19. Respect de ce qu'envoie le serveur : corrections du 21 octobre

Question de l'utilisateur : « est ce que tous les écrans, formulaires, listes et taxons proposés en fonction du contexte (protocole, etc.), champs (libellés, comportement…) respectent bien les infos envoyées par le serveur geonature ». Quatre audits (OccTax, OccHab, Suivis, commun) ont comparé l'appli au web de GeoNature 2.17.5 et de gn_module_monitoring 1.3.2 ; le rapport, local, est `AUDIT-2026-10-21.md`. La saisie était conforme ; les écarts portaient surtout sur la consultation des Suivis. L'utilisateur a dit « fait les corrections », puis tranché : une station importée garde ses dates, les sites se trient comme sur le web ; ni accès sans droit OccTax, ni Explorer aligné, ni reprise des observateurs, dates et heures du relevé précédent.

Suivis :
- **Une liste par type enfant du module**, comme le web (`sites-groups.resolver.ts`) : stom et les quatre RHOMEO, dont `tree.module` porte les groupes de sites et les sites, montrent les deux listes ; un site sans groupe n'était joignable que par la carte.
- **Les valeurs multiples s'affichent** (observateurs d'une visite, nomenclatures et cases multiples) : les tableaux du serveur sont gardés à part (`valeursMultiples`), chaque identifiant résolu et les valeurs jointes par « , », comme `getUtils` du web.
- **Les identifiants affichés comme sur le web** : le champ des `display_field_names` du protocole pour chaque `type_util` (groupe de sites, site, habitat, module… par les listes en cache), les observateurs des listes propres aux champs, et un taxon selon `taxonomy` (« nom_vern,lb_nom » : le nom vernaculaire, à défaut le nom latin) au lieu de « nom latin (nom vernaculaire) ».
- **Dates en jj/mm/aaaa** dans les fiches, les lignes et les titres (une visite s'intitule par sa date).
- **« Visites », « Observations »** : sans `label_list`, le `label` suivi d'un « s », comme le web.
- **Propriétés spécifiques** : la fiche d'un site montre les champs propres à ses types de site (`config.specific`, cache de la datalist `types_site`), rangés par nom comme l'onglet du web. Aucun type de site du serveur de l'ANA n'en déclare aujourd'hui.
- **Tri des listes du protocole comme le web** : le premier critère de `sorts` (par exemple `last_visit desc`), un site jamais visité en tête comme sous PostgreSQL ; par nom, à la française, quand le protocole n'en déclare pas ou que la propriété n'est pas dans les données (le serveur n'envoie d'un enfant que sa `display_list`).
- **Liste des protocoles** : ceux que l'utilisateur peut lire (`R` > 0), comme le web, et non plus ceux où il a un droit quelconque.
- **Boutons radio sous iOS** (demande du même jour) : la règle d'Android, une option par ligne sauf peu d'options courtes (`radioEnLigne`) ; la fiabilité d'une visite STERF-eBMS s'écrasait sur une ligne. Les champs radio additionnels d'OccTax sous iOS passent aussi à une option par ligne, comme sous Android.

OccHab :
- **Une station importée du serveur garde ses dates**, comme le web ; GeoMys-Android lui donnait celles de la session, qui remplaçaient les siennes à l'envoi.
- **Dates d'une station de plusieurs jours** : changer l'une ne recopie plus l'autre, comme le web, qui les tient toutes deux pour modifiées à l'ouverture quand elles diffèrent.

OccTax et synchro :
- **Changement de jeu de données** : passer à un jeu sans champ de relevé n'envoie plus les champs de l'ancien jeu (sur le serveur de l'ANA, les 398 champs additionnels dépendent tous d'un jeu).
- **Observateurs** : la liste d'OccTax seule, comme le web ; le repli sur tous les utilisateurs (`/users/roles`) est retiré. Une liste illisible laisse celle du cache.
- **La config du formulaire du web (`gn_commons/config`) se lit même si `t_mobile_apps` échoue** : `form_fields`, filtre taxonomique, réglages OCCTAX et droits des Suivis ne restent plus figés sans message.
- **Les champs additionnels ne dépendent plus du réglage mobile `nomenclature.additional_fields`**, que le web ignore (il vaut vrai sur le serveur de l'ANA).

Rien de nouveau n'est lu à la synchro : `VERSION_DONNEES_REQUISE` reste à 4.

Tests : 1 110 sur la JVM pour le module commun (listes du module, valeurs multiples, tri, libellés, dates, résolveur en cache, taxons, propriétés spécifiques, changement de jeu, observateurs, config lue sans t_mobile_apps), 92 pour l'interface (dates d'une station, station importée, règle des boutons radio) ; cinq mutations détectées ; tests iOS compilés.

## 20. Outils du serveur repris de GeoMys-Android (21 octobre)

Question de l'utilisateur : « as tu bien repris toutes les infos utiles de geomys-android, en particulier les infos sur les endpoints geonature etc ». Toutes les routes de GeoMys-Android existent dans GeoMys (comparaison des sources) et la table de l'inventaire (`inventaire/1-reseau-sync.md` § 3) les décrit ; manquaient les deux scripts de `tools/` et les notes de travail sur le serveur. Avec l'accord de l'utilisateur :
- `outils/lister_endpoints_geonature.py` : la liste statique des routes qu'appelle GeoMys (OccTax, OccHab, Suivis, Explorer, envoi), avec leur accès (public, connecté, écriture), mise à jour d'après le code.
- `outils/verifier_serveur_geonature.py <url> [--public]` : un verdict OK / ATTENTION / ÉCHEC route par route, en lecture seulement, étendu aux Suivis, à OccHab, à l'Explorer et aux lectures de l'envoi. L'identifiant et le mot de passe se tapent au clavier, jamais en argument. Essayé sur un faux serveur local seulement.
- Les notes de travail (filtres lus dans le corps JSON ou dans l'adresse, sources de référence, portabilité, inspection des caches du téléphone, HABREF) sont reprises dans la mémoire de travail, hors du dépôt.

## 21. Essai sur un autre serveur : la démonstration de GeoNature (21 octobre)

Demande de l'utilisateur : utiliser le serveur de démonstration de GeoNature « pour vérifier qu'il n'y a pas de pb avec un autre serveur ». Le compte public de la démonstration (donné par le README de GeoNature) a servi ; rien n'a été envoyé au serveur.
- `outils/verifier_serveur_geonature.py` : 28 routes sur 28 conformes (GeoNature 2.17.2).
- `EssaiServeurReelTest` (module commun, essai JVM, ignoré sans `GEOMYS_ESSAI_URL`, `GEOMYS_ESSAI_IDENTIFIANT` et `GEOMYS_ESSAI_MOT_DE_PASSE`) fait tourner les vrais services de l'appli sur le serveur : connexion, « Recharger les données » complet (30 s, aucune étape en échec : 782 taxons, 421 nomenclatures, 70 jeux, 63 observateurs, 39 champs additionnels, 29 425 habitats, 15 stations OccHab, 33 protocoles), sélections de Paramètres, puis, pour chaque protocole, listes, fiche et formulaire de chaque type de saisie, règles comprises ; et l'Explorer.

Deux défauts de l'appli, corrigés :
- **Nom de fichier du cache trop long** : une liste dont l'adresse porte beaucoup de filtres (le « Code phénologique » de pt_ecoute_avifaune, restreint à 17 codes : 449 octets) ne s'écrivait pas, sans erreur, et restait vide ; le champ, obligatoire, bloquait l'observation. Au-delà de 200 caractères, le nom garde son début et prend une empreinte de l'adresse (`MonitoringCache.keyOptionsDatalist`). Défaut venu de l'alignement du 20 octobre, qui a mis la restriction d'une nomenclature dans l'adresse ; sur le serveur de l'ANA, la plus longue clé fait 103 caractères.
- **Explorer** : GeoNature 2.17 envoie le nom dans `nom_vern_or_lb_nom`, que l'appli ne lisait pas ; un taxon sans nom français en cache restait « Espèce inconnue ». Le reste de l'Explorer est inchangé (décision du même jour) : il ne montre toujours que les points (24 lignes et polygones sur 279 observations à la démonstration). Il écartait aussi une observation dont le taxon n'est pas dans le TaxRef du téléphone quand le serveur n'envoie pas son groupe (171 sur 279 à la démonstration, où la liste « Saisie Occtax » compte 8 taxons) : changé ensuite, § 23.

Ce que la démonstration montre de sa propre configuration, à l'identique sur le web : deux protocoles sans liste d'observateurs (`users/menu/None`), deux sans jeu de données (pas de visite possible), un champ « individus » non pris en charge (test_indi). À vérifier par l'utilisateur sur son serveur : le « Statut d'observation » masqué et obligatoire de micromam, dont le défaut ne désigne pas sa valeur par son identifiant, que ni le web ni l'appli n'appliquent.

Tests : 1 113 sur la JVM pour le module commun (le nom de cache d'une longue adresse, relu par un nouveau processus, et le nom de `for_web` ; deux mutations détectées), 92 pour l'interface ; tests iOS compilés.

## 22. Quinze autres serveurs GeoNature (21 octobre)

Demande de l'utilisateur : « fait les tests sur ces serveurs », quinze serveurs GeoNature d'autres structures (leurs adresses restent hors du dépôt). Sans compte : seules les routes publiques, en lecture, une dizaine de requêtes par serveur (version, formulaires, réglages mobiles, champs additionnels, TaxHub, listes, habitats). Aucune clé de formulaire inconnue de l'appli, aucun type de champ additionnel non géré. Puis, à sa demande (« Pour 2, si les champs additionnels sont obligatoires pour une espèce ou un dénombrement, est ce tu peux les afficher comme tels quand c'est le cas ? Pour 4, ok pour ne charger que les listes nécéssaires. Pour 5, refuse les serveurs trop anciens. Fait 1 et 3 ») :

1. **TaxHub du web d'abord.** La synchro interroge le TaxHub intégré (`<URL>/api/taxhub`, celui du web) et ne garde l'adresse publiée pour les applis mobiles (`sync.taxhub_url`) que s'il ne répond pas. Sur l'un des serveurs, celle-ci (un autre domaine) a un certificat invalide : aucun taxon ne se chargeait.
2. **Champs additionnels obligatoires d'une espèce ou d'un dénombrement montrés comme tels** (un serveur en a dix, quatre autres un) : un champ obligatoire, montré, sans valeur par défaut, du jeu du relevé (`RequisEspece`).
   - À l'ajout d'une espèce, la caractérisation (ou, à défaut, le dénombrement) qui le porte s'ouvre d'office, comme le web montre le formulaire du taxon avant de l'enregistrer.
   - Tant qu'il est vide, la ligne de l'espèce porte la barre rouge, et le « i » ou le « × N » qui y mène passe au rouge ; en saisie mono-taxon, la barre rouge sur les boutons « Caractérisation » et « Dénombrement ».
   - « Terminer » n'est pas refusé pour autant (non demandé).
3. **Date vide au départ quand le serveur le demande** (`OCCTAX.DATE_FORM_WITH_TODAY` à faux, sur un des serveurs) : dans « Détails », la date est à choisir, avec la barre rouge (Android : « — » qui ouvre le sélecteur ; iOS : « Choisir une date ») ; le relevé ou la série s'ouvrent sur leurs détails, et « Terminer » ou « Démarrer la saisie » sont refusés tant qu'elle manque (« Choisissez une date de début »).
4. **Seules les listes de taxons utiles se téléchargent** : la liste choisie dans Paramètres, celles des jeux de données, des protocoles et de la configuration d'OccTax, et non plus toutes les listes publiques (jusqu'à 416 000 taxons cumulés sur un serveur, plus de 280 000 sur deux autres). Un premier chargement sans liste utile laisse TaxRef vide mais daté (Paramètres propose alors les sélections), sans compter comme un échec ; choisir une liste absente du téléphone lance son chargement ; la configuration n'est complète qu'avec la liste de saisie chargée (`listeDeSaisieChargee`). Sur le serveur de démonstration : 7 listes au premier chargement, la 8ᵉ au choix de la liste, puis la configuration complète. Sur le serveur de l'ANA, les installations déjà chargées gardent leurs listes jusqu'au prochain changement de version de TaxRef. Précision demandée ensuite (« il faut charger toutes les listes nécessaires et potentiellement sélectionnées dans les saisies, les protocoles de suivis et occhab ») : sont chargées les listes de tous les jeux de données qu'un relevé peut prendre, la liste par défaut, celle de la configuration d'OccTax, et, pour chaque protocole lisible, celles du protocole, de ses types d'objets et de ses champs espèce (`listesDesSuivis`). Un champ espèce sans aucune liste (RHOMEOOrthoptere sur le serveur de l'ANA), auquel le web propose tout TaxRef, fait charger toutes les listes publiques, comme avant. OccHab ne demande aucune liste de taxons : sa liste d'habitats (`OCCHAB.ID_LIST_HABITAT`) se charge comme avant.
5. **Serveur trop ancien refusé** : une version illisible (`gn_commons/config` absent, d'avant la 2.12, sur un des serveurs) fait échouer le test de connexion, comme une version inférieure à 2.15 (deux des serveurs, en 2.13 et 2.14) ; le bénéfice du doute est retiré. La lecture de la version attend 10 s au lieu de 5.

Tests : 1 121 sur la JVM pour le module commun, 96 pour l'interface ; huit mutations détectées ; tests iOS compilés.

## 23. Explorer : les taxons absents du téléphone (21 octobre)

Question posée après l'essai sur la démonstration : « dans l'Explorer, je garde les observations dont le taxon n'est pas sur le téléphone, avec une icône neutre ? ». Réponse de l'utilisateur : « oui ».
- Une observation dont le groupe ne vient ni de la Synthèse (`group2_inpn`, que `for_web` n'envoie pas par défaut) ni du cache TaxRef du téléphone n'est plus écartée : elle est gardée sans groupe (`ObsExplorer.taxon` nul). De même pour une observation sans `cd_nom`, et pour un taxon du cache sans groupe, que GeoMys-Android rangeait aux oiseaux. Un groupe hors des six groupes d'animaux, dont le règne n'est pas en cache, n'est plus classé d'office parmi les autres invertébrés.
- Son marqueur : un disque gris (gris 600 de Material) et un œil blanc, sous Android et sous iOS. Le marqueur de plusieurs observations prend le groupe de la première qui en a un : les marqueurs déjà montrés gardent leur couleur, seul leur effectif augmente.
- Le filtre par groupe ne les montre pas ; sans filtre, elles sont comptées et listées comme les autres.
- Sur la démonstration : 255 observations affichées au lieu de 84, dont 171 sans groupe.

Tests : `GeoNatureBrowseTest` (groupe de la Synthèse, du cache ou absent : sept cas), `ExplorerTest` (filtre et couleur du marqueur) ; quatre mutations détectées. 1 123 tests sur la JVM et 1 118 sur le simulateur iOS pour le module commun, 96 tests d'écran sur la JVM et 6 sur le simulateur ; `outils/verifier.sh` sans erreur.

## 24. Corrections après l'audit complet du 21 octobre

Audit complet refait après la 0.2.0 (`AUDIT-2026-10-21-complet.md`, fichier local). Réponses de l'utilisateur aux questions : « 1 envoyer de vraies mises à jour après un envoi partiel. 2 version lue trop ancienne. 3 la demander sans jeton. 4 recopier la date de début comme la 0.1.0. 5 comme le web. 6 embarquer les certificats Let's Encrypt. 7 non », plus un défaut constaté sous iOS. Corrigé le même jour :

- **Paramètres sous iOS** (constat de l'utilisateur) : au-delà de 20 jeux de données, le champ ne proposait rien avant la première lettre. Toucher le champ de recherche déroule maintenant toute la liste, que la frappe filtre ; toucher la pastille d'une sélection la rouvre aussi.
- **Corrections après un envoi partiel transmises** (C3, réponse 1) :
  - Suivis : une saisie dont l'objet est déjà créé, corrigée par « Éditer », part en `PATCH /monitorings/object/<module>/<type>/<id>` avec toutes ses valeurs, avant ses médias. Ni compléments null ni `medias: []`, qui détacherait les photos ; un champ vidé part à null.
  - OccTax : chaque occurrence créée garde l'empreinte de ce qui est parti. Une espèce modifiée depuis part en mise à jour (`POST /occtax/OCCTAX/occurrence/<id>`, l'occurrence retrouvée par son identifiant, ses dénombrements gardant leur ligne), un relevé modifié aussi (`POST /occtax/OCCTAX/only/releve/<id>`, sans ses occurrences, que le serveur supprimerait). La saisie n'est close qu'une fois tout transmis. Limite : une photo ajoutée après l'envoi à une espèce déjà transmise ne part pas.
  - OccTax : une espèce ajoutée à un relevé déjà créé le rejoint, au lieu d'en ouvrir un second (M33).
  - OccHab : une station retrouvée après une création incertaine part en mise à jour avec sa copie locale, ses habitats appariés par leur identifiant SINP. Elle était marquée envoyée telle quelle.
- **Anti-doublon des Suivis** (C4) : la recherche par uuid passe par `GET /monitorings/list/<module>/<type>?<champ uuid>=…`. La fiche du parent ne donne pas l'uuid de ses enfants (gn_module_monitoring 1.3.2) : l'objet passait toujours pour absent, et un renvoi le recréait. L'envoi d'une saisie est aussi protégé de l'annulation.
- **Habitats OccHab** (C5) : chaque habitat reçoit son identifiant SINP dès sa création (les plus anciens, juste avant l'envoi), transmis aussi en création ; la fusion reconnaît celui qu'un envoi sans réponse a déjà créé.
- **Géométrie OccHab** (C6) : une station mise en plusieurs parties sur le web, ou dont le contour a changé des deux côtés depuis l'import, n'est plus renvoyée ; un message le dit.
- **Version du serveur** (M28, réponse 2) : seule une version lue et trop ancienne refuse le serveur. Une version non lue (réseau faible, proxy, portail captif) laisse l'état d'avant ; « v2.17 » se lit 2.17.
- **Jeton** (M27, réponse 3) : le jeton et les cookies ne partent que vers le serveur configuré, redirections comprises ; une liste d'une API sur un autre serveur est demandée sans eux.
- **Date de fin d'une visite** (réponse 4) : masquée ou vidée, elle reprend la date de début, comme dans la 0.1.0.
- **Champ espèce des Suivis** (réponse 5, revue au § 40 pour l'`api`) : seule sa propre liste (`id_list`) le restreint, comme le web ; ni celle de son `api`, ni celle du protocole. PAPALTB et pelouses_seches proposent tout TaxRef chargé, et un tel champ fait charger toutes les listes publiques (le `cd_nom` masqué du type « module » ne compte pas).
- **Android 7.0** (M42, réponse 6) : les racines ISRG Root X1 et X2 de Let's Encrypt sont embarquées (`res/raw`, empreintes vérifiées) ; sans elles, aucun serveur sous Let's Encrypt n'était joignable.
- **Mot de passe ressaisi** (M29) : il ne vide plus les nomenclatures, les stations du serveur ni la version ; seul un changement d'adresse ou de compte le fait.
- **Liste choisie hors réseau** (M30) : si elle ne se charge pas, la liste précédente revient, avec un message.
- **« Continuer la saisie » pendant son envoi** (M35) : refusé, avec un message.
- **Tri des listes des Suivis** (M36) : un ordre total, en nombre ou en texte pour toute la colonne, sous un filet ; il pouvait fermer l'appli sous Android.
- **Heures sous Android** (M37) : « 1430 », « 930 », « 14h30 », « 14.30 » se lisent hh:mm (le pavé numérique n'a pas de « : »).
- **Barre rouge** (réponse 7) : inchangée.

## 25. Libellé des propositions d'espèce des Suivis (21 octobre)

Constat de l'utilisateur : dans « pelouses sèches », « blar » donne 2 propositions dans l'appli et 15 sur le web. Cause : le champ espèce de ce protocole n'a pas de `id_list` (seulement une `api` vers la liste 100, que le web ignore) ; le web cherche alors dans tout TaxRef du serveur (15 noms, dont des diatomées, des foraminifères et des lichens), l'appli dans les listes chargées (les 2 de la liste 100). Réponse : « On garde comme ça pour l'instant ».

- **Sans liste**, les propositions viennent de tout le cache avec leur taxon : c'étaient ses clés internes, en minuscules et sans cd_nom (« peziza sublaricina »). Elles portent maintenant leur graphie, leur cd_nom et, dessous en italique, le nom scientifique (ou le nom français sous un nom scientifique).
- Les noms valides sont lus au démarrage, hors du fil de l'interface (M40, en partie).
- Le libellé du web (`search_name` de TaxHub, « nom = *nom valide* - [rang - cd_nom] »), essayé le 21 et le 22 octobre avec la lecture du rang des taxons, est abandonné (§ 26) : TaxRef reste au format 1, rien à recharger.

## 26. Retour à l'affichage et à la chaîne de saisies de GeoMys-Android (22 octobre)

Constat de l'utilisateur : « dans les suivis tu as dégradé la saisie des obs. Quand je sélectionne une espèce, il n'y a rien affiché en dessous du champ à part la petite coche verte. » Et : « l'enchaînement des obs a disparu, on ne peut en saisir qu'une ». Demandes : « dans le sélecteur, mets le nom et en dessous en italique le nom latin. Une fois l'espèce sélectionnée, affiche le nom latin sous le champ (comme dans geomys android) », et pour l'enchaînement, « reprends le même mécanisme » que GeoMys-Android.

- **Champ espèce des Suivis**, comme GeoMys-Android : chaque proposition montre le nom, et dessous en italique le nom latin (le nom français sous un nom latin). Une fois l'espèce choisie, le champ montre le nom choisi, et la ligne verte dessous « ✓ nom latin  •  cd_nom ». Le libellé « nom = nom valide - [rang] » dans le champ et la coche seule dessous (essayés le matin) sont retirés, comme la lecture du rang : TaxRef reste au format 1 et la version des données requise à 4.
- **Chaîne de saisies** de GeoMys-Android : une nouvelle saisie dont le parent est lui-même une saisie (une observation sous une visite) s'enregistre par « Enregistrer + suivante », qui ouvre aussitôt le formulaire de l'observation suivante, sous la même visite. Les champs `keep` du protocole y sont repris, comme sur le web. « Terminer » sort de la chaîne :
  - formulaire intact, on sort ;
  - modifié et enregistrable, l'observation est enregistrée, puis on sort ;
  - modifié mais bloqué, l'appli demande avant de la perdre.

  En sortant, si la visite a été enregistrée « à compléter », son formulaire est proposé.
- « Terminer » et « Enregistrer + suivante » sont sur la même ligne, à la place d'« Annuler » et « Valider ». C'est le cas sous Android aussi, à la demande de l'utilisateur, alors que GeoMys-Android mettait « Terminer » dessous ; sous iOS, comme dans GeoMys-IOS. Le mode chaîne ne s'applique jamais en modification.
- Ailleurs, « Annuler » et « Valider » ; pour une visite, « Valider » enchaîne désormais sur ses observations (§ 28).
- Tests : `NouvelleVisiteTest.chaine_de_saisies_de_geomys_android`, `LigneContexteNouvelleVisiteTest` (enchaînement, et « Terminer » qui enregistre puis propose la visite à compléter) ; cinq mutations détectées.

## 27. Clavier et alignement des champs (22 octobre)

Demandes : « dans suivis, quand je sélectionne une espèce dans la liste, fermer le clavier. Tous les champs de formulaires doivent être justifiés à gauche ».

- **Suivis** : choisir une espèce dans la liste ferme le clavier et quitte le champ, sous Android et iOS.
- **Champs justifiés à gauche**, sur les deux plateformes. Deux champs ne l'étaient pas :
  - la liste déroulante des Suivis sous iOS : sa valeur et ses chevrons étaient calés à droite, comme le Picker de GeoMys-IOS ; ils sont à gauche, comme les autres listes ;
  - les effectifs d'OccTax (dénombrement) : le nombre était centré entre « − » et « + » ; il est à gauche. L'option `centre` de `ChampTexteFormulaire`, qui ne servait qu'à eux, disparaît.
- Test : `MiseEnPageFormulaireTest.la_valeur_d_une_liste_est_calee_a_gauche_sous_ios` (simulateur iOS).

## 28. « Valider » enchaîne sur les observations (22 octobre)

Demande : « dans nouvelle visite, ne garder que 2 boutons "Annuler" et "Valider". Ce bouton Valider remplace "Valider et saisir des observations", pour systématiquement enchaîner sur la saisie des obs. De même quand on édite une visite, le bouton Valider doit enchaîner sur d'éventuelles nouvelles obs ».

- Le formulaire d'une visite n'a plus que « Annuler » et « Valider ». « Valider et saisir des Observations » disparaît, comme l'interrupteur « Enchaîner les saisies » de ce formulaire.
- « Valider » enregistre la visite, puis ouvre aussitôt la saisie de ses observations (« Enregistrer + suivante », « Terminer »), comme GeoMys-Android. La règle vaut pour tout type qui a une saisie enfant.
- Une visite modifiée depuis « Mes visites » fait de même : « Valider » enregistre, puis ouvre la saisie de nouvelles observations sous elle. Il n'enchaîne pas dans deux cas :
  - le formulaire a été ouvert pour compléter les champs manquants ;
  - on quitte par la garde de sortie (« Enregistrer et quitter »).
- Sans le droit de créer des observations, « Valider » enregistre la visite et revient à la page du site, comme le « + » grisé du web.
- L'interrupteur du web reste pour un type `chained` sans saisie enfant.
- Tests : `NouvelleVisiteTest` (suites d'une création et d'une modification), `LigneContexteNouvelleVisiteTest` (nouvelle visite et visite modifiée, jusqu'à l'ouverture de la saisie des observations) ; six mutations détectées.

## 29. Seules les informations de fin d'une visite peuvent attendre (22 octobre)

Demandes :
- « dans monitoring, quand on démarre une visite, passage, etc, seule l'heure de fin, si elle est demandée, n'est pas obligatoire dans les champs obligatoires au début. Si elle n'est pas renseignée, c'est au moment de l'envoi que le formulaire permet de compléter cette information. Les autres champs obligatoires doivent être renseignés dès le début » ;
- « si l'heure de fin n'est pas obligatoire, ne pas enregistrer la visite à compléter » ;
- pour les autres informations de fin (température de fin, durée de la visite, durée du parcours, date de relevé du piège) : « oui, mais seulement si elles sont obligatoires ».

Avant, une visite pouvait s'enregistrer sans aucun de ses champs obligatoires, et partait « à compléter », comme dans GeoMys-Android.

- **Ce qui bloque** : tout champ obligatoire vide bloque « Valider », sauf les informations de fin de la visite.
- **« À compléter »** : une visite enregistrée sans une information de fin obligatoire part « à compléter ». L'envoi rouvre son formulaire pour la saisir, comme « Terminer » à la fin des observations. Une information de fin facultative, vide, ne met jamais la visite « à compléter ».
- **Les informations de fin** (`NouvelleVisite.estInfoDeFin`) se reconnaissent au code ou au libellé du champ. Dans les protocoles de l'ANA :
  - heure de fin : `heure_fin_prospection` (PAPALTB), `Heure_fin` (POPAmphibien et POPReptile, requise seulement si le site est accessible), `time_end` (chronoventaire, facultative), `end_hour` (STERF-EBMS) ;
  - température de fin : `end_temperature` (chronoventaire) ;
  - durée : `visit_time` (« Durée de la visite », RHOMEO Flore et Odonate), `duration` (« Durée de parcours du transect », STERF ; « Durée de la détermination », chronoventaire, facultative) ;
  - date de fin montrée : `visit_date_max` (« Date de relevé du piège », piégeages passifs ; « Date de la détermination des restes osseux », micromam, requise seulement s'il y a des pelotes). Ailleurs, elle est masquée et recopiée de la date de début.
- **Barre rouge** : une information de fin vide n'en a pas au début de la visite. Elle en a une quand on rouvre la visite pour la compléter. Les autres obligatoires vides gardent la leur.
- Une observation (saisie d'espèce) doit toujours être complète.
- **Données d'essai** : la visite du STOM d'essai a une « Heure de fin » obligatoire, et sa « Météo » devient obligatoire. La visite en attente n'attend plus que son heure de fin.
- **Tests** :
  - `NouvelleVisiteTest.seules_les_informations_de_fin_d_une_visite_peuvent_attendre` ;
  - `ContratValeursTest.seule_une_information_de_fin_obligatoire_met_la_visite_a_completer` ;
  - `LigneContexteNouvelleVisiteTest.seules_les_informations_de_fin_d_une_visite_peuvent_attendre` ;
  - les tests de visite, adaptés.

  Neuf mutations détectées.

## 30. GeoMys remplace GeoMys-Android sur Google Play (22 octobre)

Décision de l'utilisateur : « cette appli remplacera geomys-android, elle doit être vue comme une nouvelle release ». Réponses aux questions : reprendre les saisies non envoyées, nom « GeoMys », version 2.0.0 (code 200). La décision du 18 octobre (appli indépendante, sans reprise de données) est remplacée.

- **Identité de la release** : l'identifiant Play de GeoMys-Android, `fr.ariegenature.public.geomys`, et le nom « GeoMys ». La clé est la même que celle de GeoMys-Android (certificat 849e4dd3…), et le versionCode passera à 200 à la publication (Play exige plus que 196). Les versions de test (debug, mesure) gardent `fr.ariegenature.geomys.common`, sous le nom « GeoMys Common » jusqu'au renommage du projet (§ 31) : elles cohabitent avec la version de Google Play sur un même téléphone. Le nom affiché sur l'accueil est celui de l'icône (`InfosApp.nom`). L'iOS n'est pas touché.
- **Données de GeoMys-Android à la mise à jour** :
  - relues sur place, aux mêmes noms : réglages (`gn_config`, `GeoMys_prefs`…), mot de passe chiffré (`gn_secure_v2`, clé `geomys_mdp` du coffre Android), visites des Suivis en attente (`monitoring_outbox.json`), photos des saisies (`medias/`), cartes MBTiles (`mbtiles/`) ;
  - reprises au premier lancement (`RepriseGeoMysAndroid`) : relevés OccTax et stations OccHab non envoyés, que GeoMys-Android gardait dans ses préférences (`sorties_store` / `sorties_sauvegardees`, `occhab_store` / `saisies_sauvegardees`). Ce sont des tableaux JSON au format que GeoMys lit déjà, recopiés dans ses fichiers tant que ceux-ci n'existent pas. L'original reste en place ; une saisie effacée depuis ne revient pas. Tous les champs des modèles de GeoMys-Android existent dans GeoMys, sous le même nom et le même type ;
  - à refaire : les cartes hors ligne téléchargées (osmdroid), le moteur de carte n'étant plus le même ; les référentiels, si Paramètres le propose.
- **Avant le dépôt sur Play** : la fiche de GeoMys existe déjà, avec sa politique de confidentialité, sa fiche Sécurité des données, l'accès pour l'examen et les déclarations des services.
  - GeoMys a les mêmes permissions et services de premier plan (`location`, `dataSync`) que GeoMys-Android, moins `WRITE_EXTERNAL_STORAGE` : rien de nouveau à déclarer.
  - Restent la version 2.0.0 (code 200), l'AAB (`bundleRelease`) et les notes de version de Play.
  - Il faut aussi un essai de la vraie mise à jour par la piste de test interne, avant un déploiement progressif en production.
- **Tests** : `RepriseGeoMysAndroidTest` (reprise des relevés et stations, une seule fois, jamais par-dessus les saisies de GeoMys, visites des Suivis relues sur place) ; deux mutations détectées.
- **Version 2.0.0** (code 200) construite le 22 octobre et déposée sur la piste de test interne de GeoMys.
  - La production Play était alors en 1.4.4 (code 193). D'après l'historique de GeoMys-Android, la 1.4.4 range ses saisies comme la 1.4.7 : mêmes clés, mêmes modèles.
  - Avertissements de la Play Console : 8 appareils perdus, des processeurs Intel, car MapLibre n'est livré ici que pour ARM ; pas de symboles de débogage pour le code natif de MapLibre, livré sans.

## 31. Le projet devient GeoMys (22 octobre)

Demande : « remplace toutes les références à GeoMys-Common par GeoMys. Le nom de l'appli doit être GeoMys. Renomme le dépôt GitHub en GeoMys ».

- **Dans le code et la documentation**, « GeoMys-Common », « GeoMys Common » et « GeoMysCommon » deviennent « GeoMys » :
  - en-têtes de licence, commentaires et documentation (570 fichiers) ;
  - nom du projet Gradle (`rootProject.name`), thème Android (`Theme.GeoMys`), produit iOS (`GeoMys.app`) ;
  - en-tête User-Agent des tuiles (`GeoMys/<version>`) et outils.
- Les phrases qui disaient l'appli indépendante de GeoMys, sans reprise de données, sont réécrites : la décision du 18 octobre a été revue le 22 (§ 30).
- **Le nom de l'appli** est « GeoMys » partout, versions de test comprises, sous Android et sous iOS.
- **Les identifiants ne changent pas** : `fr.ariegenature.public.geomys` pour la release Android ; `fr.ariegenature.geomys.common` pour les versions de test, pour l'iOS et pour le paquet du code Android.
- **Le dépôt GitHub** s'appelle `ANA-CEN-Ariege/GeoMys` ; l'ancienne adresse redirige. Sa description et les titres des releases 0.1.0 à 0.3.0 disent « GeoMys ».
- **Ce qui garde l'ancien nom** :
  - les fichiers déjà publiés (`GeoMysCommon-0.x.0.apk`), pour ne pas casser les liens de téléchargement ;
  - la carte MBTiles de test, dans ses métadonnées (fichier binaire d'essai) ;
  - le dossier local du projet.

## 32. Dictée vocale : effacer puis redicter (23 octobre)

Constat de l'utilisateur : « avec la dictée vocale, si j'efface la proposition et que je redicte, la nouvelle proposition est ajoutée à l'ancienne dans le champ ».

- **La cause**, sous iOS : la reconnaissance accumule la transcription pendant toute la session d'écoute, et l'écoute reste ouverte après une phrase. Le champ effacé à la main, la phrase suivante y revenait derrière l'ancienne. GeoMys-IOS arrêtait la session au choix d'une espèce, comme GeoMys, mais pas à l'effacement.
- **La correction** : toute modification du champ espèce à la main (effacer, retoucher) prévient la dictée (`Dictee.texteModifie`). Sous iOS, une écoute en cours qui a déjà transcrit quelque chose est relancée, micro ouvert, et sa transcription repart de zéro.
- Sous Android, chaque écoute s'arrête d'elle-même à la fin de la phrase, et la suivante repart de zéro : rien à faire.
- Test : `DicteeChampEspeceTest` (simulateur iOS, sous les deux allures) ; contre-épreuve faite.

## 33. Dictée vocale : seulement les noms proposés (23 octobre)

Constat de l'utilisateur : la reconnaissance vocale propose parfois des termes absents de TaxRef (« rouge-gorge », « psychorame » à la place de « tichodrome »). Question : « Est-il possible de rechercher uniquement dans la liste de noms dans TaxRef ? » Réponse à la proposition faite : « oui ».

La reconnaissance du téléphone ne peut pas être enfermée dans une liste : elle rend toujours ce qu'elle a cru entendre. C'est donc l'appli qui ne garde, de ce qui a été entendu, que les noms proposés.

- **Résolution par le son** (portée de GeoMys-IOS, `PhonetiqueFr` et `resoudreVocal`) : après le nom exact et les mots, la dictée compare les sons dans les propositions du périmètre (« pic et pêche » → Pic épeiche), puis l'orthographe approchée, puis quelques sons de travers selon la longueur du nom (« fauvettes mélano acéphale » → Fauvette mélanocéphale). Deux taxons aussi proches l'un que l'autre : rien n'est reconnu.
  - Ajouts : « œ » et « æ » sont lus en deux lettres, et « ç » est lu « s ».
  - Fichiers : `saisie/PhonetiqueFr.kt` et `saisie/IndexPhonetique.kt`.
- **Espèces proches** : quand rien n'est reconnu, la liste déroulante montre les cinq espèces du périmètre qui ressemblent le plus à ce qui a été entendu (« psychorame » → Tichodrome échelette, « rouge-gorge » → Rougegorge familier). Le texte entendu n'est jamais pris pour une espèce.
  - La ligne sous le champ dit « Entendu : « … » — choisissez l'espèce ci-dessus » (iOS, comme GeoMys-IOS) ou « … dans la liste » (Android), à la place de « Nom invalide ».
  - Sous Android, la liste s'ouvre sans que le champ ait le focus.
  - Une frappe, une autre dictée, un choix, un autre groupe ou la bascule des noms scientifiques effacent ces espèces.
  - Le classement compare aussi les sons mot à mot et les mots collés ou séparés, ce que GeoMys-IOS ne faisait pas : « huppe » amène Huppe fasciée, « grand duc » Grand-duc d'Europe.
- **Saisie mono** : une espèce reconnue à la dictée est posée sous son nom proposé, comme un choix dans la liste. Avant, le texte entendu restait dans le champ et était recherché de nouveau, à l'exact seulement : une espèce reconnue par les mots ou l'approché finissait en « Nom invalide ».
- **Android** : la reconnaissance reçoit aussi les espèces proposées (`EXTRA_BIASING_STRINGS`, Android 13 et plus), comme iOS depuis le lot 6.
- La fin de la dictée ne lance plus la recherche de la frappe sur le texte entendu, et annule celle des résultats partiels : son « Nom invalide » pouvait arriver après l'espèce reconnue (vu dans les tests, où l'interface n'a pas de fil à elle). Le statut du texte entendu n'est cherché que s'il n'est pas reconnu. Une recherche annulée arrête aussi sa roue.
- Tests : `IndexPhonetiqueTest` (≈ 190 noms d'oiseaux) et `DicteeParLeSonTest` (socle), quatre cas dans `ChampEspeceReglesTest`, deux dans `DicteeChampEspeceTest` (simulateur iOS, deux allures). Contre-épreuves faites.

Retour de l'utilisateur, le même jour, sur l'iPhone (micro du champ) : « quand je dis rougegorge, il me propose toujours rouge-gorge » ; le texte entendu restait dans le champ.

- **La cause** : la reconnaissance d'iOS ne signale pas d'elle-même la fin d'une phrase, elle écoute jusqu'à ce qu'on l'arrête. Le résultat final, qui porte les hypothèses, n'arrivait donc jamais, et la recherche parmi les noms proposés ne se lançait pas : le champ gardait le texte provisoire. Recouper le micro arrêtait l'écoute en jetant ce résultat. C'est aussi ce qui faisait s'accumuler les phrases (§ 32). GeoMys-IOS avait le même défaut.
- Le rejeu de « rouge-gorge », « rouge gorge » et « rougegorge » sur une copie du référentiel de l'A12 (oiseaux, liste 100) donne bien Rougegorge familier (cd_nom 4001) : la recherche n'était pas en cause.
- **La correction** (`FinDePhrase`, `Dictee.ios.kt`) : 1,5 s sans nouveau mot finit la phrase. Le micro se ferme, et la session attend le résultat final et ses hypothèses (2 s au plus ; sinon la transcription en tient lieu). Recouper le micro après avoir parlé finit la phrase de la même façon ; sans rien d'entendu, il arrête l'écoute.
- Sous Android, la reconnaissance finit la phrase d'elle-même : rien ne change.
- Test : `FinDePhraseTest` ; contre-épreuve faite. Le reste se vérifie sur l'iPhone.

## 34. « Donnée exceptionnelle » : les profils de taxons du serveur (23 octobre)

Question de l'utilisateur : le serveur GeoNature avertit quand une espèce est saisie à un endroit ou à une période inhabituels ; est-ce possible sur le téléphone ? Sa proposition, retenue : « faire la vérification s'il y a du réseau, et s'il n'y en a pas au moment de la saisie, le faire à chaque fois qu'on entre dans "Mes saisies" pour avoir l'avertissement avant d'envoyer ».

C'est une exception voulue à la règle « le cache seulement ». Elle ne bloque jamais la saisie : un réseau faible compte comme une absence de réseau.

- **Ce que fait le web** : au choix d'une espèce, OccTax envoie au serveur le `cd_ref`, les dates, les altitudes et la géométrie du relevé, avec les stades de vie (`POST /gn_profiles/check_observation`). Le serveur les compare au profil du taxon, calculé sur les données validées. S'il y a un écart, l'encadré « Donnée exceptionnelle » liste ses phrases.
- **Essai sur le serveur de l'utilisateur** :
  - Il calcule des profils pour les espèces essayées. Les routes `gn_profiles`, `geo/altitude` et `taxhub/api/taxref/<cd_nom>` répondent sans connexion.
  - Hirondelle rustique en janvier : « jamais observé à cette période ». Rougegorge à 3 000 m : altitude. À Paris : zone.
  - Sans altitude, le serveur répond 400 ; pour un taxon sans profil, 404.
- **Vérification** (`occtax/ProfilsTaxons.kt`, `network/ApiProfils.kt`) :
  - Mêmes valeurs qu'à l'envoi : dates du relevé (ou de « Détails »), géométrie, altitudes saisies (une seule vaut pour les deux), sinon celles du MNT (une fois par relevé). Les stades de vie des dénombrements sont résolus comme à l'envoi.
  - Le `cd_ref` est demandé à TaxHub, une fois par taxon : les profils sont rangés par `cd_ref`, l'appli ne garde que le `cd_nom`. 2 % des taxons du référentiel de l'A12 sont des synonymes, dont des fauvettes (Sylvia → Curruca).
  - Résultat gardé par observation dans `profils_taxons.json`, avec une clé de ce qui a été vérifié : une observation modifiée (espèce, date, lieu, altitude, stade de vie) est revérifiée. Rien n'est gardé sans réponse : on retentera.
  - Sans profil (404) ou invérifiable (400) : rien à signaler, comme sur le web. Les observations envoyées, les relevés sans espèce et les espèces non reconnues ne sont pas vérifiés.
  - Les phrases du serveur ne servent qu'à savoir s'il y a un écart. Partout, l'appli affiche le texte voulu par l'utilisateur (même jour) : « Donnée exceptionnelle. Le taxon n'a jamais été observé dans cette zone et/ou à cette date ». « Donnée » est au singulier, comme le titre du web : l'avertissement porte sur une observation.
- **Quand** :
  - Pendant la saisie, 1,5 s après chaque changement des observations (`SessionSaisieViewModel`) ;
  - à chaque entrée dans « Mes saisies », pour les saisies à envoyer ;
  - avant chaque envoi (15 s au plus, puis l'envoi n'attend plus), depuis « Mes saisies » comme depuis le détail d'une saisie.
- **Où** :
  - Relevé : l'avertissement sous l'espèce.
  - Saisie mono : sous le résumé, précédé de l'espèce, pour la dernière observation enregistrée, jusqu'au « + » suivant. Retiré le 25 novembre, à la demande de l'utilisateur (§ 81).
  - « Mes saisies » : « ⚠ N donnée(s) exceptionnelle(s) » sur la saisie ; dans la liste des espèces (ici et dans le détail d'une saisie), l'espèce marquée ⚠ et l'avertissement dessous.
  - Envoi : dialogue « Données exceptionnelles » (l'avertissement, puis une ligne par observation : espèce et date), « Envoyer quand même » ou « Annuler ». « Tout envoyer » ajoute ces lignes à sa confirmation.
- OccTax seulement, comme le web : ni Suivis ni OccHab.
- **Serveur sans profils** (demande du même jour : « ne plus faire de requêtes pour ce serveur tant qu'on n'en a pas changé ou rechargé les données ») : `DisponibiliteProfils`.
  - Les routes `gn_profiles` existent sur tous les serveurs pris en charge (blueprint toujours enregistré). Un serveur « sans la fonctionnalité » est donc l'un des trois cas suivants :
    - `FRONTEND.ENABLE_PROFILES` à faux dans `gn_commons/config`, lu à chaque « Recharger les données ». Le web n'interroge pas les profils dans ce cas, l'appli non plus : aucune requête.
    - La route est introuvable (404 sans « No profile », 405) : reconnu à la première réponse.
    - Aucun profil n'a été calculé : les 10 premiers taxons différents répondent tous « No profile ». Un seul profil trouvé écarte ce cas pour de bon.
  - Le serveur est retenu par son adresse : un autre serveur dans les Paramètres est interrogé. « Recharger les données » repart de zéro.
- Tests : `ProfilsTaxonsTest` (socle, serveur simulé) et `DonneesExceptionnellesTest` (relevé et « Mes saisies »). Contre-épreuves faites.

## 35. Le vrai flou des matériaux de GeoMys-IOS (24 octobre)

Question de l'utilisateur : « est-il possible d'utiliser une interface avec transparence sur iPhone ? » Deux niveaux lui ont été proposés : le flou des matériaux de GeoMys-IOS, puis du Liquid Glass sur les éléments posés sur la carte. Il a choisi le premier : « 1 ».

L'interface est dessinée par Compose, et les effets d'iOS ne s'appliquent d'eux-mêmes qu'aux éléments natifs (alertes, interrupteurs, menus système). GeoMys-IOS employait trois matériaux, que le portage rendait par leur seule teinte :

- **Menu déroulant de l'accueil** (`.regularMaterial`), au-dessus du logo et du nom, dessinés par Compose.
  - Le contenu de l'accueil, fond et voile compris, est enregistré dans une couche graphique (`sourceFlou`). Le menu la redessine floutée (30 pt) et recalée sous lui, découpée à sa forme, puis pose sa teinte sombre (`fondFlou`, `composants/FlouArrierePlan.kt`).
  - La teinte passe de 90 à 70 % : le dessous se devine.
- **Boussole des cartes** (`.ultraThinMaterial`), au-dessus de la carte, vue native. *Remplacée le jour même par un disque blanc opaque en relief, au choix de l'utilisateur (§ 37) : `MateriauUltraFin` est retiré.*
  - C'est le matériau d'iOS lui-même : une `UIVisualEffectView` au style `systemUltraThinMaterial`, sombre comme l'appli, posée sous le canevas de Compose (`MateriauUltraFin`). Elle floute la carte ; l'aiguille et le cercle sont dessinés par-dessus, et les touchers restent au bouton.
  - Cela vaut pour la saisie multi-taxons et mono, OccHab et l'Explorer.
- **Cadre des champs additionnels** de l'écran intercalé (`.ultraThinMaterial`) : inchangé. Il ne passe au-dessus que du dégradé uni du fond, dont le flou est identique à la teinte.
- Rien ne change sous Android (allure de GeoMys-Android, sans transparence).
- Test : `FlouArrierePlanTest` (simulateur iOS). Une frontière rouge/bleu sous le menu doit y paraître mélangée, et à sa place. Contre-épreuves faites, sans flou et sans recalage. Le matériau natif de la boussole se vérifie sur l'iPhone.

## 36. Les visites envoyées restent sous « Envoyées » (24 octobre)

Remarque de l'utilisateur : « dans mes visites, quand j'envoie une visite etc, elle ne se retrouve pas dans "Envoyées" ».

- Cause : à la fin de chaque envoi, `OutboxEnvoi` purgeait les saisies envoyées de la file (`purgerSent`, porté de GeoMys-Android ; GeoMys-IOS fait de même). L'onglet « Envoyées » de « Mes visites » ne montrait donc jamais rien. Un groupe dont une observation restait à envoyer était gardé, mais il restait sous « À envoyer ».
- Correctif : la purge est retirée. Une visite envoyée reste dans la file, avec ses observations, et passe sous « Envoyées » quand tout son groupe est parti, comme dans « Mes saisies » (OccTax) et « Mes stations » (OccHab). Le compteur de l'accueil ne compte toujours que ce qui reste à envoyer.
- « Retirer de la liste » emporte maintenant la saisie envoyée **et ses descendants** (`OutboxMonitoring.retirerEnvoyee`). L'action n'est proposée, et n'agit, que si tout le groupe est parti : une observation à envoyer a besoin de sa visite locale, qui porte sa clé et son groupe.
- Les photos d'une visite envoyée restent sur le téléphone jusqu'à ce qu'elle soit retirée de la liste, comme pour OccTax.
- Les visites déjà envoyées avant ce correctif ont été purgées : elles n'apparaîtront pas.
- Tests : `OutboxEnvoiTest` (une visite et son observation envoyées apparaissent sous « Envoyées », l'une sous l'autre ; les autres tests vérifient désormais l'état envoyé au lieu d'une file vide), `OutboxMonitoringTest` et `MesVisitesTest` (le retrait et sa garde). Contre-épreuves faites : purge remise, retrait sans garde, retrait sans les descendants, option proposée sans garde.

## 37. Boutons en relief (24 octobre)

Demandes de l'utilisateur : « essaye une variante en mettant les boutons de l'écran d'accueil un peu en relief », puis « le même genre de choses pour les boutons sur les cartes », essayé sur la saisie multi-taxons, puis « applique le même traitement aux autres cartes ».

- `fondEnRelief` (`composants/Boutons.kt`) : ombre portée de 6 dp, couleur éclaircie en haut et assombrie en bas, liseré clair en haut et sombre en bas. Sous Android, l'ombre se resserre à l'appui (`enfonce`) ; sous iOS, le bouton garde son estompage.
- Le fond doit être opaque : l'ombre se verrait au travers. Le vert translucide de l'accueil devient le même vert posé sur le bas du dégradé (`VERT_RELIEF`) ; sur les cartes, « Valider » d'OccHab prend le vert plein.
- Accueil : les quatre boutons de saisie, sous les deux allures (retiré le 26 octobre, § 39).
- Cartes (saisie multi-taxons et mono, OccHab, Explorer, Suivis, détail d'une saisie, Maps Manager) : tous les disques (`BoutonCarte`, `BoutonRondAndroid`, `BoutonRondIos`, modes de géométrie, « Enregistrer ici », corbeille), « Annuler » et « Valider » posés sur la carte d'OccHab, et le panneau de validation de la saisie multi-taxons sous Android.
- Boussole : sous iOS, le matériau translucide ne pouvait pas avoir le même relief (une ombre sous le disque se verrait au travers, un dégradé cacherait la transparence). Choix de l'utilisateur : un disque blanc opaque en relief, comme les autres ; l'aiguille garde sa pointe rouge, le talon devient gris et le moyeu gris foncé pour rester visibles sur le blanc. Sous Android, son ombre simple devient le relief commun.
- Boussole, ensuite : « n'ajoute pas de contour sur le bouton boussole quand on clique dessus ». L'anneau qui marquait la carte tournée avec le cap (vert sous iOS, bleu sous Android) est retiré : la carte qui tourne suffit à le montrer.
- Pas de test automatique : le rendu se juge sur les téléphones (A12 et iPhone 16), où chaque étape a été installée.

## 38. Le bonhomme de la trace GPS (24 octobre)

Demandes de l'utilisateur : « sur la version iPhone, supprime sur l'écran d'accueil le bouton "Enregistrer la trace GPS". Remplace cela simplement par un bouton sur la carte multi-taxons avec le petit bonhomme, désactivé par défaut. Si on clique sur ce bouton, ça affiche une info pour indiquer que la trace GPS démarre. », puis « fais la même chose pour l'Android. Et change le bouton en bas pour les observations pour un fond blanc comme sur l'iPhone ».

- Accueil, sous les deux allures : l'interrupteur « Enregistrer la trace GPS » est retiré, avec son réglage (`PreferencesGeoMys.enregistrerTrace`, clé `enregistrer_trace` laissée sans usage).
- Carte multi-taxons : le bonhomme (`figure.walk` sous iOS, `ic_walk` sous Android) remplace le ▶ / ⏹, à la même place, à gauche du « + ». Il est toujours présent.
  - Éteint (disque blanc, bonhomme gris) à l'ouverture, la trace n'étant jamais lancée d'office.
  - Allumé (disque vert, bonhomme blanc) pendant l'enregistrement ; la pastille distance / observations (iOS) ou la barre d'info (Android) s'affiche.
  - Son toucher bascule la trace comme le ▶ (`CarteSaisie.basculerParcours` : une trace commencée reprend au lieu de recommencer) et le dit : « La trace GPS démarre. », « La trace GPS reprend. » ou « La trace GPS est arrêtée. » (`CarteSaisie.messageTrace`).
- Sous Android, le bouton « Liste » des observations devient un disque blanc à l'icône bleue, comme sous iOS (`BoutonRondAndroid` prend une `teinte`).
- Test : `CarteSaisieTest.message_du_bonhomme_selon_la_trace`.

## 39. Relief adouci sur les cartes, retiré de l'accueil (26 octobre)

Demandes de l'utilisateur : « adoucis un peu l'effet de relief des boutons sur les cartes », puis « encore plus doux », puis « enlève l'effet de relief sur les boutons de la page d'accueil. Garde comme ça les boutons sur les cartes ».

- `fondEnRelief` : ombre de 2 dp (1 dp à l'appui), 5 % de blanc en haut du dégradé et 4 % de noir en bas, liseré à 20 % en haut et 6 % en bas. Au § 37 : 6 dp, 18 % / 15 %, 40 % / 25 % ; premier essai d'adoucissement : 4 dp, 10 % / 8 %, 30 % / 12 %.
- Il vaut pour toutes les cartes du § 37 : disques, boussole, modes de géométrie, « Enregistrer ici », corbeille du Maps Manager, « Annuler » et « Valider » d'OccHab.
- L'accueil revient à ses boutons d'avant le § 37, sous les deux allures : pilule green_85 translucide, sans ombre ni dégradé (`VERT_RELIEF` retiré).
- Une intensité par usage (`Relief.MARQUE` pour l'accueil, `Relief.DOUX` pour les cartes) a servi le temps des essais ; l'accueil n'en ayant plus, elle est retirée et `relief` redevient un booléen.
- Pas de test automatique : le rendu se juge sur les téléphones.

## 40. Le champ espèce des Suivis prend la liste de son `api` (26 octobre)

Question de l'utilisateur : « quand il y a api seulement, ne pourrais-tu pas utiliser la liste indiquée et la charger dans le cache si elle ne l'est pas déjà ? », puis « oui ». La décision du 21 octobre (§ 24, réponse 5) est revue sur ce point.

- Sur le web, le champ espèce (`pnx-taxonomy`) ne lit que `id_list`. Sans elle, il cherche dans tout TaxRef, même si le champ a une `api` `taxref/allnamebylist/<id>` : seule la liste déroulante (`pnx-datalist`) lit `api`.
- Dans l'appli, un champ espèce sans `id_list` prend désormais la liste de son `api` (`MonitoringSchemas.parserUnePropriete`). Elle restreint les propositions (le formulaire des Suivis n'a pas de dictée), et la synchronisation la télécharge (`listesDesSuivis`). Si elle manque au téléphone, TaxRef est rechargé, comme pour toute liste utile absente.
- Sur le serveur de l'ANA, cela concerne PAPALTB (liste 102) et pelouses_seches (liste 100). Le web y propose tout TaxRef, l'appli seulement ces listes. Ces deux listes sont déjà chargées par d'autres protocoles : rien à recharger.
- Un champ sans `id_list` ni `api` (RHOMEOOrthoptere) cherche toujours dans tout ce qui est chargé et fait charger toutes les listes publiques.
- Tests : `MonitoringApiParsingTest.le_champ_taxonomy_prend_son_id_list_sinon_la_liste_de_son_api` et `TaxRefSyncPaginationTest.les_listes_des_suivis_et_le_champ_espece_sans_liste`. Revenir à la règle du 21 octobre fait échouer les deux.

## 41. La frappe effacée dans les listes à recherche sous Android (29 octobre)

Relevé par l'utilisateur sur une nouvelle station OccHab : « pour les champs JDD et observateurs, je ne peux pas taper plus d'une lettre. Si je tape une lettre, elle s'affiche, puis si je tape une 2ème, celle-ci la remplace ».

- Cause : la liste du champ « menu déroulant » (`DeroulantAndroid`, à partir de 20 valeurs) est une fenêtre sans focus, au-dessus du clavier. Compose la referme à chaque toucher hors d'elle (`ACTION_OUTSIDE`, `PopupLayout.onTouchEvent` de Compose UI 1.12.1), donc à chaque touche du clavier. Sa fermeture rendait au champ le libellé choisi, vide sur une nouvelle station : la lettre suivante arrivait dans un champ vide.
- Correction : un toucher hors de la liste ne fait que la refermer, le texte tapé reste, et la lettre suivante la redéroule, comme pour la recherche d'habitat et le champ espèce. Le champ reprend le libellé choisi quand il perd le focus, ou quand Retour referme la liste.
- Même défaut, même correction pour le jeu de données des détails d'un relevé OccTax. Les observateurs d'un relevé (`ObservateursAndroid`) n'étaient pas touchés : leur champ ne garde pas de libellé.
- Sous iOS, la liste est dans le formulaire (`LignesRechercheIos`), sans fenêtre à part : pas concerné.
- Test : `DeroulantAndroidTest.la_liste_refermee_par_un_toucher_ailleurs_garde_la_frappe`, sur le simulateur, où un toucher ailleurs tient lieu de touche du clavier. L'ancienne fermeture le fait échouer : « Expected <jeu>, actual <u> ».

## 42. Le champ « Serveur GeoNature » des Paramètres (13 novembre)

Demande de l'utilisateur : « dans les paramètres, ne pas afficher les champs identifiants et mot de passe avant que le champ serveur n'est pas rempli. Ce champ "URL du serveur GeoNature" doit être remplacé par "Serveur GeoNature". Il doit proposer de choisir dans la liste suivante ou entrer une URL. »

- La liste : vingt instances où l'on peut se créer un compte, ou en accès public, reprises de BiodiVisio (OtusEco, GPLv3), et les deux de l'ANA - CEN Ariège (production, puis tests), ajoutées en tête à la demande de l'utilisateur. Elle est dans `ServeursGeoNature.proposes` (module commun), dans l'ordre alphabétique de BiodiVisio. Le serveur de démonstration est en dernier.
- Le champ (`ChampServeur`) : ce qu'on y tape est l'adresse, et filtre en même temps la liste par nom ou par adresse, sans tenir compte de la casse ni des accents. Choisir un serveur met son adresse dans le champ. Toucher le champ déroule toute la liste.
- Sous Android, la liste est celle des autres listes à recherche (`PopupListeAndroid`), et chaque frappe la redéroule (§ 41). Sous iOS, elle s'affiche sous le champ, dans la page, tant que le champ a le focus ou que le chevron l'ouvre.
- L'identifiant, le mot de passe et « Tester la connexion », avec son résultat, n'apparaissent qu'une fois le serveur renseigné (`champsConnexionVisibles`). Pour le bouton, c'est une seconde demande du même jour : « le bouton "Tester la connexion" ne doit apparaitre que lorsque le serveur est renseigné, en même temps que les champs identifiant et mot de passe ». Si l'on efface le serveur, ils disparaissent. Un serveur déjà enregistré les montre d'emblée.
- Tests :
  - `ServeursGeoNatureTest` couvre le filtre et la forme des adresses (https, sans `/api` ni barre finale, sans doublon) ;
  - `IdentifiantsApresServeurTest` couvre la visibilité des champs et du bouton.
  - Deux mutations les font échouer : les champs toujours visibles, et un filtre sur le nom seul.

## 43. Personnalisation et saisie multi-taxons simplifiée (14 novembre)

Demande de l'utilisateur : ajouter dans ☰ un menu « Personnalisation », avec pour l'instant le choix entre le mode pro et le mode simplifié. En mode simplifié, dans la saisie multi-taxons, une espèce ajoutée mène à un écran proposant « Détails », « Comportement », « Photo » et « Audio ». « Détails » porte le nombre, le stade de vie et le sexe du dénombrement (sans les médias) et l'état biologique de la caractérisation ; « Comportement », le comportement de la caractérisation. L'observation doit être reconstituée correctement, et les autres champs gardent leurs valeurs par défaut.

- **Le choix du mode** : d'abord une page « Personnalisation » du menu ☰, il est passé le même jour en tête des Paramètres (voir plus bas), et la page a été retirée. C'est une carte « Mode de saisie » : Pro ou Simplifié, chacun avec une phrase d'explication. Le choix est enregistré aussitôt, dans les préférences de l'appli (`PreferencesGeoMys.modeSaisie`, clé `mode_saisie`), et non dans la configuration du serveur : ni un changement de serveur ou de compte, ni « Vider le cache » n'y touchent. Sans choix, le mode est Pro : une mise à jour ne change rien.
- **Portée** : la saisie multi-taxons seulement. La saisie mono-taxon, les Suivis et OccHab ne changent pas. Le mode est lu à l'ouverture du relevé.
- **L'écran de l'espèce** (`FicheEspeceScreen`), dans le cadre des écrans Caractérisation et Dénombrement : le nom de l'espèce en titre, son nom scientifique dessous s'il diffère. Sous « Détails » et « Comportement », ce qu'ils portent déjà (« 3 · Adulte · Mâle · Vivant », « Chant ») ; une valeur jamais choisie y montre le défaut du serveur, celle qui sera enregistrée. Chaque bouton n'apparaît que si le serveur montre ses champs : « Comportement » avec `behaviour`, « Photo » et « Audio » avec les médias (`ENABLE_MEDIAS`). L'écran n'a rien à valider : chaque volet validé et chaque média sont écrits aussitôt dans le relevé, enregistré au fil de l'eau ; ✓ et le retour ramènent au relevé.
- **Détails** (`DetailsEspeceScreen`) : nombre, stade de vie, sexe, état biologique, avec les règles des écrans d'origine (valeur de l'espèce, sinon défaut du serveur ; champs obligatoires du web). Le nombre est le minimum et le maximum du dénombrement n° 0 ; un maximum saisi en mode pro reste tant que le nombre ne change pas. Les champs additionnels obligatoires de l'occurrence et du dénombrement s'y ajoutent, puisque les écrans qui les portent ne s'ouvrent plus.
- **Comportement** : la caractérisation réduite au comportement, celle qui s'ouvre déjà pour un oiseau nicheur, titrée « Comportement ».
- **Photo et Audio** : comme les boutons du dénombrement, sur le dénombrement n° 0. « Photo » propose l'appareil photo ou la galerie, « Audio » le choix d'un fichier son : l'appli n'enregistre pas de son elle-même. Un média retiré efface sa copie locale.
- **Ouvertures d'office**, comme en mode pro : des champs additionnels obligatoires ouvrent « Détails » par-dessus l'écran de l'espèce, sinon un oiseau en période de nidification ouvre « Comportement ». La période est lue avant d'ouvrir l'écran de l'espèce.
- **La liste du relevé** : d'abord « × N » vers « Détails » et « i » vers l'écran de l'espèce ; remplacés le même jour (voir plus bas) par un seul crayon.
- **Reconstitution** (`SaisieSimplifiee`, module commun) : les champs reviennent à leur place dans l'espèce (dénombrement n° 0 et caractérisation), le reste ne bouge pas (objet et type du dénombrement, autres dénombrements, autres champs de la caractérisation). Un champ jamais saisi reste vide, et le serveur y met sa valeur par défaut, comme pour une espèce dont on n'a pas ouvert la caractérisation en mode pro.
- Tests :
  - `SaisieSimplifieeTest` (module commun) : reconstitution, maximum gardé, champs additionnels, médias, mode par défaut ;
  - `SaisieSimplifieeEcransTest` (interface) : écran ouvert à l'ajout, ouvertures d'office, mode pro inchangé, Détails jusqu'à l'observation enregistrée, médias.
  - Trois mutations les font échouer : l'écran de l'espèce non ouvert, le maximum perdu, l'état biologique non écrit.

Seconde demande du même jour : « déplace le choix du mode en haut dans l'écran paramètres. Dans le cas du mode simplifié, dans l'écran d'accueil ne mettre que le bouton "Saisie multi-taxons" renommé "Démarrer une saisie". Comme dans le mode simplifié on ne peut faire que des saisies multi-taxons, les données propres à Monitoring et OccHab ne sont plus nécessaires. Donc, si on choisit "simplifié", le chargement des données ne chargera que les données nécessaires pour la saisie multi-taxons. »

- **Paramètres** : la carte « Mode de saisie » est la première, sous le bandeau d'avertissement (`ChoixModeSaisie`). La page « Personnalisation » et son entrée du menu sont retirées : elle n'avait plus rien. En saisie simplifiée, le résumé du chargement ne compte plus les protocoles ni les stations OccHab.
- **Accueil** : en saisie simplifiée, un seul bouton, « Démarrer une saisie », qui ouvre la saisie multi-taxons ; ni mono-taxon, ni Monitoring, ni OccHab. Dans le menu, « Mes visites » et « Mes stations » ne restent que s'il y a quelque chose à envoyer, pour que rien ne reste hors d'atteinte ; c'est vrai aussi en mode pro, où elles suivaient seulement la présence des modules.
- **Chargement** : en saisie simplifiée (`SyncRunner.executer(occtaxSeul = true)`), ni Suivis (modules, schémas, objets, droits par protocole, listes de taxons des protocoles), ni données d'OccHab (jeux, habitats, configuration, défauts, stations). Restent les jeux de données, listes, observateurs, champs additionnels et configuration d'OccTax, les habitats d'OccTax (champ habitat du relevé), TaxRef pour les seules listes d'OccTax, les nomenclatures, et la détection des modules (droits de création d'OccTax). Rien n'est purgé : les caches des Suivis et d'OccHab restent sur l'appareil.
- **Retour au mode pro** : la synchro note qu'elle a chargé pour la saisie simplifiée (`GeoNatureConfig.donneesSimplifiees`). En mode pro sur de telles données, Monitoring et OccHab restent masqués à l'accueil (les listes de taxons des protocoles ne sont plus dans TaxRef), et le bandeau des Paramètres invite à recharger, sans rien bloquer : « Données chargées pour la saisie simplifiée : rechargez-les pour retrouver Monitoring et OccHab. La saisie multi-taxons reste utilisable d'ici là. » Un rechargement en mode pro les rend.
- Tests :
  - `SyncRunnerTest.synchro_simplifiee_ne_charge_que_la_saisie_multi_taxons` : aucune route des Suivis appelée, ni données d'OccHab, puis tout revient en mode pro ;
  - `ParametresGeoNatureTest.bandeau_du_mode_pro_sur_des_donnees_de_la_saisie_simplifiee` ;
  - `AccueilSimplifieTest` : accueil et menu selon le mode et les données.
  - Quatre mutations les font échouer : les Suivis chargés en saisie simplifiée, OccHab montré sur des données simplifiées, le bandeau en saisie simplifiée, « Mes visites » perdue avec des envois en attente.

Troisième remarque du même jour : « il y a un champ "Commentaire" au niveau des relevés. Mais il me semble aussi qu'il manque un champ Commentaire au niveau des obs ». En mode pro, le commentaire de l'occurrence est dans la caractérisation, sous « Avancé », à la place qu'il a sur le web (section avancée d'occurrence.component.html) : l'utilisateur l'y laisse. En mode simplifié, il manquait.

- **« Commentaire »**, cinquième bouton de l'écran de l'espèce, entre « Comportement » et « Photo », si le serveur montre `comment_occ` (montré par défaut, comme sur le web ; choix de l'utilisateur parmi « bas de Détails », « bouton » et « sur l'écran de l'espèce »). Il ouvre un écran au seul champ, sur plusieurs lignes (`CommentaireEspeceScreen`), avec la garde de sortie ; le texte s'affiche sous le bouton, sur trois lignes au plus, sinon « Aucun ».
- Il écrit le commentaire de l'occurrence (`notes`, le `comment` de l'occurrence à l'envoi), pas celui du relevé ; des espaces seuls n'en font pas un (`SaisieSimplifiee.appliquerCommentaire`).
- Tests : `SaisieSimplifieeTest.le_commentaire_va_a_l_occurrence_et_rien_d_autre` et `SaisieSimplifieeEcransTest.le_commentaire_s_ecrit_dans_l_observation_enregistree`. Un commentaire non écrit les fait échouer tous les deux.

Quatrième demande du même jour : « dans le mode simplifié, les champs présentés doivent être en adéquation avec ceux du groupe taxonomique correspondant. Ex. le champ sexe n'existe pas pour la flore. » Le web, lui, n'enlève aucun champ selon le groupe : il filtre seulement les valeurs proposées, si le serveur active `ENABLE_NOMENCLATURE_TAXONOMIC_FILTERS`. GeoMys-Android ne masquait rien non plus ; il renommait le stade de vie d'une plante en « Stade phénologique ». La règle est donc propre au mode simplifié (`SaisieSimplifiee.pertinent`) :

- le sexe et le comportement ne sont proposés que pour un animal (règne Animalia, celui de TaxRef pour l'espèce, sinon celui du groupe de la palette) : une plante ou un champignon n'a ni sexe dans « Détails », ni bouton « Comportement », ni sexe dans le résumé ;
- une nomenclature dont le serveur ne propose aucune valeur pour le taxon (filtres taxonomiques du serveur) est masquée pour lui ; sans aucune valeur en cache, le champ reste, pour dire de recharger les données ;
- en mode pro, rien ne change : tous les champs restent, comme sur le web.
- Tests : `SaisieSimplifieeTest.les_champs_suivent_le_groupe_taxonomique` et `SaisieSimplifieeEcransTest.une_plante_n_a_ni_sexe_ni_comportement` (une ortie puis un machaon dans le même relevé). Retirer l'une ou l'autre règle les fait échouer.

Cinquième demande du même jour : « en mode simplifié, il ne faut plus avoir les boutons "× 1" (dénombrement) et "i" (caractérisation). Mais il faut un bouton pour revenir à l'écran avec les boutons (propose un nom pour cet écran) ».

- L'écran à boutons s'appelle « Fiche de l'observation » : c'est son titre (et le dernier niveau du fil sous iOS), le nom de l'espèce dessous, suivi de son nom scientifique entre parenthèses s'il diffère.
- En saisie simplifiée, la ligne d'une espèce n'a plus ni « × N » ni « i » : un crayon (`ic_edit` sous Android, « square.and.pencil » sous iOS) ouvre la fiche, rouge si un champ obligatoire de « Détails » est vide ; toucher le nom l'ouvre aussi. La corbeille reste. Le mode pro garde « × N » et « i ».
- Test : `SaisieSimplifieeEcransTest.en_mode_simplifie_l_espece_ajoutee_ouvre_son_ecran` (deux espèces de suite, puis le crayon).

## 44. Changement de serveur protégé (14 novembre, audit complet M46 à M49)

L'audit complet du 14 novembre (rapport local `AUDIT-2026-11-14-complet.md`) a montré que la liste des serveurs (§ 42) faisait du changement de serveur un geste à un toucher, sans protection. L'utilisateur a répondu « vas y » à la proposition de commencer par là. Les questions de l'audit sur ce point n'étant pas tranchées, les choix ci-dessous sont les moins risqués, à revoir s'il en décide autrement.

- **Adresse (M46).** `normaliserAdresseServeur` : sans espaces autour, sans barre finale, sans le `/api` ni le `/#/…` recopiés du navigateur, schéma et hôte en minuscules. Ce qui n'est pas une adresse http ou https avec un hôte n'est jamais enregistré : « Tester la connexion » le refuse avec un message. Les adresses se comparent normalisées : une barre finale ne fait plus un autre serveur.
- **Confirmation (M46, M49).** Tester un autre serveur que celui enregistré demande d'abord « Changer de serveur ? », qui dit ce qui sera effacé et combien de saisies attendent encore d'être envoyées, faites pour l'ancien serveur. Rien n'est enregistré ni purgé avant le « oui ». Les saisies ne sont pas encore marquées de leur serveur : c'est un avertissement, pas un blocage, pour qu'un serveur qui change d'adresse reste utilisable.
- **Coche.** Une connexion modifiée mais jamais testée ne remplace plus une configuration complète : ✓ garde la connexion précédente, le dit, et ferme. En première configuration, rien ne change.
- **Mot de passe (M47).** Dès que l'hôte du champ n'est plus celui du serveur enregistré, le mot de passe relu du coffre quitte le champ ; il revient avec l'adresse enregistrée. Un mot de passe tapé pour le nouveau serveur reste. L'identifiant reste proposé.
- **TaxRef (M48).** Changer de serveur vide tout ce que la synchro a chargé, TaxRef compris. Changer de compte sur le même serveur le garde.
- Tests : `ParametresGeoNatureTest` (adresse normalisée ou refusée, barre finale, TaxRef vidé ou gardé) et `ChangementServeurTest` (recherche jamais enregistrée, coche, mot de passe, confirmation et envois en attente, même serveur retesté). Mutations : retirer la confirmation, le retrait du mot de passe, la garde de la coche ou le vidage de TaxRef fait échouer un test. La seconde garde de l'adresse, dans l'enregistrement, n'a pas de test propre : le refus de « Tester » passe avant.

## 45. Photos de la fiche de l'observation et corrections sûres (14 novembre, audit complet M50 à M54)

Suite du plan de l'audit (« continue »).

- **M50, volet validé.** « Détails », « Commentaire » et « Comportement » ne rendent plus une espèce entière, prise à leur ouverture : ils rendent ce qu'il faut écrire, appliqué à l'espèce telle qu'elle est au moment du ✓, et seulement si c'est bien la même (`vmId`). Une photo rattachée entre-temps n'est plus écrasée. Sous Android, l'import d'un média va à son terme même si l'on quitte la fiche pendant la recompression (`PORTEE_IMPORTS`, portée du processus).
- **M51, corbeille d'un média.** Retirer un média de la fiche n'efface plus sa copie locale : le balayage des médias orphelins s'en charge après 48 heures. Il n'y a toujours pas de confirmation (question 4 de l'audit).
- **M52, observation déjà envoyée.** « Photo » et « Audio » sont grisés, avec une phrase d'explication : la mise à jour d'une occurrence ne porte pas de média, la photo ne serait jamais partie.
- **M53, indicateur des données simplifiées.** Il suit ce que la synchro a fait : un chargement simplifié ne le pose que s'il n'a aucun échec ; un chargement pro ne le lève que si TaxRef et les Suivis ont réussi.
- **M54, nombre.** Dix chiffres ou plus : « Nombre trop grand », au lieu d'un 1 enregistré sans message.
- **Divers.** Le texte du mode Simplifié cite « Commentaire » ; les groupes 3 de TaxRef sont préchauffés au démarrage (reste de M40).
- Tests : cas ajoutés à `SaisieSimplifieeEcransTest` (photo arrivée pendant Détails ou Commentaire, copie locale gardée, médias figés), `SaisieSimplifieeTest` (nombre) et `SyncRunnerTest` (indicateur). Six mutations, une par correction, font chacune échouer un test.
- Non traité ici : M56 (mort du processus Android pendant la prise de photo), M55 et M58 (parcours, corbeille d'espèce), à arbitrer.

## 46. Confirmations de suppression et GPS lié à l'écran (14 novembre, audit complet M55, M58, M60)

Réponses de l'utilisateur aux questions de l'audit, le 14 novembre.

- **M58, corbeilles.** La corbeille d'une espèce du relevé (modes pro et simplifié) ouvre « Supprimer cette espèce ? » : `SaisieReleveViewModel.demanderSuppression`, `confirmerSuppression` (l'espèce est retrouvée par son `vmId`), `annulerSuppression`. La corbeille d'un média demande aussi confirmation, dans la fiche de l'observation et dans le dénombrement (`DialogueSuppressionMedia`). Les médias des Suivis ne sont pas concernés.
- **M60, GPS.** Trace éteinte, le GPS ne reste plus actif écran verrouillé ou appli quittée. Règle commune `etatSuiviGps(demande, premierPlan, trace)` (`core/.../location/SuiviGps.kt`) : le récepteur écoute si un écran de saisie le demande et que l'appli est à l'écran ou qu'une trace tourne ; le service au premier plan et sa notification ne vivent que pendant une trace. `SuiviGpsAndroid` suit le cycle de l'activité et `estEnCours` ; `LocationForegroundService` ne démarre ni n'arrête plus le récepteur. Au retour à l'écran, un point frais est demandé aussitôt. Contrepartie : pendant les premières secondes après le déverrouillage, la position connue est celle d'avant.
- **M55, parcours simplifié.** Décision : la fiche de l'observation continue de s'ouvrir à chaque espèce ajoutée. Rien n'est changé.
- **Serveur de tests de l'ANA.** Il reste dans la liste publique.
- Tests : `SuiviGpsTest`, `SaisieSimplifieeEcransTest.la_corbeille_d_une_espece_attend_sa_confirmation`. Le branchement Android du GPS (cycle de l'activité, service) n'a pas de test automatique : à vérifier sur le Samsung.

## 47. Consigne à la réouverture d'une saisie, alerte de changement de serveur (14 novembre)

Demandes de l'utilisateur après essai sur les téléphones.

- **Saisie rouverte depuis « Mes saisies ».** Sous le bandeau de la carte, dans la bulle de la consigne de positionnement : `CarteSaisie.AIDE_REPRISE` (« Touchez une observation pour l'éditer · appui long puis glisser pour la déplacer · « + » pour en ajouter »). `SaisieMultiViewModel.aideReprise` : posée si la saisie reprise a des observations, levée au premier geste (toucher ou déplacer un relevé, « + »).
- **« Changer de serveur ? » sous iOS.** La feuille d'actions coupait le message et les boutons : c'est une alerte (`DialogueAlerte`), les serveurs y sont nommés par leur hôte, et le bouton s'appelle « Changer ».
- **« Annuler ».** Les champs reviennent à la connexion enregistrée (adresse, identifiant, mot de passe) : `annulerChangementServeur`, testé dans `ChangementServeurTest`.

## 48. Le bouton « Démarrer une saisie » de l'accueil simplifié (14 novembre)

Demande de l'utilisateur : améliorer ce bouton. Seul geste de l'accueil en mode simplifié, il est plus haut que les boutons du mode pro, avec un « + » et un libellé de 18 points (`BoutonDemarrerAndroid`, `BoutonDemarrerIos`). Estompé tant que la configuration n'est pas complète, il le dit dessous (`AIDE_CONFIGURATION`), et cette ligne ouvre les Paramètres. Le mode pro ne change pas.


## 49. Changer de serveur sans rien à perdre : pas d'avertissement (15 novembre)

Demande de l'utilisateur : l'alerte « Changer de serveur ? » ne doit pas paraître quand il n'y avait pas de serveur avant. Sans adresse enregistrée elle ne paraissait déjà pas ; elle paraissait encore après une première adresse seulement testée (test raté, adresse corrigée). `ParametresViewModel.testerConnexion` ne la pose plus que si l'ancienne adresse a laissé quelque chose : des données chargées (jeux de données, listes, observateurs, taxons) ou des saisies à envoyer. Sinon le test part directement. `ChangementServeurTest` : les deux cas.

## 50. Détails du relevé en saisie simplifiée : ni ajout d'observateur, ni habitat (15 novembre)

Demande de l'utilisateur : « Dans le mode simplifié, dans le détail des relevés, ne pas permettre l'ajout d'un observateur et ne pas proposer des habitats. »

- `EtatDetailsReleve(simplifie)`, pour les détails d'un relevé et les détails communs de la carte.
- **Observateurs** (`observateursFiges`) : montrés sans liste ni croix. Le retrait est fermé avec l'ajout : retirer le seul observateur sans pouvoir le remettre bloquerait le relevé (choix à confirmer par l'utilisateur). Sans aucun observateur, ou si le serveur les demande en texte libre, le champ du mode pro reste.
- **Habitat** : le champ n'est plus montré ; l'habitat déjà porté par un relevé est gardé tel quel.
- Test : `SaisieSimplifieeEcransTest.les_details_du_releve_n_ont_ni_ajout_d_observateur_ni_habitat`. `MODES-SAISIE.md` mis à jour.

## 51. Bouton « Chant » de la fiche d'un oiseau (15 novembre)

Demande de l'utilisateur : en mode simplifié, pour les oiseaux, pouvoir indiquer facilement que l'oiseau chantait. Champ retenu avec lui : le comportement de l'occurrence (`OCC_COMPORTEMENT`), dont la liste standard de GeoNature a la valeur « Chant », `cd_nomenclature` 18 (lue sur le serveur de démonstration public). La technique d'observation « Entendu » a été écartée : elle dit comment l'oiseau a été détecté, pas qu'il chantait.

- Sur la fiche de l'observation, « ♪ Chant » à droite de « Comportement » ; un toucher pose le comportement « Chant » (le bouton devient « ✓ Chant », le résumé dit « Chant »), un second l'enlève. Un autre comportement est remplacé.
- Le bouton n'apparaît que pour un oiseau (groupe 2 INPN « Oiseaux », celui de TaxRef sinon de la palette), si le serveur montre le comportement et propose la valeur pour ce taxon. La valeur est reconnue par son code 18, sinon par son libellé sur un cache sans codes (`SaisieSimplifiee.valeurChant`).
- Rien ne change à l'envoi : c'est le comportement de l'occurrence. Le mode pro ne change pas.
- Tests : `SaisieSimplifieeTest.le_chant_est_reconnu_par_son_code_et_bascule_le_comportement`, `SaisieSimplifieeEcransTest.le_bouton_chant_d_un_oiseau_pose_et_enleve_le_comportement`.

Complément du même jour, après la question de l'utilisateur (« chant utilise la valeur Chant hors de période de nidif et Mâle chanteur en période de nidif ? ») : le serveur de l'ANA a les codes atlas des oiseaux nicheurs, dont `CA2`, « 2 - Mâle chanteur (ou cris de nidification) en période de reproduction », que le serveur de démonstration n'a pas.

- En période de nidification de l'espèce ce mois-ci (fichier embarqué `nidification_oiseaux.json`, celui de l'ouverture d'office du comportement), le bouton pose `CA2` si le serveur l'a, sinon « Chant ». Hors période, « Chant » seulement ; un serveur qui n'aurait que `CA2` n'a alors pas de bouton (`SaisieSimplifiee.idChantAPoser`).
- Le bouton est coché pour l'une ou l'autre valeur, et le second toucher enlève celle qui est portée.
- Test : `SaisieSimplifieeEcransTest.en_periode_de_nidification_le_chant_pose_l_indice_male_chanteur`.

## 52. Périodes de nidification corrigées d'après les tableaux des codes atlas (15 novembre)

Demandes de l'utilisateur : vérifier sur le net les périodes de `nidification_oiseaux.json`, puis « corrige les 7 écarts ainsi que les 63 écarts de majorité ».

- **Vérification.** Les 285 espèces ont été comparées aux tableaux de dates des codes atlas de quatre bases Faune / LPO : Isère, Côte-d'Or, Bretagne (pré-atlas des nicheurs) et Île-de-France (2025). 223 espèces sont dans au moins un tableau ; 62 (méditerranéennes, pyrénéennes, marines, nicheurs rares) dans aucun, donc non vérifiées. Aucun tableau pour l'Occitanie n'a été trouvé.
- **Règle de correction.** Un écart est retenu s'il est le même dans toutes les sources de l'espèce, dans la moitié au moins, ou de 1,5 mois ou plus dans sa seule source. La borne en écart prend le mois de la médiane des sources : début ou fin de la période principale pour une période trop courte, fin ou début de la période large pour une période trop longue.
- **Résultat.** 55 espèces corrigées. 13 écarts retenus ne changent rien au mois près. Deux corrections écartées, leur seule source ne donnant pas une période exploitable : Aigle royal (dates extrêmes constatées en Isère, de janvier à décembre) et Bernache du Canada (début au 6 mai en Isère).
- **Conséquence.** Le fichier n'est plus identique à celui de GeoMys-IOS (inventaire § 6). Il sert à l'ouverture d'office du comportement (mode pro et simplifié) et au choix de l'indice « Mâle chanteur » du bouton « Chant » (§ 51).
- Corrections (avant → après) : Alouette calandrelle (avr.–août → avr.–juil.) ; Bouscarle de Cetti (mars–août → mars–juil.) ; Bouvreuil pivoine (mai–août → mars–août) ; Bruant zizi (mai–sept. → mars–sept.) ; Bécasse des bois (févr.–juin → févr.–juil.) ; Chardonneret élégant (mai–sept. → avr.–sept.) ; Choucas des tours (mars–juin → mars–juil.) ; Chouette de Tengmalm (mars–juin → janv.–août) ; Chouette hulotte (févr.–mai → févr.–juin) ; Cincle plongeur (févr.–juin → févr.–juil.) ; Corbeau freux (févr.–mai → févr.–juin) ; Cormoran huppé (févr.–juin → févr.–août) ; Coucou gris (mai–août → avr.–août) ; Crave à bec rouge (avr.–juil. → mars–juil.) ; Cygne tuberculé (mars–juin → mars–août) ; Fauvette grisette (mai–août → mai–juil.) ; Fuligule milouin (avr.–juil. → avr.–août) ; Fulmar boréal (mars–juil. → janv.–juil.) ; Gobemouche noir (mai–août → mai–juil.) ; Goéland leucophée (mars–juil. → mars–août) ; Grand Corbeau (févr.–juin → févr.–juil.) ; Grand Cormoran (févr.–juin → févr.–août) ; Grand-duc d'Europe (janv.–mai → janv.–août) ; Grande Aigrette (avr.–août → avr.–juil.) ; Grimpereau des bois (mars–juin → févr.–juil.) ; Guillemot de Troïl (mars–juil. → janv.–juil.) ; Gélinotte des bois (avr.–juin → févr.–juin) ; Hibou des marais (avr.–juil. → mars–juil.) ; Hirondelle rustique (mai–sept. → mai–août) ; Héron cendré (févr.–juin → févr.–août) ; Lagopède alpin (mai–juil. → mars–juil.) ; Linotte mélodieuse (avr.–sept. → avr.–août) ; Marouette ponctuée (avr.–août → avr.–juil.) ; Milan noir (avr.–août → avr.–juil.) ; Moineau friquet (avr.–août → mars–août) ; Mouette rieuse (mars–juin → mars–juil.) ; Mésange bleue (avr.–juil. → mars–juil.) ; Mésange charbonnière (avr.–juil. → mars–juil.) ; Mésange huppée (mars–juin → mars–juil.) ; Mésange nonnette (avr.–juil. → mars–juil.) ; Perdrix rouge (avr.–juil. → mars–juil.) ; Petit Gravelot (avr.–août → avr.–juil.) ; Pic mar (mars–juin → févr.–juil.) ; Pic vert (mars–juin → févr.–juil.) ; Pic épeiche (avr.–juin → févr.–juin) ; Pic épeichette (avr.–juin → févr.–juil.) ; Pipit des arbres (mai–août → mai–juil.) ; Pouillot de Bonelli (mai–août → mai–juil.) ; Pouillot fitis (mai–août → mai–juil.) ; Rouge-gorge familier (mars–août → mars–juil.) ; Rousserolle turdoïde (mai–sept. → mai–août) ; Sittelle torchepot (avr.–juil. → mars–juil.) ; Sterne pierregarin (mai–août → avr.–août) ; Tourterelle turque (mars–août → févr.–août) ; Échasse blanche (avr.–août → avr.–juil.).

Complément du 15 novembre (§ 51) : « dans la fiche de l'observation, distingue le bouton "Chant" des autres boutons ». Ce n'est pas un écran à ouvrir mais une coche : il est en contour (`BoutonContour`, « ♪ Chant ») tant que le chant n'est pas noté, plein et vert (`BoutonVert`, « ✓ Chant ») une fois noté ; les autres boutons de la fiche restent pleins et bleus.

## 53. Une page de liste de taxons en échec est redemandée (15 novembre)

L'utilisateur a eu, après un rechargement, le bandeau d'une liste de taxons incomplète. Cause : la liste était abandonnée au premier échec d'une de ses pages (réseau, délai de 60 s, réponse autre que 200), sans nouvelle tentative et sans trace de la raison. Sa demande : « Retenter une page en échec deux ou trois fois avant d'abandonner la liste ».

- `GeoNatureSync.pageDeListe` : une page est demandée jusqu'à trois fois, avec 1 s puis 3 s d'attente (`delaisReprisePage`) ; la cause de chaque échec va au journal (`liste N, page P, tentative i/3 en échec (…)`). Après trois échecs, la liste est incomplète comme avant, et la saisie bloquée jusqu'au rechargement.
- Test : `ListeIncompleteTest.une_page_en_echec_passager_est_redemandee_et_la_liste_reste_complete` (deux échecs puis la page : liste complète ; trois échecs : liste incomplète, sans quatrième demande).

## 54. Dictée du champ espèce : propositions pendant la phrase, sons, délais, modèle de langue d'iOS (15 novembre)

Constat de l'utilisateur sur l'iPhone, en saisie multi-taxons : « Serin cini » dicté s'écrit « sera signé », et les serins ne sont proposés qu'« au bout d'un moment ». Demandé : les propositions pendant la dictée, des attentes plus courtes, la correction des sons, et le modèle de langue sur mesure d'iOS 17. 
- **Propositions pendant la phrase.** `EtatChampEspece.dicterPartiel` (appelé par `onPartiel` des deux saisies, à la place de `saisir`) : le texte entendu va dans le champ comme une frappe, et les espèces qui lui ressemblent par le son (`candidatsVocaux`) sont proposées aussitôt. Si le texte entendu commence des noms proposés (« Serin »), ce sont ces noms qui sont montrés, comme à la frappe. Rien n'est validé avant la fin de la phrase. Test : `ChampEspeceReglesTest.la_dictee_en_cours_propose_deja_les_especes_qui_lui_ressemblent`.
- **La dictée propose, elle ne choisit plus.** Demande du même jour, après essai : « ne pas sélectionner l'espèce même s'il n'y en a qu'une. proposer seulement ». Jusque-là, une espèce reconnue à la fin de la phrase était ajoutée au relevé (saisie multi-taxons) ou posée dans le champ (saisie mono-taxon), comme dans GeoMys-Android. `EtatChampEspece.dicter` n'a plus de retour `onReconnue` : l'espèce reconnue vient en tête de la liste déroulante, devant les espèces proches, sous la ligne « Entendu », et c'est la toucher qui la choisit. Le texte dicté ne passe plus par la recherche de la frappe (`recherche.reset()`), qui tenait pour choisi un nom dit exactement. Tests : `une_espece_reconnue_a_la_dictee_est_proposee_sans_etre_ajoutee`, `la_saisie_mono_propose_l_espece_reconnue_au_son_sans_la_poser`.
- **Délais d'iOS.** Silence de fin de phrase : 1,5 s → 1 s (`SILENCE_FIN_DE_PHRASE`). Attente du résultat final après la fermeture du micro : 2 s → 1 s (`DELAI_RESULTAT_FINAL`). Android n'est pas touché : sa reconnaissance décide seule de la fin de la phrase.
- **Sons (`PhonetiqueFr`).** Un « e » accentué en fin de mot s'entend (« signé », « huppé », « cendré » ne sont plus « signe », « huppe », « cendre ») ; un « e » devant un « t », « d » ou « z » final muet s'entend (« Martinet », « pied », « nez »), pas devant le « s » du pluriel ; « -ier » final s'entend « ié » (« Épervier »). `IndexPhonetique.ecart` : un mot de deux sons reste proche du même mot suivi d'un son, pour que « huppe » amène encore le « Vanneau huppé ». Test : `IndexPhonetiqueTest.un_e_qui_s_entend_en_fin_de_mot_n_est_pas_muet`.
- **Modèle de langue d'iOS** (iOS 17, la cible minimale de l'appli). Les `contextualStrings` sont limitées par Apple à cent expressions ; un modèle de langue sur mesure (`SFSpeechLanguageModel`) porte tous les noms. `nomsModeleDictee` : tous les noms proposables du périmètre (groupe, liste, mode), aucun au-delà de 5 000 (`MAX_NOMS_MODELE_DICTEE`). `ModeleLangueDictee` (iosMain) prépare le modèle en tâche de fond à l'ouverture de la saisie et à chaque changement de périmètre (`Dictee.preparer`), dans `Caches/modeles-dictee`, un par ensemble de noms. Les données d'entraînement (`SFCustomLanguageModelData`) n'existent qu'en Swift : `ExportModeleLangueIos` dans `iOSApp.swift`, posé dans `ModeleLangueDictee.exportateur`. Modèle prêt : l'écoute passe par la reconnaissance de l'appareil (seule à l'accepter), même en couverture. Écoute en échec avec le modèle : il est écarté jusqu'au prochain lancement et l'écoute reprend sans lui. Test : `VocabulaireDicteeTest.le_modele_de_langue_prend_tous_les_noms_ou_aucun`.
- **Non vérifié.** L'effet du modèle de langue sur la reconnaissance ne se mesure que sur l'iPhone : à comparer par l'utilisateur. La première dictée après l'ouverture d'une liste jamais vue peut se faire sans modèle, le temps de sa préparation.

## 55. Saisie simplifiée : seuls les jeux de données personnels de l'utilisateur (16 novembre)

Demande : « dans le mode simplifié, restreindre les jeux de données au jeu de données personnel de l'utilisateur connecté ». GeoNature ne marque pas un jeu comme personnel : il en crée un à l'inscription d'un compte (`create_dataset_user`, si le serveur l'a prévu), dont l'utilisateur est acteur en personne (contact principal et producteur). C'est ce critère qui est retenu, pas le nom du jeu, qu'un administrateur peut changer.

- **Chargement.** `GeoNatureDataset.acteurs` : les `id_role` de `cor_dataset_actor`, que `meta/datasets` renvoie toujours ; les acteurs qui sont des organismes ne comptent pas. Un cache d'avant cette règle n'a pas d'acteurs : rien n'est restreint jusqu'au prochain chargement, et aucun rechargement n'est imposé.
- **Règle.** `ReglesSelectionOcctax.datasetsPersonnels` : parmi les jeux proposés (actifs, OCCTAX, créables), ceux dont l'utilisateur connecté est acteur ; s'il n'y en a aucun, tous, pour ne pas bloquer la saisie.
- **Où.** Détails du relevé et détails communs (`DetailsReleveFormulaire.datasets(config, simplifie)`) et jeu de données par défaut des Paramètres. Un jeu déjà porté par un relevé est gardé.
- **Paramètres.** Le menu change avec le mode, aussitôt. Le jeu déjà choisi se juge sur tout ce que le serveur propose : changer de mode ne l'efface pas. Un jeu personnel unique est choisi d'office si rien ne l'est, écart voulu avec la règle « rien n'est choisi d'office » du mode pro.
- **Mode pro.** Inchangé.
- Tests : `GeoNatureBrowseTest.datasets_les_acteurs_en_personne_sont_retenus_pas_les_organismes`, `ReglesSelectionOcctaxTest.la_saisie_simplifiee_ne_propose_que_les_jeux_personnels_s_il_y_en_a`, `DetailsReleveFormulaireTest.en_saisie_simplifiee_le_releve_ne_propose_que_les_jeux_personnels`, `JeuxPersonnelsTest`.

## 56. Saisie simplifiée : la seule liste de taxons est celle de la saisie d'OccTax (16 novembre)

Demande : « en mode simplifié, limiter les listes possibles à "Saisie OccTax" ».

- **Règle.** `ReglesSelectionOcctax.listesSimplifiees` : la liste de la configuration d'OccTax du serveur (`OCCTAX.id_taxon_list`, « Saisie Occtax » dans les données de départ de GeoNature), sinon la liste qui porte ce nom (`NOM_LISTE_SAISIE_OCCTAX`, sans tenir compte de la casse) ; introuvable, toutes les listes restent proposées. Une liste imposée par le jeu de données l'emporte, comme en mode pro.
- **Paramètres.** Le menu change avec le mode, aussitôt. La liste déjà choisie se juge sur toutes les listes : changer de mode ne l'efface pas. Seule au menu et rien de choisi : elle est choisie d'office, sans téléchargement lancé (la synchro charge toujours la liste de la configuration d'OccTax).
- **Mode pro.** Inchangé.
- Tests : `ReglesSelectionOcctaxTest.la_saisie_simplifiee_ne_propose_que_la_liste_de_saisie_d_occtax`, `JeuxPersonnelsTest.le_mode_simplifie_ne_propose_que_la_liste_de_saisie_d_occtax_et_la_choisit`, `une_liste_deja_choisie_n_est_pas_effacee_par_le_changement_de_mode`.

## 57. Saisie simplifiée : Paramètres sans compteurs ni « Détails » (16 novembre)

Demande : « en mode simplifié, dans les paramètres ne pas afficher les compteurs : Taxons, Nomenclatures, ... Et le bouton Détails ». `ParametresScreen` : en saisie simplifiée, les lignes du résumé du cache et le bouton « Détails » (taxons par listes) ne sont pas montrés, sur Android comme sur iOS. Restent la version du référentiel et « Vider le cache ». Mode pro inchangé.

## 58. Saisie simplifiée : seul l'utilisateur connecté comme observateur par défaut (16 novembre)

Demande : « en mode simplifié, dans les paramètres ne mettre que l'utilisateur connecté comme observateur par défaut possible ». `ReglesSelectionOcctax.observateursSimplifies` : le menu « Observateur par défaut » des Paramètres ne propose que l'utilisateur connecté ; s'il est inconnu, tous restent proposés. Un autre observateur déjà choisi se juge sur tous ceux du serveur et reste en place : changer de mode ne l'efface pas. Mode pro inchangé. Tests : `JeuxPersonnelsTest.le_mode_simplifie_ne_propose_que_l_utilisateur_connecte_comme_observateur`, `un_observateur_deja_choisi_n_est_pas_efface_par_le_changement_de_mode`.

## 59. Saisie simplifiée : la fiche de l'observation porte tous ses champs, nombre min et max (16 novembre)

Demande : « dans la fiche de l'observation remplace les boutons en affichant directement tous les champs présents dans chacun des boutons. Pour le nombre, remet min et max ».

- **Un seul formulaire.** `FicheEspeceScreen` montre, dans l'ordre : nombre min et nombre max (`Compteur`, comme à l'écran Dénombrement), stade de vie, sexe, état biologique, champs additionnels obligatoires, comportement et son bouton « Chant », commentaire, « Photo » et « Audio ». Les écrans `DetailsEspeceScreen`, `DetailsEspeceViewModel` et `CommentaireEspeceScreen`, leurs routes (`RouteDetailsEspece`, `RouteCommentaireEspece`), `VoletEspece` et le paramètre `simplifie` de `RouteCaracterisation` sont retirés.
- **✓ et retour.** La fiche n'écrivait rien elle-même ; elle a maintenant un ✓ qui contrôle (`SaisieSimplifiee.refusEffectifs`, nomenclatures et champs additionnels obligatoires) et écrit dans l'espèce telle qu'elle est à ce moment (M50), et une garde de sortie « Fiche non enregistrée ». Une fiche validée sans changement n'écrit rien : les champs jamais saisis restent vides, le serveur y met ses défauts. Un média reste écrit aussitôt.
- **Nombre min et max.** La règle « un seul nombre » du mode simplifié disparaît. `SaisieSimplifiee.appliquerDetails(…, max)` ; le max suit le min tant qu'il n'est pas saisi à part (`maxApresMin`). Si le serveur ne montre qu'un des deux nombres, l'autre garde l'ancienne règle.
- **Chant.** Le bouton n'écrit plus dans le relevé : il choisit la valeur dans le champ « Comportement » de la fiche, ou l'en retire pour revenir au défaut du serveur (`SaisieSimplifiee.comportementApresChant`), et le ✓ l'écrit.
- **Après l'ajout d'une espèce.** Plus rien ne s'ouvre par-dessus la fiche (ni « Détails » pour un champ obligatoire, ni « Comportement » pour un oiseau nicheur) : tout y est.
- Tests : `SaisieSimplifieeEcransTest.la_fiche_porte_tous_les_champs_et_les_ecrit_a_sa_validation`, `un_maximum_sous_le_minimum_est_refuse_et_une_fiche_intacte_n_ecrit_rien`, `un_champ_obligatoire_n_ouvre_rien_d_autre_que_la_fiche_qui_le_porte`, tests du chant adaptés ; `SaisieSimplifieeTest.les_nombres_min_et_max_sont_des_entiers_requis`, `la_fiche_ecrit_le_minimum_le_maximum_et_le_comportement`.

## 60. Mode pro : la fiche de l'observation réunit Dénombrement et Caractérisation, crayon sur chaque ligne (16 novembre)

Demande, après la fiche du mode simplifié (§ 59) : « fait la même chose pour le mode pro. et du coup remplace les boutons + et i sur chaque ligne d'une espèce par le crayon comme pour le mode simplifié ».

- **Une fiche.** `FicheProScreen` (titre « Fiche de l'observation », nom de l'espèce dessous) montre les dénombrements (`ContenuDenombrement`, avec « Ajouter un dénombrement » et les médias), puis, sous le titre « Caractérisation », tous les champs de la caractérisation (`ContenuCaracterisation`, section « Avancé » comprise). Les contenus sont extraits des écrans `DenombrementScreen` et `CaracterisationScreen`, qui restent pour la saisie mono-taxon ; les règles sont celles de `DenombrementViewModel` et `CaracterisationViewModel`, inchangées.
- **✓.** `validerFichePro` : la caractérisation est contrôlée d'abord, puis les dénombrements (qui effacent à leur validation les fichiers des médias retirés) ; l'espèce écrite est la caractérisée avec ses dénombrements. Garde de sortie « Fiche non enregistrée » si l'un des deux a changé.
- **La ligne d'une espèce.** Le crayon (et le nom) ouvre la fiche, comme en mode simplifié ; « × N » et « i » sont retirés (`CompteurAndroid`, `PastilleIos`). Le crayon est rouge si un champ obligatoire est vide. **Ce qui disparaît** : le nombre n'est plus lisible dans la liste du relevé. Écart voulu avec GeoMys-Android et GeoMys-IOS.
- **Ouvertures d'office.** Comme avant, rien ne s'ouvre après l'ajout d'une espèce, sauf : un champ additionnel obligatoire à remplir, qui ouvre la fiche (c'était Caractérisation ou Dénombrement) ; un oiseau en période de nidification, qui ouvre la fiche avec la section « Avancé » dépliée, pour que le comportement soit sous les yeux (c'était la caractérisation réduite au comportement). `EvenementReleve.FicheEspece(index, nidification)`, `RouteFicheEspece(index, nidification)` ; les événements `Caracterisation` et `Denombrement` du relevé sont retirés, `RouteCaracterisation` et `RouteDenombrement` ne servent plus qu'à la saisie mono-taxon.
- **Saisie mono-taxon.** Inchangée : ses boutons « Caractérisation » et « Dénombrement » ouvrent toujours les deux écrans.
- Tests : `SaisieSimplifieeEcransTest.en_mode_pro_la_fiche_reunit_denombrement_et_caracterisation`, `ChampEspeceReglesTest` adapté.

## 61. Le groupe taxonomique choisi est gardé au retour de la fiche (16 novembre)

Signalé par l'utilisateur : « quand je choisis un groupe taxo, par exemple mammifères, il n'est pas conservé pour l'obs suivante ». Cause : au retour d'un sous-écran, `SaisieReleveViewModel.afficher` ramenait la palette au groupe de la première espèce du relevé (`replacerGroupe`, repris de GeoMys-Android). Sans effet tant qu'on restait sur le relevé, cela défaisait le choix à chaque espèce depuis que la fiche s'ouvre après chacune (mode simplifié). Le remplacement est retiré : la palette garde le groupe choisi, qui reste mémorisé pour le relevé suivant. Un relevé rouvert s'ouvre toujours sur le groupe de sa première espèce. Test : `ChampEspeceReglesTest.le_groupe_choisi_est_garde_au_retour_de_la_fiche`.

## 62. Mode pro : la fiche de l'observation s'ouvre à chaque espèce (16 novembre)

Demande, après essai de la fiche du mode pro (§ 60) : « dans le mode pro, la fiche de l'observation doit s'ouvrir automatiquement à chaque saisie d'espèce comme pour le mode simplifié ». `SaisieReleveViewModel.ouvrirFicheApresAjout` vaut pour les deux modes : chaque espèce ajoutée ouvre sa fiche. En mode pro, pour un oiseau en période de nidification, elle s'ouvre toujours avec la section « Avancé » dépliée. **Ce qui change pour le terrain** : on ne reste plus sur le relevé pour enchaîner les espèces, il faut valider (ou quitter) la fiche entre deux ; écart voulu avec GeoMys-Android. Tests : `SaisieSimplifieeEcransTest.en_mode_pro_la_fiche_reunit_denombrement_et_caracterisation`, `ChampEspeceReglesTest` (inchangé, la fiche s'ouvre).

## 63. Serveur injoignable : le chargement des listes de taxons s'arrête tout de suite (16 novembre)

Constat sur le Samsung, serveur de l'ANA arrêté : « Charger les données » durait six minutes. Chaque page de liste attendait le délai de connexion (30 s), était redemandée trois fois (§ 53), et cela pour chacune des dix listes.

- `GeoNatureSync.sansReponseDAffilee` compte les demandes de pages restées sans aucune réponse (connexion impossible, délai dépassé), toutes listes confondues ; une réponse du serveur, même en erreur, remet le compte à zéro. À trois d'affilée (`SANS_REPONSE_AVANT_ABANDON`), le serveur est tenu pour injoignable : plus aucune page n'est demandée ni redemandée, et les listes restantes sont abandonnées.
- Le résumé du chargement le dit : « Le serveur ne répond plus : le chargement des listes de taxons a été arrêté. Réessayez plus tard. » (`SERVEUR_INJOIGNABLE`). Le cache des taxons déjà sur le téléphone n'est pas touché quand rien n'a été reçu, comme avant.
- Les reprises d'une page isolée en échec (§ 53) restent : un accroc du réseau au milieu d'une liste ne l'interrompt pas.
- Test : `ListeIncompleteTest.un_serveur_injoignable_arrete_le_chargement_des_listes`.
- **Sonde au début du chargement.** Après un premier essai sur le Samsung, le chargement ne s'arrêtait toujours pas : les listes de taxons étaient bien abandonnées en 30 s, mais les autres étapes (jeux de données, nomenclatures, etc.) attendaient chacune leur propre délai, avant et après. `SyncRunner.executer` commence donc par `GeoNatureBrowse.serveurRepond` (route publique `gn_commons/config`, délai de 8 s) : sans aucune réponse, le chargement n'est pas lancé, rien n'est touché sur le téléphone, et le résumé dit « Le serveur ne répond pas : le chargement n'a pas été lancé. Les données déjà sur le téléphone sont conservées. Réessayez plus tard. » (`SyncRunner.SERVEUR_INJOIGNABLE`). Une réponse, même en erreur, laisse le chargement se faire. Un serveur qui tombe en cours de chargement fait encore attendre les étapes restantes. Tests : `SyncRunnerTest.synchro_simplifiee_ne_charge_que_la_saisie_multi_taxons` (une seule demande, la sonde), et les deux tests « hors ligne » adaptés (le réseau y tombe juste après la sonde).
- À surveiller : `SyncRunnerTest.synchro_simplifiee_ne_charge_que_la_saisie_multi_taxons` a échoué une fois pendant ce travail (cache des jeux de données vide), puis réussi deux fois de suite sans changement ; cause non cherchée.

Le même jour, dans les Paramètres, l'explication du mode simplifié devient « Saisie multi-taxons seulement, allégée. » (demande de l'utilisateur ; elle détaillait les boutons de la fiche, disparus au § 59).

## 64. La fiche de l'observation se valide par un bouton flottant en bas, dans les deux modes (17 novembre)

Demande de l'utilisateur : dans la fiche de l'observation du mode simplifié, plus de coche verte en haut à droite, mais un bouton flottant en bas au milieu.

- `EcranFormulaireEspece(…, valideEnBas)` : à `true`, la coche du coin disparaît (le titre reprend toute la largeur) et `BoutonValiderFlottant` (la même coche, ronde, 56 dp, en relief, à 16 dp du bas) est posé en bas au milieu, au-dessus du clavier. 80 dp sont laissés sous le dernier champ pour qu'il défile au-dessus du bouton.
- `FicheEspeceScreen` (mode simplifié) le demande, puis `FicheProScreen` (mode pro), à la demande de l'utilisateur le même jour. La saisie mono-taxon (Dénombrement, Caractérisation) et les détails du relevé gardent la coche en haut à droite.
- **Écran des espèces et détails, même jour** (mode simplifié d'abord, puis mode pro, à la demande) : l'écran des espèces du relevé (`SaisieReleveScreen`, ✓ « Terminer le relevé ») et les détails du relevé ou communs (`EcranDetailsReleve(…, valideEnBas = true)` → `FormulaireEnEcranPlein`) prennent le même bouton flottant, dans les deux modes. La saisie mono-taxon garde la coche en haut à droite sur tous ses écrans, détails compris (`valideEnBas = false`) ; les détails d'une station OccHab aussi.
- **iPhone : le bouton sous les champs, pas dessus.** Signalé le jour même : sur la fiche, un toucher sur le bouton flottant ouvrait la liste déroulante qui passait dessous. Une liste déroulante d'iOS est un bouton d'UIKit placé au-dessus du canevas de Compose (`MenuSysteme`, `placedAsOverlay`) : il prend le toucher de tout ce que Compose dessine sur lui. Dans `EcranFormulaireEspece`, sous iOS, le bouton est donc posé sous la zone qui défile (fiche et détails), qui s'arrête au-dessus de lui ; sous Android il reste flottant. Même risque ailleurs, non corrigé : tout ce que Compose dessine sur une liste déroulante d'iOS (voir la réponse à l'utilisateur).
- **Samsung : retour à la carte depuis la fiche.** Signalé le jour même, cause non reproduite. Hypothèse : « Terminer le relevé » est désormais au même endroit que le ✓ de la fiche, et un second toucher au retour termine le relevé. Deux gardes : `SaisieReleveScreen` n'écoute « Terminer le relevé » que 700 ms après son affichage (`DELAI_AVANT_TERMINER`) ; en mode pro, `onValide` de la fiche ne dépile que si la fiche est encore l'écran courant.
- **Même placement sous Android** (demande du même jour) : sur les deux systèmes et sur les trois écrans, le bouton n'est plus flottant sur le contenu ; la zone qui défile s'arrête 80 dp au-dessus du bas (`PLACE_BOUTON_FLOTTANT`) et le bouton occupe cette bande, au milieu.
- **Saisie mono-taxon** (demande du même jour) : Caractérisation, Dénombrement et détails prennent le même bouton du bas. Seuls les détails d'une station OccHab gardent la coche en haut à droite. Ce point remplace ce qui est dit plus haut de la saisie mono-taxon.
- À surveiller : `ChangementServeurTest.une_recherche_dans_la_liste_n_est_jamais_enregistree_comme_serveur` a échoué une fois, puis réussi trois fois de suite sans changement.
- `MODES-SAISIE.md` et `.html` mis à jour.

## 65. Mode simplifié : le comportement et « Chant » sous les nombres (18 novembre)

Demande de l'utilisateur : sur la fiche de l'observation, le champ « Comportement » et le bouton « Chant » remontent juste sous « Nombre min » et « Nombre max », avant le stade de vie, le sexe et l'état biologique (`FicheEspeceScreen`). Seul l'ordre d'affichage change. La fiche du mode pro garde l'ordre du web (comportement sous « Plus de champs »).

Les deux points laissés ouverts au § 64 sont vérifiés par l'utilisateur le 17 novembre : plus de retour involontaire à la carte sous Android, et pas de toucher détourné par les listes de suggestions sous iOS.

Le même jour, « Nombre max » est replié par défaut sur cette fiche (demande de l'utilisateur, pour un champ nombre plus discret) : un seul champ « Nombre » sur la moitié de la largeur, et le lien « ＋ Nombre max » (`DEPLIER_MAX`) à sa droite, qui déplie le max ; « Nombre » se lit alors « Nombre min ». `FicheEspeceViewModel.maxDeplie` : déplié d'office si le max diffère du min, ou si le serveur ne montre pas le min. Replié, le max suit le min, et il part comme avant.

Le même jour encore, « Sexe » passe au-dessus de « Stade de vie » sur cette fiche (`SaisieSimplifiee.DETAILS_DENOMBREMENT`). Ordre de la fiche simplifiée : nombre, comportement et « Chant », sexe, stade de vie, état biologique, champs additionnels obligatoires, commentaire, photo et audio.

## 66. Mode simplifié : la technique d'observation sur la fiche, nommée « Type d'observation » (18 novembre)

Demande de l'utilisateur : ajouter « Technique d'observation » sous « Stade de vie » sur la fiche du mode simplifié, sous le libellé « Type d'observation ». Le nom de GeoNature reste « Technique d'observation » : seul le libellé de cette fiche change.

- `SaisieSimplifiee.DETAILS_OCCURRENCE` = `METH_OBS` (`obs_tech`) puis `ETA_BIO` ; `FICHE_OCCURRENCE` le reprend, donc la valeur est écrite par `appliquerDetails`. Ordre de la fiche : nombre, comportement et « Chant », sexe, stade de vie, type d'observation, état biologique, etc.
- `FicheEspeceViewModel.champs` donne au champ le libellé `LIBELLE_TYPE_OBSERVATION` ; vide, le refus est `MANQUE_TYPE_OBSERVATION` (« Veuillez indiquer le type d'observation ») au lieu du message du web. Le registre (`OcctaxFieldsConfig`), le mode pro et la saisie mono-taxon gardent « Technique d'observation ».
- Comme sur le web, le champ est obligatoire : il s'ouvre sur le défaut du serveur. Avant, jamais montré, il partait vide et le serveur y mettait ce même défaut. Une fiche validée sans rien changer n'écrit toujours rien.
- Tests de `SaisieSimplifieeEcransTest` adaptés (ordre des champs, `METH_OBS` dans les jeux d'essai, valeur écrite).

## 67. Mode pro : objet et type du dénombrement, technique d'observation et état biologique sur deux colonnes (19 novembre)

Demande de l'utilisateur. `ChampsNomenclatureEnColonnes` (`EcranFormulaireEspece.kt`) pose les champs deux par ligne, alignés par le bas ; un champ seul garde toute la largeur (serveur qui n'en montre qu'un). Il sert à `ContenuDenombrement` (objet et type, dans chaque dénombrement) et à `ContenuCaracterisation` (technique d'observation et état biologique) : la fiche de l'observation du mode pro, et les écrans Dénombrement et Caractérisation de la saisie mono-taxon, qui partagent ces contenus. Ordre, valeurs et contrôles inchangés. La fiche du mode simplifié n'est pas touchée.

Le même jour, le stade de vie et le sexe (`champsApresEffectifs`) passent aussi sur deux colonnes, dans chaque dénombrement.

## 68. Mode pro : comportement et statut biologique en tête, technique d'observation et état biologique avant les dénombrements (19 novembre)

Demande de l'utilisateur. **Écart voulu avec le web**, qui range le comportement et le statut biologique sous « Plus de champs » et place la caractérisation après les dénombrements. Rien d'autre ne change (valeurs, contrôles, envoi).

- `FormulairesEspece.OCC_EN_TETE` (`OCC_COMPORTEMENT`, `STATUT_BIO`) ; `CaracterisationViewModel.enTete` les sort de `avances`.
- `EnTeteCaracterisation` : première ligne, comportement et statut biologique ; deuxième ligne, technique d'observation et état biologique (deux colonnes, § 67). `SuiteCaracterisation` : la section « Avancé » et les champs additionnels. `ContenuCaracterisation` = les deux, pour l'écran Caractérisation de la saisie mono-taxon.
- `FicheProScreen` : en-tête, puis dénombrements, puis le titre « Caractérisation » et la suite s'il reste quelque chose à y montrer.
- Oiseau nicheur : la fiche n'ouvre plus « Avancé » d'office (`RouteFicheEspece.nidification` ne sert plus), le comportement étant en tête.
- Interprétation de « sur la première ligne » retenue : la première ligne de la fiche. À inverser avec la ligne technique / état biologique si l'utilisateur l'entendait autrement.

## 69. Déplier « Avancé » amène la section en haut de l'écran (19 novembre)

Demande de l'utilisateur. Dans `SuiteCaracterisation`, un toucher qui déplie « Avancé » fait défiler l'écran pour que le titre de la section arrive en haut (`BringIntoViewRequester` sur le titre, avec une zone demandée haute comme la fenêtre, 8 dp de marge au-dessus). Replier ne fait rien défiler, pas plus qu'une section ouverte d'office par la configuration du serveur. Vaut pour la fiche de l'observation du mode pro et pour l'écran Caractérisation de la saisie mono-taxon. Quand il y a trop peu de champs sous le titre pour remplir l'écran, le défilement s'arrête en bas du formulaire.

Le même jour, à la demande de l'utilisateur : le titre « Caractérisation » disparaît de la fiche de l'observation du mode pro, et la section « Avancé » se nomme « Plus de détails » (`LIBELLE_AVANCE`), en 14 sp, la taille qu'avait ce titre. Le nouveau nom vaut aussi pour l'écran Caractérisation de la saisie mono-taxon. Dans le code et ce journal, « Avancé » désigne toujours cette section.

## 70. Fiches d'observation : plus de croix rouge sur les listes (19 novembre)

Demande de l'utilisateur : supprimer les croix rouges qui réinitialisent les champs, dans les fiches d'observation seulement. **Écart voulu avec le web**, dont les listes de nomenclature portent une croix.

- `ChampNomenclatureVue(…, effacable = true)` : sans `effacable`, pas de `onEffacer`, donc pas de croix. La fiche du mode simplifié, la fiche du mode pro et les écrans Caractérisation et Dénombrement de la saisie mono-taxon passent `effacable = false` (`ChampsNomenclatureEnColonnes` aussi).
- Ce qui disparaît : sur ces écrans, un choix fait dans une liste de nomenclature se change mais ne se vide plus.
- Inchangés : les détails du relevé (type de regroupement, etc.), les champs additionnels, y compris ceux des fiches, OccHab et les Suivis gardent leur croix.

## 71. Détails du relevé : plus de croix sur le jeu de données (20 novembre)

Demande de l'utilisateur. **Écart voulu avec le web**, dont le champ jeu de données d'OccTax se vide par sa croix (`pnx-datasets`, `clearable` vrai par défaut).

- `EcranDetailsReleve` ne passe plus de `onEffacer` à `DeroulantAndroid` ni à `LignesRechercheIos` ; `EtatDetailsReleve.effacerDataset` est retiré. Le jeu se change toujours en touchant le champ (liste ou champ à filtre), dans les deux modes, en saisie multi-taxons comme mono-taxon, et pour les détails communs (bouton « i » de la carte).
- Ce qui disparaît : vider le jeu de données choisi. Un relevé peut encore s'ouvrir sans jeu (aucun par défaut) : la barre rouge et le refus « Choisissez un jeu de données » restent. Test `le_jeu_de_donnees_efface_bloque_comme_sur_le_web` devenu `sans_jeu_de_donnees_le_releve_est_refuse_comme_sur_le_web`.
- Inchangés : les autres croix des détails du relevé (type de regroupement, observateurs, etc.), les détails de station OccHab et les Suivis gardent leur croix sur le jeu de données.

## 72. Fiche de l'observation : le titre en dernier niveau du bandeau sous Android aussi (20 novembre)

Demande de l'utilisateur : sur le Galaxy A12, le bandeau de navigation de la fiche s'arrêtait à « 🏠 › Saisie multi-taxons », sans « Fiche de l'observation ». Sous iOS, le bandeau a toujours fini par le titre de l'écran (`titreIos`, comme le `FilAriane` de GeoMys-IOS) ; sous Android, il ne portait que le type de saisie, comme `appliquerBandeauNavigation` de GeoMys-Android. Aucun chemin Android n'ajoutait le titre : un autre Samsung qui, d'après l'utilisateur, montrait les trois niveaux avec la même version reste inexpliqué.

- `BandeauNavigation(…, titreAndroid)` : le dernier niveau sous Android ; `EcranFormulaireEspece(…, titreDansBandeau)` le lui passe. Les fiches des deux modes (`FicheEspeceScreen`, `FicheProScreen`) le demandent : « 🏠 › Saisie multi-taxons › Fiche de l'observation » sous Android comme sous iOS. Le titre affiché sous le bandeau ne change pas.
- Les autres écrans gardent sous Android le bandeau à deux niveaux (relevé, détails du relevé, liste des observations, Caractérisation et Dénombrement de la saisie mono-taxon, détails d'une station OccHab).

## 73. Fiche du mode simplifié : sexe, stade de vie, type d'observation et état biologique sur deux colonnes (20 novembre)

Demande de l'utilisateur : « dans le mode simplifié, mets également les champs Sexe, Stade de vie, Type d'observation et État biologique sur 2 colonnes », comme la fiche du mode pro depuis le 19 novembre (§ 67, `ChampsNomenclatureEnColonnes`).

- `FicheEspeceScreen` passe `champsDetails` (sexe, stade de vie, type d'observation, état biologique : ceux que le serveur montre et qui ont un sens pour le groupe) à `ChampsNomenclatureEnColonnes`, sans croix comme avant. Deux par ligne : sexe et stade de vie, puis type d'observation et état biologique.
- Un champ absent décale les suivants, comme en mode pro : pour une plante (pas de sexe), stade de vie et type d'observation, puis l'état biologique sur toute la largeur. Le comportement et « Chant » restent sur toute la largeur, sous les nombres.
- Rien ne change dans le ViewModel ni dans l'ordre des champs ; `MODES-SAISIE.md` et `MODES-SAISIE.html` le disent.

## 74. Fiche de l'observation : titre « Observation : » et le nom français de l'espèce (20 novembre)

Demande de l'utilisateur : « remplace le titre par "Observation : " suivi sur la même ligne du nom français seul, ou si pas de nom français, le nom latin ». Dans les deux modes, la fiche était titrée « Fiche de l'observation », avec dessous, en italique, le nom de l'espèce et son nom scientifique entre parenthèses.

- `titreFicheObservation(nom)` = « Observation : nom », sans sous-titre. Le nom vient de `SaisieReleveViewModel.nomFrancaisOuLatin` : le nom choisi s'il n'est pas le nom scientifique de l'espèce (un nom français) ; choisie par son nom latin (interrupteur « noms scientifiques »), l'espèce prend le premier de ses noms français dans TaxRef, son nom usuel ; sans nom français, son nom latin.
- Le premier nom français vient de `vernsParCdNom` (ordre de TaxRef), que `EtatChampEspece` lit avec les entrées, hors du fil de l'interface (`nomsFrancais`, la map déjà en mémoire) : le cache principal, une `HashMap`, ne garde pas l'ordre des noms, et relire l'index sur le fil de l'interface pouvait figer l'écran. Tant que ces noms ne sont pas lus, le titre porte le nom choisi, puis suit (état lu à la composition, plus de `remember`).
- Le bandeau garde « 🏠 › Saisie multi-taxons › Fiche de l'observation » (§ 72) : `EcranFormulaireEspece(…, titreBandeau)` remplace `titreDansBandeau` et sépare le dernier niveau du bandeau du titre. Le crayon de la liste garde son libellé « Fiche de l'observation ».
- Ce qui disparaît : le nom scientifique sous le titre de la fiche. Il reste sous l'espèce dans la liste du relevé (`nomScientifiqueSous`).
- Test `le_titre_de_la_fiche_porte_le_nom_francais_sinon_le_latin` (nom français choisi, nom latin choisi d'une espèce qui a un nom français, espèce sans nom français).

## 75. Une nouvelle installation démarre en mode simplifié (20 novembre)

Demande de l'utilisateur : « mets le mode simplifié par défaut lors d'une nouvelle installation ». Jusqu'ici, `PreferencesGeoMys.modeSaisie` valait `PRO` tant que rien n'était choisi (§ 43), pour qu'une mise à jour ne change rien. Changer ce défaut aurait fait passer en simplifié, à la mise à jour, tous ceux qui n'avaient jamais touché au choix.

- `PreferencesGeoMys.fixerModeInitial(dejaUtilisee)` : si aucun mode n'est enregistré, enregistre `SIMPLIFIE`, ou `PRO` pour une appli déjà utilisée. Un mode enregistré, même illisible, ne bouge pas. Le défaut de la lecture reste `PRO` (tests).
- `ServicesGeoNature.fixerModeSaisieInitial()` : « déjà utilisée » = une adresse de serveur enregistrée (`gn_url`), que seul le choix d'un serveur écrit et que « Vider le cache » garde ; GeoMys-Android l'enregistrait sous le même nom, relu sur place. Appelée par les fabriques `servicesGeoNature` d'Android et d'iOS, juste après la construction des services, avant toute lecture du mode ; pas dans le constructeur, pour que les tests partent toujours du mode pro.
- Une nouvelle installation charge donc d'abord les données de la saisie simplifiée (OccTax seulement) ; passer en pro affiche le bandeau qui invite à recharger (§ 43, « Retour au mode pro »).
- Test `au_demarrage_une_nouvelle_installation_passe_en_mode_simplifie` (installation neuve, redémarrage avec un serveur, mise à jour d'une appli configurée, mode déjà choisi).

## 76. Liste des serveurs : deux retirés, un renommé, le serveur de tests de l'ANA réservé aux versions de test (20 novembre)

Demande de l'utilisateur, après la première publication de la 2.2.0 (build 222) : retirer deux serveurs de la liste du champ « Serveur GeoNature » (§ 42), en renommer un, et ne garder le serveur de tests de l'ANA que pour les tests : il ne doit pas apparaître dans les releases.

- **La liste** (`ServeursGeoNature.tous`) : deux serveurs repris de BiodiVisio en moins ; le serveur renommé est rangé à sa place alphabétique. Elle compte vingt serveurs, dix-neuf dans une release.
- **Serveur de tests** : `ServeurGeoNature.testsSeulement` le marque. `ServeursGeoNature.proposes(versionDeTest)` l'écarte hors version de test, comme `filtrer(saisie, versionDeTest)`, dont le défaut est celui d'une release.
- **Version de test** : `InfosApp.versionDeTest`, donné par le point d'entrée de chaque plateforme. Sous Android, c'est `BuildConfig.ESSAIS` : vrai en debug et en mesure, faux en release, comme pour les paramètres de lancement des essais. Sous iOS, c'est `Platform.isDebugBinary` : le framework Kotlin est construit en debug pour la configuration Debug de Xcode. `NavigationGeoMys` le passe à `ParametresScreen`, qui le passe à `ChampServeur`.
- **Adresse déjà enregistrée** : elle ne change pas. Une release déjà réglée sur le serveur de tests le garde ; il n'est seulement plus proposé dans la liste.
- **Publication** : à la demande de l'utilisateur, la 2.2.0 est republiée le même jour en build 223 avec cette liste. La build 222, publiée plus tôt, proposait encore l'ancienne.
- Tests : `ServeursGeoNatureTest.le_serveur_de_tests_n_est_propose_que_dans_une_version_de_test` (marque, liste d'une release, filtre par défaut, filtre d'une version de test) et `le_serveur_renomme_suit_l_ordre_alphabetique` ; les autres cas suivent la nouvelle liste.

## 77. Mes saisies : plus de nombre de points, la distance seulement avec une trace GPS (23 novembre)

Demande de l'utilisateur, qui demandait à quoi correspondait le nombre de points d'une ligne de « Mes saisies » (ceux de la trace GPS) : « Supprime cette information. De plus pour un relevé, si il n'y a pas enregistrement d'une trace gps, ne met pas l'info sur le nb de mètres ». **Écart voulu avec GeoMys-Android**, dont la ligne (`item_sortie.xml`) portait toujours la distance, le nombre d'observations et le nombre de points.

- `MesSaisies.distanceLigne(sortie)` : « 1250 m » pour une saisie qui a une trace GPS (au moins un point), sinon null. Sans trace, `LigneSortie` n'affiche plus que le nombre d'observations. Vaut pour Android et iOS, dans les deux modes.
- Ce qui disparaît : le nombre de points de la trace (« 12 pts ») sur chaque ligne, et le « 0 m » des saisies sans trace. Une trace d'un seul point garde « 0 m ».
- Inchangés : la trace elle-même, dessinée sur la carte du détail de la saisie et incluse dans l'export GPX ; la distance de la carte de saisie, qui ne s'affiche que pendant une trace.
- Test `MesSaisiesTest.la_distance_n_est_affichee_qu_avec_une_trace_gps` (trace, trace d'un seul point, saisie sans trace, distance sans trace).

## 78. Saisie mono-taxon : une observation touchée s'édite dans sa fiche ou se supprime (24 novembre)

Demande de l'utilisateur : « si on clique sur une obs, ça ouvre un popup pour pouvoir soit supprimer cette obs soit éditer en ouvrant directement l'écran de la fiche de cette obs ». Jusqu'ici, un marqueur touché listait les observations à 30 m (« N obs. ici — appuyer pour modifier »), et en choisir une ouvrait l'écran du relevé, d'où le crayon menait à la fiche. **Écart voulu avec GeoMys-Android et GeoMys-IOS**, qui listaient les observations proches.

- **Le popup** : l'alerte d'un relevé de la carte multi-taxons (AlertDialog d'AppCompat sous Android, alerte système sous iOS). Titre : l'espèce ; message : « Enregistrée à 08:12 · 3 individus », l'heure de l'enregistrement distinguant les points de la série, puis les notes (`SaisieMono.optionsObservation`). L'heure n'est pas dans le titre, qu'Android coupe à une ligne. Boutons « Supprimer », « Éditer », « Fermer » ; un « Relevé sans espèce » (relevé d'absence fait par l'écran du relevé) n'a pas de fiche, donc pas d'« Éditer ».
- **Plusieurs observations au même point** (à 1 m au plus, `SaisieMono.observationsAuPoint`) : plusieurs « + » sur une même position GPS, qui ne change pas à l'arrêt, ou au centre de la carte sans GPS. Leurs marqueurs se recouvrent exactement : seul celui du dessus reçoit le toucher, et zoomer ne les sépare pas. On choisit d'abord laquelle dans la liste d'avant (« 3 obs. à ce point »), puis son popup s'ouvre. Ailleurs, le popup s'ouvre aussitôt.
- **Éditer** : `EvenementSaisieMono.OuvrirFiche`. La navigation empile `RouteReleve(…, ficheSeule = true)` puis `RouteFicheEspece(rang)` : le relevé de l'observation porte sa fiche (le ViewModel que lit la fiche) sans se montrer. La coche enregistre la fiche (`ReleveEnCours.modifier`, qui réécrit aussitôt l'observation) et, comme le retour, dépile la fiche et son relevé : on revient sur la carte. Revenu au premier plan sans sa fiche (observation introuvable), ce relevé porteur s'efface de lui-même. Vaut pour la fiche des deux modes : une saisie mono-taxon reprise depuis « Mes saisies » peut s'ouvrir en mode simplifié.
- **Éditer passe par le relevé de l'observation** (`SaisieMono.ficheAOuvrir`) : une observation à laquelle l'écran du relevé a ajouté une espèce s'ouvre par ce relevé, à son rang. Ouverte seule (par son id), elle remplaçait le relevé entier, et l'autre espèce disparaissait sans message ; défaut antérieur, que la liste à 30 m atteignait déjà.
- **Supprimer** : une confirmation d'abord, comme la corbeille d'une espèce du relevé (audit du 14 novembre, M58 : un doigt décalé touche l'autre bouton). « Supprimer l'observation ? » (une ligne sous Android), « « Machaon », enregistrée à 08:12, sera supprimée avec ce qui a été saisi pour elle. » ; une observation déjà transmise reste sur GeoNature, et le message le dit. Puis `SessionSaisieOcctax.supprimerObservation`, qui réécrit le brouillon. Le compteur « N obs. enregistrées » perd l'observation si elle a été enregistrée depuis l'ouverture de l'écran ; la confirmation verte du dernier « + » disparaît si c'est elle.
- **Deux défauts antérieurs de `ReleveEnCours`**, que « Éditer » met à un toucher :
  - une observation seule sans relevé (mono-taxon) ouverte par son id prenait un `releveId` tiré au hasard. Sa clé d'envoi (`releveId ?: id`) changeait : déjà transmise, sa modification ne retrouvait plus son relevé sur GeoNature et n'y partait jamais. Elle prend maintenant son propre id comme `releveId` ;
  - `synchroniser` ne recrée plus une observation que le relevé connaissait (trouvée à l'ouverture ou écrite depuis) et que la saisie a perdue. Un import de médias de la fiche simplifiée, fini après sa fermeture (l'import continue hors de l'écran depuis M50), la faisait revenir : supprimée entre-temps depuis la carte, l'observation réapparaissait ; la saisie terminée (« Enregistrer et quitter »), elle partait dans une nouvelle saisie, en double. Les médias arrivés si tard sont perdus, comme ils l'étaient déjà pour la saisie enregistrée.
  - Restent deux cas antérieurs, rares (un import long encore en cours) : le relevé périmé d'un tel import réécrit son relevé à la fin de l'import ; en multi-taxons, une espèce ajoutée entre-temps au même relevé par un autre écran en disparaît. Et la clé gardée par une observation seule a un revers, celui que les relevés multi-taxons ont déjà (M33) : si elle est retirée de son relevé après avoir été transmise (saisie de GeoMys-Android reprise, puis espèce mise à la corbeille dans l'écran du relevé), les espèces qu'on y ajoute repartent sous l'uuid de son relevé sur GeoNature.
- Ce qui disparaît : la liste des observations à 30 m, même séparées sur la carte. Depuis la carte, l'écran du relevé d'une observation ne s'ouvre plus que par « Modifier » de la confirmation verte (la dernière observation, trois secondes) ; plus du tout depuis le 25 novembre (§ 82). Pour les autres, plus de changement d'espèce ni de détails propres à l'observation (date, observateurs, commentaire, habitat, champs de relevé). Perte acceptée par l'utilisateur : un bouton « Relevé » dans le popup, proposé pour garder cet accès, a été refusé (« non », 24 novembre, après la 2.2.1-beta1).
- Tests : `SaisieMonoTest` (`le_popup_d_une_observation_touchee_et_la_confirmation_de_sa_suppression`, `les_observations_au_meme_point_se_choisissent_d_abord`, `editer_ouvre_la_fiche_par_le_releve_de_l_observation`), `ReleveEnCoursTest` (`une_observation_seule_editee_garde_sa_cle_d_envoi`, `une_observation_supprimee_entre_temps_n_est_pas_recreee`), `ObservationToucheeMonoTest` (popup et événement de la fiche ; suppression annulée, confirmée, compteur et confirmation verte ; même point, choix puis fiche par le relevé commun) ; `PasserelleMonoMultiTest` connaît le nouvel événement.

## 79. Saisie mono-taxon : « Continuer la saisie » ouvre directement la carte (24 novembre)

Demande de l'utilisateur : « quand on réédite une saisie mono-taxons, il ne faut pas aller sur l'écran du relevé mais directement sur la carte de saisie des obs ». « Continuer la saisie » d'une saisie mono-taxon, dans « Mes saisies », ouvrait ses réglages (groupe, espèce, « Caractérisation », « Dénombrement », « Démarrer la saisie ») : il fallait choisir l'espèce et démarrer à nouveau avant de reprendre les « + ». **Écart voulu avec GeoMys-Android**, qui la rouvrait sur la carte multi-taxons (défaut n° 7 de l'inventaire), et avec GeoMys-IOS.

- **La série** reprend l'espèce et les valeurs gardées avec la saisie (§ 80, `Sortie.modeleMono`), telles quelles, même si la dernière observation a été modifiée à part. Une saisie d'avant ce champ reprend celles de son dernier « + », sans ses photos ni ses sons (`SaisieMono.observationAReprendre` : de chaque relevé, sa première observation, celle du « + » ; puis la plus récente par sa date ; hors « relevé sans espèce » et espèce sans cd_nom). Une espèce ajoutée ensuite par l'écran du relevé d'un « + » n'est donc pas reprise. La carte s'ouvre au zoom 19 sur la position GPS, sinon sur ce dernier « + » ; le suivi de position est actif.
- **Le champ espèce** montre l'espèce de la série avec son statut TaxRef, comme un choix dans la liste (`choisirSuggestion`), nom scientifique compris une fois les entrées du champ chargées : si l'on se retrouve sur les réglages (détails ou fiche demandés d'abord, refermés), l'espèce n'est pas à rechoisir. « Démarrer la saisie » redemande d'abord ce qui manque : les détails, après lesquels on touche « Démarrer » de nouveau, ou la fiche, dont le ✓ ouvre la carte ; la série repart ensuite avec les mêmes valeurs. « Modifier » du panneau ramenait aussi aux réglages depuis la carte, jusqu'au 25 novembre (§ 81).
- **Détails obligatoires** : si le serveur veut la date choisie (`DATE_FORM_WITH_TODAY` à faux) ou que le jeu de données manque, « Détails du relevé » s'ouvrent d'abord, comme au démarrage d'une série. Leur validation poursuit la reprise, sauf si le jeu choisi change la liste de taxons : l'espèce est alors à revoir dans les réglages. Refermés sans validation, on reste sur les réglages, l'espèce posée.
- **Champs obligatoires de l'espèce** : s'il en manque un aux valeurs reprises, la fiche de la série s'ouvre d'abord (§ 80), et son ✓ ouvre la carte, sur le dernier « + » sans GPS, comme une reprise directe. Sans cela, une série reprise sur la carte partait sans eux, sans aucun signal : la barre rouge des boutons « Caractérisation » et « Dénombrement », seul signal en saisie mono-taxon, ne se voyait plus. La fiche est demandée dès l'ouverture de l'écran, quand son entrée de navigation n'est encore que STARTED : elle ne passe donc pas par la garde « écran au premier plan » (`naviguerDepuis`), qui l'ignorait ; un second toucher reste sans effet, la fiche étant alors en haut de la pile.
- **Inchangé** : la série garde le jeu de données de la saisie (celui de ses observations, `SessionSaisieOcctax.datasetSortie`, et non le défaut actuel des Paramètres) et les champs additionnels de relevé de sa dernière observation (`MesSaisies.additionnelsPourContinuerEnMono`). Les autres détails du relevé de la série (observateurs, commentaire, habitat, date…) n'étaient pas repris ; ils le sont depuis le 25 novembre, de son dernier « + » (§ 81). Les observations reprises restent sur la carte ; le compteur ne comptait que les nouvelles, il les compte toutes depuis le 25 novembre (§ 83). Une saisie sans valeurs de série gardées ni observation d'espèce s'ouvre sur ses réglages, comme une saisie mono-taxon lancée depuis l'accueil ; une saisie qui a gardé les valeurs de sa série rouvre sa carte sur cette espèce, même sans observation d'espèce.
- **Groupe de la série** : il reste celui qui l'a démarrée tant que la carte est ouverte. Le champ espèce peut changer de groupe de lui-même (groupe absent de la liste de taxons) : il re-résout alors le nom posé dans le nouveau groupe (`EtatChampEspece`, comme après un choix de groupe), et, hors des réglages, ce changement ne touche pas le modèle. « Démarrer » pose le groupe du champ.
- Relecture par workflow (trois relecteurs, onze remarques, huit confirmées) : les valeurs de la série et ses champs obligatoires, le dernier « + », le nom re-résolu après un changement de groupe d'office, la description du jeu de données et des tests qui ne pouvaient pas échouer, tous traités ici.
- Code : `RouteSaisieMono.reprise`, posé par « Continuer la saisie » ; `SaisieMonoViewModel(…, reprise)`, `reprendre`, `poursuivreReprise`, `ouvrirCarte` (commun avec « Démarrer »), `apresDetails` ; `SaisieMono.reprendreModele`.
- Tests : `SaisieMonoTest.la_reprise_continue_l_espece_du_dernier_plus` (ordres, espèce ajoutée au relevé d'un « + », « + » mis à la corbeille) ; `RepriseSaisieMonoTest` (valeurs gardées, puis la carte et le « + » ; sans valeurs gardées, celles du dernier « + », et le champ espèce posé ; nom scientifique du statut ; champ obligatoire vide, la fiche d'abord ; détails, fiche, puis la carte sur le dernier « + » ; valeurs gardées sans observation d'espèce ; valeurs complètes ; sans espèce à reprendre ; sans reprise ; date à choisir ; détails refermés). La navigation elle-même (fiche demandée à l'ouverture) n'est pas couverte par ces tests du ViewModel.

## 80. Saisie mono-taxon : la fiche de l'espèce règle les valeurs de la série (24 novembre)

Demande de l'utilisateur : « en saisie mono-taxons, applique la même chose que en multi-taxons. Après la saisie de l'espèce, présenter la fiche du relevé. Les valeurs saisies dans cet écran seront valables pour tout le relevé. Des modifications pourront être faites ponctuellement au niveau d'une obs en cliquant sur cette obs ». Ses choix ensuite : le ✓ de la fiche ouvre directement la carte ; les boutons « Caractérisation » et « Dénombrement » des réglages sont supprimés (« supprime les ») et « Annuler » reste ; les valeurs de la série sont gardées avec la saisie. **Écart voulu avec GeoMys-Android et GeoMys-IOS**, dont la saisie rapide réglait la série par ces deux boutons.

- **La fiche** : choisir une espèce dans les réglages (`choisirSuggestion`, par la liste ou la dictée) ouvre sa fiche (`RouteFicheSerie`), celle du mode, comme en multi-taxons. En mode pro, la fiche du mode pro (`FicheProScreen` : dénombrements et caractérisation) ; en mode simplifié, celle du mode simplifié (`FicheEspeceScreen`, sur `SaisieMono.ficheSerie`, qui implémente `EspecesModifiables` comme `ReleveEnCours`). Son titre est celui d'une observation : « Observation : » et le nom français.
- **Son ✓** : ses valeurs deviennent celles de la série (`SaisieMono.modele`), et la carte s'ouvre ; si le jeu de données ou la date manquent, « Détails » d'abord, comme pour « Démarrer », et leur validation ouvre la carte. Chaque « + » en copie les valeurs. Refermée sans ✓, on reste sur les réglages ; « Démarrer la saisie » démarre alors avec les valeurs de la série telles quelles.
- **Espèce tapée** : une espèce tapée en entier, sans toucher la liste, n'a pas eu sa fiche : « Démarrer la saisie » l'ouvre d'abord.
- **La même espèce, une autre** : la même espèce choisie à nouveau rouvre sa fiche sur les valeurs de la série, y compris après une autre espèce touchée par erreur et sa fiche refermée sans ✓ (les valeurs de la série démarrée, `SessionSaisieOcctax.modeleMono`). Une autre espèce repart des valeurs par défaut, comme une espèce ajoutée en multi-taxons (`SaisieMono.choisirEspece`).
- **Rouvrir la fiche de la série** : depuis la carte, par son « i » (§ 81, 25 novembre ; avant, « Modifier » du panneau ramenait aux réglages pour cela). Dans les réglages, une fiche refermée sans ✓ laisse le champ espèce proposer de nouveau l'espèce (`EtatChampEspece.libererChoix`) : sous iOS, dans la liste sous le champ ; sous Android, en touchant le champ. La toucher rouvre sa fiche, sans rien retaper.
- **Sans photo ni son** : la fiche de la série ne les propose pas (`avecMedias = false` des ViewModels de fiche), et les valeurs de la série n'en portent jamais (`sansMedias`) : chaque « + » recopierait la même photo. On les ajoute à une observation par son marqueur, « Éditer » (§ 78).
- **Champs obligatoires** : les boutons supprimés portaient la barre rouge d'un champ additionnel obligatoire vide (§ 22). S'il en manque un aux valeurs de la série, « Démarrer la saisie » ouvre d'abord la fiche, comme « Détails » pour une date à choisir ; la fiche le montre et refuse son ✓ tant qu'il est vide. Une fiche validée ouvre toujours la carte : elle ne se rouvre pas pour un champ obligatoire qu'elle ne montrerait pas.
- **Gardées avec la saisie** : au démarrage de la série, ses valeurs partent avec la saisie (`Sortie.modeleMono` : une observation sans position, sans relevé ni média, écrite avec le brouillon et à la fin de la saisie), et « Continuer la saisie » les reprend telles quelles (§ 79), même si la dernière observation a été modifiée à part. Une version précédente de l'appli ignore ce champ, et le perd si elle réécrit la saisie.
- **Ponctuellement** : une observation se modifie toujours par son marqueur, avec « Éditer » (sa fiche) ou « Supprimer » (§ 78) ; la dernière, jusqu'au 25 novembre, aussi par « Modifier » de la confirmation verte (l'écran du relevé, § 82).
- **Ce qui disparaît** (savoir-faire de GeoMys-Android retiré à la demande de l'utilisateur) : les boutons « Caractérisation » et « Dénombrement » des réglages et leurs deux écrans. La caractérisation et le dénombrement de la série se règlent dans la fiche, qui s'ouvre au choix de l'espèce ; pour revoir ceux d'une série en cours, on rouvre sa fiche par le « i » de la carte (§ 81). La ligne qui résume ces valeurs reste, sous le champ espèce.
- Relecture par workflow (trois relecteurs, un vérificateur par angle ; seize remarques, quatorze confirmées, six défauts distincts), tous corrigés : la fiche demandée à la reprise ne s'ouvrait jamais (garde de navigation, § 79) ; une espèce tapée démarrait sans fiche ; une autre espèce abandonnée effaçait les valeurs de la série ; après le ✓ d'une fiche sans date ni jeu de données, les « Détails » validés ne menaient pas à la carte ; la carte d'une reprise passée par la fiche ne se centrait pas sur le dernier « + » ; la fiche de la série ne se rouvrait qu'en retapant l'espèce. La documentation a été reprise.
- Code retiré : `RouteCaracterisation`, `RouteDenombrement`, `CaracterisationScreen` et `DenombrementScreen` (leurs contenus restent ceux de la fiche du mode pro), `EvenementSaisieMono.Caracterisation` et `.Denombrement`, `SaisieMonoViewModel.especeFormulaires`, `ouvrirCaracterisation`, `ouvrirDenombrement`, `appliquerCaracterisation` et `appliquerDenombrements`, `DenombrementViewModel.nomEspece`.
- Tests : `FicheSerieMonoTest` (la fiche au choix de l'espèce, son ✓ et la carte, chaque « + », sans média, gardées avec la saisie ; espèce tapée, puis « Démarrer » ; fiche validée sans date, puis « Détails » et la carte ; l'espèce reproposée après une fiche refermée ; champ obligatoire vide, la fiche par « Démarrer » ; fiche validée, sans boucle ; fiche simplifiée de la série, sans « Photo » ni « Audio ») ; `RepriseSaisieMonoTest.fiche_refermee_a_la_reprise_la_meme_espece_garde_ses_valeurs_une_autre_repart_des_defauts` (même espèce, autre espèce, autre espèce abandonnée) ; `SaisieMonoTest.les_valeurs_de_la_serie_sans_media_gardees_avec_la_saisie_et_reprises` ; `PasserelleMonoMultiTest` connaît `FicheSerie` ; `ObservationToucheeMonoTest` lit d'abord l'ouverture de la fiche.

## 81. Saisie mono-taxon : le « i » de la carte rouvre la fiche de la série ; plus de « Modifier », de codes sous l'espèce ni d'avertissement « Donnée exceptionnelle » (25 novembre)

Demande de l'utilisateur : « dans mono-taxons, supprime le bouton Modifier. Ajoute un bouton "i" sur la carte avec le même style que la carte dans multi-taxons et qui permet d'accéder à l'écran de la fiche du relevé. Les valeurs saisies dans cet écran seront valables pour toute la suite du relevé. Des modifications pourront être faites ponctuellement au niveau d'une obs en cliquant sur cette obs. Supprime également les chiffres sous le nom de l'espèce sur le bandeau en bas de la carte », puis, le même jour : « enlève aussi sur la carte dans mono-taxons l'avertissement pour les données exceptionnelles ». **Écart voulu avec GeoMys-Android et GeoMys-IOS**, dont le panneau de la saisie rapide portait « Modifier » (retour aux réglages) et, sous l'espèce, le rappel des valeurs de la série : les codes du sexe et du stade sous GeoMys-Android, ces chiffres ; leurs libellés et la technique sous GeoMys-IOS (« Mâle · Adulte · Vu », sinon « Détails renseignés »). L'avertissement était propre au portage (§ 34).

- **Le « i »** : le bouton de la carte multi-taxons (`BoutonCarte`, `ic_info`, style `CONTROLE_SAISIE`), à la même place, en haut de la colonne de droite, au-dessus de « Recentrer sur ma position ». Il ouvre la fiche de la série (§ 80, `RouteFicheSerie`), celle du mode, sans photo ni son. Sur la carte multi-taxons, le même bouton ouvre les détails communs de la saisie.
- **Son ✓** : les valeurs deviennent celles des « + » suivants et partent aussitôt avec la saisie, pour « Continuer la saisie » (`SaisieMono.garderAvecLaSaisie`). On revient sur la carte telle qu'on l'a laissée : sans recentrage ni zoom 19, avec le suivi de position tel qu'il était, sans changement du groupe de la série (`ficheSerieValidee` ne repasse plus par « Démarrer » quand la carte est ouverte). Les observations déjà enregistrées gardent leurs valeurs : chacune se modifie par son marqueur, avec « Éditer » (§ 78). Refermée sans ✓, la fiche ne change rien.
- **Le panneau** : la ligne de l'espèce ne garde que « Machaon × 3 » (`SaisieMono.resume`). Les chiffres en dessous étaient les codes de nomenclature du sexe et du stade de vie, sans libellé (`resumeDetails`, retiré). La ligne sous le champ espèce des réglages (`indicateurDetails`), qui montre aussi ces codes, reste : la demande ne visait que le bandeau de la carte. Les libellés de GeoMys-IOS, à la place des codes, ont été proposés à l'utilisateur.
- **L'avertissement « Donnée exceptionnelle »** de la dernière observation (§ 34), sous le résumé, précédé de l'espèce, jusqu'au « + » suivant, n'est plus sur la carte. La vérification des profils continue pendant la saisie, comme en multi-taxons (`SessionSaisieViewModel`), et l'avertissement reste ailleurs : dans « Mes saisies » et le détail d'une saisie, et avant un envoi depuis ces deux écrans (« Envoyer quand même »). Mais « Enregistrer et envoyer », à la fin de la saisie sur la carte, envoie sans le montrer : rien ne le signale plus avant cet envoi. `AvertissementProfil` perd son paramètre `espece`, que seul ce panneau passait.
- **« Modifier » de la confirmation verte** (trois secondes après chaque « + ») reste dans cette demande : il ouvre l'écran du relevé de la dernière observation (§ 78), seul accès à cet écran depuis la carte. Il part avec la confirmation à la demande suivante, le même jour (§ 82).
- **Ce qui disparaît** (savoir-faire de GeoMys-Android, retiré à la demande de l'utilisateur) : « Modifier » du panneau ramenait aux réglages. Depuis la carte, on ne change donc plus l'espèce de la série, ni les détails de son relevé (jeu de données, date, observateurs, commentaire, habitat, champs de relevé) : il faut terminer la saisie et en démarrer une autre ; « Continuer la saisie » rouvre la carte sur la même espèce (§ 79). Les réglages ne se montrent plus qu'au départ d'une saisie, ou à sa reprise dans trois cas : pas d'espèce à reprendre, détails ou fiche demandés d'abord puis refermés, jeu de données validé qui change la liste de taxons (§ 79) ; ce n'est que là que l'espèce de la série peut encore changer. La carte ne rappelle plus non plus le sexe et le stade de la série : le « i » les montre.
- **Les détails du relevé à la reprise** (relecture) : « Continuer la saisie » ne reprenait que l'espèce et les valeurs de la série. Les « + » suivants partaient avec l'observateur des Paramètres, la date de chaque « + », sans heure, commentaire ni habitat, et « Modifier », retiré, était le seul moyen de les reposer. Ils sont maintenant repris du dernier « + » (`SaisieMono.reprendreDetails`, avant la vérification des détails obligatoires : une date reprise n'est plus à choisir) : jeu de données, observateurs, date et heures, commentaire, habitat, nomenclatures et champs du relevé, sans les altitudes, propres à sa position (`ALTITUDES`, comme un relevé déplacé). Les champs additionnels du relevé arrivaient déjà avec « Continuer la saisie ».
- **Mort du processus** (relecture) : la fiche de la série restaurée sur un ViewModel neuf, sans espèce, s'efface d'elle-même (`composable<RouteFicheSerie>`), au lieu de s'ouvrir vide sous le titre « Observation : ». La carte de la saisie ne revient pas pour autant : on retrouve les réglages, et la saisie dans « Mes saisies », comme avant pour une carte restaurée.
- Code : `SaisieMonoViewModel.ouvrirFicheSerie` ; `ficheSerieValidee` et `ficheSerieAbandonnee` distinguent la carte des réglages ; `SaisieMono.garderAvecLaSaisie`, extrait de `demarrer` ; `SaisieMono.reprendreDetails` ; retirés : `SaisieMonoViewModel.modifierReglages`, `profils` et `avertissementDerniere`, `SaisieMono.resumeDetails`.
- Tests : `FicheSerieMonoTest` (`le_i_de_la_carte_rouvre_la_fiche_dont_les_valeurs_valent_pour_la_suite` : refermée sans ✓, puis validée, les « + » suivants, l'observation déjà enregistrée, gardées avec la saisie ; `le_i_de_la_carte_et_la_fiche_simplifiee`) ; `RepriseSaisieMonoTest.le_i_de_la_carte_y_ramene_sans_la_recentrer` (la carte quittée garde son centre, et le champ espèce change de groupe de lui-même : ni recentrage ni autre groupe) et `les_details_du_releve_de_la_serie_sont_repris_du_dernier_plus` ; `SaisieMonoTest.les_valeurs_de_la_serie_sans_media_gardees_avec_la_saisie_et_reprises` (`garderAvecLaSaisie`). Les essais qui passaient par « Modifier » repartent des réglages d'une reprise (§ 79, § 80). Relecture par workflow (trois relecteurs, un vérificateur par angle ; treize remarques, onze confirmées), toutes traitées ici ou aux § 82 et § 83 : les détails du relevé à la reprise, la fiche restaurée vide, la colonne de droite en paysage, la documentation (GeoMys-IOS, « Démarrer » après des réglages refermés, les cas où les réglages se montrent encore) et trois tests qui ne pouvaient pas échouer ou se contredisaient.

## 82. Saisie mono-taxon : plus de confirmation après chaque « + » ; la consigne de la carte dit qu'une observation touchée s'édite (25 novembre)

Demande de l'utilisateur : « dans mono-taxons, quand on ajoute une obs, une ligne s'affiche brièvement dans le bandeau avec le nom de l'espèce et un bouton modifier. Supprime cet affichage. Ajoute dans l'aide en haut de la carte le fait de pouvoir éditer une obs en cliquant dessus ». **Écart voulu avec GeoMys-Android et GeoMys-IOS**, dont la saisie rapide confirmait ainsi chaque enregistrement.

- **La confirmation** : la ligne verte qui suivait chaque « + » pendant trois secondes, sous le résumé (« Machaon × 3 », coche verte et « Modifier »), n'est plus. Restent, à chaque « + » : la vibration, le marqueur sur la carte et le compteur « N obs. enregistrées ».
- **La consigne** en haut de la carte passe sur deux lignes, centrées : « Touchez pour placer le point · appui long pour le déplacer », puis « Touchez une observation pour l'éditer », la phrase de l'aide de la carte multi-taxons (`CarteSaisie.AIDE_REPRISE`). Toucher son marqueur ouvre le popup « Éditer » (sa fiche), « Supprimer » (§ 78). Sous Android, la bulle garde 12 dp de chaque côté de l'écran, comme celle de la carte multi-taxons.
- **Ce qui disparaît** (savoir-faire de GeoMys-Android, retiré à la demande de l'utilisateur) : « Modifier » de cette ligne ouvrait l'écran du relevé de la dernière observation, seul accès à cet écran depuis la carte (§ 78, § 81). Depuis la carte, on ne peut donc plus ajouter une autre espèce au relevé d'une observation, ni changer les détails propres à une observation (date et heures, observateurs, commentaire, habitat, champs de relevé) : elle garde ceux de la série, repris à chaque « Continuer la saisie » (§ 81). Sa fiche (« Éditer »), sa suppression et son déplacement (appui long puis glisser) restent. Aucun autre écran n'ouvre le relevé d'une saisie mono-taxon : « Continuer la saisie » ramène à sa carte (§ 79).
- Code : retirés `SaisieMonoViewModel.confirmation`, `modifierDerniere`, `EvenementSaisieMono.EditerObservation` et sa navigation (`RouteReleve(obsId)` depuis la saisie mono), `SaisieMono.confirmation` ; `SaisieMono.CONSIGNE` sur deux lignes.
- Tests : `ObservationToucheeMonoTest` (la suppression ne parle plus de la confirmation), `PasserelleMonoMultiTest` (les sorties de la saisie mono : la fiche de la série, celle d'une observation, l'écran précédent), `SaisieMonoTest` (`SaisieMono.confirmation` retirée).

## 83. Saisie mono-taxon : le compteur compte toutes les observations de la saisie ; le panneau du bas sur une ligne (25 novembre)

Demande de l'utilisateur : « quand je réédite une saisie mono-taxon, le compteur d'obs revient à 0. Il faut qu'il reprenne toutes les obs de la saisie. Tu peux diminuer la hauteur du bandeau du bas ».

- **Le compteur** « N obs. enregistrées » compte toutes les observations de la saisie, reprises comprises, comme « Mes saisies » (`MesSaisies.nbObservations`, sans le « relevé sans espèce », qui n'en est pas une) : `SaisieMonoViewModel.nombreObservations`, que le panneau lit sur les observations de la session. Il ne comptait que celles enregistrées depuis l'ouverture de l'écran, et repartait donc de 0 à chaque « Continuer la saisie » ; une suppression ne décomptait que celles-là. Comme la carte et « Mes saisies », il compte aussi une espèce ajoutée au relevé d'un « + » par l'écran du relevé (saisie de GeoMys-Android, ou d'avant le § 82).
- **Le panneau du bas** tient sur une ligne : l'icône du groupe ; « Machaon × 3 » (sur une ligne, coupée au besoin) et, dessous, le compteur ; puis « + », qui garde ses 48 dp. 8 dp au-dessus et au-dessous : 64 dp, au-dessus de la barre de navigation ou de la zone sûre, contre 110 environ sur deux lignes, sans les lignes retirées aux § 81 et § 82. Les boutons de la carte, qui se tenaient à 180 dp pour laisser la place à ces lignes, descendent à 12 dp au-dessus du panneau (`AU_DESSUS_DU_PANNEAU`). En paysage, la colonne de droite et ses quatre boutons tiennent ainsi sous la coche « Terminer » ; à 180 dp, le « i » passait dessous ou sortait de l'écran (relecture).
- Code : retirés `SaisieMonoViewModel.compteur` et l'ensemble des observations de l'écran qu'il comptait ; `MesSaisies.nbObservations(observations)`, sur laquelle s'appuie celle d'une saisie.
- Tests : `RepriseSaisieMonoTest.le_compteur_reprend_toutes_les_observations_de_la_saisie` ; `ObservationToucheeMonoTest` (une observation d'avant l'ouverture de l'écran compte et se décompte) ; `FicheSerieMonoTest`.

## 84. Un second toucher de la coche ne vide plus la pile des écrans (25 novembre)

Relevé par l'utilisateur sur le Galaxy A12 : « l'appli est bloquée sur le samsung ». L'écran ne montrait plus que le fond dégradé de la fenêtre, sans un bouton ; ni plantage ni « ANR », et l'appli ne faisait plus rien.

- **La cause**, lue dans les journaux du téléphone puis dans la pile de navigation, au débogueur, sans les données de la saisie : la carte multi-taxons, ouverte puis quittée sans observation, a reçu un second toucher de la coche pendant que l'accueil se dessinait (près d'une seconde sur l'A12, l'appli de debug à peine lancée). Chaque toucher envoie « Quitter » (`SaisieMultiViewModel.demanderTerminer`), et chaque « Quitter » dépilait l'écran du dessus (`nav.popBackStack()`) : la carte, puis l'accueil. La pile vidée, il ne restait que le fond de la fenêtre (`bg_accueil`). Défaut du portage (lot 6), dans un code commun aux deux plateformes et déjà dans la 2.2.0.
- **La garde** : `retourDepuis(entree)` ne dépile l'écran que s'il est encore au premier plan, et jamais le dernier écran visible, l'accueil. Tous les retours de la navigation y passent : « Quitter » des saisies multi-taxons et mono-taxon, la fermeture de Paramètres, de la liste des taxons, du détail d'une saisie, de la liste des relevés, de l'écran des champs du relevé intercalé, d'une nouvelle visite et d'un habitat OccHab, « Terminer » du relevé (le drapeau de la saisie suivante n'est posé qu'avec le retour), la fiche de la série et celle d'une espèce, et les écrans qui s'effacent d'eux-mêmes (objet ou relevé introuvable, porteur d'une fiche seule, fiche sans espèce). Restent tels quels « Accueil » (`popBackStack(RouteAccueil, inclusive = false)`), qui garde l'accueil et ne fait rien quand l'accueil est déjà en haut, et la fiche seule refermée avec son relevé porteur, déjà gardée par le premier plan.
- **Le fil d'Ariane des Suivis** prend la même garde (`naviguerVersFil(entree, …)`) : un second toucher de la maison, de « Monitoring » ou du protocole, reçu pendant que l'écran se fermait, ne trouvait plus rien à dépiler et ouvrait un second accueil (une seconde liste, un second protocole), où Retour ramenait à l'accueil.
- **Le retour système des cartes de saisie** (multi-taxons et mono-taxon) n'agit que si la carte est au premier plan (`auPremierPlan`, lu au moment du geste) : pendant l'ouverture d'un relevé, de la liste ou d'une fiche, la carte encore composée le recevait, arrêtait la trace GPS (sans observation) ou armait « Terminer la saisie », sans rien quitter. Le geste est alors ignoré.
- **Le positionnement du relevé suivant** (`demarrerSaisieSuivante`) est oublié en quittant le flux de saisie (`quitterFluxSaisie`). Un Retour reçu dans la ou les deux images qui suivent la coche d'un relevé, avant que la carte se recompose, est traité par la navigation elle-même, qui dépile aussi la carte (son brouillon gardé) : le drapeau, jamais lu, ouvrait la saisie suivante en positionnement. Cette fenêtre (20 à 35 ms, deux gestes presque simultanés) reste, comme après « Fermer » de la liste des relevés ou de la liste des taxons ; elle n'a plus de suite durable.
- Sur le téléphone : Retour ne faisait que passer l'appli en arrière-plan (Android 12 ne termine plus l'activité racine) ; rouverte, elle restait vide. Il fallait la fermer depuis les applis récentes, puis la relancer ; rien n'était perdu, la carte avait été quittée sans observation. C'est aussi la consigne pour la 2.2.0 publiée.
- Tests : `RetourDepuisTest` (iosTest, sur une vraie pile de navigation) : un second retour de la carte ne dépile pas l'accueil ; l'accueil ne se dépile jamais (la pile elle-même est vérifiée : vidée, elle aussi rendait faux) ; un écran recouvert ne dépile pas celui du dessus ; un second toucher de la maison du fil n'empile pas un second accueil. Contre-épreuves : retirer l'une ou l'autre condition de `retourDepuis`, ou la garde du fil, fait échouer au moins un test. `FinSaisieUneFoisTest.quitter_le_flux_de_saisie_oublie_le_positionnement_du_releve_suivant`.

## 85. Un toucher en trop pendant une fermeture ne relance plus rien (25 novembre)

Relecture du § 84 : le même geste, un second toucher reçu pendant qu'un écran ou un dialogue se ferme, relançait aussi des actions.

- **La fin d'une saisie** (multi-taxons et mono-taxon) : pendant son écriture (`terminer`, quelques dixièmes de seconde sur l'A12), l'écran ne répond plus (`finEnCours`, sans voile ; en multi-taxons, le voile de l'envoi prend la suite), et ni le retour système ni un second « Enregistrer… » ne relancent rien. Un relevé, la liste ou une fiche ouverts pendant l'écriture recouvraient la carte : « Quitter », refusé par la garde du § 84, se perdait, et l'on retrouvait ensuite la carte d'une saisie déjà enregistrée et vidée. L'écriture finie, la suite (« Quitter », l'envoi, l'alerte d'échec) part sans attendre.
- **Les dialogues d'Android** ne répondent plus pendant leur fondu de sortie (150 ms), comme la fenêtre d'un AlertDialog, retirée aussitôt (`CoucheDialogueAndroid`) : un second toucher d'un bouton relançait son action, par exemple « Enregistrer et envoyer » une fois la saisie vidée. Sous iOS, les alertes et feuilles du système le font déjà.
- **OccHab** : un nouvel habitat garde la même identité à chaque « Valider l'habitat ». Un second toucher, ou un nouvel essai après un échec d'écriture, le met à jour au lieu de l'ajouter une seconde fois à la station, qui partait ainsi vers GeoNature. La coche de la station ne l'écrit qu'une fois, et jamais sans géométrie, comme l'ouverture de l'écran depuis l'audit du 27 août : un second toucher, reçu après l'écriture, écrivait la station vierge de la suivante (point 0,0, sans habitat) dans la saisie, prête à partir.
- Tests : `FinSaisieUneFoisTest` (multi-taxons et mono-taxon : un seul « Quitter », le retour système et un second « Enregistrer et quitter » ignorés pendant l'écriture, l'écran de nouveau actif ensuite) ; `DoubleToucherOccHabTest` (un seul habitat, une seule écriture de la station et une seule carte suivante, jamais de station sans géométrie).

## 86. iOS : la release prend l'identifiant `fr.ariegenature.geomys` (26 novembre)

Demande de l'utilisateur, à la question d'un dépôt sur l'App Store : « change l'identifiant pour fr.ariegenature.geomys ».

- **La configuration Release** de Xcode, celle d'une archive pour l'App Store et de la mesure de TaxRef sur un iPhone, prend `fr.ariegenature.geomys` (`BUNDLE_ID[config=Release]` dans `Config.xcconfig`). Cet identifiant deviendra définitif au premier dépôt.
- **La configuration Debug** garde `fr.ariegenature.geomys.common`, comme les versions de test sous Android, et cohabitera avec la version publiée sur un même iPhone.
- **L'équipe** : celle de l'ANA (`MDLYU65243`, « ANA - CONSERVATOIRE D'ESPACES NATURELS ARIEGE », adhérente au programme développeur d'Apple ; l'utilisateur y est administrateur) signe les deux configurations (`TEAM_ID`). Elle publiera l'appli et enregistrera `fr.ariegenature.geomys` à la première archive. Le profil des versions de test vaut un an, au lieu des 7 jours de l'équipe personnelle gratuite `5J5PGRYHS5`, qui les signait jusque-là et ne peut pas publier. iOS refuse de remplacer une appli signée par une autre équipe : la version de test déjà installée sur un iPhone se supprime une fois, avec ses réglages, son mot de passe, ses saisies et ses cartes, avant d'installer la nouvelle.
- **Inchangés** : le nom « GeoMys » ; le service du trousseau (`CoffreKeychain`, une simple étiquette) ; la version de test, reconnue par `Platform.isDebugBinary` et non par l'identifiant ; GeoMys-IOS (`fr.ariegenature.GeoMys-IOS`), avec laquelle les deux cohabitent.
- Docs : README (Identité), INVENTAIRE (décisions), MESURE-TAXREF (lancement iOS, construit en Release).

## 87. iOS : manifeste de confidentialité, chiffrement déclaré, textes de la dictée (26 novembre)

Suite de l'audit du dépôt sur l'App Store (rapport local, non versionné), à la demande de l'utilisateur (« vas y »).

- **Manifeste de confidentialité** (`iosApp/iosApp/PrivacyInfo.xcprivacy`, copié dans l'appli par la phase Resources).
  - **Pourquoi** : sans lui, App Store Connect refuse le build (ITMS-91053). Le framework Kotlin est statique : Kotlin/Native, Compose, Skiko, MapLibre Native, Okio et multiplatform-settings sont dans l'exécutable, sans manifeste propre.
  - **API déclarées**, d'après le binaire Release :
    - l'horodatage de fichiers (`stat`, `fstat`, `lstat`, `attributesOfItemAtPath`), sur les fichiers du conteneur, motif C617.1. Le sélecteur de documents copie dans le conteneur les fichiers choisis ;
    - l'heure de démarrage : le sélecteur `systemUptime` de metal-cpp, jamais appelé, motif 35F9.1 par prudence ;
    - les préférences : suites privées de `NSUserDefaults`, motif CA92.1.
  - **Données déclarées** : ni pistage ni domaine de pistage. Six types de données partent vers le serveur choisi, pour la seule fonction de l'appli : position précise, photos, sons, contenu des saisies, identifiant, noms des observateurs. Ils sont à garder d'accord avec la fiche « Confidentialité de l'app » d'App Store Connect.
- **Chiffrement** : `ITSAppUsesNonExemptEncryption = NO`. Seul sert le chiffrement d'iOS (HTTPS, trousseau), qui est exempté. La question ne revient plus à chaque build, et aucune déclaration française n'est à faire.
- **Textes du micro et de la reconnaissance vocale** : repris de GeoMys-IOS, ils parlaient de « notes d'observation », alors que la dictée ne remplit que le nom d'espèce (règle 5.1.1(ii)). Ils deviennent :
  - « GeoMys utilise le micro pour la dictée vocale du nom de l'espèce observée. » ;
  - « GeoMys utilise la reconnaissance vocale d'Apple pour transcrire le nom d'espèce que vous dictez. »
- **Vérifié** : le manifeste et les clés arrivent dans `GeoMys.app`, en Debug pour l'iPhone comme en Release. Le rapport de confidentialité de l'archive (Organizer > Generate Privacy Report) reste à regarder à la première archive.

## 88. Erreurs réseau : un message clair pour une connexion sécurisée coupée ou un certificat refusé, jusque dans le test de connexion (26 novembre)

Relevé par l'utilisateur sur l'iPhone, en 5G : « Tester la connexion » affichait l'erreur brute d'iOS, une vingtaine de lignes commençant par « Exception in http request: Error Domain=NSURLErrorDomain Code=-1200 ». Le serveur allait bien : son HTTPS est valide, et le test des connexions sécurisées d'Apple (`nscurl --ats-diagnostics`) réussit depuis le Mac. C'est la liaison 5G, notée « minimale » par iOS, qui avait coupé la négociation TLS. Demande de l'utilisateur, à la proposition d'un message clair : « fais le ».

- **Deux erreurs de plus** dans le classement commun (`ErreurReseau`) :
  - `CONNEXION_SECURISEE` : la négociation TLS échoue.
    - iOS : -1200 (`NSURLErrorSecureConnectionFailed`).
    - Android : une `SSLException` dont aucune cause n'est un certificat.
    - Message : « Connexion sécurisée au serveur impossible. Le réseau est peut-être trop faible : réessayez, ou changez de réseau (Wi-Fi ou données mobiles). Si cela persiste, vérifiez l'adresse du serveur ou prévenez son administrateur. » La fin du message couvre les échecs qui ne viennent pas du réseau : une adresse qui ne mène pas à un serveur HTTPS, ou une version de TLS refusée.
  - `CERTIFICAT` : le certificat du serveur est refusé.
    - iOS : -1201 à -1204.
    - Android : une `SSLPeerUnverifiedException` (nom d'hôte refusé par OkHttp), ou une `SSLException` causée par une `CertificateException` ou une `CertPathValidatorException` (certificat expiré, chaîne non reconnue).
    - Message : « Certificat du serveur refusé. Vérifiez la date et l'heure du téléphone, l'adresse du serveur, et que le réseau Wi-Fi ne demande pas de connexion. Sinon, prévenez l'administrateur du serveur : son certificat est peut-être expiré. »
  - Sous iOS, « pas de réseau » couvre aussi les données cellulaires refusées à l'appli (-1020) et l'itinérance coupée (-1018). Les certificats client exigés ou refusés (-1205, -1206) restent non classés : la description du système les nomme mieux qu'un conseil de réseau.
- **Ce que la relecture a ajouté :**
  - **Enveloppes de Ktor.** Une erreur survenue pendant la lecture du corps de la réponse arrive enveloppée dans une `ClosedByteChannelException`, parfois deux fois : le classement et le détail lisent désormais l'erreur d'origine (`origineReseau`). Cela vaut aussi pour un délai de lecture, qui retrouve son message.
  - **Routes suivantes d'OkHttp 5.** OkHttp essaie l'IPv6, puis l'IPv4, et ne relève que l'erreur de la première route ; les autres sont dans ses « suppressed ». Sous Android, un certificat refusé ou une négociation TLS ratée, où qu'ils soient (exception, causes, « suppressed »), l'emportent.
  - **Android 11 et plus.** Un RST pendant la négociation arrive en `SocketException` (« Connection reset »). Toute `SocketException` donne maintenant « Connexion au serveur impossible », comme -1005 sous iOS.
  - **Erreurs POSIX sous iOS.** Depuis iOS 12, NSURLSession rend aussi des erreurs du domaine POSIX, par exemple 53 au retour d'arrière-plan pendant un envoi. Elles sont classées : 50 et 51 en pas de réseau, 60 en délai dépassé, 53, 54, 57, 61 et 65 en connexion impossible.
  - **Ponctuation.** Le détail perd son point final, car il se met entre parenthèses : on n'a plus « (… hors ligne.). ».
- **Le test de connexion** (`GeoNatureAuth.testerConnexion`) donne, comme les envois, ces messages clairs pour toute erreur réseau connue. Les autres erreurs gardent « Impossible de joindre le serveur : … », avec un détail lisible : sous iOS, la description du système au lieu du NSError entier.
- **Les envois** (`humaniserErreurReseau`) gagnent les deux messages. Leur cas inconnu (« Erreur réseau : … ») prend lui aussi, sous iOS, la description du système.
- **Les autres textes d'erreur** montrés à l'écran prennent ce détail lisible (`detailErreurReseau`, désormais public) au lieu de `e.message`, qui était sous iOS le NSError entier. C'est le cas :
  - des envois OccTax (« Réseau interrompu pendant… », médias, `GeoNatureUpload`) et OccHab (`OccHabUpload`) ;
  - du chargement des données (`SyncRunner`, `GeoNatureSync`, `MonitoringSync`) ;
  - de la liste des protocoles des Suivis (`ListeProtocoles`) ;
  - de l'Explorer (`ExplorerViewModel`).

  Les textes ne changent pas sous Android, à part la ponctuation.
- **Tests** :
  - `ErreursReseauJvmTest` : exceptions TLS d'Android (7 à 10, puis 11 et plus) et d'OkHttp, enveloppes de Ktor, routes suivantes d'OkHttp 5 (« suppressed »), point final du détail, et test de connexion ;
  - `ErreursReseauIosTest` : codes NSURLError et POSIX, enveloppe de Ktor, certificat client non classé, une erreur non classée qui ne montre plus le NSError, point final de la description du système, et test de connexion.

  `outils/verifier.sh` passe : `core` (1 236 tests sur la JVM, 1 231 sur le simulateur iOS), `ui` (178 sur la JVM, 17 sur le simulateur), APK de debug et appli iOS pour le simulateur.
- **Relecture indépendante** : trois relectures (Android et OkHttp, iOS et NSURLSession, appels et messages), puis une contre-vérification de chacune. Ce qu'elles ont confirmé est corrigé ci-dessus. Deux points sont réfutés : -1022 (ATS), et un conseil d'adresse jugé inutile dans le test de connexion, puisque l'adresse s'affiche juste au-dessus.

## 89. Accueil : « Aide » dans le menu (26 novembre)

Demande de l'utilisateur : « ajoute un lien "Aide" dans le menu en haut à gauche de l'écran d'accueil ».

- **« Aide »** ferme le menu de l'accueil, sous Android comme sous iOS, dans les deux modes. Il ouvre dans le navigateur le guide d'utilisation du site de GeoMys, `https://geomys.ariegenature.fr/guide.html` (`ADRESSE_AIDE`). Le pied de page du guide mène à la politique de confidentialité et au contact. Sans pastille : rien n'y attend d'envoi.
- Il passe par `LocalUriHandler`, comme le texte complet de la licence.
- Tests : `AccueilSimplifieTest` (« Aide » ferme le menu dans les deux modes, avec son adresse ; listes du menu mises à jour).
- Docs : README (menu de l'accueil), MODES-SAISIE (.md et .html).

## 90. Une saisie sans observation n'est plus gardée, même avec une trace GPS (26 novembre)

Demande de l'utilisateur : « ne pas sauvegarder de saisie sans obs ».

- **La cause** : une saisie OccTax restait dans « Mes saisies », avec « 0 obs. », quand on supprimait toutes ses observations pendant une trace GPS. La sauvegarde automatique (`SessionSaisieOcctax.persisterBrouillon`) ne purgeait le brouillon que sans observation **et** sans trace. Quitter la carte, sans observation, n'y touchait pas. La fin multi-taxons (`FinSaisie.terminerMulti`) gardait elle aussi une trace seule, comme GeoMys-Android.
- **Désormais** :
  - sans observation, le brouillon est supprimé, même s'il reste une trace. La trace continue dans la session et repart avec la saisie, sous la même id, à la prochaine observation. La saisie est alors réécrite telle qu'elle était, gardée en mémoire (`brouillonPurge`) : date, place dans la liste, mode, import, dernière erreur d'envoi. C'est le cas, par exemple, quand on retire puis remet l'espèce du seul relevé d'une saisie reprise ;
  - la fin multi-taxons n'écrit rien sans observation, et supprime le brouillon d'une saisie reprise puis vidée, comme le faisait déjà la fin mono-taxon ;
  - une saisie déjà envoyée n'est jamais supprimée ;
  - seule une saisie que la session a vidée disparaît : une saisie déjà vide sur le disque, rouverte par « Continuer la saisie » puis refermée, reste (relecture indépendante du changement). La 2.2.1 en créait en quittant la carte multi-taxons, trace allumée et sans observation, par `sauvegarderBrouillon` à la sortie du flux. Ce chemin ne crée plus rien.
- **Ce qui disparaît** (accepté par la demande) : un parcours enregistré sans aucune observation n'est plus gardé, et ne peut donc plus être exporté en GPX.
- **Inchangés** : le « relevé sans espèce », enregistré exprès quand on valide un relevé sans espèce, reste une donnée gardée et envoyée, même si « Mes saisies » l'affiche « 0 obs. ». Les saisies importées ne sont pas concernées. Les saisies vides déjà enregistrées restent ; elles se suppriment à la corbeille de « Mes saisies ».
- Tests :
  - `SessionSaisieOcctaxTest` : une saisie vidée disparaît même avec une trace, la trace repart ensuite avec elle ; une saisie reprise vidée puis remplie garde sa date et sa dernière erreur d'envoi ; une saisie envoyée n'est pas supprimée ;
  - `FinSaisieTest` : rien n'est écrit sans observation, même avec une trace, une reprise vidée disparaît, et une saisie déjà vide sur le disque reste ;
  - `SessionSaisieOcctaxTest.une_ancienne_saisie_sans_observation_rouverte_reste`.
- **Relevé par la relecture, hors de ce changement, à corriger ensuite.** Pendant « Enregistrer et envoyer », on peut encore quitter la carte : retour système d'Android sous le voile en multi-taxons, ou n'importe quel geste en mono-taxon, qui n'a pas de voile pendant l'envoi. Si l'on rouvre alors la saisie depuis « Mes saisies » avant la fin de l'envoi, les espèces ajoutées après son marquage « envoyée » ne sont plus enregistrées.

## 91. iOS pour iPhone seul ; l'accueil défile quand la hauteur manque (26 novembre)

Choix de l'utilisateur (« oui »), avant la soumission à l'App Store.

- **iPhone seul** : `TARGETED_DEVICE_FAMILY = 1`, en Debug et en Release.
  - Le build 2.2.2 (227), envoyé à App Store Connect, déclarait aussi l'iPad. Le soumettre aurait exigé des captures iPad 13 pouces, et l'iPad, jamais essayé (interface de téléphone étirée), n'aurait plus pu être retiré après la publication.
  - Sur iPad, GeoMys reste installable, en mode compatibilité iPhone ; la prise en charge de l'iPad pourra être ajoutée plus tard.
- **L'accueil défile** (`ColonneAccueil`, deux allures). Le haut (logo, nom, version, licence) reste en haut, et les boutons en bas, comme avec le `Spacer(weight)` d'avant.
  - En portrait, rien ne bouge.
  - Quand la hauteur manque, l'ensemble défile au lieu d'écraser les boutons : un téléphone en paysage, ou l'iPhone en mode compatibilité sur un iPad en paysage, où l'examinateur d'Apple peut l'essayer. D'après la relecture du 26 novembre, un iPhone 16 en paysage ne laissait qu'environ 80 pt pour un bloc qui en demande au moins 126, et le bouton principal se réduisait à une vingtaine de points.
- **Version 2.2.2 (228)** : le build 227 ne sera pas soumis.
- **Test** : `AccueilMiseEnPageTest` (simulateur iOS, deux allures). En portrait, le bloc des boutons touche le bas de l'écran comme avant. En paysage, il garde sa hauteur et son dernier bouton se rejoint en faisant défiler.

## 92. Suivis : les listes d'observateurs se filtrent au clavier (27 novembre)

Demande de l'utilisateur : « dans les formulaires de monitoring, pour les champs observateurs, permettre la recherche ».

- **Les champs concernés** : les listes d'observateurs, à choix simple comme multiple (`EditableField.observateurs`, posé par `construireFormulaire`) :
  - le widget `observers` du schéma. Sur le web, c'est le `pnx-observers`, un ng-select où l'on tape pour chercher ;
  - une `datalist` d'utilisateurs (`type_util` `user`, api `users/menu/<id>`), que le web cherche de même. C'est la forme des « Observateurs » d'une visite dans d'anciennes versions du module (exemple de configuration de gn_mobile_monitoring). À choix simple, facultative et à `nullDefault`, elle garde son « -- Aucun -- » en tête, compté parmi les noms et filtré comme eux.

  Le filtre apparaît à partir de 20 noms (`SEUIL_RECHERCHE_LISTE`, la règle du 21 octobre) et garde les noms qui contiennent la frappe, accents et casse ignorés (`DetailsReleveFormulaire.filtrer`, celui des listes des détails d'un relevé). Les espaces de début et de fin ne comptent pas, comme dans la feuille de GeoMys-IOS : une suggestion du clavier touchée en ajoute une, et « martin » suivi d'une espace ne trouvait plus « Éric Martin ».
- **Choix multiple** (le dialogue « Observateurs » d'une visite, `DialogueChoixMultiple(recherche = true)`) : le filtre se place en tête de la liste.
  - Il est vide à chaque ouverture. Le clavier ne s'ouvre qu'au toucher du filtre ; « Annuler » et « Valider » le ferment.
  - Ouvert, le dialogue retire le focus au champ qui l'avait. Toucher « Observateurs » ne le prend pas : d'après la relecture du 27 novembre, la frappe destinée au filtre partait dans le champ texte ou espèce rempli juste avant, caché sous le dialogue, son clavier resté ouvert, et s'enregistrait avec la visite.
  - Un nom coché que le filtre masque reste coché, et « Valider » le garde avec les autres. « Annuler » ne change rien.
  - Quand rien ne correspond, une ligne grise dit « Aucun résultat ».
  - Android : sous le titre de l'AlertDialog, un EditText souligné d'une ligne (invite « Filtrer… », texte de 16 sp, trait orange avec le focus), aux marges de 24 dp des lignes. GeoMys-Android n'avait pas de filtre. Le clavier ouvert, le dialogue tient au-dessus de lui sans changement : sa couche s'arrêtait déjà au clavier (`safeDrawingPadding` de `CoucheDialogueAndroid`), la liste rétrécit et « Annuler » et « Valider » restent visibles. La liste, sous le filtre et hors de son défilement, repart de son haut à chaque frappe : gardé, son défilement cachait les premiers noms trouvés au-dessus.
  - iOS : la barre de recherche du `.searchable(prompt: "Filtrer…")` de la feuille de GeoMys-IOS (`SelectMultipleSheet`), que le portage avait laissée de côté. C'est un champ de 36 pt aux coins continus sur fond gris translucide, avec la loupe, l'invite et la croix qui efface la frappe. La liste groupée des seuls noms trouvés suit, 12 pt plus bas.
- **Choix simple** : le champ à filtre remplace le Spinner (Android) ou le menu du système (iOS). C'est celui des détails d'un relevé sous Android (`DeroulantAndroid`) et celui des détails d'une station sous iOS (`RechercheListeIos`, extrait de `LignesRechercheIos` pour tenir dans la ligne d'un formulaire, sans doubler ses marges). Toucher le champ déroule toute la liste, la frappe la filtre, et le nom choisi s'affiche dans le champ. La croix du web vide toujours le choix.
  - Sous Android, le titre du champ, qui monte dans son cadre une fois un nom choisi, est le libellé du champ, comme « Observateur(s) » dans les détails d'un relevé : une invite « Choisir… » y serait restée écrite au-dessus du nom choisi. Sous iOS, « Choisir… » n'est que l'invite du champ vide ; dans la ligne du formulaire, la croix est à 8 pt du nom, comme celle des autres listes.
  - Sous iOS, la liste s'ouvre sous le champ. Celle d'un champ bas dans l'écran restait sous le clavier et la barre de boutons (relecture du 27 novembre) : le champ et sa liste défilent désormais ensemble jusqu'à se voir, une fois le clavier posé. S'ils ne tiennent pas ensemble à l'écran, le champ se place en haut, la liste dessous.
  - Sous iOS encore, le clavier du champ est sans correction automatique, et sa touche « OK » quitte le champ, qui reprend le nom choisi. Seul un choix refermait la liste.
- **Inchangés** :
  - les listes d'observateurs de moins de 20 noms ;
  - les autres listes : nomenclatures, jeux de données, `select`, datalists autres que d'utilisateurs ;
  - `observers-text`, une ligne de texte ;
  - les champs additionnels d'OccTax, qui partagent le dialogue de choix multiple, sans filtre.

  Les listes filtrées des détails d'un relevé (OccTax) et d'une station (OccHab) partagent ces champs et gagnent les mêmes corrections : les espaces de début et de fin ignorées, et sous iOS, le champ et sa liste amenés à l'écran, le clavier sans correction, « OK » qui quitte le champ.

  MODES-SAISIE n'est pas concerné : les Suivis n'existent qu'en saisie pro, et les listes partagées changent de même dans les deux modes.
- **Tests** :
  - `WidgetMappingTest.seules_les_listes_d_observateurs_se_filtrent_au_clavier` : `observers` et datalist d'utilisateurs, à choix simple et multiple, et pas les autres widgets ;
  - `DetailsReleveFormulaireTest.le_filtre_ignore_accents_et_casse` : les espaces de début et de fin ne comptent pas ;
  - `ObservateursAFiltrerTest` (JVM) : le choix simple, du menu au filtre, à partir de 20 noms ;
  - `DialogueChoixMultipleTest` (simulateur iOS, deux allures) : le filtre à partir de 20 noms, sans le focus, et jamais sans recherche ; « eric » ne garde qu'Éric Martin ; une coche masquée reste et part avec « Valider » ; « Aucun résultat » ; rouvert, le filtre est vide ; « Valider » et « Annuler » rendent le focus ; ouvert, le dialogue retire le focus à un autre champ, et la frappe va au filtre touché ; sous Android, la liste filtrée repart de son haut. Contre-épreuve : sans le focus rendu, les tests du focus échouent dans les deux allures ;
  - `ObservateursFormulaireTest` (simulateur iOS) : un observateur choisi parmi 22 en tapant, dans les deux allures, puis effacé par la croix ; sous 20 noms ou pour une autre liste, pas de clavier ; le dialogue des observateurs se filtre, pas celui des jeux de données ; sous iOS, la liste d'un champ au bas d'un écran de 400 pt vient à l'écran avec lui, une espace finale ne compte pas, et « OK » referme la liste.

  Contre-épreuve des corrections de la relecture du 27 novembre : le focus retiré à l'ouverture, le retour en haut de la liste, le défilement vers le champ et sa liste, et « OK », retirés ensemble, les cinq nouveaux tests d'écran échouent, chacun à son assertion, et eux seuls ; sans les espaces ôtées, le test du filtre et celui de l'écran de 400 pt échouent.

  Passent : l'APK de debug, `core` (1 242 tests sur la JVM, 1 237 sur le simulateur iOS), `ui` (180 sur la JVM, 36 sur le simulateur).
- **Pas encore essayé sur les téléphones** (A12, iPhone 16) : l'aspect des deux filtres, les dialogues clavier ouvert, et, sur l'iPhone 16, la liste d'un observateur bas dans l'écran une fois le clavier posé.

## 93. iOS : le champ Identifiant se déclare nom d'utilisateur pour l'app Mots de passe (28 novembre)

Question de l'utilisateur : « pourquoi sur l'iPhone, l'identifiant et le mot de passe ne sont pas proposés par l'appli Mots de passe ? », puis « vas-y » pour la première des deux étapes proposées.

- **La cause** : sous iOS, Compose dessine lui-même les champs. iOS ne voit qu'une zone de saisie invisible, celle du champ qui a le clavier, avec le type de contenu que Compose lui donne. Compose 1.12.2 tire ce type du clavier :
  - le champ Mot de passe, au clavier mot de passe, est déclaré `.password` ;
  - le champ Identifiant, au clavier ordinaire, n'a aucun type.

  Faute de type, iOS devine, mais ses heuristiques supposent l'identifiant et le mot de passe visibles ensemble, et iOS ne voit jamais qu'un des deux champs à la fois.
- **La correction** : le champ Identifiant de la connexion (Paramètres) se déclare nom d'utilisateur par l'option iOS de Compose `PlatformImeOptions { textContentType(UITextContentTypeUsername) }` (`OptionsClavierIdentifiant`, `ui/…/composants/Clavier.kt`, encore expérimentale). Seul le type de contenu est donné : le clavier, sans majuscule ni correction, ne change pas. Sous Android, rien ne change.
- **Ce qui reste** : iOS ne propose un compte au-dessus du clavier que pour les domaines associés à l'appli (« Associated Domains », `webcredentials:`), dont le site publie un fichier `apple-app-site-association` qui nomme l'appli. GeoMys n'en a aucun. La clé « Mots de passe » ouvre donc la liste de tous les mots de passe, où l'on choisit son compte. L'association avec le serveur de l'ANA, proposée comme seconde étape, n'est pas faite : l'utilisateur s'en tient là (« ça va comme ça »).

  MODES-SAISIE n'est pas concerné : la connexion est la même dans les deux modes.
- **Tests** :
  - `ClavierIdentifiantTest` (simulateur iOS) : l'identifiant se déclare nom d'utilisateur, explicitement, et ne donne aucune autre option iOS (clavier, majuscules, correction, saisie sécurisée, touche de retour). Il garde ainsi son clavier sans majuscule ni correction. Les autres types de champ n'ont pas d'option iOS. Le test lit les options par les propriétés que Compose publie sous iOS, encore expérimentales ;
  - `ClavierIdentifiantAndroidTest` (JVM) : sous Android, pas d'option de plateforme.

  Contre-épreuve : l'identifiant déclaré adresse électronique, le test iOS échoue.
- **Essayé par l'utilisateur sur l'iPhone 16** (version de debug) : « maintenant les champs proposent de choisir dans le coffre-fort ».

## 94. Changement de serveur ou de compte : test avant enregistrement, saisies en attente, utilisateur (29 novembre)

Question de l'utilisateur : « quand on change de serveur ou de compte sur le même serveur, est-ce que le rechargement des données est correct ? ». L'audit du jour (`AUDIT-2026-11-29-changement-serveur-compte.md`, local) a confirmé seize constats. L'utilisateur a demandé de corriger les six premiers, et, pour les saisies en attente, « un avertissement pour proposer Envoyer, Supprimer, Annuler ».

- **Test avant enregistrement (C1).** Un autre serveur ou un autre compte se teste sans être enregistré (`GeoNatureAuth.essayerConnexion`, qui n'écrit rien).
  - Un échec ne change rien, qu'il vienne d'une faute de frappe ou de l'absence de réseau. Les données, les sélections et l'utilisateur de la connexion enregistrée restent ; les champs gardent ce qui a été tapé. Avant, l'enregistrement et la purge précédaient le test : hors réseau, Paramètres ne se quittait plus.
  - Une réussite demande confirmation s'il y a quelque chose à perdre (données chargées, saisies en attente), et sinon s'applique aussitôt.
  - L'enregistrement (`enregistrerConnexion`, qui purge) précède l'écriture de l'essai (`enregistrerEssai` : utilisateur, version, compatibilité).
  - Un nouveau mot de passe seul, et la première configuration, gardent l'ancien flux : enregistrement, puis test (M29).
- **Une confirmation pour le serveur comme pour le compte.** « Changer de serveur ? » reste. « Changer de compte ? » est nouveau : les sélections et les données propres au compte sont effacées, les taxons restent. « Annuler » remet les champs, et l'écran tel qu'avant l'édition : sections, versions, et plus de résultat du test d'une autre connexion.
- **Saisies en attente.** Le message les compte par module (OccTax, Suivis, OccHab) et propose trois choix.
  - « Envoyer » : tout part avec la connexion enregistrée, donc vers l'ancien serveur et sous l'ancien compte, sous un voile qui bloque l'écran (`envoyerToutCeQuiAttend`, `envoi/ToutCeQuiAttend.kt`).
    - Le changement n'a lieu que si tout est parti. Sinon la question revient, avec ce qui reste et la raison : pas de réseau, saisie sans espèce reconnue, pas de droit de création…
    - « Envoyer » n'est proposé que si la connexion enregistrée le permet : mot de passe connu, serveur pris en charge.
    - L'avertissement « Donnée exceptionnelle » n'est pas vérifié ici : il n'est qu'indicatif.
  - « Supprimer » : une seconde question, puis seules les saisies en attente quittent le téléphone (`supprimerToutCeQuiAttend`), avec leurs seuls médias, puis le changement.
    - Restent : les saisies envoyées, les importées, et les stations OccHab déjà envoyées. Une station envoyée puis modifiée reprend sa version envoyée.
    - La suppression est refusée pendant un envoi. Une écriture ratée laisse la connexion telle quelle et le dit.
  - « Annuler » : rien ne change.

  Une saisie ne peut donc plus partir vers un autre serveur, ni sous un autre compte, que le sien (C2, et M49 pour les changements à venir). Conséquence voulue : un serveur qui change seulement d'adresse ne garde plus les saisies en attente. Il faut les envoyer avant, à l'ancienne adresse ; si elle ne répond plus, restent « Supprimer » et « Annuler ».
- **La coche et « Charger » (C4).**
  - ✓ sur une configuration incomplète passe, pour un autre serveur ou un autre compte, par le même test et la même question. Elle refuse une adresse vide ou invalide : vide, elle effaçait tout. Sur une configuration complète, rien ne change (M46).
  - « Charger » refuse une connexion modifiée : il l'enregistrait sans test.
  - Les sections restent masquées tant que la connexion est modifiée, même si un chargement ou une vérification de version se termine entre-temps.
  - Pas de changement de serveur ni de compte pendant un chargement (C10, en partie).
- **Utilisateur connecté (C3, C9).** Un changement de serveur ou de compte efface l'id_role, le nom et l'organisme de l'ancien. Le test réussi écrit ceux du nouveau. La synchro les réécrit depuis son propre login, même si l'étape des nomenclatures échoue ; avant, elle jetait l'id_role. « Vider le cache » et un nouveau mot de passe les gardent.
- **Relevé OccHab précédent (C7).** Il est effacé au changement de serveur ou de compte : la première station repart des valeurs par défaut du serveur, et non plus de l'observateur et des nomenclatures de l'ancienne identité. « Vider le cache » et un nouveau mot de passe le gardent.
- **Impasse « Taxons déjà à jour » (C8).** Une liste restée incomplète qui n'est plus à charger ne verrouille plus Paramètres : celle du jeu de l'ancien compte, par exemple, ou une liste abandonnée. Le chargement « déjà à jour » que prescrit le bandeau lève son verdict. Celui des listes des Suivis reste quand le chargement ne les a pas lues (saisie simplifiée), car le mode pro en a besoin.
- **Comptes.** Ce que comptent l'accueil et la question est exactement ce que « Supprimer » efface. Une donnée des Suivis restée « en cours d'envoi » (application fermée pendant l'envoi) compte désormais sur l'accueil et dans « Mes visites ». Son « Tout envoyer » la reprend.
- **Relecture du 29 novembre** (quatre relecteurs, puis un sceptique par constat), corrections :
  - sous iOS, l'alerte revient après un « Envoyer » vite répondu, car chaque question porte un nouveau numéro ;
  - les messages d'une suppression refusée ou inachevée sont justes ;
  - le verdict des listes des Suivis est gardé en saisie simplifiée ;
  - « Tout envoyer » de « Mes visites » s'ouvre pour une donnée restée « en cours d'envoi » ;
  - le message OccHab de « Supprimer » est juste.
- **Restent ouverts** : C11 à C16 (adresse TaxHub de secours, chargement simplifié en échec partiel, droits gardés quand leur relecture échoue, nomenclatures effacées au changement de compte, verdict « Donnée exceptionnelle », messages de l'ancienne connexion).

  MODES-SAISIE n'est pas concerné : la connexion est la même dans les deux modes.
- **Tests** :
  - `ChangementServeurTest` (JVM, 16 tests), avec un serveur simulé à deux serveurs et deux comptes :
    - le serveur puis le compte, testés avant la question et appliqués seulement après le oui ;
    - le test raté, et hors réseau, qui ne change rien ;
    - Envoyer vers l'ancien serveur sous l'ancien compte, puis le changement ;
    - l'envoi incomplet, et l'envoi sans rien d'envoyable, qui reposent la question ;
    - Supprimer et sa seconde question ;
    - la coche sur une configuration incomplète, l'adresse vide, « Charger » refusé.
  - Socle :
    - `GeoNatureAuthTest` (essai pur) ;
    - `ParametresGeoNatureTest` (identité et relevé OccHab effacés) ;
    - `UtilisateurDeLaSynchroTest` et `SyncRunnerTest` (id_role repris par la synchro) ;
    - `ListeIncompleteTest` (C8, et verdict des Suivis gardé) ;
    - `ToutCeQuiAttendTest` et `EnvoiGroupeTest` ;
    - tests des stores (`SortieStoreTest`, `OutboxMonitoringTest`, `OccHabSaisieStoreTest`, `MediasOrphelinsTest`, `EnvoisEnAttenteTest`).

  Passent : `core` (1 280 tests sur la JVM, 1 275 sur le simulateur iOS), `ui` (190 sur la JVM, 38 sur le simulateur), l'APK de debug.
- **Essayé sur les téléphones par l'utilisateur** (signalé le 2 décembre) : aucun problème remonté.

## 95. Champs additionnels OccTax : listes, choix multiples et taxon de nouveau utilisables (14 décembre)

Signalé par des utilisateurs d'un autre serveur, sous Android, en saisie multi-taxons : « impossible de sélectionner une valeur pour les champs additionnels », les autres champs allant bien. Leur serveur n'a, dans ses champs additionnels OccTax, que des listes, un choix multiple, des nombres et des textes. L'appli les lisait correctement : le défaut était dans l'affichage. Rapport détaillé : `AUDIT-2026-12-14-champs-additionnels.md` (local). Défaut présent depuis dd2b707 (21 octobre), donc dans toutes les versions publiées.

- **Listes et taxon.** L'état des champs additionnels (`EtatChampsAdditionnels`, dans `core`) n'est pas observable : chaque saisie redessine la liste des champs, et chaque champ est `@NonSkippableComposable`. Les fonctions à part qui dessinent une liste (`ListeAndroid`, `ListeIos`), un choix multiple (`ChoixMultipleAndroid`, `ChoixMultipleIos`) ou un taxon (`ChampTaxonAndroid`, `ChampTaxonIos`) recevaient toujours les mêmes paramètres : Compose les sautait.
  - Une liste enregistrait le choix mais montrait toujours l'ancienne valeur (« Non renseigné », par exemple). « Valider » enregistrait le dernier choix : des relevés envoyés peuvent porter une valeur que l'écran ne montrait pas.
  - Le champ taxon perdait chaque lettre tapée : aucun taxon ne pouvait être choisi.
  - Correctif : ces fonctions, et `DialogueMultiple`, sont à leur tour `@NonSkippableComposable`.
- **Choix multiple.** Son dialogue était composé à l'endroit du champ, dans le formulaire qui défile. Sous Android, le voile et la carte s'inséraient sous le champ ; sous les deux allures, la liste des options (en `weight`) n'avait aucune hauteur : il ne restait que le titre et les boutons. Correctif : `DialogueMultiple` pose le dialogue dans une fenêtre au-dessus de tout l'écran (`Popup` en son coin, qui reste le temps de la disparition animée). Retour sous Android ferme la fenêtre comme « Annuler ». Les Suivis posaient déjà ce dialogue à la racine de l'écran.
- **Écrans concernés** : tous ceux qui montrent des champs additionnels OccTax (détails du relevé, écran intercalé, caractérisation, dénombrement, fiche de la saisie simplifiée). Sous iOS, les listes à choix unique des détails du relevé, dessinées en ligne, allaient déjà.
- **Tests** : `ChampsAdditionnelsDetailsReleveTest` (simulateur iOS, allures Android et iOS) tape, coche, choisit dans une liste, dans un choix multiple et tape un taxon, puis relit l'écran et ce que « Valider » enregistre. Avant correctif, la liste, le choix multiple et le taxon échouaient ; après, les 9 tests passent. Passent aussi : `ui` (190 sur la JVM).
- **Essayé par l'utilisateur sur l'A12** (debug, 14 décembre) : « c'est ok ». Pas essayé sur l'iPhone 16.

  MODES-SAISIE n'est pas concerné : les champs additionnels se comportent de même dans les deux modes.

## 96. Monitoring seul : Paramètres se quitte ; la position sur les cartes des Suivis, d'OccHab et de Maps Manager (24 décembre)

Tickets n° 9 et n° 8. Publié dans la 2.3.0.

- **Compte sans jeu de données d'OccTax (n° 9).** Paramètres exigeait un jeu de données, une liste et un observateur, qui ne servent qu'à OccTax, et le bouton « Monitoring » de l'accueil attendait la même chose.
  - Un compte dont le serveur dit qu'il n'a aucun jeu de données d'OccTax où saisir, mais dont des protocoles sont chargés (`suivisSeuls`), n'a plus rien à y choisir : ni barre rouge, ni blocage. « Monitoring » s'ouvre, la pastille des Paramètres est verte. Les saisies OccTax et OccHab restent grisées.
  - Les taxons restent exigés, et une liste incomplète bloque toujours.
  - Dès qu'un jeu de données d'OccTax est proposé, rien ne change.
  - Si les jeux de données n'ont pas pu être chargés, Paramètres reste bloqué, même avec des protocoles : des caches vides ne disent pas si le compte n'a aucun jeu ou si leur chargement a échoué. Le chargement enregistre donc la réponse du serveur (`sansJeuOcctax`) : aucun jeu visible, ou aucun où saisir. Un rechargement en échec garde la réponse précédente ; un changement de serveur ou de compte et « Vider le cache » l'oublient.
  - Un compte sans jeu dont les données ont été chargées par la 2.2.6 ou avant doit les recharger une fois.
  - Le compte-rendu du chargement signale maintenant les droits de saisie non reçus (« Droits de saisie sur les jeux de données (non reçus) ») quand le téléphone n'en a aucun : aucun jeu n'était alors proposé, sans explication.
  - Retester sa connexion, sans jeu de données, ne masque plus le résumé du chargement.
  - En saisie simplifiée, le mode d'une nouvelle installation, les protocoles ne se chargent pas : Paramètres reste bloqué, mais son message dit de choisir le mode Pro, puis de recharger les données.
- **Position sur les cartes (n° 8).** La carte d'un protocole, d'un groupe de sites ou d'un site savait montrer la position, mais ne demandait pas l'autorisation de localisation : sous Android, elle restait sans position tant que l'autorisation n'avait pas été donnée ailleurs. La carte OccHab et Maps Manager avaient le même défaut. Les trois la demandent à leur ouverture (`DemandeLocalisationALOuverture`), une seule fois : pas de nouveau au retour d'une fiche ouverte par-dessus. Carte des Suivis : nouveau bouton « Centrer sur ma position », au-dessus du choix du fond, comme sur l'Explorer.
- **Tests** : `SyncRunnerTest`, `ListeIncompleteTest`, `SelectionsObligatoiresTest`, `ChangementServeurTest`, `AccueilSimplifieTest`. La demande d'autorisation et le bouton de la carte n'ont pas de test automatique.
- **Essayé sur un Galaxy S22 (Android 16, debug, 24 décembre)**, avec un vrai compte et l'autorisation retirée avant chaque essai : la demande s'affiche à l'ouverture de Maps Manager, de la carte OccHab et de la carte d'un protocole ; accordée, la position s'affiche. Carte des Suivis : après un refus, rien n'est redemandé au retour de la fiche d'un site, et « Centrer sur ma position » dit « Position GPS pas encore disponible » ; accordée, il recentre la carte. Compte limité à Monitoring (10 jeux de données pour les visites de Chronoventaire, aucun pour OccTax) : « Configuration complète » s'affiche, Paramètres se ferme, l'accueil n'active que Monitoring, et une nouvelle visite propose les 10 jeux de données (visite annulée, rien d'enregistré). Pas essayé : un compte à qui le serveur ne renvoie aucun jeu de données, un chargement en échec, l'iPhone.

## 97. Listes déroulantes : les noms longs se lisent en entier (24 décembre)

Ticket n° 2 : dans les listes, un nom de jeu de données trop long était coupé (« 113024 - RNCFS d'Orlu - Inventaire ciblé d… »), et deux jeux au même début ne se distinguaient pas. Publié dans la 2.3.0.

- **Les lignes passent à la ligne**, au lieu du défilement latéral proposé dans le ticket : tous les noms se comparent d'un coup d'œil, sans attendre. Une ligne garde 48 dp au moins.
- **Listes concernées** (Android) : celle des champs qui se filtrent au clavier (`LigneListeAndroid` : Paramètres, détails du relevé et d'une station, habitats, observateurs des Suivis, taxon d'un champ additionnel), que la liste des Paramètres reprend désormais au lieu de sa copie, et celle des champs sans clavier (`ListeDeroulante` : choix des Suivis, nomenclatures, champs additionnels, OccHab). Dans cette dernière, le champ refermé montre aussi le nom entier.
- **iOS** : la liste des Paramètres n'est plus limitée à deux lignes, le champ refermé de `ListeDeroulante` non plus à une. Son menu, celui du système, n'a pas changé.
- Reste sur une ligne : le champ refermé des listes qui se filtrent au clavier, parce qu'on y tape.
- **Tests** : pas de test automatique, c'est de l'affichage. Suites passées : `core` (1 286) et `ui` (201).
- **Essayé sur un Galaxy S22 (Android 16, debug, 24 décembre)** : jeux de données de Paramètres et d'une visite de Chronoventaire. Pas essayé sur iPhone.

## 98. Saisie multi-taxons : le marqueur se montre au centre de la carte dès « + » (24 décembre)

Ticket n° 5 : « + » proposait aussitôt « Valider ce point » sans rien montrer sur la carte, alors que valider sans toucher prenait déjà le centre de la carte. Publié dans la 2.3.0.

- **Le marqueur s'affiche au centre dès « + »** (`pointAuCentre`, `PointAuCentre`) et y reste quand la carte bouge ou zoome : il montre le point que la validation prendrait, dont la règle ne change pas.
- Un toucher le pose à l'endroit touché, comme avant ; un appui long le glisse et le pose où on le lâche. Une ligne ou un polygone n'en ont pas.
- OccHab n'est pas concerné : une station exige un point posé.
- **Tests** : `PointAuCentreTest` (3). Suites passées : `core` (1 286) et `ui` (201).
- **Essayé sur un Galaxy S22 (Android 16, debug, 24 décembre)** : « + », carte déplacée, toucher, glisser, mode ligne, « Annuler ». Pas essayé sur iPhone.

## 99. OccTax : l'heure du relevé se remplit seule, à côté de sa date (24 décembre)

Ticket n° 6 : l'heure d'un relevé n'était enregistrée que si on la tapait, sous le « + » des détails. Publié dans la 2.3.0.

- **Un nouveau relevé prend l'heure de sa création**, au début et à la fin : le web refuse une heure de début sans heure de fin et recopie l'une dans l'autre. Conditions : le serveur montre l'heure de début (`heuresVisibles`) et propose la date du jour, et la date n'a pas été choisie. Sinon, pas d'heure, comme avant. Une heure des détails communs l'emporte.
- **La date est fixée avec l'heure** : un relevé ouvert à 23 h 50 dont la première espèce est ajoutée après minuit garde la date de la veille.
- **Changer la date retire l'heure automatique** ; on peut en choisir une. Une heure choisie reste. Une heure effacée ne revient pas, ni sur les espèces suivantes, ni au relevé rouvert.
- **Mono-taxon** : chaque « + » est un relevé et prend l'heure du moment. Les détails de la série la montrent : validée telle quelle, chaque « + » garde la sienne ; choisie, elle vaut pour toute la série ; effacée, aucun « + » n'en a. « Continuer la saisie » poursuit de même ; si le dernier relevé porte la date d'un autre jour, sans heure choisie, les suivants n'en ont pas.
- **Champs** (demande du 24 décembre) : l'heure de début est à côté de la date de début, celle de fin à côté de la date de fin (`ChampHeure`). Toucher l'heure ouvre le sélecteur du système, « ✕ » l'efface ; on ne la tape plus au clavier. Le « + » ne montre plus que la date et l'heure de fin ; il est ouvert d'emblée si elles diffèrent du début. Une heure de fin égale à celle de début la suit. iOS : le sélecteur d'heure des Suivis, sur la ligne de la date.
- La saisie enregistrée ne dit pas si l'heure est automatique ou choisie : une heure est tenue pour automatique si début et fin sont égaux à l'heure de la date du relevé ou de l'observation (`heuresAuto`).
- **Tests** : `ReleveEnCoursTest`, `SaisieMonoTest`, `DetailsReleveFormulaireTest`, `ChampsDuServeurOcctaxTest`. Suites passées : `core` (1 295) et `ui` (203).
- **Essayé sur un Galaxy S22 (Android 16, debug, 24 décembre)**, sur un serveur qui montre les heures : heure du moment à côté de la date sur un nouveau relevé et dans les détails d'une série mono-taxon ; date et heure de fin sous le « + » ; heure choisie dans l'horloge, puis effacée ; date changée, l'heure s'en va, puis une autre est choisie. Rien n'a été enregistré ni envoyé. Pas compilé ni essayé pour iPhone.

## 100. Paramètres : plusieurs observateurs par défaut (24 décembre)

Ticket n° 3 : les Paramètres ne gardaient qu'un observateur par défaut ; une équipe devait se ressaisir dans les détails. Publié dans la 2.3.0.

- **Paramètres** : « Observateurs par défaut » se remplit comme les observateurs de « Détails du relevé » : une liste qui se filtre au clavier en ajoute, « ✕ » en retire. Au départ, l'utilisateur connecté ; il se retire aussi, si un autre est choisi, et revient quand le dernier est retiré. Le réglage d'une version précédente est repris tel quel (`observateursDefautAutres` garde les suivants à part).
- **OccTax** : un nouveau relevé, et chaque « + » du mono-taxon, reprend tous les observateurs par défaut. **Ils sont fixés à la création** : avant, un relevé dont « Détails » n'avait pas été ouvert ne les prenait qu'à l'envoi, et serait parti avec l'équipe réglée ce jour-là. Observateurs en texte libre : leurs noms, séparés par des virgules.
- **Monitoring** : le champ `observers` d'un formulaire prend ceux que propose le protocole, le premier s'il n'en accepte qu'un ; aucun, l'utilisateur connecté, comme avant.
- **OccHab** : la première station prend le premier observateur par défaut que propose la liste d'OccHab, dont le formulaire n'en accepte qu'un. Le web n'en met aucun. Les stations suivantes reprennent toujours la précédente.
- **Saisie simplifiée** : inchangée, seul l'utilisateur connecté est proposé (demande du 16 novembre) ; ceux qui ont été choisis en mode pro restent.
- Le déterminateur reste l'utilisateur connecté.
- **Tests** : `GeoNatureConfigTest`, `ReglesSelectionOcctaxTest`, `ReleveEnCoursTest`, `SaisieMonoTest`, `NouvelleVisiteTest`, `FormulairesOccHabTest`, `SelectionsObligatoiresTest`, `JeuxPersonnelsTest`. Suites passées : `core` (1 300) et `ui` (203).
- **Essayé sur un Galaxy S22 (Android 16, debug, 24 décembre)** : un second observateur ajouté dans les Paramètres, puis retiré ; les deux repris dans les détails d'un nouveau relevé et dans une visite de Chronoventaire ; l'observateur d'une première station OccHab rempli (son nom n'a pas été relevé). Rien n'a été enregistré ni envoyé pendant ces essais. Pas compilé ni essayé pour iPhone.

## 101. Choix de l'espèce : un seul champ, toutes espèces, par débuts de mots (24 décembre)

Ticket n° 4 : il fallait choisir un groupe, puis dire si l'on cherchait en français ou en latin, avant de taper un nom. Publié dans la 2.3.0.

- **« Toutes espèces »**, premier bouton de la palette des groupes, en multi-taxons et en mono-taxon : il réunit les espèces de tous les groupes. L'espèce choisie prend son vrai groupe (`TaxRefCache.groupeDe`) ; un lichen, à la fois dans « Plante » et « Fonge », prend « Fonge », comme dans l'Explorer. Le choix est mémorisé comme un groupe ; au départ, c'est toujours Oiseau.
- **Débuts de mots** : « pou ve » propose « Pouillot véloce », « car syl » « Carex sylvatica ». D'abord les noms qui commencent par le texte, puis ceux dont les mots commencent ainsi dès le premier, puis plus loin, puis ceux qui le contiennent. Le champ d'espèce des Suivis cherche de même.
- **Français et latin ensemble** : le champ cherche toujours dans les deux langues, sans rien basculer.
- **L'interrupteur « Nom scientifique » reste** (demande du 26 décembre), à sa place et avec le réglage de la version publiée, mais il ne limite plus la recherche. Il choisit le nom montré en premier, l'autre dessous, et gardé dans le relevé, donc envoyé (`nom_cite`) : « pou ve » donne « Pouillot véloce » ou « Phylloscopus collybita ». Les noms de cette langue passent devant à rang égal. Sans nom français, l'espèce garde son nom scientifique. Une espèce déjà reconnue change de nom quand on le bascule.
- **Même nom dans les deux langues** : « Arion » est un papillon en français, un genre de limaces en latin. L'interrupteur tranche, dans la liste comme pour un nom tapé en entier (18 noms de ce genre dans la liste 100 du téléphone d'essai).
- **Libellé du champ** : « Espèce (Toutes espèces) » dans les deux saisies, sur une ligne. En multi-taxons, « Espèce observée (…) » passait sur deux lignes pour « Toutes espèces » (demande du 26 décembre), et devait le faire pour « Autres invertébrés », plus long.
- **Pas de réglage** « Avec filtres / Sans filtres / les 2 », que proposait le ticket : le bouton s'ajoute aux groupes.
- **Dictée** : elle attend les noms français, ou les scientifiques s'il n'y a qu'eux ; un nom scientifique se reconnaît au son du nom entier. Les noms se découpent sans expressions régulières, trop lentes sur 130 000 noms ; les clés obtenues sont celles de la version précédente sur les 131 586 noms comparés.
- **Limites** : les taxons sans groupe ne sont pas dans « Toutes espèces », ils n'étaient pas proposés avant non plus (377 des 100 466 taxons de la liste 100 du téléphone d'essai : bactéries, protozoaires, chromistes). « oe » ne trouve pas « œ », comme avant.
- **Tests** : `ToutesEspecesTest`, `SuggestionsTest`, `ProposeEgaleAccepteTest`, `SuggestionPorteSonCdNomTest`, `DicteeParLeSonTest`, `TaxRefServiceVoixTest`, `VocabulaireDicteeTest`, `VersionApresEcritureGroupesTest`, `TaxonSansCleTest`, `ChampEspeceReglesTest`. Suites passées : `core` (1 312) et `ui` (208).
- **Mesuré sur un Galaxy S22 (Android 16, debug, 24 décembre)**, « Toutes espèces », 131 520 lignes : 1,3 s pour préparer la liste, une fois ; 0,1 à 0,3 s à la première lettre, moins de 0,1 s aux suivantes ; 1,9 s à la première recherche par le son, moins de 0,2 s ensuite. Mesuré avant le retour de l'interrupteur, qui n'ajoute de temps sensible qu'à la première lettre (sur PC, 20 à 50 ms de plus).
- **Essayé sur le même téléphone, avant le retour de l'interrupteur** : « pou ve » et « car syl » en multi-taxons ; en mono-taxon, « carex sylvatica » choisi jusqu'à sa fiche, et « phy col » chez les oiseaux. Rien n'a été enregistré ni envoyé.
- **Interrupteur essayé sur le même téléphone (26 décembre)** : allumé, « pou ve » et « phy col » donnent le nom scientifique en premier ; une espèce choisie change de nom et reste reconnue ; le réglage pris en mono-taxon se retrouve en multi-taxons. La liste, ouverte au-dessus du champ, recouvre l'interrupteur : il faut la refermer pour le toucher. Rien n'a été enregistré ni envoyé.
- **Essayé ensuite sur un Galaxy S22 (Android 16, debug 2.3.0, 26 décembre)** : la dictée au micro fonctionne ; le champ d'espèce des Suivis, dans une observation des piégeages passifs, trouve le Grillon champêtre (« gri cha »), *Gryllus campestris* (« gry ca ») et *Carex sylvatica* (« car syl »). Pas compilé ni essayé pour iPhone.

## 102. Monitoring : le déterminateur et tous les champs « observateurs » se remplissent (26 décembre)

Ticket n° 1 : mettre par défaut l'utilisateur connecté comme observateur et déterminateur. Publié dans la 2.3.0.

- **Observateurs** : ils n'étaient remplis que si le protocole déclare ce champ avec le widget `observers`. Trois des quinze protocoles du téléphone d'essai le déclarent en `datalist` d'utilisateurs (pelotes de réjection, pelouses sèches, piégeages passifs) : le champ y restait vide. Il prend maintenant les observateurs par défaut des Paramètres, sinon l'utilisateur connecté.
- **Déterminateur** : l'utilisateur connecté, comme en OccTax, même si d'autres observateurs par défaut sont choisis. Le formulaire web du module ne le fait pas.
- **Quel champ est un déterminateur** : le module n'en définit pas, chaque protocole le nomme. Règle choisie : un champ qui propose une liste d'utilisateurs et dont le code commence par « determin ». Elle trouve les trois des protocoles lus (`determiner` dans STERF et piégeages passifs, `determinateur` dans pelotes de réjection), et pas les méthodes de détermination.
- Une `datalist` ne montre que ses options : si l'utilisateur connecté n'est pas dans la liste du protocole, le champ reste vide. Une valeur posée par le protocole, ou celle d'une saisie rouverte, reste.
- **Tests** : `NouvelleVisiteTest`. Suites passées : `core` (1 313) et `ui` (208).
- **Essayé sur un Galaxy S22 (Android 16, debug, 26 décembre)** : nouvelle visite de « Pelotes de réjection », où « Observateurs » et « Déterminateurs », vides avant la correction, portent l'utilisateur connecté. Visite annulée, rien d'enregistré ni d'envoyé. Dans la 2.3.0, le déterminateur d'une nouvelle observation des piégeages passifs, ouverte depuis une visite existante puis quittée sans l'enregistrer, porte aussi l'utilisateur connecté. Pas essayé : celui de STERF, qui n'a aucune visite sur le serveur utilisé pour ces essais. Pas compilé ni essayé pour iPhone.

## 103. Verrouiller un champ d'une espèce à la suivante (26 décembre)

Ticket n° 7 : la fonction d'Occtax-mobile qui verrouille des champs entre plusieurs saisies, par exemple la technique d'observation lors d'un point d'écoute. Publié dans la 2.3.0.

- **Un cadenas au bout du libellé** des champs de la fiche de l'observation, en mode pro comme en mode simplifié. Fermé, il garde la valeur du champ : chaque nouvelle espèce du même groupe la prend dès son ajout, dans le relevé en cours et dans les suivants, en multi-taxons comme en mono-taxon.
- **Repris d'Occtax-mobile** (code lu dans `PnX-SI/gn_mobile_occtax`, branche `master`, le 26 décembre) : un cadenas par champ ; les valeurs vont par règne et groupe (group2_inpn) ; une valeur que le serveur ne propose pas pour l'espèce laisse place à la valeur par défaut ; rien n'est écrit, tout s'oublie à la fermeture de l'appli.
- **Choix propres à GeoMys** :
  - les cadenas prennent effet à la validation de la fiche ; une fiche abandonnée ne change rien ;
  - rouvrir une ancienne observation ne lui impose pas la valeur verrouillée ; si elle en porte une autre, son cadenas est ouvert, et la valider ne change pas le verrou ;
  - changer de serveur, de compte ou de mode de saisie oublie les verrous ;
  - les cadenas sont au premier dénombrement ; un dénombrement ajouté en reprend les valeurs verrouillées.
- **Champs concernés** : les nomenclatures de la caractérisation et du dénombrement, et le déterminateur. **Pas la preuve d'existence** (« Oui » demande une preuve, propre à chaque observation), ni le commentaire ni les champs additionnels, qu'Occtax-mobile sait en partie verrouiller, ni les nombres et les médias.
- Un libellé trop long pour sa colonne se réduit au lieu de passer sous le cadenas (« Objet du dénombrement »).
- **Code** : `occtax/VerrousChamps` (règle), `ui/occtax/EtatVerrous` (cadenas d'une fiche). Icônes `ic_lock` et `ic_lock_open` de Material Icons (Apache 2.0).
- **Tests** : `VerrousChampsTest` (4), `SaisieSimplifieeEcransTest` (2 de plus). Suites passées : `core` (1 317) et `ui` (210).
- **Essayé sur un Galaxy S22 (Android 16, debug, 26 décembre)**, en mono-taxon et mode pro, rien d'enregistré ni d'envoyé : « Entendu » verrouillé pour le Merle noir, repris par la Mésange bleue dans une nouvelle saisie, pas par le Renard roux ; oublié après la fermeture de l'appli. Puis, dans la 2.3.0, en multi-taxons, en mode pro et en mode simplifié : « Entendu » verrouillé pour le Merle noir, repris par la Mésange bleue, pas par le Renard roux. En mode pro, il est aussi repris dans le relevé suivant (Rougegorge familier) et ne l'est plus une fois le cadenas rouvert (Pinson des arbres). Rien d'envoyé. Pas compilé ni essayé pour iPhone.

## 104. Relecture de la 2.3.0 : six corrections (27 décembre)

Défauts trouvés en relisant les § 99 à 103, corrigés avant la publication de la 2.3.0.

- **Multi-taxons, « Nom scientifique »** : activé sur un nom tapé en entier et reconnu, il refermait la liste, où l'espèce s'ajoute en la touchant. La liste ne se referme plus que sur une espèce déjà choisie (`EtatChampEspece.basculerNomScientifique`).
- **Monitoring, saisie rouverte** : un déterminateur laissé vide y prenait l'utilisateur connecté, et partait avec. Il n'est plus rempli que dans une nouvelle saisie, enchaînement compris ; de même pour les observateurs par défaut des Paramètres et un champ `observers` en `datalist`. Un widget `observers` vide reçoit toujours l'utilisateur connecté, comme dans la 2.2.6.
- **Série mono-taxon reprise** : une heure saisie égale à celle du « + » passait pour celle de sa création, et les « + » suivants prenaient l'heure du moment. L'observation dit maintenant si son heure a été posée à la création (`Observation.heuresAutoReleve`), au lieu de le déduire ; une heure choisie dans « Détails » compte comme saisie, même si c'est la même. Les séries commencées avec une version d'essai de la 2.3.0 gardent, une fois reprises, l'heure de leur dernier « + ».
- **Cadenas et premier dénombrement supprimé** : le cadenas fermé passait au suivant et retenait sa valeur. La valeur verrouillée reste celle du dénombrement supprimé ; le cadenas ne se montre fermé sur le suivant que s'il porte la même (`EtatVerrous.changerPremier`).
- **« Toutes espèces » sans index des groupes** : index absent, illisible ou vide, rien n'était proposé et la palette était vide. Il est refait des groupes et des règnes en cache (`TaxRefCache.chargerIndexTaxon`).
- **Noms français coupés à leur virgule** : TaxRef sépare les noms par des virgules, mais quelques-uns en contiennent une. « po ve » proposait « à points de devant jaunes & milieu du ventre fauve », la fin du nom de *Macrophya rufipes*. Une suite qui commence par « à », « a », « avec » ou « sans », une suite en minuscule qui contient « & » et la fin d'une parenthèse restent avec ce qui précède (`TaxRefCache.recollerNoms`). Les noms et les clés déjà en cache sont recollés à la lecture : rien à recharger.
- **Tests** : `ChampEspeceReglesTest`, `NouvelleVisiteTest`, `SaisieMonoTest`, `ChampsDuServeurOcctaxTest`, `SaisieSimplifieeEcransTest`, `AllerRetourJsonTest`, `ToutesEspecesTest`.
- **Les quatre premières essayées par l'utilisateur sur un Galaxy A12 et un iPhone 16** (debug, 27 décembre) : « tests ok ».
- **Les deux dernières essayées par l'utilisateur sur les deux mêmes téléphones** (debug, 27 décembre) : « tests ok ».
