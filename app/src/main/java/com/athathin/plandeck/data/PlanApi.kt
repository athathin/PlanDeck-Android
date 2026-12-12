package com.athathin.plandeck.data

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Talking to PlanDeck on the paired PC. Every call goes over TLS to the pinned certificate with the phone's token. When the
 * address that worked last doesn't answer, the PC's other addresses are tried, then the network is asked where it is.
 */
class PlanApi(private val pc: SavedPc, private val onHostsChanged: (List<String>) -> Unit) {
    private val http: OkHttpClient = PinnedTrustManager.client(pc.fingerprint)
    // the plan is asked for with ?wait=: the PC holds the answer up to 25 s, until something changes
    private val longPoll: OkHttpClient = http.newBuilder().readTimeout(Duration.ofSeconds(40)).build()
    @Volatile
    private var hosts = pc.hosts

    /** Everything the phone shows; with [waitFor] (the revision it has) the PC answers when something changed. */
    suspend fun plan(waitFor: String?): PlanAnswer =
        json.decodeFromString(call("/api/plan" + (if (waitFor == null) "" else "?wait=$waitFor"), null, if (waitFor == null) http else longPoll))

    /** Sends the phone's changes; the answer is the plan with them made. */
    suspend fun send(ops: List<Op>): PlanAnswer = json.decodeFromString(call("/api/changes", json.encodeToString(Changes(ops)), http))

    suspend fun unpair() {
        call("/api/unpair", "{}", http)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private suspend fun call(path: String, body: String?, client: OkHttpClient): String = withContext(Dispatchers.IO) {
        try {
            send(client, hosts.first(), path, body)
        } catch (e: IOException) {
            if (e is NotPairedException || e is PcException) throw e
            for (other in hosts.drop(1)) {
                runCatching { return@withContext send(client, other, path, body).also { remember(other) } }
                    .onFailure { if (it is NotPairedException || it is PcException) throw it }
            }
            val found = discover(pc.port, timeoutMs = 1200).firstOrNull { it.info.fingerprint == pc.fingerprint }?.host
                ?: throw UnreachableException()
            send(client, found, path, body).also { remember(found) }
        }
    }

    private fun remember(host: String) {
        hosts = listOf(host) + hosts.filter { it != host }
        onHostsChanged(hosts)
    }

    private fun send(client: OkHttpClient, host: String, path: String, body: String?): String {
        val request = Request.Builder().url("https://${bracket(host)}:${pc.port}$path")
            .header("Authorization", "Bearer ${pc.token}")
            .apply { if (body != null) post(body.toRequestBody(JSON_TYPE)) }
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (response.code == 401) throw NotPairedException()
            if (!response.isSuccessful) {
                val message = runCatching { json.decodeFromString<ErrorAnswer>(text).error }.getOrNull()
                throw PcException(message?.ifEmpty { null } ?: "PlanDeck on the PC answered with an error (${response.code}).")
            }
            return text
        }
    }

    companion object {
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun bracket(host: String) = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host

        /** Pairs with the PC from the QR code: the first of its addresses that answers, pinned to the QR code's certificate. */
        suspend fun pair(link: PairingLink, deviceName: String): SavedPc = withContext(Dispatchers.IO) {
            val client = PinnedTrustManager.client(link.fingerprint)
            var lastError: IOException = UnreachableException()
            for (host in link.hosts) {
                try {
                    val answer = postPair(client, host, link.port, PairRequest(deviceName, secret = link.secret))
                    return@withContext SavedPc(answer.pc.ifEmpty { link.pc }, listOf(host) + link.hosts.filter { it != host },
                                               link.port, link.fingerprint, answer.token)
                } catch (e: PcException) {
                    throw e   // the PC answered: its other addresses would say the same
                } catch (e: IOException) {
                    lastError = e
                }
            }
            throw if (lastError is UnreachableException) lastError else UnreachableException()
        }

        /**
         * Pairs by the six-digit code with a PC found on the network (or typed by address). Its certificate is the one it shows
         * now ("trust on first use"): from then on the app talks only to that certificate.
         */
        suspend fun pairWithCode(host: String, port: Int, code: String, deviceName: String): SavedPc = withContext(Dispatchers.IO) {
            val firstLook = PinnedTrustManager(null)
            val info = try {
                PinnedTrustManager.client(firstLook).newCall(Request.Builder().url("https://${bracket(host)}:$port/api/info").build())
                    .execute().use { json.decodeFromString<PcInfo>(it.body?.string().orEmpty()) }
            } catch (e: IOException) {
                throw UnreachableException()
            } catch (e: Exception) {
                throw PcException("That address isn't PlanDeck on a PC.")
            }
            val fingerprint = firstLook.seen
            if (info.app != "PlanDeck" || fingerprint == null) throw PcException("That address isn't PlanDeck on a PC.")
            val answer = postPair(PinnedTrustManager.client(fingerprint), host, port, PairRequest(deviceName, code = code))
            SavedPc(answer.pc.ifEmpty { info.pc }, listOf(host), port, fingerprint, answer.token)
        }

        private fun postPair(client: OkHttpClient, host: String, port: Int, body: PairRequest): PairAnswer {
            val request = Request.Builder().url("https://${bracket(host)}:$port/api/pair")
                .post(json.encodeToString(body).toRequestBody(JSON_TYPE)).build()
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = runCatching { json.decodeFromString<ErrorAnswer>(text).error }.getOrNull()
                    throw PcException(message?.ifEmpty { null } ?: "Pairing didn't work (${response.code}).")
                }
                return json.decodeFromString(text)
            }
        }

        /**
         * "Where is PlanDeck?": a broadcast on the home network; every PlanDeck answers with its info. The address is only a hint:
         * connections are still checked against the pinned certificate. Blocking.
         */
        fun discover(port: Int = DEFAULT_PORT, timeoutMs: Int = 1500): List<FoundPc> {
            val found = linkedMapOf<String, FoundPc>()
            try {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = 300
                    val message = "PlanDeck-Discover-1".toByteArray()
                    val deadline = System.currentTimeMillis() + timeoutMs
                    var nextSend = 0L
                    val buffer = ByteArray(2048)
                    while (System.currentTimeMillis() < deadline) {
                        if (System.currentTimeMillis() >= nextSend) {
                            runCatching { socket.send(DatagramPacket(message, message.size, InetAddress.getByName("255.255.255.255"), port)) }
                            nextSend = System.currentTimeMillis() + 500
                        }
                        try {
                            val packet = DatagramPacket(buffer, buffer.size)
                            socket.receive(packet)
                            val info = runCatching { json.decodeFromString<PcInfo>(String(packet.data, 0, packet.length)) }.getOrNull()
                            val host = packet.address.hostAddress
                            if (info?.app == "PlanDeck" && host != null) found[info.fingerprint ?: host] = FoundPc(host, info)
                        } catch (_: SocketTimeoutException) {
                        }
                    }
                }
            } catch (_: IOException) {
            }
            return found.values.toList()
        }
    }
}

@Serializable
private data class PairRequest(val device: String, val secret: String? = null, val code: String? = null)
