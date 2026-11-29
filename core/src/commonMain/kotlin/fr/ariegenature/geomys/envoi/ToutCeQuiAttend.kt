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

// Propre au portage (audit du 29 novembre 2026, changement de serveur ou de compte) : GeoMys-Android
// n'envoyait ni ne supprimait d'un coup tout ce qui attend.

package fr.ariegenature.geomys.envoi

import fr.ariegenature.geomys.ServicesGeoNature
import fr.ariegenature.geomys.model.SaisieEnAttente
import fr.ariegenature.geomys.model.Sortie
import fr.ariegenature.geomys.monitoring.MesVisites
import fr.ariegenature.geomys.occhab.MesStations
import fr.ariegenature.geomys.occtax.MesSaisies
import fr.ariegenature.geomys.plateforme.proteger
import fr.ariegenature.geomys.store.EnvoisEnAttente
import fr.ariegenature.geomys.store.envoisEnAttente
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Quand l'utilisateur change de serveur ou de compte alors que des saisies attendent d'être envoyées,
 * les Paramètres proposent « Envoyer » (avec la connexion encore enregistrée, puis changer),
 * « Supprimer » (puis changer) ou « Annuler ». Ce fichier en fournit les deux actions, sur les trois
 * types de saisies à la fois, et dit si un envoi tourne. Ce qui attend se compte par
 * envoisEnAttente() (store/EnvoisEnAttente.kt) : ce que « Supprimer » efface, exactement.
 */

/** Des comptes par type de saisie, dans les unités d'[EnvoisEnAttente] : [saisies] OccTax (sorties),
 *  [visites] des Suivis (visites, observations…), [stations] : des SAISIES OccHab. */
data class ComptesParType(val saisies: Int = 0, val visites: Int = 0, val stations: Int = 0) {
    val total: Int get() = saisies + visites + stations
}

/** Ce qu'a donné [envoyerToutCeQuiAttend]. Seul [restantes], recompté après coup, dit si le
 *  changement peut se faire : ce qui a échoué ou a été écarté attend encore. */
data class BilanEnvoiEnAttente(
    /** Envoyées. */
    val envoyees: ComptesParType,
    /** Tentées sans succès : l'erreur est mémorisée sur la saisie (cadre rouge, message de la file). */
    val echecs: ComptesParType,
    /** Écartées sans tentative : sans espèce reconnue, sans droit de création, « à compléter » et les
     *  données qui leur sont rattachées, saisie OccHab sans station. */
    val nonEnvoyables: ComptesParType,
    /** Les raisons des échecs et des écarts, ou pourquoi rien n'est parti : courts, en français,
     *  affichables tels quels, sans doublon. */
    val messages: List<String>,
    /** Ce qui attend encore, RECOMPTÉ après l'envoi. */
    val restantes: EnvoisEnAttente,
) {
    val toutEstParti: Boolean get() = !restantes.auMoinsUn
}

/** Ce qu'a donné [supprimerToutCeQuiAttend] : les saisies retirées par type ; [persiste] faux si la
 *  suppression a été refusée (envoi en cours, [refusee]) ou si une écriture a échoué — les autres
 *  stores ont alors pu retirer les leurs ; ce qui attend encore, recompté. */
data class BilanSuppressionEnAttente(
    val supprimees: ComptesParType,
    val persiste: Boolean,
    val restantes: EnvoisEnAttente,
    /** Refusée parce qu'un envoi ou une autre opération tournait : rien n'a été effacé. */
    val refusee: Boolean = false,
)

/** Un envoi est en cours : celui de tout ce qui attend ([envoyerToutCeQuiAttend]), ou l'envoi d'une
 *  saisie, d'une file ou d'un groupe lancé par un écran, qui va au bout même si l'écran se ferme. Les
 *  Paramètres attendent qu'il finisse pour envoyer ou supprimer tout ce qui attend. Entre deux
 *  saisies du « Tout envoyer » d'un écran, aucun verrou n'est tenu : l'écran tient le sien. */
val ServicesGeoNature.envoiEnCours: Boolean
    get() = verrouToutCeQuiAttend.envoi || envoiSortie.envoiEnCours || envoiOccHab.envoiEnCours || outboxEnvoi.envoiEnCours

