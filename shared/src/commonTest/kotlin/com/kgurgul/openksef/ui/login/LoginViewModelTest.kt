/*
 * Copyright KG Soft
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kgurgul.openksef.ui.login

// Zmodyfikowano na potrzeby KSeF Buddy (2026). Zob. NOTICE.

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.data.BuddyProfileProvider
import com.kgurgul.openksef.buddy.data.InMemoryBuddyProfileProvider
import com.kgurgul.openksef.buddy.domain.AvailableKsefEnvironments
import com.kgurgul.openksef.common.TestDispatchersProvider
import com.kgurgul.openksef.common.UiText
import com.kgurgul.openksef.data.SessionHolder
import com.kgurgul.openksef.data.local.SecureTokenStorage
import com.kgurgul.openksef.data.local.TokenStore
import com.kgurgul.openksef.data.remote.KsefApi
import com.kgurgul.openksef.data.remote.KsefAuthenticator
import com.kgurgul.openksef.data.remote.KsefCrypto
import com.kgurgul.openksef.data.repository.KsefRepository
import com.kgurgul.openksef.domain.biometric.BiometricAuthenticator
import com.kgurgul.openksef.domain.biometric.BiometricPromptText
import com.kgurgul.openksef.domain.biometric.BiometricResult
import com.kgurgul.openksef.domain.model.KsefEnvironment
import com.kgurgul.openksef.domain.result.AuthenticateBiometricInteractor
import com.kgurgul.openksef.domain.result.GetSavedCredentialsInteractor
import com.kgurgul.openksef.domain.result.InitSessionInteractor
import com.kgurgul.openksef.domain.result.IsBiometricAvailableInteractor
import com.kgurgul.openksef.domain.result.PersistCredentialsInteractor
import com.kgurgul.openksef.domain.result.SetEnvironmentInteractor
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import okio.FileSystem
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.error_biometric_unavailable
import openksef.shared.generated.resources.error_nip_invalid
import openksef.shared.generated.resources.error_token_required

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val promptText = BiometricPromptText("Unlock", "Confirm", "Cancel")

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_hasDefaultValues() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(KsefEnvironment.TEST, state.environment)
        assertFalse(state.isLoading)
    }

    @Test
    fun login_success_emitsLoginSuccessEvent() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onNipChanged("1234567890")
        viewModel.onTokenChanged("token")
        viewModel.login()
        testDispatcher.scheduler.advanceUntilIdle()

        assertIs<LoginEvent.LoginSuccess>(viewModel.events.first())
    }

    @Test
    fun login_success_activatesBuddyProfileOfThatFirm() = runTest {
        val profiles = InMemoryBuddyProfileProvider(null)
        val viewModel = createViewModel(buddyProfiles = profiles)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onNipChanged("1234567890")
        viewModel.onTokenChanged("token")
        viewModel.onEnvironmentChanged(KsefEnvironment.DEMO)
        viewModel.login()
        testDispatcher.scheduler.advanceUntilIdle()

        assertIs<LoginEvent.LoginSuccess>(viewModel.events.first())
        assertEquals(BuddyProfile(BuddyEnvironment.KSEF_DEMO, "1234567890"), profiles.current())
    }

    @Test
    fun autoLogin_offline_sameRememberedFirm_opensSavedData() = runTest {
        val firm = BuddyProfile(BuddyEnvironment.TEST, "1234567890")
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "token",
                savedEnvironment = KsefEnvironment.TEST,
                buddyProfiles = InMemoryBuddyProfileProvider(firm),
                offline = true,
            )
        testDispatcher.scheduler.advanceUntilIdle()

        assertIs<LoginEvent.LoginSuccess>(viewModel.events.first())
    }

    @Test
    fun offline_otherFirm_showsErrorInsteadOfOpeningData() = runTest {
        val other = BuddyProfile(BuddyEnvironment.TEST, "9999999999")
        val profiles = InMemoryBuddyProfileProvider(other)
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "token",
                savedEnvironment = KsefEnvironment.TEST,
                buddyProfiles = profiles,
                offline = true,
            )
        testDispatcher.scheduler.advanceUntilIdle()

        // Klient Ktor odpowiada na własnym wątku: czekamy na wynik logowania.
        val state = viewModel.uiState.first { it.error != null }
        assertFalse(state.isLoading)
        assertEquals(other, profiles.current())
    }

    @Test
    fun production_requiresConfirmation() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onEnvironmentChanged(KsefEnvironment.PRODUCTION)
        assertTrue(viewModel.uiState.value.showProductionConfirmation)
        assertEquals(KsefEnvironment.TEST, viewModel.uiState.value.environment)

        viewModel.onProductionDismiss()
        assertFalse(viewModel.uiState.value.showProductionConfirmation)
        assertEquals(KsefEnvironment.TEST, viewModel.uiState.value.environment)

        viewModel.onEnvironmentChanged(KsefEnvironment.PRODUCTION)
        viewModel.onProductionConfirm()
        testDispatcher.scheduler.advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showProductionConfirmation)
        assertEquals(KsefEnvironment.PRODUCTION, viewModel.uiState.value.environment)
    }

    @Test
    fun testAndDemo_switchWithoutConfirmation_savedProductionIsKept() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onEnvironmentChanged(KsefEnvironment.DEMO)
        assertEquals(KsefEnvironment.DEMO, viewModel.uiState.value.environment)
        assertFalse(viewModel.uiState.value.showProductionConfirmation)

        // Wcześniej świadomie wybrana produkcja (zapamiętane dane) nie pyta drugi raz.
        val remembered =
            createViewModel(
                savedNip = "1234567890",
                savedToken = "token",
                savedEnvironment = KsefEnvironment.PRODUCTION,
            )
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(KsefEnvironment.PRODUCTION, remembered.uiState.value.environment)
        assertFalse(remembered.uiState.value.showProductionConfirmation)
    }

    @Test
    fun onNipChanged_updatesState() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onNipChanged("1234567890")

        assertEquals("1234567890", viewModel.uiState.value.nip)
    }

    @Test
    fun login_invalidNip_setsError() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onNipChanged("123")
        viewModel.onTokenChanged("token")
        viewModel.login()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(UiText.Resource(Res.string.error_nip_invalid), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun login_emptyToken_setsError() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onNipChanged("1234567890")
        viewModel.onTokenChanged("")
        viewModel.login()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(
            UiText.Resource(Res.string.error_token_required),
            viewModel.uiState.value.error,
        )
    }

    @Test
    fun autoLogin_withSavedCredentials_signsInAutomatically() = runTest {
        val sessionHolder = SessionHolder()
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "saved-token",
                sessionHolder = sessionHolder,
            )
        testDispatcher.scheduler.advanceUntilIdle()

        assertIs<LoginEvent.LoginSuccess>(viewModel.events.first())
        assertEquals("access-token", sessionHolder.accessToken)
    }

    @Test
    fun productionOnly_savedTestEnvironment_switchesToProductionAndSignsInThere() = runTest {
        val tokenStore = createTokenStore()
        val hosts = mutableListOf<String>()
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "saved-token",
                savedEnvironment = KsefEnvironment.TEST,
                tokenStore = tokenStore,
                availableEnvironments = AvailableKsefEnvironments.PRODUCTION_ONLY,
                requestedHosts = hosts,
            )
        testDispatcher.scheduler.advanceUntilIdle()

        assertIs<LoginEvent.LoginSuccess>(viewModel.events.first())
        assertEquals(KsefEnvironment.PRODUCTION, viewModel.uiState.value.environment)
        assertEquals(KsefEnvironment.PRODUCTION, tokenStore.getEnvironment().first())
        assertTrue(hosts.isNotEmpty())
        assertTrue(hosts.all { it == "api.ksef.mf.gov.pl" }, hosts.toString())
    }

    @Test
    fun productionOnly_hidesOtherEnvironments_andIgnoresSwitchAttempts() = runTest {
        val viewModel =
            createViewModel(availableEnvironments = AvailableKsefEnvironments.PRODUCTION_ONLY)
        testDispatcher.scheduler.advanceUntilIdle()
        val state = viewModel.uiState.value
        assertEquals(listOf(KsefEnvironment.PRODUCTION), state.availableEnvironments)
        assertEquals(KsefEnvironment.PRODUCTION, state.environment)

        viewModel.onEnvironmentChanged(KsefEnvironment.TEST)
        viewModel.onEnvironmentChanged(KsefEnvironment.DEMO)

        assertEquals(KsefEnvironment.PRODUCTION, viewModel.uiState.value.environment)
        assertFalse(viewModel.uiState.value.showProductionConfirmation)
    }

    @Test
    fun newToken_startsWithEmptyTokenField_keepsNipAndDoesNotSignIn() = runTest {
        val sessionHolder = SessionHolder()
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "saved-token",
                savedEnvironment = KsefEnvironment.PRODUCTION,
                sessionHolder = sessionHolder,
                newToken = true,
            )
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("", state.token)
        assertEquals("1234567890", state.nip)
        assertEquals(KsefEnvironment.PRODUCTION, state.environment)
        assertTrue(state.rememberCredentials)
        assertEquals(null, sessionHolder.accessToken)
    }

    @Test
    fun developerBuild_offersAllEnvironments() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(KsefEnvironment.entries, viewModel.uiState.value.availableEnvironments)
        assertEquals(KsefEnvironment.TEST, viewModel.uiState.value.environment)
    }

    @Test
    fun autoLogin_withoutSavedCredentials_staysOnForm() = runTest {
        val sessionHolder = SessionHolder()
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedEnvironment = KsefEnvironment.PRODUCTION,
                sessionHolder = sessionHolder,
            )

        // The saved environment shows up once the credentials load finished.
        val state = viewModel.uiState.first { it.environment == KsefEnvironment.PRODUCTION }

        assertFalse(state.isLoading)
        assertEquals(null, sessionHolder.accessToken)
    }

    @Test
    fun savedCredentials_withoutAutoLogin_onlyPrefillForm() = runTest {
        val sessionHolder = SessionHolder()
        val viewModel =
            createViewModel(
                autoLogin = false,
                savedNip = "1234567890",
                savedToken = "saved-token",
                sessionHolder = sessionHolder,
            )

        val state = viewModel.uiState.first { it.nip.isNotEmpty() }

        assertEquals("1234567890", state.nip)
        assertEquals("saved-token", state.token)
        assertTrue(state.rememberCredentials)
        assertFalse(state.isLoading)
        assertEquals(null, sessionHolder.accessToken)
    }

    @Test
    fun onEnvironmentChanged_updatesState() = runTest {
        val viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        // KSeF Buddy: produkcja dopiero po potwierdzeniu (zob. production_requiresConfirmation).
        viewModel.onEnvironmentChanged(KsefEnvironment.DEMO)

        assertEquals(KsefEnvironment.DEMO, viewModel.uiState.value.environment)
    }

    @Test
    fun autoLogin_withBiometricsRequired_locksInsteadOfSigningIn() = runTest {
        val sessionHolder = SessionHolder()
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "saved-token",
                savedRequireBiometrics = true,
                sessionHolder = sessionHolder,
            )

        // The lock engages once the saved credentials load finished.
        val state = viewModel.uiState.first { it.isLocked }

        assertTrue(state.requireBiometrics)
        assertFalse(state.isLoading)
        assertEquals(null, sessionHolder.accessToken)
    }

    @Test
    fun biometricUnlock_success_signsIn() = runTest {
        val sessionHolder = SessionHolder()
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "saved-token",
                savedRequireBiometrics = true,
                sessionHolder = sessionHolder,
            )
        viewModel.uiState.first { it.isLocked }

        viewModel.onBiometricUnlockClick(promptText)

        assertIs<LoginEvent.LoginSuccess>(viewModel.events.first())
        assertEquals("access-token", sessionHolder.accessToken)
        assertFalse(viewModel.uiState.value.isLocked)
    }

    @Test
    fun biometricUnlock_cancelled_staysLocked() = runTest {
        val sessionHolder = SessionHolder()
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "saved-token",
                savedRequireBiometrics = true,
                biometricResult = BiometricResult.Cancelled,
                sessionHolder = sessionHolder,
            )
        viewModel.uiState.first { it.isLocked }

        viewModel.onBiometricUnlockClick(promptText)
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isLocked)
        assertEquals(null, sessionHolder.accessToken)
    }

    @Test
    fun biometricUnlock_failed_keepsLockAndShowsError() = runTest {
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "saved-token",
                savedRequireBiometrics = true,
                biometricResult = BiometricResult.Failed("Too many attempts"),
            )
        viewModel.uiState.first { it.isLocked }

        viewModel.onBiometricUnlockClick(promptText)

        val state = viewModel.uiState.first { it.error != null }
        assertTrue(state.isLocked)
        assertEquals(UiText.Raw("Too many attempts"), state.error)
    }

    @Test
    fun biometricUnlock_unavailable_fallsBackToForm() = runTest {
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "saved-token",
                savedRequireBiometrics = true,
                biometricResult = BiometricResult.Unavailable,
            )
        viewModel.uiState.first { it.isLocked }

        viewModel.onBiometricUnlockClick(promptText)

        val state = viewModel.uiState.first { it.error != null }
        assertFalse(state.isLocked)
        assertFalse(state.requireBiometrics)
        assertEquals(UiText.Resource(Res.string.error_biometric_unavailable), state.error)
    }

    @Test
    fun onUseCredentialsClick_showsForm() = runTest {
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "saved-token",
                savedRequireBiometrics = true,
            )
        viewModel.uiState.first { it.isLocked }

        viewModel.onUseCredentialsClick()

        assertFalse(viewModel.uiState.value.isLocked)
    }

    @Test
    fun autoLogin_withBiometricsRequiredButUnsupported_signsInAutomatically() = runTest {
        val sessionHolder = SessionHolder()
        val viewModel =
            createViewModel(
                autoLogin = true,
                savedNip = "1234567890",
                savedToken = "saved-token",
                savedRequireBiometrics = true,
                biometricsAvailable = false,
                sessionHolder = sessionHolder,
            )

        assertIs<LoginEvent.LoginSuccess>(viewModel.events.first())

        val state = viewModel.uiState.value
        assertFalse(state.isLocked)
        assertFalse(state.requireBiometrics)
        assertEquals("access-token", sessionHolder.accessToken)
    }

    @Test
    fun login_withBiometricsSelected_persistsTheFlag() = runTest {
        val tokenStore = createTokenStore()
        val viewModel = createViewModel(tokenStore = tokenStore)
        viewModel.uiState.first { it.biometricsAvailable }

        viewModel.onNipChanged("1234567890")
        viewModel.onTokenChanged("token")
        viewModel.onRememberChanged(true)
        viewModel.onRequireBiometricsChanged(true)
        viewModel.login()

        assertIs<LoginEvent.LoginSuccess>(viewModel.events.first())
        assertTrue(tokenStore.getRequireBiometrics().first())
    }

    @Test
    fun onRememberChanged_disabled_clearsBiometricRequirement() = runTest {
        val viewModel = createViewModel()
        viewModel.uiState.first { it.biometricsAvailable }

        viewModel.onRememberChanged(true)
        viewModel.onRequireBiometricsChanged(true)
        viewModel.onRememberChanged(false)

        assertFalse(viewModel.uiState.value.requireBiometrics)
    }

    private fun createTokenStore(): TokenStore {
        val tmpDir = FileSystem.SYSTEM_TEMPORARY_DIRECTORY
        val tmpPath = tmpDir / "test_prefs_${Random.nextInt()}.preferences_pb"
        val dataStore = PreferenceDataStoreFactory.createWithPath(produceFile = { tmpPath })
        return TokenStore(dataStore, InMemorySecureTokenStorage())
    }

    private suspend fun createViewModel(
        autoLogin: Boolean = false,
        savedNip: String? = null,
        savedToken: String? = null,
        savedEnvironment: KsefEnvironment? = null,
        savedRequireBiometrics: Boolean = false,
        biometricsAvailable: Boolean = true,
        biometricResult: BiometricResult = BiometricResult.Success,
        tokenStore: TokenStore = createTokenStore(),
        sessionHolder: SessionHolder = SessionHolder(),
        buddyProfiles: BuddyProfileProvider = InMemoryBuddyProfileProvider(null),
        offline: Boolean = false,
        availableEnvironments: AvailableKsefEnvironments = AvailableKsefEnvironments.ALL,
        requestedHosts: MutableList<String>? = null,
        newToken: Boolean = false,
    ): LoginViewModel {
        val engine = MockEngine { request ->
            if (offline) throw IOException("brak sieci")
            requestedHosts?.add(request.url.host)
            val path = request.url.encodedPath
            when {
                path.endsWith("/security/public-key-certificates") ->
                    respond(
                        content =
                            """[{"certificate":"AAAA","validFrom":"2024-01-01T00:00:00Z","validTo":"2099-01-01T00:00:00Z","usage":["KsefTokenEncryption"]}]""",
                        status = HttpStatusCode.OK,
                        headers =
                            headersOf(
                                HttpHeaders.ContentType,
                                ContentType.Application.Json.toString(),
                            ),
                    )

                path.endsWith("/auth/challenge") ->
                    respond(
                        content =
                            """{"challenge":"test-challenge","timestamp":"2024-01-01T00:00:00Z","timestampMs":1704067200000,"clientIp":"127.0.0.1"}""",
                        status = HttpStatusCode.OK,
                        headers =
                            headersOf(
                                HttpHeaders.ContentType,
                                ContentType.Application.Json.toString(),
                            ),
                    )

                path.endsWith("/auth/ksef-token") ->
                    respond(
                        content =
                            """{"referenceNumber":"ref-123","authenticationToken":{"token":"auth-token","validUntil":"2024-01-01T01:00:00Z"}}""",
                        status = HttpStatusCode.Accepted,
                        headers =
                            headersOf(
                                HttpHeaders.ContentType,
                                ContentType.Application.Json.toString(),
                            ),
                    )

                path.endsWith("/auth/ref-123") ->
                    respond(
                        content =
                            """{"startDate":"2024-01-01T00:00:00Z","authenticationMethodInfo":{"category":"Token","code":"Token","displayName":"Token"},"status":{"code":200,"description":"OK"}}""",
                        status = HttpStatusCode.OK,
                        headers =
                            headersOf(
                                HttpHeaders.ContentType,
                                ContentType.Application.Json.toString(),
                            ),
                    )

                path.endsWith("/auth/token/redeem") ->
                    respond(
                        content =
                            """{"accessToken":{"token":"access-token","validUntil":"2024-01-01T02:00:00Z"},"refreshToken":{"token":"refresh-token","validUntil":"2024-01-08T00:00:00Z"}}""",
                        status = HttpStatusCode.OK,
                        headers =
                            headersOf(
                                HttpHeaders.ContentType,
                                ContentType.Application.Json.toString(),
                            ),
                    )

                else ->
                    respond(
                        content = "{}",
                        status = HttpStatusCode.NotFound,
                        headers =
                            headersOf(
                                HttpHeaders.ContentType,
                                ContentType.Application.Json.toString(),
                            ),
                    )
            }
        }
        val mockClient =
            HttpClient(engine) {
                install(ContentNegotiation) {
                    json(
                        Json {
                            ignoreUnknownKeys = true
                            isLenient = true
                            encodeDefaults = true
                        }
                    )
                }
                defaultRequest { contentType(ContentType.Application.Json) }
                expectSuccess = false
            }

        val api = KsefApi(mockClient)
        val crypto =
            object : KsefCrypto {
                override fun rsaOaepSha256Encrypt(data: ByteArray, certificateDer: ByteArray) = data

                override fun secureRandomBytes(size: Int) = ByteArray(size)

                override fun aesCbcEncrypt(data: ByteArray, key: ByteArray, iv: ByteArray) = data
            }
        val authenticator = KsefAuthenticator(mockClient, crypto)
        val repository = KsefRepository(api, sessionHolder, crypto, authenticator)

        savedNip?.let { tokenStore.saveNip(it) }
        savedToken?.let { tokenStore.saveToken(it) }
        savedEnvironment?.let { tokenStore.saveEnvironment(it) }
        if (savedRequireBiometrics) tokenStore.saveRequireBiometrics(true)

        val dispatchers = TestDispatchersProvider(testDispatcher)
        val biometricAuthenticator =
            FakeBiometricAuthenticator(
                available = biometricsAvailable,
                result = biometricResult,
            )
        return LoginViewModel(
            autoLogin = autoLogin,
            initSessionInteractor = InitSessionInteractor(dispatchers, repository),
            setEnvironmentInteractor = SetEnvironmentInteractor(dispatchers, repository),
            getSavedCredentialsInteractor = GetSavedCredentialsInteractor(dispatchers, tokenStore),
            persistCredentialsInteractor = PersistCredentialsInteractor(dispatchers, tokenStore),
            isBiometricAvailableInteractor =
                IsBiometricAvailableInteractor(dispatchers, biometricAuthenticator),
            authenticateBiometricInteractor =
                AuthenticateBiometricInteractor(dispatchers, biometricAuthenticator),
            buddyProfiles = buddyProfiles,
            availableEnvironments = availableEnvironments,
            newToken = newToken,
        )
    }

    private class FakeBiometricAuthenticator(
        private val available: Boolean,
        private val result: BiometricResult,
    ) : BiometricAuthenticator {

        override suspend fun isAvailable(): Boolean = available

        override suspend fun authenticate(promptText: BiometricPromptText): BiometricResult = result
    }

    private class InMemorySecureTokenStorage : SecureTokenStorage {
        private var token: String? = null

        override suspend fun saveToken(token: String) {
            this.token = token
        }

        override suspend fun readToken(): String? = token

        override suspend fun clearToken() {
            token = null
        }
    }
}
