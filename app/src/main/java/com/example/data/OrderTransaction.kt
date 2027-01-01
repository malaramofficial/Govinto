package com.example.data

/**
 * Firestore transaction ka sakht niyam: saari reads pehle, saari writes
 * baad me. Write ke baad read karne par transaction INVALID_ARGUMENT
 * se fail ho jati hai (2027-01-01: do-samaan wale cart me pehle
 * product ka stock update, phir dusre product ki read — order ruka).
 *
 * Isliye order transaction is helper se guzarta hai: pehle har read
 * chalti hai, phir write wala hissa. Beech me interleaving ho hi
 * nahi sakti.
 */
object OrderTransactionSequencer {
    fun <T, R> readsThenWrites(
        reads: List<() -> T>,
        writes: (List<T>) -> R
    ): R {
        val results = reads.map { it() }
        return writes(results)
    }
}
