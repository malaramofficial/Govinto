package com.example.data

/**
 * Product search across shops (polish): customers think in items ("charger",
 * "चार्जर"), not shop names. Matching is deliberately forgiving because the
 * same item is typed three ways in practice:
 *  - Hindi Devanagari: "च" should surface चार्जर / चावल / चाय / चीनी.
 *  - Roman Hindi / English: "cha", "chawal", "charger".
 *  - Wrong spelling: "chargr", "chawl", "chini" for चीनी.
 *
 * Everything runs locally over the Room-cached catalogues — typing never
 * costs Firestore reads. Catalogues are synced (TTL-aware) when search is
 * first used; see ReadyMarketplaceViewModel.ensureSearchCatalogue.
 */

/** One product-search result: the item plus the shop that sells it. */
data class ProductSearchHit(val product: ShopProduct, val shop: Shop, val score: Int)

/** Devanagari -> Roman transliteration, good enough for search matching. */
private val DEVANAGARI_ROMAN: Map<Char, String> = mapOf(
    'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
    'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऋ' to "ri",
    'क' to "ka", 'ख' to "kha", 'ग' to "ga", 'घ' to "gha", 'ङ' to "nga",
    'च' to "cha", 'छ' to "chha", 'ज' to "ja", 'झ' to "jha", 'ञ' to "nya",
    'ट' to "ta", 'ठ' to "tha", 'ड' to "da", 'ढ' to "dha", 'ण' to "na",
    'त' to "ta", 'थ' to "tha", 'द' to "da", 'ध' to "dha", 'न' to "na",
    'प' to "pa", 'फ' to "pha", 'ब' to "ba", 'भ' to "bha", 'म' to "ma",
    'य' to "ya", 'र' to "ra", 'ल' to "la", 'व' to "va", 'श' to "sha",
    'ष' to "sha", 'स' to "sa", 'ह' to "ha",
    // Matras replace the inherent "a" of the previous consonant (handled below).
    'ा' to "aa", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
    'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ृ' to "ri",
    'ं' to "n", 'ँ' to "n", 'ः' to "h", '्' to "", '़' to "",
    '०' to "0", '१' to "1", '२' to "2", '३' to "3", '४' to "4",
    '५' to "5", '६' to "6", '७' to "7", '८' to "8", '९' to "9"
)

private val MATRAS = setOf('ा', 'ि', 'ी', 'ु', 'ू', 'े', 'ै', 'ो', 'ौ', 'ृ', '्')

/** Transliterates Devanagari to Roman; other characters pass through. */
fun transliterateHindi(text: String): String {
    val out = StringBuilder()
    for (ch in text) {
        val roman = DEVANAGARI_ROMAN[ch]
        when {
            roman == null -> out.append(ch)
            // A matra replaces the inherent "a" the consonant just emitted:
            // चा = cha + aa -> drop the trailing 'a', then add "aa" => "chaa".
            ch in MATRAS -> {
                if (out.isNotEmpty() && out[out.length - 1] == 'a') out.deleteCharAt(out.length - 1)
                out.append(roman)
            }
            else -> out.append(roman)
        }
    }
    return out.toString()
}

/**
 * Folds a name/query to one comparable form: lowercase Roman, no spaces or
 * punctuation, and the common spelling variants merged (aa=a, ee=i, oo=u,
 * w=v, ph=f, z=j) so "chawal"/"चावल", "chini"/"चीनी", "sabzi"/"sabji" meet.
 */
fun foldSearchText(text: String): String {
    var folded = transliterateHindi(text).lowercase()
    folded = folded.replace(Regex("[^a-z0-9]"), "")
    // Repeat: "chaaval" -> "chaval" needs one pass, "aa" inside "aaa" two.
    repeat(2) {
        folded = folded.replace("aa", "a").replace("ee", "i").replace("oo", "u")
    }
    folded = folded.replace('w', 'v').replace("ph", "f").replace('z', 'j')
    // Hindi words carry an inherent final "a" (चावल -> "chavala") that Roman
    // typing drops ("chawal" -> "chaval"); strip it so both meet.
    if (folded.length > 3 && folded.endsWith('a')) folded = folded.dropLast(1)
    return folded
}

