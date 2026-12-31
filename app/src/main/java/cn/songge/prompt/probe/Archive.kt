package cn.songge.prompt.probe

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32

internal data class Copy(val name: String, val body: String, val pin: Boolean, val offset: Int)

/** Local backup only. Read and validate the entire archive before changing any draft. */
internal object Archive {
    private const val MAGIC = "SONGGE-PROMPT-1"
    private const val LIMIT = 32 * 1024 * 1024

    fun write(output: OutputStream, copies: List<Copy>) {
        require(copies.size in 1..10000)
        var total = 0
        DataOutputStream(output.buffered()).use { out ->
            out.writeUTF(MAGIC)
            out.writeInt(copies.size)
            for (item in copies) {
                out.writeUTF(item.name)
                out.writeBoolean(item.pin)
                out.writeInt(item.offset)
                val data = item.body.toByteArray()
                total += data.size
                require(total <= LIMIT)
                out.writeInt(data.size)
                out.write(data)
                out.writeLong(CRC32().apply { update(data) }.value)
            }
        }
    }

    fun read(input: InputStream): List<Copy> = DataInputStream(input.buffered()).use { src ->
        require(src.readUTF() == MAGIC)
        val count = src.readInt()
        require(count in 1..10000)
        var remaining = LIMIT
        val copies = List(count) {
            val name = src.readUTF()
            require(name.length <= 50)
            val pin = src.readBoolean()
            val offset = src.readInt()
            val size = src.readInt()
            require(size in 0..remaining)
            remaining -= size
            val data = ByteArray(size)
            src.readFully(data)
            require(src.readLong() == CRC32().apply { update(data) }.value)
            val body = data.decodeToString(throwOnInvalidSequence = true)
            require(offset in 0..body.length)
            Copy(name,body,pin,offset)
        }
        require(src.read() == -1)
        copies
    }
}
