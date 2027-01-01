package com.example

import com.example.data.OrderTransactionSequencer
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

/**
 * 2027-01-01 wala asal case: ₹100 + ₹80 = ₹180 ka do-samaan cart.
 * Purana code har product ke liye read -> stock update -> agla read
 * karta tha. Firestore transaction me write ke baad read =
 * INVALID_ARGUMENT, isliye order fail hota tha (ek samaan par chal
 * jata tha, isliye pehle pakda nahi gaya).
 *
 * Ye nakli transaction wahi niyam lagata hai aur sequencer ko
 * do-samaan wale case se guzarta hai.
 */
class OrderTransactionTest {

    /** Firestore jaisa transaction: write ke baad read par fail. */
    private class FakeTx {
        val ops = mutableListOf<String>()
        private var wrote = false

        fun get(id: String): String {
            if (wrote) fail("INVALID_ARGUMENT: read after write ($id)")
            ops += "read:$id"
            return id
        }

        fun update(id: String) {
            wrote = true
            ops += "write:$id"
        }
    }

    @Test
    fun twoItemCartReadsAllBeforeAnyWrite() {
        val tx = FakeTx()
        val items = listOf("charger", "cable")
        val placed = OrderTransactionSequencer.readsThenWrites(
            reads = items.map { id -> { tx.get(id) } }
        ) { snaps ->
            // Stock ghataana + order likhna — sab writes yahin.
            snaps.forEach { tx.update(it) }
            tx.update("order")
            snaps.size
        }
        assertEquals(2, placed)
        assertEquals(
            listOf("read:charger", "read:cable", "write:charger", "write:cable", "write:order"),
            tx.ops
        )
    }

    @Test
    fun singleItemCartStillWorks() {
        val tx = FakeTx()
        OrderTransactionSequencer.readsThenWrites(
            reads = listOf({ tx.get("only") })
        ) { snaps -> snaps.forEach { tx.update(it) } }
        assertEquals(listOf("read:only", "write:only"), tx.ops)
    }
}
