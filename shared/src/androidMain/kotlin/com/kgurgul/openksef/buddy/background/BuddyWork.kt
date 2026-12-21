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

package com.kgurgul.openksef.buddy.background

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.data.BuddyStorageUnavailableException
import com.kgurgul.openksef.buddy.domain.BackgroundSyncInteractor
import com.kgurgul.openksef.buddy.domain.BuddyBackgroundScheduler
import com.kgurgul.openksef.buddy.domain.BuddyReminderCoordinator
import com.kgurgul.openksef.buddy.domain.DeliverDueRemindersInteractor
import com.kgurgul.openksef.buddy.domain.RescheduleRemindersInteractor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import org.koin.core.Koin
import org.koin.mp.KoinPlatform

/**
 * WorkManager dla Buddy'ego. Trzy unikalne zadania rejestrowane idempotentnie:
 * - okresowa synchronizacja (co około godzinę, wymaga sieci),
 * - okresowe sprawdzanie przypomnień (co około godzinę, bez sieci),
 * - jednorazowe sprawdzenie na godzinę najbliższego przypomnienia.
 *
 * Bez usługi pierwszoplanowej i bez uprawnienia do dokładnych alarmów, więc Android może zadania
 * opóźnić (Doze, oszczędzanie baterii). Zadania przetrwają restart telefonu. W danych zadań nie ma
 * żadnych informacji o fakturach.
 */
class WorkManagerBuddyScheduler(context: Context) : BuddyBackgroundScheduler {

    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun ensurePeriodicWork() {
        workManager.enqueueUniquePeriodicWork(
            WORK_SYNC_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BuddySyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build(),
        )
        workManager.enqueueUniquePeriodicWork(
            WORK_REMINDERS_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BuddyReminderWorker>(1, TimeUnit.HOURS).build(),
        )
    }

    override fun scheduleReminderCheck(delay: Duration) {
        workManager.enqueueUniqueWork(
            WORK_REMINDER_NEXT,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<BuddyReminderWorker>()
                .setInitialDelay(delay.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    override fun cancelReminderCheck() {
        workManager.cancelUniqueWork(WORK_REMINDER_NEXT)
    }

    override fun cancelAll() {
        workManager.cancelUniqueWork(WORK_SYNC_PERIODIC)
        workManager.cancelUniqueWork(WORK_REMINDERS_PERIODIC)
        workManager.cancelUniqueWork(WORK_REMINDER_NEXT)
    }

    companion object {
        const val WORK_SYNC_PERIODIC = "buddy-sync-periodic"
        const val WORK_REMINDERS_PERIODIC = "buddy-reminders-periodic"
        const val WORK_REMINDER_NEXT = "buddy-reminder-next"
    }
}

/** Sprawdza i wysyła przypadające przypomnienia, potem planuje kolejne sprawdzenie. Bez sieci. */
class BuddyReminderWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = runBuddyWork { koin ->
        koin.get<DeliverDueRemindersInteractor>().invoke(Unit)
    }
}

/** Pobiera faktury, wysyła przypomnienia i zgłasza nowe dokumenty. Wymaga sieci. */
class BuddySyncWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = runBuddyWork { koin ->
        koin.get<BackgroundSyncInteractor>().invoke(Unit)
    }
}

/**
 * Wspólny przebieg zadania: bez źródła faktur (release przed etapem 4) nic nie robi. Błąd klucza
 * nie powoduje ponawiania w pętli: aplikacja pokaże stan wymagający działania przy otwarciu.
 */
private suspend fun runBuddyWork(work: suspend (Koin) -> Unit): ListenableWorker.Result {
    val koin = KoinPlatform.getKoinOrNull() ?: return ListenableWorker.Result.success()
    if (koin.getOrNull<BuddyInvoiceSource>() == null) {
        return ListenableWorker.Result.success()
    }
    return try {
        work(koin)
        // Na końcu: przy REPLACE nowe zadanie może zastąpić bieżące, ale praca jest już zrobiona.
        koin.get<RescheduleRemindersInteractor>().invoke(Unit)
        ListenableWorker.Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (_: BuddyStorageUnavailableException) {
        ListenableWorker.Result.success()
    } catch (_: Exception) {
        ListenableWorker.Result.retry()
    }
}

/** Start pracy w tle przy uruchomieniu procesu aplikacji. W release bez źródła nic nie planuje. */
object BuddyBackgroundStarter {
    fun start(koin: Koin) {
        if (koin.getOrNull<BuddyInvoiceSource>() == null) {
            koin.get<BuddyBackgroundScheduler>().cancelAll()
            return
        }
        koin.get<BuddyReminderCoordinator>().start()
    }
}
