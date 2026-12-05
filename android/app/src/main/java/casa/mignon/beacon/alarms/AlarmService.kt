package casa.mignon.beacon.alarms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.KeyguardManager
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
 * Foreground type: mediaPlayback (Android 17 mutes background alarm sound from a systemExempted
 * service). Started from the alarm clock, which lets a background app start it when exact alarms are
 * allowed; refused otherwise, the ringing notification rings on its own channel instead (fallback).
 */
class AlarmService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var focus: AudioFocusRequest? = null
    private var ringing: Ringing? = null
    private var alarm: Alarm? = null

    private val tick = object : Runnable {
        override fun run() {
            val r = ringing ?: return
            val now = System.currentTimeMillis()
            val a = alarm
            val v = if (a != null) AlarmPlan.rampVolume(now - r.since, a) else 1f
            runCatching { player?.setVolume(v, v) }
            if (AlarmPlan.rungFor(r, now) >= AlarmPlan.MAX_RING_MS) return finishRinging(timedOut = true)
            main.postDelayed(this, if (a != null && AlarmPlan.rising(now - r.since, a)) 250L else 5000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SNOOZE -> snooze()
            ACTION_STOP -> finishRinging(timedOut = false)
            // RING (the alarm clock, or the ringing screen in front), or a restart by Android after its
            // process died: ring what the state says rings, or go
            else -> Alarms.state(this).ringing?.let { resume(it) } ?: quit()
        }
        return START_REDELIVER_INTENT
    }

    private fun resume(r: Ringing) {
        val alarm = Alarms.find(this, r.id)
        this.alarm = alarm
        if (ringing == null) {
            // The ringing screen opened at once over a phone in use: the notification needs no pop-up
            if (takeOver(this) && unlockedInUse(this)) shown = true
            foreground(r)
            ringing = r
            raiseVolume(this)
            // No sound could be played at all: the ringing channel's sound, over and over, instead
            if (!play(alarm)) fallback(this, r)
            if (alarm?.vibrate != false) vibrate()
        } else {
            foreground(r)
            ringing = r
        }
        main.removeCallbacks(tick)
        main.post(tick)
        changed()
    }

    /** Asked to start with nothing ringing: a foreground service must still go foreground first */
    private fun quit() {
        runCatching { foreground(Ringing("", 0, System.currentTimeMillis(), 0, true, "")) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun foreground(r: Ringing) {
        val n = notification(r)
        // The fallback notification (its own channel's sound) gives way to this one, silent: the player
        // rings. Not when the player itself failed (the fallback is then the sound).
        if (player != null || ringing == null) getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        // mediaPlayback, not systemExempted: Android 17's audio hardening mutes the alarm's sound in the
        // background unless a mediaPlayback service (or a visible activity) plays it
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
    }

    /**
     * The ringing notification. Android wants one while the service runs; while the ringing screen
     * shows (or has shown) it waits in the shade on a quiet channel, never over the screen. Before
     * that, the loud channel and the full-screen intent wake the phone and open the screen.
     */
    private fun notification(r: Ringing): Notification {
        channel(this)
        val alarm = Alarms.find(this, r.id)
        val screen = screenIntent(this)
        val b = Notification.Builder(this, if (shown) QUIET_CHANNEL else CHANNEL)
            .setSmallIcon(Notifier.smallIcon(this, "alarm"))
            .setContentTitle(alarm?.name?.ifEmpty { null } ?: "Alarm")
            .setContentText(scanLine(alarm))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setWhen(r.slot)
            .setShowWhen(true)
            .setContentIntent(screen)
        if (!shown) b.setFullScreenIntent(screen, true)
        if (AlarmPlan.canSnooze(r)) {
            val sn = PendingIntent.getService(this, 1, Intent(this, AlarmService::class.java).setAction(ACTION_SNOOZE), PendingIntent.FLAG_IMMUTABLE)
            b.addAction(Notification.Action.Builder(null as Icon?, "Snooze 10 min", sn).build())
        }
        return b.build().apply { flags = flags or Notification.FLAG_NO_CLEAR }
    }

    private fun play(alarm: Alarm?): Boolean {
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
                val v = if (alarm != null) AlarmPlan.rampVolume(0, alarm) else 1f
                p.setVolume(v, v)
                p.prepare()
                p.start()
                player = p
                return true
            } catch (e: Exception) {
                p.release()
            }
        }
        return false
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
        restoreVolume(this)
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
        shown = false
        Alarms.sync(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        changed()
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        instance = this
    }

    override fun onDestroy() {
        running = false
        instance = null
        quiet()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "alarms"
        private const val NOTIFICATION_ID = 7100
        /** Rings without the service (Android refused to start it): sound and vibration on the channel */
        const val FALLBACK_CHANNEL = "alarms_ring"
        /** The ringing notification once the ringing screen has shown: in the shade only, no pop-up */
        const val QUIET_CHANNEL = "alarms_quiet"
        private const val VOLUME_PREFS = "beacon.alarmVolume"
        private const val ACTION_RING = "casa.mignon.beacon.alarm.RING"
        private const val ACTION_SNOOZE = "casa.mignon.beacon.alarm.SNOOZE"
        private const val ACTION_STOP = "casa.mignon.beacon.alarm.STOP"

        /** The service is up (the ringing screen starts it when it isn't) */
        @Volatile var running = false

        /** The ringing screen listens: the alarm stopped or snoozed somewhere else (a tag, the notification) */
        @Volatile var onChange: (() -> Unit)? = null

        @Volatile private var instance: AlarmService? = null
        /** The ringing screen has shown for this ringing: the notification stays quiet */
        @Volatile private var shown = false

        /** The ringing screen is in front: the notification leaves the screen for the shade */
        fun screenShown() {
            if (shown) return
            shown = true
            val s = instance ?: return
            Handler(Looper.getMainLooper()).post { s.ringing?.let { runCatching { s.foreground(it) } } }
        }

        private fun unlockedInUse(c: Context): Boolean =
            c.getSystemService(PowerManager::class.java).isInteractive && !c.getSystemService(KeyguardManager::class.java).isKeyguardLocked

        /**
         * The alarm stream at its loudest while it rings (the alarm's own start and end volumes are
         * shares of it), the person's volume kept to put back after. Kept on disk: put back on
         * Beacon's next start even if it was force-stopped while ringing.
         */
        private fun raiseVolume(c: Context) {
            val am = c.getSystemService(AudioManager::class.java)
            val prefs = c.getSharedPreferences(VOLUME_PREFS, Context.MODE_PRIVATE)
            if (!prefs.contains("saved")) prefs.edit().putInt("saved", am.getStreamVolume(AudioManager.STREAM_ALARM)).commit()
            runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) }
        }

        fun restoreVolume(c: Context) {
            val prefs = c.getSharedPreferences(VOLUME_PREFS, Context.MODE_PRIVATE)
            if (!prefs.contains("saved")) return
            runCatching { c.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, prefs.getInt("saved", 0), 0) }
            prefs.edit().remove("saved").apply()
        }

        private fun changed() {
            Handler(Looper.getMainLooper()).post { onChange?.invoke() }
        }

        fun channel(c: Context) {
            val ch = NotificationChannel(CHANNEL, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(ch)
            nm.createNotificationChannel(
                NotificationChannel(QUIET_CHANNEL, "Alarm ringing (screen open)", NotificationManager.IMPORTANCE_LOW).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }

        fun scanLine(a: Alarm?): String = "Scan ${a?.tagName?.ifEmpty { null } ?: "your tag"} to stop."

        /**
         * Starts ringing [r] (already in the state). Android may refuse a foreground service started
         * from the background (no exact-alarm exemption: "Alarms on time" not allowed): then the
         * ringing notification is posted from here, its channel playing the phone's alarm sound over
         * and over, and its full-screen intent opens the ringing screen, which starts the service
         * (an activity in front may) and the alarm's own sound takes over.
         */
        fun ring(c: Context, r: Ringing) {
            if (start(c)) return
            takeOver(c)
            fallback(c, r)
        }

        /**
         * With "Show over other apps" allowed, the ringing screen opens at once, over whatever app is in
         * use (a full-screen notification only shows as a heads-up on an unlocked phone in use). This
         * permission lets an app start an activity from the background. Without it, nothing here.
         */
        fun takeOver(c: Context): Boolean {
            if (!Settings.canDrawOverlays(c)) return false
            return runCatching { c.startActivity(Intent(c, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)) }.isSuccess
        }

        /**
         * Beacon opened: true when an alarm rings and its ringing screen must come to the front (only
         * there does its tag stop it: Beacon's page has no reader on). A ringing left over with no
         * service (the alarm is gone, or it rang past the hour: Beacon was force-stopped) is cleared,
         * and so is a ringing notification left with nothing ringing.
         */
        fun recover(c: Context): Boolean {
            val r = Alarms.state(c).ringing
            if (running) return r != null
            // Not ringing: the person's alarm volume back if a ringing was cut short (force-stop)
            restoreVolume(c)
            if (r == null) {
                c.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
                return false
            }
            if (AlarmPlan.stale(r, Alarms.find(c, r.id) != null, System.currentTimeMillis())) {
                stop(c)
                return false
            }
            return true
        }

        /** The ringing screen, in front (from Beacon's page or the Alarms page's "Open the alarm") */
        fun open(c: Context) {
            runCatching { c.startActivity(Intent(c, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }

        /** The ringing screen is in front and the service isn't up: start it (allowed from an activity in front). */
        fun ensure(c: Context) {
            if (!running && Alarms.state(c).ringing != null) start(c)
        }

        private fun start(c: Context): Boolean = try {
            c.startForegroundService(Intent(c, AlarmService::class.java).setAction(ACTION_RING))
            true
        } catch (e: Exception) {
            // ForegroundServiceStartNotAllowedException (an IllegalStateException) on Android 12+
            false
        }

        fun fallback(c: Context, r: Ringing) {
            val a = Alarms.find(c, r.id)
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(FALLBACK_CHANNEL, "Alarms ringing", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(
                        Settings.System.DEFAULT_ALARM_ALERT_URI,
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                    )
                    enableVibration(a?.vibrate != false)
                    vibrationPattern = longArrayOf(0, 800, 700)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
            val screen = screenIntent(c)
            val n = Notification.Builder(c, FALLBACK_CHANNEL)
                .setSmallIcon(Notifier.smallIcon(c, "alarm"))
                .setContentTitle(a?.name?.ifEmpty { null } ?: "Alarm")
                .setContentText(scanLine(a))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setWhen(r.slot)
                .setShowWhen(true)
                .setContentIntent(screen)
                .setFullScreenIntent(screen, true)
                .build()
            // Insistent: the sound repeats until the ringing screen (and the service) takes over
            n.flags = n.flags or Notification.FLAG_NO_CLEAR or Notification.FLAG_INSISTENT
            runCatching { nm.notify(NOTIFICATION_ID, n) }
        }

        fun screenIntent(c: Context): PendingIntent = PendingIntent.getActivity(
            c, 0, Intent(c, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        fun snooze(c: Context) = send(c, ACTION_SNOOZE)
        fun stop(c: Context) = send(c, ACTION_STOP)

        private fun send(c: Context, action: String) {
            // The state first, at once: Beacon's page opened right after sees the alarm already stopped
            val now = System.currentTimeMillis()
            Alarms.update(c) { st ->
                val r = st.ringing ?: return@update st
                if (action == ACTION_SNOOZE) AlarmPlan.snooze(r, now)?.let { st.copy(ringing = null, snooze = it) } ?: st
                else st.copy(ringing = null, snooze = if (st.snooze?.id == r.id) null else st.snooze)
            }
            // The service goes quiet and ends (it finds nothing ringing any more)
            if (running && runCatching { c.startService(Intent(c, AlarmService::class.java).setAction(action)) }.isSuccess) return
            // No service (it was refused, or not started yet): the state and the notification are enough
            c.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
            Alarms.sync(c)
            changed()
        }

        /** An alarm rings and this tag is the one that stops it */
        fun tagStops(c: Context, uid: String): Boolean {
            val r = Alarms.state(c).ringing ?: return false
            val a = Alarms.find(c, r.id) ?: return false
            return AlarmPlan.sameTag(a.tagUid, uid)
        }
    }
}
