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

// Propre au portage (audit du 29 novembre 2026, changement de serveur ou de compte).

package fr.ariegenature.geomys.envoi

import fr.ariegenature.geomys.ServicesDeTest
import fr.ariegenature.geomys.model.Denombrement
import fr.ariegenature.geomys.model.MediaSuivi
import fr.ariegenature.geomys.model.OccHabHabitat
import fr.ariegenature.geomys.model.OccHabStation
import fr.ariegenature.geomys.model.Observation
import fr.ariegenature.geomys.model.SaisieEnAttente
import fr.ariegenature.geomys.model.Sortie
import fr.ariegenature.geomys.network.ServeurSimule
import fr.ariegenature.geomys.network.ServeurSimule.Companion.json
import fr.ariegenature.geomys.network.ServeurSimule.Companion.statut
import fr.ariegenature.geomys.network.texte
import fr.ariegenature.geomys.occhab.versOrigineJson
import fr.ariegenature.geomys.occtax.SessionSaisieOcctax
import fr.ariegenature.geomys.store.EnvoisEnAttente
import fr.ariegenature.geomys.store.NomValeur
import fr.ariegenature.geomys.store.envoisEnAttente
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.SYSTEM

/**
 * « Envoyer » et « Supprimer » tout ce qui attend, avant un changement de serveur ou de compte
 * ([envoyerToutCeQuiAttend], [supprimerToutCeQuiAttend]), et [envoiEnCours]. L'envoi part avec la
 * connexion enregistrée sans y rien écrire, et compte à part ce qui ne peut pas partir ; la
 * suppression n'efface que ce que compte [envoisEnAttente], avec les seuls médias de ce qu'elle
 * efface, et garde l'historique.
 */
class ToutCeQuiAttendTest {

    private val t = ServicesDeTest()
    private val serveur get() = t.serveur
    private val s get() = t.services
    private val config get() = t.services.config
    private val systeme = FileSystem.SYSTEM
    private val dossierMedias = t.dossier / "fichiers" / "medias"
    private val verrou = SynchronizedObject()

    /** Les logins reçus : hôte et corps. */
    private val logins = mutableListOf<String>()
    private val prochainIdSuivi = atomic(41)

    @BeforeTest
    fun setup() {
        // Toutes les nomenclatures en cache : l'envoi OccTax n'en redemande aucune.
        s.nomenclatures.setAll(TYPES_NOMENCLATURE.associateWith { listOf(NomValeur(1, "x")) })
        config.apply {
            urlServeur = serveur.base
            login = "alice"; motDePasse = "pwd"; idDataset = "12"
        }
        serveur.routerRequetes { repondre(it) }
    }

    @AfterTest
    fun nettoyer() = t.nettoyer()

    /** Un serveur nominal : OccTax, Suivis et OccHab acceptent tout. */
    private fun repondre(requete: HttpRequestData): ServeurSimule.Reponse {
        val chemin = requete.url.encodedPath
        return when {
            chemin.startsWith("/api/auth/login") -> {
                synchronized(verrou) { logins += "${requete.url.host} ${requete.texte}" }
                json(LOGIN)
            }
            chemin.endsWith("/only/releve") -> json("""{"id":100}""")
            chemin.contains("/occurrence") -> json("{}")
            requete.method == HttpMethod.Post && chemin.startsWith("/api/monitorings/object/") ->
                json("""{"id":${prochainIdSuivi.getAndIncrement()}}""")
            requete.method == HttpMethod.Post && chemin.startsWith("/api/occhab/stations/") -> json("""{"id":77}""")
            else -> statut(404)
        }
    }

    private fun obs(id: String, cdNom: Int? = 4001, medias: List<String> = emptyList(), denombrements: List<Denombrement> = emptyList()) =
        Observation(
            id = id, espece = "Merle", cdNom = cdNom, latitude = 42.9, longitude = 1.4,
            nombre = 1, releveId = "R-$id", date = 1_700_000_000_000L,
            mediaUrisCounting0 = medias, denombrementsAdditionnels = denombrements,
        )

