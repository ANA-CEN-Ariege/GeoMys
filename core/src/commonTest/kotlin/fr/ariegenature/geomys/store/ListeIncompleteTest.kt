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

// Porté de GeoMys-Android @ cdd5196 (app/src/test/java/fr/ariegenature/geomys/ListeIncompleteTest.kt) :
// Robolectric remplacé par ServicesDeTest, configurationComplete passée au socle, JUnit par
// kotlin.test. La garde textuelle sur la synchro devient un vrai test de la synchro ; celle sur
// l'écran Paramètres reviendra avec lui (lot 5).

package fr.ariegenature.geomys.store

import fr.ariegenature.geomys.ServicesDeTest
import fr.ariegenature.geomys.network.GeoNatureSync
import fr.ariegenature.geomys.network.ServeurSimule.Companion.json
import fr.ariegenature.geomys.network.ServeurSimule.Companion.panne
import fr.ariegenature.geomys.network.ServeurSimule.Companion.statut
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * UNE LISTE DE TAXONS PARTIELLEMENT TÉLÉCHARGÉE BLOQUE LA SAISIE (audit 2026-09-18, constat T3).
 *
 * La pagination d'une liste peut s'interrompre (coupure réseau, serveur qui lâche). Les taxons
 * déjà reçus sont conservés — mieux vaut une liste partielle que rien — mais le cache se croit
 * alors complet : depuis la règle « seuls les noms proposés sont acceptés », la saisie refuse les
 * espèces manquantes avec un « Nom invalide » qui met en cause l'observateur.
 *
 * Décision produit du 2026-09-18 : tant qu'une liste est incomplète, la configuration n'est pas
 * complète — l'écran Paramètres se verrouille, avec le bandeau qui nomme la liste et les accès aux
 * saisies déjà faites. C'est un blocage SUBI, au même titre que le rechargement imposé par une
 * mise à jour, d'où les mêmes issues de secours.
 */
class ListeIncompleteTest {

    private val t = ServicesDeTest()
    private val taxRef get() = t.services.taxRef

    @AfterTest
    fun nettoyer() = t.nettoyer()

    @BeforeTest
    fun setup() {
        taxRef.vider()
    }

    /** Configuration par ailleurs valide : connexion, jeu de données (proposé), liste et
     *  observateur en cache et choisis, et des taxons chargés. */
    private fun configValide() = t.services.config.apply {
        urlServeur = "https://exemple.test"
        login = "u"
        motDePasse = "p"
        serveurCompatible = true
        datasetsCacheJson = """[{"id":1,"nom":"JDD","moduleCodes":["OCCTAX"]}]"""
        datasetsCreablesOcctax = setOf(1)
        idDataset = "1"
        listesCacheJson = """[{"id":100,"nom":"Saisie"}]"""
        taxaListeId = "100"
        observateursCacheJson = """[{"idRole":7,"nom":"DUPONT jean"}]"""
        observateurDefautId = "7"
    }

    private fun poserDesTaxons() {
        taxRef.remplacerTout(
            mapOf(TaxRefCache.normaliser("Machaon") to TaxRefEntry(54468, "Papilio machaon", "Machaon"))
        )
        taxRef.versionSauvegardee = "17"
        taxRef.listesSynchronisees = listOf(100)
    }

    @Test
    fun la_liste_de_saisie_doit_etre_sur_le_telephone() {
        // 21 octobre : la synchro ne charge que les listes utiles ; une liste choisie après coup se
        // télécharge à son choix, et la saisie l'attend.
        poserDesTaxons()
        taxRef.listesSynchronisees = listOf(200)
        assertFalse(configurationComplete(configValide(), taxRef), "la liste 100 n'est pas chargée")
        taxRef.listesSynchronisees = listOf(200, 100)
        assertTrue(configurationComplete(configValide(), taxRef))
    }

    @Test
    fun monitoring_seul_attend_les_taxons_mais_pas_les_selections_d_occtax() {
        // Ticket n° 9.
        val cfg = configValide().apply {
            datasetsCacheJson = ""
            datasetsCreablesOcctax = emptySet()
            idDataset = ""
        }
        assertFalse(configurationComplete(cfg, taxRef, suivisSeuls = true), "rien n'est chargé")
        poserDesTaxons()
        assertFalse(configurationComplete(cfg, taxRef))
        assertTrue(configurationComplete(cfg, taxRef, suivisSeuls = true))
        taxRef.listesIncompletes = listOf(109)
        assertFalse(configurationComplete(cfg, taxRef, suivisSeuls = true), "la liste d'un protocole, peut-être")
    }