/**
 * « Envoyer », avant un changement de serveur ou de compte : tout ce qui attend part avec la
 * connexion ENREGISTRÉE ([ServicesGeoNature.config] : l'ancien serveur, l'ancien compte), sans rien
 * écrire dans la configuration. Les Paramètres n'enregistrent la nouvelle connexion qu'après, et
 * seulement si [BilanEnvoiEnAttente.toutEstParti] ; sinon, ils redonnent le choix sur
 * [BilanEnvoiEnAttente.restantes].
 *
 * Chaque type part par son envoi habituel, sans rien changer à celui des écrans :
 * - OccTax : les sorties envoyables (au moins une espèce reconnue, ou un relevé sans espèce), comme
 *   « Tout envoyer » de « Mes saisies », si le compte peut en créer (`occtaxPeutCreer`) ;
 * - Suivis : toute la file, comme « Tout envoyer » de « Mes visites » ; une saisie « à compléter »
 *   et ce qui lui est rattaché restent ;
 * - OccHab : les saisies qui ont une station, comme « Tout envoyer » de « Mes stations », si le
 *   compte peut en créer (`occhabPeutCreer`).
 *
 * Rien ne part si un envoi tourne déjà ([envoiEnCours]) ni si la connexion n'est pas configurée : le
 * bilan le dit dans ses messages. L'avertissement « Donnée exceptionnelle » n'est PAS vérifié ici :
 * il est indicatif et ne bloque jamais un envoi, et sa vérification en réseau (jusqu'à 15 s dans
 * « Tout envoyer » de « Mes saisies ») retarderait le changement. Un écran qui veut le montrer le lit
 * dans le cache des profils (`profils.charger()`, puis `profils.exceptionnelles`).
 *
 * [progression] reçoit l'étape en cours (« OccTax · Envoi 1/3 vers GeoNature… ») dans le contexte de
 * l'appelant, même quand l'envoi des Suivis l'annonce depuis un autre fil ; deux étapes trop
 * rapprochées peuvent se fondre en la dernière. Le tout est gardé de la mise en veille.
 */
suspend fun ServicesGeoNature.envoyerToutCeQuiAttend(progression: (String) -> Unit = {}): BilanEnvoiEnAttente {
    if (envoiEnCours) return bilanSansEnvoi(EnvoiGroupe.MESSAGE_DEJA_EN_COURS)
    if (!config.connexionConfiguree) return bilanSansEnvoi(EnvoiGroupe.MESSAGE_CONFIGURATION_REQUISE)
    if (!verrouToutCeQuiAttend.prendre(VerrouToutCeQuiAttend.Operation.ENVOI)) {
        val suppression = verrouToutCeQuiAttend.operation == VerrouToutCeQuiAttend.Operation.SUPPRESSION
        return bilanSansEnvoi(if (suppression) MESSAGE_SUPPRESSION_EN_COURS else EnvoiGroupe.MESSAGE_DEJA_EN_COURS)
    }
    try {
        return socle.executionLongue.proteger(NOM_ENVOI) {
            relayer(progression) { annoncer -> envoyerSousVerrou(annoncer) }
        }
    } finally {
        verrouToutCeQuiAttend.rendre()
    }
}

/**
 * « Supprimer », avant un changement de serveur ou de compte : efface du téléphone EXACTEMENT ce que
 * compte [envoisEnAttente], sans rien demander au serveur :
 * - OccTax : les sorties ni envoyées ni importées ;
 * - Suivis : les saisies pas encore envoyées (en attente, en erreur, restées en cours d'envoi), et
 *   donc leurs descendants encore à envoyer ;
 * - OccHab : les stations pas encore envoyées ; une copie envoyée remise en édition reprend sa
 *   version envoyée, une saisie vidée disparaît.
 *
 * L'historique reste : sorties envoyées et importées, saisies des Suivis envoyées, stations envoyées.
 * Les médias des seules saisies retirées sont effacés de `medias/` (un fichier qu'une autre saisie
 * référence reste), et les vérifications « Donnée exceptionnelle » de leurs observations sont
 * oubliées. Ce qu'un envoi partiel ou incertain a déjà transmis reste sur le serveur : seule la copie
 * du téléphone disparaît.
 *
 * Refusée pendant un envoi ([envoiEnCours]) : rien n'est effacé et [BilanSuppressionEnAttente.persiste]
 * est faux, [BilanSuppressionEnAttente.refusee] vrai. [BilanSuppressionEnAttente.persiste] est faux
 * aussi quand l'écriture d'un des trois stores a échoué (disque plein…) : ce store garde alors tout ce
 * qu'il avait, ses médias compris, les deux autres ont pu retirer les leurs
 * ([BilanSuppressionEnAttente.supprimees]), et [BilanSuppressionEnAttente.restantes] le montre. La suppression va au bout même si l'appelant est annulé.
 *
 * La session de saisie OccTax, que l'interface tient au-dessus des écrans, ne fait pas revenir une
 * sortie supprimée : le store ne la recrée plus (SortieStore.supprimerEnAttente). L'interface n'a
 * rien à appeler de plus ; toute nouvelle saisie repart d'une session remise à zéro ou reprise.
 */
