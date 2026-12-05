package com.odorik.odorikbuddy.data.repository

import com.odorik.odorikbuddy.data.local.HistoryDao
import com.odorik.odorikbuddy.data.remote.OdorikApi
import com.odorik.odorikbuddy.model.HistoryItem
import kotlinx.coroutines.runBlocking
import okhttp3.Headers.Companion.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import retrofit2.Response

class HistoryRepositoryTest {

    private fun item(id: String, date: String, length: Int? = null) =
        HistoryItem(id = id, date = date, length = length)

    @Test
    fun `mergeAndTag tags by source endpoint and sorts newest first`() {
        val calls = listOf(item("c1", "2026-07-15T10:00:00+02:00", length = 30))
        val sms = listOf(
            item("s1", "2026-07-16T10:00:00+02:00"),
            item("s2", "2026-07-14T10:00:00+02:00")
        )

        val merged = HistoryRepository.mergeAndTag(calls, sms)

        assertEquals(listOf("s1", "c1", "s2"), merged.map { it.id })
        assertTrue(merged.first { it.id == "c1" }.isCall)
        assertTrue(merged.first { it.id == "s1" }.isSms)
    }

    @Test
    fun `endpoint tag wins over length inference`() {
        // A call record with no length would previously be misclassified as SMS
        val merged = HistoryRepository.mergeAndTag(
            calls = listOf(item("c1", "2026-07-15T10:00:00+02:00", length = null)),
            sms = emptyList()
        )
        assertTrue(merged.single().isCall)
    }

    @Test
    fun `untagged cached item falls back to length inference`() {
        assertTrue(item("x", "2026-07-15T10:00:00+02:00", length = 10).isCall)
        assertTrue(item("y", "2026-07-15T10:00:00+02:00", length = null).isSms)
    }

    private val userRepository: UserRepository = mock {
        on { requireCredentials() } doReturn ("user" to "pass")
    }

    private fun page(vararg ids: String, pages: Int? = null): Response<List<HistoryItem>> {
        val items = ids.map { item(it, "2026-09-${it.takeLast(2)}T10:00:00Z", length = 10) }
        return if (pages == null) Response.success(items)
        else Response.success(items, headersOf("Odorik-Pages", pages.toString()))
    }

    @Test
    fun `all pages of calls are fetched, not only the first 2000`() = runBlocking<Unit> {
        // Forum report 2026-12-04: Odorik sends the oldest 2000 calls first, so the newest
        // were missing when only the first page was read.
        val api: OdorikApi = mock {
            onBlocking { getCallHistory(any(), any(), any(), any(), isNull()) } doReturn page("c01", "c02", pages = 3)
            onBlocking { getCallHistory(any(), any(), any(), any(), eq(2)) } doReturn page("c03", pages = 3)
            onBlocking { getCallHistory(any(), any(), any(), any(), eq(3)) } doReturn page("c04", pages = 3)
            onBlocking { getSmsHistory(any(), any(), any(), any(), anyOrNull()) } doReturn page("s05")
        }
        val dao: HistoryDao = mock()

        val merged = HistoryRepository(api, dao, userRepository).getCombinedHistory("from", "to")

        assertEquals(listOf("s05", "c04", "c03", "c02", "c01"), merged.map { it.id })
        verify(api, never()).getSmsHistory(any(), any(), any(), any(), eq(2))
    }

    @Test
    fun `page count comes from the Odorik-Pages header`() {
        assertEquals(1, HistoryRepository.pageCount(null))
        assertEquals(1, HistoryRepository.pageCount("abc"))
        assertEquals(1, HistoryRepository.pageCount("0"))
        assertEquals(2, HistoryRepository.pageCount(" 2 "))
        assertEquals(50, HistoryRepository.pageCount("100000"))
    }
}
