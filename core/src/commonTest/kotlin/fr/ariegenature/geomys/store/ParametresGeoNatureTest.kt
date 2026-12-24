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

package fr.ariegenature.geomys.store

import fr.ariegenature.geomys.ServicesDeTest
import fr.ariegenature.geomys.model.GeoNatureDataset
import fr.ariegenature.geomys.model.OccHabStation
import fr.ariegenature.geomys.occhab.OccHabDetailsSession
import fr.ariegenature.geomys.occhab.detailsSessionParDefaut
import fr.ariegenature.geomys.store.io.listeVersJson
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Logique de l'écran Paramètres passée au socle : enregistrement de la connexion
 *  (`sauvegarderChamps`), bandeau, message de liste, compteurs et « Taxons par listes ». */
class ParametresGeoNatureTest {

    private val t = ServicesDeTest()
    private val services get() = t.services
    private val config get() = t.services.config

    @AfterTest
    fun nettoyer() = t.nettoyer()

    /** Connexion enregistrée et testée, avec son jeu de données par défaut et ses caches. */
    private fun connexionEtSelections() = config.apply {
        urlServeur = "https://exemple.test"
        login = "u"
        motDePasse = "p"
        versionGeoNatureServeur = "2.17.5"
        serveurCompatible = false
        datasetsCacheJson = """[{"id":1,"nom":"JDD"}]"""
        idDataset = "1"
        nomDataset = "JDD"
        listesCacheJson = """[{"id":100,"nom":"Saisie"}]"""
        observateursCacheJson = """[{"idRole":7,"nomComplet":"DUPONT Jean"}]"""
        additionalFieldsOcctaxJson = "[]"
    }

    private fun stationServeur() = services.stationsServeur.remplacerTout(listOf(OccHabStation(idStationServeur = 12)))

    @Test
    fun rien_de_change_rien_n_est_invalide() {
        connexionEtSelections()
        stationServeur()
        assertEquals(ChangementConnexion.AUCUN, services.enregistrerConnexion("https://exemple.test", "u", "p"))
        assertEquals("2.17.5", config.versionGeoNatureServeur)
        assertFalse(config.serveurCompatible)
        assertEquals(1, services.stationsServeur.count)
    }

    @Test
    fun un_nouveau_mot_de_passe_garde_les_selections_mais_pas_la_session() {
        connexionEtSelections()
        stationServeur()
        assertEquals(ChangementConnexion.MOT_DE_PASSE, services.enregistrerConnexion("https://exemple.test", "u", "p2"))
        assertEquals("p2", config.motDePasse)
        assertEquals("1", config.idDataset)
        assertTrue(config.listesCacheJson.isNotEmpty())
        assertTrue(config.observateursCacheJson.isNotEmpty())
        // Même instance : ses caches et sa version restent (audit du 21 octobre, M29). Les vider
        // laissait les formulaires sans listes hors réseau.
        assertEquals(1, services.stationsServeur.count)
        assertEquals("2.17.5", config.versionGeoNatureServeur)
        assertFalse(config.serveurCompatible)
    }

    @Test
    fun un_nouveau_mot_de_passe_garde_les_nomenclatures() {
        connexionEtSelections()
        services.nomenclatures.setAll(mapOf("SEXE" to listOf(NomValeur(123, "mâle"))))
        services.enregistrerConnexion("https://exemple.test", "u", "p2")
        assertTrue(services.nomenclatures.estDisponible)
        // Un autre compte, lui, les vide.
        services.enregistrerConnexion("https://exemple.test", "v", "p2")
        assertFalse(services.nomenclatures.estDisponible)
    }

    @Test
    fun changer_de_serveur_reinitialise_les_selections() {
        connexionEtSelections()
        assertEquals(ChangementConnexion.IDENTITE, services.enregistrerConnexion("https://autre.test", "u", "p"))
        verifierSelectionsVides()
    }

    /** Audit du 14 novembre 2026, M46 : ce qu'on tape pour chercher dans la liste n'est pas une adresse. */
    @Test
    fun l_adresse_du_serveur_est_normalisee_ou_refusee() {
        assertEquals("https://exemple.test/geonature", normaliserAdresseServeur("  HTTPS://Exemple.TEST/geonature/ "))
        assertEquals("https://exemple.test/geonature", normaliserAdresseServeur("https://exemple.test/geonature/api"))
        assertEquals("https://exemple.test/geonature", normaliserAdresseServeur("https://exemple.test/geonature/#/occtax"))
        assertEquals("http://exemple.test:8000", normaliserAdresseServeur("http://exemple.test:8000/api/"))
        for (saisie in listOf("", "pyr", "Parc national", "exemple.test", "https://", "ftp://exemple.test", "https://a b")) {
            assertNull(normaliserAdresseServeur(saisie), saisie)
        }
        assertEquals("exemple.test:8000", hoteServeur("http://exemple.test:8000/geonature"))
        assertNull(hoteServeur("pyr"))
    }

