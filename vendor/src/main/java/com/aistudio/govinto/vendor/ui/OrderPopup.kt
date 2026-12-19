package com.aistudio.govinto.vendor.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ShoppingCart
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.govinto.vendor.data.PriceFormat
import com.aistudio.govinto.vendor.ui.theme.NewOrderRed
import com.aistudio.govinto.vendor.ui.theme.SuccessGreen
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Sirf do popup: naya order aur order cancel. Iske alawa kuch nahi. */
enum class OrderPopupKind { NEW_ORDER, ORDER_CANCELLED }

/**
 * Ek popup event. [seq] har event ka alag number hai taaki purane popup
 * ka auto-dismiss naye popup ko band na kar de.
 */
data class OrderPopupEvent(
    val seq: Long,
    val kind: OrderPopupKind,
    val orderId: String,
    val totalPaise: Long,
    val itemCount: Int
) {
    val shortId: String get() = orderId.takeLast(6).uppercase()
}

/**
 * Halka professional chime — app ke andar hi sine tone se banta hai,
 * koi bahari sound file nahi. Naya order: upar jaati do soft notes
 * (G5 -> C6). Cancel: neeche aati do notes (E5 -> B4), thoda dheema.
 * Alarm jaisi tez awaaz nahi; notification volume par bajta hai.
 * Sound fail ho jaye to chup-chaap ignore — popup phir bhi dikhega,
 * crash kabhi nahi.
 */
object OrderPopupSound {
    fun play(kind: OrderPopupKind) {
        runCatching {
            val notes: List<Pair<Double, Int>> = when (kind) {
                OrderPopupKind.NEW_ORDER -> listOf(783.99 to 150, 1046.50 to 260)
                OrderPopupKind.ORDER_CANCELLED -> listOf(659.25 to 160, 493.88 to 280)
            }
            val sampleRate = 44100
            val gapMs = 30
            val totalMs = notes.sumOf { it.second } + gapMs * (notes.size - 1)
            val totalSamples = sampleRate * totalMs / 1000
            val buffer = ShortArray(totalSamples)
            var offset = 0
            for ((index, note) in notes.withIndex()) {
                val (freq, durationMs) = note
                val count = sampleRate * durationMs / 1000
                for (i in 0 until count) {
                    // Soft envelope: halka attack, smooth decay — click nahi hoga.
                    val t = i.toDouble() / count
                    val envelope = when {
                        t < 0.08 -> t / 0.08
                        else -> 1.0 - 0.75 * ((t - 0.08) / 0.92)
                    }
                    val sample = sin(2.0 * PI * freq * i / sampleRate) * envelope * 0.22
                    if (offset + i < totalSamples) {
                        buffer[offset + i] = (sample * Short.MAX_VALUE).toInt().toShort()
                    }
                }
                offset += count
                if (index < notes.lastIndex) offset += sampleRate * gapMs / 1000
            }
            val track = AudioTrack.Builder()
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
            // Bajne ke baad track release karo; UI thread roko mat.
            Thread {
                runCatching {
                    Thread.sleep(totalMs.toLong() + 150)
                    track.stop()
                    track.release()
                }
            }.start()
        }
    }
}

/**
 * Upar se slide hone wala popup card. Sirf card jitni jagah leta hai —
 * neeche ka content/button block nahi hota (overlay hai, dialog nahi).
 * 3.6 second me khud band, tap par order khulta hai, X se band hota hai.
 */
@Composable
fun OrderPopupOverlay(
    event: OrderPopupEvent,
    lang: String,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onTap: () -> Unit
) {
    var shown by remember(event.seq) { mutableStateOf(false) }
    var closing by remember(event.seq) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var autoJob by remember(event.seq) { mutableStateOf<Job?>(null) }

    fun close(then: () -> Unit) {
        if (closing) return
        closing = true
        autoJob?.cancel()
        shown = false
        scope.launch {
            delay(280)
            then()
        }
    }

    LaunchedEffect(event.seq) {
        shown = true
        OrderPopupSound.play(event.kind)
        autoJob = launch {
            delay(3600)
            close(onDismiss)
        }
    }

    val isNew = event.kind == OrderPopupKind.NEW_ORDER
    val s = { key: String -> VendorStrings.s(key, lang) }
    AnimatedVisibility(
        visible = shown,
        modifier = modifier,
        enter = slideInVertically(animationSpec = tween(350)) { fullHeight -> -fullHeight } +
            fadeIn(animationSpec = tween(250)),
        exit = slideOutVertically(animationSpec = tween(250)) { fullHeight -> -fullHeight } +
            fadeOut(animationSpec = tween(200))
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isNew) SuccessGreen else NewOrderRed
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .fillMaxWidth()
                .clickable { close(onTap) }
        ) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isNew) Icons.Default.ShoppingCart else Icons.Default.Cancel,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isNew) s("newOrder") else s("orderCancelledPopup"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "#${event.shortId}  •  ${PriceFormat.formatPaise(event.totalPaise)}" +
                            "  •  ${event.itemCount} ${s("orderItems")}",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { close(onDismiss) }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = s("cancel"),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
