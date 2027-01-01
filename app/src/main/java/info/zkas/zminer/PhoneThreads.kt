package info.zkas.zminer

object PhoneThreads {
    fun defaultCount(cores: Int): Int {
        val n = cores.coerceAtLeast(1)
        return (n / 2).coerceAtLeast(1)
    }

    fun clamp(threads: Int, cores: Int): Int {
        val n = cores.coerceAtLeast(1)
        return threads.coerceIn(1, n)
    }
}
