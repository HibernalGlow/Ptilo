package org.ptilo.core.application

import kotlinx.coroutines.CancellationException
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.FanboxCommentDto
import org.ptilo.core.contracts.FanboxCreatorDto
import org.ptilo.core.contracts.FanboxPlanDto
import org.ptilo.core.contracts.FanboxPostDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.FanboxGateway
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.currentTimeMillis

/**
 * P3 pixiv FANBOX 领域用例集（与主 App-API 解耦，仅在 `fanboxEnabled` 开启或显式调用时触发）。
 */
class FanboxUseCases(
    private val fanboxGateway: FanboxGateway,
    private val settingsRepository: SettingsRepository
) {
    private inline fun <T> runSafe(command: String, block: () -> T): PtiloResponse<T> {
        val start = currentTimeMillis()
        return try {
            PtiloResponse.success(block(), PtiloMeta(command, currentTimeMillis() - start))
        } catch (ce: CancellationException) {
            throw ce
        } catch (iae: IllegalArgumentException) {
            PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, iae.message ?: "参数无效")
        } catch (e: Exception) {
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, e.message ?: "$command 执行失败", retryable = true)
        }
    }

    suspend fun getCreator(creatorId: String): PtiloResponse<FanboxCreatorDto> =
        runSafe("fanbox.creator") {
            require(creatorId.isNotBlank()) { "creatorId 不能为空" }
            fanboxGateway.getFanboxCreator(settingsRepository.load(), creatorId.trim())
                ?: throw IllegalArgumentException("未找到 FANBOX 创作者: $creatorId")
        }

    suspend fun getHomePosts(limit: Int = 10, cursor: String? = null): PtiloResponse<PagedResult<FanboxPostDto>> =
        runSafe("fanbox.posts.home") {
            val page = fanboxGateway.getFanboxHomePosts(settingsRepository.load(), limit, cursor)
            PagedResult(page.items, page.nextCursor)
        }

    suspend fun getRecommendedCreators(limit: Int = 10): PtiloResponse<List<FanboxCreatorDto>> =
        runSafe("fanbox.creators.recommended") {
            fanboxGateway.getFanboxRecommendedCreators(settingsRepository.load(), limit)
        }

    suspend fun getCreatorPosts(
        creatorId: String,
        limit: Int = 10,
        cursor: String? = null
    ): PtiloResponse<PagedResult<FanboxPostDto>> =
        runSafe("fanbox.posts.creator") {
            require(creatorId.isNotBlank()) { "creatorId 不能为空" }
            val page = fanboxGateway.getFanboxCreatorPosts(settingsRepository.load(), creatorId.trim(), limit, cursor)
            PagedResult(page.items, page.nextCursor)
        }

    suspend fun getPostDetail(postId: String): PtiloResponse<FanboxPostDto> =
        runSafe("fanbox.post.detail") {
            require(postId.isNotBlank()) { "postId 不能为空" }
            fanboxGateway.getFanboxPostDetail(settingsRepository.load(), postId.trim())
                ?: throw IllegalArgumentException("未找到 FANBOX 投稿: $postId")
        }

    suspend fun getPostComments(
        postId: String,
        limit: Int = 20,
        cursor: String? = null
    ): PtiloResponse<PagedResult<FanboxCommentDto>> =
        runSafe("fanbox.post.comments") {
            require(postId.isNotBlank()) { "postId 不能为空" }
            val page = fanboxGateway.getFanboxPostComments(settingsRepository.load(), postId.trim(), limit, cursor)
            PagedResult(page.items, page.nextCursor)
        }

    suspend fun getCreatorPlans(creatorId: String): PtiloResponse<List<FanboxPlanDto>> =
        runSafe("fanbox.creator.plans") {
            require(creatorId.isNotBlank()) { "creatorId 不能为空" }
            fanboxGateway.getFanboxCreatorPlans(settingsRepository.load(), creatorId.trim())
        }
}
