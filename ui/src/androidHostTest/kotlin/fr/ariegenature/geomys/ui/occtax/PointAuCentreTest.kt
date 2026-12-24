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

// Ticket n° 5 : « + » ouvrait le placement d'un point sans rien montrer, alors que « Valider ce point »
// prenait le centre de la carte. Le marqueur s'y montre tant que rien n'est posé.

package fr.ariegenature.geomys.ui.occtax

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.ariegenature.geomys.geo.LatLon
import fr.ariegenature.geomys.occtax.ModeGeom
import fr.ariegenature.geomys.ui.ServicesEssai
import fr.ariegenature.geomys.ui.laisserFinirLeTravailDeFond
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class PointAuCentreTest {

    private val essai = ServicesEssai()
    private val magasin = ViewModelStore()

    @BeforeTest
    fun preparer() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun nettoyer() {
        magasin.clear()
        laisserFinirLeTravailDeFond()
        Dispatchers.resetMain()
        essai.nettoyer()
    }

    private inline fun <reified T : ViewModel> vm(noinline creer: () -> T): T =
        ViewModelProvider.create(magasin, viewModelFactory { initializer { creer() } })[T::class]

    private fun carte(): SaisieMultiViewModel {
        val session = vm { SessionSaisieViewModel(essai.services) }
        return vm { SaisieMultiViewModel(essai.services, session, null) }
    }

    @Test
    fun le_marqueur_se_montre_des_le_plus_et_jusqu_au_premier_toucher() {
        val multi = carte()
        multi.annulerPositionnement()
        assertFalse(multi.pointAuCentre, "rien à placer")

        multi.nouveauReleve()
        assertTrue(multi.pointAuCentre, "dès « + »")

        multi.toucherCarte(LatLon(42.9, 1.6))
        assertFalse(multi.pointAuCentre, "le point posé remplace celui du centre")

        multi.annulerPositionnement()
        assertFalse(multi.pointAuCentre)
        multi.nouveauReleve()
        assertTrue(multi.pointAuCentre, "un nouveau « + » le remontre")
    }

    @Test
    fun une_ligne_ou_un_polygone_n_ont_pas_de_marqueur_au_centre() {
        val multi = carte()
        multi.nouveauReleve()
        multi.changerMode(ModeGeom.LINE)
        assertFalse(multi.pointAuCentre)
        multi.changerMode(ModeGeom.POLYGON)
        assertFalse(multi.pointAuCentre)
        multi.changerMode(ModeGeom.POINT)
        assertTrue(multi.pointAuCentre)
    }

    @Test
    fun valider_sans_toucher_prend_le_centre_ou_etait_le_marqueur() {
        val multi = carte()
        multi.nouveauReleve()
        assertTrue(multi.pointAuCentre)
        multi.validerPosition(LatLon(42.95, 1.61))
        assertFalse(multi.pointAuCentre, "validé, le marqueur s'en va")

        val ouvert = runBlocking { multi.evenements.first() } as EvenementSaisieMulti.OuvrirReleve
        assertEquals(42.95 to 1.61, ouvert.geometrie?.let { it.latitude to it.longitude })
    }
}
