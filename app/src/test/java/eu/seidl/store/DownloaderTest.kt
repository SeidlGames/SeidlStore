package eu.seidl.store

import com.google.common.truth.Truth.assertThat
import com.sun.net.httpserver.HttpServer
import eu.seidl.store.data.CatalogApp
import eu.seidl.store.data.Downloader
import eu.seidl.store.install.Installer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress

class DownloaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bytes = ByteArray(300_000) { (it * 31).toByte() }
    private lateinit var server: HttpServer
    private lateinit var dir: File
    private lateinit var downloader: Downloader

    @Before
    fun start() {
        dir = folder.newFolder("apk")
        downloader = Downloader(dir)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/app.apk") { it.sendResponseHeaders(200, bytes.size.toLong()); it.responseBody.use { out -> out.write(bytes) } }
        // Announces the whole file and breaks off in the middle.
        server.createContext("/cut.apk") { it.sendResponseHeaders(200, bytes.size.toLong()); it.responseBody.write(bytes, 0, 100_000); it.close() }
        server.start()
    }

    @After
    fun stop() = server.stop(0)

    private fun app(path: String = "app.apk", sha256: String = Installer.sha256(bytes), size: Long = bytes.size.toLong(), pkg: String = "eu.seidl.habits") =
        CatalogApp("habits", pkg, "Seidl Habits", emptyMap(), "1.1.0", 2, 33, size, sha256, "http://127.0.0.1:${server.address.port}/$path", "", emptyMap(), null)

    @Test
    fun `a good download is kept under its name`() = runBlocking<Unit> {
        val file = downloader.download(app()) {}
        assertThat(file.readBytes()).isEqualTo(bytes)
        assertThat(dir.list()).asList().containsExactly("eu.seidl.habits-2.apk")
    }

    @Test
    fun `a swapped file is refused and leaves nothing`() {
        assertThrows(Downloader.ChecksumMismatch::class.java) { runBlocking { downloader.download(app(sha256 = "00")) {} } }
        assertThat(dir.list()).isEmpty()
    }

    @Test
    fun `a file larger than announced is refused before it is all here`() {
        var last = 0f
        assertThrows(Downloader.ChecksumMismatch::class.java) { runBlocking { downloader.download(app(size = 100_000)) { last = it } } }
        assertThat(last).isLessThan(0.5f)
        assertThat(dir.list()).isEmpty()
    }

    @Test
    fun `an interrupted download leaves nothing behind`() {
        assertThrows(IOException::class.java) { runBlocking { downloader.download(app("cut.apk")) {} } }
        assertThat(dir.list()).isEmpty()
    }

    @Test
    fun `a refresh leaves a running download alone`() = runBlocking<Unit> {
        var cleaned = false
        val file = downloader.download(app()) {
            if (!cleaned) downloader.cleanup(wanted = listOf(app()), busy = setOf("eu.seidl.habits")).also { cleaned = true }
        }
        assertThat(cleaned).isTrue()
        assertThat(file.readBytes()).isEqualTo(bytes)
    }

    @Test
    fun `an installed app's download goes`() {
        listOf("eu.seidl.habits-2.apk", "eu.seidl.clock-2.apk").forEach { File(dir, it).writeText("x") }
        downloader.discard("eu.seidl.habits")
        assertThat(dir.list()).asList().containsExactly("eu.seidl.clock-2.apk")
    }

    @Test
    fun `cleanup keeps only what is still to be installed`() {
        listOf("eu.seidl.habits-2.apk", "eu.seidl.habits-1.apk", "eu.seidl.clock-2.apk", "eu.seidl.games-3.apk.part").forEach { File(dir, it).writeText("x") }
        downloader.cleanup(wanted = listOf(app()), busy = emptySet())
        assertThat(dir.list()).asList().containsExactly("eu.seidl.habits-2.apk")
    }
}
