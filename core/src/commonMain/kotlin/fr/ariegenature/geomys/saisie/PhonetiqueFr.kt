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

// Porté de GeoMys-IOS (Util/PhonetiqueFr.swift). Ajouts : « œ » et « æ » dépliés en deux lettres
// (« bœuf » s'entend comme la dictée l'écrit, « boeuf »), et « ç » lu « s » avant que la
// normalisation n'en fasse un « c » dur.

package fr.ariegenature.geomys.saisie

import fr.ariegenature.geomys.store.TaxRefCache

/**
 * Clé PHONÉTIQUE française d'un nom d'espèce : ce que l'oreille en retient, l'orthographe en moins.
 *
 * La dictée rend ce qu'elle a entendu, pas le nom du taxon : « Pic épeiche » revient en « pic et
 * pêche », « Pouillot véloce » en « pouillot vélos ». Orthographes différentes, mêmes sons : une
 * comparaison lettre à lettre les rate, une comparaison de sons les réunit.
 *
 * Ce n'est pas une transcription savante (ni alphabet phonétique, ni liaisons, ni nasales) : c'est une
 * réduction grossière mais stable, appliquée des deux côtés de la comparaison. Deux taxons qu'elle
 * confondrait ne sont jamais départagés au hasard : la résolution les écarte (garde d'ambiguïté).
 */
object PhonetiqueFr {

    /** Clé d'un nom entier : chaque mot réduit à ses sons, puis collés. « Rouge-gorge » et « rouge
     *  gorge » donnent la même clé, comme « pic épeiche » et « pic et pêche ». */
    fun cle(texte: String): String = cleDe(sons(texte))

    /** Les sons de chaque mot de [texte], d'où sortent sa clé ([cleDe]) et ses mots significatifs
     *  ([significatifs]) sans le découper deux fois. */
    fun sons(texte: String): List<String> = decouper(texte).map { son(it) }

    fun cleDe(sons: List<String>): String = sons.joinToString("")

    fun significatifs(sons: List<String>): List<String> = sons.filter { it.length >= 2 }

    /** Sons des mots qui PORTENT le nom (deux sons au moins) : « pic » dans « Pic épeiche ». Les
     *  miettes (« et », « à ») n'y sont pas : elles rapprocheraient n'importe quoi de n'importe quoi. */
    fun motsSignificatifs(texte: String): List<String> = significatifs(sons(texte))

    /** Réduction d'UN mot (minuscules, sans accents) à ses sons. Les règles sont lues de gauche à
     *  droite, chacune consommant ce qu'elle reconnaît, jamais ce qu'elle vient de produire : le « x »
     *  qui note le son « ch » ne repasse pas pour la lettre x. */
    fun son(mot: String): String {
        if (mot.isEmpty()) return ""
        val sortie = StringBuilder(mot.length)
        // Le dernier « e » écrit s'entend (accentué, ou devant une consonne finale muette autre que
        // la marque du pluriel) : il n'est pas un « e » muet de fin de mot.
        var eFinalSonore = false
        var i = 0
        while (i < mot.length) {
            val c = mot[i]
            val suivant = mot.getOrNull(i + 1)
            val suivant2 = mot.getOrNull(i + 2)
            // Consonne finale muette : « bruant » s'entend « bruan », « vélos » « vélo ». C'est ce qui
            // réunit ce que la dictée écrit autrement (« bruand », « vélauce »…).
            if (i == mot.lastIndex && c in FINALES_MUETTES) {
                // « Martinet », « pied », « nez » : le « e » s'entend. « Mésanges » : il reste muet.
                if (c in "tdz" && i > 0 && mot[i - 1] == 'e') eFinalSonore = true
                break
            }
            // « -ier » en fin de mot s'entend « ié » : « Épervier », « Pluvier », « Verdier ».
            if (c == 'e' && suivant == 'r' && i + 1 == mot.lastIndex && i > 1 && mot[i - 1] == 'i') {
                sortie.append('e')
                eFinalSonore = true
                break
            }
            eFinalSonore = c == E_ACCENTUE
            when (c) {
                'a' -> when (suivant) {
                    'u' -> { sortie.append('o'); i += 2 }
                    'i', 'y' -> { sortie.append('e'); i += 2 }
                    else -> { sortie.append('a'); i += 1 }
                }
                'e' -> when {
                    suivant == 'a' && suivant2 == 'u' -> { sortie.append('o'); i += 3 }
                    suivant == 'i' || suivant == 'y' || suivant == 'u' -> { sortie.append('e'); i += 2 }
                    else -> { sortie.append('e'); i += 1 }
                }
                'o' -> when {
                    suivant == 'u' -> { sortie.append('u'); i += 2 }
                    suivant == 'i' -> { sortie.append("wa"); i += 2 }
                    suivant == 'e' && suivant2 == 'u' -> { sortie.append('e'); i += 3 }
                    else -> { sortie.append('o'); i += 1 }
                }
                E_ACCENTUE -> { sortie.append('e'); i += 1 }
                'y' -> { sortie.append('i'); i += 1 }
                // « ch » note un son à lui seul (ici « x ») ; « ce/ci/cy » siffle, le reste claque.
                'c' -> when {
                    suivant == 'h' -> { sortie.append('x'); i += 2 }
                    suivant != null && suivant in VOYELLES_DOUCES -> { sortie.append('s'); i += 1 }
                    suivant == 'k' -> { sortie.append('k'); i += 2 }
                    else -> { sortie.append('k'); i += 1 }
                }
                'p' -> if (suivant == 'h') { sortie.append('f'); i += 2 } else { sortie.append('p'); i += 1 }
                'q' -> if (suivant == 'u') { sortie.append('k'); i += 2 } else { sortie.append('k'); i += 1 }
                'g' -> when {
                    suivant == 'n' -> { sortie.append('n'); i += 2 }
                    suivant == 'u' && suivant2 != null && suivant2 in VOYELLES_DOUCES -> { sortie.append('g'); i += 2 }
                    suivant != null && suivant in VOYELLES_DOUCES -> { sortie.append('j'); i += 1 }
                    else -> { sortie.append('g'); i += 1 }
                }
                // Entre deux voyelles, le « s » s'entend « z » : « mésange », « mézange ».
                's' -> {
                    val entreVoyelles = i > 0 && mot[i - 1] in VOYELLES && suivant != null && suivant in VOYELLES
                    sortie.append(if (entreVoyelles) 'z' else 's')
                    i += 1
                }
                'x' -> { sortie.append("ks"); i += 1 }
                'w' -> { sortie.append('v'); i += 1 }
                'h' -> i += 1 // muet : « ch » et « ph » ont déjà été lus
                else -> { sortie.append(c); i += 1 }
            }
        }
        // « e » final muet : « pêche » s'entend « pèch ». Un « e » accentué, lui, s'entend : « huppé »,
        // « cendré », « signé » (constat du 15 novembre 2026 : « sera signé » pour « Serin cini »).
        if (sortie.length > 1 && sortie.last() == 'e' && !eFinalSonore) sortie.setLength(sortie.length - 1)
        return sansDoublons(sortie)
    }

