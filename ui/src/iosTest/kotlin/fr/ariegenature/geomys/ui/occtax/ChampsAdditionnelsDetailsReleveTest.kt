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

// Question du 14 décembre 2026 : les champs additionnels des détails du relevé se remplissent-ils sans
// problème ? On tape, on coche, on choisit, puis on relit l'écran et ce que « Valider » enregistre, sous
// les deux allures. Les textes et les cases allaient ; une liste gardait son ancienne valeur à l'écran,
// le champ taxon perdait les lettres tapées et le dialogue de choix multiple, posé dans le formulaire
// qui défile, ne montrait aucune option (signalé le même jour par des utilisateurs d'un autre serveur).

package fr.ariegenature.geomys.ui.occtax

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.russhwolf.settings.MapSettings
import fr.ariegenature.geomys.model.AdditionalFieldDef
import fr.ariegenature.geomys.model.AdditionalFieldsObject
import fr.ariegenature.geomys.model.WidgetType
import fr.ariegenature.geomys.occtax.DonneesDetailsReleve
import fr.ariegenature.geomys.store.NomenclatureCache
import fr.ariegenature.geomys.store.TaxRefCache
import fr.ariegenature.geomys.ui.composants.ZoneToasts
import fr.ariegenature.geomys.ui.theme.Apparence
import fr.ariegenature.geomys.ui.theme.LocalApparence
import fr.ariegenature.geomys.util.uuidAleatoire
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.MainScope
import okio.FileSystem

@OptIn(ExperimentalTestApi::class)
class ChampsAdditionnelsDetailsReleveTest {

    private val dossier = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "geomys-test-${uuidAleatoire()}"
    private val nomenclatures = NomenclatureCache(MapSettings(), TaxRefCache(dossier, MapSettings()))

    @AfterTest
    fun supprimerLeDossier() {
        FileSystem.SYSTEM.deleteRecursively(dossier)
    }

    private fun champ(nom: String, libelle: String, widget: WidgetType, valeurs: List<String> = emptyList(), requis: Boolean = false) =
        AdditionalFieldDef(
            idField = nom.hashCode(), fieldName = nom, fieldLabel = libelle, widget = widget, fieldValues = valeurs,
            required = requis, objectsCode = listOf(AdditionalFieldsObject.RELEVE),
        )

    // Les champs du relevé du web masqués : seuls restent observateurs, jeu de données et champs additionnels.
    private fun donnees(defs: List<AdditionalFieldDef>) = DonneesDetailsReleve(
        titre = "Détails du relevé",
        datasets = listOf(7 to "Jeu 7"), idDataset = 7, nomDataset = null,
        observateurs = listOf(3 to "MARTIN Alice"), idsObservateurs = listOf(3), nomsObservateurs = listOf("MARTIN Alice"),
        defsReleve = defs, additionnels = emptyMap(),
        formFieldsJson = """{"altitude_min":false,"altitude_max":false,"habitat":false,"comment_releve":false,"date_min":false}""",
        typGrp = "", commentaire = "", dateDebut = 1_780_000_000_000, dateFin = null, heures = false, avecFin = false,
        cdHab = null, habitatLabel = null, champsExtra = emptyMap(),
    )

    /** L'écran « Détails du relevé » sous Android. Sous iOS, ses menus sont des vues d'UIKit, qui ne se
     *  composent pas sans fenêtre : seules les sections des champs additionnels, telles que l'écran les pose. */
    private fun ComposeUiTest.afficher(apparence: Apparence, etat: EtatDetailsReleve) = setContent {
        CompositionLocalProvider(LocalApparence provides apparence) {
            MaterialTheme {
                ZoneToasts {
                    if (apparence == Apparence.IOS) {
                        Column(Modifier.verticalScroll(rememberScrollState())) { ChampsAdditionnelsSectionsIos(checkNotNull(etat.additionnels)) }
                    } else {
                        EcranDetailsReleve(etat, "Saisie", {}, {}, {})
                    }
                }
            }
        }
    }

    private val textes = listOf(
        champ("station", "Nom de la station", WidgetType.TEXT, requis = true),
        champ("hauteur_eau", "Hauteur d'eau", WidgetType.NUMBER),
        champ("remarques", "Remarques", WidgetType.TEXTAREA),
    )

    private fun frappe(apparence: Apparence) = runComposeUiTest {
        val etat = EtatDetailsReleve(donnees(textes), nomenclatures, MainScope()) { emptyList() }
        afficher(apparence, etat)
        val champs = onAllNodes(hasSetTextAction())
        assertEquals(3, champs.fetchSemanticsNodes().size, "un champ par texte, nombre et zone de texte")
        // Plusieurs frappes de suite dans chaque champ : rien ne doit se perdre entre deux.
        champs[0].performScrollTo().performTextInput("Mare")
        champs[0].performTextInput(" du bois")
        champs[1].performScrollTo().performTextInput("12")
        champs[1].performTextInput(",5")
        champs[2].performScrollTo().performTextInput("Eau")
        champs[2].performTextInput(" trouble")
        waitForIdle()
        onNodeWithText("Mare du bois").assertExists()
        onNodeWithText("12,5").assertExists()
        onNodeWithText("Eau trouble").assertExists()
        val (resultat, message) = etat.valider()
        assertNull(message)
        val valeurs = assertNotNull(resultat).additionnels
        assertEquals("Mare du bois", valeurs["station"])
        assertEquals("12,5", valeurs["hauteur_eau"])
        assertEquals("Eau trouble", valeurs["remarques"])
    }

