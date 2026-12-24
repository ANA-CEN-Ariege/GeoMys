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

// Porté de GeoMys-Android @ cdd5196 (app/src/main/java/fr/ariegenature/geomys/ui/ConfigGeoNatureFragment.kt) :
// l'état que le fragment posait sur ses vues (visibilité, textes, couleurs) devient un état
// observable ; les règles pures et ce qui touche aux caches sont passés au socle
// (store/ReglesSelectionOcctax, store/ParametresGeoNature).

package fr.ariegenature.geomys.ui.parametres

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.ariegenature.geomys.ServicesGeoNature
import fr.ariegenature.geomys.envoi.BilanEnvoiEnAttente
import fr.ariegenature.geomys.envoi.envoyerToutCeQuiAttend
import fr.ariegenature.geomys.envoi.supprimerToutCeQuiAttend
import fr.ariegenature.geomys.model.GeoNatureDataset
import fr.ariegenature.geomys.model.GeoNatureListe
import fr.ariegenature.geomys.model.GeoNatureObservateur
import fr.ariegenature.geomys.network.EssaiConnexion
import fr.ariegenature.geomys.store.ChangementConnexion
import fr.ariegenature.geomys.store.CompteursCache
import fr.ariegenature.geomys.store.EnvoisEnAttente
import fr.ariegenature.geomys.store.ListeTaxons
import fr.ariegenature.geomys.store.ListesProposees
import fr.ariegenature.geomys.store.MessageListe
import fr.ariegenature.geomys.store.ModeSaisie
import fr.ariegenature.geomys.store.ReglesSelectionOcctax
import fr.ariegenature.geomys.store.TaxonsParListes
import fr.ariegenature.geomys.store.compteursCache
import fr.ariegenature.geomys.store.configurationComplete
import fr.ariegenature.geomys.store.suivisSeuls
import fr.ariegenature.geomys.store.enregistrerConnexion
import fr.ariegenature.geomys.store.envoisEnAttente
import fr.ariegenature.geomys.store.hoteServeur
import fr.ariegenature.geomys.store.normaliserAdresseServeur
import fr.ariegenature.geomys.store.io.listeDepuisJson
import fr.ariegenature.geomys.store.messageListe
import fr.ariegenature.geomys.store.reinitialiserSelectionsOcctax
import fr.ariegenature.geomys.store.taxonsParListes
import fr.ariegenature.geomys.store.texteBandeauRechargement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Nature d'un message de l'écran ; chaque allure lui donne sa couleur. */
enum class NatureMessage {
    /** Texte courant (progression de la synchro, version TaxRef). */
    NEUTRE,
    /** Test de connexion réussi. */
    SUCCES,
    /** Test de connexion échoué. */
    ERREUR,
    /** État à traiter (connexion non testée). */
    AVERTISSEMENT,
    /** Synchro terminée sans erreur. */
    TERMINE,
    /** Synchro terminée avec au moins une étape en échec. */
    ECHEC,
    /** Version TaxRef plus récente disponible sur le serveur. */
    MAJ_DISPONIBLE,
}

data class MessageColore(val texte: String, val nature: NatureMessage)

/** Ce que l'écran doit faire une fois : messages brefs, fermeture, permission de notification. */
sealed interface EvenementParametres {
    data class Toast(val texte: String, val longue: Boolean) : EvenementParametres
    data object Fermer : EvenementParametres
    /** Android 13 et suivants : la notification de la synchro demande une permission. */
    data object DemanderNotifications : EvenementParametres
}

/** L'écran Paramètres (`ConfigGeoNatureFragment`) : connexion au serveur, chargement des données,
 *  sélections par défaut. Tant que la configuration n'est pas complète, on ne peut pas en sortir. */
/** Le refus d'une saisie du champ serveur qui n'est pas une adresse. */
const val ADRESSE_NON_VALIDE = "Adresse du serveur non valide : choisissez un serveur dans la liste, ou saisissez son adresse complète (https://…)."

/** En saisie simplifiée, un compte sans jeu de données d'OccTax : le chemin vers Monitoring. */
const val CONSEIL_SANS_JEU = "Aucun jeu de données OccTax pour ce compte. Pour Monitoring, choisissez le mode de saisie Pro, puis rechargez les données."

class ParametresViewModel(private val services: ServicesGeoNature) : ViewModel() {
    private val config = services.config
    private val taxRef = services.taxRef

    private val _evenements = Channel<EvenementParametres>(Channel.BUFFERED)
    val evenements = _evenements.receiveAsFlow()

    // ─── Connexion ───
    var url by mutableStateOf(config.urlServeur)
        private set
    var login by mutableStateOf(config.login)
        private set
    var motDePasse by mutableStateOf(config.motDePasse)
        private set
    var testEnCours by mutableStateOf(false)
        private set
    var resultatTest by mutableStateOf<MessageColore?>(null)
        private set
    var versionServeur by mutableStateOf<String?>(null)
        private set

    // ─── Chargement des données ───
    var sectionChargerVisible by mutableStateOf(false)
        private set
    var resumeCacheVisible by mutableStateOf(false)
        private set
    var libelleCharger by mutableStateOf("Charger les données")
        private set
    var synchroEnCours by mutableStateOf(false)
        private set
    var texteSynchro by mutableStateOf<MessageColore?>(null)
        private set
    var compteurs by mutableStateOf<CompteursCache?>(null)
        private set
    var versionTaxRef by mutableStateOf<MessageColore?>(null)
        private set
    /** Ligne « Stations OccHab » du résumé : seulement si le module existe sur le serveur. */
    val occhabDisponible: Boolean get() = config.occhabDisponible

    // ─── Sélections par défaut ───
    /** Des données de la connexion courante sont chargées. */
    private var donneesChargees by mutableStateOf(false)

    /** La boîte « Sélections par défaut » : seulement une fois le chargement des données terminé. */
    val sectionDonneesVisible: Boolean get() = donneesChargees && !synchroEnCours

