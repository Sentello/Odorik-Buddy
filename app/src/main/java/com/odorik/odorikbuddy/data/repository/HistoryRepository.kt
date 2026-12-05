package com.odorik.odorikbuddy.data.repository

import com.odorik.odorikbuddy.data.local.HistoryDao
import com.odorik.odorikbuddy.data.remote.OdorikApi
import com.odorik.odorikbuddy.model.HistoryItem
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import retrofit2.Response
import javax.inject.Inject

/**
 * Repository for fetching call and SMS history from the Odorik API.
 */
class HistoryRepository @Inject constructor(
    private val apiService: OdorikApi,
    private val historyDao: HistoryDao,
    private val userRepository: UserRepository
) {

    /**
     * Fetches both call and SMS history using centrally managed credentials.
     */
    suspend fun getCombinedHistory(from: String, to: String): List<HistoryItem> = coroutineScope {
        val (user, pass) = userRepository.requireCredentials()

        // Fetch calls and SMS in parallel
        val callsDeferred = async {
            fetchAllPages("call history") { page -> apiService.getCallHistory(user, pass, from, to, page) }
        }
        val smsDeferred = async {
            fetchAllPages("sms history") { page -> apiService.getSmsHistory(user, pass, from, to, page) }
        }
        val calls = callsDeferred.await()
        val sms = smsDeferred.await()

        mergeAndTag(calls, sms)
    }

    /**
     * Odorik returns at most 2000 records per request, oldest first, and says in the
     * `Odorik-Pages` header how many pages there are. Reading only the first page cut off
     * the newest calls (forum report 2026-12-04: 365-day history, ~5 calls a day plus their
     * forwarded legs, nothing shown after mid-September).
     */
    private suspend fun fetchAllPages(
        what: String,
        request: suspend (page: Int?) -> Response<List<HistoryItem>>
    ): List<HistoryItem> {
        val first = request(null)
        val items = first.bodyOrThrow(what).toMutableList()
        val pages = pageCount(first.headers()[PAGES_HEADER])
        for (page in 2..pages) {
            items += request(page).bodyOrThrow(what)
        }
        // A record must not appear twice: History uses the id as the list key.
        return items.distinctBy { it.id }
    }

    private fun Response<List<HistoryItem>>.bodyOrThrow(what: String): List<HistoryItem> =
        if (isSuccessful) body() ?: emptyList()
        else throw Exception(errorBody()?.string() ?: "Failed to fetch $what")

    companion object {
        private const val PAGES_HEADER = "Odorik-Pages"

        /** Safety cap: 50 pages = 100 000 records, far beyond a 365-day history. */
        private const val MAX_PAGES = 50

        /** Number of pages from the `Odorik-Pages` header; 1 when missing or unreadable. */
        fun pageCount(header: String?): Int =
            header?.trim()?.toIntOrNull()?.coerceIn(1, MAX_PAGES) ?: 1

        /** Tags each item with its source endpoint and sorts newest first. */
        fun mergeAndTag(calls: List<HistoryItem>, sms: List<HistoryItem>): List<HistoryItem> =
            (calls.map { it.copy(eventTypeRaw = "call") } + sms.map { it.copy(eventTypeRaw = "sms") })
                .sortedByDescending { it.date }
    }

    /**
     * Inserts history items into local database for offline caching.
     */
    suspend fun insertHistory(items: List<HistoryItem>) {
        historyDao.insertHistory(items)
    }

    /**
     * Retrieves cached history from local database for offline use.
     */
    suspend fun getCachedHistory(): List<HistoryItem> {
        return historyDao.getAllHistory()
    }

    /**
     * Deletes cached rows older than [minIsoDate]. The `date` column is a
     * lexicographically ordered ISO-8601 string, so the cutoff is approximate
     * across timezone offsets — good enough for cache retention.
     */
    suspend fun pruneHistoryBefore(minIsoDate: String) {
        historyDao.deleteOlderThan(minIsoDate)
    }
}
