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

// Extrait de GeoMys-Android @ cdd5196 (app/src/main/java/fr/ariegenature/geomys/ui/saisie/SpeciesAutocomplete.kt) :
// le filtre des deux ArrayAdapter d'autocomplétion (createAutocompleteAdapter et
// createSpeciesAutocompleteAdapter), identique dans les deux, devient une fonction du socle. La
// liste déroulante elle-même est un composable.

package fr.ariegenature.geomys.saisie

import fr.ariegenature.geomys.store.SuggestionTaxon
import fr.ariegenature.geomys.store.TaxRefCache

/** Filtre d'autocomplétion des espèces, insensible aux accents et à la casse. Dans l'ordre : les noms
 *  qui COMMENCENT par la requête ; ceux dont des mots, le premier compris, commencent par ses mots
 *  (« pou ve » pour « Pouillot véloce », ticket n° 4) ; ceux où ces mots viennent plus loin (« paon nui »
 *  pour « Grand Paon de nuit ») ; ceux qui CONTIENNENT la requête ; chacun dans l'ordre de la liste. Les
 *  mots de la requête sont cherchés dans leur ordre, sans devoir se suivre. [normalises] porte les clés
 *  normalisées (TaxRefCache.normaliser) PRÉCALCULÉES une fois, hors du fil de l'interface : la liste
 *  compte jusqu'à 130 000 noms. Requête vide → la liste entière, [tous]. */
fun <T> filtrerSuggestions(normalises: List<Pair<String, T>>, tous: List<T>, requete: String?): List<T> {
    if (requete.isNullOrEmpty()) return tous
    val q = TaxRefCache.normaliser(requete)
    val mots = q.split(' ', '-', '\'', '’').filter { it.isNotEmpty() }
    val commencent = ArrayList<T>()
    val desLeDebut = ArrayList<T>()
    val plusLoin = ArrayList<T>()
    val contiennent = ArrayList<T>()
    for ((cle, item) in normalises) {
        if (cle.startsWith(q)) {
            commencent.add(item)
            continue
        }
        // Un nom sans le premier mot de la requête n'a ni la requête ni ses débuts de mots : c'est le cas
        // de presque tous, à chaque frappe.
        if (mots.isNotEmpty() && !cle.contains(mots[0])) continue
        when (debutsDeMots(cle, mots)) {
            -1 -> if (cle.contains(q)) contiennent.add(item)
            0 -> desLeDebut.add(item)
            else -> plusLoin.add(item)
        }
    }
    return commencent + desLeDebut + plusLoin + contiennent
}

/** Les mêmes espèces, dans la langue de l'interrupteur « Nom scientifique » : ce nom en premier, l'autre
 *  dessous, quel que soit celui qui a répondu à la recherche. Une espèce sans nom français garde son nom
 *  scientifique. Celle que ses deux noms ont trouvée n'a qu'une ligne. */
fun List<SuggestionTaxon>.nommees(scientifique: Boolean): List<SuggestionTaxon> =
    map { s ->
        val autre = s.secondaire
        if (s.latin == scientifique || autre.isNullOrEmpty()) s
        else SuggestionTaxon(autre, s.cdNom, s.nom, latin = scientifique)
    }.distinctBy { it.nom to it.cdNom }

/** Où commence, dans [cle], le mot que commence le premier des [mots], si chacun commence un mot de
 *  [cle], dans leur ordre ; -1 sinon. */
private fun debutsDeMots(cle: String, mots: List<String>): Int {
    var trouves = 0
    var premier = -1
    for (i in cle.indices) {
        if (trouves == mots.size) break
        if (i > 0 && cle[i - 1].isLetterOrDigit()) continue
        if (!cle.startsWith(mots[trouves], i)) continue
        if (trouves == 0) premier = i
        trouves++
    }
    return if (mots.isNotEmpty() && trouves == mots.size) premier else -1
}