    @Test
    fun cache_complet_la_configuration_est_complete() {
        poserDesTaxons()
        assertEquals(emptyList<Int>(), taxRef.listesIncompletes)
        assertTrue(configurationComplete(configValide(), taxRef))
    }

    @Test
    fun une_liste_incomplete_rend_la_configuration_incomplete() {
        poserDesTaxons()
        taxRef.listesIncompletes = listOf(109)
        assertFalse(configurationComplete(configValide(), taxRef), "la saisie doit rester bloquée")
    }

    @Test
    fun un_chargement_reussi_leve_le_blocage() {
        poserDesTaxons()
        taxRef.listesIncompletes = listOf(109, 102)
        assertFalse(configurationComplete(configValide(), taxRef))
        // Ce que fait la synchro quand toutes les listes vont à leur terme.
        taxRef.listesIncompletes = emptyList()
        assertTrue(configurationComplete(configValide(), taxRef))
    }

    @Test
    fun le_verdict_survit_au_redemarrage_et_tombe_avec_le_cache() {
        taxRef.listesIncompletes = listOf(105, 109)
        t.redemarrer()
        assertEquals(listOf(105, 109), taxRef.listesIncompletes)
        // « Vider le cache » ou une purge de synchro repart d'une ardoise propre.
        taxRef.vider()
        assertEquals(emptyList<Int>(), taxRef.listesIncompletes)
    }

    /** SITE D'APPEL : la synchro doit écrire ce verdict, sinon le blocage ne se déclenche jamais.
     *  Sous Android, une garde lisait la source de la synchro ; portée, elle se teste. */
    @Test
    fun la_synchro_persiste_le_verdict_et_la_configuration_en_tient_compte() = runTest {
        val cfg = configValide()
        cfg.urlServeur = t.serveur.base
        // La liste 100 s'arrête en page 2 (erreur serveur) après une page 1 pleine.
        val page1 = (1..1000).joinToString(",", """{"items":[""", "]}") {
            """{"cd_nom":$it,"lb_nom":"Taxon $it","group2_inpn":"Oiseaux","regne":"Animalia"}"""
        }
        t.serveur.router { chemin ->
            when {
                chemin.contains("/api/taxhub/api/taxref/version") -> json("""{"version":"17"}""")
                chemin.contains("/api/taxhub/api/taxref") && chemin.contains("page=1") -> json(page1)
                chemin.contains("/api/taxhub/api/taxref") -> statut(500)
                else -> statut(404)
            }
        }
        t.services.geoNatureSync.delaisReprisePage = listOf(0L, 0L)
        val (_, msg) = t.services.geoNatureSync.synchroniserTaxRef(cfg) { _, _, _ -> }
        assertTrue(msg.contains("⚠"), msg)
        assertEquals(listOf(100), taxRef.listesIncompletes, "verdict persisté par la synchro")
        assertFalse(configurationComplete(cfg, taxRef))
    }

    /** 15 novembre 2026 : une page en échec est redemandée (trois tentatives en tout) avant que la
     *  liste ne soit abandonnée ; un accroc passager ne la rend plus incomplète. */
    @Test
    fun une_page_en_echec_passager_est_redemandee_et_la_liste_reste_complete() = runTest {
        val cfg = configValide()
        cfg.urlServeur = t.serveur.base
        t.services.geoNatureSync.delaisReprisePage = listOf(0L, 0L)
        val page1 = (1..1000).joinToString(",", """{"items":[""", "]}") {
            """{"cd_nom":$it,"lb_nom":"Taxon $it","group2_inpn":"Oiseaux","regne":"Animalia"}"""
        }
        val page2 = """{"items":[{"cd_nom":2001,"lb_nom":"Taxon 2001","group2_inpn":"Oiseaux","regne":"Animalia"}]}"""
        var echecs = 0
        var demandesPage2 = 0
        fun serveur(echecsAvantSucces: Int, version: String) {
            echecs = echecsAvantSucces
            demandesPage2 = 0
            t.serveur.router { chemin ->
                when {
                    chemin.contains("/api/taxhub/api/taxref/version") -> json("""{"version":"$version"}""")
                    chemin.contains("/api/taxhub/api/taxref") && chemin.contains("page=1") -> json(page1)
                    chemin.contains("/api/taxhub/api/taxref") -> {
                        demandesPage2++
                        if (echecs-- > 0) statut(500) else json(page2)
                    }
                    else -> statut(404)
                }
            }
        }
        // Deux échecs puis la page : la troisième tentative suffit.
        serveur(echecsAvantSucces = 2, version = "17")
        val (_, msg) = t.services.geoNatureSync.synchroniserTaxRef(cfg) { _, _, _ -> }
        assertFalse(msg.contains("⚠"), msg)
        assertEquals(emptyList<Int>(), taxRef.listesIncompletes)
        assertEquals(3, demandesPage2)

        // Trois échecs : la liste est abandonnée, sans quatrième demande. (Autre version du
        // référentiel : à version inchangée, il ne serait pas rechargé.)
        serveur(echecsAvantSucces = 3, version = "18")
        t.services.geoNatureSync.synchroniserTaxRef(cfg) { _, _, _ -> }
        assertEquals(listOf(100), taxRef.listesIncompletes)
        assertEquals(3, demandesPage2)
    }

