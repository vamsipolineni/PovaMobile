package com.pova.ui.data

import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Some internet providers answer with a wrong address when asked for TMDB. So for TMDB, and only for TMDB, the address
 * comes from Cloudflare or Google over an encrypted connection; when neither answers, from the phone as usual.
 */
class TmdbDns(
    private val safe: List<Dns> = publicOnes,
    private val phone: Dns = Dns.SYSTEM,
    private val time: () -> Long = System::currentTimeMillis,
) : Dns {
    private class Known(val addresses: List<InetAddress>, val until: Long)
    private val known = ConcurrentHashMap<String, Known>()

    /** After neither answered, they are left alone for a while: each try costs seconds. */
    @Volatile private var restUntil = 0L

    private fun remembered(host: String) = known[host]?.takeIf { it.until > time() }?.addresses

    override fun lookup(hostname: String): List<InetAddress> {
        if (!isTmdb(hostname)) return phone.lookup(hostname)
        remembered(hostname)?.let { return it }
        // Many pictures ask at the same moment; one question is enough for all of them.
        synchronized(this) {
            remembered(hostname)?.let { return it }
            if (time() >= restUntil) {
                for (dns in safe) {
                    val found = try { dns.lookup(hostname) } catch (_: UnknownHostException) { emptyList() }
                    if (found.isNotEmpty()) {
                        known[hostname] = Known(found, time() + KEEP)
                        return found
                    }
                }
                restUntil = time() + REST
            }
        }
        return phone.lookup(hostname)
    }

    companion object {
        /** One for the whole app, so that an address is asked for once. */
        val shared by lazy { TmdbDns() }

        private const val KEEP = 10 * 60_000L
        private const val REST = 60_000L

        fun isTmdb(host: String) = listOf("themoviedb.org", "tmdb.org").any { host.equals(it, true) || host.endsWith(".$it", true) }

        private val publicOnes by lazy {
            val http = OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).callTimeout(3, TimeUnit.SECONDS).build()
            fun at(url: String, vararg numbers: String): Dns = DnsOverHttps.Builder().client(http).url(url.toHttpUrl())
                .bootstrapDnsHosts(numbers.map { InetAddress.getByName(it) }).build()
            listOf(at("https://cloudflare-dns.com/dns-query", "1.1.1.1", "1.0.0.1"), at("https://dns.google/dns-query", "8.8.8.8", "8.8.4.4"))
        }
    }
}
