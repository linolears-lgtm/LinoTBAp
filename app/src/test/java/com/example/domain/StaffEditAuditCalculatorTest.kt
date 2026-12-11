package com.example.domain

import com.example.data.model.DeductionType
import com.example.data.model.StaffDraftKind
import com.example.data.model.WeighingDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StaffEditAuditCalculatorTest {

    @Test
    fun uneditedDraft_reportsNoEditAndNoChanges() {
        val draft = WeighingDraft(
            id = "draft-1",
            draftKind = StaffDraftKind.NOTA_30.name,
            gridCapacity = 30L,
            partyName = "Pak Budi",
            commodityName = "Kopi Robusta",
            weights = listOf(50.0, 48.5),
            weightCellIndices = listOf(1L, 2L),
            grossWeightKg = 98.5,
            sackCount = 2L,
            autoSackDeductionKg = 1.0,
            netAfterSackKg = 97.5,
            staffEditCount = 0L,
            originalSnapshot = null
        )

        val report = StaffEditAuditCalculator.computeDiff(draft)

        assertFalse(report.wasEdited)
        assertFalse(report.hasAnyDifference)
        assertTrue(report.fieldChanges.isEmpty())
        assertTrue(report.cellChanges.isEmpty())
        assertTrue(draft.canBeEditedByStaff())
    }

    @Test
    fun editedNota300_detectsFieldAndBoxByBoxChanges() {
        val original = WeighingDraft(
            id = "draft-300",
            draftKind = StaffDraftKind.NOTA_300.name,
            gridCapacity = 300L,
            partyName = "Pak Slamet",
            commodityName = "Cengkeh Kering",
            note = "Gudang A",
            weights = listOf(60.0, 55.0, 50.0),
            weightCellIndices = listOf(1L, 2L, 3L),
            grossWeightKg = 165.0,
            sackCount = 3L,
            autoSackDeductionKg = 1.5,
            netAfterSackKg = 163.5
        )
        val snapshot = original.captureOriginalSnapshot()

        // Box #2 changed (55 -> 58), Box #3 removed, Box #4 added (62)
        val edited = original.copy(
            partyName = "Pak Slamet Jaya",
            note = "Gudang B",
            weights = listOf(60.0, 58.0, 62.0),
            weightCellIndices = listOf(1L, 2L, 4L),
            grossWeightKg = 180.0,
            sackCount = 3L,
            autoSackDeductionKg = 1.5,
            netAfterSackKg = 178.5,
            staffEditCount = 1L,
            editedAtMillis = 1_750_000_000_000L,
            editedByDeviceName = "HP Timbang 1",
            originalSnapshot = snapshot
        )

        val report = StaffEditAuditCalculator.computeDiff(edited)

        assertTrue(report.wasEdited)
        assertTrue(report.hasAnyDifference)
        assertFalse(edited.canBeEditedByStaff())
        assertEquals("HP Timbang 1", report.editedByDeviceName)

        val labels = report.fieldChanges.map { it.label }
        assertTrue(labels.contains("Nama Pihak"))
        assertTrue(labels.contains("Berat Bruto"))
        assertTrue(labels.contains("Pasca Karung"))
        assertTrue(labels.contains("Catatan"))
        assertFalse(labels.contains("Jumlah Karung"))

        // Expect 3 cell diffs: #2 modified, #3 deleted, #4 added
        assertEquals(3, report.cellChanges.size)

        val box2 = report.cellChanges.first { it.boxNumber == 2L }
        assertEquals(55.0, box2.beforeWeightKg!!, 0.001)
        assertEquals(58.0, box2.afterWeightKg!!, 0.001)

        val box3 = report.cellChanges.first { it.boxNumber == 3L }
        assertEquals(50.0, box3.beforeWeightKg!!, 0.001)
        assertNull(box3.afterWeightKg)

        val box4 = report.cellChanges.first { it.boxNumber == 4L }
        assertNull(box4.beforeWeightKg)
        assertEquals(62.0, box4.afterWeightKg!!, 0.001)
    }

    @Test
    fun editedNotaEceran_detectsWeightDeductionPriceAndPaymentChanges() {
        val original = WeighingDraft(
            id = "draft-eceran-1",
            draftKind = StaffDraftKind.ECERAN.name,
            gridCapacity = 1L,
            partyName = "Ibu Ani",
            commodityName = "Lada Hitam",
            weights = listOf(25.0),
            weightCellIndices = listOf(1L),
            grossWeightKg = 25.0,
            sackCount = 1L,
            autoSackDeductionKg = 0.5,
            netAfterSackKg = 24.5,
            deductionType = DeductionType.PERCENT.name,
            deductionValue = 2.0,
            deductionKg = 0.49,
            netWeightKg = 24.01,
            pricePerKg = 80_000.0,
            totalPrice = 1_920_800.0,
            cashPaid = 1_500_000.0,
            bankPaid = 0.0,
            unpaidAmount = 420_800.0,
            settledAmount = 0.0
        )
        val snapshot = original.captureOriginalSnapshot()

        val edited = original.copy(
            weights = listOf(24.0),
            grossWeightKg = 24.0,
            autoSackDeductionKg = 0.5,
            netAfterSackKg = 23.5,
            deductionType = DeductionType.KG.name,
            deductionValue = 1.0,
            deductionKg = 1.0,
            netWeightKg = 22.5,
            pricePerKg = 82_000.0,
            totalPrice = 1_845_000.0,
            cashPaid = 1_000_000.0,
            bankPaid = 845_000.0,
            unpaidAmount = 0.0,
            settledAmount = 0.0,
            staffEditCount = 1L,
            editedAtMillis = 1_750_000_500_000L,
            editedByDeviceName = "Tablet Kasir",
            originalSnapshot = snapshot
        )

        val report = StaffEditAuditCalculator.computeDiff(edited)

        assertTrue(report.wasEdited)
        assertTrue(report.hasAnyDifference)
        // Eceran skips box-by-box list because Bruto already shows the single weight change
        assertTrue(report.cellChanges.isEmpty())

        val labels = report.fieldChanges.map { it.label }
        assertTrue(labels.contains("Berat Bruto"))
        assertTrue(labels.contains("Pot. Tambahan"))
        assertTrue(labels.contains("Berat Netto"))
        assertTrue(labels.contains("Harga / Kg"))
        assertTrue(labels.contains("Total Harga"))
        assertTrue(labels.contains("Bayar Tunai"))
        assertTrue(labels.contains("Bayar Bank"))
        assertTrue(labels.contains("Belum Lunas"))
    }

    @Test
    fun toPreviewPurchaseTransaction_preservesEceranFinancialAndGridFields() {
        val draft = WeighingDraft(
            id = "eceran-preview",
            userId = "uid-1",
            draftKind = StaffDraftKind.ECERAN.name,
            gridCapacity = 1L,
            weighingDateMillis = 1_750_000_123_000L,
            partyName = "Pak Hasan",
            commodityName = "Kemiri",
            weights = listOf(12.5),
            weightCellIndices = listOf(1L),
            grossWeightKg = 12.5,
            sackCount = 1L,
            autoSackDeductionKg = 0.2,
            netAfterSackKg = 12.3,
            deductionType = DeductionType.KG.name,
            deductionValue = 0.3,
            deductionKg = 0.3,
            netWeightKg = 12.0,
            pricePerKg = 45_000.0,
            totalPrice = 540_000.0,
            cashPaid = 540_000.0,
            bankPaid = 0.0,
            unpaidAmount = 0.0,
            settledAmount = 0.0
        )

        val tx = draft.toPreviewPurchaseTransaction()

        assertEquals(1L, tx.gridCapacity)
        assertEquals("Pak Hasan", tx.sellerName)
        assertEquals("Kemiri", tx.commodityName)
        assertEquals(12.5, tx.grossWeightKg, 0.001)
        assertEquals(0.2, tx.autoSackDeductionKg, 0.001)
        assertEquals(0.3, tx.deductionKg, 0.001)
        assertEquals(12.0, tx.netWeightKg, 0.001)
        assertEquals(45_000.0, tx.pricePerKg, 0.001)
        assertEquals(540_000.0, tx.totalPrice, 0.001)
        assertEquals(540_000.0, tx.cashPaid, 0.001)
    }

    @Test
    fun canBeEditedByStaff_enforcesSingleEditLimit() {
        val fresh = WeighingDraft(id = "d1", staffEditCount = 0L)
        val editedOnce = WeighingDraft(id = "d1", staffEditCount = 1L)
        val editedMore = WeighingDraft(id = "d1", staffEditCount = 2L)

        assertTrue(fresh.canBeEditedByStaff())
        assertFalse(fresh.wasEditedByStaff())

        assertFalse(editedOnce.canBeEditedByStaff())
        assertTrue(editedOnce.wasEditedByStaff())

        assertFalse(editedMore.canBeEditedByStaff())
        assertTrue(editedMore.wasEditedByStaff())
    }
}
