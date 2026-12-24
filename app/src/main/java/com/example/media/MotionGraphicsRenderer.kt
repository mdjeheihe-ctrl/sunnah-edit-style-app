package com.example.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

enum class MotionCardKind(val prefix: String, val label: String) {
    LOWER_THIRD("LOWER:", "Lower Third"),
    STAT_CALLOUT("STAT:", "Stat Callout"),
    BULLET_CARD("BULLET:", "Bullet List"),
    TITLE_CARD("TITLE:", "Title Banner")
}

data class ParsedMotionCard(
    val kind: MotionCardKind,
    val primary: String,
    val secondary: String = "",
    val bullets: List<String> = emptyList()
)

/**
 * Encodes/decodes animated motion graphic cards cleanly inside SceneClip.onScreenText
 * so no Firestore security rule schema changes are needed.
 */
object MotionGraphicsRenderer {

    fun parseCard(raw: String): ParsedMotionCard? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        return when {
            text.startsWith(MotionCardKind.STAT_CALLOUT.prefix, ignoreCase = true) -> {
                val body = text.substring(MotionCardKind.STAT_CALLOUT.prefix.length).trim()
                val parts = body.split("|", limit = 2)
                ParsedMotionCard(
                    kind = MotionCardKind.STAT_CALLOUT,
                    primary = parts.getOrNull(0)?.trim().orEmpty().ifBlank { body },
                    secondary = parts.getOrNull(1)?.trim().orEmpty()
                )
            }
            text.startsWith(MotionCardKind.BULLET_CARD.prefix, ignoreCase = true) -> {
                val body = text.substring(MotionCardKind.BULLET_CARD.prefix.length).trim()
                val bullets = body.split(";").map { it.trim() }.filter { it.isNotEmpty() }.take(4)
                ParsedMotionCard(
                    kind = MotionCardKind.BULLET_CARD,
                    primary = "KEY POINTS",
                    bullets = bullets.ifEmpty { listOf(body) }
                )
            }
            text.startsWith(MotionCardKind.TITLE_CARD.prefix, ignoreCase = true) -> {
                val body = text.substring(MotionCardKind.TITLE_CARD.prefix.length).trim()
                val parts = body.split("|", limit = 2)
                ParsedMotionCard(
                    kind = MotionCardKind.TITLE_CARD,
                    primary = parts.getOrNull(0)?.trim().orEmpty().ifBlank { body },
                    secondary = parts.getOrNull(1)?.trim().orEmpty()
                )
            }
            text.startsWith(MotionCardKind.LOWER_THIRD.prefix, ignoreCase = true) -> {
                val body = text.substring(MotionCardKind.LOWER_THIRD.prefix.length).trim()
                val parts = body.split("|", limit = 2)
                ParsedMotionCard(
                    kind = MotionCardKind.LOWER_THIRD,
                    primary = parts.getOrNull(0)?.trim().orEmpty().ifBlank { body },
                    secondary = parts.getOrNull(1)?.trim().orEmpty()
                )
            }
            else -> ParsedMotionCard(
                kind = MotionCardKind.LOWER_THIRD,
                primary = text
            )
        }
    }

    fun formatTemplate(kind: MotionCardKind, primary: String, secondaryOrBullets: String): String =
        when (kind) {
            MotionCardKind.LOWER_THIRD -> if (secondaryOrBullets.isBlank()) primary else "LOWER: $primary | $secondaryOrBullets"
            MotionCardKind.STAT_CALLOUT -> "STAT: $primary | $secondaryOrBullets"
            MotionCardKind.BULLET_CARD -> "BULLET: $secondaryOrBullets"
            MotionCardKind.TITLE_CARD -> if (secondaryOrBullets.isBlank()) "TITLE: $primary" else "TITLE: $primary | $secondaryOrBullets"
        }

    fun drawAnimatedCard(
        canvas: Canvas,
        rawText: String,
        accentHex: String,
        width: Int,
        height: Int,
        localMs: Long,
        sceneDurationMs: Long,
        displayTypeface: Typeface?
    ) {
        val card = parseCard(rawText) ?: return
        val accentColor = runCatching { Color.parseColor(accentHex) }.getOrDefault(Color.parseColor("#3B82F6"))
        val safeAccent = if (accentColor == Color.WHITE) Color.parseColor("#3B82F6") else accentColor

        // Smooth ease-out slide & fade in over first 450ms, gentle fade out last 300ms
        val enterProgress = (localMs.toFloat() / 450f).coerceIn(0f, 1f)
        val easedEnter = 1f - (1f - enterProgress) * (1f - enterProgress)
        val remainingMs = (sceneDurationMs - localMs).coerceAtLeast(0L)
        val exitAlpha = (remainingMs.toFloat() / 300f).coerceIn(0f, 1f)
        val alpha = (easedEnter * exitAlpha).coerceIn(0f, 1f)
        if (alpha <= 0.02f) return

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF()
        val slideOffset = (1f - easedEnter) * -(width * 0.06f)

        canvas.save()
        canvas.translate(slideOffset, 0f)

        val alphaInt = (alpha * 220f).toInt().coerceIn(0, 225)
        val solidAlpha = (alpha * 255f).toInt().coerceIn(0, 255)
        val minDim = minOf(width, height).toFloat()

        when (card.kind) {
            MotionCardKind.LOWER_THIRD -> {
                val padX = width * 0.05f
                val topY = height * 0.08f
                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(solidAlpha, 255, 255, 255)
                    textSize = (minDim * 0.04f).coerceAtLeast(24f)
                    typeface = displayTypeface ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val maxW = (width * 0.62f).toInt()
                val titleLayout = StaticLayout.Builder.obtain(card.primary, 0, card.primary.length, titlePaint, maxW)
                    .setMaxLines(2).build()
                val subLayout = if (card.secondary.isNotBlank()) {
                    val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(solidAlpha, 160, 171, 190)
                        textSize = (minDim * 0.028f).coerceAtLeast(18f)
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                    }
                    StaticLayout.Builder.obtain(card.secondary, 0, card.secondary.length, subPaint, maxW)
                        .setMaxLines(1).build()
                } else null

                val w = maxOf(
                    (0 until titleLayout.lineCount).maxOfOrNull { titleLayout.getLineWidth(it) } ?: 100f,
                    subLayout?.let { (0 until it.lineCount).maxOfOrNull { l -> it.getLineWidth(l) } } ?: 0f
                )
                val h = titleLayout.height + (subLayout?.height?.plus(6f) ?: 0f)
                rect.set(padX, topY, padX + w + 52f, topY + h + 28f)
                bgPaint.color = Color.argb(alphaInt, 17, 21, 29)
                canvas.drawRoundRect(rect, 14f, 14f, bgPaint)

                bgPaint.color = Color.argb(solidAlpha, Color.red(safeAccent), Color.green(safeAccent), Color.blue(safeAccent))
                canvas.drawRoundRect(padX, topY, padX + 9f, topY + (rect.height() * easedEnter), 5f, 5f, bgPaint)

                canvas.save()
                canvas.translate(padX + 26f, topY + 14f)
                titleLayout.draw(canvas)
                if (subLayout != null) {
                    canvas.translate(0f, titleLayout.height + 6f)
                    subLayout.draw(canvas)
                }
                canvas.restore()
            }

            MotionCardKind.STAT_CALLOUT -> {
                val padX = width * 0.055f
                val topY = height * 0.14f
                val boxW = width * 0.42f
                val statPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(solidAlpha, Color.red(safeAccent), Color.green(safeAccent), Color.blue(safeAccent))
                    textSize = (minDim * 0.095f).coerceAtLeast(48f)
                    typeface = displayTypeface ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(solidAlpha, 244, 246, 250)
                    textSize = (minDim * 0.032f).coerceAtLeast(20f)
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val statLayout = StaticLayout.Builder.obtain(card.primary, 0, card.primary.length, statPaint, (boxW - 44f).toInt())
                    .setMaxLines(1).build()
                val labelLayout = if (card.secondary.isNotBlank()) {
                    StaticLayout.Builder.obtain(card.secondary, 0, card.secondary.length, labelPaint, (boxW - 44f).toInt())
                        .setMaxLines(2).build()
                } else null
                val boxH = statLayout.height + (labelLayout?.height?.plus(12f) ?: 0f) + 56f
                rect.set(padX, topY, padX + boxW, topY + boxH)
                bgPaint.color = Color.argb(alphaInt, 12, 16, 26)
                canvas.drawRoundRect(rect, 18f, 18f, bgPaint)

                // Animated horizontal progress sweep bar
                bgPaint.color = Color.argb((alpha * 90).toInt(), 255, 255, 255)
                canvas.drawRoundRect(padX + 22f, rect.bottom - 20f, rect.right - 22f, rect.bottom - 12f, 4f, 4f, bgPaint)
                bgPaint.color = Color.argb(solidAlpha, Color.red(safeAccent), Color.green(safeAccent), Color.blue(safeAccent))
                val barSpan = (rect.width() - 44f) * easedEnter
                canvas.drawRoundRect(padX + 22f, rect.bottom - 20f, padX + 22f + barSpan, rect.bottom - 12f, 4f, 4f, bgPaint)

                canvas.save()
                canvas.translate(padX + 22f, topY + 18f)
                statLayout.draw(canvas)
                if (labelLayout != null) {
                    canvas.translate(0f, statLayout.height + 6f)
                    labelLayout.draw(canvas)
                }
                canvas.restore()
            }

            MotionCardKind.BULLET_CARD -> {
                val padX = width * 0.055f
                val topY = height * 0.14f
                val maxW = (width * 0.50f).toInt()
                val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(solidAlpha, 96, 165, 250)
                    textSize = (minDim * 0.025f).coerceAtLeast(16f)
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                val itemPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(solidAlpha, 244, 246, 250)
                    textSize = (minDim * 0.032f).coerceAtLeast(20f)
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
                val visibleCount = card.bullets.size.coerceAtLeast(1)
                val rowH = itemPaint.textSize * 1.48f
                val boxH = 56f + visibleCount * rowH
                rect.set(padX, topY, padX + maxW + 52f, topY + boxH)
                bgPaint.color = Color.argb(alphaInt, 15, 20, 30)
                canvas.drawRoundRect(rect, 16f, 16f, bgPaint)
                canvas.drawText(card.primary, padX + 24f, topY + 34f, headerPaint)

                card.bullets.forEachIndexed { idx, bullet ->
                    val stagger = ((localMs - idx * 240L).toFloat() / 320f).coerceIn(0f, 1f)
                    if (stagger <= 0.02f) return@forEachIndexed
                    val rowY = topY + 52f + idx * rowH
                    val bulletAlpha = (stagger * solidAlpha).toInt().coerceIn(0, 255)
                    bgPaint.color = Color.argb(bulletAlpha, Color.red(safeAccent), Color.green(safeAccent), Color.blue(safeAccent))
                    canvas.drawCircle(padX + 30f, rowY + itemPaint.textSize * 0.55f, 6f, bgPaint)
                    itemPaint.alpha = bulletAlpha
                    val bLayout = StaticLayout.Builder.obtain(bullet, 0, bullet.length, itemPaint, maxW - 12)
                        .setMaxLines(1).build()
                    canvas.save()
                    canvas.translate(padX + 46f + (1f - stagger) * 18f, rowY)
                    bLayout.draw(canvas)
                    canvas.restore()
                }
            }

            MotionCardKind.TITLE_CARD -> {
                val maxW = (width * 0.78f).toInt()
                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(solidAlpha, 255, 255, 255)
                    textSize = (minDim * 0.058f).coerceAtLeast(32f)
                    typeface = displayTypeface ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val titleLayout = StaticLayout.Builder.obtain(card.primary, 0, card.primary.length, titlePaint, maxW)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(2).build()
                val subLayout = if (card.secondary.isNotBlank()) {
                    val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(solidAlpha, 200, 210, 225)
                        textSize = (minDim * 0.032f).coerceAtLeast(20f)
                    }
                    StaticLayout.Builder.obtain(card.secondary, 0, card.secondary.length, subPaint, maxW)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(1).build()
                } else null
                val boxH = titleLayout.height + (subLayout?.height?.plus(10f) ?: 0f) + 40f
                val topY = height * 0.24f
                val leftX = (width - maxW) / 2f - 24f
                rect.set(leftX, topY, leftX + maxW + 48f, topY + boxH)
                bgPaint.color = Color.argb(alphaInt, 10, 14, 24)
                canvas.drawRoundRect(rect, 18f, 18f, bgPaint)

                bgPaint.color = Color.argb(solidAlpha, Color.red(safeAccent), Color.green(safeAccent), Color.blue(safeAccent))
                val underlineW = (width * 0.16f) * easedEnter
                canvas.drawRoundRect((width - underlineW) / 2f, topY + 14f, (width + underlineW) / 2f, topY + 20f, 3f, 3f, bgPaint)

                canvas.save()
                canvas.translate((width - maxW) / 2f, topY + 28f)
                titleLayout.draw(canvas)
                if (subLayout != null) {
                    canvas.translate(0f, titleLayout.height + 6f)
                    subLayout.draw(canvas)
                }
                canvas.restore()
            }
        }
        canvas.restore()
    }
}