    private fun saisieSuivi(
        uuid: String,
        etat: SaisieEnAttente.Etat = SaisieEnAttente.Etat.PENDING,
        parentUuidLocal: String? = null,
        champsManquants: List<String>? = null,
        medias: List<String> = emptyList(),
    ) = SaisieEnAttente(
        uuid = uuid, moduleCode = "STOC", objectType = "visite", parentUuidLocal = parentUuidLocal,
        parentIdField = "id_base_site", valeursJson = """{"comments":"$uuid"}""", etat = etat,
        champsManquants = champsManquants, mediaPathsLocal = medias,
        mediasSuivis = medias.map { MediaSuivi(it, titre = "Photo") }.takeIf { it.isNotEmpty() },
    )

    private fun station(id: String, commentaire: String? = null) = OccHabStation(
        id = id, latitude = 42.9, longitude = 1.4, idDataset = 12, comment = commentaire,
        habitats = listOf(OccHabHabitat(cdHab = 1, habitatLabel = "Pelouse")),
    )

    /** Un média importé dans `medias/`, et son URI. */
    private fun media(nom: String): String {
        systeme.createDirectories(dossierMedias)
        systeme.write(dossierMedias / nom) { writeUtf8(nom) }
        return "file://${dossierMedias / nom}"
    }

    private fun loginsRecus(): List<String> = synchronized(verrou) { logins.toList() }

    // ── Envoyer ────────────────────────────────────────────────────────────────────

    @Test
    fun envoyer_part_avec_la_connexion_enregistree_et_compte_ce_qui_ne_peut_pas_partir() = runTest {
        s.sortieStore.ajouter(Sortie(id = "avec-espece", observations = listOf(obs("o1"))))
        s.sortieStore.ajouter(Sortie(id = "sans-espece", observations = listOf(obs("o2", cdNom = null))))
        val etapes = mutableListOf<String>()

        val bilan = s.envoyerToutCeQuiAttend { etapes += it }

        assertEquals(ComptesParType(saisies = 1), bilan.envoyees)
        assertEquals(ComptesParType(), bilan.echecs)
        assertEquals(ComptesParType(saisies = 1), bilan.nonEnvoyables)
        assertEquals(EnvoisEnAttente(saisies = 1, visites = 0, stations = 0), bilan.restantes, "recompté après l'envoi")
        assertFalse(bilan.toutEstParti)
        assertEquals(
            listOf("OccTax : 1 saisie sans espèce reconnue ne peut pas partir ; complétez-la ou supprimez-la."),
            bilan.messages,
        )
        assertTrue(s.sortieStore.charger().first { it.id == "avec-espece" }.envoyeGeoNature)
        assertTrue(etapes.any { it.startsWith("OccTax · Envoi 1/1") }, "progression : $etapes")
        // L'ancienne connexion, celle qui est enregistrée, et rien d'écrit dans la configuration.
        val logins = loginsRecus()
        assertTrue(logins.isNotEmpty() && logins.all { it.startsWith("geonature.test ") && "\"login\":\"alice\"" in it }, "$logins")
        assertEquals(serveur.base, config.urlServeur)
        assertEquals("alice", config.login)
        assertEquals("pwd", config.motDePasse)
    }

    @Test
    fun une_saisie_des_suivis_a_completer_retient_ce_qui_lui_est_rattache() = runTest {
        s.outbox.ajouter(saisieSuivi("visite-incomplete", champsManquants = listOf("Heure de fin")))
        s.outbox.ajouter(saisieSuivi("observation", parentUuidLocal = "visite-incomplete"))
        s.outbox.ajouter(saisieSuivi("visite-complete"))
        val etapes = mutableListOf<String>()

        val bilan = s.envoyerToutCeQuiAttend { etapes += it }

        assertEquals(ComptesParType(visites = 1), bilan.envoyees)
        assertEquals(ComptesParType(), bilan.echecs, "« à compléter » n'est pas un échec ici : rien n'a été tenté")
        assertEquals(ComptesParType(visites = 2), bilan.nonEnvoyables, "la visite à compléter ET son observation")
        assertEquals(EnvoisEnAttente(saisies = 0, visites = 2, stations = 0), bilan.restantes)
        assertEquals(
            listOf(
                "Suivis : À compléter — 1 champ obligatoire : Heure de fin",
                "Suivis : 1 donnée rattachée à une saisie à compléter ne partira qu'avec elle.",
            ),
            bilan.messages,
            "sans les simples succès",
        )
        assertTrue(etapes.all { it.startsWith("Suivis · ") }, "progression : $etapes")
    }

