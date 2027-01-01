package info.zkas.zminer

/**
 * Payout address checks matching the ZKas pool site:
 * - `zkas:` Kaspa-style bech32 with the chain checksum
 * - Monero mainnet standard (`4…`) or subaddress (`8…`), including integrated
 */
object AddressValidator {
    enum class Kind { ZKAS, MONERO }

    data class Result(val kind: Kind, val address: String)

    private const val B32 = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
    private val GEN = longArrayOf(
        0x98f2bc8e61L, 0x79b76d99e2L, 0xf33e5fb3c4L, 0xae2eabe2a8L, 0x1e4f43e470L,
    )

    private const val M58 = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private val M58_BLOCK = intArrayOf(0, 2, 3, 5, 6, 7, 9, 10, 11)

    fun validate(raw: String?): Result? {
        val address = raw?.trim().orEmpty()
        if (address.isEmpty()) return null
        if (isZkas(address)) return Result(Kind.ZKAS, address)
        if (isMonero(address)) return Result(Kind.MONERO, address)
        return null
    }

    fun isValidPayoutAddress(raw: String?): Boolean = validate(raw) != null

    fun isValidRigName(raw: String?): Boolean {
        val name = raw?.trim().orEmpty()
        if (name.isEmpty()) return true
        if (name.length > 32) return false
        return name.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }

    fun stratumUser(address: String, rigName: String?): String {
        val rig = rigName?.trim().orEmpty()
        return if (rig.isEmpty()) address else "$address.$rig"
    }

    fun isZkas(address: String): Boolean {
        val match = Regex("^(zkas):([qpzry9x8gf2tvdw0s3jn54khce6mua7l]{9,110})$")
            .matchEntire(address.trim()) ?: return false
        val hrp = match.groupValues[1]
        val data = match.groupValues[2].map { B32.indexOf(it) }
        if (data.any { it < 0 }) return false
        val payload = data.dropLast(8)
        val checksum = data.takeLast(8)
        var want = 0L
        for (x in checksum) want = (want shl 5) or x.toLong()
        val prefix = hrp.map { it.code and 31 }
        val values = prefix + 0 + payload + List(8) { 0 }
        if (polymod(values) != want) return false
        val bytes = convertBits(payload, 5, 8) ?: return false
        if (bytes.isEmpty()) return false
        val need = when (bytes[0].toInt() and 0xff) {
            0 -> 32
            1 -> 33
            8 -> 32
            9 -> 43
            else -> return false
        }
        return bytes.size - 1 == need
    }

    fun isMonero(address: String): Boolean {
        val s = address.trim()
        if (!Regex("^[48][1-9A-HJ-NP-Za-km-z]{94}([1-9A-HJ-NP-Za-km-z]{11})?$").matches(s)) {
            return false
        }
        val decoded = moneroB58Decode(s) ?: return false
        if (decoded.size != 69 && decoded.size != 77) return false
        val prefix = decoded[0].toInt() and 0xff
        if (prefix !in setOf(18, 42, 19)) return false
        if ((prefix == 19) != (decoded.size == 77)) return false
        val hash = Keccak256.hash(decoded.copyOf(decoded.size - 4))
        for (i in 0 until 4) {
            if (decoded[decoded.size - 4 + i] != hash[i]) return false
        }
        return true
    }

    private fun polymod(values: List<Int>): Long {
        var c = 1L
        for (d in values) {
            val c0 = c shr 35
            c = ((c and 0x07ffffffffL) shl 5) xor d.toLong()
            for (i in 0 until 5) {
                if (((c0 shr i) and 1L) != 0L) c = c xor GEN[i]
            }
            c = c and 0xffffffffffL
        }
        return (c xor 1L) and 0xffffffffffL
    }

    private fun convertBits(data: List<Int>, from: Int, to: Int): ByteArray? {
        var acc = 0
        var bits = 0
        val maxv = (1 shl to) - 1
        val out = ArrayList<Byte>()
        for (value in data) {
            if (value < 0 || (value shr from) != 0) return null
            acc = (acc shl from) or value
            bits += from
            while (bits >= to) {
                bits -= to
                out.add(((acc shr bits) and maxv).toByte())
            }
        }
        // Match the pool site: leftover bits after 5→8 conversion are ignored.
        return out.toByteArray()
    }

    private fun moneroB58Decode(s: String): ByteArray? {
        val out = ArrayList<Byte>()
        var i = 0
        while (i < s.length) {
            val end = minOf(i + 11, s.length)
            val blk = s.substring(i, end)
            val n = M58_BLOCK.indexOf(blk.length)
            if (n < 1) return null
            var v = java.math.BigInteger.ZERO
            for (ch in blk) {
                val k = M58.indexOf(ch)
                if (k < 0) return null
                v = v.multiply(java.math.BigInteger.valueOf(58)).add(java.math.BigInteger.valueOf(k.toLong()))
            }
            if (v.bitLength() > 8 * n) return null
            for (j in n - 1 downTo 0) {
                out.add(v.shiftRight(8 * j).and(java.math.BigInteger.valueOf(255)).toByte())
            }
            i += 11
        }
        return out.toByteArray()
    }
}
