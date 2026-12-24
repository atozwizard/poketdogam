package com.twentyflags.poketdogam

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 기기 inbox 실물 사진을 트레이너 기지(PC)로 보내는
 * 로토무 세계관용 안내 문구.
 * CLI 명령·경로를 그대로 노출하지 않는다.
 */
object FieldContributionExportCopy {
    const val CARD_TITLE: String = "실물 데이터를 트레이너 기지로 보내기"
    const val BODY: String =
        "기기 안에 쌓인 실물 사진을 트레이너 기지로 보내 줘-로. " +
            "기지가 받으면 가족이 함께 쓰는 도감 렌즈가 더 강해져-로!"
    const val BUTTON: String = "트레이너 기지로 보내기"
    const val SHARE_CHOOSER: String = "실물 데이터 보내기"
    const val SUCCESS: String = "실물 데이터를 보냈어-로. 기지에서 렌즈를 키워 줘-로!"
    const val EMPTY: String = "보낼 실물 사진이 아직 없어-로. 촬영 후 «네»로 등록해 줘-로."
    const val FAIL: String = "실물 데이터를 보내지 못했어-로. 저장 공간을 확인해 줘-로."

    /** 대기 중인 사진·렌즈 임베딩 개수 뱃지 문구. */
    fun badge(photoCount: Int, embeddingCount: Int): String =
        "대기 ${photoCount}장 · 렌즈 메모 ${embeddingCount}건"
}

/**
 * inbox JPEG 목록·zip 이름·공유 패키징의 순수 규칙과 Android 공유.
 * 신종 ID를 만들지 않는다. zip은 JDK [ZipOutputStream]만 쓴다.
 */
object FieldContributionExport {
    private val FIELD_JPEG_REGEX = Regex("""^(\d{1,4})_field_.*\.jpg$""", RegexOption.IGNORE_CASE)

    /** `{pokemon_id}_field_*.jpg` 명명인지 검사한다. */
    fun isFieldJpegName(fileName: String): Boolean {
        val match = FIELD_JPEG_REGEX.matchEntire(fileName.trim()) ?: return false
        val id = match.groupValues[1].toIntOrNull() ?: return false
        return id in 1..1025
    }

    /** inbox 디렉터리에서 필드 JPEG만 수정 시각 내림차순으로 고른다. */
    fun listInboxJpegs(inboxDir: File): List<File> {
        if (!inboxDir.isDirectory) return emptyList()
        return inboxDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && isFieldJpegName(it.name) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    /** 공유 zip 파일 이름. 예: `field_inbox_1734400000000.zip` */
    fun zipFileName(timestampMs: Long = System.currentTimeMillis()): String =
        "field_inbox_${timestampMs}.zip"

    /** 앱 임시 폴더에서 공유용 파일을 두는 곳. 자랑 카드도 같은 폴더를 쓴다. */
    fun shareDir(context: Context): File = File(context.cacheDir, "share")

    /**
     * 예전에 만든 사진 묶음과 낱장 복사본을 지운다. 지운 사진이 묶음 안에 남지 않게 한다.
     * 같은 폴더의 자랑 카드는 지우지 않는다.
     */
    fun clearShared(shareDir: File) {
        shareDir.listFiles()
            ?.filter { it.isFile && (it.name.startsWith("field_inbox_") || it.name.startsWith("field_share_")) }
            ?.forEach { it.delete() }
    }

    data class PendingCounts(
        val photoCount: Int,
        val embeddingCount: Int,
    ) {
        val hasPending: Boolean get() = photoCount > 0
    }

    fun pendingCounts(inboxDir: File, embeddingRecordCount: Int): PendingCounts =
        PendingCounts(
            photoCount = listInboxJpegs(inboxDir).size,
            embeddingCount = embeddingRecordCount.coerceAtLeast(0),
        )

    /**
     * inbox JPEG(+선택 메타 JSON)을 cache/share zip으로 묶어 공유한다.
     * zip 실패 시 [Intent.ACTION_SEND_MULTIPLE]로 최신 JPEG를 보낸다.
     */
    fun shareToTrainerBase(
        context: Context,
        inboxDir: File,
        embeddingsFile: File? = null,
        maxPhotosForMultiSend: Int = 20,
    ): Boolean {
        val photos = listInboxJpegs(inboxDir)
        if (photos.isEmpty()) return false

        val zipOk = runCatching {
            val shareDir = shareDir(context).apply { mkdirs() }
            val zipFile = File(shareDir, zipFileName())
            writeInboxZip(zipFile, photos, embeddingsFile)
            launchZipShare(context, zipFile)
        }.isSuccess
        if (zipOk) return true

        return shareNewestJpegs(context, photos.take(maxPhotosForMultiSend))
    }

    /**
     * inbox JPEG와 선택적 `local_embeddings.json`을 zip에 넣는다.
     * 메타 파일이 없거나 비어 있으면 사진만 담는다.
     */
    fun writeInboxZip(
        zipFile: File,
        photos: List<File>,
        embeddingsFile: File? = null,
    ): File {
        require(photos.isNotEmpty()) { "photos must not be empty" }
        zipFile.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zip ->
            photos.forEach { photo ->
                putFileEntry(zip, photo, "inbox/${photo.name}")
            }
            if (embeddingsFile != null &&
                embeddingsFile.isFile &&
                embeddingsFile.length() > 0L
            ) {
                putFileEntry(zip, embeddingsFile, embeddingsFile.name)
            }
            val note = buildString {
                appendLine("로토무폰 실물 데이터 묶음")
                appendLine("사진 ${photos.size}장을 트레이너 기지 inbox에 풀어 넣어 줘-로.")
                appendLine("기지가 렌즈를 키우면 가족이 함께 더 잘 알아보게 돼-로.")
            }
            zip.putNextEntry(ZipEntry("README_rotom.txt"))
            zip.write(note.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return zipFile
    }

    private fun putFileEntry(zip: ZipOutputStream, source: File, entryName: String) {
        zip.putNextEntry(ZipEntry(entryName))
        FileInputStream(source).use { input -> input.copyTo(zip) }
        zip.closeEntry()
    }

    private fun launchZipShare(context: Context, zipFile: File): Boolean {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            zipFile,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, FieldContributionExportCopy.SHARE_CHOOSER),
        )
        return true
    }

    private fun shareNewestJpegs(context: Context, photos: List<File>): Boolean {
        if (photos.isEmpty()) return false
        return try {
            val shareDir = shareDir(context).apply { mkdirs() }
            val uris = ArrayList<Uri>(photos.size)
            photos.forEachIndexed { index, photo ->
                val copy = File(shareDir, "field_share_${index}_${photo.name}")
                photo.copyTo(copy, overwrite = true)
                uris.add(
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        copy,
                    ),
                )
            }
            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/jpeg"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, FieldContributionExportCopy.SHARE_CHOOSER),
            )
            true
        } catch (_: Exception) {
            false
        }
    }
}
