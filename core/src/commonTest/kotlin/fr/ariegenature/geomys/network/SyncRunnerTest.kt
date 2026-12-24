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

package fr.ariegenature.geomys.network

import fr.ariegenature.geomys.ServicesDeTest
import fr.ariegenature.geomys.model.GeoNatureDataset
import fr.ariegenature.geomys.network.ServeurSimule.Companion.json
import fr.ariegenature.geomys.network.ServeurSimule.Companion.panne
import fr.ariegenature.geomys.network.ServeurSimule.Companion.statut
import fr.ariegenature.geomys.store.ChangementConnexion
import fr.ariegenature.geomys.store.GeoNatureConfig
import fr.ariegenature.geomys.store.ModeSaisie
import fr.ariegenature.geomys.store.enregistrerConnexion
import fr.ariegenature.geomys.store.io.listeDepuisJson
import fr.ariegenature.geomys.store.suivisSeuls
import io.ktor.http.HttpMethod
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** La synchro globale (« Recharger les données ») de bout en bout, sur un GeoNature simulé :
 *  la version automatisée du critère de sortie du lot 2, en ligne puis hors ligne. Propre au
 *  portage : sous Android, SyncRunner n'était testé que par des gardes sur sa source. */
class SyncRunnerTest {

    private val t = ServicesDeTest()
    private val s get() = t.services

    @AfterTest
    fun nettoyer() = t.nettoyer()

    private fun configurer() {
        s.config.urlServeur = t.serveur.base
        s.config.login = "alice"
        s.config.motDePasse = "pwd"
        // La liste choisie dans Paramètres : depuis le 21 octobre, seules les listes utiles se chargent.
        s.config.taxaListeId = "100"
    }

    @Test
    fun synchro_complete_remplit_tous_les_caches() = runTest {
        configurer()
        t.serveur.routerGeoNatureComplet()
        s.synchro.executer()

        val fin = s.synchro.etat.value
        assertTrue(fin.termine)
        assertTrue(fin.succes, fin.resume)
        assertEquals("17", s.taxRef.versionSauvegardee)
        assertEquals(1, s.taxRef.nbTaxonsUniques)
        assertEquals(listOf(100), s.taxRef.listesSynchronisees)
        assertEquals(1, s.nomenclatures.count)
        assertEquals("1", s.nomenclatures.defautPour("SEXE"))
        assertEquals(listOf(12), listeDepuisJson(GeoNatureDataset.serializer(), s.config.datasetsCacheJson).map { it.id })
        assertEquals(setOf(12), s.config.datasetsCreablesOcctax)
        assertTrue(s.config.listesCacheJson.contains("Faune"))
        assertTrue(s.config.observateursCacheJson.contains("DUPONT Jean"))
        assertEquals(1, s.habitatsOcctax.count)
        assertEquals(1, s.habitatsOccHab.count)
        assertTrue(s.config.occhabDisponible)
        assertNotNull(s.stationsServeur.dateChargement, "stations serveur chargées, même vides")
        assertEquals(1, s.monitoringModules.countModulesEnCache())
        assertEquals("Forêt de Foix", s.monitoringObjets.labelObjetEnCache("STOM", "site", 5))
        assertEquals(GeoNatureConfig.VERSION_DONNEES_REQUISE, s.config.versionDonneesChargees)
        assertEquals(1, s.config.idRoleUtilisateur, "l'utilisateur de la connexion, repris par la synchro")
    }

    /** Audit du 29 novembre 2026, C9 : un autre compte enregistré sans test de connexion réussi (un
     *  redémarrage après un test raté), puis rechargé. La synchro reprend l'utilisateur de sa propre
     *  connexion, en saisie simplifiée aussi ; celui du compte précédent ne survit plus. */
    @Test
    fun un_rechargement_sans_test_reprend_l_utilisateur_du_nouveau_compte_en_saisie_simplifiee() = runTest {
        configurer()
        s.config.idRoleUtilisateur = 8
        s.config.nomUtilisateur = "MARTIN Paul"
        s.config.idOrganisme = 3
        assertEquals(ChangementConnexion.IDENTITE, s.enregistrerConnexion(t.serveur.base, "bob", "pwd"))
        t.serveur.routerGeoNatureComplet(utilisateur = """{"id_role":21,"id_organisme":4,"nom_complet":"LEROY Bob"}""")
        s.synchro.executer(occtaxSeul = true)

        val fin = s.synchro.etat.value
        assertTrue(fin.succes, fin.resume)
        assertEquals(21, s.config.idRoleUtilisateur)
        assertEquals("LEROY Bob", s.config.nomUtilisateur)
        assertEquals(4, s.config.idOrganisme)
        assertTrue("/api/occtax/defaultNomenclatures?organism=4" in t.serveur.chemins, "les défauts de son organisme : ${t.serveur.chemins}")
    }

