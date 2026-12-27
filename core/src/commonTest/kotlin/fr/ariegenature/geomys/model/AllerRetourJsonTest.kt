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

// Porté de GeoMys-Android @ cdd5196 (app/src/test/java/fr/ariegenature/geomys/GsonRoundTripTest.kt) :
// l'aller-retour Gson devient un aller-retour kotlinx.serialization avec le format des fichiers
// (JSON_STOCKAGE) ; JUnit remplacé par kotlin.test.

package fr.ariegenature.geomys.model

import fr.ariegenature.geomys.store.io.JSON_STOCKAGE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.serializer

/** Round-trip des modèles PERSISTÉS (SortieStore, OccHabStore, OutboxMonitoring) : sérialise un
 *  objet intégralement peuplé puis le relit et vérifie l'égalité structurelle. Tout nouveau champ
 *  d'un modèle persisté doit passer par ce test. */
class AllerRetourJsonTest {


    @Test
    fun sortie_integralement_peuplee_survit_au_round_trip() {
        val obs = Observation(
            id = "obs-1",
            espece = "Turdus merula",
            taxon = Taxon.OISEAU,
            cdNom = 4001,
            latitude = 42.912345,
            longitude = 1.412345,
            geometryType = "LineString",
            geometryCoordsJson = "[[1.4,42.9],[1.5,43.0]]",
            date = 1_750_000_000_000L,
            notes = "chant entendu",
            nombre = 2,
            sexe = "2",
            stadeVie = "3",
            objDenbr = "IND",
            typDenbr = "Co",
            techniqueObs = "0",
            statutBio = "1",
            etaBio = "2",
            preuveExist = "0",
            comportement = "30",
            methDetermin = "1",
            naturalite = "1",
            determinateur = "DUPONT jean",
            releveId = "rel-uuid-1",
            nombreMax = 5,
            denombrementsAdditionnels = listOf(Denombrement(
                id = "den-1", nombreMin = 1, nombreMax = 3, sexe = "3", stadeVie = "2",
                objDenbr = "IND", typDenbr = "Co",
                mediaUris = listOf("file:///data/medias/p1.jpg"),
                additionalFields = mapOf("champ_cnt" to "42"),
            )),
            statutObs = "Pr",
            mediaUrisCounting0 = listOf("file:///data/medias/p0.jpg"),
            additionalFieldsReleve = mapOf("champ_rel" to "abc"),
            champsOccExtra = mapOf("blurring" to "5"),
            additionalFieldsOccurrence = mapOf("champ_occ" to "[\"1\",\"3\"]"),
            additionalFieldsCounting0 = mapOf("champ_c0" to "true"),
            idDatasetReleve = 12,
            observateursReleveIds = listOf(7, 8),
            observateursReleveNoms = listOf("DUPONT jean", "MARTIN paul"),
            observateurReleveId = 7,
            observateurReleveNom = "DUPONT jean",
            commentReleve = "relevé de test",
            cdHabReleve = 629,
            habitatReleveLabel = "Prairie de fauche",
            typGrpReleve = "OBS",
            dateDebutReleve = 1_749_990_000_000L,
            dateFinReleve = 1_750_000_000_000L,
            heureDebutReleve = "14:05",
            heureFinReleve = "14:05",
            heuresAutoReleve = true,
            champsReleveExtra = mapOf("altitude_min" to "400", "place_name" to "Col de Port"),
            envoyeeServeur = true,
            releveSansEspece = false,
            uuidOccurrence = "cccccccc-1111-2222-3333-444444444444",
            idReleveIncertain = 77,
            releveTente = true,
        )
        val sortie = Sortie(
            id = "sortie-1",
            date = 1_750_000_000_000L,
            pointsParcours = listOf(PointTrace(42.9, 1.4), PointTrace(42.91, 1.41)),
            observations = listOf(obs),
            distanceTotale = 1234.5,
            envoyeGeoNature = false,
            estImportee = false,
            derniereErreurEnvoi = "Envoi partiel : 1/2",
        )

        val relue = allerRetour(sortie)

        assertEquals(sortie, relue)
    }

