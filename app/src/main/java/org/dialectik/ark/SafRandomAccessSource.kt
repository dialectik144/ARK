package org.dialectik.ark

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Reads a user-selected document by position through Android's Storage Access
 * Framework. It deliberately does not copy the archive into app storage.
 */
class SafRandomAccessSource(
    resolver: ContentResolver,
    uri: Uri
) : RandomAccessSource, Closeable {
    private val descriptor: ParcelFileDescriptor =
        resolver.openFileDescriptor(uri, "r") ?: error("Cannot open file descriptor")
    private val stream = FileInputStream(descriptor.fileDescriptor)
    private val channel: FileChannel = stream.channel

    val reportedLength: Long? = descriptor.statSize.takeIf { it >= 0 }

    override fun read(position: Long, destination: ByteArray): Int {
        require(position >= 0) { "Negative read position" }
        return channel.read(ByteBuffer.wrap(destination), position)
    }

    override fun close() {
        stream.close()
        descriptor.close()
    }
}