    /** Tous les jeux de données du cache, et ceux qui sont proposés. Aucun n'est choisi d'office. */
    var tousDatasets by mutableStateOf(emptyList<GeoNatureDataset>())
        private set
    var datasets by mutableStateOf(emptyList<GeoNatureDataset>())
        private set
    var datasetChoisi by mutableStateOf<GeoNatureDataset?>(null)
        private set
    /** Les listes de taxons proposées (celle qu'impose le jeu choisi, sinon toutes) ; aucune n'est
     *  choisie d'office. */
    var listes by mutableStateOf(ListesProposees(emptyList(), imposee = false))
        private set
    var listeChoisie by mutableStateOf<GeoNatureListe?>(null)
        private set
    /** Les observateurs proposés ; l'utilisateur connecté est l'observateur par défaut tant qu'aucun
     *  autre n'est ajouté. */
    var observateurs by mutableStateOf(emptyList<GeoNatureObservateur>())
        private set
    /** Les observateurs par défaut (ticket n° 3), dans l'ordre de leur ajout. */
    var observateursChoisis by mutableStateOf(emptyList<GeoNatureObservateur>())
        private set
    /** Tous ceux du serveur, quel que soit le mode. */
    private var tousObservateurs = emptyList<GeoNatureObservateur>()

    /** L'utilisateur connecté, seul choisi, ne se retire pas : il reviendrait aussitôt. */
    val observateursRetirables: Boolean get() = observateursChoisis.singleOrNull()?.idRole != config.idRoleUtilisateur

    /** Saisie simplifiée : il est aussi le seul proposé, son nom suffit. */
    val observateursFiges: Boolean get() = simplifie && !observateursRetirables && observateurs == observateursChoisis
    /** Ce que le cache a de la liste choisie (ou imposée par le jeu choisi). */
    var messageListe by mutableStateOf<MessageListe?>(null)
        private set

    /** Les sélections obligatoires encore vides, marquées de la barre rouge : le jeu de données,
     *  la liste quand le jeu n'en impose pas et qu'il y en a à choisir, l'observateur. Aucune n'est
     *  demandée à un compte qui n'a que Monitoring ([suivisSeuls]). */
    val jddManquant: Boolean get() = !suivisSeuls && datasetChoisi == null
    val listeManquante: Boolean get() = !suivisSeuls && !listes.imposee && listes.listes.isNotEmpty() && listeChoisie == null
    val observateurManquant: Boolean get() = !suivisSeuls && observateursChoisis.isEmpty()
    private var toutesListes = emptyList<GeoNatureListe>()

    // ─── Mode de saisie ───
    /** Pro ou simplifié (demandes du 14 novembre 2026), en tête de l'écran. Il est enregistré
     *  aussitôt, dans les préférences de l'appli et non avec la connexion. */
    var modeSaisie by mutableStateOf(services.preferences.modeSaisie)
        private set

    /** Saisie simplifiée : seule la saisie multi-taxons, et seules ses données au chargement. */
    val simplifie: Boolean get() = modeSaisie == ModeSaisie.SIMPLIFIE

    fun choisirMode(mode: ModeSaisie) {
        services.preferences.modeSaisie = mode
        modeSaisie = mode
        // Retour au mode pro sur des données de la saisie simplifiée : le bandeau invite à recharger.
        bandeau = texteBandeauRechargement(config, taxRef, modePro = !simplifie)
        // Les jeux de données proposés dépendent du mode (jeux personnels en saisie simplifiée).
        restaurerCaches()
        viewModelScope.launch {
            majMessageListe()
            majStatut()
        }
    }

    // ─── Bandeau, statut, dialogue ───
    var bandeau by mutableStateOf<String?>(null)
        private set
    var configurationComplete by mutableStateOf(false)
        private set
    private var suivisSeuls by mutableStateOf(false)
    var taxonsParListes by mutableStateOf<TaxonsParListes?>(null)
        private set


    init {
        // État initial des sections selon les données en cache : la boîte « Chargement des
        // données » reste visible hors ligne (compteurs consultables) ; en première configuration,
        // elle attend une connexion réussie. Tout s'affiche sans attendre TaxRef, dont le
        // chargement complet prend de 10 à 30 s sur un téléphone d'entrée de gamme : seuls les
        // compteurs et le message de la liste l'attendent, à part.
        viewModelScope.launch {
            val donneesPresentes = withContext(Dispatchers.Default) { taxRef.aDesDonnees }
            // Une connexion déjà modifiée pendant cette lecture garde les sections masquées.
            if (!connexionModifiee) {
                sectionChargerVisible = donneesPresentes
                resumeCacheVisible = donneesPresentes
                donneesChargees = donneesPresentes
            }
            libelleCharger = if (donneesPresentes) "Recharger les données" else "Charger les données"
            restaurerCaches()
            majStatut()
            afficherVersionGeoNature()
            bandeau = texteBandeauRechargement(config, taxRef, modePro = !simplifie)
            relancerCompteurs()
            launch { majMessageListe() }
            verifierVersionTaxRef()
        }
        // Reflète une synchro qui tourne ou s'est terminée en arrière-plan, y compris quand on
        // revient sur l'écran en cours de route.
        viewModelScope.launch {
            services.synchro.etat.collect { etat ->
                when {
                    etat.enCours -> {
                        synchroEnCours = true
                        texteSynchro = MessageColore(etat.texte, NatureMessage.NEUTRE)
                        relancerCompteurs()
                    }
                    etat.termine -> terminerSynchro(etat.resume ?: etat.texte, etat.succes)
                }
            }
        }
    }