    /** Un « e » accentué, marqué avant que la normalisation n'efface son accent : il s'entend toujours. */
    private const val E_ACCENTUE = 'ə'
    private const val VOYELLES = "aeiouyə"
    private const val VOYELLES_DOUCES = "eiyə"

    /** Consonnes muettes en fin de mot français ; « r », « f », « l » et « c », eux, s'entendent
     *  (« Pic », « Martinet noir »). */
    private const val FINALES_MUETTES = "stdxzpg"

    /** Mots du nom, sans accents ni ponctuation (le suffixe d'article de l'INPN retiré). Caractère par
     *  caractère : les expressions régulières, recompilées pour chacun des 130 000 noms de « Toutes
     *  espèces », demandaient 20 secondes à la première dictée sur un Galaxy S22. */
    private fun decouper(texte: String): List<String> {
        val nom = TaxRefCache.nettoyerSuffixeArticle(texte)
        val brut = StringBuilder(nom.length + 2)
        for (c in nom) when (c) {
            'œ', 'Œ' -> brut.append("oe")
            'æ', 'Æ' -> brut.append("ae")
            'ç', 'Ç' -> brut.append('s')
            'é', 'è', 'ê', 'ë', 'É', 'È', 'Ê', 'Ë' -> brut.append(E_ACCENTUE)
            else -> brut.append(c)
        }
        return motsDe(TaxRefCache.normaliser(brut.toString()))
    }

    /** Un son répété ne s'entend qu'une fois : « bécasse » s'entend « békas ». */
    private fun sansDoublons(sons: CharSequence): String {
        val out = StringBuilder(sons.length)
        for (s in sons) if (out.isEmpty() || out.last() != s) out.append(s)
        return out.toString()
    }
}

/** Les mots de [texte] : ses suites de lettres et de chiffres. */
internal fun motsDe(texte: String): List<String> {
    val mots = ArrayList<String>()
    var i = 0
    while (i < texte.length) {
        val mot = motDepuis(texte, i) ?: break
        mots.add(texte.substring(mot.first, mot.last + 1))
        i = mot.last + 1
    }
    return mots
}

/** Le premier mot de [texte] à partir de [debut], null s'il n'y en a plus. */
internal fun motDepuis(texte: String, debut: Int = 0): IntRange? {
    var i = debut
    while (i < texte.length && !estDansUnMot(texte[i])) i++
    if (i == texte.length) return null
    var fin = i
    while (fin + 1 < texte.length && estDansUnMot(texte[fin + 1])) fin++
    return i..fin
}

private fun estDansUnMot(c: Char): Boolean = c.isLetterOrDigit() ||
    // « ² », « ½ », « Ⅳ » : des nombres aussi (\p{N}).
    c.code > 127 && (c.category == CharCategory.OTHER_NUMBER || c.category == CharCategory.LETTER_NUMBER)
