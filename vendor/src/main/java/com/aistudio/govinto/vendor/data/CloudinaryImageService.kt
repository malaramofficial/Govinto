package com.aistudio.govinto.vendor.data

import android.content.Context
import android.net.Uri
import com.aistudio.govinto.vendor.BuildConfig
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class CloudinaryImageService(
    private val context: Context = FirebaseApp.getInstance().applicationContext
) {
    companion object {
        // Values come from BuildConfig (set in vendor/build.gradle.kts from
        // gradle.properties / local.properties / env), not hardcoded here.
        // The upload preset is unsigned: restrict it in the Cloudinary dashboard
        // (folder, file type, max size) because anyone with it can upload.
        // (plain `val`, not `const`: BuildConfig fields are not Kotlin constants)
        private val CLOUD_NAME = BuildConfig.CLOUDINARY_CLOUD_NAME
        private val UPLOAD_PRESET = BuildConfig.CLOUDINARY_UPLOAD_PRESET
        private val UPLOAD_URL = "https://api.cloudinary.com/v1_1/$CLOUD_NAME/image/upload"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()

    suspend fun uploadImage(uri: Uri, publicId: String): String = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri)?.takeIf { it.startsWith("image/") } ?: "image/jpeg"

        val imageBody = object : RequestBody() {
            override fun contentType() = mimeType.toMediaType()

            override fun writeTo(sink: BufferedSink) {
                resolver.openInputStream(uri)?.use { input ->
                    input.copyTo(sink.outputStream())
                } ?: throw IllegalStateException("Selected image could not be opened")
            }
        }

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "product_$publicId", imageBody)
            .addFormDataPart("upload_preset", UPLOAD_PRESET)
            .addFormDataPart("public_id", "govinto/vendor/products/$publicId")
            .build()

        val request = Request.Builder()
            .url(UPLOAD_URL)
            .post(body)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = runCatching { JSONObject(responseBody).optJSONObject("error")?.optString("message") }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: response.message
                    throw IllegalStateException("Cloudinary upload failed (${response.code}): $message")
                }

                JSONObject(responseBody).optString("secure_url")
                    .takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Cloudinary returned no image URL")
            }
        } catch (e: java.net.SocketTimeoutException) {
            throw IllegalStateException("फोटो अपलोड होने में बहुत समय लग गया। कृपया फिर कोशिश करें।", e)
        }
    }
}