    @Test
    fun une_barre_finale_ne_fait_pas_un_autre_serveur() {
        connexionEtSelections()
        config.urlServeur = "https://exemple.test/"
        poserTaxons()
        assertEquals(ChangementConnexion.AUCUN, services.enregistrerConnexion("https://Exemple.test", "u", "p"))
        assertEquals("https://exemple.test", config.urlServeur)
        assertEquals("1", config.idDataset)
        assertTrue(services.taxRef.count > 0)
    }

    /** M48 : une liste de même numéro et de même version n'a pas le même contenu sur un autre serveur. */
    @Test
    fun changer_de_serveur_vide_taxref_changer_de_compte_le_garde() {
        connexionEtSelections()
        poserTaxons()
        assertEquals(ChangementConnexion.IDENTITE, services.enregistrerConnexion("https://exemple.test", "v", "p"))
        assertTrue(services.taxRef.count > 0, "même serveur, autre compte : le référentiel reste")
        assertEquals(ChangementConnexion.IDENTITE, services.enregistrerConnexion("https://autre.test", "v", "p"))
        assertEquals(0, services.taxRef.count)
        assertNull(services.taxRef.versionSauvegardee)
    }

    @Test
    fun changer_de_compte_reinitialise_les_selections() {
        connexionEtSelections()
        assertEquals(ChangementConnexion.IDENTITE, services.enregistrerConnexion("https://exemple.test", "v", "p"))
        verifierSelectionsVides()
    }

    private fun verifierSelectionsVides() {
        for (valeur in listOf(
            config.idDataset, config.nomDataset, config.datasetsCacheJson, config.listesCacheJson,
            config.observateursCacheJson, config.additionalFieldsOcctaxJson,
        )) assertEquals("", valeur)
        assertEquals("", config.versionGeoNatureServeur)
    }

    /** L'utilisateur connecté (l'id_role 8) et la dernière station OccHab qu'il a commencée : son
     *  jeu, lui-même comme observateur, un type de sol ; le serveur en propose un autre par défaut. */
    private fun utilisateurEtStationPrecedente() = config.apply {
        idRoleUtilisateur = 8
        nomUtilisateur = "MARTIN Paul"
        idOrganisme = 3
        datasetsOcchabCacheJson = listeVersJson(GeoNatureDataset.serializer(), listOf(GeoNatureDataset(1, "JDD", moduleCodes = listOf("OCCHAB"))))
        datasetsCreablesOcchab = setOf(1)
        occhabDefautsNomencJson = """{"TYPE_SOL":41}"""
        occhabDetailsPrecedentsJson = OccHabDetailsSession(
            idDataset = 1, nomDataset = "JDD", observateursIds = listOf(8), observateursNoms = listOf("MARTIN Paul"), idNomTypeSol = 40,
        ).versJson()
    }

    /** Audit du 29 novembre 2026, C3 et C7 : rien de l'ancien compte ne passe au suivant. */
    @Test
    fun changer_de_compte_oublie_l_utilisateur_et_la_station_occhab_precedente() {
        connexionEtSelections()
        utilisateurEtStationPrecedente()
        assertEquals(ChangementConnexion.IDENTITE, services.enregistrerConnexion("https://exemple.test", "v", "p"))
        verifierUtilisateurOublie()
        // Le relevé suivant n'est plus au nom de l'ancien compte : à l'identifiant, en attendant mieux.
        assertEquals(emptyList(), config.observateursParDefaut)
        assertEquals("v", config.texteObservateursParDefaut)
        assertEquals(41, detailsSessionParDefaut(config).idNomTypeSol, "le défaut du serveur")
    }

    @Test
    fun changer_de_serveur_oublie_l_utilisateur_et_la_station_occhab_precedente() {
        connexionEtSelections()
        utilisateurEtStationPrecedente()
        assertEquals(ChangementConnexion.IDENTITE, services.enregistrerConnexion("https://autre.test", "u", "p"))
        verifierUtilisateurOublie()
    }

