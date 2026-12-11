package com.example.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Formats raw numeric currency strings (e.g. "1000000" or "129210.50") with comma
 * thousand separators ("1,000,000" / "129,210.50") in real time while preserving
 * exact cursor position across edits.
 */
object CurrencyVisualTransformation : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val dotIdx = raw.indexOf('.')
        val intPart = if (dotIdx >= 0) raw.substring(0, dotIdx) else raw
        val decPart = if (dotIdx >= 0) raw.substring(dotIdx) else ""

        if (intPart.length <= 3 || !intPart.all { it.isDigit() }) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val formattedInt = buildString(intPart.length + intPart.length / 3) {
            val len = intPart.length
            for (i in 0 until len) {
                if (i > 0 && (len - i) % 3 == 0) {
                    append(',')
                }
                append(intPart[i])
            }
        }
        val transformed = formattedInt + decPart

        // Precompute exact mapping tables for O(1) bounds-safe cursor translation
        val origToTrans = IntArray(raw.length + 1)
        val transToOrig = IntArray(transformed.length + 1)

        var tIdx = 0
        for (oIdx in 0 until intPart.length) {
            if (oIdx > 0 && (intPart.length - oIdx) % 3 == 0) {
                transToOrig[tIdx] = oIdx
                tIdx++
            }
            origToTrans[oIdx] = tIdx
            transToOrig[tIdx] = oIdx
            tIdx++
        }
        origToTrans[intPart.length] = tIdx
        transToOrig[tIdx] = intPart.length

        for (i in 0 until decPart.length) {
            val oIdx = intPart.length + i
            origToTrans[oIdx] = tIdx
            transToOrig[tIdx] = oIdx
            tIdx++
        }
        origToTrans[raw.length] = transformed.length
        transToOrig[transformed.length] = raw.length

        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                origToTrans[offset.coerceIn(0, raw.length)]

            override fun transformedToOriginal(offset: Int): Int =
                transToOrig[offset.coerceIn(0, transformed.length)]
        }

        return TransformedText(AnnotatedString(transformed), mapping)
    }
}