    /** Modèles OccHab (OccHabStore) : couvre notamment les champs d'ÉDITION des stations serveur
     *  (idStationServeur/uuidStation, idHabitatServeur/uuidHabitat) — les perdre à la relecture
     *  ferait repartir un envoi en CRÉATION (doublon serveur) au lieu d'une mise à jour. */
    @Test
    fun saisie_occhab_integralement_peuplee_survit_au_round_trip() {
        val habitat = OccHabHabitat(
            id = "hab-1",
            idHabitatServeur = 91,
            uuidHabitat = "aaaaaaaa-1111-2222-3333-444444444444",
            cdHab = 629,
            habitatLabel = "Prairies de fauche de basse altitude",
            nomCite = "Prairie de fauche",
            determiner = "DUPONT jean",
            recouvrement = 80.5,
            precisionTechnique = "relevé de terrain",
            anaEvalJson = "{\"recouvrement\": 80.5, \"typicite\": \"bonne\"}",
            idNomTypeDetermination = 11,
            idNomTechniqueCollecte = 12,
            idNomAbondance = 13,
            idNomSensibilite = 14,
            idNomInteretCommunautaire = 15,
        )
        val station = OccHabStation(
            id = "st-1",
            uuidStation = "bbbbbbbb-1111-2222-3333-444444444444",
            idStationServeur = 42,
            date = 1_750_000_000_000L,
            geometryType = "Polygon",
            latitude = 42.93,
            longitude = 1.40,
            geometryCoordsJson = "[[1.4,42.9],[1.5,42.9],[1.5,43.0]]",
            idDataset = 12,
            observateursIds = listOf(7, 8),
            observateursNoms = listOf("DUPONT jean", "MARTIN paul"),
            observateursTxt = "DUPONT jean",
            stationName = "Tourbière du col",
            comment = "station de test",
            anaEvalJson = "{\"enjeu\": \"fort\", \"zone_humide\": \"oui\"}",
            dateMin = 1_749_990_000_000L,
            dateMax = 1_750_000_000_000L,
            altitudeMin = 400,
            altitudeMax = 420,
            profondeurMin = 0,
            profondeurMax = 2,
            surface = 1234L,
            precision = 10,
            idNomExposition = 21,
            idNomCalculSurface = 22,
            idNomObjetGeographique = 23,
            idNomTypeSol = 24,
            idNomTypeMosaique = 25,
            habitats = listOf(habitat),
            envoyeGeoNature = false,
            origineServeur = true,
            derniereErreurEnvoi = "Réseau interrompu",
            envoiIncertain = true,
            empreinteOrigine = "Polygon|1.4,42.9;1.5,42.9;1.5,43.0;|12|[7, 8]|…",
        )
        val saisie = OccHabSaisie(
            id = "saisie-1",
            date = 1_750_000_000_000L,
            stations = listOf(station),
            envoyeGeoNature = false,
            derniereErreurEnvoi = "Envoi partiel : 0/1",
        )

        val relue = allerRetour(saisie)

        assertEquals(saisie, relue)
    }

    @Test
    fun saisie_en_attente_integralement_peuplee_survit_au_round_trip() {
        val saisie = SaisieEnAttente(
            uuid = "uuid-1",
            moduleCode = "STOM",
            objectType = "visit",
            parentObjectType = "site",
            parentIdServeur = 33,
            parentUuidLocal = "uuid-parent",
            parentIdField = "id_base_site",
            nomsChampsSchema = listOf("visit_date_min", "comments", "medias"),
            champsTexteLibre = listOf("comments"),
            valeursJson = """{"visit_date_min":"2026-07-04","comments":"42"}""",
            dateLocale = 1_750_000_000_000L,
            etat = SaisieEnAttente.Etat.ERROR,
            messageErreur = "Objet créé (#5) mais média(s) non envoyé(s)",
            idServeur = 5,
            objetCree = true,
            dejaTentee = true,
            uuidPayload = "uuid-payload",
            uuidFieldName = "uuid_base_visit",
            mediaPathLocal = null,
            mediaPathsLocal = listOf("file:///data/medias/v1.jpg"),
            mediaSchemaDotTable = "gn_monitoring.t_base_visits",
        )

        val relue = allerRetour(saisie)

        assertEquals(saisie, relue)
    }
}

private inline fun <reified T> allerRetour(valeur: T): T {
    val serialiseur = ListSerializer(serializer<T>())
    return JSON_STOCKAGE.decodeFromString(serialiseur, JSON_STOCKAGE.encodeToString(serialiseur, listOf(valeur))).single()
}