    /** 14 novembre 2026 : en saisie simplifiée, le chargement ne prend que les données de la saisie
     *  multi-taxons ; un rechargement en mode pro rend Suivis et OccHab. */
    @Test
    fun synchro_simplifiee_ne_charge_que_la_saisie_multi_taxons() = runTest {
        configurer()
        t.serveur.routerGeoNatureComplet()
        s.synchro.executer(occtaxSeul = true)

        val fin = s.synchro.etat.value
        assertTrue(fin.termine)
        assertTrue(fin.succes, fin.resume)
        // La saisie multi-taxons a tout ce qu'il lui faut.
        assertEquals("17", s.taxRef.versionSauvegardee)
        assertEquals(listOf(100), s.taxRef.listesSynchronisees)
        assertEquals(1, s.nomenclatures.count)
        assertEquals(listOf(12), listeDepuisJson(GeoNatureDataset.serializer(), s.config.datasetsCacheJson).map { it.id })
        assertTrue(s.config.observateursCacheJson.contains("DUPONT Jean"))
        assertEquals(1, s.habitatsOcctax.count, "l'habitat du relevé est un champ d'OccTax")
        // Ni Suivis ni OccHab.
        assertEquals(0, s.monitoringModules.countModulesEnCache())
        assertEquals(0, s.habitatsOccHab.count)
        assertNull(s.stationsServeur.dateChargement)
        assertEquals("", s.config.datasetsOcchabCacheJson)
        assertTrue(s.config.donneesSimplifiees)
        assertEquals(GeoNatureConfig.VERSION_DONNEES_REQUISE, s.config.versionDonneesChargees)
        assertFalse(t.serveur.chemins.any { "monitorings" in it }, "aucune route des Suivis : ${t.serveur.chemins.filter { "monitorings" in it }}")

        s.synchro.accuserReception()
        s.synchro.executer()
        assertEquals(1, s.monitoringModules.countModulesEnCache())
        assertEquals(1, s.habitatsOccHab.count)
        assertFalse(s.config.donneesSimplifiees)
    }

    /** Audit du 14 novembre 2026, M53 : l'indicateur suit ce que la synchro a fait. */
    @Test
    fun un_chargement_rate_ne_change_pas_l_indicateur_des_donnees_simplifiees() = runTest {
        configurer()
        t.serveur.routerGeoNatureComplet()
        s.synchro.executer()
        s.synchro.accuserReception()
        assertFalse(s.config.donneesSimplifiees)

        // Données pro complètes, puis un chargement simplifié sans réseau : rien n'a été retiré.
        val avantPanne = t.serveur.requetes.size
        t.serveur.router { panne() }
        s.synchro.executer(occtaxSeul = true)
        // Serveur injoignable : la sonde arrête le chargement avant toute étape, et le dit.
        assertEquals(SyncRunner.SERVEUR_INJOIGNABLE, s.synchro.etat.value.resume)
        assertFalse(s.synchro.etat.value.succes)
        assertEquals(1, t.serveur.requetes.size - avantPanne, "une seule demande : la sonde")
        s.synchro.accuserReception()
        assertFalse(s.config.donneesSimplifiees, "Monitoring et OccHab ont toujours leurs données")

        // Données simplifiées, puis un chargement pro sans réseau : rien n'est revenu.
        t.serveur.routerGeoNatureComplet()
        s.synchro.executer(occtaxSeul = true)
        s.synchro.accuserReception()
        assertTrue(s.config.donneesSimplifiees)
        t.serveur.router { panne() }
        s.synchro.executer()
        assertTrue(s.config.donneesSimplifiees, "le bandeau des Paramètres doit rester")
    }

    /** Rien de ce que la synchro précédente avait écrit ne doit disparaître. */
    private fun verifierDonneesIntactes() {
        assertEquals("17", s.taxRef.versionSauvegardee)
        assertEquals(1, s.taxRef.nbTaxonsUniques)
        assertEquals(1, s.nomenclatures.count)
        assertEquals(1, s.habitatsOcctax.count)
        assertEquals(1, s.monitoringModules.countModulesEnCache())
        assertTrue(s.config.datasetsCacheJson.contains("JDD test"))
    }

