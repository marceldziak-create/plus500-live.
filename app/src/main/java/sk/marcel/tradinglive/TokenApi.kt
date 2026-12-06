package sk.marcel.tradinglive

import org.json.JSONObject
import java.net.URI
import javax.net.ssl.HttpsURLConnection

data class Session(val serverUrl: String, val token: String)

object TokenApi {
    fun request(password: String): Session {
        require(password.isNotBlank())
        val connection = URI(BuildConfig.SITE_URL + "/api/token").toURL().openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Origin", BuildConfig.SITE_URL)
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("x-host-key", password)
            connection.outputStream.use { it.write("{\"room\":\"plus500-live\",\"role\":\"host\"}".toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode == 403) throw HostAuthenticationException()
            check(connection.responseCode == 200) { "Session unavailable" }
            val payload = connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            check(payload.optString("role") == "host")
            val server = payload.getString("serverUrl")
            check(isTrustedLiveKitServer(server))
            return Session(server, payload.getString("token"))
        } finally { connection.disconnect() }
    }
}
class HostAuthenticationException : Exception()

internal fun isTrustedLiveKitServer(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme == "wss" && uri.host == "plus500-rijgecqy.livekit.cloud" &&
        uri.userInfo == null && uri.rawQuery == null && uri.rawFragment == null &&
        uri.port in listOf(-1, 443)
}.getOrDefault(false)