suspend fun ServicesGeoNature.supprimerToutCeQuiAttend(): BilanSuppressionEnAttente {
    if (envoiEnCours || !verrouToutCeQuiAttend.prendre(VerrouToutCeQuiAttend.Operation.SUPPRESSION)) {
        return BilanSuppressionEnAttente(ComptesParType(), persiste = false, restantes = envoisEnAttente(), refusee = true)
    }
    try {
        return withContext(NonCancellable) {
            val sorties = sortieStore.supprimerEnAttente()
            val visites = outbox.supprimerEnAttente()
            val stations = occHabStore.supprimerEnAttente()
            // Les médias des seules saisies retirées ; ceux d'un store dont l'écriture a échoué restent.
            mediasOrphelins.supprimer(sorties.orEmpty().flatMap { it.medias() } + visites.orEmpty().flatMap { it.medias() })
            if (!sorties.isNullOrEmpty()) {
                profils.oublierSauf(sortieStore.charger().flatMapTo(HashSet()) { s -> s.observations.map { it.id } })
            }
            BilanSuppressionEnAttente(
                supprimees = ComptesParType(saisies = sorties?.size ?: 0, visites = visites?.size ?: 0, stations = stations ?: 0),
                persiste = sorties != null && visites != null && stations != null,
                restantes = envoisEnAttente(),
            )
        }
    } finally {
        verrouToutCeQuiAttend.rendre()
    }
}

/** L'opération en cours sur tout ce qui attend, depuis les Paramètres : un envoi ou une suppression,
 *  jamais les deux à la fois, ni deux fois la même. Une par [ServicesGeoNature]. */
internal class VerrouToutCeQuiAttend {
    enum class Operation { ENVOI, SUPPRESSION }

    private val enCours = atomic<Operation?>(null)

    /** Prend le verrou pour [operation] ; faux si une opération le tient déjà. */
    fun prendre(operation: Operation): Boolean = enCours.compareAndSet(null, operation)

    fun rendre() {
        enCours.value = null
    }

    val operation: Operation? get() = enCours.value

    val envoi: Boolean get() = enCours.value == Operation.ENVOI
}

/** Les comptes d'un type, saisie par saisie. */
private data class Comptes(val envoyees: Int = 0, val echecs: Int = 0, val nonEnvoyables: Int = 0)

private suspend fun ServicesGeoNature.envoyerSousVerrou(annoncer: (String) -> Unit): BilanEnvoiEnAttente {
    val messages = mutableListOf<String>()
    val occtax = envoyerOcctax(annoncer, messages)
    val suivis = envoyerSuivis(annoncer, messages)
    val occhab = envoyerOccHab(annoncer, messages)
    return BilanEnvoiEnAttente(
        envoyees = ComptesParType(occtax.envoyees, suivis.envoyees, occhab.envoyees),
        echecs = ComptesParType(occtax.echecs, suivis.echecs, occhab.echecs),
        nonEnvoyables = ComptesParType(occtax.nonEnvoyables, suivis.nonEnvoyables, occhab.nonEnvoyables),
        messages = messages.distinct(),
        restantes = envoisEnAttente(),
    )
}