    /** Version TaxRef du serveur, si la connexion est configurée : un serveur qui répond révèle
     *  « Chargement des données » ; on signale discrètement une version plus récente. */
    private suspend fun verifierVersionTaxRef() {
        if (!config.connexionConfiguree) return
        val version = services.geoNatureSync.verifierVersionTaxRef(config) ?: return
        // La réponse est celle de la connexion enregistrée : elle ne révèle rien d'une connexion modifiée.
        if (connexionModifiee) return
        sectionChargerVisible = true
        val chargee = taxRef.versionSauvegardee ?: return
        versionTaxRef = if (chargee != version) {
            MessageColore("TaxRef v$chargee — maj v$version disponible", NatureMessage.MAJ_DISPONIBLE)
        } else {
            MessageColore("TaxRef v$chargee", NatureMessage.NEUTRE)
        }
    }

    private fun afficherVersionGeoNature() {
        versionServeur = config.versionGeoNatureServeur.takeIf { it.isNotEmpty() }?.let { "Serveur GeoNature v$it" }
    }

    // ─── Saisie de la connexion ───

    fun changerUrl(valeur: String) {
        url = valeur
        // Un autre serveur : le mot de passe enregistré ne lui est pas destiné, « Tester la connexion »
        // le lui envoyait (audit du 14 novembre 2026, M47). Il revient avec l'adresse enregistrée ;
        // un mot de passe tapé ici reste.
        if (!motDePasseTape) motDePasse = if (hoteServeur(valeur) == hoteServeur(config.urlServeur)) config.motDePasse else ""
        refleterEditionConnexion()
    }

    /** Le mot de passe du champ a été tapé ici, et non relu du coffre. */
    private var motDePasseTape = false

    fun changerLogin(valeur: String) {
        login = valeur
        refleterEditionConnexion()
    }

    fun changerMotDePasse(valeur: String) {
        motDePasse = valeur
        motDePasseTape = true
        refleterEditionConnexion()
    }

    /** Identifiant, mot de passe et « Tester la connexion » : seulement une fois le serveur
     *  renseigné (demandes du 13 novembre 2026). */
    val champsConnexionVisibles: Boolean get() = url.isNotBlank()

    /** Avertissement sous l'URL : une adresse en clair `http://`. */
    val urlEnClair: Boolean get() = url.trim().startsWith("http://", ignoreCase = true)

    /** Dès qu'un champ diffère de la connexion ENREGISTRÉE, on « oublie » visuellement l'ancienne :
     *  plus de chargement, de sélections, de résumé ni de versions, et une invitation à tester.
     *  L'invalidation réelle (jeton, caches, sélections) attend l'enregistrement : rien n'est
     *  purgé sur une édition abandonnée. */
    private fun refleterEditionConnexion() {
        if (url == config.urlServeur && login == config.login && motDePasse == config.motDePasse) return
        sectionChargerVisible = false
        donneesChargees = false
        resumeCacheVisible = false
        versionServeur = null
        versionTaxRef = null
        resultatTest = MessageColore("Connexion non testée — cliquez sur « Tester la connexion ».", NatureMessage.AVERTISSEMENT)
    }

    /** La connexion des champs diffère de celle enregistrée. */
    private val connexionModifiee: Boolean
        get() = url != config.urlServeur || login != config.login || motDePasse != config.motDePasse

    /** `sauvegarderChamps` : enregistre la connexion des champs, quand elle ne change ni de serveur ni
     *  de compte (première configuration, mot de passe seul) ; un autre serveur ou un autre compte
     *  passe par [essayerPuisConfirmer]. Rien n'est enregistré si le champ serveur ne porte pas une
     *  adresse : ce qu'on y tape sert aussi à chercher dans la liste (audit du 14 novembre 2026, M46). */
    private fun enregistrerConnexion() {
        if (url.isNotBlank() && normaliserAdresseServeur(url) == null) return
        if (services.enregistrerConnexion(url, login, motDePasse) == ChangementConnexion.IDENTITE) {
            viderSelectionsAffichees()
            ListeTaxons.oublier()
        }
        // L'adresse enregistrée est normalisée : le champ la montre telle quelle.
        url = config.urlServeur
        motDePasseTape = false
    }

