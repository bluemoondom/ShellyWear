package cz.shellywear.net

import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * HTTP Digest přihlášení tak, jak ho používají zařízení Shelly Gen2/Gen3:
 *   ha1 = SHA256(admin:realm:heslo), ha2 = SHA256(metoda:uri),
 *   response = SHA256(ha1:nonce:nc:cnonce:auth:ha2)
 */
class DigestAuthenticator(
    private val password: String,
    private val user: String = "admin",
) : Authenticator {

    private val random = SecureRandom()

    override fun authenticate(route: Route?, response: Response): Request? {
        // Pokud už jsme to s heslem zkusili a zařízení ho odmítlo, nezkoušíme znovu.
        if (response.request.header("Authorization") != null) return null

        val header = response.headers("WWW-Authenticate")
            .firstOrNull { it.trim().startsWith("Digest", ignoreCase = true) }
            ?: return null
        val p = parseParams(header.trim().substring(6))
        val realm = p["realm"] ?: return null
        val nonce = p["nonce"] ?: return null
        val algorithm = p["algorithm"] ?: "SHA-256"
        val javaAlgorithm = if (algorithm.equals("MD5", ignoreCase = true)) "MD5" else "SHA-256"
        fun hash(s: String): String = digest(javaAlgorithm, s)

        val url = response.request.url
        val uri = url.encodedPath + (url.encodedQuery?.let { "?$it" } ?: "")
        val method = response.request.method
        val nc = "00000001"
        val cnonce = ByteArray(8).also { random.nextBytes(it) }.toHex()

        val ha1 = hash("$user:$realm:$password")
        val ha2 = hash("$method:$uri")
        val result = hash("$ha1:$nonce:$nc:$cnonce:auth:$ha2")

        val value = "Digest username=\"$user\", realm=\"$realm\", nonce=\"$nonce\", " +
            "uri=\"$uri\", algorithm=$algorithm, response=\"$result\", qop=auth, " +
            "nc=$nc, cnonce=\"$cnonce\""
        return response.request.newBuilder().header("Authorization", value).build()
    }

    private fun parseParams(s: String): Map<String, String> {
        val re = Regex("""(\w+)\s*=\s*(?:"([^"]*)"|([^,\s]+))""")
        return re.findAll(s).associate { m ->
            val quoted = m.groups[2]?.value
            val plain = m.groups[3]?.value
            m.groupValues[1].lowercase() to (quoted ?: plain ?: "")
        }
    }

    private fun digest(algorithm: String, s: String): String =
        MessageDigest.getInstance(algorithm).digest(s.toByteArray(Charsets.UTF_8)).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
