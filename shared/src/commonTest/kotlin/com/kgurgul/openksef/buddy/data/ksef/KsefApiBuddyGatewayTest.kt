/*
 * Copyright 2026 dkijania (KSeF Buddy)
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

package com.kgurgul.openksef.buddy.data.ksef

import com.kgurgul.openksef.buddy.FixedClock
import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.data.InMemoryBuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.InMemoryBuddyProfileProvider
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyAuditLog
import com.kgurgul.openksef.buddy.domain.InMemoryBuddySyncStateStore
import com.kgurgul.openksef.buddy.warsawInstant
import com.kgurgul.openksef.data.remote.KsefApi
import com.kgurgul.openksef.data.remote.installKsefDefaults
import com.kgurgul.openksef.domain.money.Money
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Bramka KSeF na podstawionych odpowiedziach Ktor (MockEngine). Wszystkie dane są fikcyjne. */
class KsefApiBuddyGatewayTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }
    private val jsonHeaders =
        headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    private val profile = BuddyProfile(BuddyEnvironment.TEST, "1111111111")
    private val requests = mutableListOf<HttpRequestData>()
    private val session = FakeSession()

    private fun gateway(
        profiles: InMemoryBuddyProfileProvider = InMemoryBuddyProfileProvider(profile),
        handler:
            suspend MockRequestHandleScope.(
                HttpRequestData
            ) -> io.ktor.client.request.HttpResponseData,
    ): KsefApiBuddyGateway {
        val engine = MockEngine { request ->
            requests += request
            handler(request)
        }
        val client = HttpClient(engine) { installKsefDefaults(json) }
        return KsefApiBuddyGateway(KsefApi(client), session, profiles)
    }

    private val metadataPage =
        """
        {
          "hasMore": true,
          "isTruncated": false,
          "permanentStorageHwmDate": "2026-12-21T10:15:30.123456+00:00",
          "invoices": [
            {
              "ksefNumber": "1111111111-20261215-ABCDEF-01",
              "invoiceNumber": "FV/1/12/2026",
              "issueDate": "2026-12-15",
              "invoicingDate": "2026-12-15T09:00:00+00:00",
              "permanentStorageDate": "2026-12-15T09:00:01.5+00:00",
              "seller": { "nip": "1111111111", "name": "Fikcyjny Dostawca" },
              "grossAmount": 1230.45,
              "currency": "PLN",
              "invoiceType": "Kor"
            }
          ]
        }
        """
            .trimIndent()

    @Test
    fun query_asksForReceivedInvoicesByPermanentStorageWithinHwm() = runTest {
        val gateway = gateway { respond(metadataPage, HttpStatusCode.OK, jsonHeaders) }

        val page = gateway.queryReceived("2026-11-21T10:00:00Z", "2026-12-21T10:00:00Z", 2, 100)

        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertTrue(request.url.encodedPath.endsWith("/invoices/query/metadata"))
        assertEquals("2", request.url.parameters["pageOffset"])
        assertEquals("100", request.url.parameters["pageSize"])
        assertEquals("Asc", request.url.parameters["sortOrder"])
        val body = json.parseToJsonElement((request.body as TextContent).text).jsonObject
        assertEquals("Subject2", body["subjectType"]?.jsonPrimitive?.content)
        val range = body["dateRange"]!!.jsonObject
        assertEquals("PermanentStorage", range["dateType"]?.jsonPrimitive?.content)
        assertEquals("2026-11-21T10:00:00Z", range["from"]?.jsonPrimitive?.content)
        assertEquals("2026-12-21T10:00:00Z", range["to"]?.jsonPrimitive?.content)
        assertEquals(true, range["restrictToPermanentStorageHwmDate"]?.jsonPrimitive?.boolean)
        assertEquals(listOf(profile), session.ensured)

        assertTrue(page.hasMore)
        // HWM w pełnej precyzji, bez zaokrąglania.
        assertEquals("2026-12-21T10:15:30.123456+00:00", page.hwm)
        val item = page.items.single()
        assertEquals("1111111111-20261215-ABCDEF-01", item.ksefNumber)
        assertEquals("Fikcyjny Dostawca", item.sellerName)
        assertEquals(LocalDate(2026, 12, 15), item.issueDate)
        assertEquals("2026-12-15T09:00:01.5+00:00", item.permanentStorageDate)
        assertEquals(Money(1230_45), item.grossAmount)
        assertEquals("Kor", item.invoiceType)
    }

    @Test
    fun errors_areMappedWithoutResponseText() = runTest {
        suspend fun kindFor(
            status: HttpStatusCode,
            retryAfter: String? = null,
        ): BuddyKsefException {
            requests.clear()
            val headers =
                if (retryAfter == null) jsonHeaders
                else
                    headersOf(
                        HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                        HttpHeaders.RetryAfter to listOf(retryAfter),
                    )
            val gateway = gateway {
                respond("""{"title":"NIP 1111111111 tajne"}""", status, headers)
            }
            return assertFailsWith<BuddyKsefException> {
                gateway.queryReceived("2026-11-21T10:00:00Z", null, 0, 100)
            }
        }

        assertEquals(
            BuddyKsefException.Kind.UNAUTHORIZED,
            kindFor(HttpStatusCode.Unauthorized).kind,
        )
        assertEquals(BuddyKsefException.Kind.FORBIDDEN, kindFor(HttpStatusCode.Forbidden).kind)
        val limited = kindFor(HttpStatusCode.TooManyRequests, retryAfter = "30")
        assertEquals(BuddyKsefException.Kind.RATE_LIMITED, limited.kind)
        assertEquals(30, limited.retryAfterSeconds)
        val server = kindFor(HttpStatusCode.ServiceUnavailable)
        assertEquals(BuddyKsefException.Kind.SERVER, server.kind)
        assertEquals(503, server.httpStatus)
        assertEquals(BuddyKsefException.Kind.REJECTED, kindFor(HttpStatusCode.BadRequest).kind)
        // Treść odpowiedzi (może zawierać NIP lub numery) nie trafia do komunikatu.
        assertTrue("1111111111" !in server.message.orEmpty())
    }

    @Test
    fun noInternet_isNetworkError() = runTest {
        val gateway = gateway { throw IOException("brak sieci") }

        val error =
            assertFailsWith<BuddyKsefException> {
                gateway.queryReceived("2026-11-21T10:00:00Z", null, 0, 100)
            }

        assertEquals(BuddyKsefException.Kind.NETWORK, error.kind)
    }

    @Test
    fun downloadXml_returnsDocumentAnd404IsNotFound() = runTest {
        val xml = Fa3Xml.invoice()
        val gateway = gateway { request ->
            if (request.url.encodedPath.endsWith("/KSEF-404")) {
                respond("", HttpStatusCode.NotFound, jsonHeaders)
            } else {
                respond(
                    xml,
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/xml"),
                )
            }
        }

        assertEquals(xml, gateway.downloadXml("KSEF-1"))
        assertTrue(requests.single().url.encodedPath.endsWith("/invoices/ksef/KSEF-1"))
        val missing = assertFailsWith<BuddyKsefException> { gateway.downloadXml("KSEF-404") }
        assertEquals(BuddyKsefException.Kind.NOT_FOUND, missing.kind)
    }

    @Test
    fun noActiveProfile_requiresLoginWithoutCallingKsef() = runTest {
        val gateway =
            gateway(InMemoryBuddyProfileProvider(null)) { error("Nie powinno być zapytania") }

        val error = assertFailsWith<BuddyKsefException> { gateway.downloadXml("KSEF-1") }

        assertEquals(BuddyKsefException.Kind.UNAUTHORIZED, error.kind)
        assertTrue(requests.isEmpty())
        assertTrue(session.ensured.isEmpty())
    }

    @Test
    fun engineWithKtorResponses_importsPagesAndDocuments() = runTest {
        val now = warsawInstant(TODAY, 12)
        val calendar = BuddyCalendar(FixedClock(now), BuddyCalendar.WARSAW)
        val profiles = InMemoryBuddyProfileProvider(profile)
        val syncState = InMemoryBuddySyncStateStore()
        val store = InMemoryBuddyInvoiceStore()
        fun invoiceJson(n: Int) =
            """{"ksefNumber":"KSEF-$n","invoiceNumber":"FV/$n","issueDate":"2026-12-1$n",
               "permanentStorageDate":"2026-12-1${n}T08:00:00Z","seller":{"nip":"1111111111",
               "name":"Dostawca $n"},"grossAmount":100.0,"currency":"PLN","invoiceType":"Vat"}"""
        val gateway =
            gateway(profiles) { request ->
                val path = request.url.encodedPath
                when {
                    path.endsWith("/invoices/query/metadata") -> {
                        val body =
                            if (request.url.parameters["pageOffset"] == "0") {
                                """{"hasMore":true,"permanentStorageHwmDate":"2026-12-21T09:00:00Z",
                                   "invoices":[${invoiceJson(1)},${invoiceJson(2)}]}"""
                            } else {
                                """{"hasMore":false,"permanentStorageHwmDate":"2026-12-21T09:00:00Z",
                                   "invoices":[${invoiceJson(2)},${invoiceJson(3)}]}"""
                            }
                        respond(body, HttpStatusCode.OK, jsonHeaders)
                    }
                    path.endsWith("/KSEF-2") -> respond("<zly", HttpStatusCode.OK)
                    else -> respond(Fa3Xml.invoice(), HttpStatusCode.OK)
                }
            }
        val engine = KsefSyncEngine(gateway, syncState, profiles, InMemoryBuddyAuditLog(), calendar)

        val result = engine.run(store)

        assertEquals(3, result.added.size)
        assertEquals(1, result.alreadyKnown)
        assertEquals("2026-12-21T09:00:00Z", syncState.current().cursor)
        val statuses =
            store.invoices.first().associate { it.invoice.ksefNumber to it.invoice.documentStatus }
        assertEquals(DocumentStatus.LOADED, statuses["KSEF-1"])
        assertEquals(DocumentStatus.UNSUPPORTED, statuses["KSEF-2"])
        assertEquals(DocumentStatus.LOADED, statuses["KSEF-3"])
        assertNull(result.alertable.firstOrNull())
    }

    private class FakeSession : BuddyKsefSession {
        val ensured = mutableListOf<BuddyProfile>()

        override fun isActiveFor(profile: BuddyProfile): Boolean = true

        override suspend fun ensure(profile: BuddyProfile) {
            ensured += profile
        }
    }
}
