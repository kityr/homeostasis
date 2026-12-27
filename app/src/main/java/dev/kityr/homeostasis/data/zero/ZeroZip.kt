@file:OptIn(ExperimentalUnsignedTypes::class)

package dev.kityr.homeostasis.data.zero

import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.Inflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private data class ZipEntryData(
    val name: String,
    val flags: Int,
    val method: Int,
    val crc32: Long,
    val compSize: Long,
    val uncompSize: Long,
    val localOffset: Long,
)

private fun rdLe16(bytes: ByteArray, pos: Int): Int =
    (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8)

private fun rdLe32(bytes: ByteArray, pos: Int): Long =
    (bytes[pos].toLong() and 0xFF) or
        ((bytes[pos + 1].toLong() and 0xFF) shl 8) or
        ((bytes[pos + 2].toLong() and 0xFF) shl 16) or
        ((bytes[pos + 3].toLong() and 0xFF) shl 24)

private fun findZipEntry(bytes: ByteArray, suffix: String): ZipEntryData? {
    val len = bytes.size
    if (len < 22) return null
    val scanMin = if (len > 65557) len - 65557 else 0
    var eocd = -1
    var pos = len - 22
    while (pos >= scanMin) {
        if (rdLe32(bytes, pos) == 0x06054b50L) {
            eocd = pos
            break
        }
        if (pos == scanMin) break
        pos--
    }
    if (eocd < 0) return null
    val total = rdLe16(bytes, eocd + 10)
    val cdSize = rdLe32(bytes, eocd + 12)
    val cdOffset = rdLe32(bytes, eocd + 16)
    if (cdOffset + cdSize > len.toLong()) return null

    val suffixBytes = suffix.toByteArray(Charsets.UTF_8)
    var cdPos = cdOffset.toInt()
    var found: ZipEntryData? = null
    for (i in 0 until total) {
        if (cdPos + 46 > len || rdLe32(bytes, cdPos) != 0x02014b50L) break
        val flags = rdLe16(bytes, cdPos + 8)
        val method = rdLe16(bytes, cdPos + 10)
        val crc = rdLe32(bytes, cdPos + 16)
        val comp = rdLe32(bytes, cdPos + 20)
        val uncomp = rdLe32(bytes, cdPos + 24)
        val nameLen = rdLe16(bytes, cdPos + 28)
        val extraLen = rdLe16(bytes, cdPos + 30)
        val commentLen = rdLe16(bytes, cdPos + 32)
        val localOff = rdLe32(bytes, cdPos + 42)
        if (cdPos + 46 + nameLen > len) break
        var matches = nameLen >= suffixBytes.size
        if (matches) {
            val nameStart = cdPos + 46 + nameLen - suffixBytes.size
            for (j in suffixBytes.indices) {
                if (bytes[nameStart + j] != suffixBytes[j]) {
                    matches = false
                    break
                }
            }
        }
        if (matches) {
            val name = String(bytes, cdPos + 46, nameLen, Charsets.UTF_8)
            found = ZipEntryData(
                name = name,
                flags = flags,
                method = method,
                crc32 = crc,
                compSize = comp,
                uncompSize = uncomp,
                localOffset = localOff,
            )
        }
        cdPos += 46 + nameLen + extraLen + commentLen
    }
    return found
}

private val crcTable: UIntArray by lazy {
    UIntArray(256) { index ->
        var c = index.toUInt()
        repeat(8) {
            c = if ((c and 1u) != 0u) 0xEDB88320u xor (c shr 1) else c shr 1
        }
        c
    }
}

private class ZipCrypto(password: String) {
    private var key0: UInt = 0x12345678u
    private var key1: UInt = 0x23456789u
    private var key2: UInt = 0x34567890u

    init {
        for (byte in password.toByteArray(Charsets.UTF_8)) {
            update(byte.toInt() and 0xFF)
        }
    }

    fun update(byte: Int) {
        key0 = (key0 shr 8) xor crcTable[((key0 xor byte.toUInt()) and 0xffu).toInt()]
        key1 = (key1 + (key0 and 0xffu)) * 134775813u + 1u
        key2 = (key2 shr 8) xor crcTable[((key2 xor (key1 shr 24)) and 0xffu).toInt()]
    }

    fun streamByte(): Int {
        val temp = (key2 or 2u) and 0xffffu
        return ((temp * (temp xor 1u)) shr 8).toInt() and 0xFF
    }
}

private fun rawInflate(payload: ByteArray): Pair<ByteArray?, String?> {
    val inflater = Inflater(true)
    try {
        inflater.setInput(payload)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (!inflater.finished()) {
            val count = try {
                inflater.inflate(buffer)
            } catch (_: Exception) {
                return null to "inflate failed"
            }
            if (count > 0) {
                out.write(buffer, 0, count)
            } else if (inflater.needsInput() || inflater.needsDictionary()) {
                return null to "inflate failed"
            }
        }
        return out.toByteArray() to null
    } finally {
        inflater.end()
    }
}

