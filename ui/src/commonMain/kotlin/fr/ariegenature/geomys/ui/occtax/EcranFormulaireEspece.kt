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

// Le cadre des écrans Caractérisation et Dénombrement : fragment_caracterisation.xml et
// fragment_denombrement.xml de GeoMys-Android @ cdd5196 (bandeau, titre, coche de 32 dp) sous Android,
// EcranFormulaireSaisie de GeoMys-IOS (UI/Saisie/ComposantsFormulaireSaisie.swift) sous iOS. Ces deux
// écrans n'existent plus (24 novembre 2026) : le cadre est celui des fiches de l'observation.

package fr.ariegenature.geomys.ui.occtax

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.ariegenature.geomys.occtax.ChampNomenclature
import fr.ariegenature.geomys.ui.composants.BandeauNavigation
import fr.ariegenature.geomys.ui.composants.BoutonIos
import fr.ariegenature.geomys.ui.composants.ChampLibelle
import fr.ariegenature.geomys.ui.composants.DialogueGardeSortie
import fr.ariegenature.geomys.ui.composants.GRIS_TITRE_CHAMP
import fr.ariegenature.geomys.ui.composants.GardeSortie
import fr.ariegenature.geomys.ui.composants.HAUTEUR_BANDEAU_IOS
import fr.ariegenature.geomys.ui.composants.ListeDeroulante
import fr.ariegenature.geomys.ui.composants.RetourSysteme
import fr.ariegenature.geomys.ui.composants.SymboleSf
import fr.ariegenature.geomys.ui.composants.barreChampObligatoire
import fr.ariegenature.geomys.ui.composants.estIos
import fr.ariegenature.geomys.ui.ressources.Res
import fr.ariegenature.geomys.ui.ressources.coche
import fr.ariegenature.geomys.ui.ressources.ic_lock
import fr.ariegenature.geomys.ui.ressources.ic_lock_open
import fr.ariegenature.geomys.ui.theme.CouleursGeoMys
import fr.ariegenature.geomys.ui.theme.FondGeoMys
import org.jetbrains.compose.resources.painterResource

/** Un écran de formulaire d'espèce : bandeau du flux ([typeSaisieLabel]), [titre] (et [sousTitre],
 *  le nom de l'espèce du dénombrement), [contenu] défilant, coche de validation ([onValider]) en
 *  haut à droite ; [valideEnBas] la remplace par un bouton flottant en bas au milieu (tous les
 *  écrans d'OccTax, demandes du 17 novembre 2026 ; les détails d'une station OccHab gardent la coche
 *  du haut). [titreBandeau] : le dernier niveau du bandeau, sous Android aussi ; sans lui, le
 *  bandeau finit par [titre] sous iOS et par [typeSaisieLabel] sous Android. Les fiches de
 *  l'observation y mettent leur nom (« 🏠 › Saisie multi-taxons › Fiche de l'observation »), leur
 *  titre portant celui de l'espèce (demandes du 20 novembre 2026). */
@Composable
fun EcranFormulaireEspece(
    titre: String,
    sousTitre: String?,
    typeSaisieLabel: String,
    onAccueil: () -> Unit,
    onValider: () -> Unit,
    valideEnBas: Boolean = false,
    titreBandeau: String? = null,
    contenu: @Composable ColumnScope.() -> Unit,
) {
    FondGeoMys {
        if (estIos) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                BandeauNavigation(typeSaisieLabel, onAccueil, titreIos = titreBandeau ?: titre)
                Column(
                    Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.padding(end = if (valideEnBas) 0.dp else 44.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(titre, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        if (!sousTitre.isNullOrEmpty()) Text(sousTitre, fontSize = 14.sp, fontStyle = FontStyle.Italic, color = CouleursGeoMys.blanc70)
                    }
                    contenu()
                }
                // Sous iOS, le bouton n'est pas posé SUR les champs mais sous eux : une liste
                // déroulante est un bouton d'UIKit placé au-dessus du canevas de Compose (MenuSysteme),
                // et prenait le toucher destiné au bouton dessiné sur elle (signalé le 17 novembre 2026).
                if (valideEnBas) BoutonValiderFlottant(onValider, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
            }
            if (!valideEnBas) {
                BoutonIos(onValider, Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(end = 12.dp).height(HAUTEUR_BANDEAU_IOS), opaciteAppui = 0.6f) {
                    SymboleSf("checkmark.circle.fill", 30f, listOf(Color.White, CouleursGeoMys.vert), description = "Valider")
                }
            }
        } else {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))) {
                // Avec le bouton du bas, la zone qui défile s'arrête au-dessus de lui : les champs ne
                // passent pas derrière (demande du 17 novembre 2026, comme sous iOS).
                Column(
                    Modifier.fillMaxSize().padding(bottom = if (valideEnBas) PLACE_BOUTON_FLOTTANT else 0.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                ) {
                    BandeauNavigation(typeSaisieLabel, onAccueil, Modifier.padding(bottom = 12.dp), titreAndroid = titreBandeau)
                    Text(
                        titre,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = if (valideEnBas) 0.dp else 64.dp, bottom = if (sousTitre != null) 4.dp else 16.dp),
                    )
                    if (sousTitre != null) {
                        Text(
                            sousTitre,
                            fontSize = 14.sp,
                            fontStyle = FontStyle.Italic,
                            color = GRIS_TITRE_CHAMP,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        )
                    }
                    contenu()
                }
                if (valideEnBas) {
                    BoutonValiderFlottant(onValider, Modifier.align(Alignment.BottomCenter))
                } else {
                    // ImageButton de 32 dp à 16 dp du coin, ondulation sans bord.
                    Image(
                        painterResource(Res.drawable.coche),
                        contentDescription = "Valider",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .size(32.dp)
                            .clickable(remember { MutableInteractionSource() }, ripple(bounded = false), role = Role.Button, onClick = onValider),
                    )
                }
            }
        }
    }
}

