package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.optional
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthLoginStartDto
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI

class AuthCommand : CliktCommand(name = "auth") {
    override fun help(context: Context) = "管理 Pixiv 账号认证与多账户切换"
    override fun run() = Unit
}

class AuthStatusCommand : CliktCommand(name = "status") {
    private val rt by requireObject<CliRuntime>()
    override fun run() {
        rt.emit(rt.auth.status(), AuthStatusDto.serializer()) {
            if (it.authenticated) "已登录: ${it.activeAccount?.userName} (UID=${it.activeAccount?.userId}, 共 ${it.totalAccounts} 个账号)"
            else "未登录 (共 ${it.totalAccounts} 个已保存账号)"
        }
    }
}

class AuthLoginCommand : CliktCommand(name = "login") {
    override fun help(context: Context) = "支持交互式浏览器 PKCE 登录、--refresh-token 或 --code + --verifier 登录"
    private val rt by requireObject<CliRuntime>()
    private val refreshToken by option("--refresh-token", help = "使用已有 Refresh Token 登录")
    private val code by option("--code", help = "OAuth 回调链接或授权码")
    private val verifier by option("--verifier", help = "配合 --code 使用的 PKCE code_verifier")
    private val openBrowser by option("--open-browser", help = "自动唤起系统浏览器打开 Pixiv 登录页").flag(default = false)

    override fun run() {
        when {
            !refreshToken.isNullOrBlank() -> {
                rt.emit(rt.auth.loginWithRefreshToken(refreshToken!!), AccountSummaryDto.serializer()) {
                    "登录成功: ${it.userName} (UID=${it.userId})"
                }
            }
            !code.isNullOrBlank() && !verifier.isNullOrBlank() -> {
                rt.emit(rt.auth.completePkceLogin(code!!, verifier!!), AccountSummaryDto.serializer()) {
                    "PKCE 登录成功: ${it.userName} (UID=${it.userId})"
                }
            }
            else -> {
                val startResp = rt.auth.startPkceLogin()
                val startData = startResp.data
                if (startData != null && (openBrowser || (!rt.noInput && !rt.jsonOutput))) {
                    runCatching {
                        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                            Desktop.getDesktop().browse(URI(startData.loginUrl))
                        }
                    }
                }
                // Agent / JSON / --no-input 模式：直接返回 URL 与 Verifier 供两步式脚本调用
                if (rt.noInput || rt.jsonOutput || startData == null) {
                    rt.emit(startResp, AuthLoginStartDto.serializer()) {
                        "请在浏览器打开以下链接登录，然后使用 --code 和 --verifier 完成登录：\nURL: ${it.loginUrl}\nVERIFIER: ${it.codeVerifier}"
                    }
                    return
                }
                // 交互式命令行登录：一步粘贴回调链接或 code 直接完成 OAuth 交换
                rt.echo("请在浏览器中完成 Pixiv 登录：\n${startData.loginUrl}\n", false)
                rt.echo("请粘贴回调链接 (pixiv://account/login?code=...) 或直接粘贴 code，留空取消：", false)
                val pasted = readlnOrNull()?.trim().orEmpty()
                if (pasted.isBlank()) {
                    rt.emit(
                        PtiloResponse.failure<AccountSummaryDto>(ErrorCode.INVALID_ARGUMENT, "已取消命令行登录"),
                        AccountSummaryDto.serializer()
                    ) { "" }
                    return
                }
                rt.emit(rt.auth.completePkceLogin(pasted, startData.codeVerifier), AccountSummaryDto.serializer()) {
                    "命令行 PKCE 登录成功: ${it.userName} (UID=${it.userId})"
                }
            }
        }
    }
}

class AuthCopyTokenCommand : CliktCommand(name = "copy-token") {
    override fun help(context: Context) = "将 Refresh Token 直接复制到系统剪贴板（不打印 Token 本身）"
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "目标账号 UID，省略时使用当前活跃账号").long().optional()

    override fun run() {
        val uid = userId ?: rt.auth.status().data?.activeAccount?.userId
        val token = uid?.let { rt.auth.refreshTokenFor(it) }
        if (uid == null || token.isNullOrBlank()) {
            rt.emit(
                PtiloResponse.failure<Map<String, String>>(
                    ErrorCode.NOT_FOUND,
                    if (uid == null) "当前未登录任何 Pixiv 账号" else "账号 UID=$uid 没有可复制的 Refresh Token"
                ),
                MapSerializer(String.serializer(), String.serializer())
            ) { "" }
            return
        }
        val copied = runCatching {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(token), null)
        }.isSuccess
        if (!copied) {
            rt.emit(
                PtiloResponse.failure<Map<String, String>>(
                    ErrorCode.IO_ERROR,
                    "无法访问系统剪贴板，请确认当前环境支持图形界面"
                ),
                MapSerializer(String.serializer(), String.serializer())
            ) { "" }
            return
        }
        rt.emit(
            PtiloResponse.success(
                data = mapOf("userId" to uid.toString()),
                meta = PtiloMeta(command = "auth.copy_token", activeUserId = uid)
            ),
            MapSerializer(String.serializer(), String.serializer())
        ) { "已复制账号 UID=$uid 的 Refresh Token 到剪贴板" }
    }
}

class AuthListCommand : CliktCommand(name = "list") {
    private val rt by requireObject<CliRuntime>()
    override fun run() {
        rt.emit(rt.auth.listAccounts(), ListSerializer(AccountSummaryDto.serializer())) { list ->
            if (list.isEmpty()) "无已保存账号"
            else list.joinToString("\n") { "${if (it.isActive) "*" else " "} ${it.userId} ${it.userName} (@${it.userAccount})" }
        }
    }
}

class AuthSwitchCommand : CliktCommand(name = "switch") {
    override fun help(context: Context) = "切换当前活跃 Pixiv 账号"
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "目标账号 UID").long()
    override fun run() {
        rt.emit(rt.auth.switchAccount(userId), AuthStatusDto.serializer()) {
            "已切换至账号: ${it.activeAccount?.userName} (UID=${it.activeAccount?.userId})"
        }
    }
}

class AuthRemoveCommand : CliktCommand(name = "remove") {
    override fun help(context: Context) = "移除已保存的 Pixiv 账号"
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "要移除的账号 UID").long()
    override fun run() {
        rt.emit(rt.auth.removeAccount(userId), AuthStatusDto.serializer()) {
            "已移除账号 UID=$userId (剩余 ${it.totalAccounts} 个账号)"
        }
    }
}