    /** Un changement de serveur ou de compte, testé avec succès, qui attend la réponse de l'utilisateur
     *  (audit du 29 novembre 2026, C1) : ce qu'il efface, et ce qui attend encore d'être envoyé. Il
     *  porte la connexion testée, car chaque bouton d'une alerte la ferme aussi, ce qui remet les
     *  champs à la connexion enregistrée. */
    data class ChangementIdentite(
        /** L'adresse enregistrée, normalisée. */
        val ancien: String,
        val ancienLogin: String,
        /** L'adresse testée, normalisée. */
        val nouveau: String,
        val nouveauLogin: String,
        val motDePasse: String,
        val essai: EssaiConnexion,
        val envois: EnvoisEnAttente,
        /** La connexion enregistrée permet l'envoi (mot de passe connu, serveur pris en charge). */
        val envoiPossible: Boolean,
        /** Ce que le dernier « Envoyer » ou « Supprimer » n'a pas fait, ou null. */
        val echec: String? = null,
    ) {
        /** Un autre serveur ; sinon, un autre compte sur le même serveur. */
        val serveur: Boolean get() = ancien != nouveau
        val enAttente: Int get() = envois.saisies + envois.visites + envois.stations
        val titre: String get() = if (serveur) "Changer de serveur ?" else "Changer de compte ?"

        /** Les serveurs sont nommés par leur hôte : une adresse entière, insécable, déformait
         *  l'alerte d'iOS. Deux serveurs du même hôte gardent leur adresse entière. */
        private val hotes: Pair<String, String>
            get() {
                val parHote = (hoteServeur(ancien) ?: ancien) to (hoteServeur(nouveau) ?: nouveau)
                return if (parHote.first != parHote.second) parHote else ancien to nouveau
            }

        /** Le détail par module : les trois ne se voient pas dans les deux modes de saisie. */
        private val detail: String
            get() = listOfNotNull(
                envois.saisies.takeIf { it > 0 }?.let { "OccTax : $it" },
                envois.visites.takeIf { it > 0 }?.let { "Suivis : $it" },
                envois.stations.takeIf { it > 0 }?.let { "OccHab : $it" },
            ).joinToString(", ")

        val message: String
            get() = buildString {
                echec?.let { append(it).append("\n\n") }
                if (serveur) {
                    append("Les sélections et les données chargées depuis ${hotes.first} seront effacées du téléphone. ")
                    append("Il faudra recharger celles de ${hotes.second}.")
                } else {
                    append("Les sélections et les données propres au compte « $ancienLogin » seront effacées du téléphone ; ")
                    append("les taxons restent. Il faudra recharger les données du compte « $nouveauLogin ».")
                }
                if (enAttente == 0) return@buildString
                val pluriel = enAttente > 1
                val change = if (serveur) "change de serveur" else "change de compte"
                append("\n\n⚠ ").append(if (pluriel) "$enAttente saisies attendent" else "1 saisie attend")
                append(" encore d'être envoyée").append(if (pluriel) "s" else "")
                append(if (serveur) " à ${hotes.first}" else " sous le compte « $ancienLogin »").append(" ($detail).")
                if (envoiPossible) {
                    append("\n• « Envoyer » ").append(if (pluriel) "les" else "l'").append(if (pluriel) " envoie" else "envoie")
                    append(" maintenant").append(if (serveur) ", avec le compte « $ancienLogin »" else "").append(", puis $change ;")
                } else {
                    append("\nLa connexion enregistrée ne permet pas de ").append(if (pluriel) "les " else "l'").append("envoyer ")
                    append("(mot de passe inconnu ou serveur non pris en charge).")
                }
                append("\n• « Supprimer » ").append(if (pluriel) "les efface" else "l'efface").append(" du téléphone, puis $change.")
            }

        /** La seconde question, avant une suppression sans retour. Une saisie OccHab ne perd que ses
         *  stations pas encore envoyées : celles déjà envoyées restent (relecture du 29 novembre 2026). */
        val messageSuppression: String
            get() = (if (enAttente > 1) "Les $enAttente saisies en attente ($detail) seront effacées" else "La saisie en attente ($detail) sera effacée") +
                " du téléphone, sans retour possible. Ce qui en était déjà arrivé sur le serveur y reste." +
                (if (envois.stations > 0) " OccHab : seules les stations pas encore envoyées sont effacées ; celles déjà envoyées restent." else "")
    }

    var changementIdentite by mutableStateOf<ChangementIdentite?>(null)
        private set

    /** Le numéro de la question posée. Il change à chaque nouvelle question, même identique à la
     *  précédente, pour que l'alerte d'iOS se présente de nouveau : elle ne le fait que lorsque sa
     *  visibilité passe de faux à vrai, et un « Envoyer » vite répondu (rien d'envoyable, envoi déjà
     *  en cours) remplaçait la question dans la même image, sans alerte (relecture du 29 novembre 2026). */
    var numeroQuestion by mutableIntStateOf(0)
        private set

    private fun poserQuestion(changement: ChangementIdentite) {
        numeroQuestion++
        changementIdentite = changement
    }

    /** La suppression des saisies en attente, à confirmer une seconde fois : elle est sans retour. */
    var suppressionAConfirmer by mutableStateOf<ChangementIdentite?>(null)
        private set

    /** Un envoi ou une suppression des saisies en attente : le texte du voile qui bloque l'écran. */
    var operationEnCours by mutableStateOf<String?>(null)
        private set

    /** « Annuler », et toute fermeture de l'alerte : les champs reviennent à la connexion enregistrée
     *  (demande du 14 novembre 2026), mot de passe compris — celui tapé pour l'autre serveur ou l'autre
     *  compte ne lui est pas destiné. Sans effet après un autre bouton, qui a déjà pris la main. */
    fun annulerChangement() {
        if (changementIdentite == null) return
        changementIdentite = null
        revenirALaConnexionEnregistree()
    }

    /** « Changer » : rien n'attend d'être envoyé. */
    fun confirmerChangement() {
        val changement = changementIdentite ?: return
        changementIdentite = null
        appliquerChangement(changement)
    }

