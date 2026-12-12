package com.example.domain

import com.example.data.model.SalesTransaction
import com.example.data.model.TeamOrderItem
import com.example.data.model.WeighingRecord
import com.example.data.model.WeighingTransaction
import com.example.util.ImaAdpcmCodec
import com.example.util.IndonesianVoiceParser
import com.example.util.VoiceAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class NewModulesUnitTest {

    @Test
    fun indonesianVoiceParser_parsesMultiNumberBurstsAndCompounds() {
        val burst = IndonesianVoiceParser.parse("52 koma 5 60 48 setengah")
        assertTrue(burst is VoiceAction.Numbers)
        val nums = (burst as VoiceAction.Numbers).values
        assertEquals(listOf("52.5", "60", "48.5"), nums)

        val words = IndonesianVoiceParser.parse("lima puluh dua koma lima")
        val extracted = when (words) {
            is VoiceAction.Number -> listOf(words.value)
            is VoiceAction.Numbers -> words.values
            else -> emptyList()
        }
        assertEquals(listOf("52.5"), extracted)
    }

    @Test
    fun indonesianVoiceParser_recognizesVoiceCommands() {
        assertEquals(VoiceAction.Undo, IndonesianVoiceParser.parse("hapus"))
        assertEquals(VoiceAction.Undo, IndonesianVoiceParser.parse("ulang"))
        assertEquals(VoiceAction.ClearAll, IndonesianVoiceParser.parse("kosongkan semua"))
        assertEquals(VoiceAction.Stop, IndonesianVoiceParser.parse("selesai"))
        assertEquals(VoiceAction.Stop, IndonesianVoiceParser.parse("berhenti"))
    }

    @Test
    fun orderPriceSanitizer_stripsPricesTotalsAndBankDetails() {
        val raw = listOf(
            TeamOrderItem(id = "1", name = "Kopi Arabika @ Rp 85.000", qtyText = "10 karung"),
            TeamOrderItem(id = "2", name = "Cengkeh Kering Rp 120.000/kg", qtyText = "50 kg"),
            TeamOrderItem(id = "3", name = "TOTAL BAYAR Rp 6.850.000", qtyText = ""),
            TeamOrderItem(id = "4", name = "Transfer BCA 1234567890", qtyText = ""),
            TeamOrderItem(id = "5", name = "Sisa Saldo Hutang", qtyText = "Rp 500.000")
        )
        val sanitized = OrderPriceSanitizer.sanitizeItems(raw)
        assertEquals(2, sanitized.size)
        assertFalse(sanitized.any { it.name.contains("Rp", ignoreCase = true) || it.name.contains("85.000") || it.name.contains("120.000") })
        assertTrue(sanitized[0].name.contains("Kopi Arabika"))
        assertEquals("10 karung", sanitized[0].qtyText)
        assertTrue(sanitized[1].name.contains("Cengkeh Kering"))
        assertEquals("50 kg", sanitized[1].qtyText)
    }

    @Test
    fun orderPriceSanitizer_parsesOfflineOcrTextWithoutPrices() {
        val sampleOcr = """
            Nota #ORD-102
            Kepada: Pak Ahmad
            1. Kakao Kering 12 krg @ 45.000 = 540.000
            2. Kemiri Kupas 5 karung Rp 32.000
            Subtotal Rp 700.000
            Transfer BRI 0091238812
        """.trimIndent()

        val draft = OrderPriceSanitizer.parseOfflineOcrText(sampleOcr)
        assertTrue(draft.items.isNotEmpty())
        assertTrue(draft.items.none { OrderPriceSanitizer.containsForbiddenFinancialKeyword(it.name) })
        assertTrue(draft.items.none { it.name.contains("540.000") || it.name.contains("45.000") || it.name.contains("32.000") })
    }

    @Test
    fun imaAdpcmCodec_roundTripAndRmsVadWorkAccurately() {
        val sampleCount = 1600
        val sineWave = ShortArray(sampleCount) { i ->
            (sin(2.0 * PI * 440.0 * i / 8000.0) * 14000.0).toInt().toShort()
        }
        val silence = ShortArray(sampleCount) { 0 }

        assertTrue(ImaAdpcmCodec.isVoiceActive(sineWave))
        assertFalse(ImaAdpcmCodec.isVoiceActive(silence))
        assertTrue(ImaAdpcmCodec.computeNormalizedRms(sineWave) > 0.2f)
        assertEquals(0f, ImaAdpcmCodec.computeNormalizedRms(silence), 0.001f)

        val encoded = ImaAdpcmCodec.encode(sineWave)
        assertTrue("ADPCM must compress 16-bit PCM ~4x", encoded.size < sampleCount)
        val decoded = ImaAdpcmCodec.decode(encoded)
        assertTrue("Decoded PCM length matches input (within 1 nibble pad)", decoded.size in sampleCount..(sampleCount + 1))
        val decodedRms = ImaAdpcmCodec.computeNormalizedRms(decoded)
        assertTrue("Decoded audio preserves signal energy", decodedRms > 0.15f)
    }

    @Test
    fun uplineSummaryCalculator_aggregatesPriceFreeStockAndDailyWeighings() {
        val now = System.currentTimeMillis()
        val purchases = listOf(
            WeighingTransaction(
                id = "p1",
                commodityName = "Kopi",
                grossWeightKg = 102.0,
                netWeightKg = 100.0,
                sackCount = 2,
                pricePerKg = 55000.0,
                totalPrice = 5500000.0,
                transactionDateMillis = now
            )
        )
        val sales = listOf(
            SalesTransaction(
                id = "s1",
                commodityName = "Kopi",
                stockSoldKg = 40.0,
                actualSoldKg = 40.0,
                sackCount = 1,
                sellPricePerKg = 62000.0,
                totalRevenue = 2480000.0,
                saleDateMillis = now
            )
        )
        val records = listOf(
            WeighingRecord(
                id = "r1",
                commodityName = "Kopi",
                grossWeightKg = 51.0,
                netWeightKg = 50.0,
                sackCount = 1,
                recordDateMillis = now
            )
        )

        val summary = UplineSummaryCalculator.buildSummary(
            userId = "downline1",
            businessName = "UD. Cabang Selatan",
            purchases = purchases,
            sales = sales,
            weighingRecords = records
        )

        assertEquals("UD. Cabang Selatan", summary.businessName)
        val kopiStock = summary.commoditiesStock.firstOrNull { it.commodityName == "Kopi" }
        assertTrue(kopiStock != null)
        // Ledger FIFO stock = 100 purchased - 40 sold = 60 kg (non-ledger WeighingRecords go to dailyWeighings only)
        assertEquals(60.0, kopiStock!!.availableKg, 0.2)
        assertTrue(summary.dailyWeighings.isNotEmpty())
        val todayRow = summary.dailyWeighings.first { it.commodityName == "Kopi" }
        assertEquals(150.0, todayRow.totalNetKg, 0.2)
        assertEquals(2L, todayRow.slipCount)
    }
}