    @Test
    fun sans_droit_de_creation_occhab_les_stations_ne_partent_pas() = runTest {
        s.occHabStore.upsertStation("sa", station("A"))
        config.occhabPeutCreer = false

        val bilan = s.envoyerToutCeQuiAttend()

        assertEquals(ComptesParType(), bilan.envoyees)
        assertEquals(ComptesParType(), bilan.echecs)
        assertEquals(ComptesParType(stations = 1), bilan.nonEnvoyables)
        assertEquals(EnvoisEnAttente(saisies = 0, visites = 0, stations = 1), bilan.restantes)
        assertEquals(
            listOf("OccHab : ce compte n'a pas le droit de créer des stations sur ce serveur ; 1 saisie n'est pas partie."),
            bilan.messages,
        )
        assertTrue(serveur.requetes.isEmpty(), "rien n'est demandé au serveur : ${serveur.chemins}")
        assertNull(s.occHabStore.charger().single().derniereErreurEnvoi, "aucune erreur posée sur la saisie")
    }

    @Test
    fun avec_le_droit_de_creation_les_stations_partent() = runTest {
        s.occHabStore.upsertStation("sa", station("A"))
        config.occhabPeutCreer = true

        val bilan = s.envoyerToutCeQuiAttend()

        assertEquals(ComptesParType(stations = 1), bilan.envoyees, bilan.messages.toString())
        assertTrue(bilan.toutEstParti)
        assertTrue(s.occHabStore.charger().single().envoyeGeoNature)
        assertTrue(serveur.chemins.any { it.startsWith("/api/occhab/stations/") })
    }

    @Test
    fun un_echec_reste_a_regler_avec_son_erreur() = runTest {
        s.sortieStore.ajouter(Sortie(id = "a", observations = listOf(obs("o1"))))
        serveur.routerRequetes { requete ->
            if (requete.url.encodedPath.startsWith("/api/auth/login")) json(LOGIN) else statut(503)
        }

        val bilan = s.envoyerToutCeQuiAttend()

        assertEquals(ComptesParType(), bilan.envoyees)
        assertEquals(ComptesParType(saisies = 1), bilan.echecs)
        assertEquals(EnvoisEnAttente(saisies = 1, visites = 0, stations = 0), bilan.restantes)
        assertTrue(bilan.messages.single().startsWith("OccTax : "), bilan.messages.toString())
        assertNotNull(s.sortieStore.charger().single().derniereErreurEnvoi, "l'erreur reste visible dans « Mes saisies »")
    }

    @Test
    fun sans_connexion_configuree_rien_ne_part() = runTest {
        config.motDePasse = ""
        s.sortieStore.ajouter(Sortie(id = "a", observations = listOf(obs("o1"))))
        s.outbox.ajouter(saisieSuivi("v1"))

        val bilan = s.envoyerToutCeQuiAttend()

        assertEquals(listOf(EnvoiGroupe.MESSAGE_CONFIGURATION_REQUISE), bilan.messages)
        assertEquals(ComptesParType(), bilan.envoyees)
        assertEquals(ComptesParType(), bilan.echecs)
        assertEquals(ComptesParType(), bilan.nonEnvoyables)
        assertEquals(EnvoisEnAttente(saisies = 1, visites = 1, stations = 0), bilan.restantes)
        assertTrue(serveur.requetes.isEmpty(), "rien n'est demandé au serveur : ${serveur.chemins}")
        assertNull(s.sortieStore.charger().single().derniereErreurEnvoi)
        assertEquals(SaisieEnAttente.Etat.PENDING, s.outbox.tout().single().etat)
    }

