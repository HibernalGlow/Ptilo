package org.ptilo.plugin.zipline

import app.cash.zipline.Zipline
import app.cash.zipline.ZiplineManifest
import app.cash.zipline.ZiplineService
import app.cash.zipline.loader.ZiplineFile
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import okio.Buffer
import kotlinx.coroutines.withContext
import org.ptilo.plugin.api.GenericPluginServices
import org.ptilo.plugin.api.HostCapabilities
import org.ptilo.plugin.api.HostHttpService
import org.ptilo.plugin.api.HostLogService
import org.ptilo.plugin.api.HostStorageService
import org.ptilo.plugin.api.PluginActivationResult
import org.ptilo.plugin.api.PluginCoreService
import org.ptilo.plugin.api.PluginManifest
import org.ptilo.plugin.api.PluginRuntimeInfo

/**
 * 单个 Zipline 插件的隔离运行时实例：
 * - 每个插件独占单线程 Dispatcher（Zipline/QuickJS 线程亲和性要求）
 * - 统一托管所有 `take<T>()` 获取的跨边界服务引用，停止时逐一 `close()` 并关闭 `Zipline` 与线程池
 * - 异常隔离：所有调用经 `runSafely` 捕获，避免单插件异常导致宿主崩溃
 */
class ZiplinePluginInstance private constructor(
    val manifest: PluginManifest,
    private val pluginDir: File,
    private val executorDispatcher: ExecutorCoroutineDispatcher,
    @PublishedApi internal val zipline: Zipline,
    private val coreService: PluginCoreService
) {
    private val trackedServices = mutableListOf<ZiplineService>()

    val dispatcher: CoroutineDispatcher get() = executorDispatcher

    @Volatile
    var isClosed: Boolean = false
        private set

    suspend fun activate(capabilities: HostCapabilities): Result<PluginActivationResult> = runSafely {
        coreService.onActivate(capabilities)
    }

    suspend fun getRuntimeInfo(): Result<PluginRuntimeInfo> = runSafely {
        coreService.getPluginInfo()
    }

    /**
     * 从插件侧安全获取 ZiplineService，并纳入实例生命周期托管。
     *
     * 注意：`Zipline.take<T>()` 的 T 必须由 Zipline 编译器插件在**调用点**展开成具体接口类型，
     * 因此这里接收一个以 [Zipline] 为接收者的 lambda，由宿主模块写出 `take<具体接口>(name)`。
     */
    suspend fun <T : ZiplineService> takeTracked(take: Zipline.() -> T): Result<T> = runSafely {
        val service = zipline.take()
        trackService(service)
        service
    }

    @PublishedApi
    internal fun trackService(service: ZiplineService) {
        synchronized(trackedServices) {
            trackedServices.add(service)
        }
    }

    suspend fun <R> runSafely(block: suspend () -> R): Result<R> {
        if (isClosed) {
            return Result.failure(IllegalStateException("插件 ${manifest.id} 已停止"))
        }
        return withContext(executorDispatcher) {
            runCatching { block() }
        }
    }

    suspend fun stopAndClose() {
        if (isClosed) return
        isClosed = true
        withContext(executorDispatcher) {
            runCatching { coreService.onDeactivate() }
            synchronized(trackedServices) {
                trackedServices.asReversed().forEach { svc ->
                    runCatching { svc.close() }
                }
                trackedServices.clear()
            }
            runCatching { coreService.close() }
            runCatching { zipline.close() }
        }
        runCatching { executorDispatcher.close() }
    }

    companion object {
        /**
         * 从本地解压目录加载 Zipline 插件（含 `manifest.zipline.json` 与 `*.zipline` 字节码模块）。
         */
        suspend fun start(
            manifest: PluginManifest,
            pluginDir: File,
            logService: HostLogService,
            storageService: HostStorageService,
            httpService: HostHttpService,
            extraHostBindings: (Zipline) -> Unit = {}
        ): Result<ZiplinePluginInstance> {
            val threadName = "ptilo-zipline-${manifest.id}"
            val dispatcher = Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, threadName).apply { isDaemon = true }
            }.asCoroutineDispatcher()

            return withContext(dispatcher) {
                runCatching {
                    val ziplineManifestFile = File(pluginDir, manifest.ziplineManifestPath)
                    require(ziplineManifestFile.exists()) {
                        "未找到 Zipline Manifest: ${ziplineManifestFile.absolutePath}"
                    }
                    val ziplineManifest = ZiplineManifest.decodeJson(ziplineManifestFile.readText(Charsets.UTF_8))

                    val zipline = Zipline.create(dispatcher)
                    try {
                        // 1. 绑定通用宿主基础服务与 Ptilo 扩展宿主服务
                        zipline.bind<HostLogService>(GenericPluginServices.HOST_LOG, logService)
                        zipline.bind<HostStorageService>(GenericPluginServices.HOST_STORAGE, storageService)
                        zipline.bind<HostHttpService>(GenericPluginServices.HOST_HTTP, httpService)
                        extraHostBindings(zipline)

                        // 2. 按 ZiplineManifest 模块拓扑顺序加载 QuickJS 字节码（*.zipline）
                        for ((moduleName, moduleMeta) in ziplineManifest.modules) {
                            val moduleFile = File(pluginDir, moduleMeta.url)
                            require(moduleFile.exists()) {
                                "缺少插件模块文件: ${moduleMeta.url}"
                            }
                            // .zipline 是 Zipline 容器格式（"Zipline" 头 + 版本 + QuickJS 字节码），
                            // 必须先用 ZiplineFile 解包，直接把容器字节丢给 loadJsModule 会报
                            // "invalid version (90 expected=1)"（90 即 'Z'）。
                            val ziplineFile = ZiplineFile.read(
                                Buffer().apply { write(moduleFile.readBytes()) }
                            )
                            zipline.loadJsModule(ziplineFile.quickjsBytecode.toByteArray(), moduleName)
                        }

                        // 3. 启动插件入口函数，完成插件侧 `bind<T>()`
                        //    Zipline 生成的模块结尾通常自带 `mainWrapper();`，模块加载时入口已执行；
                        //    因此这里只在模块真的导出了同名可调用函数时才显式调用，避免
                        //    "cannot read property 'x' of undefined"。
                        val mainModule = ziplineManifest.mainModuleId
                        val mainFn = ziplineManifest.mainFunction ?: manifest.entrypoint
                        if (!mainModule.isNullOrBlank() && mainFn.isNotBlank()) {
                            val moduleIdLiteral = mainModule.replace("'", "\\'")
                            val fnLiteral = mainFn.replace("'", "\\'")
                            val exported = zipline.quickJs.evaluate(
                                script = "typeof require('$moduleIdLiteral')['$fnLiteral']",
                                fileName = "${manifest.id}:entrypoint-probe.js"
                            )
                            if (exported == "function") {
                                zipline.quickJs.evaluate(
                                    script = "require('$moduleIdLiteral')['$fnLiteral']();",
                                    fileName = "${manifest.id}:entrypoint.js"
                                )
                            }
                        }

                        val coreService = zipline.take<PluginCoreService>(GenericPluginServices.PLUGIN_CORE)
                        ZiplinePluginInstance(
                            manifest = manifest,
                            pluginDir = pluginDir,
                            executorDispatcher = dispatcher,
                            zipline = zipline,
                            coreService = coreService
                        )
                    } catch (e: Throwable) {
                        runCatching { zipline.close() }
                        throw e
                    }
                }.onFailure {
                    runCatching { dispatcher.close() }
                }
            }
        }
    }
}
