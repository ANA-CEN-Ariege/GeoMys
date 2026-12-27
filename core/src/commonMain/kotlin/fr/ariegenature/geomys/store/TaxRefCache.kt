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

// Porté de GeoMys-Android @ cdd5196 (app/src/main/java/fr/ariegenature/geomys/store/TaxRefCache.kt).
// La logique (résolution par groupe et par liste, recherche vocale, index) est reprise telle quelle.
// Changent : l'objet devient une classe (dossier et réglages injectés) ; Gson laisse la place à
// kotlinx.serialization (même format de fichiers, cache principal lu et écrit en flux) ; java.io
// à okio et FichierAtomique ; les SharedPreferences à multiplatform-settings ; synchronized aux
// verrous d'atomicfu. Retirés : le désérialiseur des anciens formats et la purge des anciennes
// préférences : les versions de GeoMys-Android que GeoMys remplace écrivent déjà le format courant,
// relu sur place (filesDir/taxref).

package fr.ariegenature.geomys.store

import com.russhwolf.settings.Settings
import fr.ariegenature.geomys.journal.Journal
import fr.ariegenature.geomys.model.Taxon
import fr.ariegenature.geomys.plateforme.exclureDesSauvegardes
import fr.ariegenature.geomys.store.io.FichierAtomique
import fr.ariegenature.geomys.store.io.JSON_STOCKAGE
import kotlin.concurrent.Volatile
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.okio.encodeToBufferedSink
import okio.FileSystem
import okio.Path
import okio.SYSTEM

// Une seule entrée par clé du cache (clé = nom normalisé) — aligné sur iOS.
// `nomFrOriginal` = le nom français spécifique correspondant à CETTE clé (avec
// accents préservés). Null quand la clé est un nom scientifique.
@Serializable
data class TaxRefEntry(
    val cdNom: Int,
    val sciNom: String,
    val nomFrOriginal: String? = null
)

/** Une proposition d'autocomplétion d'espèce : le nom AFFICHÉ, le `cd_nom` qu'il désigne, et le
 *  nom montré juste en dessous (nom scientifique sous un nom français, premier nom français sous un
 *  nom scientifique). [latin] : le nom affiché est le nom scientifique.
 *
 *  Le nom seul ne suffit pas (audit 2026-09-17, C2) : deux taxons du même périmètre peuvent le
 *  porter, et le cache ne garde qu'un taxon par clé. Re-résoudre le texte après le clic rendait
 *  alors un AUTRE taxon que celui proposé — « Bousier rhinocéros » (*Copris lunaris*) enregistrait
 *  *Odonteus armiger*. La suggestion transporte donc son cd_nom jusqu'à l'enregistrement, et son
 *  nom scientifique rend le choix lisible quand deux taxons partagent le même nom français.
 *
 *  [toString] rend le nom principal : c'est lui que l'AutoCompleteTextView recopie dans le champ. */
data class SuggestionTaxon(val nom: String, val cdNom: Int, val secondaire: String? = null, val latin: Boolean = false) {
    override fun toString(): String = nom
}

/** Le référentiel TaxRef local : un cache par nom normalisé et ses index annexes, dans [dir]
 *  (`filesDir/taxref` sous Android), plus quelques réglages dans [prefs] (`taxref_cache`). L'appli
 *  en crée une seule instance. L'API reste synchrone, comme sous Android : la saisie l'interroge
 *  à chaque frappe ; le premier chargement depuis le disque est à préchauffer hors du fil de
 *  l'interface. */
