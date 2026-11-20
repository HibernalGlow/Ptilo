package org.nsh07.pomodoro.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheAdapter

import org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource
import java.io.File

class FileShaftRecommendationCacheSource(private val root: File) : ShaftRecommendationCacheSource {
    override suspend fun read(accountId: Long): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val names = listOf("recmd-illust", "recmd-manga").flatMap { slot ->
            ShaftRecommendationCacheAdapter.RESPONSE_TYPES.map { type -> "$slot#$accountId#$type" }
        }
        names.mapNotNull { name ->
            val file = File(root, name)
            if (!file.isFile || file.length() > 4_400_000) null else runCatching {

                name to file.readText()
            }.getOrNull()
        }
    }
}
