package com.aistudio.govinto.rider.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64

/**
 * Hindi voice delivery tune ("गोविंटो पर डिलीवरी का नया ऑर्डर आया है").
 *
 * Tune mp3 app ke assets me base64 text ke roop me hai
 * (assets/govinto_rider_delivery_voice.mp3.b64) kyunki GitHub push binary
 * file nahi leta aur generated res/raw wala rasta CI me fail hua.
 * Pehli baar channel bante samay ye decode hokar phone ke
 * MediaStore (Notifications/Govinto) me notification sound ke roop
 * me dal jata hai; channel ki sound wahi Uri hoti hai, isliye
 * SystemUI use baja sakta hai. Ek baar dalne ke baad wahi file
 * dobara use hoti hai.
 */
object OrderSound {

    private const val DISPLAY_NAME = "govinto_rider_delivery_voice.mp3"
    private const val RELATIVE_PATH = "Notifications/Govinto"

    fun ensureSoundUri(context: Context): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val resolver = context.contentResolver
            val collection = MediaStore.Audio.Media.getContentUri(
                MediaStore.VOLUME_EXTERNAL_PRIMARY
            )
            // Pehle se dali hui hai to wahi Uri.
            resolver.query(
                collection,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND " +
                    "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?",
                arrayOf(DISPLAY_NAME, "%Govinto%"),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return@runCatching ContentUris.withAppendedId(
                        collection, cursor.getLong(0)
                    )
                }
            }
            val encoded = context.assets
                .open("govinto_rider_delivery_voice.mp3.b64")
                .bufferedReader().readText()
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, DISPLAY_NAME)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(MediaStore.Audio.Media.RELATIVE_PATH, RELATIVE_PATH)
                put(MediaStore.Audio.Media.IS_NOTIFICATION, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values)
                ?: return@runCatching null
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }
}
