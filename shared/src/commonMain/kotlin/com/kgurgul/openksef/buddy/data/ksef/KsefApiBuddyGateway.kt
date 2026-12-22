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

import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.data.BuddyProfileProvider
import com.kgurgul.openksef.buddy.data.require
import com.kgurgul.openksef.buddy.domain.AuditEntry
import com.kgurgul.openksef.buddy.domain.AuditEvent
import com.kgurgul.openksef.buddy.domain.BuddyAuditLog
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.recordQuietly
import com.kgurgul.openksef.common.Constants.DEFAULT_CURRENCY_CODE
import com.kgurgul.openksef.data.SessionHolder
import com.kgurgul.openksef.data.local.TokenStore
import com.kgurgul.openksef.data.remote.KsefApi
import com.kgurgul.openksef.data.remote.KsefApiException
import com.kgurgul.openksef.data.remote.SessionExpiredException
import com.kgurgul.openksef.data.remote.model.InvoiceMetadata
import com.kgurgul.openksef.data.remote.model.InvoiceQueryDateRange
import com.kgurgul.openksef.data.remote.model.InvoiceQueryFilters
import com.kgurgul.openksef.data.repository.KsefRepository
import com.kgurgul.openksef.domain.model.KsefEnvironment
import com.kgurgul.openksef.domain.money.Money
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException

fun KsefEnvironment.toBuddyEnvironment(): BuddyEnvironment =
    when (this) {
        KsefEnvironment.TEST -> BuddyEnvironment.TEST
        KsefEnvironment.DEMO -> BuddyEnvironment.KSEF_DEMO
        KsefEnvironment.PRODUCTION -> BuddyEnvironment.PRODUCTION
    }

/** Profil firmy zalogowanej tokenem. Kontekstem jest NIP, w bazie tylko jego kluczowany skrót. */
fun ksefProfile(environment: KsefEnvironment, nip: String): BuddyProfile =
    BuddyProfile(environment.toBuddyEnvironment(), nip)

/** Poświadczenia KSeF wprowadzone przez właściciela na tym urządzeniu. */
class KsefCredentials(val environment: KsefEnvironment, val nip: String, val token: String) {
    override fun toString(): String = "KsefCredentials(${environment.name})"
}

/**
 * Dostawca poświadczeń oddzielony od synchronizacji. Dziś token KSeF zapamiętany przy logowaniu; w
 * przyszłości np. certyfikat uwierzytelniający.
 */
fun interface BuddyCredentialsProvider {
    /** Poświadczenia albo null, gdy nic nie zapamiętano. */
    suspend fun credentials(): KsefCredentials?
}

/** Token zapamiętany przy logowaniu („Zapamiętaj”), w bezpiecznym magazynie systemu. */
class TokenStoreCredentialsProvider(private val tokenStore: TokenStore) : BuddyCredentialsProvider {
    override suspend fun credentials(): KsefCredentials? {
        val nip = tokenStore.getNip().first() ?: return null
        val token = tokenStore.getToken() ?: return null
        return KsefCredentials(tokenStore.getEnvironment().first(), nip, token)
    }
}

/** Sesja KSeF dla synchronizacji. */
interface BuddyKsefSession {
    /** Jest aktywna sesja dla [profile]. */
    fun isActiveFor(profile: BuddyProfile): Boolean

    /** Otwiera sesję, gdy jej brak; jeden proces logowania naraz. */
    suspend fun ensure(profile: BuddyProfile)
}

/**
 * Sesja na istniejącym logowaniu tokenem. Odświeżenie accessToken (i jedną ponowną autoryzację)
 * robi klient HTTP; tu otwieramy sesję po restarcie procesu, gdy jest zapamiętany token tego samego
 * profilu. Długoterminowy token KSeF nie jest mylony z tokenami sesji.
 */
