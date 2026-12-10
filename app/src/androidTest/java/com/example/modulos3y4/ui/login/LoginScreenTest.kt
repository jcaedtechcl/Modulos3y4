package com.example.modulos3y4.ui.login

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.modulos3y4.data.AuthOutcome
import com.example.modulos3y4.ui.theme.Modulos3y4Theme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba la pantalla de login en un dispositivo real, sin Firebase: onLogin y
 * onRegister son lambdas que el test controla y que registran con que se llamaron.
 */
@RunWith(AndroidJUnit4::class)
class LoginScreenTest {

    @get:Rule val compose = createComposeRule()

    private fun setContent(
        onLogin: suspend (String, String) -> AuthOutcome = { _, _ -> AuthOutcome.Error("") },
        onRegister: suspend (String, String) -> AuthOutcome = { _, _ -> AuthOutcome.Error("") },
        onSuccess: (String) -> Unit = {}
    ) {
        compose.setContent {
            Modulos3y4Theme {
                LoginScreen(onLogin = onLogin, onRegister = onRegister, onSuccess = onSuccess)
            }
        }
    }

    private fun typeCredentials(email: String, password: String) {
        compose.onNodeWithText("Correo electrónico").performTextInput(email)
        compose.onNodeWithText("Contraseña").performTextInput(password)
    }

    @Test
    fun muestraFormularioVacio() {
        setContent()

        compose.onNodeWithText("Iniciar sesión").assertIsDisplayed()
        compose.onNodeWithText("Ingresar").assertIsEnabled()
        compose.onNodeWithText("Crear cuenta").assertIsEnabled()
    }

    @Test
    fun ingresarCorrecto_enviaCredencialesYNotificaExito() {
        var credentials: Pair<String, String>? = null
        var loggedEmail: String? = null
        setContent(
            onLogin = { email, password ->
                credentials = email to password
                AuthOutcome.Success(email)
            },
            onSuccess = { loggedEmail = it }
        )

        typeCredentials("ana@example.com", "secreto123")
        compose.onNodeWithText("Ingresar").performClick()
        compose.waitForIdle()

        assertEquals("ana@example.com" to "secreto123", credentials)
        assertEquals("ana@example.com", loggedEmail)
    }

    @Test
    fun ingresarIncorrecto_muestraErrorYNoNotificaExito() {
        var loggedEmail: String? = null
        setContent(
            onLogin = { _, _ -> AuthOutcome.Error("Correo o contraseña incorrectos") },
            onSuccess = { loggedEmail = it }
        )

        typeCredentials("ana@example.com", "malaclave")
        compose.onNodeWithText("Ingresar").performClick()

        compose.onNodeWithText("Correo o contraseña incorrectos").assertIsDisplayed()
        assertNull(loggedEmail)
    }

    @Test
    fun crearCuenta_usaRegistroYNoLogin() {
        var loginCalls = 0
        var registered: String? = null
        setContent(
            onLogin = { _, _ -> loginCalls++; AuthOutcome.Error("") },
            onRegister = { email, _ ->
                registered = email
                AuthOutcome.Success(email)
            }
        )

        typeCredentials("nuevo@example.com", "secreto123")
        compose.onNodeWithText("Crear cuenta").performClick()
        compose.waitForIdle()

        assertEquals("nuevo@example.com", registered)
        assertEquals(0, loginCalls)
    }

    /** Evita dobles envios mientras Firebase responde. */
    @Test
    fun mientrasEspera_deshabilitaLosBotones() {
        val response = CompletableDeferred<AuthOutcome>()
        setContent(onLogin = { _, _ -> response.await() })

        typeCredentials("ana@example.com", "secreto123")
        compose.onNodeWithText("Ingresar").performClick()

        compose.onNodeWithText("Ingresar").assertIsNotEnabled()
        compose.onNodeWithText("Crear cuenta").assertIsNotEnabled()

        response.complete(AuthOutcome.Error("Sin conexión"))

        compose.onNodeWithText("Sin conexión").assertIsDisplayed()
        compose.onNodeWithText("Ingresar").assertIsEnabled()
    }
}
