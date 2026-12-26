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

// L'écran d'un relevé multi-taxons : fragment_saisie_observation.xml et item_pending_obs.xml de
// GeoMys-Android @ cdd5196 sous Android, SaisieObservationView et LigneEspeceView de GeoMys-IOS sous iOS.

package fr.ariegenature.geomys.ui.occtax

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.ariegenature.geomys.model.Taxon
import fr.ariegenature.geomys.occtax.EspeceReleve
import fr.ariegenature.geomys.occtax.RequisEspece
import fr.ariegenature.geomys.occtax.TOUTES_ESPECES
import fr.ariegenature.geomys.ui.composants.BandeauNavigation
import fr.ariegenature.geomys.ui.composants.BoutonAlerte
import fr.ariegenature.geomys.ui.composants.BoutonContour
import fr.ariegenature.geomys.ui.composants.BoutonIos
import fr.ariegenature.geomys.ui.composants.DialogueConfirmation
import fr.ariegenature.geomys.ui.composants.Interrupteur
import fr.ariegenature.geomys.ui.composants.LocalToasts
import fr.ariegenature.geomys.ui.composants.SymboleSf
import fr.ariegenature.geomys.ui.composants.afficher
import fr.ariegenature.geomys.ui.composants.barreChampObligatoire
import fr.ariegenature.geomys.ui.composants.estIos
import fr.ariegenature.geomys.ui.composants.rememberDictee
import fr.ariegenature.geomys.ui.ressources.Res
import fr.ariegenature.geomys.ui.ressources.ic_delete
import fr.ariegenature.geomys.ui.ressources.ic_edit
import fr.ariegenature.geomys.ui.theme.CouleursGeoMys
import fr.ariegenature.geomys.ui.theme.FondGeoMys
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** Titre de l'écran (fragment_saisie_observation.xml, y compris quand on reprend un relevé). */
private const val TITRE = "Nouveau relevé"

/** android.R.color.darker_gray : icônes des groupes non choisis. */
private val GRIS_GROUPE = Color(0xFFAAAAAA)

/** Fond de « Toutes espèces » choisi : aucune des couleurs des groupes. */
private val GRIS_TOUTES = Color(0xFF546E7A)

/** Le relevé en cours : groupe, espèces ajoutées une à une, ✓ pour le terminer. [onFicheEspece] ouvre
 *  la fiche de l'observation d'une espèce, « Détails » le dialogue des détails du relevé, [onTermine]
 *  revient à la carte. */