    @Test
    fun hors_ligne_avec_session_en_cache_chaque_etape_echoue_sans_rien_effacer() = runTest {
        configurer()
        t.serveur.routerGeoNatureComplet()
        s.synchro.executer()
        s.synchro.accuserReception()

        // Plus de réseau, mais la session du login précédent vaut encore 5 minutes : chaque étape
        // échoue à son tour, et le compte-rendu les énumère.
        // Le réseau tombe juste après la sonde du serveur, qui reçoit encore sa réponse.
        var sonde = true
        t.serveur.router { _ -> if (sonde) statut(404).also { sonde = false } else panne() }
        s.synchro.executer()

        val fin = s.synchro.etat.value
        assertTrue(fin.termine)
        assertFalse(fin.succes)
        assertTrue(fin.resume.orEmpty().startsWith("⚠ Chargement incomplet"), fin.resume)
        assertTrue(fin.resume.orEmpty().contains("TaxRef"), fin.resume)
        verifierDonneesIntactes()
    }

    @Test
    fun hors_ligne_au_demarrage_chaque_etape_echoue_sans_rien_effacer() = runTest {
        configurer()
        t.serveur.routerGeoNatureComplet()
        s.synchro.executer()

        // Appli relancée hors couverture : aucune session. Sous Android, la config Occtax
        // s'authentifiait hors de son try et l'erreur réseau remontait au filet final (« Chargement
        // interrompu : UnknownHostException… », constaté sur l'A12 et l'iPhone le 18 octobre :
        // défaut n° 6 de l'inventaire). Corrigé : chaque étape échoue à son tour, comme avec une
        // session en cache.
        // Le réseau tombe juste après la sonde du serveur, qui reçoit encore sa réponse.
        var sonde = true
        t.serveur.router { _ -> if (sonde) statut(404).also { sonde = false } else panne() }
        t.redemarrer()
        s.synchro.executer()

        val fin = s.synchro.etat.value
        assertTrue(fin.termine)
        assertFalse(fin.succes)
        assertTrue(fin.resume.orEmpty().startsWith("⚠ Chargement incomplet"), fin.resume)
        assertTrue(fin.resume.orEmpty().contains("TaxRef"), fin.resume)
        verifierDonneesIntactes()
    }

    @Test
    fun hors_ligne_au_redemarrage_les_donnees_restent_lisibles() = runTest {
        configurer()
        t.serveur.routerGeoNatureComplet()
        s.synchro.executer()
        t.serveur.router { panne() }
        // Démarrage à froid : tout se relit depuis le disque et les réglages, sans réseau.
        t.redemarrer()
        assertEquals(1, s.taxRef.nbTaxonsUniques)
        assertEquals(4319, s.taxRef.get("gobemouche gris")?.cdNom)
        assertEquals(1, s.habitatsOcctax.rechercher("hêtraie", 5).size)
        assertEquals(1, s.monitoringModules.countModulesEnCache())
        assertEquals(listOf("STOM"), s.monitoring.chargerModules(s.config).map { it.moduleCode })
    }

    @Test
    fun lancer_confie_la_synchro_a_l_execution_longue() = runTest {
        configurer()
        t.serveur.routerGeoNatureComplet()
        s.synchro.lancer()
        assertEquals(1, t.travauxLongs.size)
        assertFalse(s.synchro.etat.value.termine, "rien ne tourne avant l'exécution longue")
        t.travauxLongs.single().invoke()
        assertTrue(s.synchro.etat.value.succes)
    }

    @Test
    fun une_seule_synchro_a_la_fois() = runTest {
        configurer()
        t.serveur.routerGeoNatureComplet()
        s.synchro.lancer()
        s.synchro.lancer()
        // La garde atomique d'executer ignore le second lancement s'il arrive pendant le premier ;
        // lancés l'un après l'autre, ils synchronisent deux fois, sans conflit.
        t.travauxLongs.forEach { it.invoke() }
        assertTrue(s.synchro.etat.value.succes)
        assertFalse(s.synchro.actif)
    }

