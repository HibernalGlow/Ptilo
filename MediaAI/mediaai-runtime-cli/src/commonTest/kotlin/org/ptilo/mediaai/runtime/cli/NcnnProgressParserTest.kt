package org.ptilo.mediaai.runtime.cli

import org.ptilo.mediaai.core.task.TaskProgress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NcnnProgressParserTest {

    @Test
    fun testParsePercentageLine() {
        var progress: TaskProgress? = null
        val line = "45.5% [ 12.3s / 15.0s ETA]"
        NcnnProgressParser.parseLine(line, 100) { p -> progress = p }

        assertTrue(progress != null)
        assertEquals(0.455f, progress!!.current, 0.001f)
        assertEquals(15.0f, progress!!.etaSeconds, 0.001f)
    }

    @Test
    fun testParseTileLine() {
        var progress: TaskProgress? = null
        val line = "TILE 10"
        NcnnProgressParser.parseLine(line, 20) { p -> progress = p }

        assertTrue(progress != null)
        assertEquals(0.5f, progress!!.current, 0.001f)
    }
}
