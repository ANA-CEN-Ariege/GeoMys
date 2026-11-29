/*
 * GeoMys — application de saisie naturaliste pour GeoNature, Android et iOS.
 * Copyright (C) 2026 ANA - CEN Ariège
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

// Porté de GeoMys-Android @ cdd5196 (app/src/main/java/fr/ariegenature/geomys/network/GeoNatureSync.kt) :
// HttpURLConnection remplacé par ClientsGeoNature, org.json par son portage, Gson par
// listeDepuisJson pour relire les caches des réglages, AtomicInteger par celui d'atomicfu,
// android.util.Log par Journal. L'objet devient une classe sur ses services ; ses fonctions pures
// passent dans son compagnon. Les annulations de coroutine ne sont plus avalées par les
// `catch (e: Exception)`.

package fr.ariegenature.geomys.network

import fr.ariegenature.geomys.journal.Journal
import fr.ariegenature.geomys.json.JSONArray
import fr.ariegenature.geomys.json.JSONObject
import fr.ariegenature.geomys.model.GeoNatureDataset
import fr.ariegenature.geomys.model.GeoNatureListe
import fr.ariegenature.geomys.model.Taxon
import fr.ariegenature.geomys.network.http.ClientsGeoNature
import fr.ariegenature.geomys.network.http.get
import fr.ariegenature.geomys.occtax.DisponibiliteProfils
import fr.ariegenature.geomys.store.GeoNatureConfig
import fr.ariegenature.geomys.store.NomenclatureCache
import fr.ariegenature.geomys.store.NomValeur
import fr.ariegenature.geomys.store.TaxRefCache
import fr.ariegenature.geomys.store.TaxRefEntry
import fr.ariegenature.geomys.store.TaxrefRestriction
import fr.ariegenature.geomys.store.io.listeDepuisJson
import io.ktor.client.statement.bodyAsText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class GeoNatureSync(
    private val auth: GeoNatureAuth,
    private val clients: ClientsGeoNature,
    private val taxRef: TaxRefCache,
    private val nomenclatures: NomenclatureCache,
    private val browse: GeoNatureBrowse,
) {

    suspend fun verifierVersionTaxRef(config: GeoNatureConfig): String? =
        withContext(Dispatchers.IO) {
            try {
                val reponse = clients.get("${config.urlTaxhub}/api/taxref/version", timeoutMs = 5000)
                if (reponse.status.value != 200) return@withContext null
                val obj = JSONObject(reponse.bodyAsText())
                obj.opt("version")?.toString()
                    ?: obj.opt("taxref_version")?.toString()
                    ?: obj.opt("num_version")?.toString()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { null }
        }

    /** Un taxon brut renvoyé par /api/taxhub/api/taxref, avant agrégation dans le cache. */
    private class ItemTaxon(
        val cdNom: Int, val lbNom: String, val nomVernRaw: String,
        val group2: String, val group1: String, val regne: String,
        val listesSupplementaires: List<Int>,
        val group3: String = "",
        /** `nom_valide` de TAXREF. */
        val nomValide: String = "",
    )

    /** Résultat du téléchargement (toutes pages) d'UNE liste de taxons. [ok] = pagination
     *  menée à TERME (dernière page atteinte) — pas seulement « au moins une page reçue » :
     *  une coupure réseau à la page N laisserait sinon une liste tronquée marquée
     *  synchronisée, et l'autocomplétion hors-ligne perdrait silencieusement des taxons. */
    private class ResultatListe(val idListe: Int, val ok: Boolean, val items: List<ItemTaxon>)

    /** Télécharge tous les taxons d'une liste (paginé). Ne touche AUCUN état partagé → peut
     *  tourner en parallèle ; l'agrégation est faite ensuite séquentiellement par l'appelant. */
    /** Les attentes avant chaque nouvelle tentative d'une page de liste en échec : une page est donc
     *  demandée jusqu'à trois fois. Un accroc du réseau (VPN, 4G) ne doit pas rendre une liste
     *  incomplète et bloquer la saisie (demande du 15 novembre 2026). */
    internal var delaisReprisePage: List<Long> = listOf(1_000L, 3_000L)

    /** Les demandes de pages restées SANS AUCUNE réponse du serveur (connexion impossible, délai
     *  dépassé), d'affilée et toutes listes confondues, pendant le chargement en cours ; une réponse,
     *  même en erreur, les remet à zéro. */
    private val sansReponseDAffilee = atomic(0)

    /** Le serveur ne répond plus du tout : le chargement des listes s'arrête là, au lieu de redemander
     *  trois fois chaque page de chaque liste, 30 secondes à chaque fois (constat du 16 novembre 2026 :
     *  six minutes d'attente, serveur arrêté). */
    private val serveurInjoignable: Boolean get() = sansReponseDAffilee.value >= SANS_REPONSE_AVANT_ABANDON

    /** La page [page] de la liste [idListe], ou null si elle a échoué à chaque tentative (réseau,
     *  délai dépassé, réponse autre que 200 ou illisible), ou si le serveur est injoignable ; la cause
     *  de chaque échec va au journal. */
    private suspend fun pageDeListe(taxhubBase: String, idListe: Int, pageSize: Int, page: Int): JSONArray? {
        val tentatives = delaisReprisePage.size + 1
        for (tentative in 1..tentatives) {
            if (serveurInjoignable) return null
            val cause = try {
                val reponse = clients.get(
                    "$taxhubBase/api/taxref?orderby=cd_nom&fields=listes&id_liste=$idListe&limit=$pageSize&page=$page",
                    timeoutMs = 60000,
                )
                sansReponseDAffilee.value = 0
                if (reponse.status.value == 200) {
                    reponse.bodyAsText().parserTableauJson("items", "data", "results")?.let { return it }
                    "réponse illisible"
                } else {
                    "HTTP ${reponse.status.value}"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (sansReponseDAffilee.incrementAndGet() == SANS_REPONSE_AVANT_ABANDON) {
                    Journal.w("GeoNatureSync", "serveur injoignable : le chargement des listes de taxons s'arrête")
                }
                e::class.simpleName + (e.message?.let { " : $it" } ?: "")
            }
            Journal.w("GeoNatureSync", "liste $idListe, page $page, tentative $tentative/$tentatives en échec ($cause)")
            if (serveurInjoignable) return null
            delaisReprisePage.getOrNull(tentative - 1)?.let { delay(it) }
        }
        return null
    }

    private suspend fun fetchListeTaxons(taxhubBase: String, idListe: Int, pageSize: Int): ResultatListe =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<ItemTaxon>()
            var complete = false
            var page = 1
            while (true) {
                try {
                    val array: JSONArray = pageDeListe(taxhubBase, idListe, pageSize, page) ?: break
                    if (array.length() == 0) { complete = true; break }
                    for (i in 0 until array.length()) {
                        val item = array.getJSONObject(i)
                        val cdNom = item.optInt("cd_nom", -1).takeIf { it > 0 } ?: continue
                        val lbNom = item.optString("lb_nom", "").takeIf { it.isNotEmpty() } ?: continue
                        val listesSup = mutableListOf<Int>()
                        item.optJSONArray("listes")?.let { arr ->
                            for (j in 0 until arr.length()) {
                                arr.optJSONObject(j)?.optInt("id_liste", -1)?.takeIf { it > 0 }?.let(listesSup::add)
                            }
                        }
                        items.add(
                            ItemTaxon(
                                cdNom, lbNom,
                                if (item.isNull("nom_vern")) "" else item.optString("nom_vern", ""),
                                if (item.isNull("group2_inpn")) "" else item.optString("group2_inpn", ""),
                                if (item.isNull("group1_inpn")) "" else item.optString("group1_inpn", ""),
                                if (item.isNull("regne")) "" else item.optString("regne", ""),
                                listesSup,
                                if (item.isNull("group3_inpn")) "" else item.optString("group3_inpn", ""),
                                if (item.isNull("nom_valide")) "" else item.optString("nom_valide", ""),
                            )
                        )
                    }
                    if (array.length() < pageSize) { complete = true; break }
                    page++
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    break
                }
            }
            ResultatListe(idListe, complete, items)
        }

    /** Synchro des listes UTILES seulement (depuis le 21 octobre 2026, et non plus toutes les
     *  biblistes du serveur) : la liste choisie dans Paramètres, celles qu'imposent les jeux de
     *  données, celles des protocoles ([protocolListIds]) et celle de la configuration d'OccTax ;
     *  toutes les listes publiques seulement avec [toutesLesListes]. Une liste choisie plus tard
     *  dans Paramètres s'y télécharge aussitôt. Le cache `listesParCdNom` se construit par
     *  agrégation (chaque cd_nom porte son tableau d'appartenance via `fields=listes`).
     *
     *  Callback `progression(taxonsAccumules, listeIdx, listesTotales)` — listeIdx==0 avant
     *  le démarrage (pendant le fetch des biblistes), 1..N pendant l'itération. */
    suspend fun synchroniserTaxRef(
        config: GeoNatureConfig,
        /** id_list_taxonomy des protocoles accessibles (déjà filtrés CRUVED), fournis par
         *  l'appelant pour éviter un appel `chargerModules` redondant ici. Vide = aucun. */
        protocolListIds: Set<Int> = emptySet(),
        /** Si true, recharge TaxRef même si la version + les listes sont inchangées (forçage manuel). */
        forcerReload: Boolean = false,
        /** Un protocole a un champ espèce sans aucune liste : le web y propose tout TaxRef ; on charge
         *  alors toutes les listes publiques, comme avant le 21 octobre. */
        toutesLesListes: Boolean = false,
        /** Listes restées incomplètes dont le verdict reste même quand ce chargement ne les charge pas :
         *  celles des Suivis quand le chargement ne les a pas lues (saisie simplifiée), dont le mode pro
         *  a besoin. Les autres verdicts tombent au saut « déjà à jour » (C8). */
        listesAGarder: Set<Int> = emptySet(),
        progression: (Int, Int, Int) -> Unit
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val base = config.urlServeur.trim().trimEnd('/')
        // Taille de page pilotée serveur (settings.sync.page_size), défaut 1000.
        val pageSize = config.taxrefPageSize

        progression(0, 0, 0)

        // 1) Biblistes : on RÉUTILISE celles déjà chargées par SyncRunner (écrites dans
        // config.listesCacheJson juste avant cette étape) au lieu de refaire le même appel réseau.
        // Fallback réseau si le cache est vide (appel hors séquence SyncRunner).
        val biblistes: List<GeoNatureListe> = run {
            val depuisCache = listeDepuisJson(GeoNatureListe.serializer(), config.listesCacheJson)
                .takeIf { it.isNotEmpty() }
            depuisCache ?: try {
                browse.chargerListesTaxons(config)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@withContext Pair(0, "Impossible de récupérer les listes de taxons : ${detailErreurReseau(e) ?: e::class.simpleName}")
            }
        }
        // Récupère aussi les `id_taxa_list` référencés par les datasets : certains serveurs
        // les attachent à des listes "privées" non listées dans /biblistes. Réutilise le cache
        // datasets déjà écrit par SyncRunner ; fallback réseau si vide.
        val idsViaDatasets: Set<Int> = run {
            // Écart : un cache illisible et un cache « [] » passent tous deux par le réseau (Gson
            // distinguait le second) ; SyncRunner n'écrit jamais de liste vide.
            val datasets = listeDepuisJson(GeoNatureDataset.serializer(), config.datasetsCacheJson)
                .takeIf { it.isNotEmpty() }
                ?: try {
                    browse.chargerDatasets(config)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) { emptyList() }
            datasets.mapNotNull { it.idTaxaList }.toSet()
        }
        // + les listes taxonomiques des protocoles monitoring (`id_list_taxonomy`) : un protocole
        // peut pointer une liste « privée » non publiée dans /biblistes, sinon son champ TAXON
        // serait vide hors-ligne. Fournies par l'appelant (déjà filtrées CRUVED) — pas de
        // chargerModules ici, pour éviter une course avec la synchro Suivis lancée en parallèle.
        val idsViaProtocoles: Set<Int> = protocolListIds
        // + la liste de la configuration d'OccTax (`OCCTAX.id_taxon_list`), celle d'un relevé dont le
        // jeu de données n'en impose pas, comme sur le web.
        val idsViaOcctax: Set<Int> = setOfNotNull(config.occtaxIdListeTaxons.takeIf { it > 0 })
        // + la liste par défaut choisie dans Paramètres.
        val idsChoisie: Set<Int> = setOfNotNull(config.taxaListeId.trim().toIntOrNull()?.takeIf { it > 0 })
        // Seules ces listes, les utiles, se téléchargent, et non plus toutes celles du serveur
        // (demande de l'utilisateur du 21 octobre : sur certains serveurs, les listes publiques
        // cumulent plus de 400 000 taxons). Celles de /biblistes gardent leur nom ; une liste choisie
        // plus tard dans Paramètres s'y télécharge aussitôt.
        val utiles = idsChoisie + idsViaDatasets + idsViaProtocoles + idsViaOcctax +
            (if (toutesLesListes) biblistes.map { it.id } else emptyList())
        val listesAFetcher = biblistes.filter { it.id in utiles }.toMutableList()
        // Évite d'ajouter deux fois la même liste « privée » référencée par un dataset ET un protocole.
        val dejaPrevues = listesAFetcher.map { it.id }.toMutableSet()
        utiles.forEach { id ->
            if (dejaPrevues.add(id)) listesAFetcher.add(GeoNatureListe(id, "Liste $id (via dataset/protocole)"))
        }
        if (biblistes.isEmpty() && listesAFetcher.isEmpty()) {
            return@withContext Pair(0, "Aucune liste de taxons trouvée sur le serveur (${config.urlTaxhub}/api/biblistes).")
        }
        if (listesAFetcher.isEmpty()) {
            // Rien d'utile encore (premier chargement, liste à choisir) : un cache vide mais daté,
            // pour que Paramètres propose les sélections ; choisir la liste lance son chargement.
            taxRef.vider()
            if (!taxRef.remplacerTout(emptyMap())) {
                return@withContext Pair(0, "Écriture du cache des taxons impossible (espace de stockage " +
                    "insuffisant ?) — libérez de l'espace puis relancez « Recharger les données ».")
            }
            taxRef.listesSynchronisees = emptyList()
            taxRef.listesIncompletes = emptyList()
            verifierVersionTaxRef(config)?.let { taxRef.versionSauvegardee = it }
            taxRef.versionFormat = TaxRefCache.VERSION_FORMAT
            progression(0, 0, 0)
            return@withContext Pair(0, AUCUNE_LISTE_UTILE)
        }

        // ── Saut si déjà à jour ──
        // On évite le (lourd) re-téléchargement de TaxRef si : la version serveur == version locale,
        // le cache n'est pas vide, son format est celui de cette version de l'application, ET toutes
        // les listes à charger sont déjà couvertes par le cache (un nouveau dataset/protocole ajoutant
        // une liste, ou une liste à charger restée incomplète, force le rechargement). Forçable
        // manuellement.
        val versionServeur = if (forcerReload) null else verifierVersionTaxRef(config)
        // Une liste restée incomplète ne bloque que si elle est encore à charger (audit du 29 novembre
        // 2026, C8). En temps normal, une telle liste n'est pas synchronisée et empêche déjà le saut ;
        // ce contrôle couvre un état hérité qui la dirait à la fois incomplète et synchronisée.
        val incompletesACharger = taxRef.listesIncompletes.filter { it in dejaPrevues }
        if (!forcerReload && versionServeur != null && versionServeur == taxRef.versionSauvegardee &&
            taxRef.count > 0 && taxRef.formatAJour && incompletesACharger.isEmpty() &&
            dejaPrevues.all { it in taxRef.listesSynchronisees.toSet() }
        ) {
            // Les listes restées incomplètes ne sont plus à charger : celle du jeu de l'ancien compte,
            // ou une liste choisie puis abandonnée. Leur verdict tombe, sans quoi Paramètres restait
            // verrouillé et « Charger les données », que prescrit le bandeau, répondait toujours
            // « déjà à jour ».
            // Celles des Suivis restent quand ce chargement ne les a pas lues (saisie simplifiée) : le
            // mode pro en a besoin, et leur verdict le préserve d'une liste tronquée.
            if (taxRef.listesIncompletes.isNotEmpty()) taxRef.listesIncompletes = taxRef.listesIncompletes.filter { it in listesAGarder }
            progression(taxRef.count, listesAFetcher.size, listesAFetcher.size)
            return@withContext Pair(taxRef.nbTaxonsUniques, "Taxons déjà à jour (v$versionServeur) — non rechargés")
        }

        // Accumulateurs globaux — on fusionne au fil des listes. Map<key, entry> garantit
        // qu'un cd_nom présent dans plusieurs listes n'apparaît qu'une fois dans le cache.
        val entrees = mutableMapOf<String, TaxRefEntry>()
        val groupeMap = mutableMapOf<Int, String>()
        val groupe1Map = mutableMapOf<Int, String>()
        val regneMap = mutableMapOf<Int, String>()
        val groupe3Map = mutableMapOf<Int, String>()
        // Set<Int> pour fusionner les appartenances de listes (un cd_nom peut être dans
        // plusieurs listes → union via Set, sérialisé en List à la fin).
        val listesParCdNom = mutableMapOf<Int, MutableSet<Int>>()
        val comptesTousGroupes = mutableMapOf<String, Int>()
        val cdNomsDejaComptes = mutableSetOf<Int>()
        val listesSynchronisees = mutableListOf<Int>()
        val listesEnEchec = mutableListOf<Int>()
        // Index COMPLET cd_nom → noms français (sans perte par collision de noms) + cd_nom → nom
        // scientifique, pour résoudre les noms français APRÈS agrégation (cf. plus bas).
        val vernsCdNom = mutableMapOf<Int, LinkedHashSet<String>>()
        val lbNomParCd = mutableMapOf<Int, String>()
        val nomsValides = mutableMapOf<Int, String>()
        // Candidats par clé SCIENTIFIQUE normalisée : plusieurs cd_nom peuvent partager le même
        // nom scientifique (entrées nomenclaturales homonymes — ex. Carex pendula 88766 dans les
        // listes 100+108 ET 88767 dans 108). Résolus APRÈS la boucle, comme les noms français,
        // pour privilégier le cd_nom de la liste de saisie configurée (sinon « dernier écrit »
        // pouvait garder un cd_nom hors liste → taxon invisible en saisie OccTax).
        val candidatsSci = HashMap<String, MutableList<Int>>()

        // Téléchargement PARALLÈLE des listes (concurrence bornée) — c'est le poste le plus
        // lourd de la synchro. Chaque liste est récupérée indépendamment, sans état partagé.
        val semaphore = Semaphore(LISTES_EN_PARALLELE)
        sansReponseDAffilee.value = 0
        val faites = atomic(0)
        val taxonsCumules = atomic(0)
        val resultats = coroutineScope {
            listesAFetcher.map { liste ->
                async {
                    semaphore.withPermit {
                        val res = fetchListeTaxons(config.urlTaxhub, liste.id, pageSize)
                        val cumul = taxonsCumules.addAndGet(res.items.size)
                        progression(cumul, faites.incrementAndGet(), listesAFetcher.size)
                        res
                    }
                }
            }.awaitAll()
        }

        // Fusion SÉQUENTIELLE (ordre des listes préservé par awaitAll). Les clés SCIENTIFIQUES sont
        // posées ici ; les noms FRANÇAIS sont seulement ACCUMULÉS par cd_nom (résolus après la boucle,
        // une fois l'appartenance aux listes connue — cf. bloc « résolution noms français »). Les
        // items d'une liste INTERROMPUE (res.ok=false) sont fusionnés quand même — les noms aident
        // l'autocomplétion — mais la liste n'est PAS marquée synchronisée : le ⚠ ci-dessous la
        // signale et le prochain sync la retentera en entier.
        for (res in resultats) {
            if (res.ok) listesSynchronisees.add(res.idListe) else listesEnEchec.add(res.idListe)
            for (item in res.items) {
                for (partie in item.nomVernRaw.split(",")) {
                    val vernNettoye = TaxRefCache.nettoyerSuffixeArticle(partie.trim())
                    if (vernNettoye.isNotEmpty()) vernsCdNom.getOrPut(item.cdNom) { LinkedHashSet() }.add(vernNettoye)
                }
                lbNomParCd[item.cdNom] = item.lbNom
                if (item.nomValide.isNotEmpty()) nomsValides[item.cdNom] = item.nomValide
                val cleSci = TaxRefCache.normaliser(item.lbNom)
                if (cleSci.isNotEmpty()) candidatsSci.getOrPut(cleSci) { mutableListOf() }.add(item.cdNom)
                if (item.group2.isNotEmpty()) {
                    groupeMap[item.cdNom] = item.group2
                    if (cdNomsDejaComptes.add(item.cdNom)) {
                        comptesTousGroupes[item.group2] = (comptesTousGroupes[item.group2] ?: 0) + 1
                    }
                }
                if (item.group1.isNotEmpty()) groupe1Map[item.cdNom] = item.group1
                if (item.regne.isNotEmpty()) regneMap[item.cdNom] = item.regne
                if (item.group3.isNotEmpty()) groupe3Map[item.cdNom] = item.group3
                val setListes = listesParCdNom.getOrPut(item.cdNom) { mutableSetOf() }
                setListes.add(res.idListe)
                item.listesSupplementaires.forEach(setListes::add)
            }
        }

        // Préférence commune aux résolutions ci-dessous : le cd_nom appartenant à la LISTE de
        // saisie OccTax (celle du jeu de données par défaut, sinon la liste par défaut, sinon celle
        // de la configuration d'OccTax) l'emporte, puis le plus petit cd_nom (déterministe).
        val listeConfig = config.listeTaxonsOcctax(config.idDatasetParDefaut)
        fun meilleurCdNom(cds: Collection<Int>): Int? =
            meilleurCdNomPrefListe(cds, listesParCdNom, listeConfig)

        // ── Résolution des clés SCIENTIFIQUES homonymes (après agrégation : l'appartenance aux
        // listes est alors connue). Plusieurs cd_nom peuvent porter le même nom scientifique ;
        // « dernier écrit » pouvait garder un cd_nom hors liste de saisie (ex. Carex pendula
        // 88767 [liste 108] écrasant 88766 [listes 100+108]) → le taxon, pourtant dans la liste
        // OccTax, devenait invisible à la saisie. On garde ici le cd_nom préféré.
        for ((cle, cds) in candidatsSci) {
            val best = meilleurCdNom(cds) ?: continue
            entrees[cle] = TaxRefEntry(best, lbNomParCd[best].orEmpty(), null)
        }

        // ── Résolution des noms FRANÇAIS → cd_nom. Même logique : plusieurs cd_nom partageant un
        // nom vernaculaire (typiquement une espèce et ses sous-espèces) entrent en collision de
        // clé ; on privilégie la liste configurée puis le plus petit cd_nom. On NE remplace PAS
        // une clé scientifique homonyme déjà posée.
        // Le RANG du nom dans la liste vernaculaire de son taxon départage les collisions : TaxRef
        // énumère `nom_vern` par ordre de préférence, le PREMIER étant le nom usuel du taxon. Sans
        // ce critère, le départage tombait sur « plus petit cd_nom », purement arbitraire — et
        // faux : « gobemouche gris » est le nom PRINCIPAL de Muscicapa striata (4319, l'oiseau) mais
        // aussi le 4ᵉ nom de Menemerus bivittatus (2080, une araignée sauteuse). Les deux étant dans
        // la même liste, c'est l'araignée qui l'emportait, et saisir « gobemouche gris » affichait
        // « Menemerus bivittatus » — détermination fausse envoyée à GeoNature (terrain 2026-09-16).
        // Ordre des critères : la liste configurée d'abord (elle exprime le protocole de
        // l'utilisateur), puis le rang, puis le cd_nom pour rester déterministe.
        val candidatsFr = HashMap<String, MutableList<Triple<Int, String, Int>>>()
        for ((cd, noms) in vernsCdNom) for ((rang, nom) in noms.withIndex()) {
            val cle = TaxRefCache.normaliser(nom)
            if (cle.isNotEmpty()) candidatsFr.getOrPut(cle) { mutableListOf() }.add(Triple(cd, nom, rang))
        }
        for ((cle, cands) in candidatsFr) {
            if (cle in entrees) continue
            val best = meilleurCandidatVernaculaire(cands, listesParCdNom, listeConfig) ?: continue
            entrees[cle] = TaxRefEntry(best.first, lbNomParCd[best.first].orEmpty(), best.second)
        }

        if (entrees.isEmpty()) {
            return@withContext Pair(0, if (serveurInjoignable) SERVEUR_INJOIGNABLE else "Aucun taxon récupéré sur ${listesAFetcher.size} liste(s).")
        }

        // Rechargement validé (téléchargement non vide) : on repart d'un cache PROPRE juste avant
        // de réécrire, pour ne pas conserver des taxons/listes retirés côté serveur (le merge
        // additif ne les supprimerait pas). Sur échec total, on est déjà ressorti plus haut sans
        // toucher au cache existant.
        taxRef.vider()
        // remplacerTout (et non ajouter) : écriture streaming directe, sans recharger ni copier la
        // map — évite les pics mémoire sur les gros référentiels (200k+ taxons → OOM avant).
        // Écriture ÉCHOUÉE (espace disque plein…) : on ressort en ÉCHEC sans poser la version —
        // l'appli reste « non configurée » et le demande explicitement, au lieu de passer pour
        // synchronisée sans aucun taxon (audit 2026-08-27).
        if (!taxRef.remplacerTout(entrees)) {
            return@withContext Pair(0, "Écriture du cache des taxons impossible (espace de stockage " +
                "insuffisant ?) — libérez de l'espace puis relancez « Recharger les données ».")
        }
        // Index complets cd_nom → noms (APRÈS remplacerTout qui réinitialise les memo). Le cache
        // principal étant indexé par NOM, il perd les taxons dont tous les noms sont déjà pris ;
        // ces deux index, eux, sont sans perte (audit 2026-09-17, C5).
        //
        // Chaque écriture est CONTRÔLÉE, comme celle du cache principal : un échec (disque plein)
        // était jusqu'ici avalé en silence et laissait l'appli en mode dégradé sans le dire —
        // appartenance aux listes absente ⇒ la saisie refuse TOUS les taxons du protocole, index
        // vernaculaire absent ⇒ le mode « noms français » ne propose rien (audit 2026-09-18, T8).
        val indexEnEchec = mutableListOf<String>()
        if (!taxRef.ajouterVerns(vernsCdNom)) indexEnEchec += "noms français"
        if (!taxRef.ajouterSciNoms(lbNomParCd)) indexEnEchec += "noms scientifiques"
        if (!taxRef.ajouterNomsValides(nomsValides)) indexEnEchec += "noms valides"
        if (groupeMap.isNotEmpty() && !taxRef.ajouterGroupes(groupeMap)) {
            indexEnEchec += "groupes"
        }
        if ((groupe1Map.isNotEmpty() || regneMap.isNotEmpty()) &&
            !taxRef.ajouterGroupes1etRegnes(groupe1Map, regneMap)
        ) {
            indexEnEchec += "groupes et règnes"
        }
        if (groupe3Map.isNotEmpty() && !taxRef.ajouterGroupes3(groupe3Map)) indexEnEchec += "groupes 3"

        // Sérialise Set<Int> → List<Int> pour stockage. L'ordre n'est pas signifiant.
        if (listesParCdNom.isNotEmpty() &&
            !taxRef.ajouterListesParCdNom(listesParCdNom.mapValues { (_, v) -> v.toList() })
        ) {
            indexEnEchec += "appartenance aux listes"
        }

        // Index pré-calculé Taxon → cdNoms : permet à l'autocomplétion de servir
        // les suggestions sans rescanner l'ensemble du cache à chaque switch de taxon.
        val indexTaxon = construireIndexTaxon(groupeMap, groupe1Map, regneMap)
        if (!taxRef.setIndexParTaxon(indexTaxon)) indexEnEchec += "index par groupe"

        // Sortie en ÉCHEC sans poser la version : l'appli reste « non configurée » et réclame un
        // rechargement, plutôt que de passer pour synchronisée avec un référentiel troué.
        if (indexEnEchec.isNotEmpty()) {
            return@withContext Pair(0, "Écriture des index de taxons impossible " +
                "(${indexEnEchec.joinToString(", ")}) — espace de stockage insuffisant ? " +
                "Libérez de l'espace puis relancez « Recharger les données ».")
        }
        // Marque le cache comme exhaustif (toutes les listes serveur ont été tentées).
        taxRef.listesSynchronisees = listesSynchronisees
        // Champ legacy conservé pour compatibilité ascendante du SharedPreferences.
        taxRef.listeSynchroniseeId = (listeConfig ?: listesSynchronisees.firstOrNull())?.toString() ?: ""

        // Stocker les comptes par groupe — clé = group2_inpn exact. On REMPLACE intégralement
        // (pas de fusion sur l'existant) : sinon un groupe disparu du serveur garderait son ancien
        // compte fantôme quand la sync est relancée sans purge préalable.
        taxRef.comptesGroupes = comptesTousGroupes.filterValues { it > 0 }
        (versionServeur ?: verifierVersionTaxRef(config))?.let { taxRef.versionSauvegardee = it }
        taxRef.versionFormat = TaxRefCache.VERSION_FORMAT

        // Message minimal : le détail des compteurs (taxons, par groupe, etc.) est désormais
        // affiché dans l'écran Paramètres (boîte « Chargement des données » + bouton « Détails »).
        // On ne conserve ici que l'avertissement des listes non/partiellement chargées.
        // Verdict de complétude, PERSISTÉ : une liste tronquée rend la configuration incomplète
        // (cf. taxRef.listesIncompletes) et bloque la saisie jusqu'au prochain chargement
        // réussi — sans quoi l'application refuserait des taxons réels en accusant l'utilisateur.
        taxRef.listesIncompletes = listesEnEchec.sorted()
        val msg = if (listesEnEchec.isNotEmpty())
            "⚠ ${listesEnEchec.size} liste(s) non ou partiellement chargée(s) : ${listesEnEchec.joinToString(",")}" +
                if (serveurInjoignable) "\n$SERVEUR_INJOIGNABLE" else ""
        else ""
        Pair(entrees.size, msg)
    }

    suspend fun synchroniserNomenclatures(config: GeoNatureConfig): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val base = config.urlServeur.trim().trimEnd('/')
            val login = config.login
            val (token, idRole, cookies) = auth.loginAvecCookies(base, login, config.motDePasse)
                ?: return@withContext Pair(0, "Authentification échouée")
            // L'utilisateur de la connexion enregistrée, repris dès ce login, quoi qu'il arrive ensuite :
            // un rechargement fait sans test de connexion réussi (après un redémarrage) gardait l'id_role
            // du compte précédent, et un échec des nomenclatures sautait la reprise du nom et de
            // l'organisme (audit du 29 novembre 2026, C9). En saisie simplifiée aussi : cette étape y
            // tourne.
            reprendreUtilisateur(config, base, login, idRole)

            try {
                // On teste les mêmes endpoints que sur iOS
                val urls = listOf(
                    "$base/api/nomenclatures/nomenclatures/taxonomy",
                    "$base/api/nomenclatures/nomenclature/taxonomy",
                    "$base/api/nomenclatures/taxonomy"
                )

                var text: String? = null
                var lastCode = 0
                for (u in urls) {
                    val reponse = clients.get(u, token, cookies, 15000)
                    lastCode = reponse.status.value
                    if (lastCode == 200) {
                        text = reponse.bodyAsText()
                        break
                    }
                }

                if (text == null) return@withContext Pair(0, "Endpoint taxonomy inaccessible (HTTP $lastCode)")

                val array: JSONArray = text.parserTableauJson("items", "data", "nomenclatures", "results")
                    ?: return@withContext Pair(0, "Format inattendu")

                // Types de nomenclature de saisie : dérivés du registre unique (OcctaxFieldsConfig),
                // + TYPE_MEDIA (type de média, hors champs de saisie), + les nomenclatures OccHab
                // (station + habitat) pour que leurs sélecteurs aient des valeurs hors-ligne.
                val typesVoulus = fr.ariegenature.geomys.store.OcctaxFieldsConfig.mnemoniques().toSet() +
                    "TYPE_MEDIA" + OccHabApi.MNEMONIQUES
                val result = mutableMapOf<String, List<NomValeur>>()

                for (i in 0 until array.length()) {
                    val typeObj = array.getJSONObject(i)
                    // GeoNature peut utiliser "mnemonique" ou "mnemonic"
                    val mnem = typeObj.optString("mnemonique", "").ifEmpty { typeObj.optString("mnemonic", "") }
                    if (mnem !in typesVoulus) continue

                    // GeoNature retourne "nomenclatures" (pas "values")
                    val valuesArray = typeObj.optJSONArray("nomenclatures")
                        ?: typeObj.optJSONArray("values")
                        ?: continue
                    val valeurs = mutableListOf<NomValeur>()

                    for (j in 0 until valuesArray.length()) {
                        val v = valuesArray.getJSONObject(j)
                        val id = v.optInt("id_nomenclature", -1).takeIf { it > 0 } ?: continue
                        val label = v.optString("label_default", "").ifEmpty { v.optString("label_fr", "") }
                        if (label.isEmpty()) continue

                        val taxrefArray = v.optJSONArray("taxref")
                        val restrictions = mutableListOf<TaxrefRestriction>()
                        if (taxrefArray != null) {
                            for (k in 0 until taxrefArray.length()) {
                                val r = taxrefArray.getJSONObject(k)
                                val regne = r.optString("regne", "")
                                val group2 = r.optString("group2_inpn", "")
                                // Ignorer les entrées vides (comme iOS : guard !regno.isEmpty || !group.isEmpty)
                                if (regne.isEmpty() && group2.isEmpty()) continue
                                // group3_inpn : « all » par défaut côté serveur (et avant sa création).
                                val group3 = r.optString("group3_inpn", "").takeIf { it.isNotEmpty() && it != "null" } ?: "all"
                                restrictions.add(TaxrefRestriction(regne, group2, group3))
                            }
                        }
                        // cd_nomenclature : identifiant STABLE inter-instances, requis par les
                        // règles métier calquées sur le web (ex. technique de collecte OccHab
                        // cd "10" → précision requise). Absent/vide → null (règle inactive).
                        val cd = v.optString("cd_nomenclature", "").takeIf { it.isNotEmpty() }
                        val labelFr = v.optString("label_fr", "").takeIf { it.isNotEmpty() && it != "null" }
                        valeurs.add(NomValeur(id, label, restrictions, cd, labelFr))
                    }

                    if (valeurs.isNotEmpty()) result[mnem] = valeurs
                }

                if (result.isNotEmpty()) nomenclatures.setAll(result)

                // Récupère aussi les valeurs par défaut des nomenclatures pour le module
                // OCCTAX — endpoint /api/occtax/defaultNomenclatures (Map<mnemonique, id>).
                // C'est ce que l'UI web utilise pour pré-remplir les spinners nomenclature
                // (STATUT_OBS, SEXE…) au démarrage d'une nouvelle saisie.
                // Un échec (carte vide) garde les défauts déjà en cache : vidés, les listes perdaient
                // leur valeur de départ.
                // Les défauts de l'organisme de l'utilisateur, comme le web (`organism`) ; son
                // organisme a été repris de la connexion de la synchro, juste après son login.
                val defauts = fetchDefaultsNomenclatures(base, token, cookies, "occtax", config.idOrganisme.takeIf { it > 0 })
                if (defauts.isNotEmpty()) nomenclatures.setDefauts(defauts)

                val total = result.values.sumOf { it.size }
                val resume = result.entries.joinToString(" | ") { (t, vals) ->
                    val nbTr = vals.count { it.taxref.isNotEmpty() }
                    "$t:${vals.size}val/${nbTr}taxref"
                }
                // Garde « types obligatoires » : GeoNatureUpload omet silencieusement du payload
                // tout champ dont le type de nomenclature manque au cache. Sans cet avertissement,
                // un type absent du serveur (instance incomplète, renommage entre versions
                // GeoNature) produirait des envois incomplets invisibles pour l'utilisateur.
                // Les types OPTIONNELS (champs pilotés form_fields, souvent absents) ne déclenchent
                // pas d'avertissement s'ils manquent — ils ne sont utilisés que si le serveur les expose.
                // Les nomenclatures OccHab sont OPTIONNELLES (présentes seulement si le module
                // OccHab est installé) → jamais d'avertissement si elles manquent.
                val typesManquants = typesVoulus - result.keys -
                    fr.ariegenature.geomys.store.OcctaxFieldsConfig.mnemoniquesOptionnels() -
                    OccHabApi.MNEMONIQUES
                val msg = buildString {
                    append(resume)
                    if (typesManquants.isNotEmpty()) {
                        append("\n⚠ Type(s) de nomenclature absent(s) du serveur : ")
                        append(typesManquants.sorted().joinToString(", "))
                        append(" — les champs correspondants seront omis des envois.")
                    }
                }
                Pair(total, msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Pair(0, "Erreur : ${detailErreurReseau(e) ?: e::class.simpleName}")
            }
        }

    /** L'utilisateur de la session ([base], [login]) devient l'utilisateur connecté de [config] : son
     *  id_role [idRole], rendu par le login, puis son organisme et son nom complet ; une valeur absente
     *  de la réponse du login ne remplace rien. Rien n'est écrit si la connexion enregistrée a changé
     *  depuis ce login (Paramètres pendant la synchro) : ce serait l'utilisateur d'un autre compte. */
    private fun reprendreUtilisateur(config: GeoNatureConfig, base: String, login: String, idRole: Int?) {
        if (config.urlServeur.trim().trimEnd('/') != base || config.login != login) return
        idRole?.let { config.idRoleUtilisateur = it }
        auth.identiteEnCache(base, login)?.let { (organisme, nom) ->
            organisme?.let { config.idOrganisme = it }
            nom?.let { config.nomUtilisateur = it }
        }
    }

    /** Récupère la config de formulaire Occtax (settings.json du serveur) et met en cache l'objet
     *  `nomenclature` (sections information[]/counting[]) dans [GeoNatureConfig.settingsOcctaxJson],
     *  qui pilote la visibilité des champs de saisie (cf. [fr.ariegenature.geomys.store.OcctaxFieldsConfig]).
     *  Endpoint `/api/gn_commons/t_mobile_apps` (public). Best-effort : en cas d'échec ou d'absence
     *  de config, le registre par défaut s'applique (tous les champs visibles). Lit d'abord, quoi
     *  qu'il arrive à t_mobile_apps, le formulaire du web ([synchroniserConfigFormulaires]). */
    suspend fun synchroniserSettingsOcctax(config: GeoNatureConfig): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val base = config.urlServeur.trim().trimEnd('/')
            try {
                // Endpoint public : on tente avec les éventuels identifiants, sans bloquer s'ils
                // manquent. DANS le try : hors ligne, le login relève l'erreur réseau, qui sortait
                // de la synchro et interrompait toute la phase A de « Recharger les données »
                // (défaut n° 6 de l'inventaire, présent dans GeoMys-Android).
                val session = auth.loginAvecCookies(base, config.login, config.motDePasse)
                val token = session?.first
                val cookies = session?.third ?: ""
                // Avant t_mobile_apps, dont il ne dépend pas : un serveur qui y répond 500 (une appli
                // mobile enregistrée sans son settings.json) ne fige plus le formulaire (21 octobre).
                synchroniserConfigFormulaires(config, base, token, cookies)
                // TaxHub : celui du web, intégré à GeoNature depuis la 2.15 (`<URL>/api/taxhub`) ; l'adresse
                // publiée pour les applis mobiles (`sync.taxhub_url`) seulement s'il ne répond pas
                // (21 octobre : sur un serveur, celle-ci avait un certificat invalide, l'intégré répondait).
                val taxhubIntegre = taxhubRepond("$base/api/taxhub")
                if (taxhubIntegre) config.taxhubUrlCache = ""
                val reponse = clients.get("$base/api/gn_commons/t_mobile_apps", token, cookies, 15000)
                if (reponse.status.value != 200)
                    return@withContext Pair(0, "t_mobile_apps HTTP ${reponse.status.value}")
                val text = reponse.bodyAsText()
                val arr = JSONArray(text)
                var settings: JSONObject? = null
                for (i in 0 until arr.length()) {
                    val app = arr.getJSONObject(i)
                    if (!app.optString("app_code", "").equals("OCCTAX", ignoreCase = true)) continue
                    settings = app.optJSONObject("settings")
                    break
                }
                // URL TaxHub publiée par le serveur (sync.taxhub_url), quand le TaxHub intégré ne répond
                // pas — rafraîchie (y compris remise à "" si absente), pour ne pas garder la valeur d'un
                // ancien serveur. La résolution est faite par config.urlTaxhub.
                if (!taxhubIntegre) {
                    config.taxhubUrlCache =
                        settings?.optJSONObject("sync")?.optString("taxhub_url", "")?.trim().orEmpty()
                }
                // Réglages mobiles, toujours rafraîchis (repli sur les défauts si absents) :
                //  - profondeur d'historique de l'Explorer (jours),
                //  - taille de page pour la pagination TaxRef.
                config.dureeObservationJours =
                    settings?.optDouble("area_observation_duration", 0.0)?.toInt()?.takeIf { it > 0 } ?: 365
                config.taxrefPageSize =
                    settings?.optJSONObject("sync")?.optInt("page_size", 0)?.takeIf { it > 0 } ?: 1000
                // Réglages de saisie de la date du relevé (input.date) : heures + date de fin.
                val dateCfg = settings?.optJSONObject("input")?.optJSONObject("date")
                config.dateAvecHeures = dateCfg?.optBoolean("enable_hours", false) ?: false
                config.dateAvecFin = dateCfg?.optBoolean("enable_end_date", false) ?: false
                val nomenclature = settings?.optJSONObject("nomenclature")
                if (nomenclature == null) {
                    config.settingsOcctaxJson = ""
                    return@withContext Pair(0, "Aucune config OCCTAX dans t_mobile_apps (registre par défaut)")
                }
                config.settingsOcctaxJson = nomenclature.toString()
                val nbInfo = nomenclature.optJSONArray("information")?.length() ?: 0
                val nbCount = nomenclature.optJSONArray("counting")?.length() ?: 0
                Pair(nbInfo + nbCount, "Config champs OCCTAX : information=$nbInfo, counting=$nbCount")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Pair(0, "Erreur settings OCCTAX : ${detailErreurReseau(e) ?: e::class.simpleName}")
            }
        }

    /** Le TaxHub de [base] répond : ses listes de taxons (`/api/biblistes`, publique) se lisent. */
    private suspend fun taxhubRepond(base: String): Boolean = try {
        val reponse = clients.get("$base/api/biblistes", timeoutMs = 10000)
        reponse.status.value == 200 && runCatching { reponse.bodyAsText().parserTableauJson("data", "items", "results") }.getOrNull() != null
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    /** Le formulaire OccTax du serveur (OCCTAX de gn_commons/config), lu comme le web : visibilité des
     *  champs (form_fields), bloc Médias, contrôle des preuves numériques, réglages du formulaire,
     *  filtre taxonomique des nomenclatures ; et les objets de permission des Suivis. Un échec garde le
     *  cache précédent : vidé, il montrait des champs que le serveur masque. */
    private suspend fun synchroniserConfigFormulaires(config: GeoNatureConfig, base: String, token: String?, cookies: String) {
        // Profils de taxons (« Donnée exceptionnelle ») : chaque rechargement repart de zéro.
        val profils = DisponibiliteProfils(config)
        profils.recharger(actifs = true)
        try {
            val c = clients.get("$base/api/gn_commons/config", token, cookies, 10000)
            if (c.status.value != 200) return
            val configServeur = JSONObject(c.bodyAsText())
            // Le web ne les interroge pas sans `FRONTEND.ENABLE_PROFILES` : l'appli non plus.
            profils.recharger(actifs = configServeur.optJSONObject("FRONTEND")?.optBoolean("ENABLE_PROFILES", true) ?: true)
            config.nomenclaturesFiltreesParTaxon = configServeur.optBoolean("ENABLE_NOMENCLATURE_TAXONOMIC_FILTERS", true)
            val occtax = configServeur.optJSONObject("OCCTAX")
            config.formFieldsJson = occtax?.optJSONObject("form_fields")?.toString().orEmpty()
            config.occtaxMediasActifs = occtax?.optBoolean("ENABLE_MEDIAS", true) ?: true
            config.occtaxPreuveNumeriqueUrl = occtax?.optBoolean("digital_proof_validator", true) ?: true
            // Les autres réglages du formulaire du web (conf_schema_toml d'OccTax).
            config.occtaxObservateursEnTexte = occtax?.optBoolean("observers_txt", false) ?: false
            config.occtaxAvanceOuvert = occtax?.optBoolean("EXPANDED_TAXON_ADVANCED_DETAILS", false) ?: false
            config.occtaxTypologieHabitat = occtax?.optInt("CD_TYPO_HABITAT", -1)?.takeIf { it > 0 } ?: -1
            config.occtaxIdListeTaxons = occtax?.optInt("id_taxon_list", -1)?.takeIf { it > 0 } ?: -1
            config.occtaxDateDuJour = occtax?.optBoolean("DATE_FORM_WITH_TODAY", true) ?: true
            // Les objets de permission des Suivis (droits de création par type d'objet).
            config.niveauxPermissionSuivisJson =
                configServeur.optJSONObject("MONITORINGS")?.optJSONObject("PERMISSION_LEVEL")?.toString().orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** Fetch des défauts de nomenclatures pour un module (`/api/<module>/defaultNomenclatures`).
     *  Retourne une Map<mnemonique, id_nomenclature_stringifié>. Tente plusieurs casses du
     *  module (Flask est case-sensitive sur les routes). Best-effort, vide en cas d'échec. */
    suspend fun fetchDefaultsNomenclatures(base: String, token: String?, cookies: String, moduleCode: String, organisme: Int? = null): Map<String, String> {
        val variantes = listOf(moduleCode, moduleCode.lowercase()).distinct()
        for (variant in variantes) {
            val urlStr = "$base/api/$variant/defaultNomenclatures" + (organisme?.let { "?organism=$it" } ?: "")
            try {
                val reponse = clients.get(urlStr, token, cookies, 10000)
                val code = reponse.status.value
                if (code != 200) {
                    Journal.w("GeoNatureSync", "defaultNomenclatures HTTP $code pour $urlStr")
                    continue
                }
                val text = reponse.bodyAsText()
                val obj = JSONObject(text)
                val out = mutableMapOf<String, String>()
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = obj.opt(k)?.toString()?.takeIf { s -> s.isNotEmpty() && s != "null" }
                    if (v != null) out[k] = v
                }
                Journal.i("GeoNatureSync", "defaultNomenclatures OK $urlStr → ${out.size} entrées : $out")
                if (out.isNotEmpty()) return out
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Journal.w("GeoNatureSync", "defaultNomenclatures exception pour $urlStr : ${e.message}")
            }
        }
        return emptyMap()
    }

    companion object {
        /** Le chargement des taxons quand aucune liste n'est encore utile : pas un échec. */
        const val AUCUNE_LISTE_UTILE =
            "Aucune liste de taxons à charger pour l'instant : choisissez la vôtre dans Paramètres."


        /** Sur un ensemble de cd_nom HOMONYMES (même nom scientifique ou vernaculaire), retourne
         *  celui à conserver dans le cache indexé-par-nom : priorité au cd_nom appartenant à la
         *  liste de saisie configurée [listeConfig], puis le plus petit cd_nom (déterministe).
         *  Corrige la perte d'un taxon présent dans la liste OccTax quand un homonyme d'une autre
         *  liste l'écrasait (« dernier écrit »). Extrait pour être testable (cf. sync). */
        internal fun meilleurCdNomPrefListe(
            cds: Collection<Int>,
            listesParCdNom: Map<Int, Set<Int>>,
            listeConfig: Int?,
        ): Int? = cds.minWithOrNull(
            compareByDescending<Int> { listeConfig != null && listeConfig in (listesParCdNom[it] ?: emptySet()) }
                .thenBy { it }
        )

        /** Candidat retenu pour une clé de nom VERNACULAIRE partagée par plusieurs taxons.
         *  [cands] = (cd_nom, nom tel qu'écrit, RANG du nom dans la liste vernaculaire de ce taxon).
         *
         *  Trois critères, dans cet ordre :
         *  1. appartenance à la LISTE CONFIGURÉE — elle exprime le protocole de l'utilisateur ;
         *  2. le RANG : TaxRef énumère `nom_vern` par ordre de préférence, le premier étant le nom
         *     usuel du taxon. Un nom qui n'est que le 4ᵉ d'un taxon est un synonyme secondaire, il ne
         *     doit pas l'emporter sur le taxon dont c'est LE nom ;
         *  3. le plus petit cd_nom, pour rester déterministe.
         *
         *  Sans le critère 2, le départage tombait directement sur le cd_nom, purement arbitraire :
         *  « gobemouche gris » est le nom principal de Muscicapa striata (4319, l'oiseau) et le 4ᵉ nom
         *  de Menemerus bivittatus (2080, une araignée sauteuse). Tous deux dans la liste 100, c'est
         *  l'araignée qui gagnait — saisir « gobemouche gris » affichait « Menemerus bivittatus » et
         *  envoyait ce cd_nom à GeoNature (terrain 2026-09-16). Extrait pour être testable. */
        internal fun meilleurCandidatVernaculaire(
            cands: List<Triple<Int, String, Int>>,
            listesParCdNom: Map<Int, Set<Int>>,
            listeConfig: Int?,
        ): Triple<Int, String, Int>? = cands.minWithOrNull(
            compareByDescending<Triple<Int, String, Int>> {
                listeConfig != null && listeConfig in (listesParCdNom[it.first] ?: emptySet())
            }.thenBy { it.third }.thenBy { it.first }
        )

        /** Nombre de listes TaxRef téléchargées en parallèle (concurrence bornée pour ne pas
         *  saturer le serveur ni les sockets). C'est le levier principal de rapidité de la synchro. */
        private const val LISTES_EN_PARALLELE = 6

        /** Demandes sans réponse d'affilée à partir desquelles le serveur est tenu pour injoignable. */
        private const val SANS_REPONSE_AVANT_ABANDON = 3

        /** Dit à l'utilisateur quand le chargement des listes s'arrête faute de serveur. */
        const val SERVEUR_INJOIGNABLE = "Le serveur ne répond plus : le chargement des listes de taxons a été arrêté. Réessayez plus tard."

        internal fun construireIndexTaxon(
            groupe2: Map<Int, String>,
            groupe1: Map<Int, String>,
            regne: Map<Int, String>
        ): Map<Taxon, List<Int>> {
            val parG2 = groupe2.entries.groupBy({ it.value }, { it.key })
            val oiseaux    = parG2["Oiseaux"].orEmpty().toSet()
            val mammiferes = parG2["Mammifères"].orEmpty().toSet()
            val reptiles   = parG2["Reptiles"].orEmpty().toSet()
            val batraciens = parG2["Amphibiens"].orEmpty().toSet()
            val poissons   = (parG2["Poissons"].orEmpty() +
                groupe1.filterValues { it == "Poissons" }.keys +
                groupe2.filter { it.value in NomenclatureCache.GROUP2_POISSONS }.keys).toSet()
            val insectes   = parG2["Insectes"].orEmpty().toSet()
            // Fonge = règne Fungi, PLUS les myxomycètes (décision produit 2026-09-18). TaxRef classe
            // ces « champignons visqueux » en règne Protozoa : ils n'entraient donc dans aucun des dix
            // groupes de saisie et restaient invisibles en Occtax, alors que les naturalistes les
            // récoltent et les déterminent avec les champignons. Ce sont les SEULS Protozoa rattachés
            // ici ; les cyanobactéries (Bacteria) et les algues (Chromista), sans groupe elles aussi,
            // ne sont pas concernées.
            val fonge      = (regne.filterValues { it == "Fungi" }.keys +
                groupe1.filterValues { it == "Myxomycètes" }.keys).toSet()
            // Plantes : group2_inpn botanique (Angiospermes, Trachéophytes, Mousses, Lichens…)
            // — critère principal, identique iOS. Complété par group1 et regne pour les instances
            // où ces champs sont mieux peuplés que group2.
            val plantes    = (groupe2.filterValues { it in NomenclatureCache.GROUPES_BOTANIQUES }.keys +
                groupe1.filterValues { it in NomenclatureCache.GROUPES1_FLORE }.keys +
                regne.filterValues { it == "Plantae" }.keys).toSet()

            val tousAnimalia = regne.filterValues { it == "Animalia" }.keys
            // Mollusques : group1_inpn = 'Mollusques'. Sont retirés du sac invertébrés "autres".
            val mollusques = groupe1.filterValues { it == "Mollusques" }.keys.toSet()
            val invertebres = (tousAnimalia - oiseaux - mammiferes - reptiles - batraciens - poissons - insectes - mollusques).toSet()

            return mapOf(
                Taxon.OISEAU      to oiseaux.sorted(),
                Taxon.MAMMIFERE   to mammiferes.sorted(),
                Taxon.REPTILE     to reptiles.sorted(),
                Taxon.BATRACIEN   to batraciens.sorted(),
                Taxon.POISSON     to poissons.sorted(),
                Taxon.INSECTE     to insectes.sorted(),
                Taxon.FONGE       to fonge.sorted(),
                Taxon.MOLLUSQUE   to mollusques.sorted(),
                Taxon.INVERTEBRES to invertebres.sorted(),
                Taxon.PLANTE      to plantes.sorted(),
            )
        }
    }
}
