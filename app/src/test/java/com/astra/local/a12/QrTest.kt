package com.astra.local.a12

import com.google.zxing.BarcodeFormat
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Test

class QrTest {
    @Test fun webAndUpiImages() {
        for(text in listOf("https://example.org/?x=1","upi://pay?pa=demo@example&am=100&cu=INR")) {
            val matrix=QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,256,256)
            for(invert in listOf(true,false)) {
                val colors=IntArray(256*256) { if(matrix[it%256,it/256]==invert) -1 else -16777216 }
                assertEquals(text,LocalInspector.decodeQr(RGBLuminanceSource(256,256,colors)))
            }
        }
    }
}
