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
import fr.ariegenature.geomys.occtax.groupesNonVides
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

    /** Relecture du 27 décembre 2026 : sans l'index des groupes (absent ou illisible), il est refait des groupes. */
    @Test
    fun sans_index_des_groupes_les_especes_restent_proposees() {
        taxRef.ajouterGroupes(mapOf(merle to "Oiseaux", machaon to "Insectes", lichen to "Lichens"))
        taxRef.ajouterGroupes1etRegnes(emptyMap(), mapOf(merle to "Animalia", machaon to "Animalia", lichen to "Fungi", bacterie to "Bacteria"))
        val index = dossier / "index_taxon_v1.json"
        val casses: List<() -> Unit> = listOf({ systeme.delete(index) }, { systeme.write(index) { writeUtf8("{") } }, { systeme.write(index) { writeUtf8("{}") } })
        for (casser in casses) {
            casser()
            val relu = TaxRefCache(dossier, MapSettings())
            val local = TaxRefLocal(relu, NomenclatureCache(MapSettings(), relu))
            assertEquals(
                listOf("Machaon", "Merle noir", "Papilio machaon", "Turdus merula", "Xanthoria parietina"),
                local.getSuggestionsTaxon(null).map { it.nom },
            )
            assertEquals(setOf(Taxon.OISEAU, Taxon.INSECTE, Taxon.PLANTE, Taxon.FONGE), relu.groupesNonVides(null).toSet(), "la palette")
            assertEquals(listOf(Taxon.OISEAU, Taxon.INSECTE, Taxon.FONGE, null), listOf(merle, machaon, lichen, bacterie).map(relu::groupeDe))
        }
    }

    /** Un nom français de TaxRef qui contient une virgule : « po ve » en proposait la fin seule. */
    @Test
    fun un_nom_francais_garde_sa_virgule() {
        val entier = "Mouche-à-scie noire, à points de devant jaunes & milieu du ventre fauve"
        assertEquals(listOf(entier), TaxRefCache.separerNomsFrancais(entier))
        assertEquals(listOf("Rapaces nocturnes (Chouettes, Hiboux)"), TaxRefCache.separerNomsFrancais("Rapaces nocturnes (Chouettes, Hiboux)"))
        assertEquals(listOf("Staphylin jaune à tête, étuis & anus noirs"), TaxRefCache.separerNomsFrancais("Staphylin jaune à tête, étuis & anus noirs"))
        for (noms in listOf(listOf("Morelle", "brède morelle"), listOf("Chêne vert", "yeuse"), listOf("Hélicelle trompette", "le grand-ruban"), listOf("Souci (Le)", "Safrané")))
            assertEquals(noms, TaxRefCache.separerNomsFrancais(noms.joinToString(", ")))

        // Le cache d'un téléphone chargé avant la correction.
        val fin = "à points de devant jaunes & milieu du ventre fauve"
        taxRef.remplacerTout(
            mapOf(
                TaxRefCache.normaliser("Mouche-à-scie noire") to TaxRefEntry(52527, "Macrophya rufipes", "Mouche-à-scie noire"),
                TaxRefCache.normaliser(fin) to TaxRefEntry(52527, "Macrophya rufipes", fin),
                "rapaces nocturnes (chouettes" to TaxRefEntry(186170, "Strigiformes", "Rapaces nocturnes (Chouettes"),
                "hiboux)" to TaxRefEntry(186170, "Strigiformes", "Hiboux)"),
            ),
        )
        taxRef.ajouterVerns(
            mapOf(
                52527 to listOf("Mouche-à-scie noire", fin), 60000 to listOf("Mouche-à-scie noire"),
                186170 to listOf("Rapaces nocturnes (Chouettes", "Hiboux)"),
            ),
        )
        taxRef.ajouterSciNoms(mapOf(52527 to "Macrophya rufipes", 60000 to "Autre espèce", 186170 to "Strigiformes"))
        val relu = TaxRefCache(dossier, MapSettings())
        assertEquals(listOf(entier), relu.vernsParCdNom()[52527])
        assertEquals(entier, relu.entreesParCdNom()[52527]?.nomFrOriginal)
        assertEquals("Rapaces nocturnes (Chouettes, Hiboux)", relu.entreesParCdNom()[186170]?.nomFrOriginal)
        assertEquals(52527, relu.get(entier)?.cdNom, "le nom entier, tapé, est reconnu")
        assertNull(relu.get(fin), "la fin seule n'est plus un nom")
        assertEquals(60000, relu.get("Mouche-à-scie noire")?.cdNom, "le vrai porteur du nom retrouve sa clé")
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
