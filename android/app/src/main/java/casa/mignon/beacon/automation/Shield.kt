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
    /** Since Shield 0.2.0: one of Shield's modes on, off or flipped; and the list of modes (an ordered broadcast) */
    const val ACTION_MODE = "casa.mignon.shield.action.MODE"
    const val ACTION_LIST_MODES = "casa.mignon.shield.action.LIST_MODES"
    const val EXTRA_MODE = "casa.mignon.shield.extra.MODE"
    const val EXTRA_STATE = "casa.mignon.shield.extra.STATE"

    fun intent(on: Boolean, source: String): Intent = Intent(ACTION)
        .setPackage(PACKAGE)
        .putExtra(EXTRA_ENABLED, on)
        .putExtra(EXTRA_SOURCE, source)
        .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)

    /** [mode]: the mode's id (or its name, case ignored); [state]: "on", "off" or "toggle" */
    fun mode(mode: String, state: String, source: String): Intent = Intent(ACTION_MODE)
        .setPackage(PACKAGE)
        .putExtra(EXTRA_MODE, mode)
        .putExtra(EXTRA_STATE, if (state == "off" || state == "toggle") state else "on")
        .putExtra(EXTRA_SOURCE, source)
        .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)

    fun listModes(source: String): Intent = Intent(ACTION_LIST_MODES)
        .setPackage(PACKAGE)
        .putExtra(EXTRA_SOURCE, source)
        .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)

    fun pause(minutes: Int, source: String): Intent = Intent(ACTION_PAUSE)
        .setPackage(PACKAGE)
        .putExtra(EXTRA_MINUTES, minutes.coerceIn(1, 240))
        .putExtra(EXTRA_SOURCE, source)
        .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
}
