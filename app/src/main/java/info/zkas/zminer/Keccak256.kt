@file:OptIn(ExperimentalUnsignedTypes::class)

package info.zkas.zminer

/**
 * Original Keccak-256 (Monero cn_fast_hash), not NIST SHA3-256.
 */
object Keccak256 {
    private val RC = ulongArrayOf(
        0x1uL, 0x8082uL, 0x800000000000808auL, 0x8000000080008000uL,
        0x808buL, 0x80000001uL, 0x8000000080008081uL, 0x8000000000008009uL,
        0x8auL, 0x88uL, 0x80008009uL, 0x8000000auL, 0x8000808buL,
        0x800000000000008buL, 0x8000000000008089uL, 0x8000000000008003uL,
        0x8000000000008002uL, 0x8000000000000080uL, 0x800auL, 0x800000008000000auL,
        0x8000000080008081uL, 0x8000000000008080uL, 0x80000001uL, 0x8000000080008008uL,
    )
    private val ROT = intArrayOf(
        0, 1, 62, 28, 27, 36, 44, 6, 55, 20, 3, 10, 43, 25, 39, 41, 45, 15, 21, 8, 18, 2, 61, 56, 14,
    )

    fun hash(input: ByteArray): ByteArray {
        val rate = 136
        val msg = input.copyOf(input.size + 1)
        msg[input.size] = 1
        val paddedLen = ((msg.size + rate - 1) / rate) * rate
        val padded = msg.copyOf(paddedLen)
        padded[paddedLen - 1] = (padded[paddedLen - 1].toInt() or 0x80).toByte()

        val a = ULongArray(25)
        var off = 0
        while (off < padded.size) {
            for (i in 0 until rate / 8) {
                var v = 0uL
                for (k in 7 downTo 0) {
                    v = (v shl 8) or (padded[off + i * 8 + k].toUByte().toULong())
                }
                a[i] = a[i] xor v
            }
            keccakF(a)
            off += rate
        }

        val out = ByteArray(32)
        for (i in 0 until 4) {
            var v = a[i]
            for (k in 0 until 8) {
                out[i * 8 + k] = (v and 0xffuL).toByte()
                v = v shr 8
            }
        }
        return out
    }

    private fun rotl(v: ULong, n: Int): ULong {
        if (n == 0) return v
        return (v shl n) or (v shr (64 - n))
    }

    private fun keccakF(a: ULongArray) {
        val b = ULongArray(25)
        val c = ULongArray(5)
        for (round in 0 until 24) {
            for (x in 0 until 5) {
                c[x] = a[x] xor a[x + 5] xor a[x + 10] xor a[x + 15] xor a[x + 20]
            }
            for (x in 0 until 5) {
                val d = c[(x + 4) % 5] xor rotl(c[(x + 1) % 5], 1)
                var y = 0
                while (y < 25) {
                    a[x + y] = a[x + y] xor d
                    y += 5
                }
            }
            for (x in 0 until 5) {
                for (y in 0 until 5) {
                    b[y + 5 * ((2 * x + 3 * y) % 5)] = rotl(a[x + 5 * y], ROT[x + 5 * y])
                }
            }
            for (x in 0 until 5) {
                for (y in 0 until 5) {
                    a[x + 5 * y] = b[x + 5 * y] xor (b[(x + 1) % 5 + 5 * y].inv() and b[(x + 2) % 5 + 5 * y])
                }
            }
            a[0] = a[0] xor RC[round]
        }
    }
}
