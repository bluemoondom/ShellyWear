package cz.shellywear.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class ShellyHttpException(
    val reason: Reason,
    val code: Int = 0,
    /** text chyby přímo ze zařízení (RPC), pokud ho poslalo */
    val detail: String? = null,
) : IOException("$reason $code ${detail.orEmpty()}") {
    enum class Reason { PASSWORD_REQUIRED, WRONG_PASSWORD, DEVICE }
}

/**
 * Jednoduchý HTTP klient pro lokální API Shelly.
 *  - Gen1 (Plug S, Color Bulb, Vintage): volitelné Basic přihlášení.
 *  - Gen2/Gen3 (Plus Plug S, Plug S Gen3 …): volitelné Digest přihlášení (SHA-256), uživatel vždy „admin“.
 */
class ShellyHttp {
    private val normal = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    /** Krátké časové limity pro prohledávání sítě. */
    private val quickClient = normal.newBuilder()
        .connectTimeout(900, TimeUnit.MILLISECONDS)
        .readTimeout(1500, TimeUnit.MILLISECONDS)
        .callTimeout(2500, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val digestClients = ConcurrentHashMap<String, OkHttpClient>()

    suspend fun get(
        ip: String,
        path: String,
        params: Map<String, String> = emptyMap(),
        gen: Int = 1,
        password: String? = null,
        quick: Boolean = false,
    ): JSONObject = withContext(Dispatchers.IO) {
        val urlBuilder = HttpUrl.Builder()
            .scheme("http")
            .host(ip)
            .encodedPath(path)
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }

        val request = Request.Builder().url(urlBuilder.build()).get()
        if (gen == 1 && password != null) {
            request.header("Authorization", Credentials.basic("admin", password))
        }

        clientFor(gen, password, quick).newCall(request.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty().trim()
            if (resp.code == 401) {
                throw ShellyHttpException(
                    if (password == null) ShellyHttpException.Reason.PASSWORD_REQUIRED
                    else ShellyHttpException.Reason.WRONG_PASSWORD,
                    401,
                )
            }
            if (!resp.isSuccessful) {
                throw ShellyHttpException(ShellyHttpException.Reason.DEVICE, resp.code)
            }
            // Některé RPC příkazy (např. Light.Set) vracejí jen „null“.
            if (body.startsWith("{")) JSONObject(body) else JSONObject()
        }
    }

    /**
     * JSON-RPC přes POST /rpc (Gen2/Gen3). Používá se tam, kde jsou v parametrech
     * pole nebo adresy URL, které by se v GET dotazu špatně kódovaly.
     */
    suspend fun rpcPost(
        ip: String,
        method: String,
        params: JSONObject,
        password: String? = null,
    ): JSONObject = withContext(Dispatchers.IO) {
        val url = HttpUrl.Builder().scheme("http").host(ip).encodedPath("/rpc").build()
        val payload = JSONObject()
            .put("id", 1)
            .put("method", method)
            .put("params", params)
            .toString()
            // org.json v Androidu escapuje „/“ jako „\/“ – je to platné JSON, ale pro jistotu
            // posíláme lomítka bez escapování (žádné jiné zpětné lomítko před „/“ nevzniká).
            .replace("\\/", "/")
        val request = Request.Builder().url(url).post(payload.toRequestBody(JSON_TYPE)).build()

        clientFor(2, password, false).newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty().trim()
            if (resp.code == 401) {
                throw ShellyHttpException(
                    if (password == null) ShellyHttpException.Reason.PASSWORD_REQUIRED
                    else ShellyHttpException.Reason.WRONG_PASSWORD,
                    401,
                )
            }
            if (!resp.isSuccessful) {
                throw ShellyHttpException(ShellyHttpException.Reason.DEVICE, resp.code)
            }
            val j = if (text.startsWith("{")) JSONObject(text) else JSONObject()
            j.optJSONObject("error")?.let { err ->
                throw ShellyHttpException(ShellyHttpException.Reason.DEVICE, err.optInt("code"), err.optString("message").takeIf { it.isNotBlank() })
            }
            j.optJSONObject("result") ?: JSONObject()
        }
    }

    private fun clientFor(gen: Int, password: String?, quick: Boolean): OkHttpClient {
        val base = if (quick) quickClient else normal
        if (gen < 2 || password == null) return base
        return digestClients.getOrPut("$quick|$password") {
            base.newBuilder().authenticator(DigestAuthenticator(password)).build()
        }
    }

    private companion object {
        val JSON_TYPE = "application/json".toMediaType()
    }
}
