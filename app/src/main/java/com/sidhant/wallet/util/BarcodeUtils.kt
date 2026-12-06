package com.sidhant.wallet.util

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import java.util.EnumMap

object BarcodeUtils {

    fun generateBarcodeBitmap(
        content: String,
        formatName: String?,
        width: Int = 800,
        height: Int = 300,
        foregroundColor: Int = Color.BLACK,
        backgroundColor: Int = Color.WHITE
    ): Bitmap? {
        if (content.isEmpty()) return null
        val format = parseFormat(formatName)
        return try {
            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
                put(EncodeHintType.MARGIN, 1)
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
            }
            val bitMatrix = MultiFormatWriter().encode(content, format, width, height, hints)
            val matrixWidth = bitMatrix.width
            val matrixHeight = bitMatrix.height
            val pixels = IntArray(matrixWidth * matrixHeight)
            for (y in 0 until matrixHeight) {
                val offset = y * matrixWidth
                for (x in 0 until matrixWidth) {
                    pixels[offset + x] = if (bitMatrix.get(x, y)) foregroundColor else backgroundColor
                }
            }
            val bitmap = Bitmap.createBitmap(matrixWidth, matrixHeight, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels, 0, matrixWidth, 0, 0, matrixWidth, matrixHeight)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    fun isSquareFormat(formatName: String?): Boolean {
        return when (parseFormat(formatName)) {
            BarcodeFormat.QR_CODE, BarcodeFormat.AZTEC, BarcodeFormat.DATA_MATRIX -> true
            else -> false
        }
    }

    private fun parseFormat(name: String?): BarcodeFormat {
        if (name == null) return BarcodeFormat.QR_CODE
        val normalized = name.uppercase().replace(" ", "_").replace("-", "_")
        return when {
            normalized.contains("QR") -> BarcodeFormat.QR_CODE
            normalized.contains("128") -> BarcodeFormat.CODE_128
            normalized.contains("39") -> BarcodeFormat.CODE_39
            normalized.contains("EAN_13") || normalized.contains("EAN13") -> BarcodeFormat.EAN_13
            normalized.contains("EAN_8") || normalized.contains("EAN8") -> BarcodeFormat.EAN_8
            normalized.contains("UPC_A") || normalized.contains("UPCA") -> BarcodeFormat.UPC_A
            normalized.contains("UPC_E") || normalized.contains("UPCE") -> BarcodeFormat.UPC_E
            normalized.contains("AZTEC") -> BarcodeFormat.AZTEC
            normalized.contains("DATA_MATRIX") || normalized.contains("DATAMATRIX") -> BarcodeFormat.DATA_MATRIX
            normalized.contains("PDF_417") || normalized.contains("PDF417") -> BarcodeFormat.PDF_417
            normalized.contains("ITF") -> BarcodeFormat.ITF
            normalized.contains("CODABAR") -> BarcodeFormat.CODABAR
            else -> BarcodeFormat.QR_CODE
        }
    }
}