    @Test
    fun rien_qui_attende_tout_est_parti() = runTest {
        val bilan = s.envoyerToutCeQuiAttend()
        assertTrue(bilan.toutEstParti)
        assertEquals(ComptesParType(), bilan.envoyees)
        assertTrue(bilan.messages.isEmpty())
        assertTrue(serveur.requetes.isEmpty())
    }

    // ── Supprimer ──────────────────────────────────────────────────────────────────

    @Test
    fun supprimer_n_efface_que_ce_qui_attend_avec_ses_seuls_medias() = runTest {
        // OccTax : une envoyée et une importée restent, deux à envoyer partent.
        val partage = media("partage.jpg")
        s.sortieStore.ajouter(Sortie(id = "envoyee", envoyeGeoNature = true, observations = listOf(obs("oe", medias = listOf(media("envoyee.jpg"), partage)))))
        s.sortieStore.ajouter(Sortie(id = "importee", estImportee = true, observations = listOf(obs("oi"))))
        s.sortieStore.ajouter(
            Sortie(
                id = "a-envoyer",
                observations = listOf(
                    obs("oa", medias = listOf(media("a-envoyer.jpg"), partage), denombrements = listOf(Denombrement(mediaUris = listOf(media("denombrement.jpg"))))),
                ),
            ),
        )
        s.sortieStore.ajouter(Sortie(id = "vide"))
        // Suivis : l'envoyée reste ; en attente, en erreur, restée en cours d'envoi, et l'enfant, partent.
        s.outbox.ajouter(saisieSuivi("envoyee", etat = SaisieEnAttente.Etat.SENT, medias = listOf(media("suivi-envoye.jpg"))))
        s.outbox.ajouter(saisieSuivi("en-attente", medias = listOf(media("suivi-en-attente.jpg"))))
        s.outbox.ajouter(saisieSuivi("enfant", parentUuidLocal = "en-attente"))
        s.outbox.ajouter(saisieSuivi("en-erreur", etat = SaisieEnAttente.Etat.ERROR))
        s.outbox.ajouter(saisieSuivi("interrompue", etat = SaisieEnAttente.Etat.SENDING))
        // OccHab : une saisie envoyée, une à envoyer, une mixte, une station envoyée remise en édition.
        s.occHabStore.upsertStation("envoyee", station("A"))
        s.occHabStore.marquerStationEnvoyee("envoyee", "A", 100)
        s.occHabStore.upsertStation("a-envoyer", station("B"))
        s.occHabStore.upsertStation("mixte", station("C"))
        s.occHabStore.marquerStationEnvoyee("mixte", "C", 101)
        s.occHabStore.upsertStation("mixte", station("D"))
        s.occHabStore.upsertStation("reedition", station("E", commentaire = "tel qu'envoyé"))
        s.occHabStore.marquerStationEnvoyee("reedition", "E", 102)
        val envoyee = s.occHabStore.stationsDeSaisie("reedition").single()
        s.occHabStore.upsertStation(
            "reedition",
            envoyee.copy(comment = "modifié", envoyeGeoNature = false, origineEnvoyee = true, origineJson = envoyee.versOrigineJson()),
        )
        // Un média orphelin récent, que rien ne vise : le balayage du démarrage s'en charge, pas la suppression.
        media("orphelin.jpg")
        // Les vérifications « Donnée exceptionnelle » d'une observation retirée et d'une qui reste.
        systeme.write(t.dossier / "fichiers" / "profils_taxons.json") {
            writeUtf8("""[{"obsId":"oa","cle":"c1","messages":["écart"]},{"obsId":"oe","cle":"c2"}]""")
        }
        val avant = s.envoisEnAttente()

        val bilan = s.supprimerToutCeQuiAttend()

        assertEquals(EnvoisEnAttente(saisies = 2, visites = 4, stations = 3), avant)
        assertEquals(ComptesParType(saisies = 2, visites = 4, stations = 3), bilan.supprimees, "exactement ce qui était compté")
        assertTrue(bilan.persiste)
        assertEquals(EnvoisEnAttente(0, 0, 0), bilan.restantes)
        assertEquals(setOf("envoyee", "importee"), s.sortieStore.charger().map { it.id }.toSet())
        assertEquals(listOf("envoyee"), s.outbox.tout().map { it.uuid })
        val saisiesOccHab = s.occHabStore.charger().associateBy { it.id }
        assertEquals(setOf("envoyee", "mixte", "reedition"), saisiesOccHab.keys)
        assertTrue(saisiesOccHab.values.all { it.envoyeGeoNature })
        assertEquals(listOf("C"), saisiesOccHab.getValue("mixte").stations.map { it.id })
        val restauree = saisiesOccHab.getValue("reedition").stations.single()
        assertEquals("tel qu'envoyé", restauree.comment, "la version envoyée revient")
        assertEquals(102, restauree.idStationServeur)
        assertTrue(restauree.envoyeGeoNature)
        assertFalse(restauree.origineEnvoyee)
        assertNull(restauree.origineJson)
        // Les médias des seules saisies retirées.
        val restants = systeme.list(dossierMedias).map { it.name }.toSet()
        assertEquals(setOf("partage.jpg", "envoyee.jpg", "suivi-envoye.jpg", "orphelin.jpg"), restants)
        // Les vérifications des observations retirées sont oubliées.
        s.profils.charger()
        assertEquals(setOf("oe"), s.profils.resultats.value.keys)
    }

