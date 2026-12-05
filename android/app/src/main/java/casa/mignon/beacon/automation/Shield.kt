package casa.mignon.beacon.automation

import android.content.Intent

/** The contract with Shield (docs/shield-intent.md). */
object Shield {
    const val PACKAGE = "casa.mignon.shield"
    const val ACTION = "casa.mignon.shield.action.SET_ENABLED"
    /** Since Beacon 0.2.0: Shield off for a few minutes, then back on by itself (Shield's side keeps the time) */
    const val ACTION_PAUSE = "casa.mignon.shield.action.PAUSE"
    const val PERMISSION = "casa.mignon.shield.permission.CONTROL"
    const val EXTRA_ENABLED = "casa.mignon.shield.extra.ENABLED"
    const val EXTRA_MINUTES = "casa.mignon.shield.extra.MINUTES"
    const val EXTRA_SOURCE = "casa.mignon.shield.extra.SOURCE"

    fun intent(on: Boolean, source: String): Intent = Intent(ACTION)
        .setPackage(PACKAGE)
        .putExtra(EXTRA_ENABLED, on)
        .putExtra(EXTRA_SOURCE, source)
        .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)

    fun pause(minutes: Int, source: String): Intent = Intent(ACTION_PAUSE)
        .setPackage(PACKAGE)
        .putExtra(EXTRA_MINUTES, minutes.coerceIn(1, 240))
        .putExtra(EXTRA_SOURCE, source)
        .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
}
