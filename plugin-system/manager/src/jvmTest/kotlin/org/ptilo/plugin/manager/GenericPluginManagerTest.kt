package org.ptilo.plugin.manager

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.plugin.api.HostHttpRequest
import org.ptilo.plugin.api.HostHttpResponse
import org.ptilo.plugin.api.PluginLifecycleState
import org.ptilo.plugin.api.PluginManifest
import org.ptilo.plugin.api.PluginPermission

class GenericPluginManagerTest {

    private val json = Json { prettyPrint = true }

    private fun createTempEnv(): Pair<File, GenericPluginManager> {
        val root = File.createTempFile("ptilo_pm_test_", "").apply { delete(); mkdirs() }
        val env = object : PluginHostEnvironment {
            override val hostId: String = "ptilo-test"
            override val hostVersion: String = "2.0.1"
            override val platform: String = "cli"
            override val pluginsRootDir: File = root
            override val supportsMcp: Boolean = true
            override fun log(level: String, pluginId: String, tag: String, message: String) = Unit
            override suspend fun executeHttp(pluginId: String, request: HostHttpRequest): HostHttpResponse =
                HostHttpResponse(200, "{}")
        }
        return root to GenericPluginManager(env, PluginPackageDownloader { _, f -> Result.success(f) })
    }

    private fun buildPtPluginArchive(
        targetFile: File,
        manifest: PluginManifest,
        extraEntries: Map<String, String> = emptyMap()
    ) {
        ZipOutputStream(FileOutputStream(targetFile)).use { zos ->
            zos.putNextEntry(ZipEntry("plugin.json"))
            zos.write(json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("manifest.zipline.json"))
            zos.write("""{"modules":{},"mainModuleId":null,"mainFunction":null}""".toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            extraEntries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }

    @Test
    fun testInstallUpdatePermissionApprovalAndUninstall() = runBlocking {
        val (root, manager) = createTempEnv()
        try {
            val v1Pkg = File(root, "sample-1.0.0.ptplugin")
            buildPtPluginArchive(
                v1Pkg,
                PluginManifest(
                    id = "org.example.demo",
                    name = "Demo Plugin",
                    version = "1.0.0",
                    permissions = listOf(PluginPermission.HOST_READ)
                )
            )

            val installed = manager.installFromLocalFile(v1Pkg, approvePermissions = true).getOrThrow()
            assertTrue(installed.enabled)
            assertEquals(PluginLifecycleState.ENABLED, installed.state)
            assertEquals(listOf(PluginPermission.HOST_READ), installed.approvedPermissions)

            // 更新至 1.1.0 并新增 HOST_WRITE 权限 -> 必须暂停自动启用并要求二次确认
            val v2Pkg = File(root, "sample-1.1.0.ptplugin")
            buildPtPluginArchive(
                v2Pkg,
                PluginManifest(
                    id = "org.example.demo",
                    name = "Demo Plugin",
                    version = "1.1.0",
                    permissions = listOf(PluginPermission.HOST_READ, PluginPermission.HOST_WRITE)
                )
            )

            val updated = manager.installFromLocalFile(v2Pkg, approvePermissions = true).getOrThrow()
            assertFalse(updated.enabled)
            assertEquals(PluginLifecycleState.PENDING_PERMISSION_APPROVAL, updated.state)
            assertEquals(listOf(PluginPermission.HOST_WRITE), updated.pendingNewPermissions)

            // 确认新增权限后恢复启用
            val approved = manager.approvePendingPermissions("org.example.demo").getOrThrow()
            assertTrue(approved.enabled)
            assertTrue(approved.pendingNewPermissions.isEmpty())
            assertTrue(PluginPermission.HOST_WRITE in approved.approvedPermissions)

            // 卸载清理
            assertTrue(manager.uninstall("org.example.demo", purgeStorage = true).getOrThrow())
            assertTrue(manager.listInstalled().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun testZipSlipBlocked() = runBlocking {
        val (root, manager) = createTempEnv()
        try {
            val evilPkg = File(root, "evil.ptplugin")
            buildPtPluginArchive(
                evilPkg,
                PluginManifest(id = "org.example.evil", name = "Evil", version = "1.0.0"),
                extraEntries = mapOf("../../escaped.txt" to "pwned")
            )
            val res = manager.installFromLocalFile(evilPkg)
            assertTrue(res.isFailure)
            assertTrue(res.exceptionOrNull()?.message?.contains("路径穿越") == true)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun testIncompatibleHostVersionRejected() = runBlocking {
        val (root, manager) = createTempEnv()
        try {
            val futurePkg = File(root, "future.ptplugin")
            buildPtPluginArchive(
                futurePkg,
                PluginManifest(
                    id = "org.example.future",
                    name = "Future",
                    version = "1.0.0",
                    minHostVersion = "9.9.0"
                )
            )
            val res = manager.installFromLocalFile(futurePkg)
            assertTrue(res.isFailure)
            assertTrue(res.exceptionOrNull()?.message?.contains("宿主版本") == true)
        } finally {
            root.deleteRecursively()
        }
    }
}
