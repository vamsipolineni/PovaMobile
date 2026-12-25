package com.pova.ui.data

import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class TmdbDnsTest {
    private val right = listOf(InetAddress.getByName("18.0.0.1"))
    private val wrong = listOf(InetAddress.getByName("49.0.0.1"))

    private class Counting(val answer: List<InetAddress>?) : Dns {
        var asked = 0
        override fun lookup(hostname: String): List<InetAddress> { asked++; return answer ?: throw UnknownHostException(hostname) }
    }

    @Test fun tmdbDoesNotTrustTheProvider() {
        val phone = Counting(wrong)
        val dns = TmdbDns(listOf(Counting(null), Counting(right)), phone)
        assertEquals(right, dns.lookup("api.themoviedb.org"))
        assertEquals(right, dns.lookup("image.tmdb.org"))
        assertEquals(0, phone.asked)
    }

    @Test fun nothingElseIsAskedElsewhere() {
        val safe = Counting(right)
        assertEquals(wrong, TmdbDns(listOf(safe), Counting(wrong)).lookup("example.com"))
        assertEquals(0, safe.asked)
        assertFalse(TmdbDns.isTmdb("nottmdb.org"))
        assertFalse(TmdbDns.isTmdb("tmdb.org.example.com"))
        assertTrue(TmdbDns.isTmdb("www.themoviedb.org"))
    }

    @Test fun anAnswerIsKeptForAWhile() {
        var now = 0L
        val safe = Counting(right)
        val dns = TmdbDns(listOf(safe), Counting(wrong)) { now }
        repeat(20) { dns.lookup("image.tmdb.org") }
        assertEquals(1, safe.asked)
        now = 11 * 60_000L
        dns.lookup("image.tmdb.org")
        assertEquals(2, safe.asked)
    }

    @Test fun withoutAnAnswerThePhoneIsAsked() {
        var now = 1L
        val safe = Counting(null)
        val dns = TmdbDns(listOf(safe), Counting(right)) { now }
        repeat(20) { assertEquals(right, dns.lookup("image.tmdb.org")) }
        assertEquals(1, safe.asked)
        now += 61_000L
        dns.lookup("image.tmdb.org")
        assertEquals(2, safe.asked)
    }
}
