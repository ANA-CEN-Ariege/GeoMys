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

// Les attendus suivent DicteeVocale.vocabulaire et premiersMots de GeoMys-IOS (UI/Saisie/DicteeVocale.swift).

package fr.ariegenature.geomys.saisie

import fr.ariegenature.geomys.occtax.groupeDeDepart
import fr.ariegenature.geomys.occtax.libelleChampEspece
import fr.ariegenature.geomys.model.Taxon
import fr.ariegenature.geomys.store.SuggestionTaxon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** [vocabulaireDictee], et les petites règles de la palette des groupes. */
class VocabulaireDicteeTest {

    @Test
    fun une_liste_courte_est_soufflee_entiere_sans_article_ni_doublon() {
        val propositions = listOf(
            SuggestionTaxon("Triton palmé (Le)", 1),
            SuggestionTaxon("Triton palmé", 1),
            SuggestionTaxon("Pic vert", 2),
        )
        assertEquals(listOf("Triton palmé", "Pic vert"), vocabulaireDictee(propositions))
    }

    @Test
    fun une_liste_longue_est_resumee_a_ses_premiers_mots() {
        val noms = listOf("Pic vert", "Pic noir", "Mésange bleue", "Mésange charbonnière", "Pic épeiche", "Ai tridactyle", "Bouvreuil pivoine")
        val propositions = noms.mapIndexed { i, nom -> SuggestionTaxon(nom, i) }
        // Les plus répandus d'abord, puis l'ordre alphabétique ; « Ai », trop court, est écarté.
        assertEquals(listOf("Pic", "Mésange", "Bouvreuil"), vocabulaireDictee(propositions, maximum = 3))
    }

    @Test
    fun le_modele_de_langue_prend_tous_les_noms_ou_aucun() {
        val propositions = listOf(
            SuggestionTaxon("Serin cini (Le)", 1),
            SuggestionTaxon("Serin cini", 1),
            SuggestionTaxon("Pic vert", 2),
        )
        assertEquals(listOf("Serin cini", "Pic vert"), nomsModeleDictee(propositions))
        // Trop de noms : pas de modèle, plutôt qu'un modèle amputé d'espèces.
        assertEquals(emptyList(), nomsModeleDictee(propositions, maximum = 1))
    }

    @Test
    fun la_palette_part_du_groupe_voulu_s_il_a_un_bouton() {
        assertEquals(Taxon.PLANTE, groupeDeDepart(Taxon.PLANTE, listOf(Taxon.OISEAU, Taxon.PLANTE)))
        assertEquals(Taxon.OISEAU, groupeDeDepart(Taxon.FONGE, listOf(Taxon.OISEAU, Taxon.PLANTE)))
        assertEquals(Taxon.FONGE, groupeDeDepart(Taxon.FONGE, emptyList()))
        assertEquals("Espèce observée (Autres invertébrés)", libelleChampEspece(Taxon.INVERTEBRES))
        assertEquals("Espèce observée (Toutes espèces)", libelleChampEspece(null))
    }

    @Test
    fun la_palette_part_de_toutes_les_especes_quels_que_soient_ses_groupes() {
        assertNull(groupeDeDepart(null, listOf(Taxon.OISEAU, Taxon.PLANTE)))
        assertNull(groupeDeDepart(null, emptyList()))
    }

    /** La dictée écoute du français : les noms scientifiques de la liste ne lui sont pas soufflés. */
    @Test
    fun les_noms_scientifiques_ne_sont_souffles_que_faute_de_nom_francais() {
        val latin = SuggestionTaxon("Picus viridis", 2, "Pic vert", latin = true)
        val melees = listOf(SuggestionTaxon("Pic vert", 2, "Picus viridis"), latin)
        assertEquals(listOf("Pic vert"), vocabulaireDictee(melees))
        assertEquals(listOf("Pic vert"), nomsModeleDictee(melees))
        assertEquals(listOf("Picus viridis"), vocabulaireDictee(listOf(latin)))
    }
}
