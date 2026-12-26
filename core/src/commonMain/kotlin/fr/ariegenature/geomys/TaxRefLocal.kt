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

// Porté de GeoMys-Android @ cdd5196 (app/src/main/java/fr/ariegenature/geomys/TaxRefLocal.kt) :
// l'objet devient une classe sur le référentiel et les nomenclatures ; la LRU par ordre d'accès
// de LinkedHashMap (JVM seulement) est tenue à la main, synchronized passe à atomicfu, putIfAbsent
// à un test explicite. Les règles par groupe sont reprises telles quelles.

package fr.ariegenature.geomys

import fr.ariegenature.geomys.model.Taxon
import fr.ariegenature.geomys.saisie.IndexPhonetique
import fr.ariegenature.geomys.store.NomenclatureCache
import fr.ariegenature.geomys.store.SuggestionTaxon
import fr.ariegenature.geomys.store.TaxRefCache
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/** Construction des suggestions d'autocomplétion d'espèce à partir du **cache TaxRef synchronisé**
 *  depuis le serveur (plus aucune liste d'espèces codée en dur). Renvoie une liste vide tant que
 *  le cache n'a pas été chargé, et reste strictement limité à la liste sélectionnée le cas échéant.
 *  Une seule instance dans l'appli. */
class TaxRefLocal(private val taxRef: TaxRefCache, private val nomenclatures: NomenclatureCache) {

    /** Propositions d'un périmètre de saisie (groupe, ou toutes les espèces, + liste) : la LISTE
     *  telle qu'elle s'affiche, et l'INDEX par nom normalisé qui sert à la résolution. Les deux
     *  sortent du même calcul, donc proposé ⇔ accepté (règle produit 2026-09-17). */
    private class Propositions(val liste: List<SuggestionTaxon>) {
        /** (clé normalisée, proposition), calculé UNE fois : l'écran s'en sert pour filtrer la
         *  liste déroulante, la résolution pour retrouver le taxon : normaliser des dizaines de
         *  milliers de noms coûte cher, une seule fois suffit (terrain 2026-09-17). */
        val normalisees: List<Pair<String, SuggestionTaxon>> =
            liste.map { TaxRefCache.normaliser(TaxRefCache.nettoyerSuffixeArticle(it.nom)) to it }

        val index: Map<String, SuggestionTaxon> = LinkedHashMap<String, SuggestionTaxon>().apply {
            // La liste est déjà ordonnée « nom usuel d'abord », les noms français avant les noms
            // scientifiques : le premier arrivé gagne la clé, donc taper un nom partagé par deux
            // taxons désigne le même que la 1ʳᵉ ligne.
            for ((cle, s) in normalisees) if (cle !in this) put(cle, s)
        }

        /** Les noms scientifiques que l'[index] donne à un autre taxon, dont c'est un nom français :
         *  « Arion » est un papillon et un genre de limaces. L'interrupteur « Nom scientifique » les
         *  fait passer devant, comme dans la liste. */
        val latinsMasques: Map<String, SuggestionTaxon> by lazy {
            HashMap<String, SuggestionTaxon>().apply {
                for ((cle, s) in normalisees) if (s.latin && index[cle]?.latin == false && cle !in this) put(cle, s)
            }
        }

        /** Les mêmes, réduites à leurs sons, pour la dictée : calculé à la première dictée du
         *  périmètre seulement. */
        val phonetique: IndexPhonetique by lazy { IndexPhonetique(liste) }
    }

    /** (groupe, liste, version du cache) → propositions. Les DERNIÈRES configurations sont gardées —
     *  revenir au groupe précédent est alors instantané, là où un mémo à une seule entrée refaisait
     *  tout le calcul à chaque aller-retour. Le numéro de version du cache est dans la clé : une
     *  synchro ou un vidage les périme. LRU de 4 entrées, tenue à la main (l'ordre d'accès de
     *  LinkedHashMap est propre à la JVM). */
    private val memPropositions = LinkedHashMap<List<Any?>, Propositions>()
    private val verrouPropositions = SynchronizedObject()

