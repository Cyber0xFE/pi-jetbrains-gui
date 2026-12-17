package dev.pi.jetbrains.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64

class LocalImageLoaderTest {
    @Test
    fun `loads a relative image against the project root`(@TempDir root: Path) {
        val file = root.resolve("前进四·Blender版").resolve("单管.png")
        Files.createDirectories(file.parent)
        Files.write(file, byteArrayOf(1, 2, 3))

        val dataUri = LocalImageLoader.load(root, "前进四·Blender版/单管.png")

        assertEquals("data:image/png;base64," + Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3)), dataUri)
    }

    @Test
    fun `loads an absolute image path`(@TempDir root: Path) {
        val file = root.resolve("shot.JPG")
        Files.write(file, byteArrayOf(4, 5))

        val dataUri = LocalImageLoader.load(root, file.toAbsolutePath().toString())

        assertTrue(dataUri.startsWith("data:image/jpeg;base64,"), dataUri)
    }

    @Test
    fun `rejects missing files`(@TempDir root: Path) {
        assertThrows<IllegalArgumentException> { LocalImageLoader.load(root, "missing.png") }
    }

    @Test
    fun `rejects non-image extensions`(@TempDir root: Path) {
        val file = root.resolve("notes.txt")
        Files.write(file, "hello".toByteArray())

        assertThrows<IllegalArgumentException> { LocalImageLoader.load(root, "notes.txt") }
    }

    @Test
    fun `rejects images over the size limit`(@TempDir root: Path) {
        val file = root.resolve("huge.png")
        RandomAccessFile(file.toFile(), "rw").use { it.setLength(8L * 1024 * 1024 + 1) }

        assertThrows<IllegalArgumentException> { LocalImageLoader.load(root, "huge.png") }
    }
}
