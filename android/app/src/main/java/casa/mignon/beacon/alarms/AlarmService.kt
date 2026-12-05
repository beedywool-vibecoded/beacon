package casa.mignon.beacon.alarms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import casa.mignon.beacon.ui.Notifier

/**
 * An alarm ringing: the only service Beacon has, and it lives only while an alarm rings. Started by
 * the alarm clock ([AlarmReceiver]), it shows the ringing notification (its full-screen intent opens
 * [AlarmActivity] over the lock screen and turns the screen on), plays the alarm's sound as an alarm
 * (USAGE_ALARM, from quiet to full in about a minute), vibrates if asked, and stops the moment the
 * alarm is stopped (its tag, the code, the Stop after 10 minutes) or snoozed. After an hour with
 * nobody there it goes quiet by itself.
 *
 * Foreground type: systemExempted (Android 14+: allowed to apps that may set exact alarms, for an
 * alarm that rings), mediaPlayback when "Alarms on time" isn't allowed or before Android 14.
 */
class AlarmService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var focus: AudioFocusRequest? = null
    private var ringing: Ringing? = null

    private val tick = object : Runnable {
        override fun run() {
            val r = ringing ?: return
            val now = System.currentTimeMillis()
            runCatching { player?.setVolume(AlarmPlan.rampVolume(now - r.since), AlarmPlan.rampVolume(now - r.since)) }
            if (AlarmPlan.rungFor(r, now) >= AlarmPlan.MAX_RING_MS) return finishRinging(timedOut = true)
            main.postDelayed(this, if (now - r.since < AlarmPlan.RAMP_MS) 500L else 5000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> start(intent)
            ACTION_SNOOZE -> snooze()
            ACTION_STOP -> finishRinging(timedOut = false)
            // Restarted by Android after its process died: ring on if an alarm was ringing
            else -> Alarms.state(this).ringing?.let { resume(it) } ?: stopSelf()
        }
        return START_REDELIVER_INTENT
    }

    private fun start(intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        val slot = intent.getLongExtra(EXTRA_SLOT, 0)
        val fromSnooze = intent.getBooleanExtra(EXTRA_SNOOZE, false)
        val now = System.currentTimeMillis()
        val st = Alarms.state(this)
        val current = st.ringing
        // Already ringing for this one (the intent came again): go on
        if (current != null && current.id == id && current.slot == slot) return resume(current)
        val alarm = Alarms.find(this, id)
        if (current != null || alarm == null) {
            // Another alarm rings already, or this one is gone: this time counts as rung, nothing else
            Alarms.update(this) { it.copy(rang = it.rang + (id to slot)) }
            Alarms.sync(this)
            if (current != null) foreground(current) else stopSelf()
            return
        }
        val r = if (fromSnooze && st.snooze?.id == id) AlarmPlan.ringAgain(st.snooze, now, AlarmPlan.newCode())
        else Ringing(id, slot, now, 0, snoozed = false, code = AlarmPlan.newCode())
        Alarms.update(this) { it.copy(ringing = r, snooze = null, rang = it.rang + (id to slot)) }
        // The next alarm (not this one again) is armed while this one rings
        Alarms.sync(this)
        resume(r)
    }

    private fun resume(r: Ringing) {
        val alarm = Alarms.find(this, r.id)
        foreground(r)
        if (ringing == null) {
            ringing = r
            play(alarm)
            if (alarm?.vibrate != false) vibrate()
        } else ringing = r
        main.removeCallbacks(tick)
        main.post(tick)
        changed()
    }

    private fun foreground(r: Ringing) {
        val n = notification(r)
        if (Build.VERSION.SDK_INT >= 34) {
            val type = if (Alarms.canExact(this)) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            startForeground(NOTIFICATION_ID, n, type)
        } else if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
    }

    private fun notification(r: Ringing): Notification {
        channel(this)
        val alarm = Alarms.find(this, r.id)
        val screen = PendingIntent.getActivity(
            this, 0, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(Notifier.smallIcon(this, "alarm"))
            .setContentTitle(alarm?.name?.ifEmpty { null } ?: "Alarm")
            .setContentText(scanLine(alarm))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setWhen(r.slot)
            .setShowWhen(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
        if (AlarmPlan.canSnooze(r)) {
            val sn = PendingIntent.getService(this, 1, Intent(this, AlarmService::class.java).setAction(ACTION_SNOOZE), PendingIntent.FLAG_IMMUTABLE)
            b.addAction(Notification.Action.Builder(null as Icon?, "Snooze 10 min", sn).build())
        }
        return b.build().apply { flags = flags or Notification.FLAG_NO_CLEAR }
    }

    private fun play(alarm: Alarm?) {
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val am = getSystemService(AudioManager::class.java)
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).build().also { am.requestAudioFocus(it) }
        val chosen = alarm?.sound?.takeIf { it.isNotEmpty() }?.let(Uri::parse)
        val fallbacks = listOfNotNull(
            chosen,
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            Settings.System.DEFAULT_ALARM_ALERT_URI,
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (uri in fallbacks) {
            val p = MediaPlayer()
            try {
                p.setAudioAttributes(attrs)
                p.setDataSource(this, uri)
                p.isLooping = true
                p.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
                p.setVolume(AlarmPlan.rampVolume(0), AlarmPlan.rampVolume(0))
                p.prepare()
                p.start()
                player = p
                return
            } catch (e: Exception) {
                p.release()
            }
        }
    }

    private fun vibrate() {
        val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        if (v == null || !v.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 800, 700), 0)
        if (Build.VERSION.SDK_INT >= 33) v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        vibrator = v
    }

    private fun quiet() {
        main.removeCallbacks(tick)
        runCatching { player?.stop() }
        player?.release()
        player = null
        vibrator?.cancel()
        vibrator = null
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun snooze() {
        val r = Alarms.state(this).ringing ?: return finishRinging(timedOut = false)
        val s = AlarmPlan.snooze(r, System.currentTimeMillis()) ?: return
        Alarms.update(this) { it.copy(ringing = null, snooze = s) }
        end()
    }

    private fun finishRinging(timedOut: Boolean) {
        val r = Alarms.state(this).ringing
        Alarms.update(this) { it.copy(ringing = null, snooze = if (it.snooze?.id == r?.id) null else it.snooze) }
        if (timedOut && r != null) Notifier.alarmTimedOut(this, Alarms.find(this, r.id)?.name.orEmpty())
        end()
    }

    private fun end() {
        quiet()
        ringing = null
        Alarms.sync(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        changed()
    }

    override fun onDestroy() {
        quiet()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "alarms"
        private const val NOTIFICATION_ID = 7100
        private const val ACTION_RING = "casa.mignon.beacon.alarm.RING"
        private const val ACTION_SNOOZE = "casa.mignon.beacon.alarm.SNOOZE"
        private const val ACTION_STOP = "casa.mignon.beacon.alarm.STOP"
        private const val EXTRA_ID = "id"
        private const val EXTRA_SLOT = "slot"
        private const val EXTRA_SNOOZE = "snooze"

        /** The ringing screen listens: the alarm stopped or snoozed somewhere else (a tag, the notification) */
        @Volatile var onChange: (() -> Unit)? = null

        private fun changed() {
            Handler(Looper.getMainLooper()).post { onChange?.invoke() }
        }

        fun channel(c: Context) {
            val ch = NotificationChannel(CHANNEL, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }

        fun scanLine(a: Alarm?): String = "Scan ${a?.tagName?.ifEmpty { null } ?: "your tag"} to stop."

        fun ring(c: Context, next: Next) {
            val i = Intent(c, AlarmService::class.java).setAction(ACTION_RING)
                .putExtra(EXTRA_ID, next.id).putExtra(EXTRA_SLOT, next.slot).putExtra(EXTRA_SNOOZE, next.snooze)
            try {
                c.startForegroundService(i)
            } catch (e: Exception) {
                // Android refused the service (rare: no exemption at that moment): the time counts as rung
                Alarms.update(c) { it.copy(rang = it.rang + (next.id to next.slot)) }
                Alarms.sync(c)
            }
        }

        fun snooze(c: Context) = send(c, ACTION_SNOOZE)
        fun stop(c: Context) = send(c, ACTION_STOP)

        private fun send(c: Context, action: String) {
            runCatching { c.startService(Intent(c, AlarmService::class.java).setAction(action)) }
        }

        /** An alarm rings and this tag is the one that stops it */
        fun tagStops(c: Context, uid: String): Boolean {
            val r = Alarms.state(c).ringing ?: return false
            val a = Alarms.find(c, r.id) ?: return false
            return AlarmPlan.sameTag(a.tagUid, uid)
        }
    }
}