@Composable
fun SaisieReleveScreen(
    vm: SaisieReleveViewModel,
    onAccueil: () -> Unit,
    onTermine: () -> Unit,
    onFicheEspece: (index: Int, nidification: Boolean) -> Unit = { _, _ -> },
) {
    val ios = estIos
    val toasts = LocalToasts.current
    LaunchedEffect(vm) {
        vm.evenements.collect { evenement ->
            when (evenement) {
                is EvenementReleve.Message -> toasts.afficher(evenement.texte)
                is EvenementReleve.FicheEspece -> onFicheEspece(evenement.index, evenement.nidification)
                EvenementReleve.Termine -> onTermine()
            }
        }
    }
    // À chaque affichage (onViewCreated) : le relevé est enregistré.
    LaunchedEffect(Unit) { vm.afficher() }
    val dictee = rememberDictee(
        onPartiel = vm::dicterPartiel,
        onFinal = vm::dicter,
        onErreur = { message, longue -> toasts.afficher(message, longue) },
    )
    // Les espèces proposables changent avec le groupe et la liste : la dictée d'iOS en refait son modèle.
    val nomsDictee = vm.champ.nomsDictee
    LaunchedEffect(dictee, nomsDictee) { dictee.preparer(nomsDictee) }
    val especes by vm.releve.especes.collectAsState()
    val ligne by vm.recherche.ligne.collectAsState()
    val profils by vm.profils.collectAsState()

    // « Terminer le relevé » est au même endroit que le ✓ de la fiche de l'observation : un second
    // toucher parti trop vite au retour de la fiche terminait le relevé (retour à la carte signalé le
    // 17 novembre 2026). Le bouton n'écoute qu'une fois l'écran posé.
    val affichage = remember { TimeSource.Monotonic.markNow() }
    val terminer = { if (affichage.elapsedNow() >= DELAI_AVANT_TERMINER) vm.terminer() }

    FondGeoMys {
        if (ios) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = PLACE_BOUTON_FLOTTANT)) {
                BandeauNavigation(vm.typeSaisieLabel, onAccueil, titreIos = TITRE)
                // 20 pt entre le bandeau, les groupes, « Nom scientifique » et le champ espèce, comme en
                // saisie mono (demande du 19 octobre).
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    PaletteGroupes(vm.groupes, vm.taxon, vm::choisirTaxon, Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp))
                    // Le Toggle SwiftUI garde sa taille (libellé, puis l'interrupteur) ; l'espace restant
                    // le sépare de « Détails ».
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Nom scientifique", fontSize = 13.sp, color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Interrupteur(vm.nomScientifique, vm::basculerNomScientifique, teinteIos = CouleursGeoMys.vert)
                        Spacer(Modifier.weight(1f))
                        BoutonDetailsIos(vm::ouvrirDetails)
                    }
                    ChampEspece(
                        texte = vm.texte,
                        onTexte = vm::saisir,
                        libelle = vm.libelleChamp,
                        suggestions = vm.suggestions,
                        onChoisir = { suggestion ->
                            dictee.arreter()
                            vm.choisirSuggestion(suggestion)
                        },
                        ligne = ligne,
                        synchroEnCours = vm.synchroEnCours,
                        nomValide = vm.champ.nomValide,
                        entendu = vm.champ.entendu,
                        dictee = dictee,
                        onMicro = { dictee.basculer(vm.vocabulaire()) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        // La DERNIÈRE espèce saisie en tête de liste.
                        val requis = vm.requis()
                        for (index in especes.indices.reversed()) {
                            LigneEspece(especes[index], vm.nomScientifiqueSous(especes[index]), vm.avertissements(especes[index], profils), index, vm, requis)
                        }
                    }
                }
            }
            // « Terminer le relevé » en bouton flottant, en bas au milieu, à la place de la coche du
            // coin (demandes du 17 novembre 2026, mode simplifié puis mode pro).
            BoutonValiderFlottant(terminer, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing), "Terminer le relevé")
        } else {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))) {
                Column(Modifier.fillMaxSize().padding(bottom = PLACE_BOUTON_FLOTTANT).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    BandeauNavigation(vm.typeSaisieLabel, onAccueil, Modifier.padding(bottom = 12.dp))
                    Text(TITRE, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
                    PaletteGroupes(vm.groupes, vm.taxon, vm::choisirTaxon, Modifier.padding(bottom = 12.dp))
                    // L'interrupteur à gauche, « Détails » à droite.
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.defaultMinSize(minHeight = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Nom scientifique", fontSize = 13.sp)
                            Spacer(Modifier.width(16.dp))
                            Interrupteur(vm.nomScientifique, vm::basculerNomScientifique)
                        }
                        Spacer(Modifier.weight(1f))
                        BoutonContour(
                            "Détails",
                            vm::ouvrirDetails,
                            margesAndroid = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            hauteurMinAndroid = 36.dp,
                        )
                    }
                    ChampEspece(
                        texte = vm.texte,
                        onTexte = vm::saisir,
                        libelle = vm.libelleChamp,
                        suggestions = vm.suggestions,
                        onChoisir = vm::choisirSuggestion,
                        ligne = ligne,
                        synchroEnCours = vm.synchroEnCours,
                        nomValide = vm.champ.nomValide,
                        entendu = vm.champ.entendu,
                        dictee = dictee,
                        onMicro = { dictee.basculer(vm.vocabulaire()) },
                    )
                    Column(Modifier.padding(top = 16.dp)) {
                        // La DERNIÈRE espèce saisie en tête de liste.
                        val requis = vm.requis()
                        for (index in especes.indices.reversed()) {
                            LigneEspece(especes[index], vm.nomScientifiqueSous(especes[index]), vm.avertissements(especes[index], profils), index, vm, requis)
                        }
                    }
                }
                BoutonValiderFlottant(terminer, Modifier.align(Alignment.BottomCenter), "Terminer le relevé")
            }
        }
        EcranDetailsReleve(vm.details, vm.typeSaisieLabel, onAccueil, vm::fermerDetails, vm::validerDetails)
        val aSupprimer = vm.suppressionDemandee
        DialogueConfirmation(
            visible = aSupprimer != null,
            titre = TITRE_SUPPRESSION_ESPECE,
            message = aSupprimer?.let(::messageSuppressionEspece).orEmpty(),
            boutons = listOf(
                BoutonAlerte("Annuler", annulation = true),
                BoutonAlerte("Supprimer", destructif = true, action = vm::confirmerSuppression),
            ),
            onFermer = vm::annulerSuppression,
        )
    }
    // Un échec de l'enregistrement au fil de l'eau est signalé par la carte, au retour (comme sous
    // Android, où seuls TraceFragment et SaisieRapideFragment observent echecEcritureBrouillon).
}

