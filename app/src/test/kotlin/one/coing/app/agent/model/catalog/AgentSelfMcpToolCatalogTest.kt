package one.coing.app.agent.model.catalog

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentSelfMcpToolCatalogTest {
    @Test
    fun configureMcpSchemaExposesActionsWithoutLeakingToken() {
        val tools = JSONArray()
        AgentSelfMcpToolCatalog.appendTo(tools)

        val function = tools.getJSONObject(0).getJSONObject("function")
        assertEquals("eta_configure_mcp", function.getString("name"))
        val description = function.getString("description")
        assertTrue(description.contains("never echoed back"))
        val parameters = function.getJSONObject("parameters")
        val action = parameters.getJSONObject("properties").getJSONObject("action")
        assertEquals(
            setOf("list", "add", "update", "delete", "refresh", "set_tool"),
            action.getJSONArray("enum").let { array ->
                (0 until array.length()).mapTo(mutableSetOf()) { array.getString(it) }
            },
        )
        assertEquals("action", parameters.getJSONArray("required").getString(0))
    }

    @Test
    fun localSkillInstallSchemaIsAlwaysOffered() {
        val tools = JSONArray()
        AgentSkillToolCatalog.appendTo(tools)
        val names = (0 until tools.length()).map {
            tools.getJSONObject(it).getJSONObject("function").getString("name")
        }
        assertTrue("skills_install_local" in names)
    }
}
