package org.ptilo.infrastructure.storage

/** Only explicitly accessible app-owned files; never reaches into another Android app's sandbox. */
fun interface ShaftRecommendationCacheSource {
    suspend fun read(accountId: Long): List<Pair<String, String>>
}
