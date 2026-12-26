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

// Propre au portage : le filtre des ArrayAdapter de SpeciesAutocomplete (GeoMys-Android @ cdd5196)
// n'était pas testé.

package fr.ariegenature.geomys.saisie

import fr.ariegenature.geomys.store.SuggestionTaxon
import fr.ariegenature.geomys.store.TaxRefCache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** Le filtre d'autocomplétion des espèces. */
class SuggestionsTest {

    private val noms = listOf("Grand Paon de nuit", "Paon du jour", "Pavo cristatus", "Paon", "Mésange bleue")
    private val normalises = noms.map { TaxRefCache.normaliser(it) to it }

    @Test
    fun requete_vide_rend_toute_la_liste() {
        assertSame(noms, filtrerSuggestions(normalises, noms, null))
        assertSame(noms, filtrerSuggestions(normalises, noms, ""))
    }

    @Test
    fun commencent_puis_contiennent_chacun_dans_l_ordre_de_la_liste() {
        assertEquals(listOf("Paon du jour", "Paon", "Grand Paon de nuit"), filtrerSuggestions(normalises, noms, "paon"))
        assertEquals(listOf("Paon du jour", "Pavo cristatus", "Paon", "Grand Paon de nuit"), filtrerSuggestions(normalises, noms, "PA"))
    }

    @Test
    fun sans_tenir_compte_des_accents_ni_de_la_casse() {
        assertEquals(listOf("Mésange bleue"), filtrerSuggestions(normalises, noms, "MESANGE"))
        assertEquals(listOf("Mésange bleue"), filtrerSuggestions(normalises, noms, "  mésange b"))
        assertEquals(emptyList(), filtrerSuggestions(normalises, noms, "merle"))
    }

    /** Une requête faite d'espaces se normalise en chaîne vide, qui commence chaque clé. */
    @Test
    fun requete_blanche_rend_tout_dans_l_ordre_des_cles() {
        assertEquals(noms, filtrerSuggestions(normalises, noms, "   "))
    }

    private fun filtrer(requete: String, vararg noms: String) =
        filtrerSuggestions(noms.map { TaxRefCache.normaliser(it) to it }, noms.toList(), requete)

    /** Ticket n° 4 : « pou ve » propose le Pouillot véloce. */
    @Test
    fun chaque_mot_tape_commence_un_mot_du_nom() {
        val oiseaux = arrayOf("Pouillot fitis", "Pouillot véloce", "Pic vert", "Mésange bleue")
        assertEquals(listOf("Pouillot véloce"), filtrer("pou ve", *oiseaux))
        assertEquals(listOf("Pouillot véloce"), filtrer("POU  VÉ ", *oiseaux))
        assertEquals(listOf("Mésange bleue"), filtrer("mes b", *oiseaux))
        assertEquals(emptyList(), filtrer("pou ver", *oiseaux))
        assertEquals(emptyList(), filtrer("ve pou", *oiseaux), "les mots gardent leur ordre")
        assertEquals(listOf("Phylloscopus collybita"), filtrer("phy col", "Phylloscopus trochilus", "Phylloscopus collybita"))
    }

    @Test
    fun les_mots_tapes_ne_se_suivent_pas_forcement() {
        assertEquals(listOf("Grand Paon de nuit"), filtrer("gra nui", "Grand Paon de nuit", "Paon du jour"))
        assertEquals(listOf("Fauvette à tête noire"), filtrer("fau noi", "Fauvette à tête noire", "Fauvette grisette"))
    }

    @Test
    fun trait_d_union_et_apostrophe_separent_des_mots() {
        assertEquals(listOf("Héron garde-bœufs"), filtrer("her gar", "Héron garde-bœufs", "Héron cendré"))
        assertEquals(listOf("Bupreste à nœud d'épaule"), filtrer("bup epa", "Bupreste à nœud d'épaule"))
        assertEquals(listOf("Pic-vert", "Pic vert"), filtrer("pic-v", "Pic vert", "Pic-vert"))
    }

    /** Le nom qui commence par le texte, puis par ses mots, puis ses mots plus loin, puis le texte au
     *  milieu d'un mot. */
    @Test
    fun les_plus_proches_du_texte_d_abord() {
        assertEquals(
            listOf("Paon nuisible", "Paonne de nuit", "Grand Paon de nuit"),
            filtrer("paon nui", "Grand Paon de nuit", "Paonne de nuit", "Paon nuisible"),
        )
        assertEquals(listOf("Merle noir", "Grand merle", "Hamerle"), filtrer("merle", "Hamerle", "Grand merle", "Merle noir"))
    }

    /** L'interrupteur « Nom scientifique » : le nom montré en premier, et une ligne par espèce. */
    @Test
    fun la_langue_choisie_vient_en_premier_quel_que_soit_le_nom_cherche() {
        val trouvees = listOf(
            SuggestionTaxon("Pouillot véloce", 4280, "Phylloscopus collybita"),
            SuggestionTaxon("Phylloscopus collybita", 4280, "Pouillot véloce", latin = true),
            SuggestionTaxon("Carabus sylvestris", 1, latin = true),
        )
        assertEquals(listOf(trouvees[0], trouvees[2]), trouvees.nommees(scientifique = false), "sans nom français, le nom scientifique")
        assertEquals(listOf(trouvees[1], trouvees[2]), trouvees.nommees(scientifique = true))
        // Deux noms français d'une même espèce : deux lignes en français, une seule en latin.
        val deuxNoms = listOf(SuggestionTaxon("Souci", 2, "Colias crocea"), SuggestionTaxon("Soucieux", 2, "Colias crocea"))
        assertEquals(deuxNoms, deuxNoms.nommees(scientifique = false))
        assertEquals(listOf(SuggestionTaxon("Colias crocea", 2, "Souci", latin = true)), deuxNoms.nommees(scientifique = true))
    }
}
