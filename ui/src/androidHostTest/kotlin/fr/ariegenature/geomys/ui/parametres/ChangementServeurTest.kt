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

// Propre au portage : le changement de serveur dans les Paramètres, devenu un geste courant avec la liste
// des serveurs (audit du 14 novembre 2026, M46 à M49), puis le changement de compte (audit du
// 29 novembre 2026, C1 à C4). Un autre serveur ou un autre compte se teste AVANT d'être enregistré :
// rien ne s'efface sur un échec. Une réussite demande confirmation s'il y a quelque chose à perdre ; des
// saisies en attente proposent Envoyer, Supprimer ou Annuler. Le mot de passe enregistré ne part pas
// vers un autre serveur.

package fr.ariegenature.geomys.ui.parametres

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.ariegenature.geomys.model.Observation
import fr.ariegenature.geomys.model.Sortie
import fr.ariegenature.geomys.store.GeoNatureConfig
import fr.ariegenature.geomys.store.NomValeur
import fr.ariegenature.geomys.store.TaxRefCache
import fr.ariegenature.geomys.store.TaxRefEntry
import fr.ariegenature.geomys.store.reinitialiserSelectionsOcctax
import fr.ariegenature.geomys.ui.ServicesEssai
import fr.ariegenature.geomys.ui.laisserFinirLeTravailDeFond
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ChangementServeurTest {

    /** Un compte d'un serveur simulé. */
    private data class Compte(val motDePasse: String, val idRole: Int, val nom: String)

    /** Les comptes de chaque serveur simulé, par hôte puis par identifiant. */
    private val comptes = mapOf(
        "exemple.test" to mapOf("alice" to Compte("secret", 8, "MARTIN Paul"), "bob" to Compte("pb", 12, "DURAND Bob")),
        "autre.test" to mapOf("alice" to Compte("p2", 31, "MARTIN Paul")),
    )

    /** Le réseau répond-il ? */
    private var reseau = true

    /** L'ancien serveur accepte-t-il les relevés OccTax ? */
    private var occtaxAccepte = true

    /** Les identifiants envoyés à chaque connexion : « hôte identifiant ». */
    private val connexions = mutableListOf<String>()

    private val essai = ServicesEssai(
        MockEngine { requete ->
            val hote = requete.url.host
            val chemin = requete.url.encodedPath
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            when {
                !reseau -> respondError(HttpStatusCode.ServiceUnavailable)
                chemin.endsWith("/api/auth/login") -> {
                    val corps = (requete.body as TextContent).text
                    val identifiant = Regex("\"login\"\\s*:\\s*\"([^\"]*)\"").find(corps)?.groupValues?.get(1)
                    val motDePasse = Regex("\"password\"\\s*:\\s*\"([^\"]*)\"").find(corps)?.groupValues?.get(1)
                    synchronized(connexions) { connexions += "$hote $identifiant" }
                    val compte = comptes[hote]?.get(identifiant)?.takeIf { it.motDePasse == motDePasse }
                    if (compte == null) {
                        respond("""{"msg":"login or password incorrect"}""", HttpStatusCode.Unauthorized, json)
                    } else {
                        respond(
                            """{"access_token":"t","user":{"id_role":${compte.idRole},"nom_complet":"${compte.nom}","id_organisme":3}}""",
                            HttpStatusCode.OK, json,
                        )
                    }
                }
                chemin.endsWith("/api/gn_commons/config") -> respond("""{"GEONATURE_VERSION":"2.17.5"}""", HttpStatusCode.OK, json)
                occtaxAccepte && chemin.endsWith("/only/releve") -> respond("""{"id":100}""", HttpStatusCode.OK, json)
                occtaxAccepte && chemin.contains("/occurrence") -> respond("{}", HttpStatusCode.OK, json)
                else -> respondError(HttpStatusCode.ServiceUnavailable)
            }
        },
    )
    private val config get() = essai.services.config
    private val magasin = ViewModelStore()

    @AfterTest
    fun nettoyer() {
        magasin.clear()
        laisserFinirLeTravailDeFond()
        Dispatchers.resetMain()
        essai.nettoyer()
    }

    /** Une configuration complète sur `https://exemple.test`, au compte « alice ». */
    private fun vm(): ParametresViewModel {
        config.apply {
            urlServeur = "https://exemple.test"
            login = "alice"
            motDePasse = "secret"
            serveurCompatible = true
            datasetsCacheJson = """[{"id":5,"nom":"Inventaire","moduleCodes":["OCCTAX"]}]"""
            datasetsCreablesOcctax = setOf(5)
            idDataset = "5"
            listesCacheJson = """[{"id":100,"nom":"Saisie"}]"""
            taxaListeId = "100"
            observateursCacheJson = """[{"idRole":8,"nomComplet":"MARTIN Paul"}]"""
            idRoleUtilisateur = 8
            nomUtilisateur = "MARTIN Paul"
            versionDonneesChargees = GeoNatureConfig.VERSION_DONNEES_REQUISE
        }
        essai.services.taxRef.remplacerTout(mapOf(TaxRefCache.normaliser("Machaon") to TaxRefEntry(54468, "Papilio machaon", "Machaon")))
        essai.services.taxRef.versionSauvegardee = "17"
        essai.services.taxRef.listesSynchronisees = listOf(100)
        Dispatchers.setMain(UnconfinedTestDispatcher())
        return ViewModelProvider.create(magasin, viewModelFactory { initializer { ParametresViewModel(essai.services) } })[ParametresViewModel::class]
    }

    /** Un relevé OccTax en attente d'envoi, qui peut partir (espèce déterminée). */
    private fun saisieEnAttente() = runBlocking {
        essai.services.sortieStore.ajouter(
            Sortie(observations = listOf(Observation(espece = "Machaon", cdNom = 54468, latitude = 42.9, longitude = 1.6, nombre = 1, date = 1_700_000_000_000L))),
        )
    }

    private fun enAttente(): Int = runBlocking { essai.services.sortieStore.charger().count { !it.envoyeGeoNature } }

    private fun attendre(condition: () -> Boolean) {
        val fin = System.currentTimeMillis() + 5_000
        while (!condition()) {
            check(System.currentTimeMillis() < fin) { "délai dépassé" }
            Thread.sleep(10)
        }
    }

    private fun ParametresViewModel.evenement(): EvenementParametres = runBlocking { withTimeout(5_000) { evenements.first() } }

    /** L'autre serveur, au compte « alice » et au mot de passe tapé. */
    private fun ParametresViewModel.taperAutreServeur() {
        changerUrl("https://autre.test")
        changerMotDePasse("p2")
    }

    private fun verifierRienDeChange() {
        assertEquals("https://exemple.test", config.urlServeur)
        assertEquals("alice", config.login)
        assertEquals("secret", config.motDePasse)
        assertEquals("5", config.idDataset, "les sélections restent")
        assertEquals(8, config.idRoleUtilisateur, "l'utilisateur connecté reste")
        assertTrue(essai.services.taxRef.count > 0, "le référentiel reste")
    }

    @Test
    fun une_recherche_dans_la_liste_n_est_jamais_enregistree_comme_serveur() {
        val vm = vm()
        vm.changerUrl("pyr")
        vm.testerConnexion()
        assertEquals(ADRESSE_NON_VALIDE, vm.resultatTest?.texte)
        assertNull(vm.changementIdentite)
        assertEquals("https://exemple.test", config.urlServeur)
        assertEquals("5", config.idDataset, "rien n'est purgé")
        assertTrue(essai.services.taxRef.count > 0)
    }

    @Test
    fun retester_sa_connexion_sans_jeu_occtax_garde_le_resume_du_chargement() {
        val vm = vm()
        attendre { vm.resumeCacheVisible }
        // Des jeux de données jamais reçus : le résumé attend leur chargement.
        config.datasetsCacheJson = ""
        vm.testerConnexion()
        attendre { !vm.resumeCacheVisible }
        // Le serveur a dit que le compte n'en a aucun : tout ce qu'il a est chargé.
        config.sansJeuOcctax = true
        vm.testerConnexion()
        attendre { vm.resumeCacheVisible }
    }

    @Test
    fun la_coche_garde_la_connexion_precedente_si_la_nouvelle_n_est_pas_testee() {
        val vm = vm()
        vm.changerUrl("https://autre.test")
        vm.valider()
        assertEquals(
            EvenementParametres.Toast("Connexion modifiée mais non testée : la connexion précédente est conservée.", longue = true),
            vm.evenement(),
        )
        assertEquals(EvenementParametres.Fermer, vm.evenement())
        assertEquals("https://exemple.test", config.urlServeur)
        assertEquals("secret", config.motDePasse)
        assertEquals("5", config.idDataset)
        assertEquals("https://exemple.test", vm.url, "le champ revient à la connexion enregistrée")
    }

    @Test
    fun le_mot_de_passe_enregistre_ne_suit_pas_vers_un_autre_serveur() {
        val vm = vm()
        assertEquals("secret", vm.motDePasse)
        vm.changerUrl("https://autre.test/geonature")
        assertEquals("", vm.motDePasse, "il n'est pas destiné à ce serveur")
        assertEquals("alice", vm.login, "l'identifiant reste proposé")
        vm.changerUrl("https://exemple.test/")
        assertEquals("secret", vm.motDePasse, "de retour sur le serveur enregistré")
        // Un mot de passe tapé pour le nouveau serveur n'est pas effacé par une retouche de l'adresse.
        vm.changerUrl("https://autre.test")
        vm.changerMotDePasse("nouveau")
        vm.changerUrl("https://autre.test/geonature")
        assertEquals("nouveau", vm.motDePasse)
    }

    @Test
    fun un_autre_serveur_se_teste_puis_se_confirme_et_ne_s_applique_qu_apres_le_oui() {
        val vm = vm()
        vm.taperAutreServeur()
        vm.testerConnexion()
        attendre { vm.changementIdentite != null }
        val changement = assertNotNull(vm.changementIdentite)
        assertEquals("Changer de serveur ?", changement.titre)
        assertEquals("https://exemple.test", changement.ancien)
        assertEquals("https://autre.test", changement.nouveau)
        assertEquals(0, changement.enAttente)
        assertTrue(connexions.contains("autre.test alice"), "le test a bien eu lieu, avant la question")
        verifierRienDeChange()

        vm.annulerChangement()
        assertNull(vm.changementIdentite)
        verifierRienDeChange()
        assertEquals("https://exemple.test", vm.url, "le champ revient au serveur enregistré")
        assertEquals("secret", vm.motDePasse)
        assertNull(vm.resultatTest, "le résultat du test de l'autre serveur ne reste pas affiché")

        vm.taperAutreServeur()
        vm.testerConnexion()
        attendre { vm.changementIdentite != null }
        vm.confirmerChangement()
        assertEquals("https://autre.test", config.urlServeur)
        assertEquals("p2", config.motDePasse)
        assertEquals("", config.idDataset, "les sélections de l'ancien serveur sont vidées")
        assertEquals(0, essai.services.taxRef.count, "et son référentiel aussi")
        assertEquals(31, config.idRoleUtilisateur, "l'utilisateur connecté est celui du nouveau serveur")
        assertEquals("2.17.5", config.versionGeoNatureServeur)
        assertEquals(NatureMessage.SUCCES, vm.resultatTest?.nature)
    }

    @Test
    fun un_autre_compte_se_teste_puis_se_confirme_et_garde_les_taxons() {
        val vm = vm()
        vm.changerLogin("bob")
        vm.changerMotDePasse("pb")
        vm.testerConnexion()
        attendre { vm.changementIdentite != null }
        val changement = assertNotNull(vm.changementIdentite)
        assertEquals("Changer de compte ?", changement.titre)
        assertFalse(changement.serveur)
        assertTrue(changement.message.contains("compte « alice »") && changement.message.contains("compte « bob »"), changement.message)
        verifierRienDeChange()

        vm.confirmerChangement()
        assertEquals("bob", config.login)
        assertEquals("pb", config.motDePasse)
        assertEquals("", config.idDataset, "les sélections du compte précédent sont vidées")
        assertEquals(12, config.idRoleUtilisateur)
        assertEquals("DURAND Bob", config.nomUtilisateur)
        assertTrue(essai.services.taxRef.count > 0, "les taxons, communs au serveur, restent")
    }

    @Test
    fun un_test_rate_ne_change_rien_meme_hors_reseau() {
        val vm = vm()
        // Une faute de frappe : le compte est refusé.
        vm.changerLogin("bbo")
        vm.changerMotDePasse("pb")
        vm.testerConnexion()
        attendre { !vm.testEnCours && vm.resultatTest != null }
        assertEquals(NatureMessage.ERREUR, vm.resultatTest?.nature)
        assertNull(vm.changementIdentite)
        verifierRienDeChange()
        assertEquals("bbo", vm.login, "le champ garde ce qui a été tapé, pour le corriger")

        // Hors réseau, de même.
        reseau = false
        vm.changerLogin("bob")
        vm.testerConnexion()
        attendre { !vm.testEnCours && vm.resultatTest?.nature == NatureMessage.ERREUR }
        assertNull(vm.changementIdentite)
        verifierRienDeChange()
    }

    @Test
    fun retester_le_meme_serveur_ne_demande_rien() {
        val vm = vm()
        vm.changerUrl("https://exemple.test/")
        vm.testerConnexion()
        attendre { !vm.testEnCours }
        assertNull(vm.changementIdentite)
        assertEquals("https://exemple.test", config.urlServeur)
        assertEquals("5", config.idDataset)
        assertTrue(essai.services.taxRef.count > 0)
    }

    @Test
    fun changer_d_adresse_sans_rien_de_charge_ni_en_attente_ne_demande_rien() {
        val vm = vm()
        // Une adresse enregistrée par un premier test, sans qu'aucune donnée n'ait été chargée.
        config.reinitialiserSelectionsOcctax()
        essai.services.taxRef.vider()
        vm.taperAutreServeur()
        vm.testerConnexion()
        // Le message de réussite vient après l'enregistrement et l'écriture de l'utilisateur.
        attendre { config.urlServeur == "https://autre.test" && vm.resultatTest?.nature == NatureMessage.SUCCES }
        assertNull(vm.changementIdentite)
        assertEquals("p2", config.motDePasse)
        assertEquals(31, config.idRoleUtilisateur)
    }

    @Test
    fun des_saisies_en_attente_proposent_envoyer_supprimer_ou_annuler() {
        val vm = vm()
        config.reinitialiserSelectionsOcctax()
        essai.services.taxRef.vider()
        saisieEnAttente()
        vm.taperAutreServeur()
        vm.testerConnexion()
        attendre { vm.changementIdentite != null }
        val changement = assertNotNull(vm.changementIdentite)
        assertEquals(1, changement.enAttente)
        assertTrue(changement.envoiPossible)
        assertTrue(changement.message.contains("1 saisie attend encore d'être envoyée à exemple.test (OccTax : 1)"), changement.message)
        assertEquals("https://exemple.test", config.urlServeur)

        vm.annulerChangement()
        assertEquals("https://exemple.test", config.urlServeur)
        assertEquals(1, enAttente(), "Annuler garde la saisie")
    }

    @Test
    fun supprimer_demande_une_seconde_confirmation_puis_change() {
        val vm = vm()
        saisieEnAttente()
        vm.taperAutreServeur()
        vm.testerConnexion()
        attendre { vm.changementIdentite != null }

        vm.demanderSuppression()
        assertNull(vm.changementIdentite)
        assertNotNull(vm.suppressionAConfirmer)
        // Non à la seconde question : retour au choix.
        vm.annulerSuppression()
        assertNull(vm.suppressionAConfirmer)
        assertNotNull(vm.changementIdentite)
        assertEquals(1, enAttente())

        vm.demanderSuppression()
        vm.confirmerSuppression()
        attendre { config.urlServeur == "https://autre.test" && vm.resultatTest?.nature == NatureMessage.SUCCES }
        assertEquals(0, enAttente(), "la saisie en attente est effacée")
        assertEquals(31, config.idRoleUtilisateur)
        assertNull(vm.operationEnCours)
    }

    @Test
    fun envoyer_part_vers_l_ancien_serveur_avec_l_ancien_compte_puis_change() {
        val vm = vm()
        essai.services.nomenclatures.setAll(TYPES_NOMENCLATURE.associateWith { listOf(NomValeur(1, "x")) })
        saisieEnAttente()
        vm.taperAutreServeur()
        vm.testerConnexion()
        attendre { vm.changementIdentite != null }
        synchronized(connexions) { connexions.clear() }

        vm.envoyerAvantChangement()
        attendre { config.urlServeur == "https://autre.test" && vm.resultatTest?.nature == NatureMessage.SUCCES }
        assertEquals(0, enAttente(), "la saisie est partie")
        assertTrue(synchronized(connexions) { connexions.contains("exemple.test alice") }, "envoyée à l'ancien serveur, sous l'ancien compte : $connexions")
        assertFalse(synchronized(connexions) { connexions.any { it.startsWith("autre.test") } }, "rien n'est parti vers le nouveau")
        assertEquals(31, config.idRoleUtilisateur)
    }

    @Test
    fun un_envoi_incomplet_ne_change_rien_et_repose_la_question() {
        val vm = vm()
        essai.services.nomenclatures.setAll(TYPES_NOMENCLATURE.associateWith { listOf(NomValeur(1, "x")) })
        occtaxAccepte = false
        saisieEnAttente()
        vm.taperAutreServeur()
        vm.testerConnexion()
        attendre { vm.changementIdentite != null }

        vm.envoyerAvantChangement()
        attendre { vm.changementIdentite != null }
        val changement = assertNotNull(vm.changementIdentite)
        assertNotNull(changement.echec, "ce qui n'est pas parti est dit")
        assertEquals(1, changement.enAttente)
        verifierRienDeChange()
        assertEquals(1, enAttente())
    }

    /** Relecture du 29 novembre 2026 : rien d'envoyable (une saisie sans espèce reconnue), « Envoyer »
     *  répond aussitôt ; la question revient sous un nouveau numéro, pour que l'alerte d'iOS se
     *  présente de nouveau au lieu de rester close sur une question invisible. */
    @Test
    fun un_envoi_sans_rien_d_envoyable_repose_la_question_sous_un_nouveau_numero() {
        val vm = vm()
        runBlocking { essai.services.sortieStore.ajouter(Sortie(observations = listOf(Observation(espece = "Inconnue", latitude = 42.9, longitude = 1.6)))) }
        vm.taperAutreServeur()
        vm.testerConnexion()
        attendre { vm.changementIdentite != null }
        val numero = vm.numeroQuestion

        vm.envoyerAvantChangement()
        attendre { vm.changementIdentite != null && vm.operationEnCours == null }
        assertTrue(vm.numeroQuestion > numero, "une nouvelle question, une nouvelle alerte")
        assertNotNull(assertNotNull(vm.changementIdentite).echec)
        verifierRienDeChange()
    }

    @Test
    fun la_coche_sur_une_configuration_incomplete_passe_aussi_par_le_test_et_la_question() {
        val vm = vm()
        // Incomplète : le jeu de données par défaut a disparu.
        config.idDataset = ""
        saisieEnAttente()
        vm.taperAutreServeur()
        vm.valider()
        attendre { vm.changementIdentite != null }
        assertEquals(1, assertNotNull(vm.changementIdentite).enAttente)
        assertEquals("https://exemple.test", config.urlServeur, "rien n'est enregistré sans réponse")
        assertTrue(essai.services.taxRef.count > 0)
    }

    @Test
    fun la_coche_refuse_une_adresse_vide() {
        val vm = vm()
        config.idDataset = ""
        vm.changerUrl("")
        vm.valider()
        assertEquals(EvenementParametres.Toast(ADRESSE_NON_VALIDE, longue = true), vm.evenement())
        assertEquals("https://exemple.test", config.urlServeur)
        assertTrue(essai.services.taxRef.count > 0)
    }

    @Test
    fun charger_refuse_une_connexion_modifiee() {
        val vm = vm()
        vm.changerLogin("bob")
        vm.charger()
        assertEquals(
            EvenementParametres.Toast("Connexion modifiée : testez-la avant de charger les données.", longue = true),
            vm.evenement(),
        )
        assertFalse(vm.synchroEnCours)
        assertEquals("alice", config.login)
    }

    private companion object {
        /** Tous les types de nomenclature d'un relevé : l'envoi ne les redemande pas au serveur. */
        val TYPES_NOMENCLATURE = listOf(
            "METH_OBS", "STATUT_OBS", "SEXE", "STADE_VIE", "STATUT_BIO", "ETA_BIO",
            "PREUVE_EXIST", "OBJ_DENBR", "TYP_DENBR", "OCC_COMPORTEMENT", "METH_DETERMIN", "TYPE_MEDIA",
        )
    }
}