/** Les sorties OccTax envoyables, par [EnvoiSortie][fr.ariegenature.geomys.network.EnvoiSortie]. */
private suspend fun ServicesGeoNature.envoyerOcctax(annoncer: (String) -> Unit, messages: MutableList<String>): Comptes {
    val enAttente = sortieStore.enAttente()
    val envoyables = MesSaisies.envoyables(enAttente)
    val sansEspece = enAttente.size - envoyables.size
    if (sansEspece > 0) messages += messageSansEspece(sansEspece)
    if (envoyables.isEmpty()) return Comptes(nonEnvoyables = sansEspece)
    if (!config.occtaxPeutCreer) {
        messages += messageSansDroit(OCCTAX, "des relevés", envoyables.size)
        return Comptes(nonEnvoyables = sansEspece + envoyables.size)
    }
    val bilan = EnvoiGroupe.envoyerEtCompter(
        envoyables,
        progression = { annoncer("$OCCTAX · $it") },
        envoyerUne = { s -> envoiSortie.envoyerSortieVersGeoNature(s, config).let { it.succes to it.message } },
        apresChaque = {},
    )
    messages += bilan.messages.map { "$OCCTAX : $it" }
    return Comptes(bilan.succes, bilan.echecs, sansEspece)
}

/** Toute la file des Suivis, par [OutboxEnvoi][fr.ariegenature.geomys.network.OutboxEnvoi]. Recomptée
 *  saisie par saisie après l'envoi : son résultat compte les saisies « à compléter » parmi les échecs,
 *  et pas du tout ce qui leur est rattaché. */
private suspend fun ServicesGeoNature.envoyerSuivis(annoncer: (String) -> Unit, messages: MutableList<String>): Comptes {
    val avant = outbox.nonEnvoyees()
    if (avant.isEmpty()) return Comptes()
    annoncer("$SUIVIS · ${MesVisites.PREPARATION_TOUT}")
    val resultat = outboxEnvoi.envoyerTout(config) { envoyees, total, message ->
        annoncer("$SUIVIS · ${MesVisites.progression(envoyees, total, message)}")
    }
    // Les messages de la file, sans les simples succès (« ✅ visite #41 ») ; un succès qui porte un
    // avertissement (doublon possible, état local non enregistré) reste.
    messages += resultat.messages.filter { !it.startsWith("✅") || "⚠" in it }.map { "$SUIVIS : $it" }
    val apres = outbox.tout().associateBy { it.uuid }
    val retenues = retenuesParUneSaisieACompleter(apres.values)
    var envoyees = 0
    var echecs = 0
    var nonEnvoyables = 0
    var rattachees = 0
    for (s in avant) {
        val maintenant = apres[s.uuid] ?: continue
        when {
            maintenant.etat == SaisieEnAttente.Etat.SENT -> envoyees++
            maintenant.uuid in retenues && maintenant.etat != SaisieEnAttente.Etat.ERROR -> {
                nonEnvoyables++
                if (!maintenant.aCompleter) rattachees++
            }
            else -> echecs++
        }
    }
    if (rattachees > 0) messages += messageRattachees(rattachees)
    return Comptes(envoyees, echecs, nonEnvoyables)
}

/** Les saisies OccHab envoyables, par [EnvoiOccHab][fr.ariegenature.geomys.network.EnvoiOccHab]. */
private suspend fun ServicesGeoNature.envoyerOccHab(annoncer: (String) -> Unit, messages: MutableList<String>): Comptes {
    val enAttente = occHabStore.enAttente()
    val envoyables = MesStations.envoyables(enAttente)
    val sansStation = enAttente.size - envoyables.size
    if (sansStation > 0) messages += messageSansStation(sansStation)
    if (envoyables.isEmpty()) return Comptes(nonEnvoyables = sansStation)
    if (!config.occhabPeutCreer) {
        messages += messageSansDroit(OCCHAB, "des stations", envoyables.size)
        return Comptes(nonEnvoyables = sansStation + envoyables.size)
    }
    val bilan = EnvoiGroupe.envoyerEtCompter(
        envoyables,
        progression = { annoncer("$OCCHAB · $it") },
        envoyerUne = { s -> envoiOccHab.envoyerSaisieOccHabVersGeoNature(s, config).let { it.succes to it.message } },
        apresChaque = {},
    )
    messages += bilan.messages.map { "$OCCHAB : $it" }
    return Comptes(bilan.succes, bilan.echecs, sansStation)
}