class RepositoryBuddyKsefSession(
    private val repository: KsefRepository,
    private val sessionHolder: SessionHolder,
    private val credentials: BuddyCredentialsProvider,
    private val audit: BuddyAuditLog,
    private val calendar: BuddyCalendar,
) : BuddyKsefSession {
    private val lock = Mutex()

    override fun isActiveFor(profile: BuddyProfile): Boolean =
        sessionHolder.isActive &&
            sessionHolder.nip == profile.context &&
            KsefEnvironment.entries
                .firstOrNull { it.baseUrl == sessionHolder.baseUrl }
                ?.toBuddyEnvironment() == profile.environment

    override suspend fun ensure(profile: BuddyProfile) {
        lock.withLock {
            if (isActiveFor(profile)) return
            val saved =
                credentials.credentials()
                    ?: throw BuddyKsefException(BuddyKsefException.Kind.UNAUTHORIZED)
            if (ksefProfile(saved.environment, saved.nip) != profile) {
                throw BuddyKsefException(BuddyKsefException.Kind.UNAUTHORIZED)
            }
            repository.setEnvironmentBaseUrl(saved.environment.baseUrl)
            repository.initSession(saved.nip, saved.token).getOrElse { error ->
                val mapped = mapKsefError(error)
                // Odrzucony token (zły, wygasły, cofnięty) wymaga ponownego połączenia.
                throw when (mapped.kind) {
                    BuddyKsefException.Kind.REJECTED,
                    BuddyKsefException.Kind.NOT_FOUND ->
                        BuddyKsefException(BuddyKsefException.Kind.UNAUTHORIZED, mapped.httpStatus)
                    else -> mapped
                }
            }
            audit.recordQuietly(AuditEntry(calendar.now(), AuditEvent.SESSION_OPENED))
        }
    }
}

/** Odczyt faktur otrzymanych przez API KSeF 2.0. */
class KsefApiBuddyGateway(
    private val api: KsefApi,
    private val session: BuddyKsefSession,
    private val profiles: BuddyProfileProvider,
) : BuddyKsefGateway {

    override suspend fun queryReceived(
        from: String,
        to: String?,
        pageOffset: Int,
        pageSize: Int,
    ): MetadataPage = call {
        val response =
            api.queryInvoiceMetadata(
                filters =
                    InvoiceQueryFilters(
                        subjectType = SUBJECT_BUYER,
                        dateRange =
                            InvoiceQueryDateRange(
                                dateType = DATE_PERMANENT_STORAGE,
                                from = from,
                                to = to,
                                restrictToPermanentStorageHwmDate = true,
                            ),
                    ),
                pageOffset = pageOffset,
                pageSize = pageSize,
                sortOrder = SORT_ASCENDING,
            )
        MetadataPage(
            items = response.invoices.map { it.toRemote() },
            hasMore = response.hasMore,
            isTruncated = response.isTruncated,
            hwm = response.permanentStorageHwmDate,
        )
    }

    override suspend fun downloadXml(ksefNumber: String): String = call {
        api.getInvoice(ksefNumber)
    }

    private suspend fun <T> call(block: suspend () -> T): T {
        val profile =
            try {
                profiles.require()
            } catch (_: Exception) {
                throw BuddyKsefException(BuddyKsefException.Kind.UNAUTHORIZED)
            }
        session.ensure(profile)
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw mapKsefError(e)
        }
    }

    private fun InvoiceMetadata.toRemote(): RemoteInvoiceMeta =
        RemoteInvoiceMeta(
            ksefNumber = ksefNumber,
            invoiceNumber = invoiceNumber,
            sellerName = seller.name.orEmpty(),
            sellerNip = seller.nip.orEmpty(),
            issueDate =
                try {
                    LocalDate.parse(issueDate)
                } catch (_: IllegalArgumentException) {
                    null
                },
            permanentStorageDate = permanentStorageDate,
            grossAmount = Money.fromDouble(grossAmount),
            currency = currency.ifBlank { DEFAULT_CURRENCY_CODE },
            invoiceType = invoiceType,
        )

    private companion object {
        const val SUBJECT_BUYER = "Subject2"
        const val DATE_PERMANENT_STORAGE = "PermanentStorage"
        const val SORT_ASCENDING = "Asc"
    }
}

/** Błąd bez treści odpowiedzi KSeF: zostaje tylko rodzaj, kod HTTP i Retry-After. */
internal fun mapKsefError(e: Throwable): BuddyKsefException =
    when (e) {
        is BuddyKsefException -> e
        is KsefApiException ->
            BuddyKsefException(
                kind =
                    when (e.statusCode) {
                        401 -> BuddyKsefException.Kind.UNAUTHORIZED
                        403 -> BuddyKsefException.Kind.FORBIDDEN
                        404 -> BuddyKsefException.Kind.NOT_FOUND
                        429 -> BuddyKsefException.Kind.RATE_LIMITED
                        in 500..599 -> BuddyKsefException.Kind.SERVER
                        else -> BuddyKsefException.Kind.REJECTED
                    },
                httpStatus = e.statusCode,
                retryAfterSeconds = e.retryAfterSeconds,
            )
        is SessionExpiredException -> BuddyKsefException(BuddyKsefException.Kind.UNAUTHORIZED)
        is SerializationException -> BuddyKsefException(BuddyKsefException.Kind.SERVER)
        else -> BuddyKsefException(BuddyKsefException.Kind.NETWORK)
    }
