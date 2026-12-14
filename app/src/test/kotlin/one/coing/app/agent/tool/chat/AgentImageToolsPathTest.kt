package one.coing.app.agent.tool.chat

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentImageToolsPathTest {
    @Test
    fun missingPathReturnsNull() {
        assertNull(parseReadImagePath(JSONObject()))
        assertNull(parseReadImagePath(JSONObject().put("path", "")))
        assertNull(parseReadImagePath(JSONObject().put("path", "   ")))
    }

    @Test
    fun presentPathIsTrimmed() {
        assertEquals(
            "/storage/emulated/0/Pictures/a.jpg",
            parseReadImagePath(JSONObject().put("path", " /storage/emulated/0/Pictures/a.jpg ")),
        )
    }
}
