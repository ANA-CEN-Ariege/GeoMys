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

package fr.ariegenature.geomys

import com.russhwolf.settings.MapSettings
import fr.ariegenature.geomys.model.Taxon
import fr.ariegenature.geomys.store.NomenclatureCache
import fr.ariegenature.geomys.store.PreferencesGeoMys
import fr.ariegenature.geomys.store.TaxRefCache
import fr.ariegenature.geomys.store.TaxRefEntry
import fr.ariegenature.geomys.util.uuidAleatoire
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.FileSystem
import okio.SYSTEM

/** « Toutes espèces » (ticket n° 4) : saisir une espèce sans choisir son groupe d'abord. */
class ToutesEspecesTest {
    private val systeme = FileSystem.SYSTEM
    private val dossier = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "geomys-test-${uuidAleatoire()}"
    private val taxRef = TaxRefCache(dossier, MapSettings())
    private val taxRefLocal = TaxRefLocal(taxRef, NomenclatureCache(MapSettings(), taxRef))

    private val merle = 4117
    private val machaon = 54468
    private val lichen = 59380
    private val bacterie = 900003 // dans aucun groupe de la palette

    @BeforeTest
    fun preparer() {
        taxRef.remplacerTout(
            mapOf(
                TaxRefCache.normaliser("Turdus merula") to TaxRefEntry(merle, "Turdus merula"),
                TaxRefCache.normaliser("Papilio machaon") to TaxRefEntry(machaon, "Papilio machaon"),
                TaxRefCache.normaliser("Xanthoria parietina") to TaxRefEntry(lichen, "Xanthoria parietina"),
                TaxRefCache.normaliser("Phormidium breve") to TaxRefEntry(bacterie, "Phormidium breve"),
            ),
        )
        taxRef.ajouterVerns(mapOf(merle to listOf("Merle noir"), machaon to listOf("Machaon")))
        taxRef.setIndexParTaxon(
            mapOf(
                Taxon.OISEAU to listOf(merle),
                Taxon.INSECTE to listOf(machaon),
                Taxon.PLANTE to listOf(lichen),
                Taxon.FONGE to listOf(lichen),
            ),
        )
    }

    @AfterTest
    fun nettoyer() {
        systeme.deleteRecursively(dossier)
    }

    @Test
    fun les_especes_de_tous_les_groupes_sont_proposees_une_fois_chacune() {
        assertEquals(
            listOf("Machaon", "Merle noir", "Papilio machaon", "Turdus merula", "Xanthoria parietina"),
            taxRefLocal.getSuggestionsTaxon(null).map { it.nom },
        )
    }

    /** Une espèce proposée a toujours un groupe : son icône, ses nomenclatures et la nidification des
     *  oiseaux en dépendent. */
    @Test
    fun chaque_espece_proposee_a_son_groupe() {
        assertTrue(taxRefLocal.getSuggestionsTaxon(null).all { taxRef.groupeDe(it.cdNom) != null })
        assertEquals(Taxon.OISEAU, taxRef.groupeDe(merle))
        assertEquals(Taxon.INSECTE, taxRef.groupeDe(machaon))
        assertEquals(Taxon.FONGE, taxRef.groupeDe(lichen), "un lichen, plante et champignon dans la palette, est un champignon")
        assertNull(taxRef.groupeDe(bacterie))
    }

    /** « Arion » : un papillon en français, un genre de limaces en latin (TaxRef). */
    @Test
    fun un_nom_porte_en_francais_et_en_latin_suit_l_interrupteur() {
        val papillon = 631133
        val limaces = 189455
        taxRef.remplacerTout(
            mapOf(
                TaxRefCache.normaliser("Phengaris arion") to TaxRefEntry(papillon, "Phengaris arion"),
                TaxRefCache.normaliser("Arion") to TaxRefEntry(limaces, "Arion"),
            ),
        )
        taxRef.ajouterVerns(mapOf(papillon to listOf("Arion")))
        taxRef.setIndexParTaxon(mapOf(Taxon.INSECTE to listOf(papillon), Taxon.MOLLUSQUE to listOf(limaces)))
        fun resolu(nom: String, scientifique: Boolean) = taxRefLocal.resoudreDansPropositions(nom, null, null, scientifique)?.cdNom
        assertEquals(papillon, resolu("arion", scientifique = false))
        assertEquals(limaces, resolu("arion", scientifique = true))
        assertEquals(papillon, resolu("phengaris arion", scientifique = true))
    }

    @Test
    fun le_choix_est_garde_pour_la_saisie_suivante() {
        val preferences = PreferencesGeoMys(MapSettings())
        assertFalse(preferences.toutesEspeces(), "à la première saisie, le groupe de départ reste celui des oiseaux")

        preferences.memoiserTaxon(null)
        assertTrue(preferences.toutesEspeces())
        assertNull(preferences.dernierTaxon())

        preferences.memoiserTaxon(Taxon.PLANTE)
        assertFalse(preferences.toutesEspeces())
        assertEquals(Taxon.PLANTE, preferences.dernierTaxon())
    }

    @Test
    fun l_interrupteur_est_garde_sous_la_cle_de_la_version_publiee() {
        val reglages = MapSettings("saisie_nom_sci" to true)
        assertTrue(PreferencesGeoMys(reglages).nomScientifique(), "réglé dans la 2.2.6")
        assertFalse(PreferencesGeoMys(MapSettings()).nomScientifique())
    }
}
