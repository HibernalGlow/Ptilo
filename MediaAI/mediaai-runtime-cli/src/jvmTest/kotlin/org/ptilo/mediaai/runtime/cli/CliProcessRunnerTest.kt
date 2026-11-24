package org.ptilo.mediaai.runtime.cli

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.ptilo.mediaai.core.task.TaskProgress
import java.io.File
import java.nio.file.Files

class CliProcessRunnerTest {

    private val runner = CliProcessRunner()

    @Test
    fun testExecuteEchoCommandSuccessfully() = runBlocking {
        val isWindows = System.getProperty("os.name").lowercase().contains("win")
        val executable = if (isWindows) {
            File("C:\\Windows\\System32\\cmd.exe")
        } else {
            File("/bin/sh")
        }

        if (!executable.exists() || !executable.canExecute()) return@runBlocking

        val args = if (isWindows) {
            listOf("/c", "echo 50.0% [ 5.0s / 10.0s ETA]")
        } else {
            listOf("-c", "echo '50.0% [ 5.0s / 10.0s ETA]'")
        }

        var observedProgress: TaskProgress? = null
        val result = runner.execute(
            executable = executable,
            arguments = args,
            progressParser = { line, callback ->
                NcnnProgressParser.parseLine(line, 100, callback)
            },
            onProgress = { p -> observedProgress = p }
        )

        assertTrue(result.isSuccess)
        assertEquals(0, result.getOrNull())
        assertNotNull(observedProgress)
        assertEquals(0.5f, observedProgress!!.current, 0.01f)
    }

    @Test
    fun testExecuteNonExistentExecutableFails() = runBlocking {
        val fakeFile = File("/tmp/non_existent_ptilo_exec_binary_999")
        val result = runner.execute(fakeFile, listOf("arg"))
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun testExecuteFailingCommandReturnsFailure() = runBlocking {
        val isWindows = System.getProperty("os.name").lowercase().contains("win")
        val executable = if (isWindows) {
            File("C:\\Windows\\System32\\cmd.exe")
        } else {
            File("/bin/sh")
        }

        if (!executable.exists() || !executable.canExecute()) return@runBlocking

        val args = if (isWindows) {
            listOf("/c", "exit 42")
        } else {
            listOf("-c", "exit 42")
        }

        val result = runner.execute(executable, args)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }
}