/** La place du bouton du bas, sous la zone qui défile. */
internal val PLACE_BOUTON_FLOTTANT = 80.dp

/** Le bouton de validation du bas de l'écran : la coche verte, ronde, de 56 dp, en relief, à 16 dp du
 *  bas, au milieu. Il n'est pas posé sur le contenu, qui s'arrête au-dessus de lui. */
@Composable
internal fun BoutonValiderFlottant(onValider: () -> Unit, modifier: Modifier = Modifier, description: String = "Valider") {
    Image(
        painterResource(Res.drawable.coche),
        contentDescription = description,
        modifier = modifier
            .padding(bottom = 16.dp)
            .size(56.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onValider),
    )
}

/** Un formulaire en écran plein posé sur l'écran qui l'ouvre, sans passer par la navigation : les
 *  détails d'un relevé ou d'une station (demandes du 21 octobre). C'est le cadre
 *  d'[EcranFormulaireEspece], la coche appelant [onValider]. Sous iOS, il arrive et repart comme un
 *  écran poussé ; sous Android, sans animation, comme la navigation. Il arrête les touchers destinés à
 *  l'écran dessous. Le retour (bouton d'Android, balayage depuis le bord sous iOS) l'annule
 *  ([onAnnuler]) ; la maison l'annule puis mène à l'accueil. Tous deux passent par la garde de sortie :
 *  « Quitter sans enregistrer ? » ([titreGarde]) s'il est [modifie]. */
@Composable
fun FormulaireEnEcranPlein(
    visible: Boolean,
    titre: String,
    typeSaisieLabel: String,
    titreGarde: String,
    modifie: () -> Boolean,
    onAccueil: () -> Unit,
    onAnnuler: () -> Unit,
    onValider: () -> Unit,
    valideEnBas: Boolean = false,
    contenu: @Composable ColumnScope.() -> Unit,
) {
    val ios = estIos
    val garde = remember { GardeSortie() }
    garde.modifie = modifie
    RetourSysteme(actif = visible) { garde.demander(onAnnuler) }
    AnimatedVisibility(
        visible,
        enter = if (ios) slideInHorizontally(tween(350)) { it } else EnterTransition.None,
        exit = if (ios) slideOutHorizontally(tween(300)) { it } else ExitTransition.None,
    ) {
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) {}) {
            EcranFormulaireEspece(
                titre = titre,
                sousTitre = null,
                typeSaisieLabel = typeSaisieLabel,
                onAccueil = {
                    garde.demander {
                        onAnnuler()
                        onAccueil()
                    }
                },
                onValider = onValider,
                valideEnBas = valideEnBas,
                contenu = contenu,
            )
        }
    }
    DialogueGardeSortie(garde, titreGarde)
}