@OptIn(ExperimentalSerializationApi::class)
class TaxRefCache(
    private val dir: Path,
    private val prefs: Settings,
    private val systeme: FileSystem = FileSystem.SYSTEM,
) {
    // Petites clés conservées en SharedPreferences.
    private val KEY_VERSION = "gn_taxref_version_cache"
    private val KEY_COMPTES = "gn_taxref_comptes_v1"
    private val KEY_LISTE_SYNC = "gn_taxref_liste_sync"
    private val KEY_LISTES_SYNC = "gn_taxref_listes_sync_v1"
    // Listes dont le téléchargement n'est pas allé à son terme lors de la dernière synchro. Leur
    // contenu partiel EST conservé (mieux que rien), mais le cache ne peut pas être considéré
    // comme fiable : la saisie refuserait des taxons pourtant valides, en accusant l'utilisateur.
    private val KEY_LISTES_INCOMPLETES = "gn_taxref_listes_incompletes_v1"
    // Format du cache écrit par la dernière synchro de TaxRef (cf. VERSION_FORMAT).
    private val KEY_FORMAT = "gn_taxref_format"

    // Gros fichiers stockés sur disque dans filesDir/taxref/.
    // SharedPreferences (XML lu/écrit en bloc) tronque ou échoue silencieusement
    // au-delà de ~1 Mo — un cache TaxRef complet (15k+ entrées) dépasse facilement.
    private val FILE_CACHE = "cache_v3.json"
    private val FILE_GROUPES = "groupes_v1.json"
    private val FILE_GROUPES1 = "groupes1_v1.json"
    private val FILE_REGNES = "regnes_v1.json"
    private val FILE_GROUPES3 = "groupes3_v1.json"
    private val FILE_INDEX_TAXON = "index_taxon_v1.json"
    private val FILE_LISTES = "listes_v1.json"
    // Index COMPLET cd_nom → noms français, construit à la synchro. Indispensable car le cache
    // principal est indexé par NOM : quand plusieurs cd_nom partagent un nom vernaculaire, leurs
    // clés entrent en collision et tous sauf un perdent l'association. Cet index, lui, est sans perte.
    private val FILE_VERNS = "verns_v1.json"
    // Index COMPLET cd_nom → nom scientifique, construit à la synchro. Même raison d'être que
    // [FILE_VERNS] côté noms français : le cache principal étant indexé par NOM, un taxon dont le
    // nom scientifique est déjà pris par un autre (homonymie inter-règnes comme le genre *Pieris*,
    // papillon ET plante ; ou deux cd_nom TaxRef pour un même lb_nom) n'y a AUCUNE entrée et
    // devient invisible partout. Cet index, lui, est sans perte.
    private val FILE_SCI = "sci_v1.json"
    // Index cd_nom → `nom_valide` de TAXREF, que le formulaire du web montre sous le taxon choisi
    // (« TAXREF - Nom valide », form_fields.display_nom_valide).
    private val FILE_NOMS_VALIDES = "noms_valides_v1.json"

    @Volatile private var mem: Map<String, TaxRefEntry>? = null
    // Verrou process-wide sérialisant les lire-modifier-écrire du cache principal (charger / set /
    // ajouter / sauvegarder) : une résolution en ligne (`set`, sur IO) peut courir en parallèle
    // d'une synchro (`remplacerTout`, IO) → sans lock, lost-update et divergence mem↔disque.
    private val verrou = SynchronizedObject()
    @Volatile private var memGroupes: Map<String, String>? = null
    @Volatile private var memGroupes1: Map<String, String>? = null
    @Volatile private var memRegnes: Map<String, String>? = null
    @Volatile private var memGroupes3: Map<String, String>? = null
    @Volatile private var memIndexTaxon: Map<String, List<Int>>? = null
    @Volatile private var memListes: Map<String, List<Int>>? = null
    @Volatile private var memEntreesParCdNom: Map<Int, TaxRefEntry>? = null
    @Volatile private var memVernsParCdNom: Map<Int, List<String>>? = null
    @Volatile private var memSciParCdNom: Map<Int, String>? = null
    @Volatile private var memNomsValides: Map<Int, String>? = null

    /** Incrémenté à chaque écriture du cache ou de ses index. Sert aux mémos EXTERNES
     *  (TaxRefLocal) qui dérivent du cache et doivent tomber avec lui. */
    @Volatile private var version = 0
    val versionDonnees: Int get() = version
    // Memoization du dernier filtre par id_liste demandé — la saisie reste sur la même
    // liste pendant toute une session, recalculer à chaque suggestion serait gâché.
    @Volatile private var memCdNomsDansListe: Pair<Int, Set<Int>>? = null
    // Listes de suggestions (clés normalisées) servant l'autocomplete taxon. Memoizées
    // pour ne pas re-matérialiser 15-50k entrées à chaque rendu d'un champ TAXON (audit B5).
    @Volatile private var memTousLesNoms: List<String>? = null
    @Volatile private var memNomsParListe: Pair<Int, List<String>>? = null
    // Index de RESOLUTION restreint a une liste taxonomique (module Suivis) : cle normalisee →
    // taxon. Memoize comme les suggestions — un formulaire reste sur la liste de son protocole.
    @Volatile private var memIndexResolutionListe: Pair<Int, Map<String, TaxRefEntry>>? = null

    init {
        // Retéléchargeable : hors des sauvegardes, comme le dossier taxref sous Android.
        systeme.createDirectories(dir)
        exclureDesSauvegardes(dir)
    }

    private fun fichier(nom: String): Path = dir / nom

    private fun lireFichier(nom: String): String? = try {
        val f = fichier(nom)
        if (systeme.exists(f)) systeme.read(f) { readUtf8() } else null
    } catch (_: Exception) { null }

    /** Écrit un index annexe et REND COMPTE de son échec — même contrat que [ecrireCacheStream]
     *  pour le cache principal. L'échec était avalé en silence : la synchro se déclarait réussie
     *  et l'application partait en mode dégradé sans aucun signal, alors qu'un index manquant se
     *  paie cher (appartenance aux listes absente ⇒ tous les taxons refusés en monitoring, index
     *  vernaculaire absent ⇒ mode « noms français » vide). Audit 2026-09-18, T8. */
    private fun ecrireFichier(nom: String, contenu: String): Boolean =
        FichierAtomique(systeme, fichier(nom), TAG).ecrire(contenu)

    /**
     * Résolution d'un nom RESTREINTE À UN GROUPE de taxons (oiseaux, mammifères…).
     *
     * Le cache principal est indexé par nom et ne garde qu'UNE entrée par clé : quand deux taxons
     * partagent un nom vernaculaire, l'autre devient inatteignable par ce nom. Cas réel du terrain
     * (2026-09-16) : « gobemouche gris » est le nom usuel de *Muscicapa striata* (4319, l'oiseau)
     * ET le quatrième nom de *Menemerus bivittatus* (2080, une araignée sauteuse) ; la clé pointait
     * sur l'araignée, et saisir « gobemouche gris » dans le groupe OISEAUX en attachait le cd_nom.
     *
     * Filtrer ne suffisait donc pas : un filtre ne sait que REJETER l'intrus, jamais RETROUVER le
     * bon. Ici, si l'entrée globale n'appartient pas au groupe, on cherche parmi les cd_nom DU
     * GROUPE celui qui porte ce nom — l'information existe déjà dans l'index vernaculaire, elle
     * n'était simplement pas consultée à la résolution.
     *
     * Le parcours porte sur le groupe (quelques centaines de cd_nom pour les vertébrés), et
     * seulement quand l'entrée globale est hors groupe — donc jamais sur le chemin nominal.
     */
    fun get(nom: String, cdNomsAutorises: Set<Int>?): TaxRefEntry? {
        val globale = get(nom)
        if (cdNomsAutorises == null || globale == null || globale.cdNom in cdNomsAutorises) return globale
        val cle = normaliser(nettoyerSuffixeArticle(nom))
        if (cle.isEmpty()) return globale
        val verns = vernsParCdNom()
        val parCdNom = entreesParCdNom()
        // DÉPARTAGE STABLE quand plusieurs taxons du groupe portent le nom (audit 2026-09-17,
        // C4) : rendre « le premier du Set » laissait décider l'ordre de hachage d'un HashSet.
        // Même critère qu'à la synchro (GeoNatureSync.meilleurCandidatVernaculaire) : le nom
        // SCIENTIFIQUE prime (rang -1, désignation univoque), puis le RANG du nom vernaculaire
        // (TaxRef énumère nom_vern par ordre de préférence), puis le plus petit cd_nom.
        var meilleurCd = -1
        var meilleurRang = Int.MAX_VALUE
        var meilleurNomFr: String? = null
        for (cd in cdNomsAutorises) {
            if (cd !in parCdNom) continue
            val rangVern = verns[cd].orEmpty()
                .indexOfFirst { normaliser(nettoyerSuffixeArticle(it)) == cle }
            val rang = when {
                parCdNom[cd]?.sciNom?.let { normaliser(it) == cle } == true -> -1
                rangVern >= 0 -> rangVern
                else -> continue
            }
            if (rang < meilleurRang || (rang == meilleurRang && cd < meilleurCd)) {
                meilleurRang = rang
                meilleurCd = cd
                meilleurNomFr = verns[cd].orEmpty().getOrNull(rangVern)
            }
        }
        if (meilleurCd > 0) {
            val e = parCdNom[meilleurCd]!!
            // Le nom AFFICHÉ reste celui que l'utilisateur a choisi, pas le nom principal du
            // taxon retrouvé : il a tapé « gobemouche gris », il doit lire « gobemouche gris ».
            return TaxRefEntry(e.cdNom, e.sciNom, meilleurNomFr ?: e.nomFrOriginal)
        }
        // Aucun taxon du groupe ne porte ce nom : on rend l'entrée globale telle quelle, à charge
        // pour l'appelant de la rejeter (c'est ce que fait TaxRefService via appartientAuGroupe).
        return globale
    }

    fun get(nom: String): TaxRefEntry? {
        val cache = charger()
        for (cle in variantesCle(nom)) cache[cle]?.let { return it }
        return null
    }

    /** Toutes les écritures d'un nom acceptées à la LECTURE, dans l'ordre d'essai : clé brute,
     *  clé sans suffixe d'article, puis — pour chacune — espaces multiples repliés, tiret ↔
     *  espace, et suppression totale des séparateurs (« rouge gorge » → « rougegorge », pour
     *  matcher les noms INPN écrits en un mot). La clé canonique écrite à la synchro n'est PAS
     *  modifiée : aucun rechargement requis, ces variantes marchent sur les caches existants.
     *  Factorisé pour que [get] et [getDansListe] acceptent EXACTEMENT les mêmes écritures. */
    internal fun variantesCle(nom: String): Set<String> {
        val base = normaliser(nom)
        val sansArticle = normaliser(nettoyerSuffixeArticle(nom))
        val res = linkedSetOf(base, sansArticle)
        for (b in linkedSetOf(base, sansArticle)) {
            val collapse = b.replace(Regex("\\s+"), " ").trim()
            res.add(collapse)
            res.add(collapse.replace(' ', '-'))
            res.add(collapse.replace('-', ' '))
            res.add(collapse.replace(" ", "").replace("-", ""))
        }
        return res
    }

    /**
     * Résolution d'un nom DANS le périmètre d'une liste taxonomique — celle qu'un protocole de
     * monitoring impose à son champ espèce (`id_list_taxonomy`).
     *
     * Pourquoi (audit 2026-09-17, C1) : le champ espèce des formulaires monitoring restreignait
     * ses SUGGESTIONS à la liste du protocole mais résolvait le nom saisi contre le cache ENTIER.
     * Le cache ne gardant qu'un taxon par clé, un nom du protocole capté par un autre taxon
     * partait avec le cd_nom de l'intrus : sur STERF (papillons), « Souci » — *Colias crocea* —
     * rendait *Calendula*, la plante ; « Paon » rendait *Pavo cristatus*, l'oiseau ; sur la liste
     * flore, « Genette » rendait le mammifère. Aucun signal : le champ n'affiche pas le taxon
     * retenu, et ne proteste que sur une résolution NULLE.
     *
     * [idListe] null → résolution globale inchangée. Liste absente du cache (non synchronisée) →
     * repli sur la résolution globale, cohérent avec le repli des suggestions côté formulaire
     * (un champ sans suggestion est inutilisable sur le terrain). Sinon, un nom qui ne désigne
     * aucun taxon de la liste est REFUSÉ (null) : le protocole impose son périmètre.
     */
    fun getDansListe(nom: String, idListe: Int?): TaxRefEntry? {
        if (idListe == null) return get(nom)
        // Liste ABSENTE du cache : aucune proposition n'est faite, donc aucun nom n'est
        // acceptable (décision produit 2026-09-17). Ce cas ne devrait pas se produire — le
        // chargement des données, listes comprises, est exigé avant toute saisie.
        if (listeAbsenteDuCache(idListe)) return null
        val index = indexResolutionListe(idListe)
        // Liste si large qu'elle ne restreint rien (cf. SEUIL_INDEX_LISTE) : résolution globale.
        if (index.isEmpty()) return get(nom)
        for (cle in variantesCle(nom)) index[cle]?.let { return it }
        return null
    }

    /** true quand la liste taxonomique demandée n'est pas du tout en cache : ni proposition ni
     *  résolution possibles — il faut recharger les données. */
    fun listeAbsenteDuCache(idListe: Int): Boolean = cdNomsDansListe(idListe).isEmpty()

    /**
     * Noms PROPOSABLES pour une liste taxonomique : exactement les noms que [getDansListe] sait
     * résoudre dans cette liste, dans leur graphie d'origine (« Souci », pas « souci »).
     *
     * Règle produit (2026-09-17) : dans un champ espèce, **seuls les noms proposés sont
     * acceptés** — et réciproquement, tout nom d'un taxon du protocole doit être proposé. Les
     * suggestions venaient jusqu'ici des CLÉS du cache principal, où un seul taxon garde chaque
     * clé : « Souci » (nom usuel de *Colias crocea*, dans la liste STERF) n'était pas proposé
     * parce que la clé appartient à *Calendula*, la plante. Construites depuis l'index de
     * résolution, les deux listes ne peuvent plus diverger.
     */
    fun nomsProposablesListe(idListe: Int): List<String> {
        // Liste absente du cache : AUCUNE proposition (et la résolution refuse tout de même).
        if (listeAbsenteDuCache(idListe)) return emptyList()
        val propositions = propositionsListe(idListe)
        // Liste si large qu'elle ne restreint rien (cf. SEUIL_INDEX_LISTE) : on garde les clés
        // du cache, que la résolution globale sait toutes retrouver.
        if (propositions.isEmpty()) return nomsSuggestion(idListe)
        return propositions.map { it.nom }.distinct()
    }

    /** Propositions d'un protocole, **porteuses de leur `cd_nom`** et du nom à afficher dessous
     *  (nom scientifique sous un nom français, premier nom français sous un nom scientifique).
     *
     *  Un nom porté par plusieurs taxons de la liste donne UNE LIGNE PAR TAXON : le nom
     *  scientifique affiché rend le choix explicite, au lieu de le trancher par une heuristique.
     *  Vide quand la liste n'est pas exploitable (non synchronisée, ou couvrant tout le
     *  référentiel) — l'appelant retombe alors sur [nomsProposablesListe]. */
    /** Les propositions de TOUT le cache (un champ espèce sans liste, qui cherche dans tout TaxRef
     *  comme le web), porteuses de leur `cd_nom`, comme [propositionsListe]. */
    fun propositionsToutes(): List<SuggestionTaxon> = propositionsDe(entreesParCdNom().keys)

    fun propositionsListe(idListe: Int): List<SuggestionTaxon> {
        if (indexResolutionListe(idListe).isEmpty()) return emptyList()
        return propositionsDe(cdNomsDansListe(idListe))
    }

    private fun propositionsDe(autorises: Collection<Int>): List<SuggestionTaxon> {
        val parCdNom = entreesParCdNom()
        val verns = vernsParCdNom()
        val lignes = ArrayList<SuggestionTaxon>(autorises.size * 2)
        for (cd in autorises) {
            val sci = parCdNom[cd]?.sciNom.orEmpty()
            val vs = verns[cd].orEmpty()
            for (nom in vs) lignes.add(SuggestionTaxon(nom, cd, sci.ifEmpty { null }))
            if (sci.isNotEmpty()) lignes.add(SuggestionTaxon(sci, cd, vs.firstOrNull(), latin = true))
        }
        return lignes.distinctBy { it.nom to it.cdNom }
            .sortedWith(compareBy({ it.nom }, { it.cdNom }))
    }

    /** Taille au-delà de laquelle une liste taxonomique est considérée comme non restrictive
     *  (cf. [indexResolutionListe]). Les listes de protocole réelles font quelques centaines à
     *  quelques milliers de taxons ; seule une liste « toutes espèces » approche ce seuil. */
    private val SEUIL_INDEX_LISTE = 60_000

    /** Index de résolution d'une liste taxonomique : clé normalisée → taxon DE CETTE LISTE.
     *  Construit depuis l'index vernaculaire complet ([vernsParCdNom]) et les noms scientifiques,
     *  donc SANS la perte par collision du cache principal. Départage identique à la synchro :
     *  nom scientifique d'abord, puis rang du nom vernaculaire, puis plus petit cd_nom.
     *  Memoizé pour la dernière liste demandée — un formulaire reste sur celle de son protocole ;
     *  à préchauffer hors du thread principal (le rendu du champ TAXON le fait). */
    fun indexResolutionListe(idListe: Int): Map<String, TaxRefEntry> {
        memIndexResolutionListe?.let { (id, index) -> if (id == idListe) return index }
        val autorises = cdNomsDansListe(idListe)
        // Une « liste » qui couvre tout le référentiel (la 100 de ce serveur : 100 454 taxons sur
        // 100 468) ne restreint rien : lui construire un index dupliquerait le cache entier en
        // mémoire — plusieurs dizaines de Mo sur un téléphone d'entrée de gamme — pour un
        // résultat équivalent à la résolution globale. On rend alors un index VIDE, ce qui fait
        // retomber [getDansListe] sur [get] et [nomsProposablesListe] sur les clés du cache.
        if (autorises.size >= SEUIL_INDEX_LISTE) {
            return emptyMap<String, TaxRefEntry>().also { memIndexResolutionListe = idListe to it }
        }
        val parCdNom = entreesParCdNom()
        val verns = vernsParCdNom()
        // clé → (rang, cd_nom, nom français d'origine)
        val meilleur = HashMap<String, Triple<Int, Int, String?>>()
        fun proposer(cle: String, rang: Int, cd: Int, nomFr: String?) {
            if (cle.isEmpty()) return
            val actuel = meilleur[cle]
            if (actuel == null || rang < actuel.first || (rang == actuel.first && cd < actuel.second)) {
                meilleur[cle] = Triple(rang, cd, nomFr)
            }
        }
        for (cd in autorises) {
            parCdNom[cd]?.sciNom?.takeIf { it.isNotEmpty() }?.let { proposer(normaliser(it), -1, cd, null) }
            verns[cd].orEmpty().forEachIndexed { rang, nom ->
                proposer(normaliser(nettoyerSuffixeArticle(nom)), rang, cd, nom)
            }
        }
        // Un cd_nom de la liste peut n'avoir AUCUNE entrée dans le cache principal (toutes ses
        // clés captées par d'autres taxons) : on le sert quand même, avec un nom scientifique
        // vide plutôt que de le rendre introuvable dans son propre protocole.
        val index = meilleur.mapValues { (_, v) ->
            TaxRefEntry(v.second, parCdNom[v.second]?.sciNom.orEmpty(), v.third)
        }
        return index.also { memIndexResolutionListe = idListe to it }
    }

    // ── Recherche vocale : index par mots (niveau 3) + approché (niveau 2) ─────────────────────
    // Utilisés en dernier recours par TaxRefService.rechercher(avecRechercheEtendue=true), sur le
    // CHEMIN VOCAL uniquement — jamais par l'autocomplétion clavier (perf). Opèrent sur le cache
    // LOCAL (hors-ligne). Objectif : rattraper une transcription approximative sans jamais
    // produire de FAUX POSITIF (un auto-ajout vocal erroné = donnée fausse) → « pas de match »
    // plutôt qu'un match douteux.

    @Volatile private var memIndexMots: Map<String, Set<Int>>? = null

    /** Index inversé mot-normalisé → cd_nom, construit (memoïzé) depuis les clés du cache. Les
     *  clés étant déjà uniques par nom (dédoublonnées au sync, cf. collision cd_nom), un mot
     *  pointe vers l'ensemble des cd_nom des noms qui le contiennent. */
    private fun indexMots(): Map<String, Set<Int>> {
        memIndexMots?.let { return it }
        val idx = HashMap<String, MutableSet<Int>>()
        for ((cle, entry) in charger()) {
            for (mot in cle.split(regexSeparateurs)) {
                if (mot.length < 2) continue
                idx.getOrPut(mot) { HashSet() }.add(entry.cdNom)
            }
        }
        return idx.also { memIndexMots = it }
    }

    private val regexSeparateurs = Regex("[ \\-]+")

    /** Toutes les segmentations d'une liste de mots par CONCATÉNATION de mots adjacents
     *  (« rouge »,« gorge » → {rouge,gorge} ET {rougegorge}). Bornée : au-delà de 4 mots, on
     *  se limite au tout-séparé et au tout-concaténé pour éviter l'explosion 2^(n-1). */
    private fun segmentations(mots: List<String>): List<List<String>> {
        if (mots.size > 4) return listOf(mots, listOf(mots.joinToString("")))
        val res = mutableListOf<List<String>>()
        fun rec(i: Int, courant: List<String>) {
            if (i == mots.size) { res.add(courant); return }
            val sb = StringBuilder()
            for (j in i until mots.size) {
                sb.append(mots[j])
                rec(j + 1, courant + sb.toString())
            }
        }
        rec(0, emptyList())
        return res
    }

    /** Match par MOTS : tolère l'ordre, les mots manquants (sous-ensemble) et la
     *  concaténation/séparation (« rouge gorge » ↔ « Rougegorge familier », « gorge rouge »
     *  ↔ « rouge gorge »). Retourne l'entrée SEULEMENT si l'ensemble des segmentations désigne
     *  un cd_nom UNIQUE (après filtrage éventuel par [cdNomsAutorises]) — sinon null (ambigu). */
    fun chercherParMots(nomNormalise: String, cdNomsAutorises: Set<Int>? = null): TaxRefEntry? {
        val mots = nomNormalise.split(regexSeparateurs).filter { it.length >= 2 }
        if (mots.isEmpty()) return null
        val idx = indexMots()
        val cdNoms = LinkedHashSet<Int>()
        for (seg in segmentations(mots)) {
            var inter: MutableSet<Int>? = null
            var ok = true
            for (token in seg) {
                val s = idx[token]
                if (s == null) { ok = false; break }
                inter = if (inter == null) HashSet(s) else inter.apply { retainAll(s) }
                if (inter.isEmpty()) { ok = false; break }
            }
            if (!ok || inter == null) continue
            if (cdNomsAutorises != null) inter.retainAll(cdNomsAutorises)
            cdNoms.addAll(inter)
            if (cdNoms.size > 1) return null // ambigu → on n'invente pas
        }
        return if (cdNoms.size == 1) entreesParCdNom()[cdNoms.first()] else null
    }

    /** Match APPROCHÉ (distance de Levenshtein bornée) — dernier recours, pour une vraie faute
     *  de transcription (« lucorun » → « lucorum »). Préfiltre bon marché (même 1ʳᵉ lettre,
     *  écart de longueur ≤ seuil) avant tout calcul. Seuil : ≤1 pour clé courte (<8), ≤2 sinon.
     *  Retourne null en cas d'ambiguïté (deux cd_nom à égale distance minimale) — pas de faux
     *  positif. [cdNomsAutorises] restreint au groupe taxon quand fourni. */
    fun chercherApproche(nomNormalise: String, cdNomsAutorises: Set<Int>? = null): TaxRefEntry? {
        val q = nomNormalise.replace(regexSeparateurs, " ").trim()
        if (q.length < 3) return null // trop court → trop de collisions fortuites
        val seuil = if (q.length < 8) 1 else 2
        val premier = q.first()
        var meilleureCle: String? = null
        var meilleureDist = Int.MAX_VALUE
        var meilleurCd = -1
        var ambigu = false
        for ((cle, entry) in charger()) {
            if (cle.isEmpty() || cle.first() != premier) continue
            if (kotlin.math.abs(cle.length - q.length) > seuil) continue
            if (cdNomsAutorises != null && entry.cdNom !in cdNomsAutorises) continue
            val d = distanceBornee(q, cle, seuil)
            if (d < 0) continue
            if (d < meilleureDist) {
                meilleureDist = d; meilleureCle = cle; meilleurCd = entry.cdNom; ambigu = false
            } else if (d == meilleureDist && entry.cdNom != meilleurCd) {
                ambigu = true
            }
        }
        if (meilleureCle == null || ambigu) return null
        return charger()[meilleureCle]
    }

    /** Distance de Levenshtein bornée (2 lignes, sans dépendance) : renvoie -1 dès que toute une
     *  ligne dépasse [seuil] (abandon anticipé), sinon la distance exacte. */
    private fun distanceBornee(a: String, b: String, seuil: Int): Int {
        val n = a.length; val m = b.length
        if (kotlin.math.abs(n - m) > seuil) return -1
        var prev = IntArray(m + 1) { it }
        var cur = IntArray(m + 1)
        for (i in 1..n) {
            cur[0] = i
            var minLigne = cur[0]
            val ca = a[i - 1]
            for (j in 1..m) {
                val cout = if (ca == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cout)
                if (cur[j] < minLigne) minLigne = cur[j]
            }
            if (minLigne > seuil) return -1
            val tmp = prev; prev = cur; cur = tmp
        }
        return prev[m]
    }

    fun ajouter(entries: Map<String, TaxRefEntry>) = synchronized(verrou) {
        val cache = chargerInterne().toMutableMap()
        cache.putAll(entries)
        sauvegarder(cache)
    }

    /** Nombre de CLÉS de noms en cache (un cd_nom a plusieurs clés : nom scientifique +
     *  vernaculaires). Sert aux tests « cache non vide » ; PAS au comptage de taxons affiché. Il
     *  charge tout le cache : cf. [aDesDonnees] pour un écran qui s'ouvre. */
    val count: Int get() = charger().size

    /** Des taxons sont en cache, sans charger le cache : son fichier existe (une synchro ne l'écrit
     *  jamais vide, [vider] l'efface). [count] charge tout le cache, ce qui prend de 10 à 30 s sur
     *  un téléphone d'entrée de gamme (MESURE-TAXREF.md) : Paramètres restait vide d'ici là. */
    val aDesDonnees: Boolean
        get() = try {
            systeme.exists(fichier(FILE_CACHE))
        } catch (_: Exception) {
            false
        }

    /** Nombre de taxons UNIQUES (cd_nom distincts) — c'est ce qu'on affiche à l'utilisateur,
     *  cohérent avec le détail par liste (où chaque ligne compte des cd_nom). */
    val nbTaxonsUniques: Int get() = entreesParCdNom().size

    fun tousLesCdNoms(): Set<Int> = entreesParCdNom().keys

    /** Map cdNom → un TaxRefEntry représentatif (préfère ceux avec nomFrOriginal non null). */
    fun entreesParCdNom(): Map<Int, TaxRefEntry> {
        memEntreesParCdNom?.let { return it }
        val source = charger().values
        val parCdNom = HashMap<Int, TaxRefEntry>(source.size)
        for (e in source) {
            val existing = parCdNom[e.cdNom]
            if (existing == null || (existing.nomFrOriginal == null && e.nomFrOriginal != null)) {
                parCdNom[e.cdNom] = e
            }
        }
        // Taxons dont AUCUN nom n'a gagné sa clé dans le cache principal (260 sur le référentiel
        // de référence : homonymies comme le genre *Pieris*, papillon et plante à la fois). Sans
        // eux ici, ils n'étaient ni affichables, ni proposables, ni résolvables — audit
        // 2026-09-17, constat C5. L'index par cd_nom, lui, ne perd personne.
        val verns = vernsParCdNom()
        for ((cd, sci) in sciNomsParCdNom()) {
            if (cd in parCdNom || sci.isEmpty()) continue
            parCdNom[cd] = TaxRefEntry(cd, sci, verns[cd]?.firstOrNull())
        }
        return parCdNom.also { memEntreesParCdNom = it }
    }

    /** Map cdNom → tous les noms français connus.
     *  Source PRIORITAIRE : l'index complet [FILE_VERNS] persisté à la synchro (sans perte par
     *  collision de noms). REPLI (cache ancien sans ce fichier) : dérivation depuis les entrées —
     *  incomplète quand plusieurs cd_nom partagent un nom vernaculaire, mais préserve l'existant.
     *  Un cache d'avant le 27 décembre 2026 porte des noms coupés à leur virgule : recollés à la lecture,
     *  TaxRef n'étant retéléchargé que si sa version change. */
    fun vernsParCdNom(): Map<Int, List<String>> {
        vernsDuFichier()?.let { return it }
        val result = HashMap<Int, LinkedHashSet<String>>()
        for (entry in charger().values) {
            val nomFr = entry.nomFrOriginal ?: continue
            if (nomFr.isEmpty()) continue
            result.getOrPut(entry.cdNom) { LinkedHashSet() }.add(nomFr)
        }
        val frozen = result.mapValues { (_, v) -> v.toList() }
        memVernsParCdNom = frozen
        return frozen
    }

    /** L'index [FILE_VERNS] ; null s'il manque. */
    private fun vernsDuFichier(): Map<Int, List<String>>? {
        memVernsParCdNom?.let { return it }
        val json = lireFichier(FILE_VERNS) ?: return null
        return runCatching {
            val m: Map<String, List<String>> = JSON_STOCKAGE.decodeFromString(MAP_CHAINE_LISTE_CHAINES, json)
            if (m.isEmpty()) return null
            val parInt = HashMap<Int, List<String>>(m.size)
            for ((k, v) in m) k.toIntOrNull()?.let { parInt[it] = recollerNoms(v) }
            parInt.also { memVernsParCdNom = it }
        }.getOrNull()
    }

    /** Dans un cache d'avant le 27 décembre 2026, les clés sont les morceaux des noms coupés à leur virgule :
     *  le nom entier prend leur place. Sans effet sur un cache écrit depuis. */
    private fun recollerCles(cache: HashMap<String, TaxRefEntry>) {
        val verns = vernsDuFichier() ?: return
        fun cle(nom: String) = normaliser(nettoyerSuffixeArticle(nom))
        val liberees = HashSet<String>()
        for ((cd, noms) in verns) for (nom in noms) {
            if (',' !in nom) continue
            var entree: TaxRefEntry? = null
            for (morceau in nom.split(",").map { it.trim() }) {
                val e = cache[cle(morceau)] ?: continue
                if (e.cdNom != cd || e.nomFrOriginal != morceau || morceau in noms) continue
                cache.remove(cle(morceau))
                liberees += cle(morceau)
                entree = e
            }
            if (cle(nom) !in cache) {
                val sci = entree?.sciNom ?: sciNomsParCdNom()[cd] ?: continue
                cache[cle(nom)] = TaxRefEntry(cd, sci, nom)
            }
        }
        if (liberees.isEmpty()) return
        // Un morceau peut être le vrai nom d'un autre taxon, à qui il avait pris la clé. Même départage qu'à la
        // synchro : le rang du nom, puis le cd_nom.
        val porteurs = HashMap<String, Triple<Int, Int, String>>()
        for ((cd, noms) in verns) for ((rang, nom) in noms.withIndex()) {
            val c = cle(nom)
            if (c !in liberees) continue
            val actuel = porteurs[c]
            if (actuel == null || rang < actuel.first || (rang == actuel.first && cd < actuel.second)) porteurs[c] = Triple(rang, cd, nom)
        }
        for ((c, p) in porteurs) sciNomsParCdNom()[p.second]?.let { cache[c] = TaxRefEntry(p.second, it, p.third) }
    }

    /** Map cdNom → nom scientifique, SANS la perte par collision de clés du cache principal
     *  (cf. [FILE_SCI]). Vide tant que l'index n'a pas été écrit par une synchro. */
    fun sciNomsParCdNom(): Map<Int, String> {
        memSciParCdNom?.let { return it }
        lireFichier(FILE_SCI)?.let { json ->
            runCatching {
                val m: Map<String, String> = JSON_STOCKAGE.decodeFromString(MAP_CHAINE_CHAINE, json)
                if (m.isNotEmpty()) {
                    val parInt = HashMap<Int, String>(m.size)
                    for ((k, v) in m) k.toIntOrNull()?.let { parInt[it] = v }
                    memSciParCdNom = parInt
                    return parInt
                }
            }
        }
        // Index absent (cache écrit avant ce correctif) : VIDE, et non un repli dérivé du cache
        // principal — celui-ci ne contient par définition que les taxons ayant déjà une entrée,
        // le repli n'apporterait donc rien et dupliquerait 100 000 entrées en mémoire. Les
        // taxons sans clé restent invisibles jusqu'au prochain « Recharger les données » : pas
        // de rechargement forcé pour 260 taxons sur 100 000.
        return emptyMap<Int, String>().also { memSciParCdNom = it }
    }

    /** Persiste l'index COMPLET cd_nom → nom scientifique (cf. [FILE_SCI]).
     *  À appeler APRÈS [remplacerTout], qui réinitialise les mémos. */
    fun ajouterSciNoms(sciNoms: Map<Int, String>): Boolean {
        val asString = sciNoms.entries.filter { it.value.isNotEmpty() }
            .associate { it.key.toString() to it.value }
        if (asString.isEmpty()) return true
        // [entreesParCdNom] intègre ces taxons : le mémo précédent les ignore. Invalidé dans TOUS
        // les cas — un mémo est toujours reconstructible, le garder après un échec ne l'est pas.
        memEntreesParCdNom = null
        if (!ecrireFichier(FILE_SCI, JSON_STOCKAGE.encodeToString(MAP_CHAINE_CHAINE, asString))) return false
        version++
        memSciParCdNom = asString.entries.associate { it.key.toInt() to it.value }
        return true
    }

    /** Persiste l'index COMPLET cd_nom → noms français, construit à la synchro sans collision de
     *  clés (cf. [FILE_VERNS]). À appeler APRÈS [remplacerTout] (qui réinitialise les memo). */
    fun ajouterVerns(verns: Map<Int, Collection<String>>): Boolean {
        val asString = verns.entries.associate { it.key.toString() to it.value.toList() }
        // L'index de résolution par liste est construit SUR ces noms : le laisser en place
        // servirait des taxons résolus depuis l'index vernaculaire précédent. Idem pour les
        // entrées par cd_nom, qui y puisent le nom français des taxons sans clé.
        memIndexResolutionListe = null
        memEntreesParCdNom = null
        if (!ecrireFichier(FILE_VERNS, JSON_STOCKAGE.encodeToString(MAP_CHAINE_LISTE_CHAINES, asString))) return false
        version++
        memVernsParCdNom = verns.entries.associate { it.key to it.value.toList() }
        return true
    }

    fun getVernaculaireParCdNom(cdNom: Int): String? =
        vernsParCdNom()[cdNom]?.firstOrNull()

    /** Le `nom_valide` TAXREF d'un cd_nom, null s'il est inconnu (cache écrit avant son ajout). */
    fun nomValideParCdNom(cdNom: Int): String? {
        val m = memNomsValides ?: run {
            val lu = lireFichier(FILE_NOMS_VALIDES)?.let { json ->
                runCatching { JSON_STOCKAGE.decodeFromString(MAP_CHAINE_CHAINE, json) }.getOrNull()
            }.orEmpty()
            lu.entries.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap().also { memNomsValides = it }
        }
        return m[cdNom]
    }

    /** Persiste l'index cd_nom → `nom_valide` (cf. [FILE_NOMS_VALIDES]). */
    fun ajouterNomsValides(nomsValides: Map<Int, String>): Boolean {
        val asString = nomsValides.entries.filter { it.value.isNotEmpty() }.associate { it.key.toString() to it.value }
        if (asString.isEmpty()) return true
        if (!ecrireFichier(FILE_NOMS_VALIDES, JSON_STOCKAGE.encodeToString(MAP_CHAINE_CHAINE, asString))) return false
        version++
        memNomsValides = asString.entries.associate { it.key.toInt() to it.value }
        return true
    }

    /** Nom à AFFICHER pour un cd_nom : nom français si connu (index complet [vernsParCdNom]), sinon
     *  nom scientifique. Null si le taxon n'est pas dans le cache (espèce hors listes synchronisées). */
    fun nomAffichageParCdNom(cdNom: Int): String? =
        vernsParCdNom()[cdNom]?.firstOrNull()?.takeIf { it.isNotEmpty() }
            ?: entreesParCdNom()[cdNom]?.sciNom

    var comptesGroupes: Map<String, Int>
        get() {
            val json = prefs.getStringOrNull(KEY_COMPTES) ?: return emptyMap()
            return try {
                JSON_STOCKAGE.decodeFromString(MAP_CHAINE_ENTIER, json)
            } catch (e: Exception) { emptyMap() }
        }
        set(v) = prefs.putString(KEY_COMPTES, JSON_STOCKAGE.encodeToString(MAP_CHAINE_ENTIER, v))

    /** Persiste group2_inpn par cd_nom. Incrémente [version] comme les autres index : les
     *  propositions de saisie retombent sur ces groupes dès que l'index par taxon est absent ou
     *  vide (cf. `TaxRefLocal.calculerSuggestions`), donc un mémo externe calculé avant cette
     *  écriture est périmé. Sans effet tant que la synchro écrit tout d'un bloc, mais une écriture
     *  isolée des groupes servirait sinon d'anciennes propositions (audit 2026-09-18, T6). */
    fun ajouterGroupes(groupes: Map<Int, String>): Boolean {
        val existing = chargerGroupes().toMutableMap()
        groupes.forEach { (k, v) -> existing[k.toString()] = v }
        if (!ecrireFichier(FILE_GROUPES, JSON_STOCKAGE.encodeToString(MAP_CHAINE_CHAINE, existing))) return false
        version++
        memGroupes = existing
        memIndexTaxon = null
        return true
    }

    fun tousLesGroupes(): Map<String, String> = chargerGroupes()

    private fun chargerGroupes(): Map<String, String> {
        memGroupes?.let { return it }
        val json = lireFichier(FILE_GROUPES) ?: return emptyMap()
        return try {
            JSON_STOCKAGE.decodeFromString(MAP_CHAINE_CHAINE, json).also { memGroupes = it }
        } catch (e: Exception) { emptyMap() }
    }

    /** group1_inpn et règne par cd_nom — même raison qu'[ajouterGroupes] d'incrémenter [version] :
     *  le repli FONGE lit ces deux index (myxomycètes, cf. `TaxRefLocal`). Les deux fichiers sont
     *  traités séparément : l'un peut réussir et l'autre non. */
    fun ajouterGroupes1etRegnes(groupes1: Map<Int, String>, regnes: Map<Int, String>): Boolean {
        val existingG1 = chargerGroupes1().toMutableMap()
        groupes1.forEach { (k, v) -> if (v.isNotEmpty()) existingG1[k.toString()] = v }
        val okG1 = ecrireFichier(FILE_GROUPES1, JSON_STOCKAGE.encodeToString(MAP_CHAINE_CHAINE, existingG1))
        if (okG1) memGroupes1 = existingG1

        val existingR = chargerRegnes().toMutableMap()
        regnes.forEach { (k, v) -> if (v.isNotEmpty()) existingR[k.toString()] = v }
        val okR = ecrireFichier(FILE_REGNES, JSON_STOCKAGE.encodeToString(MAP_CHAINE_CHAINE, existingR))
        if (okR) memRegnes = existingR

        if (okG1 || okR) {
            version++
            memIndexTaxon = null
        }
        return okG1 && okR
    }

    fun tousLesGroupes1(): Map<String, String> = chargerGroupes1()
    fun tousLesRegnes(): Map<String, String> = chargerRegnes()

    /** group3_inpn par cd_nom : avec le règne et le group2, le filtre taxonomique des nomenclatures
     *  du serveur, que le web lui transmet. */
    fun ajouterGroupes3(groupes3: Map<Int, String>): Boolean {
        val existants = chargerGroupes3().toMutableMap()
        groupes3.forEach { (k, v) -> if (v.isNotEmpty()) existants[k.toString()] = v }
        val ok = ecrireFichier(FILE_GROUPES3, JSON_STOCKAGE.encodeToString(MAP_CHAINE_CHAINE, existants))
        if (ok) {
            memGroupes3 = existants
            version++
        }
        return ok
    }

    fun tousLesGroupes3(): Map<String, String> = chargerGroupes3()

    /** Stocke les listes UsersHub auxquelles chaque cd_nom appartient.
     *  Sert au filtrage des additional_fields (un champ avec `id_list = X` ne s'affiche que
     *  si le taxon observé est dans la liste X). */
    fun ajouterListesParCdNom(listes: Map<Int, List<Int>>): Boolean {
        if (listes.isEmpty()) return true
        val existing = chargerListesParCdNom().toMutableMap()
        listes.forEach { (cd, l) -> if (l.isNotEmpty()) existing[cd.toString()] = l }
        memCdNomsDansListe = null
        memNomsParListe = null
        memIndexResolutionListe = null
        if (!ecrireFichier(FILE_LISTES, JSON_STOCKAGE.encodeToString(MAP_CHAINE_LISTE_ENTIERS, existing))) return false
        version++
        memListes = existing
        return true
    }

    /** Retourne les id_liste UsersHub auxquelles le cd_nom appartient (vide si inconnu). */
    fun listesPourCdNom(cdNom: Int): List<Int> = chargerListesParCdNom()[cdNom.toString()] ?: emptyList()

    /** Tous les cd_nom appartenant à [idListe]. Renvoie un Set vide si la liste n'a pas
     *  été synchronisée. Memoizé pour la dernière liste demandée (recalcul en O(n) sur
     *  l'ensemble du cache `listesParCdNom`). */
    fun cdNomsDansListe(idListe: Int): Set<Int> {
        memCdNomsDansListe?.let { (id, set) -> if (id == idListe) return set }
        val result = HashSet<Int>()
        for ((cdStr, listes) in chargerListesParCdNom()) {
            if (idListe in listes) cdStr.toIntOrNull()?.let(result::add)
        }
        return result.also { memCdNomsDansListe = idListe to it }
    }

    /** id_liste → nombre de cd_nom (taxons uniques) du cache appartenant à cette liste. Sert au
     *  panneau « Détails » qui présente le contenu du cache regroupé par liste. Vide si aucune
     *  appartenance n'a été synchronisée. */
    fun comptesParListe(): Map<Int, Int> {
        val comptes = HashMap<Int, Int>()
        for ((_, listes) in chargerListesParCdNom()) {
            for (l in listes) comptes[l] = (comptes[l] ?: 0) + 1
        }
        return comptes
    }

    /** Clés (noms normalisés) servant de suggestions à l'autocomplete taxon.
     *  [idListe]=null → toutes les clés du cache. Sinon restreint aux taxons appartenant
     *  à la liste. Memoizé : la liste taxon ne change pas pendant une session de saisie,
     *  et le rendu d'un champ TAXON ne doit pas re-matérialiser 15-50k entrées à chaque
     *  fois (cf. audit B5). Invalidé quand le cache ou les listes changent. */
    fun nomsSuggestion(idListe: Int?): List<String> {
        if (idListe == null) {
            memTousLesNoms?.let { return it }
            return charger().keys.toList().also { memTousLesNoms = it }
        }
        memNomsParListe?.let { (id, noms) -> if (id == idListe) return noms }
        val autorises = cdNomsDansListe(idListe)
        val noms = charger().asSequence()
            .filter { (_, entry) -> entry.cdNom in autorises }
            .map { it.key }
            .toList()
        return noms.also { memNomsParListe = idListe to noms }
    }

    private fun chargerListesParCdNom(): Map<String, List<Int>> {
        memListes?.let { return it }
        val json = lireFichier(FILE_LISTES) ?: return emptyMap()
        return try {
            JSON_STOCKAGE.decodeFromString(MAP_CHAINE_LISTE_ENTIERS, json).also { memListes = it }
        } catch (e: Exception) { emptyMap() }
    }

    private fun chargerGroupes1(): Map<String, String> {
        memGroupes1?.let { return it }
        val json = lireFichier(FILE_GROUPES1) ?: return emptyMap()
        return try {
            JSON_STOCKAGE.decodeFromString(MAP_CHAINE_CHAINE, json).also { memGroupes1 = it }
        } catch (e: Exception) { emptyMap() }
    }

    private fun chargerRegnes(): Map<String, String> {
        memRegnes?.let { return it }
        val json = lireFichier(FILE_REGNES) ?: return emptyMap()
        return try {
            JSON_STOCKAGE.decodeFromString(MAP_CHAINE_CHAINE, json).also { memRegnes = it }
        } catch (e: Exception) { emptyMap() }
    }

    private fun chargerGroupes3(): Map<String, String> {
        memGroupes3?.let { return it }
        val json = lireFichier(FILE_GROUPES3) ?: return emptyMap()
        return try {
            JSON_STOCKAGE.decodeFromString(MAP_CHAINE_CHAINE, json).also { memGroupes3 = it }
        } catch (e: Exception) { emptyMap() }
    }

    /** Index pré-calculé Taxon → list<cdNom> pour servir l'autocomplétion en O(1) sur switch. */
    fun setIndexParTaxon(index: Map<Taxon, List<Int>>): Boolean {
        val asString = index.mapKeys { it.key.name }
        memIndexTaxon = null
        if (!ecrireFichier(FILE_INDEX_TAXON, JSON_STOCKAGE.encodeToString(MAP_CHAINE_LISTE_ENTIERS, asString))) return false
        version++
        memIndexTaxon = asString
        return true
    }

    fun indexParTaxon(taxon: Taxon): List<Int>? = chargerIndexTaxon()[taxon.name]

    /** Index par taxon optionnellement filtré par appartenance à [idListeFiltre].
     *  [idListeFiltre]=null → comportement identique à [indexParTaxon]. */
    fun indexParTaxon(taxon: Taxon, idListeFiltre: Int?): List<Int>? {
        val full = chargerIndexTaxon()[taxon.name] ?: return null
        if (idListeFiltre == null) return full
        val dansListe = cdNomsDansListe(idListeFiltre)
        if (dansListe.isEmpty()) return emptyList()
        return full.filter { it in dansListe }
    }

    /** Le groupe du taxon [cdNom], pour une espèce choisie dans « Toutes espèces » (ticket n° 4), null
     *  s'il n'est dans aucun. Les lichens sont dans deux groupes, plantes et champignons : ils vont aux
     *  champignons, leur règne, comme dans l'Explorer. */
    fun groupeDe(cdNom: Int): Taxon? = Taxon.entries.firstOrNull { indexParTaxon(it)?.contains(cdNom) == true }

    /** L'index écrit par la synchro ; absent, illisible ou vide, il est refait des groupes et règnes en cache :
     *  « Toutes espèces », la palette et le groupe d'une espèce n'ont que lui. */
    private fun chargerIndexTaxon(): Map<String, List<Int>> {
        memIndexTaxon?.let { return it }
        val lu = lireFichier(FILE_INDEX_TAXON)?.let { json ->
            runCatching { JSON_STOCKAGE.decodeFromString(MAP_CHAINE_LISTE_ENTIERS, json) }.getOrNull()
        }
        val index = lu?.takeIf { it.values.any(List<Int>::isNotEmpty) } ?: indexRefait() ?: return emptyMap()
        return index.also { memIndexTaxon = it }
    }

    /** null sans groupe ni règne en cache. */
    private fun indexRefait(): Map<String, List<Int>>? {
        fun parCdNom(m: Map<String, String>) = m.entries.mapNotNull { (cd, v) -> cd.toIntOrNull()?.let { it to v } }.toMap()
        return construireIndexTaxon(parCdNom(chargerGroupes()), parCdNom(chargerGroupes1()), parCdNom(chargerRegnes()))
            .mapKeys { it.key.name }.takeIf { it.values.any(List<Int>::isNotEmpty) }
    }

    fun vider() {
        listOf(FILE_CACHE, FILE_GROUPES, FILE_GROUPES1, FILE_REGNES, FILE_GROUPES3, FILE_INDEX_TAXON, FILE_LISTES,
            FILE_VERNS, FILE_SCI, FILE_NOMS_VALIDES)
            .forEach { runCatching { systeme.delete(fichier(it)) } }
        listOf(KEY_VERSION, KEY_COMPTES, KEY_LISTE_SYNC, KEY_LISTES_SYNC, KEY_LISTES_INCOMPLETES, KEY_FORMAT)
            .forEach { prefs.remove(it) }
        mem = null
        memGroupes = null
        memGroupes1 = null
        memRegnes = null
        memGroupes3 = null
        memIndexTaxon = null
        memListes = null
        memEntreesParCdNom = null
        memVernsParCdNom = null
        memSciParCdNom = null
        memNomsValides = null
        memCdNomsDansListe = null
        memTousLesNoms = null
        memNomsParListe = null
        memIndexResolutionListe = null
        memIndexMots = null
        version++
    }

    var versionSauvegardee: String?
        get() = prefs.getStringOrNull(KEY_VERSION)
        set(v) = if (v == null) prefs.remove(KEY_VERSION) else prefs.putString(KEY_VERSION, v)

    /** Format du cache écrit par la dernière synchro de TaxRef ([VERSION_FORMAT]) ; null pour un
     *  cache antérieur à ce suivi (21 octobre 2026). */
    var versionFormat: Int?
        get() = prefs.getIntOrNull(KEY_FORMAT)
        set(v) = if (v == null) prefs.remove(KEY_FORMAT) else prefs.putInt(KEY_FORMAT, v)

    /** Le cache a le format qu'attend cette version de l'application. */
    val formatAJour: Boolean get() = (versionFormat ?: 0) >= VERSION_FORMAT

    /** id_liste UsersHub utilisé lors de la dernière synchro réussie — sert à détecter
     *  un changement de liste dans la config sans re-sync (cache obsolète).
     *  Conservé pour compatibilité ascendante ; depuis le sync exhaustif, préférer
     *  [listesSynchronisees] qui porte l'ensemble des listes chargées. */
    var listeSynchroniseeId: String?
        get() = prefs.getStringOrNull(KEY_LISTE_SYNC)
        set(v) = if (v == null) prefs.remove(KEY_LISTE_SYNC) else prefs.putString(KEY_LISTE_SYNC, v)

    /** Listes de taxons partiellement chargées à la dernière synchro (cf. [KEY_LISTES_INCOMPLETES]).
     *  Vide = cache complet. Tant qu'elle ne l'est pas, `configurationComplete` est faux et la
     *  saisie reste bloquée : mieux vaut un blocage explicite qu'un référentiel troué qui fait
     *  refuser des espèces réelles (audit 2026-09-18, T3). */
    var listesIncompletes: List<Int>
        get() = prefs.getString(KEY_LISTES_INCOMPLETES, "")
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
        set(v) = prefs.putString(KEY_LISTES_INCOMPLETES, v.joinToString(","))

    /** Ensemble des id_liste UsersHub couvertes par le dernier sync exhaustif.
     *  Vide quand seul l'ancien sync mono-liste a été exécuté ou que rien n'est en cache.
     *  Stocké en CSV dans SharedPreferences (petit volume — ~quelques dizaines d'ids max). */
    var listesSynchronisees: List<Int>
        get() = prefs.getString(KEY_LISTES_SYNC, "")
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
        set(v) = prefs.putString(KEY_LISTES_SYNC, v.joinToString(","))

    // Verrouillé : sérialise avec set/ajouter/sauvegarder (le corps réel est [chargerInterne]).
    private fun charger(): Map<String, TaxRefEntry> = synchronized(verrou) { chargerInterne() }

    private fun chargerInterne(): Map<String, TaxRefEntry> {
        mem?.let { return it }
        val f = fichier(FILE_CACHE)
        if (!systeme.exists(f)) return emptyMap()
        // Lecture à la main, comme le JsonReader de GeoMys-Android : quatre fois plus rapide que le
        // décodeur générique en flux (LecteurCacheTaxRef). Les OCTETS du fichier, jamais une String
        // géante (deux fois plus lourde ; sur 200k+ taxons, dizaines de Mo → OOM sous Android ;
        // cf. MESURE-TAXREF.md).
        return try {
            LecteurCacheTaxRef.lire(systeme.read(f) { readByteArray() }).also {
                recollerCles(it)
                mem = it
            }
        } catch (e: Exception) {
            Journal.e(TAG, "Lecture du cache TaxRef impossible : ${e::class.simpleName} ${e.message}")
            emptyMap()
        }
    }

    /** Remplace TOUT le cache (chemin de synchro, après [vider]) — écriture streaming directe, sans
     *  recharger ni copier la map existante. Évite les pics mémoire sur les gros référentiels.
     *  Renvoie le succès de l'ÉCRITURE DISQUE : false (espace plein…) = rien n'est en place, ni
     *  sur disque ni en mémoire — l'appelant ne doit pas poser la version (audit 2026-08-27 : une
     *  écriture échouée passait pour une synchro réussie, appli « configurée » sans taxons). */
    fun remplacerTout(entries: Map<String, TaxRefEntry>): Boolean = synchronized(verrou) { sauvegarder(entries) }

    private fun sauvegarder(cache: Map<String, TaxRefEntry>): Boolean = synchronized(verrou) {
        if (!ecrireCacheStream(cache)) return@synchronized false
        mem = cache
        version++
        memEntreesParCdNom = null
        memVernsParCdNom = null
        memTousLesNoms = null
        memNomsParListe = null
        memIndexResolutionListe = null
        memIndexMots = null
        true
    }

    /** Écrit FILE_CACHE en FLUX : la String JSON complète n'est jamais construite en mémoire
     *  (sur ~400k entrées, des dizaines de Mo → OOM). Même format que GeoMys-Android (champ null
     *  omis). Écriture atomique. Renvoie false si l'écriture échoue. */
    private fun ecrireCacheStream(cache: Map<String, TaxRefEntry>): Boolean =
        FichierAtomique(systeme, fichier(FILE_CACHE), TAG).ecrire { JSON_STOCKAGE.encodeToBufferedSink(MAP_CACHE, cache, this) }

    companion object {
        /** Format des données de TaxRef que range cette version de l'application. À incrémenter
         *  quand la synchro garde une donnée de plus par taxon : la synchro suivante retélécharge
         *  alors TaxRef une fois, même à version inchangée sur le serveur. Historique :
         *  1 = groupes 3 et noms valides (20 octobre 2026). */
        const val VERSION_FORMAT = 1

        /** Les noms français d'un `nom_vern` de TaxRef, séparés par des virgules. */
        fun separerNomsFrancais(brut: String): List<String> =
            recollerNoms(brut.split(",").map { it.trim() }.filter { it.isNotEmpty() })

        /** Les noms que coupe une virgule qui en fait partie : « Mouche-à-scie noire, à points de devant jaunes &
         *  milieu du ventre fauve » (52527), « Rapaces nocturnes (Chouettes, Hiboux) » (186170). */
        internal fun recollerNoms(noms: List<String>): List<String> {
            if (noms.size < 2) return noms
            val entiers = ArrayList<String>(noms.size)
            for (nom in noms) {
                val avant = entiers.lastOrNull()
                if (avant != null && (estSuiteDeNom(nom) || fermeLaParenthese(avant, nom))) entiers[entiers.lastIndex] = "$avant, $nom"
                else entiers.add(nom)
            }
            return if (entiers.size == noms.size) noms else entiers
        }

        private val DEBUTS_DE_SUITE = listOf("à ", "a ", "avec ", "sans ")

        /** La fin d'un nom et non un nom : elle décrit ce qui précède. Une minuscule ne suffit pas : « brède
         *  morelle », « yeuse » et « le grand-ruban » sont des noms. */
        internal fun estSuiteDeNom(nom: String): Boolean =
            nom.firstOrNull()?.isLowerCase() == true && (DEBUTS_DE_SUITE.any(nom::startsWith) || " & " in nom)

        private fun fermeLaParenthese(avant: String, nom: String): Boolean =
            avant.count { it == '(' } > avant.count { it == ')' } && nom.count { it == ')' } > nom.count { it == '(' }

        /** L'index des groupes de saisie ([setIndexParTaxon]), depuis les groupes et règnes de TaxRef. */
        internal fun construireIndexTaxon(
            groupe2: Map<Int, String>,
            groupe1: Map<Int, String>,
            regne: Map<Int, String>
        ): Map<Taxon, List<Int>> {
            val parG2 = groupe2.entries.groupBy({ it.value }, { it.key })
            val oiseaux    = parG2["Oiseaux"].orEmpty().toSet()
            val mammiferes = parG2["Mammifères"].orEmpty().toSet()
            val reptiles   = parG2["Reptiles"].orEmpty().toSet()
            val batraciens = parG2["Amphibiens"].orEmpty().toSet()
            val poissons   = (parG2["Poissons"].orEmpty() +
                groupe1.filterValues { it == "Poissons" }.keys +
                groupe2.filter { it.value in NomenclatureCache.GROUP2_POISSONS }.keys).toSet()
            val insectes   = parG2["Insectes"].orEmpty().toSet()
            // Fonge = règne Fungi, PLUS les myxomycètes (décision produit 2026-09-18). TaxRef classe
            // ces « champignons visqueux » en règne Protozoa : ils n'entraient donc dans aucun des dix
            // groupes de saisie et restaient invisibles en Occtax, alors que les naturalistes les
            // récoltent et les déterminent avec les champignons. Ce sont les SEULS Protozoa rattachés
            // ici ; les cyanobactéries (Bacteria) et les algues (Chromista), sans groupe elles aussi,
            // ne sont pas concernées.
            val fonge      = (regne.filterValues { it == "Fungi" }.keys +
                groupe1.filterValues { it == "Myxomycètes" }.keys).toSet()
            // Plantes : group2_inpn botanique (Angiospermes, Trachéophytes, Mousses, Lichens…)
            // — critère principal, identique iOS. Complété par group1 et regne pour les instances
            // où ces champs sont mieux peuplés que group2.
            val plantes    = (groupe2.filterValues { it in NomenclatureCache.GROUPES_BOTANIQUES }.keys +
                groupe1.filterValues { it in NomenclatureCache.GROUPES1_FLORE }.keys +
                regne.filterValues { it == "Plantae" }.keys).toSet()

            val tousAnimalia = regne.filterValues { it == "Animalia" }.keys
            // Mollusques : group1_inpn = 'Mollusques'. Sont retirés du sac invertébrés "autres".
            val mollusques = groupe1.filterValues { it == "Mollusques" }.keys.toSet()
            val invertebres = (tousAnimalia - oiseaux - mammiferes - reptiles - batraciens - poissons - insectes - mollusques).toSet()

            return mapOf(
                Taxon.OISEAU      to oiseaux.sorted(),
                Taxon.MAMMIFERE   to mammiferes.sorted(),
                Taxon.REPTILE     to reptiles.sorted(),
                Taxon.BATRACIEN   to batraciens.sorted(),
                Taxon.POISSON     to poissons.sorted(),
                Taxon.INSECTE     to insectes.sorted(),
                Taxon.FONGE       to fonge.sorted(),
                Taxon.MOLLUSQUE   to mollusques.sorted(),
                Taxon.INVERTEBRES to invertebres.sorted(),
                Taxon.PLANTE      to plantes.sorted(),
            )
        }

        // Suffixe d'article ajouté par l'INPN aux noms vernaculaires : "Triton palmé (Le)".
        // Couvre apostrophe ASCII ' et typographique ’, casse insensible.
        private val regexSuffixeArticle =
            Regex("""\s*\(\s*(?:[Ll]es?|[Ll]a|[Ll][''’]|[UuDd]ne?|[Dd]es)\s*\)\s*$""")
        fun nettoyerSuffixeArticle(nom: String): String {
            val net = nom.trim()
            // Presque aucun nom ne finit par une parenthèse : l'expression régulière, lente sur un
            // téléphone, ne sert que pour ceux-là.
            return if (net.endsWith(')')) net.replace(regexSuffixeArticle, "").trim() else net
        }

        /** Clé de recherche : minuscules, accents dépliés. C'est la fonction la plus appelée de
         *  l'application (chaque nom proposé, à chaque frappe, sur des listes de 20 à 50 000 noms) —
         *  d'où l'écriture sans allocation : `map { }.joinToString()` construisait une liste de
         *  caractères BOXÉS par nom, et les noms scientifiques, tous en ASCII, ressortent désormais
         *  sans qu'une seule chaîne intermédiaire soit créée. */
        fun normaliser(nom: String): String {
            val bas = nom.trim().lowercase()
            var i = 0
            while (i < bas.length && deplier(bas[i]) == bas[i]) i++
            if (i == bas.length) return bas // rien à déplier (cas majoritaire)
            val sb = StringBuilder(bas.length)
            sb.appendRange(bas, 0, i)
            while (i < bas.length) { sb.append(deplier(bas[i])); i++ }
            return sb.toString()
        }

        private fun deplier(c: Char): Char = when (c) {
            'à', 'â', 'ä' -> 'a'
            'é', 'è', 'ê', 'ë' -> 'e'
            'î', 'ï' -> 'i'
            'ô', 'ö' -> 'o'
            'ù', 'û', 'ü' -> 'u'
            'ç' -> 'c'
            else -> c
        }

        private const val TAG = "TaxRefCache"
        private val MAP_CACHE = MapSerializer(String.serializer(), TaxRefEntry.serializer())
        private val MAP_CHAINE_CHAINE = MapSerializer(String.serializer(), String.serializer())
        private val MAP_CHAINE_ENTIER = MapSerializer(String.serializer(), Int.serializer())
        private val MAP_CHAINE_LISTE_CHAINES = MapSerializer(String.serializer(), ListSerializer(String.serializer()))
        private val MAP_CHAINE_LISTE_ENTIERS = MapSerializer(String.serializer(), ListSerializer(Int.serializer()))
    }
}