    @Test
    fun un_premier_chargement_sans_liste_choisie_n_est_pas_un_echec() = runTest {
        // Aucune liste encore utile (ni choisie, ni imposée) : TaxRef reste vide mais daté, pour que
        // Paramètres propose les sélections, dont le choix de la liste (21 octobre).
        configurer()
        s.config.taxaListeId = ""
        t.serveur.routerGeoNatureComplet()
        s.synchro.executer()
        val fin = s.synchro.etat.value
        assertTrue(fin.succes, fin.resume)
        assertFalse(fin.resume.orEmpty().contains("TaxRef"), fin.resume)
        assertTrue(s.taxRef.aDesDonnees, "le cache existe : les sélections s'affichent")
        assertEquals("17", s.taxRef.versionSauvegardee)
        assertEquals(emptyList(), s.taxRef.listesSynchronisees, "rien n'est téléchargé")
        assertTrue(t.serveur.requetes.none { "id_liste=" in it.url.encodedPathAndQuery }, "aucune page de taxons demandée")
    }

    // ─── Compte sans jeu de données d'OccTax (ticket n° 9) ───

    private val unJeu = json("""[{"id_dataset":12,"dataset_name":"JDD test","modules":["OCCTAX"]}]""")

    /** Un chargement en mode pro, où le serveur répond [jeux] à la liste des jeux de données et
     *  [creables] à celle des jeux où le compte peut saisir. Rend le compte-rendu. */
    private suspend fun charger(jeux: ServeurSimule.Reponse, creables: ServeurSimule.Reponse): String {
        s.preferences.modeSaisie = ModeSaisie.PRO
        val routes = ServeurSimule().apply { routerGeoNatureComplet() }
        t.serveur.routerRequetes { requete ->
            val chemin = requete.url.encodedPathAndQuery
            when {
                !chemin.startsWith("/api/meta/datasets") -> routes.repondreA(requete)
                requete.method == HttpMethod.Post -> creables
                else -> jeux
            }
        }
        s.synchro.accuserReception()
        s.synchro.executer()
        assertEquals(1, s.monitoringModules.countModulesEnCache(), "les protocoles, eux, sont chargés")
        return s.synchro.etat.value.resume.orEmpty()
    }

    @Test
    fun le_serveur_dit_que_le_compte_n_a_aucun_jeu_monitoring_s_ouvre_seul() = runTest {
        configurer()
        charger(jeux = unJeu, creables = json("[]"))
        assertTrue(s.suivisSeuls, "un jeu visible, aucun où saisir")
        charger(jeux = unJeu, creables = unJeu)
        assertFalse(s.suivisSeuls, "un jeu où saisir : les sélections sont de nouveau demandées")
    }

    @Test
    fun aucun_jeu_visible_monitoring_s_ouvre_seul() = runTest {
        configurer()
        charger(jeux = json("[]"), creables = panne())
        assertTrue(s.suivisSeuls)
    }

    @Test
    fun des_jeux_non_charges_n_ouvrent_pas_monitoring_seul() = runTest {
        configurer()
        val resume = charger(jeux = statut(500), creables = unJeu)
        assertFalse(s.suivisSeuls, "le compte a peut-être des jeux")
        assertTrue("Jeux de données (" in resume, resume)
    }

    @Test
    fun des_droits_de_saisie_non_recus_se_disent_et_n_ouvrent_pas_monitoring_seul() = runTest {
        // Sans eux, aucun jeu n'est proposé : Paramètres reste bloqué, et l'échec ne se disait pas.
        configurer()
        val resume = charger(jeux = unJeu, creables = statut(500))
        assertFalse(s.suivisSeuls)
        assertTrue("Droits de saisie sur les jeux de données (non reçus)" in resume, resume)
        // Déjà connus, ils servent encore : rien ne manque.
        charger(jeux = unJeu, creables = unJeu)
        assertFalse("Droits de saisie" in charger(jeux = unJeu, creables = statut(500)))
    }

    @Test
    fun un_rechargement_rate_garde_ce_que_le_serveur_avait_dit() = runTest {
        configurer()
        charger(jeux = unJeu, creables = json("[]"))
        charger(jeux = statut(500), creables = statut(500))
        assertTrue(s.suivisSeuls)
        // Un autre compte : ce qu'on savait de l'ancien ne vaut plus.
        assertEquals(ChangementConnexion.IDENTITE, s.enregistrerConnexion(t.serveur.base, "bob", "pwd"))
        charger(jeux = statut(500), creables = statut(500))
        assertFalse(s.suivisSeuls)
    }
}