    @Test
    fun les_textes_des_champs_additionnels_se_tapent_sous_ios() = frappe(Apparence.IOS)

    @Test
    fun les_textes_des_champs_additionnels_se_tapent_sous_android() = frappe(Apparence.ANDROID)

    private val choix = listOf(
        champ("vent", "Vent", WidgetType.RADIO, listOf("Nul", "Fort")),
        champ("milieux", "Milieux", WidgetType.CHECKBOX, listOf("Prairie", "Forêt", "Mare")),
    )

    private fun choisir(apparence: Apparence) = runComposeUiTest {
        val etat = EtatDetailsReleve(donnees(choix), nomenclatures, MainScope()) { emptyList() }
        afficher(apparence, etat)
        onNodeWithText("Fort").performScrollTo().performClick()
        onNodeWithText("Forêt").performScrollTo().performClick()
        onNodeWithText("Mare").performScrollTo().performClick()
        waitForIdle()
        val (resultat, message) = etat.valider()
        assertNull(message)
        val valeurs = assertNotNull(resultat).additionnels
        assertEquals("Fort", valeurs["vent"])
        assertEquals("""["Forêt","Mare"]""", valeurs["milieux"])
    }

    @Test
    fun les_choix_des_champs_additionnels_se_cochent_sous_ios() = choisir(Apparence.IOS)

    @Test
    fun les_choix_des_champs_additionnels_se_cochent_sous_android() = choisir(Apparence.ANDROID)

    /** Une liste `select` avec une valeur par défaut, sous Android : on en choisit une autre dans la
     *  liste ouverte ; le champ doit la montrer. */
    @Test
    fun une_liste_des_champs_additionnels_montre_le_choix_sous_android() = runComposeUiTest {
        val meteo = AdditionalFieldDef(
            idField = 1, fieldName = "meteo", fieldLabel = "Météo", widget = WidgetType.SELECT,
            fieldValues = listOf("Non renseigné", "Soleil", "Pluie"), fieldValueCodes = listOf("Non renseigné", "Soleil", "Pluie"),
            defaultValue = "Non renseigné", objectsCode = listOf(AdditionalFieldsObject.RELEVE),
        )
        val etat = EtatDetailsReleve(donnees(listOf(meteo)), nomenclatures, MainScope()) { emptyList() }
        afficher(Apparence.ANDROID, etat)
        onNodeWithText("Non renseigné").performScrollTo().performClick()
        onNodeWithText("Pluie").performClick()
        waitForIdle()
        val enregistre = etat.additionnels?.collecter()?.get("meteo")
        onNodeWithText("Pluie").assertExists("le champ montre le choix (valeur enregistrée : $enregistre)")
        onNodeWithText("Non renseigné").assertDoesNotExist()
    }

    /** Un choix multiple (`multiselect`) : choisi dans son dialogue (sa feuille sous iOS), il s'affiche. */
    private fun choixMultiple(apparence: Apparence) = runComposeUiTest {
        val comportement = champ("comportement", "Comportement", WidgetType.MULTISELECT, listOf("Accouplement", "Mue", "Fuite"))
        val etat = EtatDetailsReleve(donnees(listOf(comportement)), nomenclatures, MainScope()) { emptyList() }
        afficher(apparence, etat)
        onNodeWithText("Choisir…").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Mue").performScrollTo().performClick()
        onNodeWithText("Valider").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Mue").assertExists("valeur enregistrée : ${etat.additionnels?.collecter()?.get("comportement")}")
    }

    @Test
    fun un_choix_multiple_des_champs_additionnels_s_affiche_sous_android() = choixMultiple(Apparence.ANDROID)

    @Test
    fun un_choix_multiple_des_champs_additionnels_s_affiche_sous_ios() = choixMultiple(Apparence.IOS)

    /** Un taxon (`taxonomy`) : les lettres tapées restent dans le champ. */
    private fun taxon(apparence: Apparence) = runComposeUiTest {
        val proie = champ("proie", "Proie", WidgetType.TAXONOMY)
        val etat = EtatDetailsReleve(donnees(listOf(proie)), nomenclatures, MainScope()) { emptyList() }
        afficher(apparence, etat)
        onNode(hasSetTextAction()).performScrollTo().performTextInput("Me")
        waitForIdle()
        onNodeWithText("Me").assertExists("texte enregistré : ${etat.additionnels?.texteTaxon("proie")}")
    }

    @Test
    fun un_taxon_des_champs_additionnels_se_tape_sous_android() = taxon(Apparence.ANDROID)

    @Test
    fun un_taxon_des_champs_additionnels_se_tape_sous_ios() = taxon(Apparence.IOS)
}
