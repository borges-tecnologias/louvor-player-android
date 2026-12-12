package br.com.borgestecnologias.louvorplayer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MultipartBody
import okio.BufferedSink
import okio.source
import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Erro da API com a mensagem em português enviada pelo servidor. */
class ApiException(val status: Int, message: String) : Exception(message)

/**
 * Cliente da API do Louvor Player (api.php?action=<nome>), autenticado por token Bearer.
 * O servidor responde 404/502 como HTTP 200 com success=false: a decisão é sempre pelo JSON.
 */
class Api(private val prefs: Prefs) {
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** Chamado quando o token vence ou é revogado (401). */
    var onUnauthorized: (() -> Unit)? = null

    private fun url(server: String, action: String, query: Map<String, String> = emptyMap()): okhttp3.HttpUrl {
        val base = "$server/api.php".toHttpUrlOrNull() ?: throw ApiException(0, "Endereço do servidor inválido.")
        return base.newBuilder().addQueryParameter("action", action).apply {
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
    }

    private suspend fun call(
        action: String,
        query: Map<String, String> = emptyMap(),
        body: JsonObject? = null,
        raw: RequestBody? = null,
        client: OkHttpClient = http,
        server: String? = prefs.server,
        auth: Boolean = true,
        token: String? = prefs.token,
    ): JsonElement = withContext(Dispatchers.IO) {
        val srv = server ?: throw ApiException(0, "Informe o endereço do servidor.")
        val req = Request.Builder().url(url(srv, action, query)).header("Accept", "application/json")
        if (auth) token?.let { req.header("Authorization", "Bearer $it") }
        if (body != null) req.post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        if (raw != null) req.post(raw)
        val text = try {
            client.newCall(req.build()).execute().use { resp ->
                val t = resp.body?.string().orEmpty()
                if (!t.trimStart().startsWith("{")) {
                    throw ApiException(resp.code, if (resp.code >= 500) "O servidor está indisponível (${resp.code})." else "Este endereço não parece ser um servidor do Louvor Player.")
                }
                t
            }
        } catch (e: IOException) {
            throw ApiException(0, "Sem conexão com o servidor. Verifique a internet.")
        }
        val obj = try { json.parseToJsonElement(text).jsonObject } catch (e: Exception) {
            throw ApiException(0, "Resposta inválida do servidor.")
        }
        val ok = obj["success"]?.jsonPrimitive?.booleanOrNull == true
        if (!ok) {
            val status = obj["status"]?.jsonPrimitive?.intOrNull ?: 400
            val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: obj["error"]?.jsonPrimitive?.contentOrNull ?: "Erro no servidor."
            if (status == 401 && auth && token != null && token == prefs.token) onUnauthorized?.invoke()
            throw ApiException(status, msg)
        }
        obj["data"] ?: JsonNull
    }

    /** Normaliza o que o usuário digitou: "play.exemplo.com" → "https://play.exemplo.com". */
    fun normalizeServer(input: String): String {
        var s = input.trim().trimEnd('/')
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
        s = s.removeSuffix("/api.php").removeSuffix("/index.php").trimEnd('/')
        return s
    }

    /** Confere se o endereço é um Louvor Player. Devolve se o cadastro público está aberto. */
    suspend fun checkServer(server: String): Boolean {
        val d = try { call("register_status", server = server, auth = false) } catch (e: ApiException) {
            // Respondeu em JSON do Louvor Player, mas é uma versão sem cadastro público (anterior à 1.0.7).
            if (e.status in 400..499) return false else throw e
        }
        return d.jsonObject["public_signup"]?.jsonPrimitive?.booleanOrNull == true
    }

    suspend fun login(username: String, password: String): AuthResult =
        json.decodeFromJsonElement(call("login", body = buildJsonObject {
            put("username", username); put("password", password); put("device_name", deviceName())
        }, auth = false))

    suspend fun register(fullName: String, username: String, email: String, password: String, confirm: String): AuthResult =
        json.decodeFromJsonElement(call("register", body = buildJsonObject {
            put("full_name", fullName); put("username", username); put("email", email)
            put("password", password); put("password_confirm", confirm); put("device_name", deviceName())
        }, auth = false))

    /** Revoga o token no servidor (o app já esqueceu o token antes de chamar). */
    suspend fun logout(token: String) { runCatching { call("logout", body = JsonObject(emptyMap()), token = token) } }

    suspend fun bootstrapRaw(): JsonElement = call("bootstrap")

    fun decodeBootstrap(e: JsonElement): Bootstrap = json.decodeFromJsonElement(e)

    suspend fun tracks(query: Map<String, String>): List<Track> = json.decodeFromJsonElement(call("tracks", query))

    suspend fun lyrics(id: Int): String =
        call("lyrics", mapOf("id" to id.toString())).jsonObject["letra"]?.jsonPrimitive?.contentOrNull.orEmpty()

    suspend fun favoriteToggle(id: Int, favorite: Boolean): Boolean =
        call("favorite_toggle", body = buildJsonObject { put("track_id", id); put("favorite", if (favorite) 1 else 0) })
            .jsonObject["favorita"]?.jsonPrimitive?.booleanOrNull ?: favorite

    suspend fun incrementPlayCount(id: Int) {
        runCatching { call("increment_play_count", body = buildJsonObject { put("track_id", id) }) }
    }

    suspend fun changePassword(current: String, new: String, confirm: String) {
        call("change_password", body = buildJsonObject {
            put("current_password", current); put("new_password", new); put("confirm", confirm)
        })
    }

    /** Baixa um arquivo autenticado (música offline). Grava em .part e só renomeia no fim. */
    suspend fun downloadTo(url: String, dest: File) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).apply { prefs.token?.let { header("Authorization", "Bearer $it") } }.build()
        val tmp = File(dest.path + ".part")
        http.newCall(req).execute().use { resp ->
            val type = resp.header("Content-Type").orEmpty()
            if (!resp.isSuccessful || type.startsWith("application/json") || type.startsWith("text/")) {
                if (resp.code == 401) onUnauthorized?.invoke()
                throw ApiException(resp.code, "Falha ao baixar (${resp.code}).")
            }
            resp.body!!.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it, 64 * 1024) } }
        }
        if (!tmp.renameTo(dest)) { tmp.delete(); throw ApiException(0, "Sem espaço no aparelho.") }
    }

    private val uploadHttp by lazy {
        http.newBuilder().writeTimeout(10, TimeUnit.MINUTES).readTimeout(10, TimeUnit.MINUTES).build()
    }

    /** Envia uma música (upload_track). O servidor converte para MP3 e mede volume/silêncio. */
    suspend fun uploadTrack(
        cr: ContentResolver, uri: Uri, fileName: String, size: Long,
        title: String, artist: String, categoryId: Int?, onProgress: (Float) -> Unit,
    ): Track {
        val audio = object : RequestBody() {
            override fun contentType() = (cr.getType(uri) ?: "application/octet-stream").toMediaType()
            override fun contentLength() = if (size > 0) size else -1
            override fun writeTo(sink: BufferedSink) {
                val src = (cr.openInputStream(uri) ?: throw IOException("Não foi possível ler o arquivo.")).source()
                src.use {
                    var sent = 0L
                    while (true) {
                        val n = it.read(sink.buffer, 64 * 1024)
                        if (n == -1L) break
                        sink.emit()
                        sent += n
                        if (size > 0) onProgress((sent.toFloat() / size).coerceIn(0f, 1f))
                    }
                }
            }
        }
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("audio", fileName, audio)
            .apply {
                if (title.isNotBlank()) addFormDataPart("title", title.trim())
                if (artist.isNotBlank()) addFormDataPart("artist", artist.trim())
                categoryId?.let { addFormDataPart("category_id", it.toString()) }
            }.build()
        val data = call("upload_track", raw = form, client = uploadHttp)
        return json.decodeFromJsonElement<Track>(data)
    }

    /* --- Chamadas genéricas (usadas pelas telas novas) --- */

    suspend fun get(action: String, query: Map<String, String> = emptyMap()): JsonElement = call(action, query)

    suspend fun post(action: String, body: JsonObject = JsonObject(emptyMap()), query: Map<String, String> = emptyMap()): JsonElement =
        call(action, query, body = body)

    /** Mensagem de sucesso do servidor vem fora de "data"; aqui só os dados. */
    suspend fun postForm(action: String, form: MultipartBody): JsonElement = call(action, raw = form, client = uploadHttp)

    inline fun <reified T> decode(e: JsonElement): T = json.decodeFromJsonElement(e)

    /** Envia um arquivo grande em partes (backup_upload / update_upload). Devolve a última resposta. */
    suspend fun uploadChunks(
        action: String, cr: ContentResolver, uri: Uri, name: String, size: Long, chunkSize: Int, onProgress: (Float) -> Unit,
    ): JsonElement = withContext(Dispatchers.IO) {
        val uploadId = java.util.UUID.randomUUID().toString().replace("-", "")
        var offset = 0L
        var last: JsonElement = JsonNull
        (cr.openInputStream(uri) ?: throw ApiException(0, "Não foi possível ler o arquivo.")).use { input ->
            val buf = ByteArray(chunkSize)
            while (true) {
                var n = 0
                while (n < chunkSize) { val r = input.read(buf, n, chunkSize - n); if (r < 0) break; n += r }
                val final = offset + n >= size || n < chunkSize
                val form = MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("upload_id", uploadId)
                    .addFormDataPart("offset", offset.toString())
                    .addFormDataPart("name", name)
                    .apply { if (final) addFormDataPart("final", "1") }
                    .addFormDataPart("chunk", "chunk.bin", buf.copyOf(n).toRequestBody("application/octet-stream".toMediaType()))
                    .build()
                last = call(action, raw = form, client = uploadHttp)
                offset += n
                if (size > 0) onProgress((offset.toFloat() / size).coerceIn(0f, 1f))
                if (final) break
            }
        }
        last
    }

    private fun deviceName() = "Android ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".take(120)
}
