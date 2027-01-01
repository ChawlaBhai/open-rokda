package dev.openrokda.data

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import java.util.Calendar
import kotlin.random.Random

/**
 * Reads the number and expiry of YOUR OWN contactless card by tapping it on the back of the phone (the same read a
 * card-reader app does). Some banks don't expose the number over NFC, so this can fail; manual entry always works.
 * Nothing is sent anywhere; the result only fills the form on screen.
 */
object NfcCard {
    data class Result(val pan: String? = null, val expiry: String? = null, val holder: String? = null, val error: String? = null)

    fun available(a: Activity) = NfcAdapter.getDefaultAdapter(a) != null
    fun enabled(a: Activity) = NfcAdapter.getDefaultAdapter(a)?.isEnabled == true

    fun start(a: Activity, onResult: (Result) -> Unit): Boolean {
        val ad = NfcAdapter.getDefaultAdapter(a) ?: return false
        ad.enableReaderMode(a, { tag -> val r = try { read(tag) } catch (e: Exception) { Result(error = "Lost the card. Hold it still against the back of the phone and try again.") }; a.runOnUiThread { onResult(r) } },
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, null)
        return true
    }

    fun stop(a: Activity) { try { NfcAdapter.getDefaultAdapter(a)?.disableReaderMode(a) } catch (_: Exception) {} }

    // ---------- EMV read ----------
    private class Tlv(val tag: Int, val value: ByteArray, val kids: List<Tlv>)

    private fun parse(d: ByteArray): List<Tlv> {
        val out = ArrayList<Tlv>(); var i = 0
        while (i < d.size) {
            var t = d[i].toInt() and 0xFF; val constructed = (t and 0x20) != 0; i++
            if (t == 0x00 || t == 0xFF) continue
            if ((t and 0x1F) == 0x1F) { while (i < d.size) { val b = d[i].toInt() and 0xFF; t = (t shl 8) or b; i++; if ((b and 0x80) == 0) break } }
            if (i >= d.size) break
            var len = d[i].toInt() and 0xFF; i++
            if (len and 0x80 != 0) { val n = len and 0x7F; len = 0; repeat(n) { if (i < d.size) { len = (len shl 8) or (d[i].toInt() and 0xFF); i++ } } }
            if (len < 0 || i + len > d.size) break
            val v = d.copyOfRange(i, i + len); i += len
            out += Tlv(t, v, if (constructed) parse(v) else emptyList())
        }
        return out
    }

    private fun find(l: List<Tlv>, tag: Int): Tlv? { for (x in l) { if (x.tag == tag) return x; find(x.kids, tag)?.let { return it } }; return null }
    private fun findAll(l: List<Tlv>, tag: Int, acc: MutableList<Tlv> = ArrayList()): MutableList<Tlv> { for (x in l) { if (x.tag == tag) acc += x; findAll(x.kids, tag, acc) }; return acc }
    private fun ByteArray.hex() = joinToString("") { "%02X".format(it) }

    private fun IsoDep.send(apdu: ByteArray): ByteArray {
        var r = transceive(apdu)
        if (r.size >= 2 && r[r.size - 2] == 0x61.toByte()) r = transceive(byteArrayOf(0x00, 0xC0.toByte(), 0x00, 0x00, r[r.size - 1]))
        else if (r.size >= 2 && r[r.size - 2] == 0x6C.toByte()) { val a = apdu.copyOf(); a[a.size - 1] = r[r.size - 1]; r = transceive(a) }
        return r
    }
    private fun ByteArray.ok() = size >= 2 && this[size - 2] == 0x90.toByte() && this[size - 1] == 0x00.toByte()
    private fun ByteArray.body() = copyOf(size - 2)

