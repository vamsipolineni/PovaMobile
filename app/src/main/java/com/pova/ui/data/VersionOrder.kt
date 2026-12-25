package com.pova.ui.data

/** Orders release tags such as `v1.2.0-beta.10`, comparing numeric parts as numbers. */
object VersionOrder {
    fun isNewer(remote: String, local: String): Boolean = compare(remote, local) > 0

    fun compare(a: String, b: String): Int {
        val left = clean(a)
        val right = clean(b)
        val l = left.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val r = right.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(l.size, r.size)) {
            val diff = l.getOrElse(i) { 0 }.compareTo(r.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        val lp = left.substringAfter('-', "")
        val rp = right.substringAfter('-', "")
        // A finished release outranks its own pre-releases.
        if (lp.isEmpty() || rp.isEmpty()) return rp.length.compareTo(lp.length)
        return comparePre(lp.split('.'), rp.split('.'))
    }

    private fun comparePre(l: List<String>, r: List<String>): Int {
        for (i in 0 until maxOf(l.size, r.size)) {
            val x = l.getOrNull(i) ?: return -1
            val y = r.getOrNull(i) ?: return 1
            val xn = x.toIntOrNull()
            val yn = y.toIntOrNull()
            val diff = when {
                xn != null && yn != null -> xn.compareTo(yn)
                xn != null -> -1
                yn != null -> 1
                else -> x.compareTo(y, ignoreCase = true)
            }
            if (diff != 0) return diff
        }
        return 0
    }

    private fun clean(tag: String) = tag.trim().removePrefix("v").removePrefix("V").substringBefore('+')
}
