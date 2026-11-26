package org.ptilo.core.domain

import org.ptilo.core.contracts.FanboxCommentDto
import org.ptilo.core.contracts.FanboxCreatorDto
import org.ptilo.core.contracts.FanboxPlanDto
import org.ptilo.core.contracts.FanboxPostDto

/**
 * pixiv FANBOX 网关接口（独立于 OAuth App-API，基于网页会话 Cookie 与桥接通道）。
 */
interface FanboxGateway {
    suspend fun getFanboxCreator(
        settings: PtiloSettings,
        creatorId: String
    ): FanboxCreatorDto? = null

    suspend fun getFanboxHomePosts(
        settings: PtiloSettings,
        limit: Int = 10,
        cursor: String? = null
    ): PagedItems<FanboxPostDto> = PagedItems(emptyList())

    suspend fun getFanboxRecommendedCreators(
        settings: PtiloSettings,
        limit: Int = 10
    ): List<FanboxCreatorDto> = emptyList()

    suspend fun getFanboxCreatorPosts(
        settings: PtiloSettings,
        creatorId: String,
        limit: Int = 10,
        cursor: String? = null
    ): PagedItems<FanboxPostDto> = PagedItems(emptyList())

    suspend fun getFanboxPostDetail(
        settings: PtiloSettings,
        postId: String
    ): FanboxPostDto? = null

    suspend fun getFanboxPostComments(
        settings: PtiloSettings,
        postId: String,
        limit: Int = 20,
        cursor: String? = null
    ): PagedItems<FanboxCommentDto> = PagedItems(emptyList())

    suspend fun getFanboxCreatorPlans(
        settings: PtiloSettings,
        creatorId: String
    ): List<FanboxPlanDto> = emptyList()
}