/** Le temps pendant lequel « Terminer le relevé » n'écoute pas, à l'affichage de l'écran. */
private val DELAI_AVANT_TERMINER = 700.milliseconds

internal const val TITRE_SUPPRESSION_ESPECE = "Supprimer cette espèce ?"

/** Ce que la corbeille de [espece] emporte. */
internal fun messageSuppressionEspece(espece: EspeceReleve): String =
    "« ${espece.espece} » sera retirée du relevé, avec ce qui a été saisi pour elle."

/** La palette des [groupes] (null pendant leur calcul), défilant à l'horizontale ; seuls les groupes
 *  chargés y figurent. Mêmes boutons dans les saisies mono et multi-taxons.
 *  - Android : MaterialButton texte de 88 × 48 dp, coins de 8 dp, icône de 24 dp, grise, blanche
 *    sur la couleur du groupe choisi ;
 *  - iOS : boutons de 44 pt espacés de 8, icône blanc 70 %, blanche sur la couleur du groupe choisi. */
@Composable
internal fun PaletteGroupes(groupes: List<Taxon>?, choisi: Taxon?, onChoix: (Taxon?) -> Unit, modifier: Modifier) {
    val ios = estIos
    if (groupes == null) return
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(if (ios) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Sans données de saisie, aucun groupe : il n'y a pas d'espèce à proposer non plus.
        if (groupes.isNotEmpty()) {
            BoutonPalette(choisi == null, GRIS_TOUTES, { onChoix(null) }) { teinte ->
                Text(
                    TOUTES_ESPECES.replace(' ', '\n'),
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = teinte,
                )
            }
        }
        for (groupe in groupes) {
            BoutonPalette(groupe == choisi, groupe.couleur, { onChoix(groupe) }) { teinte -> IconeGroupe(groupe, 24, teinte) }
        }
    }
}