    private fun pdolData(pdol: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(); var i = 0
        val cal = Calendar.getInstance()
        val date = "%02d%02d%02d".format(cal.get(Calendar.YEAR) % 100, cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        while (i < pdol.size) {
            var t = pdol[i].toInt() and 0xFF; i++
            if ((t and 0x1F) == 0x1F) { while (i < pdol.size) { val b = pdol[i].toInt() and 0xFF; t = (t shl 8) or b; i++; if ((b and 0x80) == 0) break } }
            if (i >= pdol.size) break
            val len = pdol[i].toInt() and 0xFF; i++
            val v = ByteArray(len)
            fun put(h: String) { val b = h.chunked(2).map { it.toInt(16).toByte() }; for (k in 0 until minOf(len, b.size)) v[k] = b[k] }
            when (t) {
                0x9F66 -> put("F620C000"); 0x9F1A, 0x5F2A -> put("0356"); 0x9A -> put(date); 0x9F35 -> put("22"); 0x9F37 -> Random.nextBytes(v)
                0x9F02 -> put("000000000001"); 0x9C -> put("00"); 0x9F40 -> put("6000F0A001"); 0x9F4E -> {}
                else -> {}
            }
            out.write(v)
        }
        return out.toByteArray()
    }

    private fun read(tag: Tag): Result {
        val iso = IsoDep.get(tag) ?: return Result(error = "That isn't a contactless bank card.")
        iso.connect(); iso.timeout = 5000
        try {
            val ppse = "2PAY.SYS.DDF01".toByteArray()
            val r1 = iso.send(byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, ppse.size.toByte()) + ppse + byteArrayOf(0x00))
            if (!r1.ok()) return Result(error = "This card didn't answer. Hold it flat on the back of the phone near the camera.")
            val aid = find(parse(r1.body()), 0x4F)?.value ?: return Result(error = "No payment application found on the card.")
            val r2 = iso.send(byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, aid.size.toByte()) + aid + byteArrayOf(0x00))
            if (!r2.ok()) return Result(error = "The card refused to open its payment app.")
            val fci = parse(r2.body())
            val pdol = find(fci, 0x9F38)?.value
            val data = if (pdol != null) pdolData(pdol) else ByteArray(0)
            val gpoData = byteArrayOf(0x83.toByte(), data.size.toByte()) + data
            val r3 = iso.send(byteArrayOf(0x80.toByte(), 0xA8.toByte(), 0x00, 0x00, gpoData.size.toByte()) + gpoData + byteArrayOf(0x00))
            if (!r3.ok()) return Result(error = "The bank doesn't share the card number over NFC. Please type it in.")
            val g = r3.body(); val gt = parse(g)
            val records = ArrayList<Tlv>(); records += gt
            val afl: ByteArray? = if (g.isNotEmpty() && (g[0].toInt() and 0xFF) == 0x80) { val l = g[1].toInt() and 0xFF; g.copyOfRange(2 + 2, 2 + l) } else find(gt, 0x94)?.value
            if (afl != null) for (k in 0 until afl.size / 4) {
                val sfi = (afl[k * 4].toInt() and 0xFF) shr 3; val first = afl[k * 4 + 1].toInt() and 0xFF; val last = afl[k * 4 + 2].toInt() and 0xFF
                for (rec in first..last) {
                    val rr = iso.send(byteArrayOf(0x00, 0xB2.toByte(), rec.toByte(), ((sfi shl 3) or 4).toByte(), 0x00))
                    if (rr.ok()) records += parse(rr.body())
                }
            }
            var pan = find(records, 0x5A)?.value?.hex()?.trimEnd('F')
            var exp = find(records, 0x5F24)?.value?.hex()?.let { if (it.length >= 4) it.substring(2, 4) + "/" + it.substring(0, 2) else null }
            find(records, 0x57)?.value?.hex()?.let { t2 ->
                val sep = t2.indexOf('D')
                if (sep > 0) { if (pan == null) pan = t2.substring(0, sep).trimEnd('F'); if (exp == null && t2.length >= sep + 5) exp = t2.substring(sep + 3, sep + 5) + "/" + t2.substring(sep + 1, sep + 3) }
            }
            val name = find(records, 0x5F20)?.value?.let { String(it, Charsets.ISO_8859_1).trim().replace("/", " ").trim() }?.takeIf { it.isNotBlank() && !it.contains("CARDHOLDER", true) }
            return if (pan.isNullOrBlank()) Result(error = "This card only gave a tokenised number. Please type the number in.") else Result(pan, exp, name)
        } finally { try { iso.close() } catch (_: Exception) {} }
    }
}