    /** 16 novembre 2026 : serveur arrêté, le chargement insistait trois fois sur chaque liste, 30 s à
     *  chaque fois. Sans aucune réponse, il s'arrête dès les premières demandes. */
    @Test
    fun un_serveur_injoignable_arrete_le_chargement_des_listes() = runTest {
        val cfg = configValide()
        cfg.urlServeur = t.serveur.base
        cfg.listesCacheJson = """[{"id":100,"nom":"Saisie"},{"id":101,"nom":"A"},{"id":102,"nom":"B"},{"id":103,"nom":"C"}]"""
        t.services.geoNatureSync.delaisReprisePage = listOf(0L, 0L)
        val demandes = kotlinx.atomicfu.atomic(0)
        t.serveur.router { chemin ->
            when {
                chemin.contains("/api/taxhub/api/taxref/version") -> json("""{"version":"19"}""")
                chemin.contains("/api/taxhub/api/biblistes") ->
                    json("""{"data":[{"id_liste":100,"nom_liste":"Saisie"},{"id_liste":101,"nom_liste":"A"},{"id_liste":102,"nom_liste":"B"},{"id_liste":103,"nom_liste":"C"}]}""")
                chemin.contains("/api/taxhub/api/taxref") -> {
                    demandes.incrementAndGet()
                    panne()
                }
                else -> statut(404)
            }
        }
        val (nombre, msg) = t.services.geoNatureSync.synchroniserTaxRef(cfg, protocolListIds = setOf(101, 102, 103)) { _, _, _ -> }
        assertEquals(0, nombre)
        assertEquals(GeoNatureSync.SERVEUR_INJOIGNABLE, msg)
        // Quatre listes redemandées trois fois feraient douze demandes.
        assertTrue(demandes.value <= 6, "${demandes.value} demandes")
    }

    /** Audit du 29 novembre 2026, C8 : une liste restée incomplète qui n'est plus à charger (celle du
     *  jeu du compte précédent, une liste choisie puis abandonnée) ne verrouille plus Paramètres. Le
     *  chargement « déjà à jour » que prescrit le bandeau lève son verdict, sans rien retélécharger. */
    @Test
    fun une_liste_incomplete_qui_n_est_plus_a_charger_ne_bloque_plus() = runTest {
        val cfg = configValide()
        cfg.urlServeur = t.serveur.base
        poserDesTaxons()
        taxRef.versionFormat = TaxRefCache.VERSION_FORMAT
        // La liste 205 a été coupée ; seule la liste 100, déjà sur le téléphone, est encore à charger.
        taxRef.listesIncompletes = listOf(205)
        assertFalse(configurationComplete(cfg, taxRef))
        t.serveur.router { chemin ->
            if (chemin.contains("/api/taxhub/api/taxref/version")) json("""{"version":"17"}""") else statut(404)
        }
        val (_, msg) = t.services.geoNatureSync.synchroniserTaxRef(cfg) { _, _, _ -> }
        assertEquals("Taxons déjà à jour (v17) — non rechargés", msg)
        assertEquals(emptyList<Int>(), taxRef.listesIncompletes)
        assertTrue(configurationComplete(cfg, taxRef))
        assertFalse(texteBandeauRechargement(cfg, taxRef).orEmpty().startsWith("Chargement incomplet"))
        assertTrue(t.serveur.chemins.none { "id_liste=" in it }, "rien n'est retéléchargé : ${t.serveur.chemins}")
        assertEquals(listOf(100), taxRef.listesSynchronisees)
    }

