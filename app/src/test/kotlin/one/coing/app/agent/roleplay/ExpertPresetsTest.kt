package one.coing.app.agent.roleplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpertPresetsTest {
    @Test
    fun twelveGeneralExpertsAreCompleteUniqueAndHaveOutputFormat() {
        val presets = ExpertPresets.all
        assertEquals(12, presets.size)
        assertEquals(12, presets.map { it.id }.toSet().size)
        assertEquals(12, presets.map { it.name }.toSet().size)
        assertTrue(presets.all { it.id.startsWith(ExpertPresets.ID_PREFIX) })
        assertTrue(presets.all { it.summary.isNotBlank() && it.category.isNotBlank() })
        assertTrue(presets.all { it.greeting.isNotBlank() })
        assertTrue(presets.all { it.systemPrompt.length >= 80 })
        assertTrue(presets.all { it.systemPrompt.contains("输出格式") })
        assertFalse(presets.any { it.systemPrompt.contains('\uFFFD') || it.greeting.contains('\uFFFD') })
        assertTrue(presets.all { it.color != 0 })
        assertNotEquals(1, presets.map { it.color }.toSet().size)
        assertEquals(
            setOf("编程助手", "代码审查", "写作润色", "翻译官", "学习导师", "产品经理",
                "数据分析师", "营销文案", "旅行规划", "健身教练", "面试官", "英语陪练"),
            presets.map { it.name }.toSet(),
        )
    }
}
