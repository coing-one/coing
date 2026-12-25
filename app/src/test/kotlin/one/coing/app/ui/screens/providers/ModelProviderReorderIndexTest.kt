package one.coing.app.ui.screens.providers

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelProviderReorderIndexTest {
    @Test
    fun reorderFirstItemIndexAccountsForCategoryTabs() {
        // LazyColumn 顺序：category_tabs(0)、header_controls(1)、primary_title(2)，供应商行从 3 开始。
        assertEquals(3, REORDER_FIRST_ITEM_INDEX)
    }
}