    /** Relecture du 29 novembre 2026 : un chargement qui n'a pas lu les listes des Suivis (saisie
     *  simplifiée) garde le verdict de celles-ci, dont le mode pro a besoin ; celui des autres tombe. */
    @Test
    fun le_saut_garde_le_verdict_des_listes_des_suivis_non_lues() = runTest {
        val cfg = configValide()
        cfg.urlServeur = t.serveur.base
        poserDesTaxons()
        taxRef.versionFormat = TaxRefCache.VERSION_FORMAT
        // 205 : la liste d'un protocole des Suivis, coupée en mode pro ; 300 : celle d'un ancien jeu.
        taxRef.listesIncompletes = listOf(205, 300)
        t.serveur.router { chemin ->
            if (chemin.contains("/api/taxhub/api/taxref/version")) json("""{"version":"17"}""") else statut(404)
        }
        val (_, msg) = t.services.geoNatureSync.synchroniserTaxRef(cfg, listesAGarder = setOf(205)) { _, _, _ -> }
        assertEquals("Taxons déjà à jour (v17) — non rechargés", msg)
        assertEquals(listOf(205), taxRef.listesIncompletes)
        assertTrue(t.serveur.chemins.none { "id_liste=" in it }, "rien n'est retéléchargé : ${t.serveur.chemins}")
    }

    /** Contre-épreuve : une liste incomplète encore à charger se recharge, même si un état hérité la
     *  dit aussi synchronisée, et le bandeau la nomme tant qu'elle ne vient pas en entier. */
    @Test
    fun une_liste_incomplete_encore_a_charger_se_recharge_et_reste_signalee() = runTest {
        val cfg = configValide()
        cfg.urlServeur = t.serveur.base
        poserDesTaxons()
        taxRef.versionFormat = TaxRefCache.VERSION_FORMAT
        taxRef.listesIncompletes = listOf(100)
        t.services.geoNatureSync.delaisReprisePage = listOf(0L, 0L)
        val page1 = (1..1000).joinToString(",", """{"items":[""", "]}") {
            """{"cd_nom":$it,"lb_nom":"Taxon $it","group2_inpn":"Oiseaux","regne":"Animalia"}"""
        }
        val page2 = """{"items":[{"cd_nom":2001,"lb_nom":"Taxon 2001","group2_inpn":"Oiseaux","regne":"Animalia"}]}"""
        var page2Rendue = false
        t.serveur.router { chemin ->
            when {
                chemin.contains("/api/taxhub/api/taxref/version") -> json("""{"version":"17"}""")
                chemin.contains("/api/taxhub/api/taxref") && chemin.contains("page=1") -> json(page1)
                chemin.contains("/api/taxhub/api/taxref") -> if (page2Rendue) json(page2) else statut(500)
                else -> statut(404)
            }
        }
        // Le serveur la coupe encore : retéléchargée, elle reste signalée et bloquante.
        val (_, msg) = t.services.geoNatureSync.synchroniserTaxRef(cfg) { _, _, _ -> }
        assertFalse(msg.startsWith("Taxons déjà à jour"), msg)
        assertTrue(t.serveur.chemins.any { "id_liste=100" in it }, "${t.serveur.chemins}")
        assertEquals(listOf(100), taxRef.listesIncompletes)
        assertTrue(texteBandeauRechargement(cfg, taxRef).orEmpty().startsWith("Chargement incomplet : la liste de taxons 100"))
        assertFalse(configurationComplete(cfg, taxRef))
        // Il la rend en entier : le blocage tombe.
        page2Rendue = true
        t.services.geoNatureSync.synchroniserTaxRef(cfg) { _, _, _ -> }
        assertEquals(emptyList<Int>(), taxRef.listesIncompletes)
        assertTrue(configurationComplete(cfg, taxRef))
    }

    // Garde non portée : parametres_n_ouvre_aucune_porte_derobee_vers_les_saisies lisait l'écran
    // Paramètres et son layout ; elle reviendra en test de comportement avec l'écran (lot 5).
}
