package studio.alans.shade

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

private const val OLD_SERVER = "http://192.168.0.100:8795"
private const val NEW_SERVER = "http://192.168.0.150:8795"

class Prefs(c: Context) {
    val p = c.getSharedPreferences("shade", Context.MODE_PRIVATE)

    init {
        // Private builds carry the server settings (secrets.properties); copy them in once.
        if (!p.getBoolean("baked", false)) {
            p.edit().putBoolean("baked", true)
                .putString("url", BuildConfig.SERVER_URL.ifBlank { NEW_SERVER })
                .putString("token", BuildConfig.SERVER_TOKEN).apply()
        }
        // The server moved to another PC in Dec 2026: carry an app that still has the old address over.
        if (p.getString("url", "")?.trim()?.trimEnd('/') == OLD_SERVER) p.edit().putString("url", NEW_SERVER).apply()
    }

    var url: String
        get() = (p.getString("url", "") ?: "").trim().trimEnd('/')
        set(v) = p.edit().putString("url", v.trim()).apply()
    var token: String
        get() = (p.getString("token", "") ?: "").trim()
        set(v) = p.edit().putString("token", v.trim()).apply()

    var lastSync: Long
        get() = p.getLong("last_sync", 0)
        set(v) = p.edit().putLong("last_sync", v).apply()
    var lastTry: Long
        get() = p.getLong("last_try", 0)
        set(v) = p.edit().putLong("last_try", v).apply()
    var syncNote: String
        get() = p.getString("sync_note", "") ?: ""
        set(v) = p.edit().putString("sync_note", v).apply()

    /** Pending suggestions from the server's last answer. */
    var suggestions: List<JSONObject>
        get() = JSONArray(p.getString("suggestions", "[]")).let { a -> List(a.length()) { a.getJSONObject(it) } }
        set(v) = p.edit().putString("suggestions", JSONArray(v).toString()).apply()

    /** Decisions not yet sent: [{id, decision}]. */
    @Synchronized
    fun queueDecision(id: Long, decision: String) {
        val a = JSONArray(p.getString("decisions", "[]"))
        a.put(JSONObject().put("id", id).put("decision", decision))
        p.edit().putString("decisions", a.toString()).apply()
        // Hide it from the list straight away.
        suggestions = suggestions.filter { it.optLong("id") != id }
    }

    fun decisions(): JSONArray = JSONArray(p.getString("decisions", "[]"))

    @Synchronized
    fun decisionsSent(ids: Set<Long>) {
        val a = decisions()
        val keep = JSONArray()
        for (i in 0 until a.length()) if (a.getJSONObject(i).optLong("id") !in ids) keep.put(a.getJSONObject(i))
        p.edit().putString("decisions", keep.toString()).apply()
    }

    /** Watched chats from the server: only these notifications' message text is kept (pkg to chat name). */
    var watch: List<Pair<String, String>>
        get() = JSONArray(p.getString("watch", "[]")).let { a ->
            List(a.length()) { a.getJSONObject(it).let { o -> o.optString("pkg") to o.optString("chat") } }
        }
        set(v) = p.edit().putString("watch", JSONArray(v.map { JSONObject().put("pkg", it.first).put("chat", it.second) }).toString()).apply()

    /** The watched chat this notification belongs to, if any. WhatsApp adds " (2 messages)" to the title. */
    fun watched(pkg: String, title: String?): String? {
        val name = title?.replace(Regex("""\s*\(\d+ (new )?messages?\)$"""), "")?.trim() ?: return null
        return watch.firstOrNull { it.first == pkg && it.second == name }?.second
    }

    fun notified(id: Long): Boolean = p.getStringSet("notified", emptySet())!!.contains(id.toString())
    fun markNotified(id: Long) {
        p.edit().putStringSet("notified", p.getStringSet("notified", emptySet())!! + id.toString()).apply()
    }
}