/** Un champ de nomenclature : son libellé et sa liste déroulante (buildField d'OcctaxFieldsRenderer,
 *  NomenclaturePicker de GeoMys-IOS). Comme le `pnx-nomenclature` du web, la liste n'a pas
 *  d'entrée vide : le libellé du champ en invite, une croix pour vider le choix (position 0) ; une
 *  liste obligatoire vide porte la barre rouge, la bordure rouge du web. Sans [effacable], pas de
 *  croix : les fiches d'observation n'en montrent plus (demande du 19 novembre 2026), un choix s'y
 *  change mais ne s'y vide plus ; les détails du relevé gardent la leur. [cadenas] : celui qui garde la
 *  valeur pour les espèces suivantes (ticket n° 7). */
@Composable
fun ChampNomenclatureVue(champ: ChampNomenclature, position: Int, onChoix: (Int) -> Unit, modifier: Modifier = Modifier, effacable: Boolean = true, cadenas: Cadenas? = null) {
    ChampVerrouillable(champ.libelle, cadenas, modifier) {
        Box(Modifier.fillMaxWidth().barreChampObligatoire(champ.obligatoire && position == 0)) {
            ListeDeroulante(champ.libelles.drop(1), position - 1, { onChoix(it + 1) }, invite = champ.libelle, onEffacer = if (effacable) ({ onChoix(0) }) else null)
        }
    }
}

/** Des champs de nomenclature sur deux colonnes, deux par ligne (demande du 19 novembre 2026 : objet
 *  et type du dénombrement, technique d'observation et état biologique ; le 20 novembre, sexe, stade
 *  de vie, type d'observation et état biologique de la fiche simplifiée) ; un champ seul, ou le dernier
 *  d'un nombre impair, garde toute la largeur. Les listes sont alignées par le bas : un libellé sur
 *  deux lignes ne décale pas sa voisine. [verrous] : les cadenas de ces champs. */
@Composable
internal fun ChampsNomenclatureEnColonnes(
    champs: List<ChampNomenclature>,
    position: (ChampNomenclature) -> Int,
    verrous: EtatVerrous? = null,
    onChoix: (ChampNomenclature, Int) -> Unit,
) {
    fun cadenas(champ: ChampNomenclature) = verrous?.cadenas(champ.champ.code, vide = position(champ) == 0)
    for (ligne in champs.chunked(2)) {
        if (ligne.size == 1) {
            ChampNomenclatureVue(ligne[0], position(ligne[0]), { onChoix(ligne[0], it) }, effacable = false, cadenas = cadenas(ligne[0]))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                for (champ in ligne) ChampNomenclatureVue(champ, position(champ), { onChoix(champ, it) }, Modifier.weight(1f), effacable = false, cadenas = cadenas(champ))
            }
        }
    }
}

/** Un champ et son libellé, avec au bout du libellé le [cadenas] qui garde sa valeur pour les espèces
 *  suivantes du même groupe : ouvert et gris, ou fermé et jaune ; estompé et inerte si le champ est vide. */
@Composable
internal fun ChampVerrouillable(libelle: String, cadenas: Cadenas?, modifier: Modifier = Modifier, champ: @Composable () -> Unit) {
    if (cadenas == null) {
        ChampLibelle(libelle, modifier, champ = champ)
        return
    }
    Box(modifier) {
        ChampLibelle(libelle, reserveFin = 20.dp, champ = champ)
        BoutonCadenas(libelle, cadenas, Modifier.align(Alignment.TopEnd))
    }
}

/** Le cadenas : la zone à toucher couvre la marge au-dessus du libellé, l'icône est à sa hauteur. */
@Composable
private fun BoutonCadenas(libelle: String, cadenas: Cadenas, modifier: Modifier) {
    val ios = estIos
    val description = if (cadenas.ferme) "Déverrouiller : $libelle" else "Verrouiller : $libelle"
    val couleur = if (cadenas.ferme) CouleursGeoMys.jauneClair else GRIS_TITRE_CHAMP
    Box(
        modifier
            .size(width = 44.dp, height = if (ios) 22.dp else 32.dp)
            .clickable(enabled = cadenas.actif, role = Role.Button, onClick = cadenas.onBasculer)
            .alpha(if (cadenas.actif) 1f else 0.38f),
        contentAlignment = if (ios) Alignment.TopEnd else Alignment.BottomEnd,
    ) {
        if (ios) {
            SymboleSf(if (cadenas.ferme) "lock.fill" else "lock.open", 13f, listOf(couleur), description = description)
        } else {
            Icon(
                painterResource(if (cadenas.ferme) Res.drawable.ic_lock else Res.drawable.ic_lock_open),
                description,
                Modifier.padding(bottom = 2.dp).size(18.dp),
                tint = couleur,
            )
        }
    }
}
