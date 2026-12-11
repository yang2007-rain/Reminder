package com.yang.reminder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 自带的一套线性图标：24×24 网格、1.7 描边、圆头圆角，粗细和 17sp 正文字重对齐。
 * 不引第三方图标库，省掉 12MB 的 material-icons-extended，也不会有图标的「Material 脸」。
 */
enum class Glyph { Inbox, Checklist, Archive, More, Search, Close, Check, Trash, Bell, Chevron }

@Composable
fun GlyphIcon(
    glyph: Glyph,
    tint: Color,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)

        when (glyph) {
            Glyph.Inbox -> {
                drawRoundRect(
                    color = tint,
                    topLeft = p(3.6f, 6.6f),
                    size = Size(16.8f * u, 11.4f * u),
                    cornerRadius = CornerRadius(2.2f * u),
                    style = stroke
                )
                val notch = Path().apply {
                    moveTo(3.6f * u, 13.0f * u)
                    lineTo(7.4f * u, 13.0f * u)
                    lineTo(8.4f * u, 15.0f * u)
                    lineTo(15.6f * u, 15.0f * u)
                    lineTo(16.6f * u, 13.0f * u)
                    lineTo(20.4f * u, 13.0f * u)
                }
                drawPath(notch, tint, style = stroke)
            }

            Glyph.Checklist -> {
                fun tick(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float) =
                    Path().apply {
                        moveTo(x0 * u, y0 * u)
                        lineTo(x1 * u, y1 * u)
                        lineTo(x2 * u, y2 * u)
                    }
                drawPath(tick(4.0f, 6.6f, 5.9f, 8.5f, 8.9f, 5.1f), tint, style = stroke)
                drawPath(tick(4.0f, 15.0f, 5.9f, 16.9f, 8.9f, 13.5f), tint, style = stroke)
                drawLine(tint, p(12.4f, 7f), p(19.8f, 7f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(12.4f, 15.4f), p(19.8f, 15.4f), stroke.width, StrokeCap.Round)
            }

            Glyph.Archive -> {
                drawRoundRect(
                    color = tint,
                    topLeft = p(5.6f, 4.6f),
                    size = Size(12.8f * u, 3.6f * u),
                    cornerRadius = CornerRadius(1.2f * u),
                    style = stroke
                )
                drawRoundRect(
                    color = tint,
                    topLeft = p(4.0f, 9.4f),
                    size = Size(16.0f * u, 8.6f * u),
                    cornerRadius = CornerRadius(2.0f * u),
                    style = stroke
                )
                drawLine(tint, p(10.2f, 13.6f), p(13.8f, 13.6f), stroke.width, StrokeCap.Round)
            }

            Glyph.More -> {
                drawCircle(tint, 1.7f * u, p(5.5f, 12f))
                drawCircle(tint, 1.7f * u, p(12f, 12f))
                drawCircle(tint, 1.7f * u, p(18.5f, 12f))
            }

            Glyph.Search -> {
                drawCircle(tint, 5.9f * u, p(9.6f, 9.6f), style = stroke)
                drawLine(tint, p(13.9f, 13.9f), p(18.2f, 18.2f), stroke.width, StrokeCap.Round)
            }

            Glyph.Close -> {
                drawLine(tint, p(6.6f, 6.6f), p(17.4f, 17.4f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(17.4f, 6.6f), p(6.6f, 17.4f), stroke.width, StrokeCap.Round)
            }

            Glyph.Check -> {
                val check = Path().apply {
                    moveTo(5.0f * u, 12.6f * u)
                    lineTo(9.5f * u, 17.0f * u)
                    lineTo(18.6f * u, 7.2f * u)
                }
                drawPath(check, tint, style = Stroke(2.1f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            Glyph.Trash -> {
                drawLine(tint, p(4.6f, 6.6f), p(19.4f, 6.6f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(9.4f, 4.4f), p(14.6f, 4.4f), stroke.width, StrokeCap.Round)
                val body = Path().apply {
                    moveTo(6.6f * u, 6.8f * u)
                    lineTo(7.5f * u, 18.4f * u)
                    lineTo(16.5f * u, 18.4f * u)
                    lineTo(17.4f * u, 6.8f * u)
                }
                drawPath(body, tint, style = stroke)
            }

            Glyph.Bell -> {
                val bell = Path().apply {
                    moveTo(6.8f * u, 15.6f * u)
                    cubicTo(6.8f * u, 9.4f * u, 8.0f * u, 6.0f * u, 12.0f * u, 6.0f * u)
                    cubicTo(16.0f * u, 6.0f * u, 17.2f * u, 9.4f * u, 17.2f * u, 15.6f * u)
                }
                drawPath(bell, tint, style = stroke)
                drawLine(tint, p(6.8f, 15.6f), p(17.2f, 15.6f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(10.2f, 18.6f), p(13.8f, 18.6f), stroke.width, StrokeCap.Round)
            }

            Glyph.Chevron -> {
                val chev = Path().apply {
                    moveTo(9.6f * u, 6.0f * u)
                    lineTo(15.6f * u, 12.0f * u)
                    lineTo(9.6f * u, 18.0f * u)
                }
                drawPath(chev, tint, style = stroke)
            }
        }
    }
}
