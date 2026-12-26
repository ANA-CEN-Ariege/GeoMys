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

// Propre au portage : les champs verrouillés d'une espèce à la suivante (ticket n° 7), d'après Occtax-mobile
// (`InMemoryPropertyValueLocalDataSourceImpl`, `DefaultPropertyValueRepositoryImpl` de gn_mobile_occtax).

package fr.ariegenature.geomys.occtax

import fr.ariegenature.geomys.saisie.ChampsTaxon
import fr.ariegenature.geomys.store.GeoNatureConfig
import fr.ariegenature.geomys.store.GroupeTaxonomique
import fr.ariegenature.geomys.store.NomenclatureCache
import fr.ariegenature.geomys.store.PreferencesGeoMys
import fr.ariegenature.geomys.store.TaxRefCache
import fr.ariegenature.geomys.store.champFormVisible

/** Les valeurs verrouillées par le cadenas d'un champ : chaque nouvelle espèce du même règne et du même
 *  groupe (group2_inpn) les prend, dans le relevé en cours comme dans les suivants. Comme dans
 *  Occtax-mobile, elles vont par groupe, une valeur que le serveur ne propose pas pour l'espèce laisse
 *  place à la valeur par défaut, et rien n'est écrit : elles se perdent à la fermeture de l'appli. Elles se
 *  perdent aussi au changement de serveur, de compte (les identifiants des valeurs sont propres à un
 *  serveur) ou de mode de saisie (une fiche ne montrerait pas tout ce qui est verrouillé dans l'autre).
 *  Une seule instance dans l'appli, lue et écrite par l'interface. */
class VerrousChamps(
    private val config: GeoNatureConfig,
    private val preferences: PreferencesGeoMys,
    private val nomenclatures: NomenclatureCache,
    private val taxRef: TaxRefCache,
) {
    private val parGroupe = HashMap<GroupeTaxonomique, Map<String, String>>()
    private var origine: List<Any?> = emptyList()

    /** Les valeurs verrouillées, celles d'un autre serveur, compte ou mode oubliées. */
    private fun courantes(): HashMap<GroupeTaxonomique, Map<String, String>> {
        val actuelle = listOf(config.urlServeur, config.login, preferences.modeSaisie)
        if (actuelle != origine) {
            parGroupe.clear()
            origine = actuelle
        }
        return parGroupe
    }

    private fun taxon(espece: EspeceReleve): GroupeTaxonomique = ChampsTaxon.groupeTaxonomique(espece.taxon, espece.cdNom, taxRef)

    private fun cle(taxon: GroupeTaxonomique) = taxon.copy(group3 = null)

    /** Les valeurs verrouillées qui conviennent à [espece] (code du champ → valeur) : son groupe, un champ
     *  que le serveur montre, une valeur qu'il propose pour elle. */
    fun valeurs(espece: EspeceReleve): Map<String, String> {
        val verrouillees = courantes().takeIf { it.isNotEmpty() } ?: return emptyMap()
        val taxon = taxon(espece)
        val formFields = config.formFieldsJson
        return verrouillees[cle(taxon)].orEmpty().filter { (code, valeur) ->
            val cleForm = VERROUILLABLES[code] ?: return@filter false
            champFormVisible(formFields, cleForm) && (code == DETERMINATEUR || propose(code, valeur, taxon))
        }
    }

    private fun propose(code: String, valeur: String, taxon: GroupeTaxonomique): Boolean {
        val filtre = if (code in FormulairesEspece.SANS_FILTRE_TAXON) GroupeTaxonomique.AUCUN else taxon
        return nomenclatures.filtrerPourTaxon(code, filtre, config.nomenclaturesFiltreesParTaxon).any { it.id.toString() == valeur }
    }

    /** Verrouille ou déverrouille des champs pour le groupe de [espece] : code du champ → valeur, null pour
     *  déverrouiller. */
    fun changer(espece: EspeceReleve, changements: Map<String, String?>) {
        if (changements.isEmpty()) return
        val cle = cle(taxon(espece))
        val groupes = courantes()
        val valeurs = HashMap(groupes[cle].orEmpty())
        for ((code, valeur) in changements) {
            if (valeur.isNullOrEmpty()) valeurs.remove(code) else if (code in VERROUILLABLES) valeurs[code] = valeur
        }
        if (valeurs.isEmpty()) groupes.remove(cle) else groupes[cle] = valeurs
    }

    /** La nouvelle espèce [espece] avec les valeurs verrouillées de son groupe. */
    fun appliquer(espece: EspeceReleve): EspeceReleve {
        val valeurs = valeurs(espece)
        if (valeurs.isEmpty()) return espece
        val denombrements = espece.denombrements()
        val premier = denombrements.first()
        val compte = FormulairesEspece.appliquerDenombrement(
            premier, premier.nombreMin.toString(), premier.nombreMax.toString(),
            valeurs.filterKeys { it in DENOMBREMENT }, premier.additionalFields,
        )
        val comptee = espece.avecDenombrements(listOf(compte) + denombrements.drop(1))
        return FormulairesEspece.appliquerCaracterisation(
            comptee, valeurs.filterKeys { it in OCCURRENCE },
            determinateur = valeurs[DETERMINATEUR], notes = null, preuves = emptyMap(), additionnels = comptee.additionalFieldsOccurrence,
        )
    }

    companion object {
        /** Le déterminateur, seul champ verrouillable qui n'est pas une nomenclature : sa clé form_fields. */
        const val DETERMINATEUR = "determiner"

        private val DENOMBREMENT = FormulairesEspece.COUNTING.toMap()

        /** Sans la preuve d'existence : « Oui » demande une preuve, propre à chaque observation. */
        private val OCCURRENCE = (FormulairesEspece.OCC_BASIQUES + FormulairesEspece.OCC_AVANCES).toMap() - "PREUVE_EXIST"

        /** Les champs verrouillables : code → clé form_fields. */
        val VERROUILLABLES: Map<String, String> = DENOMBREMENT + OCCURRENCE + (DETERMINATEUR to DETERMINATEUR)
    }
}
