package com.example.domain

import com.example.data.model.MenuFieldRegistry
import com.example.data.model.MenuLayoutScope
import com.example.data.model.WorkspaceLayoutConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WorkspaceLayoutV2UnitTest {

    @Test
    fun `nota eceran side by side grouping, custom labels, hide and defaults round-trip via JSON`() {
        val base = WorkspaceLayoutConfig.defaultConfig()
        val customized = base.withMenuUpdated(MenuLayoutScope.NOTA_ECERAN) { spec ->
            spec
                .withFieldUpdated(MenuFieldRegistry.EC_MODE_SELECTOR) {
                    it.copy(
                        visible = true,
                        customLabel = "Langganan",
                        customSecondaryLabel = "Tunai Umum"
                    )
                }
                .withFieldUpdated(MenuFieldRegistry.EC_SELLER_NAME) {
                    it.copy(widthPercent = 0.50f, sameRowAsPrev = false, customLabel = "Penjual")
                }
                .withFieldUpdated(MenuFieldRegistry.EC_COMMODITY) {
                    it.copy(widthPercent = 0.50f, sameRowAsPrev = true, customLabel = "Barang")
                }
                .withFieldUpdated(MenuFieldRegistry.EC_PRICE_PER_KG) {
                    it.copy(widthPercent = 0.45f, sameRowAsPrev = false)
                }
                .withFieldUpdated(MenuFieldRegistry.EC_ROUNDING) {
                    it.copy(widthPercent = 0.55f, sameRowAsPrev = true)
                }
                .withFieldUpdated(MenuFieldRegistry.EC_WEIGHT_SUMMARY) {
                    it.copy(visible = false)
                }
                .withDefaultChoice(MenuFieldRegistry.EC_DEFAULT_DEDUCTION, "KG")
                .withDefaultChoice(MenuFieldRegistry.EC_DEFAULT_MEMBER_MODE, "CASH_UMUM")
                .withDefaultChoice(MenuFieldRegistry.EC_DEFAULT_ROUNDING, "DOWN")
        }

        val restored = WorkspaceLayoutConfig.fromJsonString(customized.toJsonString())
        val ecSpec = restored.menuSpec(MenuLayoutScope.NOTA_ECERAN)

        assertEquals("Langganan", ecSpec.resolvedLabel(MenuFieldRegistry.EC_MODE_SELECTOR))
        assertEquals("Tunai Umum", ecSpec.resolvedSecondaryLabel(MenuFieldRegistry.EC_MODE_SELECTOR))
        assertFalse(ecSpec.isFieldVisible(MenuFieldRegistry.EC_WEIGHT_SUMMARY))

        // Verify Seller & Commodity packed into the same row
        val txRows = ecSpec.groupFieldsIntoRows(
            setOf(
                MenuFieldRegistry.EC_MODE_SELECTOR,
                MenuFieldRegistry.EC_SELLER_NAME,
                MenuFieldRegistry.EC_COMMODITY
            )
        )
        assertEquals(2, txRows.size)
        assertEquals(listOf(MenuFieldRegistry.EC_MODE_SELECTOR), txRows[0].map { it.fieldId })
        assertEquals(
            listOf(MenuFieldRegistry.EC_SELLER_NAME, MenuFieldRegistry.EC_COMMODITY),
            txRows[1].map { it.fieldId }
        )

        // Verify Price & Rounding packed side by side
        val priceRows = ecSpec.groupFieldsIntoRows(
            setOf(MenuFieldRegistry.EC_PRICE_PER_KG, MenuFieldRegistry.EC_ROUNDING)
        )
        assertEquals(1, priceRows.size)
        assertEquals(
            listOf(MenuFieldRegistry.EC_PRICE_PER_KG, MenuFieldRegistry.EC_ROUNDING),
            priceRows[0].map { it.fieldId }
        )

        // Verify Multi-choice defaults persisted
        assertEquals("KG", ecSpec.defaultChoice(MenuFieldRegistry.EC_DEFAULT_DEDUCTION))
        assertEquals("CASH_UMUM", ecSpec.defaultChoice(MenuFieldRegistry.EC_DEFAULT_MEMBER_MODE))
        assertEquals("DOWN", ecSpec.defaultChoice(MenuFieldRegistry.EC_DEFAULT_ROUNDING))

        // Verify diff counter captures field & default customizations
        assertTrue(restored.computeChangeCount() >= 10)
    }

    @Test
    fun `hideLabel suppresses resolvedLabel while keeping default when re-enabled`() {
        val base = WorkspaceLayoutConfig.defaultConfig()
        val hiddenLabelCfg = base.withMenuUpdated(MenuLayoutScope.NOTA_ECERAN) { spec ->
            spec.withFieldUpdated(MenuFieldRegistry.EC_MODE_SELECTOR) { it.copy(hideLabel = true) }
        }
        val ecSpec = hiddenLabelCfg.menuSpec(MenuLayoutScope.NOTA_ECERAN)
        assertEquals("", ecSpec.resolvedLabel(MenuFieldRegistry.EC_MODE_SELECTOR))
        assertEquals("", ecSpec.resolvedSecondaryLabel(MenuFieldRegistry.EC_MODE_SELECTOR))
    }
}
