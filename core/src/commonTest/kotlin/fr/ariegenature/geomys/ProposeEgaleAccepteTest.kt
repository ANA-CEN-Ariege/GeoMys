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

// Porté de GeoMys-Android @ cdd5196 (app/src/test/java/fr/ariegenature/geomys/ProposeEgaleAccepteTest.kt) :
// Robolectric remplacé par un dossier temporaire et des réglages en mémoire, les objets du
// référentiel par des instances, JUnit par kotlin.test.

package fr.ariegenature.geomys

import com.russhwolf.settings.MapSettings
import fr.ariegenature.geomys.model.Taxon
import fr.ariegenature.geomys.network.TaxRefService
import fr.ariegenature.geomys.network.TaxRefStatut
import fr.ariegenature.geomys.store.CoffreEnMemoire
import fr.ariegenature.geomys.store.GeoNatureConfig
import fr.ariegenature.geomys.store.NomenclatureCache
import fr.ariegenature.geomys.store.TaxRefCache
import fr.ariegenature.geomys.store.TaxRefEntry
import fr.ariegenature.geomys.util.uuidAleatoire
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.SYSTEM

/**
 * PROPOSÉ ⇔ ACCEPTÉ (terrain 2026-09-17) : la résolution n'accepte que les noms de la liste déroulante.
 *
 * Depuis le ticket n° 4, cette liste porte les noms français ET les noms scientifiques : « Pieris »
 * (cd_nom 196270), un insecte sans nom français, est proposé et accepté sans rien basculer.
 */
class ProposeEgaleAccepteTest {

    // Les objets d'Android deviennent des instances neuves par test, dans un dossier temporaire
    // et des réglages en mémoire (Robolectric sous Android).
    private val systeme = FileSystem.SYSTEM
    private val dossier = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "geomys-test-${uuidAleatoire()}"
    private val taxRef = TaxRefCache(dossier, MapSettings())
    private val nomenclatures = NomenclatureCache(MapSettings(), taxRef)
    private val taxRefLocal = TaxRefLocal(taxRef, nomenclatures)
    private val taxRefService = TaxRefService(taxRef, taxRefLocal)

    @AfterTest
    fun supprimerLeDossier() {
        systeme.deleteRecursively(dossier)
    }

    private val liste = 100
    private val pieris = 196270      // genre de papillons, SANS nom français
    private val machaon = 54468      // avec nom français

    @BeforeTest
    fun setup() {
        taxRef.vider()
        taxRef.remplacerTout(
            mapOf(
                TaxRefCache.normaliser("Pieris") to TaxRefEntry(pieris, "Pieris", null),
                TaxRefCache.normaliser("Machaon") to TaxRefEntry(machaon, "Papilio machaon", "Machaon"),
                TaxRefCache.normaliser("Papilio machaon") to TaxRefEntry(machaon, "Papilio machaon", null),
            )
        )
        taxRef.ajouterVerns(mapOf(machaon to listOf("Machaon")))
        taxRef.ajouterListesParCdNom(mapOf(pieris to listOf(liste), machaon to listOf(liste)))
        taxRef.setIndexParTaxon(mapOf(Taxon.INSECTE to listOf(pieris, machaon)))
    }

    /** La liste de taxons du relevé. */
    private fun config(): Int = liste

    @Test
    fun un_taxon_sans_nom_francais_est_propose_et_accepte_par_son_nom_scientifique() = runBlocking {
        val proposes = taxRefLocal.getSuggestionsTaxon(Taxon.INSECTE, idListeFiltre = liste)
        assertTrue(proposes.any { it.nom == "Pieris" && it.cdNom == pieris && it.latin })
        val statut = taxRefService.rechercher("Pieris", Taxon.INSECTE, config())
        assertEquals(TaxRefStatut.Trouve(pieris, "Pieris", null), statut)
    }

    @Test
    fun un_taxon_se_trouve_par_son_nom_francais_comme_par_son_nom_scientifique() = runBlocking {
        val attendu = TaxRefStatut.Trouve(machaon, "Papilio machaon", "Machaon")
        assertEquals(attendu, taxRefService.rechercher("Machaon", Taxon.INSECTE, config()))
        assertEquals(attendu, taxRefService.rechercher("Papilio machaon", Taxon.INSECTE, config()))
    }

    @Test
    fun un_nom_hors_du_groupe_ou_de_la_liste_n_est_ni_propose_ni_accepte() = runBlocking {
        val autre = 101
        taxRef.ajouterListesParCdNom(mapOf(pieris to listOf(autre), machaon to listOf(liste)))
        assertTrue(taxRefLocal.getSuggestionsTaxon(Taxon.INSECTE, idListeFiltre = liste).none { it.cdNom == pieris })
        assertEquals(TaxRefStatut.NonTrouve, taxRefService.rechercher("Pieris", Taxon.INSECTE, config()))
        // Même règle pour toutes les espèces : la liste du relevé reste la limite.
        assertTrue(taxRefLocal.getSuggestionsTaxon(null, idListeFiltre = liste).none { it.cdNom == pieris })
        assertEquals(TaxRefStatut.NonTrouve, taxRefService.rechercher("Pieris", null, config()))
        // Et la dictée, qui cherche plus large (mots, approché), ne rend pas non plus un taxon non proposé.
        assertEquals(TaxRefStatut.NonTrouve, taxRefService.rechercherParmiCandidats(listOf("pieris"), Taxon.INSECTE, config()).first)
    }

    @Test
    fun tout_nom_propose_est_accepte() = runBlocking {
        for (taxon in listOf(Taxon.INSECTE, null)) {
            taxRefLocal.getSuggestionsTaxon(taxon, liste).forEach { s ->
                val statut = taxRefService.rechercher("" + s.nom, taxon, config())
                assertEquals(
                    s.cdNom, (statut as? TaxRefStatut.Trouve)?.cdNom, "« ${s.nom} » est proposé (groupe $taxon) mais pas accepté")
            }
        }
    }

    @Test
    fun les_propositions_sont_memorisees_par_configuration_et_perimees_par_une_synchro() {
        val insectes1 = taxRefLocal.getSuggestionsTaxon(Taxon.INSECTE, idListeFiltre = liste)
        val toutes = taxRefLocal.getSuggestionsTaxon(null, idListeFiltre = liste)
        val insectes2 = taxRefLocal.getSuggestionsTaxon(Taxon.INSECTE, idListeFiltre = liste)
        // Aller-retour dans la palette : la liste précédente est réutilisée telle quelle (même
        // instance), il n'y a rien à recalculer.
        assertSame(insectes1, insectes2, "le retour au groupe précédent doit être instantané")
        assertNotSame(insectes1, toutes)

        // Une écriture du cache les périme : la version change, tout est recalculé.
        taxRef.ajouterVerns(mapOf(machaon to listOf("Machaon", "Grand porte-queue")))
        assertNotSame(insectes1, taxRefLocal.getSuggestionsTaxon(Taxon.INSECTE, idListeFiltre = liste))
    }

    // Gardes textuelles d'Android non portées (elles lisaient la source des Fragments) : les_ecrans_retirent_les_propositions_perimees_avant_de_recalculer.
    // Elles deviendront des tests de comportement avec les écrans communs (INVENTAIRE.md § 7.3).
}
