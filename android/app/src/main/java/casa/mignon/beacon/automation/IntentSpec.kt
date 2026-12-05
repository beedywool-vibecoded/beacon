package casa.mignon.beacon.automation

// A custom intent as a step describes it (web/src/components/steps/WebFields.vue), checked and
// typed here without android.* so JVM tests can cover it; ActionsAndroid turns it into an Intent.

data class TypedExtra(val key: String, val type: String, val value: Any)

data class IntentSpec(
    /** "activity", "broadcast" or "service" */
    val target: String,
    val action: String?,
    val data: String?,
    val mime: String?,
    val pkg: String?,
    /** package and class, the class made absolute (".Main" → "com.x.Main") */
    val component: Pair<String, String>?,
    val categories: List<String>,
    val extras: List<TypedExtra>,
) {
    companion object {
        /** From a step, its text fields already filled with values. Throws with a people message when wrong. */
        fun from(s: Step, fill: (String) -> String): IntentSpec {
            val comp = fill(s.str("component")).trim().takeIf { it.isNotEmpty() }?.let { parseComponent(it) }
            val extras = s.objects("extras").mapNotNull { e ->
                val k = e.optString("key").trim()
                if (k.isEmpty()) null else TypedExtra(k, e.optString("type", "string"), typed(e.optString("type", "string"), fill(e.optString("value"))))
            }
            val spec = IntentSpec(
                target = s.str("target", "activity").ifEmpty { "activity" },
                action = fill(s.str("action")).trim().ifEmpty { null },
                data = fill(s.str("data")).trim().ifEmpty { null },
                mime = s.str("mime").trim().ifEmpty { null },
                pkg = s.str("package").trim().ifEmpty { null },
                component = comp,
                categories = s.strings("categories").map { it.trim() }.filter { it.isNotEmpty() },
                extras = extras,
            )
            if (spec.action == null && spec.component == null && spec.data == null) throw IllegalArgumentException("Give an action or a component.")
            if (spec.target == "service" && spec.component == null && spec.pkg == null) throw IllegalArgumentException("A service needs its package.")
            return spec
        }

        fun parseComponent(c: String): Pair<String, String> {
            val slash = c.indexOf('/')
            if (slash <= 0 || slash == c.lastIndex) throw IllegalArgumentException("A component looks like com.app/.Activity.")
            val pkg = c.substring(0, slash)
            val cls = c.substring(slash + 1)
            return pkg to if (cls.startsWith(".")) pkg + cls else cls
        }

        fun typed(type: String, v: String): Any = when (type) {
            "int" -> v.trim().toIntOrNull() ?: throw IllegalArgumentException("$v is not a whole number.")
            "long" -> v.trim().toLongOrNull() ?: throw IllegalArgumentException("$v is not a number.")
            "float" -> v.trim().replace(',', '.').toFloatOrNull() ?: throw IllegalArgumentException("$v is not a number.")
            "bool" -> v.trim().lowercase() in setOf("true", "yes", "1", "on")
            else -> v
        }
    }
}