    private fun propositions(taxon: Taxon?, idListeFiltre: Int?): Propositions {
        val cle = listOf(taxon?.name, idListeFiltre, taxRef.versionDonnees)
        // Verrou : l'écran (reconstruction de la liste) et la frappe (résolution) demandent la
        // même configuration en parallèle — sans lui, le calcul serait fait deux fois.
        synchronized(verrouPropositions) {
            // Une entrée lue redevient la plus récente.
            memPropositions.remove(cle)?.let { memPropositions[cle] = it; return it }
            return Propositions(calculerSuggestions(taxon, idListeFiltre))
                .also {
                    memPropositions[cle] = it
                    while (memPropositions.size > 4) memPropositions.remove(memPropositions.keys.first())
                }
        }
    }

    /**
     * Résout un nom SAISI, français ou scientifique, dans le périmètre exact des propositions — groupe
     * ([taxon], null : toutes les espèces) ET liste configurée. Proposé ⇔ accepté : les deux ensembles
     * sont le même (terrain 2026-09-17). [scientifique] : un nom scientifique passe avant le même nom
     * français d'un autre taxon.
     */
    fun resoudreDansPropositions(
        nom: String,
        taxon: Taxon?,
        idListeFiltre: Int?,
        scientifique: Boolean = false,
    ): SuggestionTaxon? {
        val p = propositions(taxon, idListeFiltre)
        for (cle in taxRef.variantesCle(nom)) {
            if (scientifique) p.latinsMasques[cle]?.let { return it }
            p.index[cle]?.let { return it }
        }
        return null
    }

    /** Résolution par le SON dans les propositions du périmètre (chemin vocal), à [tolerance] sons
     *  près ; deux taxons aussi proches l'un que l'autre : rien. */
    fun resoudreParLeSon(
        nom: String,
        taxon: Taxon?,
        idListeFiltre: Int?,
        tolerance: Int,
    ): SuggestionTaxon? = propositions(taxon, idListeFiltre).phonetique.memeSon(nom, tolerance)

    /** Les propositions du périmètre qui ressemblent le plus à une dictée que la résolution n'a pas
     *  reconnue ([hypotheses] de la reconnaissance), à montrer à la place du texte entendu. */
    fun candidatsVocaux(
        hypotheses: List<String>,
        taxon: Taxon?,
        idListeFiltre: Int?,
    ): List<SuggestionTaxon> = propositions(taxon, idListeFiltre).phonetique.candidats(hypotheses)

    /** Propositions d'un périmètre AVEC leurs clés de recherche déjà normalisées — à donner tel
     *  quel à l'adapter d'autocomplétion, qui n'a donc plus rien à recalculer. */
    fun getPropositionsNormalisees(
        taxon: Taxon?,
        idListeFiltre: Int? = null,
    ): Pair<List<SuggestionTaxon>, List<Pair<String, SuggestionTaxon>>> =
        propositions(taxon, idListeFiltre).let { it.liste to it.normalisees }

    /** Les cd_nom effectivement PROPOSÉS dans ce périmètre. */
    fun cdNomsProposes(taxon: Taxon?, idListeFiltre: Int?): Set<Int> =
        propositions(taxon, idListeFiltre).liste.mapTo(HashSet()) { it.cdNom }

    fun getSuggestionsTaxon(
        taxon: Taxon?,
        idListeFiltre: Int? = null,
    ): List<SuggestionTaxon> = propositions(taxon, idListeFiltre).liste

