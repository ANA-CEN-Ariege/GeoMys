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

// Porté de GeoMys-Android @ cdd5196 (app/src/test/java/fr/ariegenature/geomys/SortieStoreTest.kt) :
// Robolectric remplacé par ServicesDeTest (fichier atomique au lieu des SharedPreferences), JUnit par
// kotlin.test.

package fr.ariegenature.geomys.store

import fr.ariegenature.geomys.ServicesDeTest
import fr.ariegenature.geomys.model.Sortie
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Persistance des sorties OccTax. */
class SortieStoreTest {

    private val t = ServicesDeTest()
    private val store get() = t.services.sortieStore

    @AfterTest
    fun nettoyer() = t.nettoyer()

    @Test
    fun store_vide_au_depart() = runTest {
        assertTrue(store.charger().isEmpty())
    }

    @Test
    fun ajouter_puis_charger_roundtrip() = runTest {
        store.ajouter(Sortie(id = "s1", distanceTotale = 120.0))
        store.ajouter(Sortie(id = "s2"))
        val sorties = store.charger()
        assertEquals(2, sorties.size)
        // ajouter insère en tête → s2 d'abord.
        assertEquals("s2", sorties[0].id)
        assertEquals(120.0, sorties.first { it.id == "s1" }.distanceTotale, 1e-9)
    }

    @Test
    fun marquer_erreur_envoi_pose_le_message_et_le_succes_l_efface() = runTest {
        store.ajouter(Sortie(id = "s1"))
        store.marquerErreurEnvoi("s1", "Réseau interrompu pendant l'envoi")
        val enErreur = store.charger().first { it.id == "s1" }
        assertEquals("Réseau interrompu pendant l'envoi", enErreur.derniereErreurEnvoi)
        assertFalse(enErreur.envoyeGeoNature, "toujours À envoyer")
        // L'envoi finit par réussir → le marqueur d'échec disparaît.
        store.marquerEnvoyee("s1")
        val envoyee = store.charger().first { it.id == "s1" }
        assertTrue(envoyee.envoyeGeoNature)
        assertEquals(null, envoyee.derniereErreurEnvoi)
    }

    @Test
    fun marquer_envoyee_met_a_jour_le_flag() = runTest {
        store.ajouter(Sortie(id = "s1"))
        assertFalse(store.charger().first().envoyeGeoNature)
        store.marquerEnvoyee("s1")
        assertTrue(store.charger().first { it.id == "s1" }.envoyeGeoNature)
    }

    @Test
    fun remplacer_preserve_la_position() = runTest {
        store.ajouter(Sortie(id = "a"))
        store.ajouter(Sortie(id = "b")) // ordre : [b, a]
        store.remplacer("a", Sortie(id = "a", distanceTotale = 999.0))
        val sorties = store.charger()
        assertEquals(listOf("b", "a"), sorties.map { it.id })
        assertEquals(999.0, sorties.first { it.id == "a" }.distanceTotale, 1e-9)
    }

    @Test
    fun remplacer_id_inexistant_ajoute_en_tete() = runTest {
        store.ajouter(Sortie(id = "a"))
        store.remplacer("zzz", Sortie(id = "zzz"))
        assertEquals("zzz", store.charger()[0].id)
    }

    @Test
    fun supprimer_retire_la_sortie() = runTest {
        store.ajouter(Sortie(id = "a"))
        store.ajouter(Sortie(id = "b"))
        store.supprimer("a")
        val sorties = store.charger()
        assertEquals(1, sorties.size)
        assertEquals("b", sorties[0].id)
    }

    /** « Supprimer » avant un changement de serveur ou de compte : les envoyées et les importées
     *  restent. */
    @Test
    fun supprimer_en_attente_garde_les_envoyees_et_les_importees() = runTest {
        store.ajouter(Sortie(id = "envoyee", envoyeGeoNature = true))
        store.ajouter(Sortie(id = "importee", estImportee = true))
        store.ajouter(Sortie(id = "a"))
        store.ajouter(Sortie(id = "b", derniereErreurEnvoi = "Pas de réseau"))

        assertEquals(listOf("b", "a"), store.enAttente().map { it.id })
        assertEquals(listOf("b", "a"), store.supprimerEnAttente()?.map { it.id })
        assertEquals(listOf("importee", "envoyee"), store.charger().map { it.id })
        assertTrue(store.enAttente().isEmpty())
    }

    /** Le brouillon de la session de saisie, écrit après coup sous l'id d'une sortie supprimée, ne la
     *  recrée pas ; une autre sortie absente s'ajoute toujours. */
    @Test
    fun une_sortie_supprimee_ne_revient_pas_par_remplacer() = runTest {
        store.ajouter(Sortie(id = "a"))
        store.supprimerEnAttente()

        assertTrue(store.remplacer("a", Sortie(id = "a", distanceTotale = 12.0)))
        assertTrue(store.charger().isEmpty())
        store.remplacer("b", Sortie(id = "b"))
        assertEquals(listOf("b"), store.charger().map { it.id })
    }
}
