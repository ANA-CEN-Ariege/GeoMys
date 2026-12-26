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

// Propre au portage : les cadenas d'une fiche d'observation (ticket n° 7) ; les valeurs verrouillées sont dans
// occtax/VerrousChamps.

package fr.ariegenature.geomys.ui.occtax

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.ariegenature.geomys.occtax.EspeceReleve
import fr.ariegenature.geomys.occtax.VerrousChamps

/** Les cadenas de la fiche de [espece], ouverte sur [initiales] (code du champ → valeur retenue). Un cadenas
 *  est fermé si le champ porte la valeur verrouillée de son groupe : celui d'une ancienne observation, qui en
 *  porte une autre, s'ouvre, et la valider telle quelle ne change pas la valeur verrouillée. */
class EtatVerrous(private val verrous: VerrousChamps, private val espece: EspeceReleve, private val initiales: Map<String, String>) {
    private val fermesInitiaux: Set<String> = verrous.valeurs(espece).let { v -> initiales.filter { (code, valeur) -> valeur.isNotEmpty() && v[code] == valeur }.keys }

    private var fermes by mutableStateOf(fermesInitiaux)

    fun ferme(code: String): Boolean = code in fermes

    fun basculer(code: String) {
        fermes = if (code in fermes) fermes - code else fermes + code
    }

    /** Un cadenas a changé depuis l'ouverture de la fiche. */
    fun modifie(): Boolean = fermes != fermesInitiaux

    /** ✓ de la fiche, dont les champs valent [valeurs] : les cadenas fermés retiennent leur valeur, ceux
     *  qu'on a ouverts l'oublient. Un champ vidé ne se verrouille pas. */
    fun enregistrer(valeurs: Map<String, String>) {
        val changements = HashMap<String, String?>()
        for ((code, valeur) in valeurs) {
            val avant = code in fermesInitiaux
            if (code in fermes && valeur.isNotEmpty()) {
                if (!avant || initiales[code] != valeur) changements[code] = valeur
            } else if (avant) {
                changements[code] = null
            }
        }
        verrous.changer(espece, changements)
    }
}

/** Le cadenas d'un champ : [ferme], et ce que fait un toucher ; [actif] est faux pour un champ vide, qui n'a
 *  rien à verrouiller. */
class Cadenas(val ferme: Boolean, val actif: Boolean, val onBasculer: () -> Unit)

/** Le cadenas du champ [code], null s'il ne se verrouille pas. */
internal fun EtatVerrous.cadenas(code: String, vide: Boolean): Cadenas? =
    if (code in VerrousChamps.VERROUILLABLES) Cadenas(ferme(code) && !vide, !vide) { basculer(code) } else null
