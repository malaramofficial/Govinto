package com.aistudio.govinto.rider.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.govinto.rider.ui.theme.NewOrderRed
import com.aistudio.govinto.rider.ui.theme.SuccessGreen
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Upar se slide hone wala order popup (Rohit, 2026-12-20) — sirf teen
 * mauke: naya pool order, accept confirm, aur cancel. ViewModel
 * dedupe + pehla-load baseline sambhalta hai; yahan sirf dikhawa,
 * halki generated chime aur 3.6 second me auto-band hai.
 */
enum class PopupKind { NEW_ORDER, ACCEPTED, CANCELLED }

data class OrderPopup(
    val id: Long,
    val kind: PopupKind,
    val title: String,
    val body: String
)

/**
 * Halki professional do-note chime, code se generated (koi bahari
 * sound file nahi). Har kadam try/catch me — sound fail ho to bhi
 * app kabhi crash nahi hoga, popup phir bhi dikhega.
 */
object PopupSound {
    private var lastPlayedPopupId = 0L

    /** Ek popup ki awaaz ek hi baar — overlay do jagah compose ho
     *  (main screen + detail dialog) tab bhi dobara nahi bajegi. */
    @Synchronized
    fun play(popup: OrderPopup) {
        if (popup.id == lastPlayedPopupId) return
        lastPlayedPopupId = popup.id
        val kind = popup.kind
        // (frequency Hz, duration ms) — naya/accept par upar chadhti
        // chime, cancel par neeche utarti hui naram awaaz.
        val notes: List<Pair<Double, Int>> = when (kind) {
            PopupKind.NEW_ORDER -> listOf(880.0 to 140, 1174.66 to 240)
            PopupKind.ACCEPTED -> listOf(659.25 to 120, 987.77 to 220)
            PopupKind.CANCELLED -> listOf(587.33 to 160, 440.0 to 280)
        }
        Thread {
            var track: AudioTrack? = null
            try {
                val sampleRate = 44100
                val gapMs = 35
                val totalMs = notes.sumOf { it.second } + gapMs * (notes.size - 1)
                val buffer = ShortArray(sampleRate * totalMs / 1000)
                var offset = 0
                for ((index, note) in notes.withIndex()) {
                    val (freq, durationMs) = note
                    val count = sampleRate * durationMs / 1000
                    for (i in 0 until count) {
                        val pos = offset + i
                        if (pos >= buffer.size) break
                        // Soft attack/decay envelope — click/pop nahi.
                        val envelope = sin(PI * i / count)
                        val sample = sin(2 * PI * freq * i / sampleRate) *
                            envelope * 0.32 * Short.MAX_VALUE
                        buffer[pos] = sample.toInt().toShort()
                    }
                    offset += count
                    if (index < notes.size - 1) offset += sampleRate * gapMs / 1000
                }
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buffer.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(buffer, 0, buffer.size)
                track.play()
                Thread.sleep((totalMs + 120).toLong())
            } catch (e: Exception) {
                // Sound na baje to bhi koi baat nahi — popup kaafi hai.
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
            }
        }.start()
    }
}

/**
 * Screen ke upar overlay popup. Khali jagah par touch neeche wale
 * content tak jaata hai (Box khud touch nahi rokta) — sirf card par
 * tap ya close (X) se band hota hai, warna 3.6 second me khud band.
 */
@Composable
fun OrderPopupOverlay(popup: OrderPopup?, onDismiss: (Long) -> Unit) {
    // Exit animation ke dauran aakhri popup dikhta rahe.
    var shown by remember { mutableStateOf<OrderPopup?>(null) }
    LaunchedEffect(popup) {
        if (popup != null) shown = popup
    }
    LaunchedEffect(popup?.id) {
        val current = popup ?: return@LaunchedEffect
        PopupSound.play(current)
        delay(3600)
        onDismiss(current.id)
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = popup != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
        ) {
            shown?.let { current ->
                val container = if (current.kind == PopupKind.CANCELLED) {
                    NewOrderRed
                } else {
                    SuccessGreen
                }
                val icon: ImageVector = when (current.kind) {
                    PopupKind.NEW_ORDER -> Icons.Filled.ShoppingBag
                    PopupKind.ACCEPTED -> Icons.Filled.CheckCircle
                    PopupKind.CANCELLED -> Icons.Filled.WarningAmber
                }
                Card(
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .clickable { onDismiss(current.id) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = container),
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                ) {
                    Row(
                        Modifier.padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                current.title,
                                color = Color.White,
                                fontSize = 16.5.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                current.body,
                                color = Color.White.copy(alpha = 0.93f),
                                fontSize = 13.5.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onDismiss(current.id) },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Popup band karein",
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
