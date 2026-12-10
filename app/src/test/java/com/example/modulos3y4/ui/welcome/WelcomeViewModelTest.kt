package com.example.modulos3y4.ui.welcome

import androidx.work.Data
import androidx.work.WorkInfo
import com.example.modulos3y4.data.IssPosition
import com.example.modulos3y4.data.IssPositionRecord
import com.example.modulos3y4.fakes.FakeIssRepository
import com.example.modulos3y4.fakes.FakeNetworkMonitor
import com.example.modulos3y4.testutil.MainDispatcherRule
import com.example.modulos3y4.work.IssSyncWorker
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WelcomeViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private lateinit var repo: FakeIssRepository
    private lateinit var network: FakeNetworkMonitor
    private lateinit var vm: WelcomeViewModel

    private val position = IssPosition(
        latitude = -33.4489,
        longitude = -70.6693,
        timestamp = 1_764_100_000,
        fetchedAt = 1_764_100_000_000
    )

    @Before
    fun setUp() {
        repo = FakeIssRepository()
        network = FakeNetworkMonitor(online = true)
        vm = WelcomeViewModel(repo, network)
    }

    /**
     * uiState usa WhileSubscribed: sin alguien que lo colecte nunca combina las
     * fuentes y se queda en el valor inicial. Aqui hace de pantalla observando.
     */
    private fun TestScope.observeUiState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
    }

    private fun workInfo(
        state: WorkInfo.State,
        runAttemptCount: Int = 0,
        outputData: Data = Data.EMPTY
    ) = WorkInfo(
        id = UUID.randomUUID(),
        state = state,
        tags = emptySet(),
        outputData = outputData,
        runAttemptCount = runAttemptCount
    )

    // --- Inicio -----------------------------------------------------------------

    @Test
    fun alCrear_reintentaSubirPendientes() {
        assertEquals(1, repo.syncPendingCalls)
    }

    @Test
    fun sinDatos_estadoInicialEnReposo() = runTest {
        observeUiState()

        val state = vm.uiState.value
        assertNull(state.position)
        assertEquals(DownloadStatus.IDLE, state.status)
        assertFalse(state.isBusy)
        assertNull(state.errorMessage)
        assertFalse(state.isPeriodicSyncEnabled)
        assertTrue(state.history.isEmpty())
    }

    @Test
    fun posicionEnRepositorio_seMuestraEnEstado() = runTest {
        observeUiState()

        repo.lastPosition.value = position

        assertEquals(position, vm.uiState.value.position)
    }

    // --- Estado de la descarga ----------------------------------------------------

    @Test
    fun trabajoEnEjecucion_primerIntento_muestraDescargando() = runTest {
        observeUiState()

        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.RUNNING))

        assertEquals(DownloadStatus.DOWNLOADING, vm.uiState.value.status)
        assertTrue(vm.uiState.value.isBusy)
    }

    @Test
    fun trabajoEnEjecucion_conIntentosPrevios_muestraReintentando() = runTest {
        observeUiState()

        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.RUNNING, runAttemptCount = 1))

        assertEquals(DownloadStatus.RETRYING, vm.uiState.value.status)
    }

    @Test
    fun trabajoEncolado_sinRed_muestraEsperandoConexion() = runTest {
        observeUiState()

        network.isOnline.value = false
        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.ENQUEUED))

        assertEquals(DownloadStatus.WAITING_FOR_NETWORK, vm.uiState.value.status)
    }

    @Test
    fun trabajoBloqueado_sinRed_muestraEsperandoConexion() = runTest {
        observeUiState()

        network.isOnline.value = false
        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.BLOCKED))

        assertEquals(DownloadStatus.WAITING_FOR_NETWORK, vm.uiState.value.status)
    }

    @Test
    fun trabajoEncolado_conRed_muestraDescargando() = runTest {
        observeUiState()

        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.ENQUEUED))

        assertEquals(DownloadStatus.DOWNLOADING, vm.uiState.value.status)
    }

    @Test
    fun trabajoEncolado_conRedEIntentosPrevios_muestraReintentando() = runTest {
        observeUiState()

        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.ENQUEUED, runAttemptCount = 2))

        assertEquals(DownloadStatus.RETRYING, vm.uiState.value.status)
    }

    /** La falta de red tiene prioridad: reintentar no avanza si no hay conexion. */
    @Test
    fun trabajoEncolado_sinRedEIntentosPrevios_muestraEsperandoConexion() = runTest {
        observeUiState()

        network.isOnline.value = false
        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.ENQUEUED, runAttemptCount = 2))

        assertEquals(DownloadStatus.WAITING_FOR_NETWORK, vm.uiState.value.status)
    }

    @Test
    fun vuelveLaRed_pasaDeEsperandoADescargando() = runTest {
        observeUiState()
        network.isOnline.value = false
        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.ENQUEUED))
        assertEquals(DownloadStatus.WAITING_FOR_NETWORK, vm.uiState.value.status)

        network.isOnline.value = true

        assertEquals(DownloadStatus.DOWNLOADING, vm.uiState.value.status)
    }

    @Test
    fun trabajoExitoso_quedaEnReposoSinError() = runTest {
        observeUiState()

        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.SUCCEEDED))

        assertEquals(DownloadStatus.IDLE, vm.uiState.value.status)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun variosTrabajos_mandaElUltimo() = runTest {
        observeUiState()

        repo.syncInfo.value = listOf(
            workInfo(WorkInfo.State.FAILED),
            workInfo(WorkInfo.State.RUNNING)
        )

        assertEquals(DownloadStatus.DOWNLOADING, vm.uiState.value.status)
        assertNull(vm.uiState.value.errorMessage)
    }

    // --- Errores ------------------------------------------------------------------

    @Test
    fun trabajoFallido_muestraMensajeDelWorker() = runTest {
        observeUiState()
        val output = Data.Builder().putString(IssSyncWorker.KEY_ERROR, "sin red").build()

        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.FAILED, outputData = output))

        assertEquals("sin red", vm.uiState.value.errorMessage)
        assertEquals(DownloadStatus.IDLE, vm.uiState.value.status)
    }

    @Test
    fun trabajoFallido_sinMensaje_muestraMensajeGenerico() = runTest {
        observeUiState()

        repo.syncInfo.value = listOf(workInfo(WorkInfo.State.FAILED))

        assertEquals("No se pudo completar la descarga", vm.uiState.value.errorMessage)
    }

    // --- Sincronizacion periodica ------------------------------------------------

    @Test
    fun periodicoActivo_marcaLaCasilla() = runTest {
        observeUiState()

        repo.periodicSyncInfo.value = listOf(workInfo(WorkInfo.State.ENQUEUED))

        assertTrue(vm.uiState.value.isPeriodicSyncEnabled)
    }

    @Test
    fun periodicoCancelado_desmarcaLaCasilla() = runTest {
        observeUiState()

        repo.periodicSyncInfo.value = listOf(workInfo(WorkInfo.State.CANCELLED))

        assertFalse(vm.uiState.value.isPeriodicSyncEnabled)
    }

    @Test
    fun cambiarPeriodico_delegaEnElRepositorio() {
        vm.onPeriodicSyncChange(true)
        vm.onPeriodicSyncChange(false)

        assertEquals(listOf(true, false), repo.periodicSyncRequests)
    }

    // --- Acciones del usuario ---------------------------------------------------

    @Test
    fun pulsarDescargar_pideLaDescarga() {
        vm.onDownloadClick()

        assertEquals(1, repo.downloadCalls)
    }

    @Test
    fun guardarConPosicion_guardaEnHistorialYQuedaMarcada() = runTest {
        observeUiState()
        repo.lastPosition.value = position
        assertFalse(vm.uiState.value.isCurrentSaved)

        vm.onSaveCurrentClick()
        advanceUntilIdle()

        assertEquals(listOf(position), repo.saved)
        assertTrue(vm.uiState.value.isCurrentSaved)
        assertEquals(1, vm.uiState.value.pendingSyncCount)
    }

    @Test
    fun guardarSinPosicion_noGuardaNada() = runTest {
        observeUiState()

        vm.onSaveCurrentClick()
        advanceUntilIdle()

        assertTrue(repo.saved.isEmpty())
    }

    @Test
    fun borrarRegistro_delegaElId() = runTest {
        vm.onDeleteRecordClick(42)
        advanceUntilIdle()

        assertEquals(listOf(42L), repo.deletedIds)
    }

    @Test
    fun limpiarHistorial_delegaEnElRepositorio() = runTest {
        vm.onClearHistoryClick()
        advanceUntilIdle()

        assertEquals(1, repo.clearHistoryCalls)
    }

    // --- Historial ----------------------------------------------------------------

    @Test
    fun historial_cuentaSoloLosPendientesDeSubir() = runTest {
        observeUiState()

        repo.history.value = listOf(
            record(id = 1, timestamp = 1, isSynced = true),
            record(id = 2, timestamp = 2, isSynced = false),
            record(id = 3, timestamp = 3, isSynced = false)
        )

        assertEquals(3, vm.uiState.value.history.size)
        assertEquals(2, vm.uiState.value.pendingSyncCount)
    }

    /** La lectura se identifica por la marca de tiempo de la API, no por la descarga. */
    @Test
    fun lecturaYaGuardada_seReconocePorMarcaDeTiempo() = runTest {
        observeUiState()

        repo.lastPosition.value = position
        repo.history.value = listOf(record(id = 1, timestamp = position.timestamp))

        assertTrue(vm.uiState.value.isCurrentSaved)
    }

    private fun record(id: Long, timestamp: Long, isSynced: Boolean = false) = IssPositionRecord(
        id = id,
        latitude = 0.0,
        longitude = 0.0,
        timestamp = timestamp,
        savedAt = 0,
        isSynced = isSynced
    )
}
