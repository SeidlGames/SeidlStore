package eu.seidl.store

import com.google.common.truth.Truth.assertThat
import eu.seidl.store.data.Catalog
import org.junit.Assert.assertThrows
import org.junit.Test

class CatalogTest {
    private val json = """
        {
          "schema": 1,
          "updated": "2026-12-13T12:00:00Z",
          "signer": "AB12CD",
          "apps": [
            {
              "id": "habits",
              "package": "eu.seidl.habits",
              "name": "Seidl Habits",
              "summary": {"en": "Habits.", "de": "Gewohnheiten."},
              "versionName": "1.2.0",
              "versionCode": 12,
              "minSdk": 33,
              "size": 4202606,
              "sha256": "0F0E",
              "url": "https://github.com/SeidlGames/SeidlStore/releases/download/habits-v1.2.0/SeidlHabits-1.2.0-12.apk",
              "released": "2026-12-13",
              "changelog": {"en": "Two panes."}
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parsesEveryField() {
        val catalog = Catalog.parse(json)
        assertThat(catalog.schema).isEqualTo(1)
        assertThat(catalog.signer).isEqualTo("ab12cd")
        val app = catalog.apps.single()
        assertThat(app.packageName).isEqualTo("eu.seidl.habits")
        assertThat(app.versionCode).isEqualTo(12L)
        assertThat(app.sha256).isEqualTo("0f0e")
        assertThat(app.summary("de")).isEqualTo("Gewohnheiten.")
        assertThat(app.summary("fr")).isEqualTo("Habits.")
        assertThat(app.changelog("de")).isEqualTo("Two panes.")
        assertThat(app.icon).isNull()
        assertThat(catalog.find("eu.seidl.habits")).isSameInstanceAs(app)
        assertThat(catalog.find("eu.seidl.none")).isNull()
    }

    @Test
    fun emptyCatalogueIsFine() {
        val catalog = Catalog.parse("""{"schema": 1, "apps": []}""")
        assertThat(catalog.apps).isEmpty()
        assertThat(catalog.signer).isNull()
    }

    @Test
    fun refusesAnotherSchema() {
        assertThrows(IllegalArgumentException::class.java) { Catalog.parse("""{"schema": 2, "apps": []}""") }
    }

    @Test
    fun refusesAnAppWithoutUrl() {
        val broken = json.replace(""""url": """, """"link": """)
        assertThrows(org.json.JSONException::class.java) { Catalog.parse(broken) }
    }

    @Test
    fun aPackageListedTwiceCountsOnce() {
        val entry = json.substringAfter("\"apps\": [").substringBeforeLast("]")
        val catalog = Catalog.parse("""{"schema": 1, "apps": [$entry, $entry]}""")
        assertThat(catalog.apps).hasSize(1)
    }

    @Test
    fun refusesAPackageThatIsAPath() {
        val broken = json.replace("\"eu.seidl.habits\"", "\"../../files/x\"")
        assertThrows(IllegalArgumentException::class.java) { Catalog.parse(broken) }
    }
}
