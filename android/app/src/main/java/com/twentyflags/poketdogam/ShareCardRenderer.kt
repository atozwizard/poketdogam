package com.twentyflags.poketdogam

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.FileOutputStream

/**
 * 웹 공유 카드와 같은 규칙: 종 수 + 세대 뱃지만 그린다.
 * 공식 일러스트는 넣지 않는다 (IP 가드).
 */
object ShareCardRenderer {
    private const val WIDTH = 720
    private const val HEIGHT = 420

    /**
     * 수집 종 수와 세대별 보유 종 수로 PNG용 비트맵을 만든다.
     */
    fun render(
        uniqueSpeciesCount: Int,
        generationOwned: Map<Int, Int>,
    ): Bitmap {
        val bitmap = createBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.shader = LinearGradient(
            0f,
            0f,
            WIDTH.toFloat(),
            HEIGHT.toFloat(),
            intArrayOf(0xFFF4F4F6.toInt(), 0xFFDFE7EF.toInt()),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        paint.shader = null

        paint.color = 0xFF1C1C1E.toInt()
        canvas.drawRect(28f, 28f, WIDTH - 28f, HEIGHT - 28f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawRect(40f, 40f, WIDTH - 40f, HEIGHT - 40f, paint)

        paint.color = 0xFF1C1C1E.toInt()
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = 28f
        canvas.drawText("로토무폰 · 내 포켓도감", 64f, 96f, paint)

        paint.textSize = 42f
        canvas.drawText("${uniqueSpeciesCount}종 수집", 64f, 160f, paint)

        paint.color = 0xFF3A3A3C.toInt()
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        paint.textSize = 22f
        canvas.drawText("이름·세대 뱃지만 표시 · 공식 일러스트 미포함", 64f, 210f, paint)

        var x = 64f
        for (generation in 1..9) {
            val owned = generationOwned[generation] ?: 0
            paint.color = 0xFF00AEB5.toInt()
            canvas.drawRect(x, 250f, x + 64f, 322f, paint)
            paint.color = 0xFFFFFFFF.toInt()
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            paint.textSize = 16f
            canvas.drawText("${generation}세대", x + 8f, 278f, paint)
            paint.textSize = 18f
            canvas.drawText("${owned}종", x + 8f, 306f, paint)
            x += 72f
        }
        return bitmap
    }

    /**
     * 공유 카드 PNG를 캐시에 쓰고 시스템 공유 시트를 연다.
     */
    fun share(context: Context, uniqueSpeciesCount: Int, generationOwned: Map<Int, Int>): Boolean {
        if (uniqueSpeciesCount <= 0) return false
        val bitmap = render(uniqueSpeciesCount, generationOwned)
        return try {
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            val file = File(dir, "poketdogam-share.png")
            FileOutputStream(file).use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 92, output)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "공유 카드"))
            true
        } catch (_: Exception) {
            false
        } finally {
            bitmap.recycle()
        }
    }
}
