package com.portal.calendar

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * The few Google Drive calls backups need, on the same sign-in as Google
 * Calendar. The `drive.file` scope only lets us see files this app made.
 */
object DriveFiles {
    private const val API = "https://www.googleapis.com/drive/v3/files"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
    private const val FOLDER = "PortalHub backups"
    private const val FOLDER_TYPE = "application/vnd.google-apps.folder"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS).build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val textType = "text/plain; charset=utf-8".toMediaType()

    class Copy(val id: String, val name: String, val created: String, val device: String)

    private fun call(ctx: Context, req: Request.Builder): String {
        req.header("Authorization", "Bearer " + GoogleCal.bearer(ctx))
        client.newCall(req.build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (r.code in 200..299) return text
            val err = runCatching { JSONObject(text).getJSONObject("error") }.getOrNull()
            val why = err?.optString("message").orEmpty()
            throw IllegalArgumentException(when {
                "has not been used" in why || "is disabled" in why ->
                    "turn on the Google Drive API in your Google Cloud project, wait a minute, then try again"
                r.code == 401 || "insufficient" in why.lowercase() ->
                    "Google Drive access is missing — allow it again in Settings → Cloud backup"
                else -> "Google Drive said no: ${why.ifEmpty { "HTTP ${r.code}" }}"
            })
        }
    }

    private fun query(ctx: Context, q: String): JSONArray {
        val url = API.toHttpUrl().newBuilder().addQueryParameter("q", "$q and trashed=false")
            .addQueryParameter("orderBy", "createdTime desc").addQueryParameter("pageSize", "100")
            .addQueryParameter("fields", "files(id,name,createdTime,appProperties)").build()
        return JSONObject(call(ctx, Request.Builder().url(url))).optJSONArray("files") ?: JSONArray()
    }

    /** Every backup in the account, newest first, from any Portal signed in with this client. */
    fun copies(ctx: Context): List<Copy> {
        val files = query(ctx, "appProperties has { key='portalhub' and value='backup' }")
        return (0 until files.length()).map { files.getJSONObject(it) }.map {
            Copy(it.getString("id"), it.optString("name"), it.optString("createdTime"),
                it.optJSONObject("appProperties")?.optString("device").orEmpty())
        }
    }

    private fun folder(ctx: Context): String {
        val found = query(ctx, "mimeType='$FOLDER_TYPE' and appProperties has { key='portalhub' and value='folder' }")
        if (found.length() > 0) return found.getJSONObject(0).getString("id")
        val meta = JSONObject().put("name", FOLDER).put("mimeType", FOLDER_TYPE)
            .put("appProperties", JSONObject().put("portalhub", "folder"))
        return JSONObject(call(ctx, Request.Builder().url("$API?fields=id")
            .post(meta.toString().toRequestBody(jsonType)))).getString("id")
    }

    fun upload(ctx: Context, name: String, device: String, content: String) {
        val meta = JSONObject().put("name", name).put("parents", JSONArray().put(folder(ctx)))
            .put("appProperties", JSONObject().put("portalhub", "backup").put("device", device))
        call(ctx, Request.Builder().url(UPLOAD).post(MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(meta.toString().toRequestBody(jsonType))
            .addPart(content.toRequestBody(textType)).build()))
    }

    private fun file(id: String) = API.toHttpUrl().newBuilder().addPathSegment(id)

    fun download(ctx: Context, id: String): String =
        call(ctx, Request.Builder().url(file(id).addQueryParameter("alt", "media").build()))

    fun delete(ctx: Context, id: String) {
        call(ctx, Request.Builder().url(file(id).build()).delete())
    }
}