    @Test
    fun une_ecriture_ratee_est_signalee_et_garde_ses_saisies_et_leurs_medias() = runTest {
        val photo = media("photo.jpg")
        s.sortieStore.ajouter(Sortie(id = "a-envoyer", observations = listOf(obs("oa", medias = listOf(photo)))))
        s.outbox.ajouter(saisieSuivi("en-attente"))
        // Le fichier des sorties remplacé par un dossier non vide : sa prochaine écriture échoue.
        val fichierSorties = t.dossier / "fichiers" / "sorties_store.json"
        systeme.delete(fichierSorties)
        systeme.createDirectories(fichierSorties)
        systeme.write(fichierSorties / "bloque") { writeUtf8("x") }

        val bilan = s.supprimerToutCeQuiAttend()

        assertFalse(bilan.persiste)
        assertEquals(ComptesParType(saisies = 0, visites = 1, stations = 0), bilan.supprimees)
        assertEquals(EnvoisEnAttente(saisies = 1, visites = 0, stations = 0), bilan.restantes)
        assertEquals(listOf("a-envoyer"), s.sortieStore.charger().map { it.id })
        assertTrue(systeme.exists(dossierMedias / "photo.jpg"), "le média d'une saisie gardée reste")
    }

    /** La session de saisie OccTax garde l'id de sa dernière sortie : le brouillon qu'elle écrit en
     *  quittant le flux, encore en file au moment de la suppression, ne doit pas la recréer. */
    @Test
    fun une_sortie_supprimee_ne_revient_pas_par_le_brouillon_de_la_session() = runTest {
        val session = SessionSaisieOcctax(s.sortieStore, s.locationTracker, backgroundScope)
        session.ajouterObservation(obs("o1"))
        session.attendreEcritures()
        val id = assertNotNull(session.sortieEnEditionId)
        assertEquals(listOf(id), s.sortieStore.charger().map { it.id })

        assertTrue(s.supprimerToutCeQuiAttend().persiste)
        session.sauvegarderBrouillon()
        session.attendreEcritures()

        assertTrue(s.sortieStore.charger().isEmpty(), "la sortie supprimée ne doit pas revenir")
        assertEquals(EnvoisEnAttente(0, 0, 0), s.envoisEnAttente())
        // Une nouvelle saisie, elle, s'enregistre comme d'habitude.
        session.reinitialiser()
        session.ajouterObservation(obs("o2"))
        session.attendreEcritures()
        assertEquals(listOf("o2"), s.sortieStore.charger().single().observations.map { it.id })
    }

