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

// Propre au portage : GeoMys-Android @ cdd5196 ne teste pas EnvoiGroupeUi.

package fr.ariegenature.geomys.envoi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

/** L'envoi en lot des trois écrans « Tout envoyer » : ses comptes, et le récapitulatif inchangé. */
class EnvoiGroupeTest {

    @Test
    fun envoyer_et_compter_rend_succes_echecs_et_messages_dans_l_ordre() = runTest {
        val etapes = mutableListOf<String>()
        var rafraichissements = 0

        val bilan = EnvoiGroupe.envoyerEtCompter(
            listOf(1, 2, 3),
            progression = { etapes += it },
            envoyerUne = { n -> (n != 2) to "échec de $n" },
            apresChaque = { rafraichissements++ },
        )

        assertEquals(EnvoiGroupe.Bilan(succes = 2, echecs = 1, messages = listOf("échec de 2")), bilan)
        assertEquals(listOf("Envoi 1/3 vers GeoNature…", "Envoi 2/3 vers GeoNature…", "Envoi 3/3 vers GeoNature…"), etapes)
        assertEquals(3, rafraichissements)
    }

    @Test
    fun le_recapitulatif_des_ecrans_ne_change_pas() = runTest {
        assertEquals(
            RecapEnvoi("Erreur d'envoi", "1 saisie(s) envoyée(s), 1 échec(s)\n\nPas de réseau"),
            EnvoiGroupe.envoyer(listOf(true, false), {}, { ok -> ok to "Pas de réseau" }, {}),
        )
        assertEquals(RecapEnvoi("Envoi", "2 saisie(s) envoyée(s)"), EnvoiGroupe.envoyer(listOf(1, 2), {}, { true to "" }, {}))
    }
}
