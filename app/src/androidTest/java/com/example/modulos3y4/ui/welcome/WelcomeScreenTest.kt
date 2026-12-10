package com.example.modulos3y4.ui.welcome

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.modulos3y4.data.IssPosition
import com.example.modulos3y4.data.IssPositionRecord
import com.example.modulos3y4.ui.theme.Modulos3y4Theme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba la pantalla de bienvenida sin ViewModel: se le entrega un
 * WelcomeUiState fijo, de modo que no intervienen Room, WorkManager ni red.
 */
@RunWith(AndroidJUnit4::class)
class WelcomeScreenTest {

    @get:Rule val compose = createComposeRule()

    private val position = IssPosition(
        latitude = -33.4489,
        longitude = -70.6693,
        timestamp = 1_764_100_000,
        fetchedAt = 1_764_100_000_000
    )

    private var downloadClicks = 0
    private var saveClicks = 0
    private var clearClicks = 0
    private var logoutClicks = 0
    private val deletedIds = mutableListOf<Long>()
    private val periodicChanges = mutableListOf<Boolean>()

    private fun setContent(uiState: WelcomeUiState) {
        compose.setContent {
            Modulos3y4Theme {
                WelcomeScreen(
                    username = "ana@example.com",
                    uiState = uiState,
                    onDownload = { downloadClicks++ },
                    onPeriodicSyncChange = { periodicChanges += it },
                    onSaveCurrent = { saveClicks++ },
                    onDeleteRecord = { deletedIds += it },
                    onClearHistory = { clearClicks++ },
                    onLogout = { logoutClicks++ }
                )
            }
        }
    }

    /** El contenido esta en un LazyColumn: lo que no cabe en pantalla no existe hasta desplazarse. */
    private fun scrollTo(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
    }

    private fun record(id: Long, isSynced: Boolean) = IssPositionRecord(
        id = id,
        latitude = 10.0 * id,
        longitude = 20.0 * id,
        timestamp = id,
        savedAt = 1_764_100_000_000,
        isSynced = isSynced
    )

    @Test
    fun saludaAlUsuario() {
        setContent(WelcomeUiState())

        compose.onNodeWithText("¡Bienvenido, ana@example.com!").assertIsDisplayed()
    }

    @Test
    fun enReposo_descargarLlamaAlCallback() {
        setContent(WelcomeUiState())

        compose.onNodeWithText("Descargar posición de la ISS").assertIsEnabled().performClick()

        assertEquals(1, downloadClicks)
    }

    @Test
    fun descargando_deshabilitaElBoton() {
        setContent(WelcomeUiState(status = DownloadStatus.DOWNLOADING))

        compose.onNodeWithText("Descargando…").assertIsNotEnabled()
    }

    @Test
    fun sinRed_muestraAvisoDeEspera() {
        setContent(WelcomeUiState(status = DownloadStatus.WAITING_FOR_NETWORK))

        compose.onNodeWithText("Esperando conexión…").assertIsNotEnabled()
        compose.onNodeWithText("Sin conexión. La descarga se reanudará automáticamente.")
            .assertIsDisplayed()
    }

    @Test
    fun conError_muestraElMensaje() {
        setContent(WelcomeUiState(errorMessage = "No se pudo completar la descarga"))

        compose.onNodeWithText("No se pudo completar la descarga").assertIsDisplayed()
    }

    @Test
    fun casillaPeriodica_reflejaEstadoYAvisaAlTocar() {
        setContent(WelcomeUiState(isPeriodicSyncEnabled = false))

        // El Row completo es el toggleable, por eso se busca por su texto.
        compose.onNodeWithText("Actualizar automáticamente")
            .assertIsOff()
            .performClick()

        assertEquals(listOf(true), periodicChanges)
    }

    @Test
    fun casillaPeriodica_activa_seMuestraMarcada() {
        setContent(WelcomeUiState(isPeriodicSyncEnabled = true))

        compose.onNodeWithText("Actualizar automáticamente").assertIsOn()
    }

    @Test
    fun lecturaNueva_sePuedeGuardar() {
        setContent(WelcomeUiState(position = position))

        scrollTo("Guardar en el historial")
        compose.onNodeWithText("Guardar en el historial").assertIsEnabled().performClick()

        assertEquals(1, saveClicks)
    }

    @Test
    fun lecturaYaGuardada_deshabilitaGuardar() {
        setContent(
            WelcomeUiState(
                position = position,
                history = listOf(record(id = 1, isSynced = true).copy(timestamp = position.timestamp))
            )
        )

        scrollTo("Guardada en el historial")
        compose.onNodeWithText("Guardada en el historial").assertIsNotEnabled()
    }

    @Test
    fun historialVacio_muestraIndicacion() {
        setContent(WelcomeUiState())

        scrollTo("Historial")
        compose.onNodeWithText("Aún no has guardado", substring = true).assertIsDisplayed()
    }

    @Test
    fun historialConRegistros_muestraTotalYPendientes() {
        setContent(
            WelcomeUiState(history = listOf(record(1, isSynced = true), record(2, isSynced = false)))
        )

        scrollTo("Historial (2)")
        compose.onNodeWithText("Historial (2)").assertIsDisplayed()
        compose.onNodeWithText("1 pendiente(s) de sincronizar").assertIsDisplayed()
    }

    @Test
    fun borrarTodo_llamaAlCallback() {
        setContent(WelcomeUiState(history = listOf(record(1, isSynced = false))))

        scrollTo("Borrar todo")
        compose.onNodeWithText("Borrar todo").performClick()

        assertEquals(1, clearClicks)
    }

    @Test
    fun eliminarRegistro_entregaSuId() {
        setContent(WelcomeUiState(history = listOf(record(7, isSynced = false))))

        scrollTo("Eliminar")
        compose.onNodeWithText("Eliminar").performClick()

        assertEquals(listOf(7L), deletedIds)
    }

    @Test
    fun cerrarSesion_llamaAlCallback() {
        setContent(WelcomeUiState())

        scrollTo("Cerrar sesión")
        compose.onNodeWithText("Cerrar sesión").performClick()

        assertEquals(1, logoutClicks)
    }

    /** La pantalla recompone al cambiar el estado, como cuando el ViewModel emite. */
    @Test
    fun alCambiarElEstado_seActualizaLaPantalla() {
        var uiState by mutableStateOf(WelcomeUiState(status = DownloadStatus.DOWNLOADING))
        compose.setContent {
            Modulos3y4Theme {
                WelcomeScreen(
                    username = "ana@example.com",
                    uiState = uiState,
                    onDownload = {},
                    onPeriodicSyncChange = {},
                    onSaveCurrent = {},
                    onDeleteRecord = {},
                    onClearHistory = {},
                    onLogout = {}
                )
            }
        }
        compose.onNodeWithText("Descargando…").assertIsDisplayed()

        uiState = WelcomeUiState(position = position)

        compose.onNodeWithText("Descargar posición de la ISS").assertIsEnabled()
        scrollTo("Última lectura")
        compose.onNodeWithText("Última lectura").assertIsDisplayed()
    }
}
