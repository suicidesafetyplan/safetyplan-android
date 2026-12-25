package com.moodtools.safetyplan.core.crisis

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** A plain GET with the phone's normal certificate checks. Says nothing about the phone, the app's version or its language. */
object HttpsFetcher : Fetcher {
    override fun fetch(url: String, maxBytes: Int): Fetcher.Response {
        val connection = URL(url).openConnection() as? HttpURLConnection ?: throw IOException("Not a web address")
        try {
            connection.connectTimeout = TIMEOUT
            connection.readTimeout = TIMEOUT
            connection.useCaches = false
            // Android's own User-Agent names the phone's model and system.
            connection.setRequestProperty("User-Agent", "SafetyPlan")
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            val body = if (status == HttpURLConnection.HTTP_OK) connection.inputStream.use { read(it, maxBytes) } else ByteArray(0)
            return Fetcher.Response(status, connection.url.toString(), body)
        } finally {
            connection.disconnect()
        }
    }

    internal fun read(stream: InputStream, maxBytes: Int): ByteArray {
        val result = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) return result.toByteArray()
            result.write(buffer, 0, count)
            if (result.size() > maxBytes) throw IOException("Too big")
        }
    }

    private const val TIMEOUT = 15_000
}
