package com.erenkang.gametable.net

import com.erenkang.gametable.core.net.NetLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A [NetLink] over any byte streams: reads newline-delimited UTF-8 on an IO
 * coroutine and serialises writes through a single-consumer channel so message
 * order is preserved. Callbacks fire on the main thread, where the game
 * sessions run.
 */
class SocketLink(
    override val id: String,
    private val closeable: Closeable,
    input: InputStream,
    output: OutputStream,
    private val scope: CoroutineScope,
    private val onLine: (linkId: String, line: String) -> Unit,
    private val onClosed: (linkId: String) -> Unit,
) : NetLink {

    private val reader = input.bufferedReader(Charsets.UTF_8)
    private val writer = output.bufferedWriter(Charsets.UTF_8)
    private val outbox = Channel<String>(Channel.UNLIMITED)
    private val closed = AtomicBoolean(false)
    private var readJob: Job? = null
    private var writeJob: Job? = null

    fun start() {
        readJob = scope.launch(Dispatchers.IO) {
            try {
                while (isActive) {
                    val line = reader.readLine() ?: break
                    if (line.isNotBlank()) {
                        withContext(Dispatchers.Main.immediate) { onLine(id, line) }
                    }
                }
            } catch (_: IOException) {
                // Peer went away; fall through to shutdown.
            } finally {
                shutdown()
            }
        }
        writeJob = scope.launch(Dispatchers.IO) {
            try {
                for (line in outbox) {
                    writer.write(line)
                    writer.write("\n")
                    writer.flush()
                }
            } catch (_: IOException) {
                shutdown()
            }
        }
    }

    override fun sendLine(line: String) {
        outbox.trySend(line)
    }

    override fun close() = shutdown()

    private fun shutdown() {
        if (!closed.compareAndSet(false, true)) return
        outbox.close()
        try {
            closeable.close()
        } catch (_: IOException) {
            // ignore
        }
        readJob?.cancel()
        writeJob?.cancel()
        scope.launch(Dispatchers.Main.immediate) { onClosed(id) }
    }
}
