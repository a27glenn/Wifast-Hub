package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.NotificationBeepPreset
import com.example.model.PlatformSettings
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

object NotifiedEventStore {
    private const val PREFS_NAME = "wifast_notified_events"
    private const val KEY_ORDERED_IDS = "ordered_event_ids"
    private const val MAX_STORED_IDS = 300

    private fun readOrderedList(context: Context): MutableList<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ORDERED_IDS, "").orEmpty()
        if (raw.isBlank()) return mutableListOf()
        return raw.split("\n").map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
    }

    private fun writeOrderedList(context: Context, list: List<String>) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trimmed = if (list.size > MAX_STORED_IDS) list.takeLast(MAX_STORED_IDS) else list
        prefs.edit().putString(KEY_ORDERED_IDS, trimmed.joinToString("\n")).apply()
    }

    @Synchronized
    fun markOnceIfNew(context: Context, eventKey: String): Boolean {
        val clean = eventKey.trim()
        if (clean.isBlank()) return false
        return runCatching {
            val list = readOrderedList(context)
            if (clean in list) return@runCatching false
            list.add(clean)
            writeOrderedList(context, list)
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun seedInitialKeys(context: Context, keys: Collection<String>) {
        if (keys.isEmpty()) return
        runCatching {
            val list = readOrderedList(context)
            val set = list.toHashSet()
            var changed = false
            keys.forEach { raw ->
                val clean = raw.trim()
                if (clean.isNotBlank() && set.add(clean)) {
                    list.add(clean)
                    changed = true
                }
            }
            if (changed) writeOrderedList(context, list)
        }
    }
}

object SoundAlertPlayer {
    private const val PREFS_NAME = "wifast_beep_prefs"
    private const val KEY_ENABLED = "beep_enabled"
    private const val KEY_PRESET = "beep_preset"
    private const val KEY_FREQ_HZ = "beep_freq_hz"
    private const val KEY_DURATION_MS = "beep_duration_ms"
    private const val KEY_REPEAT = "beep_repeat"
    private const val KEY_VOLUME = "beep_volume"

    data class BeepConfig(
        val enabled: Boolean = true,
        val preset: NotificationBeepPreset = NotificationBeepPreset.CLASSIC_BEEP,
        val freqHz: Int = 880,
        val durationMs: Int = 280,
        val repeat: Int = 1,
        val volumePercent: Int = 80
    )

    fun cacheSettings(context: Context, settings: PlatformSettings) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putBoolean(KEY_ENABLED, settings.notificationBeepEnabled)
                .putString(KEY_PRESET, settings.notificationBeepPreset)
                .putInt(KEY_FREQ_HZ, settings.notificationBeepFreqHz.toInt().coerceIn(220, 2400))
                .putInt(KEY_DURATION_MS, settings.notificationBeepDurationMs.toInt().coerceIn(80, 1500))
                .putInt(KEY_REPEAT, 1)
                .putInt(KEY_VOLUME, settings.notificationBeepVolume.toInt().coerceIn(10, 100))
                .apply()
        }
    }

    private fun loadCachedConfig(context: Context): BeepConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val preset = NotificationBeepPreset.fromRaw(prefs.getString(KEY_PRESET, NotificationBeepPreset.CLASSIC_BEEP.name))
        return BeepConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            preset = preset,
            freqHz = prefs.getInt(KEY_FREQ_HZ, preset.defaultFreqHz.toInt()).coerceIn(220, 2400),
            durationMs = prefs.getInt(KEY_DURATION_MS, preset.defaultDurationMs.toInt()).coerceIn(80, 1500),
            repeat = 1,
            volumePercent = prefs.getInt(KEY_VOLUME, 80).coerceIn(10, 100)
        )
    }

    fun playJobAssignedAlert(context: Context) {
        val cfg = loadCachedConfig(context)
        if (!cfg.enabled) return
        playSynthesizedBeep(cfg)
    }

    fun playCustomerMilestoneChime(context: Context) {
        val cfg = loadCachedConfig(context)
        if (!cfg.enabled) return
        playSynthesizedBeep(cfg)
    }

    fun playNotificationBeep(context: Context, settings: PlatformSettings? = null) {
        val cfg = if (settings != null) {
            val preset = NotificationBeepPreset.fromRaw(settings.notificationBeepPreset)
            BeepConfig(
                enabled = settings.notificationBeepEnabled,
                preset = preset,
                freqHz = settings.notificationBeepFreqHz.toInt().coerceIn(220, 2400),
                durationMs = settings.notificationBeepDurationMs.toInt().coerceIn(80, 1500),
                repeat = 1,
                volumePercent = settings.notificationBeepVolume.toInt().coerceIn(10, 100)
            )
        } else {
            loadCachedConfig(context)
        }
        if (!cfg.enabled) return
        playSynthesizedBeep(cfg)
    }

    fun testBeep(
        preset: NotificationBeepPreset,
        freqHz: Int,
        durationMs: Int,
        repeat: Int = 1,
        volumePercent: Int
    ) {
        playSynthesizedBeep(
            BeepConfig(
                enabled = true,
                preset = preset,
                freqHz = freqHz.coerceIn(220, 2400),
                durationMs = durationMs.coerceIn(80, 1500),
                repeat = 1,
                volumePercent = volumePercent.coerceIn(10, 100)
            )
        )
    }

    private fun playSynthesizedBeep(config: BeepConfig) {
        thread(start = true, isDaemon = true, name = "WiFastBeepThread") {
            runCatching {
                val sampleRate = 22050
                val toneSamples = ((config.durationMs / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
                val pcm = ShortArray(toneSamples)
                val amplitude = (config.volumePercent / 100.0) * Short.MAX_VALUE * 0.65
                val freq = config.freqHz.toDouble()

                // Strictly single non-repeating tone (once only)
                for (i in 0 until toneSamples) {
                    val fadeIn = (i / (sampleRate * 0.012)).coerceAtMost(1.0)
                    val fadeOut = ((toneSamples - 1 - i) / (sampleRate * 0.02)).coerceAtMost(1.0)
                    val envelope = minOf(fadeIn, fadeOut)
                    val wave = sin(2.0 * PI * freq * i / sampleRate)
                    pcm[i] = (wave * amplitude * envelope).toInt().toShort()
                }

                val bufferBytes = pcm.size * 2
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val track = AudioTrack.Builder()
                    .setAudioAttributes(audioAttrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                val sleepMs = config.durationMs + 180L
                Thread.sleep(sleepMs)
                track.stop()
                track.release()
            }.onFailure { err ->
                Log.d("WiFastSound", "Synthesized beep skipped: ${err.message}")
            }
        }
    }
}

object NotificationHelper {
    const val CHANNEL_LIVE_TRACKING = "wifast_live_updates"
    const val CHANNEL_TECH_ALERTS = "wifast_tech_alerts"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val trackingChannel = NotificationChannel(
                CHANNEL_LIVE_TRACKING,
                "WiFast Live Status & Orders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time notifications when technicians are on the way, near location, or arrived."
                enableVibration(true)
                setSound(defaultSound, audioAttrs)
            }

            val techChannel = NotificationChannel(
                CHANNEL_TECH_ALERTS,
                "WiFast Technician Job Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Audible alerts for newly assigned repair jobs and deliveries."
                enableVibration(true)
                setSound(defaultSound, audioAttrs)
            }

            manager.createNotificationChannel(trackingChannel)
            manager.createNotificationChannel(techChannel)
        }
    }

    fun showPushNotification(
        context: Context,
        title: String,
        body: String,
        eventType: String = "",
        relatedId: String = "",
        isTechJobAlert: Boolean = false
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("wifast_event_type", eventType)
                putExtra("wifast_related_id", relatedId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                (relatedId.hashCode() and 0x7FFF),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val channelId = if (isTechJobAlert) CHANNEL_TECH_ALERTS else CHANNEL_LIVE_TRACKING
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title.ifBlank { "WiFast Repair Hub" })
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            val notifId = (eventType + relatedId + title).hashCode()
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }.onFailure { err ->
            Log.d("WiFastPush", "Notification display skipped: ${err.message}")
        }
    }
}

class WiFastFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        runCatching {
            val user = FirebaseAuth.getInstance().currentUser ?: return
            val dbId = applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            db.collection("user_fcm_tokens").document(user.uid).set(
                mapOf(
                    "uid" to user.uid,
                    "token" to token,
                    "platform" to "ANDROID",
                    "role" to "CUSTOMER",
                    "updatedAt" to Timestamp.now()
                ),
                SetOptions.merge()
            )
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title
            ?: message.data["title"]
            ?: "WiFast Repair Hub"
        val body = message.notification?.body
            ?: message.data["body"]
            ?: "You have a live repair or delivery update."
        val eventType = message.data["eventType"].orEmpty()
        val relatedId = message.data["relatedId"].orEmpty()
        val fcmKey = message.messageId?.takeIf { it.isNotBlank() }?.let { "fcm_id_$it" }
            ?: "fcm_${eventType}_${relatedId}_${title}_${body}".take(120)
        if (!NotifiedEventStore.markOnceIfNew(applicationContext, fcmKey)) {
            return
        }
        val isTechAlert = eventType in setOf(
            "TECH_JOB_ASSIGNED",
            "TECH_DELIVERY_ASSIGNED",
            "NEW_JOB_OPEN",
            "AFFILIATE_PAYOUT_REQUEST"
        )

        NotificationHelper.showPushNotification(
            context = applicationContext,
            title = title,
            body = body,
            eventType = eventType,
            relatedId = relatedId,
            isTechJobAlert = isTechAlert
        )
        SoundAlertPlayer.playNotificationBeep(applicationContext)
    }
}