    /** M29 : un nouveau mot de passe ne change pas de compte, pas plus que « Vider le cache ». */
    @Test
    fun un_nouveau_mot_de_passe_ou_vider_le_cache_garde_l_utilisateur_et_la_station_occhab_precedente() {
        connexionEtSelections()
        utilisateurEtStationPrecedente()
        val precedente = config.occhabDetailsPrecedentsJson
        assertEquals(ChangementConnexion.AUCUN, services.enregistrerConnexion("https://exemple.test", "u", "p"))
        assertEquals(ChangementConnexion.MOT_DE_PASSE, services.enregistrerConnexion("https://exemple.test", "u", "p2"))
        config.reinitialiserSelectionsOcctax()
        assertEquals(8, config.idRoleUtilisateur)
        assertEquals("MARTIN Paul", config.nomUtilisateur)
        assertEquals(3, config.idOrganisme)
        assertEquals(precedente, config.occhabDetailsPrecedentsJson)
        val suivante = detailsSessionParDefaut(config)
        assertEquals(listOf(8), suivante.observateursIds)
        assertEquals(1, suivante.idDataset)
        assertEquals(40, suivante.idNomTypeSol)
    }

    private fun verifierUtilisateurOublie() {
        assertEquals(-1, config.idRoleUtilisateur)
        assertEquals("", config.nomUtilisateur)
        assertEquals(-1, config.idOrganisme)
        assertEquals("", config.occhabDetailsPrecedentsJson)
        // La station suivante repart des défauts : ni l'observateur ni le jeu de l'ancien compte, ni
        // sa nomenclature.
        val suivante = detailsSessionParDefaut(config)
        assertEquals(emptyList(), suivante.observateursIds)
        assertEquals(emptyList(), suivante.observateursNoms)
        assertNull(suivante.idDataset)
        assertEquals(config.occhabDefautNomenclature("TYPE_SOL"), suivante.idNomTypeSol)
    }

    @Test
    fun bandeau_d_une_mise_a_jour_qui_lit_des_donnees_nouvelles() {
        // Depuis le 21 octobre, il suggère de recharger sans rien bloquer.
        services.taxRef.versionSauvegardee = "17"
        config.versionDonneesChargees = GeoNatureConfig.VERSION_DONNEES_REQUISE - 1
        val texte = assertNotNull(texteBandeauRechargement(config, services.taxRef))
        assertTrue(texte.startsWith("Mise à jour de l'application : rechargez les données quand vous aurez du réseau"))
        assertTrue(texte.endsWith("L'application reste utilisable d'ici là."))
        config.versionDonneesChargees = GeoNatureConfig.VERSION_DONNEES_REQUISE
        assertNull(texteBandeauRechargement(config, services.taxRef), "données à jour")
    }

    /** 14 novembre 2026 : des données chargées en saisie simplifiée n'ont ni Suivis ni OccHab ; le mode
     *  pro invite à recharger, sans rien bloquer. */
    @Test
    fun bandeau_du_mode_pro_sur_des_donnees_de_la_saisie_simplifiee() {
        services.taxRef.versionSauvegardee = "17"
        config.versionDonneesChargees = GeoNatureConfig.VERSION_DONNEES_REQUISE
        config.donneesSimplifiees = true
        val texte = assertNotNull(texteBandeauRechargement(config, services.taxRef, modePro = true))
        assertTrue(texte.startsWith("Données chargées pour la saisie simplifiée : rechargez-les pour retrouver Monitoring et OccHab"), texte)
        assertNull(texteBandeauRechargement(config, services.taxRef, modePro = false), "en saisie simplifiée, rien ne manque")
        config.donneesSimplifiees = false
        assertNull(texteBandeauRechargement(config, services.taxRef, modePro = true), "rechargées en mode pro")
    }

    @Test
    fun bandeau_d_une_liste_incomplete_nomme_la_liste() {
        services.taxRef.listesIncompletes = listOf(100, 200)
        val texte = assertNotNull(texteBandeauRechargement(config, services.taxRef))
        assertTrue(texte.startsWith("Chargement incomplet : la liste de taxons 100, 200 n'a pas été téléchargée"))
    }

