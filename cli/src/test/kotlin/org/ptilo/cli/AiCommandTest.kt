package org.ptilo.cli

import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.testing.test
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.ptilo.core.contracts.ExitCodes
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

class AiCommandTest {

    private lateinit var directory: File

    @Before
    fun setup() {
        directory = Files.createTempDirectory("ptilo-cli-ai-test-").toFile()
    }

    @After
    fun cleanup() {
        directory.deleteRecursively()
    }

    private fun createRoot() = PtiloRootCommand { JvmPtiloStorageProvider(directory) }.subcommands(
        AiCommand().subcommands(AiTestCommand(), AiDownloadCommand(), AiUpscaleCommand(), AiMattingCommand()),
        AiTestDirectCommand()
    )

    @Test
    fun testAiTestCommandRunsSuccessfully() {
        val root = createRoot()
        val result = root.test("ai test")
        assertEquals(result.output, ExitCodes.SUCCESS, result.statusCode)
        assertTrue(result.output.contains("=== Ptilo MediaAI 诊断与自检 (MediaAI Test) ==="))
        assertTrue(result.output.contains("流水线"))
        assertTrue(result.output.contains("[OK] MediaAI 核心环境与自检功能正常运行"))
    }

    @Test
    fun testAiTestDirectCommandRunsSuccessfully() {
        val root = createRoot()
        val result = root.test("ai-test")
        assertEquals(result.output, ExitCodes.SUCCESS, result.statusCode)
        assertTrue(result.output.contains("=== Ptilo MediaAI 诊断与自检 (MediaAI Test) ==="))
    }

    @Test
    fun testAiTestJsonOutputEnvelope() {
        val root = createRoot()
        val result = root.test("--json ai test")
        assertEquals(result.output, ExitCodes.SUCCESS, result.statusCode)
        val json = Json.parseToJsonElement(result.output.trim()).jsonObject
        assertTrue(json["ok"]?.jsonPrimitive?.boolean == true)
        assertNotNull(json["data"])
    }

    @Test
    fun testAiUpscaleAndMattingCommands() {
        val root = createRoot()
        val inputFile = File(directory, "test_input.png")
        val sampleImg = BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB)
        val g = sampleImg.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, 16, 16)
        g.color = Color.RED
        g.fillRect(4, 4, 8, 8)
        g.dispose()
        ImageIO.write(sampleImg, "png", inputFile)

        val upscaledFile = File(directory, "test_upscaled.png")
        val upscaleResult = root.test("ai upscale ${inputFile.absolutePath} -o ${upscaledFile.absolutePath} -s 2")
        assertEquals(upscaleResult.output, ExitCodes.SUCCESS, upscaleResult.statusCode)
        assertTrue(upscaledFile.exists())
        val upscaledImg = ImageIO.read(upscaledFile)
        assertEquals(32, upscaledImg.width)
        assertEquals(32, upscaledImg.height)

        val mattingFile = File(directory, "test_matting.png")
        val mattingResult = root.test("ai matting ${inputFile.absolutePath} -o ${mattingFile.absolutePath}")
        assertEquals(mattingResult.output, ExitCodes.SUCCESS, mattingResult.statusCode)
        assertTrue(mattingFile.exists())
        val mattingImg = ImageIO.read(mattingFile)
        assertEquals(16, mattingImg.width)
        assertEquals(16, mattingImg.height)
    }
}