/** Un bouton de la palette, [couleur] en fond quand il est choisi ([actif]). */
@Composable
private fun BoutonPalette(actif: Boolean, couleur: Color, onClick: () -> Unit, contenu: @Composable (teinte: Color) -> Unit) {
    val fond = if (actif) couleur else Color.Transparent
    if (estIos) {
        BoutonIos(onClick, opaciteAppui = 0.6f) {
            Box(
                Modifier.height(44.dp).widthIn(min = 44.dp).background(fond, RoundedCornerShape(8.dp)).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) { contenu(if (actif) Color.White else CouleursGeoMys.blanc70) }
        }
    } else {
        val interactions = remember { MutableInteractionSource() }
        Box(
            Modifier
                .defaultMinSize(minWidth = 88.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(fond)
                .clickable(interactions, ripple(color = if (actif) Color.White else GRIS_GROUPE), role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) { contenu(if (actif) Color.White else GRIS_GROUPE) }
    }
}

@Composable
private fun IconeGroupe(groupe: Taxon, taille: Int, teinte: Color) {
    Image(painterResource(groupe.icone), contentDescription = groupe.libelle, colorFilter = ColorFilter.tint(teinte), modifier = Modifier.size(taille.dp))
}

/** « Détails » de GeoMys-IOS : pilule au contour jaune clair de 120 pt, 13 pt medium. */
@Composable
internal fun BoutonDetailsIos(onClick: () -> Unit) {
    BoutonIos(onClick, Modifier.width(120.dp), opaciteAppui = 0.7f) {
        Box(
            Modifier
                .fillMaxWidth()
                .border(1.dp, CouleursGeoMys.jauneClair, RoundedCornerShape(percent = 50))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Détails",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = CouleursGeoMys.jauneClair,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}

/** Une espèce du relevé : icône du groupe, nom (et nom scientifique dessous), un crayon et la
 *  corbeille. Le crayon, et le nom lui-même, ouvrent la « Fiche de l'observation » : en saisie
 *  simplifiée depuis le 14 novembre 2026, en mode pro depuis le 16 (à la place du « × N » qui ouvrait
 *  le dénombrement et du « i » qui ouvrait la caractérisation, écart voulu avec GeoMys-Android et
 *  GeoMys-IOS ; le nombre n'est plus lisible dans la liste).
 *  - Android : item_pending_obs (icône teintée du texte, corbeille rouge de 24 dp, zones de 36 dp) ;
 *  - iOS : LigneEspeceView (icône teintée du groupe, corbeille SF).
 *  Un champ additionnel obligatoire vide ([requis]) : la barre rouge sur la ligne, et le crayon en
 *  rouge (21 octobre). */
@Composable
private fun LigneEspece(espece: EspeceReleve, sci: String?, avertissements: List<String>, index: Int, vm: SaisieReleveViewModel, requis: RequisEspece) {
    val caracterisation = requis.caracterisationIncomplete(espece)
    val denombrement = requis.denombrementIncomplet(espece)
    // La fiche porte les champs obligatoires de l'occurrence et du dénombrement.
    val incomplet = caracterisation || denombrement
    // Le nom ouvre aussi la fiche.
    val nomTouchable = Modifier.clickable(onClickLabel = TITRE_FICHE_OBSERVATION) { vm.ouvrirFiche(index) }
    if (estIos) {
        Row(
            Modifier.barreChampObligatoire(caracterisation || denombrement).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { IconeGroupe(espece.taxon, 18, espece.taxon.couleur) }
            Column(Modifier.weight(1f).then(nomTouchable), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(espece.espece, fontSize = 15.sp, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (sci != null) Text(sci, fontSize = 13.sp, fontStyle = FontStyle.Italic, color = CouleursGeoMys.blanc70, maxLines = 1, overflow = TextOverflow.Ellipsis)
                AvertissementProfil(avertissements, Modifier.padding(top = 2.dp))
            }
            BoutonIos({ vm.ouvrirFiche(index) }, Modifier.size(36.dp), opaciteAppui = 0.6f) {
                SymboleSf("square.and.pencil", 18f, listOf(if (incomplet) CouleursGeoMys.rougePastille else Color.White), description = TITRE_FICHE_OBSERVATION)
            }
            BoutonIos({ vm.demanderSuppression(index) }, Modifier.size(36.dp), opaciteAppui = 0.6f) {
                SymboleSf("trash", 18f, listOf(CouleursGeoMys.rougePastille), description = "Supprimer")
            }
        }
    } else {
        val texte = MaterialTheme.colorScheme.onSurface
        Row(
            Modifier.fillMaxWidth().barreChampObligatoire(caracterisation || denombrement).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painterResource(espece.taxon.icone),
                contentDescription = null,
                colorFilter = ColorFilter.tint(texte),
                modifier = Modifier.padding(end = 10.dp).size(24.dp),
            )
            Column(Modifier.weight(1f).then(nomTouchable).padding(horizontal = 4.dp, vertical = 6.dp)) {
                Text(espece.espece, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (sci != null) {
                    Text(sci, fontSize = 13.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AvertissementProfil(avertissements, Modifier.padding(top = 2.dp))
            }
            BoutonLigneAndroid(Res.drawable.ic_edit, TITRE_FICHE_OBSERVATION, if (incomplet) CouleursGeoMys.holoRougeFonce else Color.White, marge = 6) { vm.ouvrirFiche(index) }
            BoutonLigneAndroid(Res.drawable.ic_delete, "Supprimer", CouleursGeoMys.holoRougeFonce, marge = 6) { vm.demanderSuppression(index) }
        }
    }
}

/** ImageButton de 36 dp sans fond (ondulation sans bord), icône teintée dans [marge] dp. */
@Composable
private fun BoutonLigneAndroid(icone: DrawableResource, description: String, teinte: Color, marge: Int, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(start = 4.dp)
            .size(36.dp)
            .clickable(remember { MutableInteractionSource() }, ripple(bounded = false, radius = 18.dp), role = Role.Button, onClick = onClick)
            .padding(marge.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(icone), contentDescription = description, colorFilter = ColorFilter.tint(teinte), modifier = Modifier.fillMaxSize())
    }
}
