package com.twentyflags.poketdogam

import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FieldContributionExportTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun acceptsFieldJpegNaming() {
        assertTrue(FieldContributionExport.isFieldJpegName("131_field_1734400000000.jpg"))
        assertTrue(FieldContributionExport.isFieldJpegName("1_field_1.jpg"))
        assertTrue(FieldContributionExport.isFieldJpegName("1025_field_abc.jpg"))
        assertFalse(FieldContributionExport.isFieldJpegName("131_field.jpg.png"))
        assertFalse(FieldContributionExport.isFieldJpegName("field_131.jpg"))
        assertFalse(FieldContributionExport.isFieldJpegName("0_field_1.jpg"))
        assertFalse(FieldContributionExport.isFieldJpegName("1026_field_1.jpg"))
        assertFalse(FieldContributionExport.isFieldJpegName("readme.txt"))
    }

    @Test
    fun listsInboxJpegsNewestFirst() {
        val inbox = temporaryFolder.newFolder("inbox")
        val older = File(inbox, "25_field_100.jpg").apply {
            writeText("old")
            setLastModified(1_000L)
        }
        val newer = File(inbox, "131_field_200.jpg").apply {
            writeText("new")
            setLastModified(2_000L)
        }
        File(inbox, "notes.txt").writeText("skip")
        File(inbox, "9999_field_1.jpg").writeText("out of range")

        val listed = FieldContributionExport.listInboxJpegs(inbox)
        assertEquals(listOf(newer.name, older.name), listed.map { it.name })
    }

    @Test
    fun clearSharedRemovesOnlyPhotoBundles() {
        val share = temporaryFolder.newFolder("share")
        listOf("field_inbox_1.zip", "field_share_0_25_field_1.jpg", "rotom_card.png").forEach {
            File(share, it).writeText("x")
        }

        FieldContributionExport.clearShared(share)

        assertEquals(listOf("rotom_card.png"), share.list().orEmpty().toList())
    }

    @Test
    fun zipFileNameUsesTimestamp() {
        assertEquals("field_inbox_1734400000000.zip", FieldContributionExport.zipFileName(1_734_400_000_000L))
    }

    @Test
    fun pendingCountsTracksPhotosAndEmbeddings() {
        val inbox = temporaryFolder.newFolder("pending_inbox")
        File(inbox, "131_field_1.jpg").writeText("a")
        File(inbox, "25_field_2.jpg").writeText("b")
        val counts = FieldContributionExport.pendingCounts(inbox, embeddingRecordCount = 3)
        assertEquals(2, counts.photoCount)
        assertEquals(3, counts.embeddingCount)
        assertTrue(counts.hasPending)
        assertFalse(
            FieldContributionExport.pendingCounts(
                temporaryFolder.newFolder("empty"),
                embeddingRecordCount = 5,
            ).hasPending,
        )
    }

    @Test
    fun writeInboxZipIncludesPhotosEmbeddingsAndNote() {
        val inbox = temporaryFolder.newFolder("zip_inbox")
        val photo = File(inbox, "131_field_9.jpg").apply { writeText("jpeg-bytes") }
        val embeddings = temporaryFolder.newFile("local_embeddings.json").apply {
            writeText("""[{"form_id":"131","pokemon_id":131}]""")
        }
        val zipFile = File(temporaryFolder.root, "out.zip")

        FieldContributionExport.writeInboxZip(zipFile, listOf(photo), embeddings)

        ZipFile(zipFile).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue(names.contains("inbox/131_field_9.jpg"))
            assertTrue(names.contains("local_embeddings.json"))
            assertTrue(names.contains("README_rotom.txt"))
            val note = zip.getInputStream(zip.getEntry("README_rotom.txt"))
                .bufferedReader()
                .readText()
            assertTrue(note.contains("트레이너 기지"))
            assertFalse(note.contains("family_field_loop.py"))
        }
    }

    @Test
    fun rotomExportCopyAvoidsRawCliDump() {
        assertEquals("실물 데이터를 트레이너 기지로 보내기", FieldContributionExportCopy.CARD_TITLE)
        assertTrue(FieldContributionExportCopy.BODY.contains("도감 렌즈"))
        assertFalse(FieldContributionExportCopy.BODY.contains("family_field_loop"))
        assertFalse(FieldContributionExportCopy.BODY.contains("uv run"))
        assertEquals("대기 2장 · 렌즈 메모 1건", FieldContributionExportCopy.badge(2, 1))
    }
}
