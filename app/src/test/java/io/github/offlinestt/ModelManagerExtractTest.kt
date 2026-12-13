package io.github.offlinestt

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

class ModelManagerExtractTest {
    @get:Rule val tmp = TemporaryFolder()
    private val id = "model-x"

    private fun tar(build: TarArchiveOutputStream.() -> Unit): TarArchiveInputStream {
        val bos = ByteArrayOutputStream()
        TarArchiveOutputStream(bos).use { it.build() }
        return TarArchiveInputStream(ByteArrayInputStream(bos.toByteArray()))
    }

    private fun TarArchiveOutputStream.file(name: String, content: String) {
        val b = content.toByteArray()
        putArchiveEntry(TarArchiveEntry(name).also { it.size = b.size.toLong() })
        write(b)
        closeArchiveEntry()
    }

    private fun TarArchiveOutputStream.dir(name: String) {
        putArchiveEntry(TarArchiveEntry(if (name.endsWith("/")) name else "$name/"))
        closeArchiveEntry()
    }

    @Test fun relativeEntryNameStripsPrefixes() {
        assertEquals("tokens.txt", ModelManager.relativeEntryName("$id/tokens.txt", id))
        assertEquals("tokens.txt", ModelManager.relativeEntryName("./$id/tokens.txt", id))
        assertEquals("tokens.txt", ModelManager.relativeEntryName("tokens.txt", id))
        assertEquals("sub/a.bin", ModelManager.relativeEntryName("$id/sub/a.bin", id))
    }

    @Test fun relativeEntryNameSkipsRootAndEmpty() {
        assertNull(ModelManager.relativeEntryName(id, id))
        assertNull(ModelManager.relativeEntryName("./", id))
        assertNull(ModelManager.relativeEntryName("", id))
    }

    @Test fun extractsFilesStrippingTopLevelDirectory() {
        val part = tmp.newFolder("part")
        val t = tar {
            dir(id)
            file("$id/tokens.txt", "abc")
            dir("$id/test_wavs")
            file("$id/test_wavs/a.wav", "wav")
        }
        ModelManager.extractTar(t, id, part)
        assertEquals("abc", File(part, "tokens.txt").readText())
        assertEquals("wav", File(part, "test_wavs/a.wav").readText())
        assertFalse(File(part, id).exists())
    }

    @Test fun rejectsPathTraversal() {
        val part = tmp.newFolder("part")
        val t = tar { file("$id/../../evil.txt", "x") }
        try {
            ModelManager.extractTar(t, id, part)
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("Illegal"))
        }
        assertFalse(File(tmp.root, "evil.txt").exists())
        assertFalse(File(part.parentFile.parentFile, "evil.txt").exists())
    }

    @Test fun rejectsSiblingDirectoryWithSharedPrefix() {
        val part = tmp.newFolder("part")
        File(tmp.root, "part-evil").mkdirs()
        val t = tar { file("../part-evil/x.txt", "x") }
        try {
            ModelManager.extractTar(t, id, part)
            fail("expected IOException")
        } catch (_: IOException) {}
        assertFalse(File(tmp.root, "part-evil/x.txt").exists())
    }
}
