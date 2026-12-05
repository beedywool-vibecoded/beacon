package casa.mignon.beacon.print

import java.net.InetSocketAddress
import java.net.Socket

// Raw printing (port 9100, "JetDirect"): whatever arrives is printed, and the printer never answers.
// So sending is write everything, flush, half-close, close. Pure JVM; call it off the main thread.
// There is deliberately no probe: every connection to 9100 makes the C1660w log a 0-page job.
object RawPrinter {
    /** Sends a finished job (HbplJob.finish) to host:port. Throws IOException when it can't. */
    fun send(host: String, port: Int = 9100, job: ByteArray, connectTimeoutMs: Int = 5000) {
        Socket().use { s ->
            s.connect(InetSocketAddress(host, port), connectTimeoutMs)
            s.getOutputStream().apply {
                var i = 0
                while (i < job.size) {
                    val n = minOf(64 * 1024, job.size - i)
                    write(job, i, n)
                    i += n
                }
                flush()
            }
            // Half-close: the printer sees the job's end, and close() then doesn't reset the connection
            s.shutdownOutput()
        }
    }
}
