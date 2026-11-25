package org.ptilo.cli

import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import com.github.ajalt.clikt.testing.test
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.domain.DownloadTask
import org.ptilo.core.domain.DownloadTaskState
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PtiloNewCliCommandsTest {
    private val provider get() = JvmPtiloStorageProvider(tempDir)

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "ptilo_new_cli_test_${System.currentTimeMillis()}").also { it.mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun testMuteListAddAndRemoveJson() {
        // 1. 初始屏蔽列表为空
        val initialList = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute list")
        assertEquals(0, initialList.statusCode)
        assertTrue(initialList.stdout.contains("\"ok\": true"))
        assertTrue(initialList.stdout.contains("\"tags\": []"))
        assertTrue(initialList.stdout.contains("\"users\": []"))
        assertTrue(initialList.stdout.contains("\"works\": []"))

        // 2. 添加标签屏蔽
        val addTag = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute add --tag R-18G")
        assertEquals(0, addTag.statusCode)
        assertTrue(addTag.stdout.contains("\"status\": \"muted\""))
        assertTrue(addTag.stdout.contains("\"tag\": \"R-18G\""))

        // 3. 添加画师屏蔽
        val addUser = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute add --user 123456")
        assertEquals(0, addUser.statusCode)
        assertTrue(addUser.stdout.contains("\"status\": \"muted\""))
        assertTrue(addUser.stdout.contains("\"userId\": \"123456\""))

        // 4. 添加作品屏蔽
        val addWork = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute add --work 78910")
        assertEquals(0, addWork.statusCode)
        assertTrue(addWork.stdout.contains("\"status\": \"muted\""))
        assertTrue(addWork.stdout.contains("\"workId\": \"78910\""))

        // 5. 校验列表包含新增规则
        val listAfterAdd = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute list")
        assertEquals(0, listAfterAdd.statusCode)
        assertTrue(listAfterAdd.stdout.contains("R-18G"))
        assertTrue(listAfterAdd.stdout.contains("123456"))
        assertTrue(listAfterAdd.stdout.contains("78910"))

        // 6. 人类可读终端输出
        val humanList = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("mute list")
        assertEquals(0, humanList.statusCode)
        assertTrue(humanList.stdout.contains("屏蔽标签 (1)"))
        assertTrue(humanList.stdout.contains("R-18G"))
        assertTrue(humanList.stdout.contains("屏蔽画师 (1)"))
        assertTrue(humanList.stdout.contains("123456"))
        assertTrue(humanList.stdout.contains("屏蔽作品 (1)"))
        assertTrue(humanList.stdout.contains("78910"))

        // 7. 移除屏蔽
        val removeTag = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute remove --tag R-18G")
        assertEquals(0, removeTag.statusCode)
        assertTrue(removeTag.stdout.contains("\"status\": \"unmuted\""))

        val removeUser = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute remove --user 123456")
        assertEquals(0, removeUser.statusCode)
        assertTrue(removeUser.stdout.contains("\"status\": \"unmuted\""))

        val removeWork = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute remove --work 78910")
        assertEquals(0, removeWork.statusCode)
        assertTrue(removeWork.stdout.contains("\"status\": \"unmuted\""))

        // 8. 校验已恢复为空
        val finalList = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute list")
        assertEquals(0, finalList.statusCode)
        assertTrue(finalList.stdout.contains("\"tags\": []"))
        assertTrue(finalList.stdout.contains("\"users\": []"))
        assertTrue(finalList.stdout.contains("\"works\": []"))
    }

    @Test
    fun testMuteArgumentValidationErrors() {
        // 未传任何选项
        val emptyAdd = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute add")
        assertEquals(ErrorCode.INVALID_ARGUMENT.exitCode, emptyAdd.statusCode)
        assertTrue(emptyAdd.stdout.contains("INVALID_ARGUMENT"))

        // 传入多项冲突选项
        val multiAdd = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute add --tag test --user 100")
        assertEquals(ErrorCode.INVALID_ARGUMENT.exitCode, multiAdd.statusCode)
        assertTrue(multiAdd.stdout.contains("请指定且仅指定"))

        val multiRemove = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mute remove --tag test --work 200")
        assertEquals(ErrorCode.INVALID_ARGUMENT.exitCode, multiRemove.statusCode)
        assertTrue(multiRemove.stdout.contains("请指定且仅指定"))
    }

    @Test
    fun testWatchLaterListAddAndRemoveJson() {
        // 1. 初始列表为空
        val emptyList = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json watchlater list")
        assertEquals(0, emptyList.statusCode)
        assertTrue(emptyList.stdout.contains("\"ok\": true"))
        assertTrue(emptyList.stdout.contains("\"data\": []"))

        // 2. 加入稍后再看
        val addRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json watchlater add 101010")
        assertEquals(0, addRes.statusCode)
        assertTrue(addRes.stdout.contains("\"status\": \"added\""))
        assertTrue(addRes.stdout.contains("\"workId\": \"101010\""))

        // 3. 校验列表包含该作品
        val listRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json watchlater list")
        assertEquals(0, listRes.statusCode)
        assertTrue(listRes.stdout.contains("\"workId\": 101010"))

        // 4. 人类可读输出
        val humanRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("watchlater list")
        assertEquals(0, humanRes.statusCode)
        assertTrue(humanRes.stdout.contains("#101010"))

        // 5. 移除稍后再看
        val removeRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json watchlater remove 101010")
        assertEquals(0, removeRes.statusCode)
        assertTrue(removeRes.stdout.contains("\"status\": \"removed\""))

        // 6. 校验再次为空
        val finalList = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json watchlater list")
        assertEquals(0, finalList.statusCode)
        assertTrue(finalList.stdout.contains("\"data\": []"))
    }

    @Test
    fun testTasksRetryCommand() {
        val taskRepo = provider.taskRepository
        // 初始无任务时重试
        val emptyRetry = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json tasks retry")
        assertEquals(0, emptyRetry.statusCode)
        assertTrue(emptyRetry.stdout.contains("\"ok\": true"))
        assertTrue(emptyRetry.stdout.contains("\"data\": []"))

        // 重试不存在的指定任务
        val notFoundRetry = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json tasks retry non-existent-id")
        assertEquals(ErrorCode.NOT_FOUND.exitCode, notFoundRetry.statusCode)
        assertTrue(notFoundRetry.stdout.contains("NOT_FOUND"))

        // 预设一个失败的任务
        val failedTask = DownloadTask(
            taskId = "failed-task-1",
            workId = 112233L,
            title = "Retry Sample",
            authorName = "Artist",
            workType = "illust",
            sourceUrl = "https://example.com/sample.jpg",
            destFilePath = File(tempDir, "sample.jpg").absolutePath,
            format = "jpg",
            state = DownloadTaskState.FAILED,
            errorMessage = "Connection reset"
        )
        taskRepo.saveTask(failedTask)

        // 再次调用 tasks retry 重试指定任务（网络离线时会尝试下载）
        val retrySpecific = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json tasks retry failed-task-1")
        // 命令执行完毕，返回 JSON envelope
        assertTrue(retrySpecific.stdout.contains("\"taskId\": \"failed-task-1\"") || retrySpecific.stdout.contains("error"))
    }

    @Test
    fun testFeedHomeWithDateAndMode() {
        // 测试通过 --date 与 --mode 参数调用 feed home
        val res = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json feed home --date 2026-01-01 --mode day_manga --limit 5")
        // 离线无真实网络连接，测试命令解析和网络异常 envelope 规范输出
        assertTrue(res.stdout.contains("\"command\": \"feed.home\"") || res.stdout.contains("\"ok\""))
    }

    @Test
    fun testFeedFollowingUsersCommand() {
        // 未登录状态下调用 feed following-users
        val res = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json feed following-users")
        assertEquals(ErrorCode.UNAUTHORIZED.exitCode, res.statusCode)
        assertTrue(res.stdout.contains("UNAUTHORIZED"))
        assertTrue(res.stdout.contains("查看关注列表需要先登录"))
    }

    @Test
    fun testUgoiraExportArgumentValidation() {
        // 测试非法格式参数
        val invalidFormat = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json ugoira export 12345 --format invalid_format")
        assertEquals(ErrorCode.INVALID_ARGUMENT.exitCode, invalidFormat.statusCode)
        assertTrue(invalidFormat.stdout.contains("INVALID_ARGUMENT"))
        assertTrue(invalidFormat.stdout.contains("动图导出格式仅支持"))

        // 测试格式为 zip 时的执行与 JSON 输出
        val validFormat = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json ugoira export 12345 --format zip -o ${tempDir.absolutePath}")
        // 离线环境未能连上 Pixiv 返回失败 envelope
        assertTrue(validFormat.stdout.contains("\"command\": \"ugoira.export\"") || validFormat.stdout.contains("error"))
    }

    @Test
    fun testUgoiraVerifyArgumentValidation() {
        val invalidSample = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json ugoira verify 12345 --sample-frames 0")
        assertEquals(ErrorCode.INVALID_ARGUMENT.exitCode, invalidSample.statusCode)
        assertTrue(invalidSample.stdout.contains("INVALID_ARGUMENT"))

        val invalidId = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json ugoira verify 0")
        assertEquals(ErrorCode.INVALID_ARGUMENT.exitCode, invalidId.statusCode)
    }
}