    private fun calculerSuggestions(
        taxon: Taxon?,
        idListeFiltre: Int? = null,
    ): List<SuggestionTaxon> {
        val groupes2 = taxRef.tousLesGroupes()
        val groupes1 = taxRef.tousLesGroupes1()
        val regnes   = taxRef.tousLesRegnes()

        // Avec une entrée par clé (alignement iOS), les noms français pour un cd_nom donné
        // sont dispersés sur plusieurs clés du cache : on passe par les helpers cdNom →
        // (sciNom, listeNomsFr) pour reconstruire les suggestions sans dupliquer le scan.
        val parCdNom = taxRef.entreesParCdNom()
        val vernsParCdNom = taxRef.vernsParCdNom()
        // Cache du set d'appartenance à la liste configurée (vide si pas de filtre).
        // Tous les `suggestionsPour` filtreront via cet ensemble — c'est ce qui rend
        // l'autocomplete fidèle à la liste sélectionnée même avec un cache exhaustif.
        val cdNomsDansListe: Set<Int>? = idListeFiltre?.let { taxRef.cdNomsDansListe(it) }

        fun suggestionsPour(cdNomsBrut: Collection<Int>): List<SuggestionTaxon> {
            val cdNoms = if (cdNomsDansListe == null) cdNomsBrut
                         else cdNomsBrut.filter { it in cdNomsDansListe }
            // Les noms français, puis les noms scientifiques, dans le même champ (ticket n° 4) : un taxon
            // sans nom français se trouve sans rien basculer.
            //
            // Un nom porté par PLUSIEURS taxons du périmètre donne PLUSIEURS propositions — une
            // par taxon — au lieu d'une seule tranchée par une heuristique : le nom scientifique
            // affiché sous le nom français rend le choix explicite (« Bousier rhinocéros /
            // Copris lunaris » et « Bousier rhinocéros / Odonteus armiger »). Les lignes d'un
            // même nom sont ordonnées par usage : rang du nom dans sa liste vernaculaire (ordre
            // de préférence TaxRef), puis plus petit cd_nom — le nom usuel d'abord.
            val lignes = ArrayList<Triple<String, Int, Int>>() // (nom, rang, cd_nom)
            for (cd in cdNoms) {
                vernsParCdNom[cd]?.forEachIndexed { rang, nom -> lignes.add(Triple(nom, rang, cd)) }
            }
            val francais = lignes.asSequence()
                .distinctBy { it.first to it.third }
                .sortedWith(compareBy({ it.first }, { it.second }, { it.third }))
                .map { (nom, _, cd) -> SuggestionTaxon(nom, cd, parCdNom[cd]?.sciNom) }
                .toList()
            // Une ligne par TAXON, pas par nom : deux taxons homonymes (un genre d'insecte et un genre
            // de plante portent « Solenopsis ») sont deux propositions distinctes, départagées à l'œil
            // par le nom français affiché en dessous. Un taxon dont un nom français EST le nom
            // scientifique n'a que la ligne française.
            val latins = cdNoms.asSequence()
                .mapNotNull { cd ->
                    val s = parCdNom[cd]?.sciNom?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    val verns = vernsParCdNom[cd].orEmpty()
                    if (verns.any { it.equals(s, ignoreCase = true) }) null
                    else SuggestionTaxon(s, cd, verns.firstOrNull(), latin = true)
                }
                .distinct()
                .sortedWith(compareBy({ it.nom }, { it.cdNom }))
                .toList()
            return francais + latins
        }

        // Toutes espèces (ticket n° 4) : les taxons de tous les groupes de la palette, dont chacun donne
        // son groupe à l'espèce choisie ([TaxRefCache.groupeDe]). Sans index, la palette est vide aussi.
        if (taxon == null) {
            return suggestionsPour(Taxon.entries.flatMapTo(HashSet()) { taxRef.indexParTaxon(it).orEmpty() })
        }

        // Fast-path : index pré-calculé Taxon → cdNoms (construit lors de la synchro).
        val index = taxRef.indexParTaxon(taxon)
        if (!index.isNullOrEmpty()) {
            val res = suggestionsPour(index)
            if (res.isNotEmpty()) return res
        }

        fun filtrerParGroup2(ensemble: Set<String>): List<SuggestionTaxon> {
            val cdNoms = HashSet<Int>()
            for ((cdStr, g2) in groupes2) if (g2 in ensemble) cdStr.toIntOrNull()?.let(cdNoms::add)
            return suggestionsPour(cdNoms)
        }

        // Cache de groupes non disponible (pas encore synchronisé) → aucune suggestion :
        // l'autocomplétion repose entièrement sur le cache TaxRef téléchargé du serveur.
        if (groupes2.isEmpty()) return emptyList()

        return when (taxon) {
            // Flore : group2_inpn botanique (Angiospermes, Trachéophytes, Mousses, Lichens…) —
            // critère principal, identique iOS. Complété par group1_inpn (Phanérogames,
            // Ptéridophytes, Bryophytes) et regne=Plantae quand ils sont disponibles.
            Taxon.PLANTE -> {
                val cdNoms = HashSet<Int>()
                for ((cdStr, g2) in groupes2) if (g2 in NomenclatureCache.GROUPES_BOTANIQUES) cdStr.toIntOrNull()?.let(cdNoms::add)
                for ((cdStr, g1) in groupes1) if (g1 in NomenclatureCache.GROUPES1_FLORE) cdStr.toIntOrNull()?.let(cdNoms::add)
                for ((cdStr, r) in regnes) if (r == "Plantae") cdStr.toIntOrNull()?.let(cdNoms::add)
                if (cdNoms.isNotEmpty()) return suggestionsPour(cdNoms)
                filtrerParGroup2(nomenclatures.groupesBotaniquesConnus())
            }

            // Insectes : group2_inpn = 'Insectes'
            Taxon.INSECTE -> filtrerParGroup2(setOf("Insectes"))

            // Fonge : règne = 'Fungi'
            Taxon.FONGE -> {
                // Même périmètre que l'index construit à la synchro : règne Fungi + myxomycètes,
                // que TaxRef range en Protozoa (décision produit 2026-09-18).
                val cdNoms = HashSet<Int>()
                for ((cdStr, r) in regnes) if (r == "Fungi") cdStr.toIntOrNull()?.let(cdNoms::add)
                for ((cdStr, g) in groupes1) if (g == "Myxomycètes") cdStr.toIntOrNull()?.let(cdNoms::add)
                if (cdNoms.isNotEmpty()) return suggestionsPour(cdNoms)
                filtrerParGroup2(NomenclatureCache.GROUPES_FONGE)
            }

            // Poissons : group2_inpn = 'Poissons' (priorité), fallback group1 ou ensemble v16/v17
            Taxon.POISSON -> {
                val parG2 = filtrerParGroup2(setOf("Poissons"))
                if (parG2.isNotEmpty()) return parG2
                if (groupes1.isNotEmpty()) {
                    val cdNoms = HashSet<Int>()
                    for ((cdStr, g1) in groupes1) if (g1 == "Poissons") cdStr.toIntOrNull()?.let(cdNoms::add)
                    if (cdNoms.isNotEmpty()) return suggestionsPour(cdNoms)
                }
                filtrerParGroup2(NomenclatureCache.GROUP2_POISSONS)
            }

            // Mollusques : group1_inpn = 'Mollusques'
            Taxon.MOLLUSQUE -> {
                val cdNoms = HashSet<Int>()
                for ((cdStr, g1) in groupes1) if (g1 == "Mollusques") cdStr.toIntOrNull()?.let(cdNoms::add)
                suggestionsPour(cdNoms)
            }

            // Autres invertébrés : règne = 'Animalia' AND group2 NOT IN vertébrés + insectes + poissons
            //                     AND group1 != 'Mollusques'
            Taxon.INVERTEBRES -> {
                val exclusG2 = setOf("Oiseaux", "Mammifères", "Reptiles", "Amphibiens", "Insectes", "Poissons")
                val cdNoms = HashSet<Int>()
                if (regnes.isNotEmpty()) {
                    for ((cdStr, r) in regnes) {
                        if (r != "Animalia") continue
                        val g2 = groupes2[cdStr] ?: ""
                        if (g2 in exclusG2) continue
                        if ((groupes1[cdStr] ?: "") == "Mollusques") continue
                        cdStr.toIntOrNull()?.let(cdNoms::add)
                    }
                } else {
                    val exclusFallback = exclusG2 + NomenclatureCache.GROUP2_POISSONS +
                        NomenclatureCache.GROUPES_BOTANIQUES + NomenclatureCache.GROUPES_FONGE
                    for ((cdStr, g2) in groupes2) {
                        if (g2 in exclusFallback) continue
                        if ((groupes1[cdStr] ?: "") == "Mollusques") continue
                        cdStr.toIntOrNull()?.let(cdNoms::add)
                    }
                }
                suggestionsPour(cdNoms)
            }

            else -> {
                val groupeCible = when (taxon) {
                    Taxon.MAMMIFERE -> "Mammifères"
                    Taxon.REPTILE   -> "Reptiles"
                    Taxon.BATRACIEN -> "Amphibiens"
                    else            -> "Oiseaux"
                }
                filtrerParGroup2(setOf(groupeCible))
            }
        }
    }
}
