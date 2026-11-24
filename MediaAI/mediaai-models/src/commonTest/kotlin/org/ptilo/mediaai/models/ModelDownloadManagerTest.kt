package org.ptilo.mediaai.models

import org.ptilo.mediaai.models.download.ModelDownloadManager
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModelDownloadManagerTest {

    @Test
    fun testComputeSha256() {
        val tempFile = File.createTempFile("sha_test", ".txt")
        try {
            tempFile.writeText("ptilo-media-ai-test")
            val sha = ModelDownloadManager.computeSha256(tempFile)
            assertTrue(sha.isNotEmpty())
            assertEquals(64, sha.length)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun testIsModelReadyWhenFilesExist() {
        val tempDir = File.createTempFile("ptilo_model_base", "").apply {
            delete()
            mkdirs()
        }
        try {
            val model = UpscaleModel.REAL_ESRGAN
            assertFalse(ModelDownloadManager.isModelReady(tempDir, model))

            val modelDir = ModelDownloadManager.getModelDir(tempDir, model)
            modelDir.mkdirs()

            // 创建所需的所有模型文件
            for (f in model.modelFiles) {
                File(modelDir, f).writeText("dummy-weights")
            }

            assertTrue(ModelDownloadManager.isModelReady(tempDir, model))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
