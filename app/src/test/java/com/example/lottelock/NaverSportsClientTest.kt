package com.example.lottelock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 요청 수 한도(budget)와 '일부만 오면 하루씩 나눠 받기' 동작 */
class NaverSportsClientTest {

    private val from = LocalDate.of(2026, 9, 1)
    private val to = LocalDate.of(2026, 9, 14)   // 14일

    /** 기간 요청이면 [rangeGames]개만 주고 전체는 [total]개라고 답하고, 하루 요청이면 그날 경기 1개를 주는 가짜 서버 */
    private fun fakeServer(rangeGames: Int, total: Int, urls: MutableList<String>): (String) -> String = { url ->
        urls += url
        val oneDay = Regex("fromDate=([0-9-]+)&toDate=([0-9-]+)").find(url)!!.groupValues.let { it[1] == it[2] }
        val n = if (oneDay) 1 else rangeGames
        val games = (1..n).joinToString(",") { """{"gameId":"G${urls.size}_$it","statusCode":"RESULT"}""" }
        """{"success":true,"result":{"games":[$games],"gameTotalCount":${if (oneDay) 1 else total}}}"""
    }

    @Test
    fun `전부 오면 요청 1번`() {
        val urls = mutableListOf<String>()
        val client = NaverSportsClient(fetch = fakeServer(rangeGames = 5, total = 5, urls = urls))
        assertEquals(5, client.schedule("kbo", "LT", from, to).size)
        assertEquals(1, urls.size)
    }

    @Test
    fun `일부만 오면 한도 안에서 하루씩 나눠 받음`() {
        val urls = mutableListOf<String>()
        val client = NaverSportsClient(budget = 20, fetch = fakeServer(rangeGames = 3, total = 14, urls = urls))
        assertEquals(14, client.schedule("kbo", "LT", from, to).size)
        assertEquals(1 + 14, urls.size)
    }

    @Test
    fun `한도가 모자라면 나눠 받지 않고 받은 만큼만`() {
        val urls = mutableListOf<String>()
        val client = NaverSportsClient(budget = 10, fetch = fakeServer(rangeGames = 3, total = 14, urls = urls))
        assertEquals(3, client.schedule("kbo", "LT", from, to).size)
        assertEquals(1, urls.size)
        assertTrue(client.canAfford(9))
        assertFalse(client.canAfford(10))
    }

    @Test(expected = RequestBudgetException::class)
    fun `한도를 다 쓰면 목록 요청은 예외`() {
        val urls = mutableListOf<String>()
        val client = NaverSportsClient(budget = 1, fetch = fakeServer(rangeGames = 5, total = 5, urls = urls))
        client.schedule("kbo", "LT", from, to)
        client.schedule("kbo", "LT", from, to)
    }

    @Test
    fun `한도를 다 쓰면 기록 요청은 null (최종 점수는 목록에도 있으므로)`() {
        val urls = mutableListOf<String>()
        val client = NaverSportsClient(budget = 0, fetch = fakeServer(rangeGames = 1, total = 1, urls = urls))
        assertNull(client.record("G1"))
        assertEquals(0, urls.size)
    }
}
