package com.example

import com.example.data.SyncCache
import com.example.data.isSyncCacheFresh
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Read-saving sync TTL: inside the window a reopen costs zero Firestore reads. */
class SyncCacheTest {

    private val now = 1_797_480_000_000L

    @Test
    fun justSyncedIsFresh() {
        assertTrue(isSyncCacheFresh(now, now, SyncCache.SHOPS_TTL_MS))
    }

    @Test
    fun withinTtlIsFresh() {
        assertTrue(isSyncCacheFresh(now - SyncCache.SHOPS_TTL_MS + 1, now, SyncCache.SHOPS_TTL_MS))
        assertTrue(isSyncCacheFresh(now - SyncCache.PRODUCTS_TTL_MS + 1, now, SyncCache.PRODUCTS_TTL_MS))
        assertTrue(isSyncCacheFresh(now - SyncCache.ORDERS_TTL_MS + 1, now, SyncCache.ORDERS_TTL_MS))
    }

    @Test
    fun atOrPastTtlIsStale() {
        assertFalse(isSyncCacheFresh(now - SyncCache.SHOPS_TTL_MS, now, SyncCache.SHOPS_TTL_MS))
        assertFalse(isSyncCacheFresh(now - SyncCache.SHOPS_TTL_MS - 1, now, SyncCache.SHOPS_TTL_MS))
    }

    @Test
    fun neverSyncedIsStale() {
        assertFalse(isSyncCacheFresh(0L, now, SyncCache.SHOPS_TTL_MS))
    }

    @Test
    fun clockMovedBackwardsIsStale() {
        assertFalse(isSyncCacheFresh(now + 60_000L, now, SyncCache.SHOPS_TTL_MS))
    }
}