private fun levenshtein(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
        }
        val tmp = prev; prev = curr; curr = tmp
    }
    return prev[b.length]
}

/**
 * Match score of [query] against one product name, or -1 for no match.
 * Higher is better: exact > prefix > word-prefix > contains > fuzzy.
 */
fun searchMatchScore(query: String, vararg names: String): Int {
    val rawQuery = query.trim()
    if (rawQuery.isEmpty()) return -1
    val foldedQuery = foldSearchText(rawQuery)
    var best = -1
    for (name in names) {
        if (name.isBlank()) continue
        // Devanagari prefix: "च" matches चार्जर/चावल/चाय/चीनी directly,
        // even where the Roman forms diverge (cha- vs chi-).
        if (name.startsWith(rawQuery)) best = maxOf(best, 90)
        else if (name.contains(rawQuery)) best = maxOf(best, 60)
        if (foldedQuery.isEmpty()) continue
        val foldedName = foldSearchText(name)
        val words = name.split(Regex("\\s+")).map { foldSearchText(it) }.filter { it.isNotEmpty() }
        best = when {
            foldedName == foldedQuery -> maxOf(best, 100)
            foldedName.startsWith(foldedQuery) -> maxOf(best, 90)
            words.any { it.startsWith(foldedQuery) } -> maxOf(best, 80)
            foldedName.contains(foldedQuery) -> maxOf(best, 60)
            // Wrong spelling: allow 1 edit for short words, 2 for longer,
            // against the whole name or any single word of it.
            foldedQuery.length >= 3 && (listOf(foldedName) + words).any { candidate ->
                val allowed = if (foldedQuery.length >= 6) 2 else 1
                candidate.length >= 3 && levenshtein(foldedQuery, candidate) <= allowed
            } -> maxOf(best, 40)
            // Typed prefix with a typo at the end ("chargr" -> "charger"
            // is edit-distance, "charg" is prefix; "chawl" is distance 1
            // from "chaval" after folding). Also accept a long common prefix.
            foldedQuery.length >= 4 && foldedName.commonPrefixWith(foldedQuery).length >= foldedQuery.length - 1 ->
                maxOf(best, 35)
            else -> best
        }
    }
    return best
}

/**
 * Searches [products] (Room cache) for [query], keeping only items from
 * shops in [shopsById] that are visible on Home (open/approved/has items).
 * Orderable items first, then best match, then cheapest.
 */
fun searchProducts(
    query: String,
    products: List<ShopProduct>,
    shopsById: Map<String, Shop>,
    limit: Int = 60
): List<ProductSearchHit> {
    if (query.isBlank()) return emptyList()
    return products.mapNotNull { product ->
        val shop = shopsById[product.shopId] ?: return@mapNotNull null
        if (!isShopVisibleOnHome(shop)) return@mapNotNull null
        val score = searchMatchScore(query, product.nameEn, product.nameHi)
        if (score < 0) null else ProductSearchHit(product, shop, score)
    }.sortedWith(
        compareByDescending<ProductSearchHit> { it.product.available && it.product.stock > 0 && it.product.pricePaise > 0 }
            .thenByDescending { it.score }
            .thenBy { it.product.pricePaise }
    ).take(limit)
}

/**
 * Type-ahead suggestions: distinct item names matching what is typed so
 * far, best matches first. Shown in the customer's language when possible.
 */
fun searchSuggestions(
    query: String,
    products: List<ShopProduct>,
    shopsById: Map<String, Shop>,
    hindi: Boolean,
    limit: Int = 8
): List<String> {
    if (query.isBlank()) return emptyList()
    val seen = mutableSetOf<String>()
    return products.mapNotNull { product ->
        val shop = shopsById[product.shopId] ?: return@mapNotNull null
        if (!isShopVisibleOnHome(shop)) return@mapNotNull null
        val score = searchMatchScore(query, product.nameEn, product.nameHi)
        if (score < 0) return@mapNotNull null
        val label = if (hindi && product.nameHi.isNotBlank()) product.nameHi else product.nameEn
        if (label.isBlank() || !seen.add(foldSearchText(label))) return@mapNotNull null
        label to score
    }.sortedByDescending { it.second }.take(limit).map { it.first }
}
