package com.odorik.odorikbuddy.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.odorik.odorikbuddy.data.repository.UpdateRepository
import com.odorik.odorikbuddy.util.BuildSource
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltWorker
class UpdateCheckWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val updateRepository: UpdateRepository,
    private val updateNotifier: UpdateNotifier
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        // Never point an F-Droid install to the forum APK (see UpdateWorkManager).
        if (!BuildSource.isOwnBuild(applicationContext)) return@withContext Result.success()
        try {
            val result = updateRepository.getAppUpdateInfo()
            result.onSuccess { updateInfo ->
                updateNotifier.notifyIfNeeded(updateInfo)
            }
            // Transient network failure: let WorkManager retry with backoff
            if (result.isSuccess) Result.success() else Result.retry()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