/** Les saisies pas encore envoyées « à compléter », et celles qui leur sont rattachées (leurs
 *  descendants locaux pas encore envoyés) : l'envoi des Suivis les laisse en attente. */
private fun retenuesParUneSaisieACompleter(toutes: Collection<SaisieEnAttente>): Set<String> {
    val parParent = toutes.groupBy { it.parentUuidLocal }
    val retenues = HashSet<String>()
    val aParcourir = ArrayDeque(toutes.filter { it.aCompleter && it.etat != SaisieEnAttente.Etat.SENT })
    while (aParcourir.isNotEmpty()) {
        val s = aParcourir.removeFirst()
        if (!retenues.add(s.uuid)) continue
        parParent[s.uuid].orEmpty().filter { it.etat != SaisieEnAttente.Etat.SENT }.forEach { aParcourir.addLast(it) }
    }
    return retenues
}

/** Le relevé de tout ce qui attend, sans rien envoyer : pourquoi, et ce qui attend. */
private suspend fun ServicesGeoNature.bilanSansEnvoi(message: String) = BilanEnvoiEnAttente(
    envoyees = ComptesParType(),
    echecs = ComptesParType(),
    nonEnvoyables = ComptesParType(),
    messages = listOf(message),
    restantes = envoisEnAttente(),
)

/** Mène [travail] en lui donnant de quoi annoncer ses étapes, que [progression] reçoit dans le
 *  contexte de l'appelant, quel que soit le fil qui les annonce. Deux étapes trop rapprochées se
 *  fondent en la dernière. */
private suspend fun <R> relayer(progression: (String) -> Unit, travail: suspend (annoncer: (String) -> Unit) -> R): R = coroutineScope {
    val etape = MutableStateFlow<String?>(null)
    val relais = launch {
        etape.collect { texte ->
            if (texte == null) return@collect
            // Une erreur de l'écran n'interrompt pas l'envoi.
            try {
                progression(texte)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }
    try {
        travail { etape.value = it }
    } finally {
        relais.cancel()
    }
}

/** Les médias d'une sortie : ceux de ses observations (dénombrement 0 et suivants) et de sa série. */
private fun Sortie.medias(): List<String> = (observations + listOfNotNull(modeleMono)).flatMap { obs ->
    obs.mediaUrisCounting0 + obs.denombrementsAdditionnels.flatMap { it.mediaUris }
}

/** Les médias d'une saisie des Suivis, sous leurs deux formes. */
private fun SaisieEnAttente.medias(): List<String> = mediasLocaux() + mediasSuivis.orEmpty().map { it.chemin }

private const val NOM_ENVOI = "Envoi de tout ce qui attend"
private const val OCCTAX = "OccTax"
private const val SUIVIS = "Suivis"
private const val OCCHAB = "OccHab"
private const val MESSAGE_SUPPRESSION_EN_COURS = "Une suppression est en cours…"

private fun messageSansEspece(n: Int): String =
    if (n == 1) "$OCCTAX : 1 saisie sans espèce reconnue ne peut pas partir ; complétez-la ou supprimez-la."
    else "$OCCTAX : $n saisies sans espèce reconnue ne peuvent pas partir ; complétez-les ou supprimez-les."

private fun messageSansStation(n: Int): String =
    if (n == 1) "$OCCHAB : 1 saisie sans station ne peut pas partir."
    else "$OCCHAB : $n saisies sans station ne peuvent pas partir."

/** « OccTax : ce compte n'a pas le droit de créer des relevés sur ce serveur ; 2 saisies ne sont pas
 *  parties. » */
private fun messageSansDroit(type: String, objets: String, n: Int): String =
    "$type : ce compte n'a pas le droit de créer $objets sur ce serveur ; " +
        if (n == 1) "1 saisie n'est pas partie." else "$n saisies ne sont pas parties."

private fun messageRattachees(n: Int): String =
    if (n == 1) "$SUIVIS : 1 donnée rattachée à une saisie à compléter ne partira qu'avec elle."
    else "$SUIVIS : $n données rattachées à une saisie à compléter ne partiront qu'avec elle."
