package com.example.data

/**
 * Read-saving sync TTLs (Firestore billing): Room already holds the last
 * synced shops/products/orders and the UI renders from Room instantly, so
 * re-reading the whole catalogue from the server on every app open only
 * burns document reads. Within these windows a sync is skipped entirely
 * (zero reads); a manual refresh always forces a server read, and placing
 * an order still re-reads shop/products fresh inside its transaction.
 */
object SyncCache {
    /** Shop list: names/open-closed change rarely. */
    const val SHOPS_TTL_MS: Long = 30L * 60L * 1000L

    /** One shop's catalogue: prices/stock matter more, keep it shorter. */
    const val PRODUCTS_TTL_MS: Long = 15L * 60L * 1000L

    /**
     * Order list: live status/OTP/rider changes arrive via the per-order
     * listeners, so the full list re-read can be rare. Manual refresh and
     * the post-order refresh force it.
     */
    const val ORDERS_TTL_MS: Long = 5L * 60L * 1000L
}

/**
 * True when [lastSyncAt] is recent enough to skip a server read.
 * A missing/zero timestamp, or a clock that moved backwards, is never fresh.
 */
fun isSyncCacheFresh(lastSyncAt: Long, now: Long, ttlMs: Long): Boolean =
    lastSyncAt > 0L && now >= lastSyncAt && now - lastSyncAt < ttlMs