    /** Décision produit du 2026-09-18 (GeoMys-Android) : le blocage de Paramètres est entier.
     *  Le bandeau ne renvoie à aucun accès de secours vers les saisies. */
    @Test
    fun le_bandeau_n_ouvre_aucune_porte_derobee_vers_les_saisies() {
        services.taxRef.versionSauvegardee = "17"
        val requis = assertNotNull(texteBandeauRechargement(config, services.taxRef))
        services.taxRef.listesIncompletes = listOf(100)
        val incomplet = assertNotNull(texteBandeauRechargement(config, services.taxRef))
        for (texte in listOf(requis, incomplet)) assertFalse(texte.contains("ci-dessous"))
    }

    @Test
    fun sans_blocage_pas_de_bandeau() {
        assertNull(texteBandeauRechargement(config, services.taxRef))
    }

    private fun poserTaxons() {
        val taxRef = services.taxRef
        taxRef.remplacerTout(
            mapOf(
                TaxRefCache.normaliser("Machaon") to TaxRefEntry(54468, "Papilio machaon", "Machaon"),
                TaxRefCache.normaliser("Papilio machaon") to TaxRefEntry(54468, "Papilio machaon"),
                TaxRefCache.normaliser("Flambé") to TaxRefEntry(54459, "Iphiclides podalirius", "Flambé"),
            )
        )
        taxRef.ajouterListesParCdNom(mapOf(54468 to listOf(100, 200), 54459 to listOf(100)))
        taxRef.listesSynchronisees = listOf(100, 200, 300)
    }

    @Test
    fun message_de_liste() {
        poserTaxons()
        val taxRef = services.taxRef
        assertNull(messageListe(taxRef, null))
        assertEquals(MessageListe("Liste 100 : 2 taxons en cache.", avertissement = false), messageListe(taxRef, 100))
        assertEquals(MessageListe("Liste 200 : 1 taxon en cache.", avertissement = false), messageListe(taxRef, 200))
        val vide = assertNotNull(messageListe(taxRef, 300))
        assertTrue(vide.avertissement)
        assertTrue(vide.texte.startsWith("⚠ La liste 300 ne contient aucun taxon"))
        val absente = assertNotNull(messageListe(taxRef, 400))
        assertTrue(absente.avertissement)
        assertEquals(
            "⚠ La liste 400 n'est pas dans le cache (3 listes synchronisées). Resynchroniser pour l'ajouter.",
            absente.texte,
        )
    }

    @Test
    fun sans_taxons_pas_de_message_de_liste() {
        services.taxRef.listesSynchronisees = listOf(100)
        assertNull(messageListe(services.taxRef, 100))
    }

    @Test
    fun compteurs_du_cache() = runTest {
        connexionEtSelections()
        poserTaxons()
        stationServeur()
        val compteurs = services.compteursCache()
        assertEquals(CompteursCache(taxons = 2, nomenclatures = 0, protocoles = 0, listes = 1, observateurs = 1, stationsOccHab = 1), compteurs)
        assertTrue(compteurs.detailsActif)
        assertTrue(compteurs.viderActif)
        assertFalse(CompteursCache(0, 0, 0, listes = 3, observateurs = 3, stationsOccHab = 0).viderActif)
    }

    @Test
    fun taxons_par_listes_par_effectif_decroissant() = runTest {
        connexionEtSelections()
        poserTaxons()
        val contenu = assertNotNull(services.taxonsParListes())
        assertEquals("Touchez une liste pour voir ses taxons", contenu.sousTitre)
        assertEquals(
            listOf(
                LigneTaxonsParListe(100, "Saisie", "Saisie (100) — 2 taxons"),
                LigneTaxonsParListe(200, "Liste 200", "Liste 200 (200) — 1 taxon"),
            ),
            contenu.lignes,
        )
    }

    @Test
    fun sans_appartenance_aux_listes_pas_de_dialogue() = runTest {
        assertNull(services.taxonsParListes())
    }

    @Test
    fun liste_de_taxons_triee_et_recherche_mot_a_mot() = runTest {
        poserTaxons()
        ListeTaxons.oublier()
        val liste = ListeTaxons.construire(services.taxRef, 100, "Saisie")
        assertEquals("Saisie", liste.titre)
        assertEquals(listOf("Flambé", "Machaon"), liste.entrees.map { it.nomFrOriginal })
        assertEquals(listOf(54459), liste.filtrer("flambe").map { it.cdNom })
        assertEquals(listOf(54468), liste.filtrer("papilio MACH").map { it.cdNom })
        assertEquals(listOf(54468), liste.filtrer("54468").map { it.cdNom })
        assertEquals(2, liste.filtrer("  ").size)
        assertTrue(liste.filtrer("machaon flambe").isEmpty())
        ListeTaxons.oublier()
    }
}
