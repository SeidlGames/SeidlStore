package eu.seidl.store.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * One app in the catalogue (catalog/apps.json, written by tool/publish.py). [summary] and
 * [changelog] are keyed by language ("en", "de"); [text] picks the UI language with English as
 * the fallback.
 */
data class CatalogApp(
    val id: String,
    val packageName: String,
    val name: String,
    val summary: Map<String, String>,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val size: Long,
    val sha256: String,
    val url: String,
    val released: String,
    val changelog: Map<String, String>,
    val icon: String?,
) {
    fun summary(language: String): String = text(summary, language)

    fun changelog(language: String): String = text(changelog, language)

    private fun text(map: Map<String, String>, language: String): String =
        map[language] ?: map["en"] ?: map.values.firstOrNull() ?: ""
}

/** The whole catalogue. [signer] is the SHA-256 of the Seidl signing certificate (hex, no colons). */
data class Catalog(
    val schema: Int,
    val updated: String,
    val signer: String?,
    val apps: List<CatalogApp>,
) {
    fun find(packageName: String): CatalogApp? = apps.firstOrNull { it.packageName == packageName }

    companion object {
        const val SCHEMA = 1

        private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

        val EMPTY = Catalog(SCHEMA, "", null, emptyList())

        /** Parses apps.json. Throws (org.json or [IllegalArgumentException]) when it is not a catalogue. */
        fun parse(json: String): Catalog {
            val root = JSONObject(json)
            val schema = root.optInt("schema", 0)
            require(schema == SCHEMA) { "Unknown catalogue schema $schema" }
            val apps = root.optJSONArray("apps") ?: JSONArray()
            return Catalog(
                schema = schema,
                updated = root.optString("updated", ""),
                signer = root.optString("signer", "").lowercase().ifEmpty { null },
                // One entry per package: the list is keyed by it, and a second one would crash the
                // screen at every start for as long as that catalogue is the cached one.
                apps = List(apps.length()) { app(apps.getJSONObject(it)) }.distinctBy { it.packageName },
            )
        }

        private fun app(o: JSONObject): CatalogApp = CatalogApp(
            id = o.getString("id"),
            // It becomes part of a file name (Downloader), so it has to be a package name.
            packageName = o.getString("package").also { require(PACKAGE.matches(it)) { "Not a package name" } },
            name = o.getString("name"),
            summary = texts(o.optJSONObject("summary")),
            versionName = o.getString("versionName"),
            versionCode = o.getLong("versionCode"),
            minSdk = o.optInt("minSdk", 0),
            size = o.optLong("size", 0),
            sha256 = o.getString("sha256").lowercase(),
            url = o.getString("url"),
            released = o.optString("released", ""),
            changelog = texts(o.optJSONObject("changelog")),
            icon = o.optString("icon", "").ifEmpty { null },
        )

        private fun texts(o: JSONObject?): Map<String, String> {
            if (o == null) return emptyMap()
            val out = LinkedHashMap<String, String>()
            for (key in o.keys()) out[key] = o.getString(key)
            return out
        }
    }
}