private data class ExtractResult(
    val status: ZeroStatus,
    val text: String? = null,
    val error: String = "",
)

private fun extractEntry(
    bytes: ByteArray,
    entry: ZipEntryData,
    password: String?,
): ExtractResult {
    val len = bytes.size.toLong()
    if (entry.localOffset + 30 > len ||
        rdLe32(bytes, entry.localOffset.toInt()) != 0x04034b50L
    ) {
        return ExtractResult(ZeroStatus.ERR_ZIP, error = "bad local header")
    }
    val local = entry.localOffset.toInt()
    val flags = rdLe16(bytes, local + 6)
    val modtime = rdLe16(bytes, local + 10)
    val nameLen = rdLe16(bytes, local + 26)
    val extraLen = rdLe16(bytes, local + 28)
    val dataStart = local.toLong() + 30 + nameLen + extraLen
    if (dataStart + entry.compSize > len) {
        return ExtractResult(ZeroStatus.ERR_ZIP, error = "entry data out of range")
    }
    val raw = bytes.copyOfRange(dataStart.toInt(), (dataStart + entry.compSize).toInt())
    val encrypted = (flags and 1) != 0

    val payload: ByteArray
    if (encrypted) {
        if (password == null) {
            return ExtractResult(ZeroStatus.ERR_PASSWORD_REQUIRED, error = "archive entry is encrypted")
        }
        if (raw.size < 12) {
            return ExtractResult(ZeroStatus.ERR_ZIP, error = "encrypted entry too short")
        }
        val decrypted = ByteArray(raw.size)
        val zipCrypto = ZipCrypto(password)
        for (i in raw.indices) {
            val c = (raw[i].toInt() and 0xFF) xor zipCrypto.streamByte()
            zipCrypto.update(c)
            decrypted[i] = c.toByte()
        }
        val expected = if ((flags and 8) != 0) {
            (modtime shr 8) and 0xFF
        } else {
            ((entry.crc32 ushr 24) and 0xFF).toInt()
        }
        if ((decrypted[11].toInt() and 0xFF) != expected) {
            return ExtractResult(ZeroStatus.ERR_BAD_PASSWORD, error = "wrong password")
        }
        payload = decrypted.copyOfRange(12, decrypted.size)
    } else {
        payload = raw
    }

    return when (entry.method) {
        0 -> ExtractResult(ZeroStatus.OK, String(payload, Charsets.UTF_8))
        8 -> {
            val (inflated, error) = rawInflate(payload)
            if (inflated == null) {
                ExtractResult(ZeroStatus.ERR_ZIP, error = error ?: "inflate failed")
            } else {
                ExtractResult(ZeroStatus.OK, String(inflated, Charsets.UTF_8))
            }
        }
        else -> ExtractResult(ZeroStatus.ERR_ZIP, error = "unsupported compression method")
    }
}

fun zeroImportZip(bytes: ByteArray, password: String?): ZeroImportResult {
    if (bytes.size < 22) {
        return ZeroImportResult(ZeroStatus.ERR_ZIP, error = "archive has no biodata.json")
    }
    val biodata = findZipEntry(bytes, "biodata.json")
        ?: return ZeroImportResult(ZeroStatus.ERR_ZIP, error = "archive has no biodata.json")
    val firestore = findZipEntry(bytes, "firestore.json")

    val biodataExtract = extractEntry(bytes, biodata, password)
    if (biodataExtract.status != ZeroStatus.OK) {
        return ZeroImportResult(biodataExtract.status, error = biodataExtract.error)
    }
    var firestoreText: String? = null
    if (firestore != null) {
        val firestoreExtract = extractEntry(bytes, firestore, password)
        if (firestoreExtract.status != ZeroStatus.OK) {
            return ZeroImportResult(firestoreExtract.status, error = firestoreExtract.error)
        }
        firestoreText = firestoreExtract.text
    }
    return zeroImportJson(biodataExtract.text, firestoreText)
}

internal fun writeZeroZip(
    biodataName: String,
    biodataText: String,
    firestoreName: String,
    firestoreText: String,
): ZeroExportResult {
    return try {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.setLevel(Deflater.DEFAULT_COMPRESSION)
            zip.putNextEntry(ZipEntry(biodataName))
            zip.write(biodataText.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(firestoreName))
            zip.write(firestoreText.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        ZeroExportResult(ZeroStatus.OK, bytes = out.toByteArray())
    } catch (e: Exception) {
        ZeroExportResult(ZeroStatus.ERR_ZIP, error = e.message ?: "could not write zip")
    }
}

@Suppress("unused")
private fun unusedLocale(): Locale = Locale.ROOT
