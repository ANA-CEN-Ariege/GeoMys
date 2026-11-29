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

package fr.ariegenature.geomys.network

import fr.ariegenature.geomys.ServicesDeTest
import fr.ariegenature.geomys.network.ServeurSimule.Companion.json
import fr.ariegenature.geomys.network.ServeurSimule.Companion.statut
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** L'utilisateur connecté (id_role, nom complet, organisme) que la synchro reprend de son propre
 *  login de la connexion enregistrée, dès ce login (audit du 29 novembre 2026, C9). Elle ne reprenait
 *  jamais l'id_role, et le nom et l'organisme seulement si les nomenclatures répondaient : un
 *  rechargement fait sans test de connexion réussi gardait l'id_role du compte précédent, qui
 *  devenait l'observateur par défaut. */
class UtilisateurDeLaSynchroTest {

    private val t = ServicesDeTest()
    private val s get() = t.services

    @AfterTest
    fun nettoyer() = t.nettoyer()

    /** Un compte tout juste enregistré : son utilisateur reste à découvrir (enregistrerConnexion a
     *  oublié celui du compte précédent). */
    private fun nouveauCompte() = s.config.apply {
        urlServeur = t.serveur.base
        login = "bob"
        motDePasse = "pwd"
        idRoleUtilisateur = -1
        nomUtilisateur = ""
        idOrganisme = -1
    }

    /** Le login rend l'objet `user` [utilisateur] ; [taxonomy] null : les nomenclatures ne répondent
     *  pas (404). */
    private fun serveur(utilisateur: String, taxonomy: String? = null) = t.serveur.router(
        "/api/auth/login" to { json("""{"access_token":"t","user":$utilisateur}""") },
        "/api/nomenclatures/nomenclatures/taxonomy" to { taxonomy?.let { json(it) } ?: statut(404) },
        "/api/occtax/defaultNomenclatures" to { json("""{"SEXE":1}""") },
    )

    @Test
    fun l_utilisateur_est_repris_des_le_login_meme_si_les_nomenclatures_echouent() = runTest {
        val config = nouveauCompte()
        serveur("""{"id_role":21,"id_organisme":4,"nom_complet":"LEROY Bob"}""")
        val (nombre, message) = s.geoNatureSync.synchroniserNomenclatures(config)
        assertEquals(0, nombre)
        assertTrue(message.startsWith("Endpoint taxonomy inaccessible"), message)
        assertEquals(21, config.idRoleUtilisateur)
        assertEquals("LEROY Bob", config.nomUtilisateur)
        assertEquals(4, config.idOrganisme)
    }

    @Test
    fun l_organisme_repris_choisit_les_valeurs_par_defaut_des_nomenclatures() = runTest {
        val config = nouveauCompte()
        serveur(
            """{"id_role":21,"id_organisme":4}""",
            taxonomy = """[{"mnemonique":"SEXE","nomenclatures":[{"id_nomenclature":1,"label_default":"Mâle"}]}]""",
        )
        assertEquals(1, s.geoNatureSync.synchroniserNomenclatures(config).first)
        assertTrue("/api/occtax/defaultNomenclatures?organism=4" in t.serveur.chemins, "${t.serveur.chemins}")
        assertEquals("1", s.nomenclatures.defautPour("SEXE"))
    }

    @Test
    fun un_nom_ou_un_organisme_absents_du_login_ne_remplacent_rien() = runTest {
        // Le même compte, déjà connu par son test de connexion ; ce login-ci ne rend que l'id_role.
        val config = nouveauCompte().apply {
            idRoleUtilisateur = 21
            nomUtilisateur = "LEROY Bob"
            idOrganisme = 4
        }
        serveur("""{"id_role":21}""")
        s.geoNatureSync.synchroniserNomenclatures(config)
        assertEquals(21, config.idRoleUtilisateur)
        assertEquals("LEROY Bob", config.nomUtilisateur)
        assertEquals(4, config.idOrganisme)
    }

    @Test
    fun une_connexion_changee_pendant_le_login_ne_recoit_pas_l_utilisateur_de_l_ancienne() = runTest {
        val config = nouveauCompte()
        // Paramètres enregistre un autre compte pendant que le login de bob est en route.
        t.serveur.routerRequetes { requete ->
            if (requete.url.encodedPath == "/api/auth/login") {
                config.login = "carole"
                json("""{"access_token":"t","user":{"id_role":21,"id_organisme":4,"nom_complet":"LEROY Bob"}}""")
            } else {
                statut(404)
            }
        }
        s.geoNatureSync.synchroniserNomenclatures(config)
        assertEquals(-1, config.idRoleUtilisateur)
        assertEquals("", config.nomUtilisateur)
        assertEquals(-1, config.idOrganisme)
    }
}
