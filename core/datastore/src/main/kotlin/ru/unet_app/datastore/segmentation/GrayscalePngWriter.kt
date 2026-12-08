@file:Suppress("MagicNumber") // Numeric values in this writer are PNG format and zlib constants.

package ru.unet_app.datastore.segmentation

import java.io.DataOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

/** PNG: 8-bit grayscale, non-interlaced, filter None, bounded IDAT chunks. */
internal class GrayscalePngWriter(
    output: OutputStream,
    private val width: Int,
    private val height: Int
) : AutoCloseable {
    private val data = DataOutputStream(output)

    private val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)

    private var rows = 0

    private val chunks = object : OutputStream() {
        private val buffer = ByteArray(32 * 1024)

        private var count = 0

        override fun write(value: Int) {
            buffer[count++] = value.toByte()
            if (count == buffer.size) flush()
        }

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            var position = offset
            var remaining = length
            while (remaining > 0) {
                val n = minOf(remaining, buffer.size - count)
                bytes.copyInto(
                    buffer,
                    count,
                    position,
                    position + n
                )
                position += n; count += n; remaining -= n
                if (count == buffer.size) flush()
            }
        }

        override fun flush() {
            if (count > 0) { chunk("IDAT", buffer, count); count = 0 }
        }
    }

    private val compressed: DeflaterOutputStream

    init {
        require(width > 0 && height > 0)
        data.write(byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10))
        val header = java.io.ByteArrayOutputStream(13)
        DataOutputStream(header).use {
            it.writeInt(width); it.writeInt(height)
            it.write(byteArrayOf(8, 0, 0, 0, 0))
        }
        chunk("IHDR", header.toByteArray())
        compressed = DeflaterOutputStream(chunks, deflater, 8192)
    }

    fun row(values: ByteArray) {
        require(values.size == width && rows < height)
        compressed.write(0)
        compressed.write(values)
        rows++
    }

    private fun chunk(type: String, bytes: ByteArray, count: Int = bytes.size) {
        val name = type.toByteArray(Charsets.US_ASCII)
        val crc = CRC32().apply {
            update(name)
            update(bytes, 0, count)
        }

        data.writeInt(count)
        data.write(name)
        data.write(bytes, 0, count)
        data.writeInt(crc.value.toInt())
    }

    override fun close() {
        try {
            check(rows == height) {
                "Incomplete PNG: $rows/$height rows"
            }
            compressed.finish()
            chunks.flush()
            chunk("IEND", byteArrayOf())
            data.flush()
        } finally {
            deflater.end()
            data.close()
        }
    }
}