    // ── Envoi en cours ─────────────────────────────────────────────────────────────

    /** Le POST du relevé attend [reponse] ; [recu] dit qu'il est arrivé. */
    private fun releveEnSuspens(recu: CompletableDeferred<Unit>, reponse: CompletableDeferred<Unit>) {
        serveur.routerRequetes { requete ->
            if (requete.url.encodedPath.endsWith("/only/releve")) {
                recu.complete(Unit)
                reponse.await()
            }
            repondre(requete)
        }
    }

    @Test
    fun pendant_l_envoi_d_un_ecran_rien_n_est_supprime_ni_relance() = runTest {
        s.sortieStore.ajouter(Sortie(id = "a", observations = listOf(obs("o1"))))
        val recu = CompletableDeferred<Unit>()
        val reponse = CompletableDeferred<Unit>()
        releveEnSuspens(recu, reponse)
        assertFalse(s.envoiEnCours)

        // La flèche d'une ligne de « Mes saisies » : l'envoi va au bout même si l'écran se ferme.
        val envoi = async { s.envoiSortie.envoyerSortieVersGeoNature(s.sortieStore.charger().single(), config) }
        // L'envoi en vol ne s'annule pas : il est libéré quoi qu'il arrive, sans quoi un échec
        // laisserait le test en attente.
        try {
            recu.await()
            assertTrue(s.envoiEnCours)

            val suppression = s.supprimerToutCeQuiAttend()
            assertFalse(suppression.persiste)
            assertEquals(ComptesParType(), suppression.supprimees)
            assertEquals(EnvoisEnAttente(saisies = 1, visites = 0, stations = 0), suppression.restantes)
            assertEquals(listOf("a"), s.sortieStore.charger().map { it.id })
            val relance = s.envoyerToutCeQuiAttend()
            assertEquals(listOf(EnvoiGroupe.MESSAGE_DEJA_EN_COURS), relance.messages)
            assertEquals(ComptesParType(), relance.envoyees)
        } finally {
            reponse.complete(Unit)
        }
        assertTrue(envoi.await().succes)
        assertFalse(s.envoiEnCours)
        assertTrue(s.envoyerToutCeQuiAttend().toutEstParti)
    }

    @Test
    fun pendant_l_envoi_de_tout_ce_qui_attend_rien_n_est_supprime() = runTest {
        s.sortieStore.ajouter(Sortie(id = "a", observations = listOf(obs("o1"))))
        val recu = CompletableDeferred<Unit>()
        val reponse = CompletableDeferred<Unit>()
        releveEnSuspens(recu, reponse)

        val envoi = async { s.envoyerToutCeQuiAttend() }
        try {
            recu.await()
            assertTrue(s.envoiEnCours)
            assertFalse(s.supprimerToutCeQuiAttend().persiste)
            assertEquals(listOf(EnvoiGroupe.MESSAGE_DEJA_EN_COURS), s.envoyerToutCeQuiAttend().messages)
        } finally {
            reponse.complete(Unit)
        }
        val bilan = envoi.await()
        assertEquals(ComptesParType(saisies = 1), bilan.envoyees)
        assertTrue(bilan.toutEstParti)
        assertFalse(s.envoiEnCours)
        assertEquals(listOf("Envoi de tout ce qui attend", "Envoi OccTax"), t.protections, "gardé de la mise en veille")
    }

    private companion object {
        const val LOGIN = """{"access_token":"t","user":{"id_role":1}}"""
        val TYPES_NOMENCLATURE = listOf(
            "METH_OBS", "STATUT_OBS", "SEXE", "STADE_VIE", "STATUT_BIO", "ETA_BIO",
            "PREUVE_EXIST", "OBJ_DENBR", "TYP_DENBR", "OCC_COMPORTEMENT", "METH_DETERMIN", "TYPE_MEDIA",
        )
    }
}
