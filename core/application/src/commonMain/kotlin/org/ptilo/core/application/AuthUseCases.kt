package org.ptilo.core.application

import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthLoginStartDto
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.SettingsRepository

class AuthUseCases(
    private val authGateway: AuthGateway,
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository
) {
    fun status(): PtiloResponse<AuthStatusDto> {
        val active = accountRepository.getActiveAccount()
        val all = accountRepository.getAllAccounts()
        return PtiloResponse.success(
            data = AuthStatusDto(
                authenticated = active != null && active.accessToken.isNotBlank(),
                activeAccount = active?.toDto(),
                totalAccounts = all.size
            ),
            meta = PtiloMeta(command = "auth.status", activeUserId = active?.userId)
        )
    }

    fun listAccounts(): PtiloResponse<List<AccountSummaryDto>> {
        val all = accountRepository.getAllAccounts()
        val activeId = all.firstOrNull { it.isActive }?.userId
        return PtiloResponse.success(
            data = all.map { it.toDto() },
            meta = PtiloMeta(command = "auth.list", activeUserId = activeId)
        )
    }

    fun startPkceLogin(): PtiloResponse<AuthLoginStartDto> {
        val (loginUrl, verifier) = authGateway.createPkceSession()
        return PtiloResponse.success(
            data = AuthLoginStartDto(loginUrl = loginUrl, codeVerifier = verifier),
            meta = PtiloMeta(command = "auth.login.start")
        )
    }

    fun completePkceLogin(codeOrCallbackUrl: String, codeVerifier: String): PtiloResponse<AccountSummaryDto> {
        val settings = settingsRepository.load()
        val result = authGateway.exchangeCode(settings, codeOrCallbackUrl, codeVerifier)
        return result.fold(
            onSuccess = { session ->
                accountRepository.saveAndActivate(session)
                PtiloResponse.success(
                    data = session.toDto(),
                    meta = PtiloMeta(command = "auth.login.complete", activeUserId = session.userId)
                )
            },
            onFailure = { err ->
                PtiloResponse.failure(
                    code = ErrorCode.UNAUTHORIZED,
                    message = err.message ?: "OAuth 授权码交换失败",
                    retryable = true,
                    meta = PtiloMeta(command = "auth.login.complete")
                )
            }
        )
    }

    fun loginWithRefreshToken(refreshToken: String): PtiloResponse<AccountSummaryDto> {
        val settings = settingsRepository.load()
        val result = authGateway.refreshToken(settings, refreshToken)
        return result.fold(
            onSuccess = { session ->
                accountRepository.saveAndActivate(session)
                PtiloResponse.success(
                    data = session.toDto(),
                    meta = PtiloMeta(command = "auth.login.refresh_token", activeUserId = session.userId)
                )
            },
            onFailure = { err ->
                PtiloResponse.failure(
                    code = ErrorCode.UNAUTHORIZED,
                    message = err.message ?: "Refresh Token 登录失败",
                    retryable = false,
                    meta = PtiloMeta(command = "auth.login.refresh_token")
                )
            }
        )
    }

    fun switchAccount(userId: Long): PtiloResponse<AuthStatusDto> {
        val switched = accountRepository.switchAccount(userId)
        if (!switched) {
            return PtiloResponse.failure(
                code = ErrorCode.NOT_FOUND,
                message = "未找到账号 UID=$userId",
                meta = PtiloMeta(command = "auth.switch")
            )
        }
        return status()
    }

    /** 供界面「复制 Refresh Token」使用；不改动账号激活状态。 */
    fun refreshTokenFor(userId: Long): String? =
        accountRepository.getAllAccounts()
            .firstOrNull { it.userId == userId }
            ?.refreshToken
            ?.takeIf { it.isNotBlank() }

    fun removeAccount(userId: Long): PtiloResponse<AuthStatusDto> {
        val removed = accountRepository.removeAccount(userId)
        if (!removed) {
            return PtiloResponse.failure(
                code = ErrorCode.NOT_FOUND,
                message = "未找到账号 UID=$userId",
                meta = PtiloMeta(command = "auth.remove")
            )
        }
        return status()
    }

    private fun AccountSession.toDto() = AccountSummaryDto(
        userId = userId,
        userName = userName,
        userAccount = userAccount,
        isPremium = isPremium,
        isActive = isActive,
        avatarUrl = avatarUrl
    )
}
