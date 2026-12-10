package com.duneglass.tv
import android.graphics.Bitmap

object BlurHelper {
    fun blur(src: Bitmap, r: Int): Bitmap {
        val w = src.width; val h = src.height
        val bmp = src.copy(Bitmap.Config.ARGB_8888, true)
        val pix = IntArray(w * h); bmp.getPixels(pix, 0, w, 0, 0, w, h)
        val div = r * 2 + 1
        for (p in 0..1) {
            val tmp = IntArray(w * h)
            for (y in 0 until h) {
                var rs = 0; var gs = 0; var bs = 0
                for (i in -r..r) { val c = pix[y * w + i.coerceIn(0, w - 1)]; rs += (c shr 16) and 0xff; gs += (c shr 8) and 0xff; bs += c and 0xff }
                for (x in 0 until w) {
                    tmp[y * w + x] = (0xff shl 24) or ((rs / div) shl 16) or ((gs / div) shl 8) or (bs / div)
                    val o = pix[y * w + (x - r).coerceIn(0, w - 1)]; val n = pix[y * w + (x + r + 1).coerceIn(0, w - 1)]
                    rs += ((n shr 16) and 0xff) - ((o shr 16) and 0xff); gs += ((n shr 8) and 0xff) - ((o shr 8) and 0xff); bs += (n and 0xff) - (o and 0xff)
                }
            }
            for (x in 0 until w) {
                var rs = 0; var gs = 0; var bs = 0
                for (i in -r..r) { val c = tmp[i.coerceIn(0, h - 1) * w + x]; rs += (c shr 16) and 0xff; gs += (c shr 8) and 0xff; bs += c and 0xff }
                for (y in 0 until h) {
                    pix[y * w + x] = (0xff shl 24) or ((rs / div) shl 16) or ((gs / div) shl 8) or (bs / div)
                    val o = tmp[(y - r).coerceIn(0, h - 1) * w + x]; val n = tmp[(y + r + 1).coerceIn(0, h - 1) * w + x]
                    rs += ((n shr 16) and 0xff) - ((o shr 16) and 0xff); gs += ((n shr 8) and 0xff) - ((o shr 8) and 0xff); bs += (n and 0xff) - (o and 0xff)
                }
            }
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h); return bmp
    }
}
