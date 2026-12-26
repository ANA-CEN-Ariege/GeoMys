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

package fr.ariegenature.geomys.occtax

import fr.ariegenature.geomys.ServicesDeTest
import fr.ariegenature.geomys.model.Taxon
import fr.ariegenature.geomys.outils.ajouterTaxRefEssai
import fr.ariegenature.geomys.store.ModeSaisie
import fr.ariegenature.geomys.store.NomValeur
import fr.ariegenature.geomys.store.TaxrefRestriction
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** [VerrousChamps] : les champs verrouillés d'une espèce à la suivante (ticket n° 7). */
class VerrousChampsTest {

    private val t = ServicesDeTest()
    private val config get() = t.services.config
    private val verrous get() = t.services.verrous

    @AfterTest
    fun nettoyer() = t.nettoyer()

    private fun TestScope.session() = SessionSaisieOcctax(t.services.sortieStore, t.services.locationTracker, backgroundScope)

    private val machaon = EspeceReleve(Taxon.INSECTE, "Machaon", 54303)
    private val ortie = EspeceReleve(Taxon.PLANTE, "Ortie dioïque", 128268)
    private val point = OuvertureReleve(geometrie = GeometrieFinale("Point", null, 42.9, 1.6))

    private suspend fun preparer() {
        t.services.ajouterTaxRefEssai()
        config.urlServeur = "https://exemple.org"
        config.login = "a"
        fun v(id: Int, regne: String = "all") = NomValeur(id, "v$id", listOf(TaxrefRestriction(regne, "all")))
        t.services.nomenclatures.setAll(
            mapOf(
                "METH_OBS" to listOf(v(1), v(2)), "ETA_BIO" to listOf(v(3), v(4, "Plantae")), "STADE_VIE" to listOf(v(5), v(6)),
                "STATUT_SOURCE" to listOf(v(7)), "PREUVE_EXIST" to listOf(v(8)),
            ),
        )
    }

    @Test
    fun une_nouvelle_espece_du_groupe_prend_les_valeurs_verrouillees() = runTest {
        preparer()
        // Le statut de la source est masqué par défaut (schéma du serveur).
        config.formFieldsJson = """{"source_status":true}"""
        verrous.changer(machaon, mapOf("METH_OBS" to "2", "STADE_VIE" to "6", "STATUT_SOURCE" to "7", VerrousChamps.DETERMINATEUR to "DUPONT Alice"))

        val releve = ReleveEnCours(session(), config, point, null, verrous)
        releve.ajouter(Taxon.INSECTE, "Flambé", 54496)
        val flambe = releve.especes.value.single()
        assertEquals(listOf("2", "6", "DUPONT Alice"), listOf(flambe.techniqueObs, flambe.stadeVie, flambe.determinateur))
        assertEquals("7", flambe.champsOccExtra["source_status"])
        assertEquals(1, flambe.nombre)

        // Une plante : un autre groupe, ses valeurs par défaut.
        releve.ajouter(Taxon.PLANTE, "Ortie dioïque", 128268)
        assertEquals("", releve.especes.value[1].techniqueObs)

        // Un autre relevé de la même exécution de l'appli les prend aussi ; déverrouillé, plus rien.
        verrous.changer(machaon, mapOf("METH_OBS" to null))
        val suivant = ReleveEnCours(session(), config, point, null, verrous)
        suivant.ajouter(Taxon.INSECTE, "Machaon", 54303)
        assertEquals("" to "6", suivant.especes.value.single().let { it.techniqueObs to it.stadeVie })
    }

    @Test
    fun la_saisie_mono_taxon_aussi_au_changement_d_espece() = runTest {
        preparer()
        verrous.changer(machaon, mapOf("METH_OBS" to "2"))
        val mono = SaisieMono(session(), config, Taxon.INSECTE, null, verrous)
        mono.choisirEspece(Taxon.INSECTE, "Machaon", 54303)
        assertEquals("2", mono.modele.value.techniqueObs)
        mono.modifier { it.copy(techniqueObs = "1") }
        mono.choisirEspece(Taxon.INSECTE, "Machaon", 54303)
        assertEquals("1", mono.modele.value.techniqueObs, "la même espèce garde les valeurs de la série")
    }

    @Test
    fun une_valeur_non_proposee_ou_un_champ_masque_laissent_la_valeur_par_defaut() = runTest {
        preparer()
        // 4 : pour les plantes seulement ; 99 : inconnue du serveur ; la preuve ne se verrouille pas.
        verrous.changer(machaon, mapOf("ETA_BIO" to "4", "STADE_VIE" to "99", "METH_OBS" to "1", "PREUVE_EXIST" to "8", "SEXE" to ""))
        assertEquals(mapOf("METH_OBS" to "1"), verrous.valeurs(machaon))
        config.formFieldsJson = """{"obs_tech":false}"""
        assertTrue(verrous.valeurs(machaon).isEmpty())
    }

    @Test
    fun un_autre_compte_un_autre_serveur_ou_un_autre_mode_oublient_tout() = runTest {
        preparer()
        fun verrouiller() {
            verrous.changer(ortie, mapOf("METH_OBS" to "1"))
            assertEquals(mapOf("METH_OBS" to "1"), verrous.valeurs(ortie))
        }
        verrouiller()
        config.login = "b"
        assertTrue(verrous.valeurs(ortie).isEmpty())
        verrouiller()
        config.urlServeur = "https://autre.org"
        assertTrue(verrous.valeurs(ortie).isEmpty())
        verrouiller()
        t.services.preferences.modeSaisie = ModeSaisie.SIMPLIFIE
        assertTrue(verrous.valeurs(ortie).isEmpty())
    }
}