    /** « Envoyer » : les saisies partent avec la connexion ENREGISTRÉE, l'ancienne, vers le serveur et
     *  sous le compte pour lesquels elles ont été faites. Le changement n'a lieu que si tout est parti ;
     *  sinon la question revient, avec ce qui reste. */
    fun envoyerAvantChangement() {
        val changement = changementIdentite ?: return
        changementIdentite = null
        operationEnCours = "Envoi des saisies…"
        viewModelScope.launch {
            val bilan = try {
                services.envoyerToutCeQuiAttend { texte -> viewModelScope.launch { if (operationEnCours != null) operationEnCours = texte } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } finally {
                operationEnCours = null
            }
            when {
                bilan == null ->
                    poserQuestion(changement.copy(echec = "L'envoi a échoué : rien n'a changé."))
                bilan.toutEstParti -> {
                    val n = bilan.envoyees.total
                    if (n > 0) _evenements.send(EvenementParametres.Toast(if (n > 1) "$n saisies envoyées." else "1 saisie envoyée.", longue = false))
                    appliquerChangement(changement)
                }
                else -> poserQuestion(changement.copy(envois = bilan.restantes, echec = texteEnvoiIncomplet(bilan)))
            }
        }
    }

    private fun texteEnvoiIncomplet(bilan: BilanEnvoiEnAttente): String {
        val restantes = bilan.restantes.let { it.saisies + it.visites + it.stations }
        val envoyees = bilan.envoyees.total
        return buildString {
            append("Envoi incomplet : ")
            if (envoyees > 0) append(if (envoyees > 1) "$envoyees saisies envoyées, " else "1 saisie envoyée, ")
            append(if (restantes > 1) "$restantes restent à envoyer." else "1 reste à envoyer.")
            bilan.messages.distinct().take(3).forEach { append("\n").append(it) }
        }
    }

    /** « Supprimer » : une seconde question, la suppression étant sans retour. */
    fun demanderSuppression() {
        val changement = changementIdentite ?: return
        changementIdentite = null
        suppressionAConfirmer = changement
    }

    /** La seconde question refusée, ou fermée : retour au choix Envoyer / Supprimer / Annuler. */
    fun annulerSuppression() {
        val changement = suppressionAConfirmer ?: return
        suppressionAConfirmer = null
        poserQuestion(changement)
    }

    /** Suppression confirmée : les saisies en attente quittent le téléphone, puis le changement a lieu.
     *  Refusée (un envoi tourne) ou inachevée (une écriture a échoué, après que d'autres ont pu
     *  réussir), la connexion ne change pas et la question revient, avec ce qui reste et la raison. */
    fun confirmerSuppression() {
        val changement = suppressionAConfirmer ?: return
        suppressionAConfirmer = null
        operationEnCours = "Suppression des saisies…"
        viewModelScope.launch {
            val bilan = try {
                services.supprimerToutCeQuiAttend()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } finally {
                operationEnCours = null
            }
            if (bilan != null && bilan.persiste && !bilan.restantes.auMoinsUn) {
                // Sans nombre : une saisie OccHab peut ne perdre que ses stations pas encore envoyées.
                if (bilan.supprimees.total > 0) _evenements.send(EvenementParametres.Toast("Saisies en attente supprimées du téléphone.", longue = false))
                appliquerChangement(changement)
            } else {
                val effacees = bilan?.supprimees?.total ?: 0
                val raison = when {
                    bilan?.refusee == true -> "Un envoi est en cours : rien n'a été supprimé. Réessayez quand il sera terminé."
                    effacees > 0 -> "Suppression incomplète (espace de stockage ?) : " +
                        (if (effacees > 1) "$effacees saisies ont été effacées" else "1 saisie a été effacée") +
                        ", l'écriture des autres a échoué. La connexion n'a pas changé."
                    else -> "La suppression n'a pas abouti (espace de stockage ?) : rien n'a été effacé, la connexion n'a pas changé."
                }
                poserQuestion(changement.copy(envois = bilan?.restantes ?: changement.envois, echec = raison))
            }
        }
    }

    /** Le changement testé et accepté. L'enregistrement purge l'ancienne identité : sélections, caches
     *  du compte, utilisateur connecté, et tout ce que la synchro a chargé si le serveur change ; puis
     *  l'essai réussi écrit la nouvelle (utilisateur, version, compatibilité). */
    private fun appliquerChangement(changement: ChangementIdentite) {
        services.enregistrerConnexion(changement.nouveau, changement.nouveauLogin, changement.motDePasse)
        services.auth.enregistrerEssai(config, changement.essai)
        viderSelectionsAffichees()
        ListeTaxons.oublier()
        url = config.urlServeur
        login = config.login
        motDePasse = config.motDePasse
        motDePasseTape = false
        resultatTest = MessageColore(changement.essai.message, NatureMessage.SUCCES)
        viewModelScope.launch { apresTestReussi() }
    }

    /** Les champs reviennent à la connexion enregistrée, et l'écran à ce qu'il montrait avant
     *  l'édition : la boîte de chargement, les sélections, le résumé et les versions. */
    private fun revenirALaConnexionEnregistree() {
        url = config.urlServeur
        login = config.login
        motDePasse = config.motDePasse
        motDePasseTape = false
        resultatTest = null
        viewModelScope.launch {
            val donneesPresentes = withContext(Dispatchers.Default) { taxRef.aDesDonnees }
            if (connexionModifiee) return@launch
            sectionChargerVisible = donneesPresentes
            resumeCacheVisible = donneesPresentes
            donneesChargees = donneesPresentes
            restaurerCaches()
            afficherVersionGeoNature()
            majStatut()
            verifierVersionTaxRef()
        }
    }

    private fun viderSelectionsAffichees() {
        tousDatasets = emptyList()
        datasets = emptyList()
        datasetChoisi = null
        toutesListes = emptyList()
        listes = ListesProposees(emptyList(), imposee = false)
        listeChoisie = null
        observateurs = emptyList()
        observateursChoisis = emptyList()
        tousObservateurs = emptyList()
    }

    /** « Tester la connexion ». Une saisie qui n'est pas une adresse est refusée sans rien enregistrer.
     *  Un autre serveur ou un autre compte que ceux enregistrés passe par [essayerPuisConfirmer] ;
     *  sinon (première configuration, mot de passe seul), la connexion s'enregistre puis se teste, et
     *  un mot de passe changé hors réseau reste enregistré (M29). */
    fun testerConnexion() {
        if (testEnCours || operationEnCours != null) return
        val adresse = normaliserAdresseServeur(url)
        if (adresse == null) {
            resultatTest = MessageColore(ADRESSE_NON_VALIDE, NatureMessage.ERREUR)
            return
        }
        val ancienne = normaliserAdresseServeur(config.urlServeur)
        if (ancienne == null || (ancienne == adresse && login == config.login)) {
            lancerTest()
            return
        }
        essayerPuisConfirmer(ancienne, adresse)
    }

    /** Un autre serveur ou un autre compte (audit du 29 novembre 2026, C1) : la connexion des champs
     *  est testée SANS être enregistrée. Un échec (faute de frappe, pas de réseau) ne change rien : les
     *  données et les sélections de la connexion enregistrée restent. Une réussite demande confirmation
     *  s'il y a quelque chose à perdre, des données chargées ou des saisies qui attendent d'être
     *  envoyées (M46, M49) ; sinon elle s'applique aussitôt (demande du 15 novembre 2026). */
    private fun essayerPuisConfirmer(ancienne: String, adresse: String) {
        if (services.synchro.actif) {
            _evenements.trySend(
                EvenementParametres.Toast("Chargement des données en cours : changez de connexion une fois qu'il est terminé.", longue = true),
            )
            return
        }
        val nouveauLogin = login
        val nouveauMotDePasse = motDePasse
        testEnCours = true
        resultatTest = null
        viewModelScope.launch {
            val essai = services.auth.essayerConnexion(
                adresse, nouveauLogin, nouveauMotDePasse,
                // Un autre serveur sera jugé sur sa propre version, pas sur celle de l'ancien.
                compatibleSiVersionNonLue = ancienne != adresse || config.serveurCompatible,
            )
            testEnCours = false
            // Les champs ont changé pendant le test : ce résultat ne vaut plus pour eux.
            if (normaliserAdresseServeur(url) != adresse || login != nouveauLogin || motDePasse != nouveauMotDePasse) return@launch
            if (!essai.succes) {
                resultatTest = MessageColore(essai.message, NatureMessage.ERREUR)
                return@launch
            }
            val envois = services.envoisEnAttente()
            val charge = config.datasetsCacheJson.isNotEmpty() || config.listesCacheJson.isNotEmpty() ||
                config.observateursCacheJson.isNotEmpty() || withContext(Dispatchers.Default) { taxRef.aDesDonnees }
            val changement = ChangementIdentite(
                ancien = ancienne,
                ancienLogin = config.login,
                nouveau = adresse,
                nouveauLogin = nouveauLogin,
                motDePasse = nouveauMotDePasse,
                essai = essai,
                envois = envois,
                envoiPossible = config.connexionConfiguree,
            )
            if (envois.auMoinsUn || charge) poserQuestion(changement) else appliquerChangement(changement)
        }
    }

    private fun lancerTest() {
        enregistrerConnexion()
        testEnCours = true
        resultatTest = null
        viewModelScope.launch {
            val (succes, message) = services.auth.testerConnexion(config)
            testEnCours = false
            resultatTest = MessageColore(message, if (succes) NatureMessage.SUCCES else NatureMessage.ERREUR)
            if (succes) apresTestReussi() else majStatut()
        }
    }

    /** Connexion réussie : seul « Charger les données » apparaît, sans chargement automatique. Les
     *  sélections et le résumé ne reviennent que si les données de cette connexion sont chargées (pas
     *  après un changement d'identité, qui vide leurs caches). */
    private suspend fun apresTestReussi() {
        sectionChargerVisible = true
        afficherVersionGeoNature()
        val donnees = withContext(Dispatchers.Default) { taxRef.aDesDonnees } &&
            (config.datasetsCacheJson.isNotEmpty() || config.aucunJeuOcctax)
        donneesChargees = donnees
        resumeCacheVisible = donnees
        if (donnees) restaurerCaches()
        majStatut()
    }

    // ─── Chargement des données ───

    /** « Charger les données » ; [forcerTaxRef] : appui long, rechargement complet des taxons même
     *  à version inchangée. La synchro tourne hors de l'écran (service au premier plan sous
     *  Android, tâche de fond sous iOS) ; l'écran suit son état. */
    fun charger(forcerTaxRef: Boolean = false) {
        // Une connexion modifiée se teste d'abord : charger l'enregistrait sans test ni confirmation
        // (audit du 29 novembre 2026, C4). Charger ne touche plus à la connexion enregistrée.
        if (connexionModifiee) {
            _evenements.trySend(EvenementParametres.Toast("Connexion modifiée : testez-la avant de charger les données.", longue = true))
            return
        }
        if (forcerTaxRef) _evenements.trySend(EvenementParametres.Toast("Rechargement complet forcé (taxons)", longue = false))
        _evenements.trySend(EvenementParametres.DemanderNotifications)
        services.synchro.accuserReception()
        synchroEnCours = true
        texteSynchro = MessageColore(
            if (forcerTaxRef) "Rechargement complet (taxons forcés)…" else "Démarrage de la synchronisation…",
            NatureMessage.NEUTRE,
        )
        services.synchro.lancer(forcerTaxRef, occtaxSeul = simplifie)
    }

    private suspend fun terminerSynchro(texte: String, succes: Boolean) {
        // Le menu se repeuple depuis les caches neufs.
        ListeTaxons.oublier()
        restaurerCaches()
        listeEnAttente?.let { (choisie, precedente) ->
            listeEnAttente = null
            if (precedente != null && listeChoisie?.id == choisie.id && choisie.id !in taxRef.listesSynchronisees) {
                config.taxaListeId = precedente.id.toString()
                listeChoisie = precedente
                _evenements.trySend(
                    EvenementParametres.Toast("Liste « ${choisie.nom} » non chargée (pas de réseau ?) : la liste « ${precedente.nom} » reste choisie.", longue = true),
                )
            }
        }
        synchroEnCours = false
        texteSynchro = MessageColore(
            texte.trim().ifBlank { "Chargement terminé" },
            if (succes) NatureMessage.TERMINE else NatureMessage.ECHEC,
        )
        majStatut()
        // Une connexion modifiée pendant le chargement garde les sections masquées, jusqu'à son test.
        if (withContext(Dispatchers.Default) { taxRef.aDesDonnees } && !connexionModifiee) {
            resumeCacheVisible = true
            donneesChargees = true
            libelleCharger = "Recharger les données"
        }
        bandeau = texteBandeauRechargement(config, taxRef, modePro = !simplifie)
        // L'état terminal est consommé : il ne se rejouera pas à la prochaine ouverture.
        services.synchro.accuserReception()
        // Ce qui lit TaxRef en entier (non rechargé, il n'est peut-être pas encore en mémoire), à part.
        relancerCompteurs()
        viewModelScope.launch { majMessageListe() }
    }

    /** La question « Vider le cache ? » est posée. */
    var confirmationVidage by mutableStateOf(false)
        private set

    /** « Vider le cache » : une question d'abord. Un toucher effaçait tout, et sans réseau, plus
     *  aucune saisie n'était possible avant un nouveau chargement. */
    fun demanderVidage() {
        confirmationVidage = true
    }

    fun fermerVidage() {
        confirmationVidage = false
    }

    /** Vidage confirmé : caches synchronisés et sélections, comme un retour à zéro. Les saisies en
     *  attente d'envoi restent. */
    fun viderLeCache() {
        confirmationVidage = false
        services.cachesSynchronises.viderCachesSynchronises()
        ListeTaxons.oublier()
        config.reinitialiserSelectionsOcctax()
        viderSelectionsAffichees()
        libelleCharger = "Charger les données"
        resumeCacheVisible = false
        donneesChargees = false
        viewModelScope.launch {
            majCompteurs()
            majMessageListe()
            majStatut()
        }
    }

    /** « Détails » : le contenu du cache regroupé par liste, ou un message s'il n'y a rien. */
    fun montrerTaxonsParListes() {
        viewModelScope.launch {
            val contenu = services.taxonsParListes()
            if (contenu == null) {
                _evenements.send(EvenementParametres.Toast("Aucun taxon en cache (ou appartenance aux listes non synchronisée).", longue = true))
            } else {
                taxonsParListes = contenu
            }
        }
    }

    fun fermerTaxonsParListes() {
        taxonsParListes = null
    }

    // ─── Sélections ───

    /** Le jeu de données par défaut, obligatoire ; null le retire (croix de la pastille sous iOS). */
    fun choisirDataset(dataset: GeoNatureDataset?) {
        config.idDataset = dataset?.id?.toString() ?: ""
        config.nomDataset = dataset?.nom ?: ""
        datasetChoisi = dataset
        appliquerListes()
        viewModelScope.launch {
            majMessageListe()
            majStatut()
        }
    }

    /** La liste choisie qui attend son chargement, et la précédente, chargée : si le chargement échoue
     *  (hors réseau), la précédente revient. Sans elle, la configuration restait incomplète et
     *  Paramètres ne se quittait plus (audit du 21 octobre, M30). */
    private var listeEnAttente: Pair<GeoNatureListe, GeoNatureListe?>? = null

    /** La liste de taxons par défaut, obligatoire ; null la retire (croix de la pastille sous iOS). */
    fun choisirListe(liste: GeoNatureListe?) {
        val precedente = listeChoisie
        config.taxaListeId = liste?.id?.toString() ?: ""
        listeChoisie = liste
        // La synchro ne charge que les listes utiles (21 octobre) : une liste choisie qui n'est pas
        // sur le téléphone se télécharge aussitôt, avec le reste des données.
        if (liste != null && !synchroEnCours && liste.id !in taxRef.listesSynchronisees) {
            listeEnAttente = liste to precedente?.takeIf { it.id in taxRef.listesSynchronisees }
            _evenements.trySend(EvenementParametres.Toast("Chargement de la liste « ${liste.nom} »…", longue = false))
            charger()
            return
        }
        viewModelScope.launch {
            majMessageListe()
            majStatut()
        }
    }

    /** Ajoute l'observateur proposé n° [position] à ceux par défaut ; déjà choisi, il garde son rang. */
    fun ajouterObservateur(position: Int) {
        val ajoute = observateurs.getOrNull(position)?.takeIf { it !in observateursChoisis } ?: return
        definirObservateurs(observateursChoisis + ajoute)
    }

    /** Le dernier retiré ramène l'utilisateur connecté. */
    fun retirerObservateur(id: Int) = definirObservateurs(observateursChoisis.filter { it.idRole != id })

    private fun definirObservateurs(liste: List<GeoNatureObservateur>) {
        config.definirObservateursDefaut(liste)
        observateursChoisis = ReglesSelectionOcctax.observateursChoisis(liste, tousObservateurs, config.idRoleUtilisateur)
        viewModelScope.launch { majStatut() }
    }

    /** Repeuple les trois choix depuis les caches JSON des réglages et purge les sélections
     *  fantômes. Un cache vide (rien chargé) ne purge rien. Rien n'est choisi d'office, sauf
     *  l'observateur : l'utilisateur connecté. */
    private fun restaurerCaches() {
        val tous = listeDepuisJson(GeoNatureDataset.serializer(), config.datasetsCacheJson)
        if (tous.isNotEmpty()) {
            tousDatasets = tous
            val proposes = ReglesSelectionOcctax.datasetsProposes(tous, config.datasetsCreablesOcctax)
            // Saisie simplifiée : seuls les jeux personnels de l'utilisateur sont au menu, s'il en a.
            datasets = if (simplifie) ReglesSelectionOcctax.datasetsPersonnels(proposes, config.idRoleUtilisateur) else proposes
            // Le jeu déjà choisi se juge sur tout ce que le serveur propose : passer d'un mode à
            // l'autre ne l'efface pas.
            var valide = ReglesSelectionOcctax.datasetValide(config.idDataset, proposes)
            // Un seul jeu personnel et rien de choisi : c'est lui, l'amateur n'a pas à le chercher.
            if (valide == null && simplifie && datasets.size == 1 && datasets.size < proposes.size) valide = datasets.single()
            if (valide != null) {
                config.idDataset = valide.id.toString()
                config.nomDataset = valide.nom
            } else if (config.idDataset.isNotEmpty() || config.nomDataset.isNotEmpty()) {
                config.idDataset = ""
                config.nomDataset = ""
            }
            datasetChoisi = valide
        }
        val listesCache = listeDepuisJson(GeoNatureListe.serializer(), config.listesCacheJson)
        if (listesCache.isNotEmpty()) {
            toutesListes = listesCache
            if (ReglesSelectionOcctax.listeChoisie(config.taxaListeId, listesCache) == null) config.taxaListeId = ""
        }
        appliquerListes()
        val observateursCache = listeDepuisJson(GeoNatureObservateur.serializer(), config.observateursCacheJson)
        val proposes = ReglesSelectionOcctax.observateursProposes(observateursCache, config.idRoleUtilisateur, config.nomUtilisateur)
        // Saisie simplifiée : seul l'utilisateur connecté est au menu.
        observateurs = if (simplifie) ReglesSelectionOcctax.observateursSimplifies(proposes, config.idRoleUtilisateur) else proposes
        tousObservateurs = proposes
        // Ceux déjà choisis se jugent sur tous ceux du serveur : changer de mode ne les efface pas.
        val choisis = config.observateursDefautChoisis
        if (observateursCache.isNotEmpty()) {
            val restants = choisis.filter { c -> proposes.any { it.idRole == c.idRole } }
            if (restants != choisis) config.definirObservateursDefaut(restants)
        }
        observateursChoisis = ReglesSelectionOcctax.observateursChoisis(choisis, proposes, config.idRoleUtilisateur)
    }

    /** Les listes proposées pour le jeu choisi (celle qu'il impose, ou toutes) et la liste choisie. */
    private fun appliquerListes() {
        val proposees = ReglesSelectionOcctax.listesProposees(toutesListes, datasetChoisi)
        // Saisie simplifiée : seule la liste de la saisie d'OccTax est au menu, si elle existe.
        listes = if (simplifie) ReglesSelectionOcctax.listesSimplifiees(proposees, config.occtaxIdListeTaxons) else proposees
        // La liste déjà choisie se juge sur toutes les listes : changer de mode ne l'efface pas.
        listeChoisie = ReglesSelectionOcctax.listeChoisie(config.taxaListeId, toutesListes)
        // Elle est seule au menu et rien n'est choisi : c'est elle, l'amateur n'a pas à la chercher.
        if (simplifie && listeChoisie == null && !listes.imposee && listes.listes.size == 1 && toutesListes.size > 1) {
            listeChoisie = listes.listes.single().also { config.taxaListeId = it.id.toString() }
        }
    }

    // ─── Statut ───

    private suspend fun majStatut() {
        val (seuls, complete) = withContext(Dispatchers.Default) { services.suivisSeuls to services.configurationComplete() }
        suivisSeuls = seuls
        configurationComplete = complete
    }

    private suspend fun majCompteurs() {
        compteurs = services.compteursCache()
    }

    private var tacheCompteurs: Job? = null

    /** Recompte les caches à part, le dernier compte l'emportant : il charge TaxRef s'il ne l'est pas
     *  encore, et ni l'écran ni le suivi de la synchro n'attendent ce chargement. */
    private fun relancerCompteurs() {
        tacheCompteurs?.cancel()
        tacheCompteurs = viewModelScope.launch { majCompteurs() }
    }

    /** Ce que le cache a de la liste choisie, ou de celle qu'impose le jeu choisi ; rien sans choix. */
    private suspend fun majMessageListe() {
        val id = datasetChoisi?.idTaxaList ?: config.taxaListeId.trim().toIntOrNull()
        messageListe = withContext(Dispatchers.Default) { messageListe(taxRef, id) }
    }

    // ─── Sortie ───

    /** En saisie simplifiée (le mode d'une nouvelle installation), les protocoles ne sont pas chargés :
     *  sans jeu de données d'OccTax à choisir, seul le mode pro mène à Monitoring. Null sinon. */
    private fun conseilSansJeu(): String? =
        if (simplifie && config.connexionConfiguree && taxRef.versionSauvegardee != null && config.aucunJeuOcctax) CONSEIL_SANS_JEU else null

    /** Coche « Valider et fermer » : enregistre la connexion, puis ferme si la configuration est
     *  complète, sinon dit ce qui manque. */
    fun valider() {
        // Un test, un envoi ou une suppression en cours : la coche attend leur fin.
        if (testEnCours || operationEnCours != null) return
        viewModelScope.launch {
            if (connexionModifiee) {
                // Une connexion modifiée mais jamais testée ne remplace pas une configuration complète :
                // l'enregistrer effaçait les données de l'ancien serveur (audit du 14 novembre 2026, M46).
                majStatut()
                if (configurationComplete) {
                    url = config.urlServeur
                    login = config.login
                    motDePasse = config.motDePasse
                    motDePasseTape = false
                    _evenements.send(EvenementParametres.Toast("Connexion modifiée mais non testée : la connexion précédente est conservée.", longue = true))
                    _evenements.send(EvenementParametres.Fermer)
                    return@launch
                }
                // Configuration incomplète. Une adresse vide ou invalide ne s'enregistre pas : vide, elle
                // effaçait tout. Un autre serveur ou un autre compte prend la même porte que « Tester la
                // connexion » : la coche l'enregistrait sans test ni confirmation (audit du 29 novembre
                // 2026, C4), même avec des données chargées ou des saisies en attente.
                val adresse = normaliserAdresseServeur(url)
                if (adresse == null) {
                    resultatTest = MessageColore(ADRESSE_NON_VALIDE, NatureMessage.ERREUR)
                    _evenements.send(EvenementParametres.Toast(ADRESSE_NON_VALIDE, longue = true))
                    return@launch
                }
                val ancienne = normaliserAdresseServeur(config.urlServeur)
                if (ancienne != null && (ancienne != adresse || login != config.login)) {
                    essayerPuisConfirmer(ancienne, adresse)
                    return@launch
                }
                enregistrerConnexion()
            }
            majStatut()
            if (configurationComplete) {
                _evenements.send(EvenementParametres.Fermer)
            } else {
                _evenements.send(
                    EvenementParametres.Toast(
                        conseilSansJeu() ?: ("Configuration incomplète : renseignez la connexion, chargez les données, " +
                            "puis choisissez jeu de données / liste / observateur."),
                        longue = true,
                    )
                )
            }
        }
    }

    /** Retour système d'Android : bloqué tant que la configuration n'est pas complète. La connexion
     *  saisie n'est pas enregistrée (comme sous Android). */
    fun retour() {
        // Un envoi ou une suppression en cours : l'écran ne se ferme pas, ce qui l'interromprait.
        if (operationEnCours != null) return
        viewModelScope.launch {
            majStatut()
            if (configurationComplete) {
                _evenements.send(EvenementParametres.Fermer)
            } else {
                _evenements.send(
                    EvenementParametres.Toast(
                        conseilSansJeu() ?: "Complétez la configuration (connexion, données, sélections) pour accéder à l'application.",
                        longue = true,
                    )
                )
            }
        }
    }
}
