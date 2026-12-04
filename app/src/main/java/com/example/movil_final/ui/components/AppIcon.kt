package com.example.movil_final.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.movil_final.domain.model.Entry

enum class Symbol {
    Qr, Panel, People, Clock, Calendar, Refresh, Left, Right, Down, Plus, Download, Check, Close,
    Logout, Search, Edit, Entry, Exit, Home, Pin, Settings, Identity, Mail, Building, Phone, Lock,
    Backspace, Information, Present, Absent, Camera, Group, Exchange, Briefcase
}

@Composable
fun AppIcon(
    symbol: Symbol,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    description: String? = null
) {
    Canvas(modifier.size(22.dp).semantics { if (description != null) contentDescription = description }) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            val stroke = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun path(vararg points: Int) = drawPath(Path().apply {
                moveTo(points[0].toFloat(), points[1].toFloat())
                for (index in 2 until points.size step 2) {
                    lineTo(points[index].toFloat(), points[index + 1].toFloat())
                }
            }, color, style = stroke)

            when (symbol) {
                Symbol.Identity -> {
                    path(3, 5, 21, 5, 21, 19, 3, 19, 3, 5)
                    drawCircle(color, 2f, Offset(8f, 10f), style = stroke)
                    path(5, 16, 5, 15, 11, 15, 11, 16)
                    path(14, 10, 18, 10)
                    path(14, 14, 18, 14)
                }
                Symbol.Mail -> {
                    path(3, 5, 21, 5, 21, 19, 3, 19, 3, 5)
                    path(3, 6, 12, 13, 21, 6)
                }
                Symbol.Building -> {
                    path(6, 21, 6, 3, 18, 3, 18, 21)
                    path(3, 21, 21, 21)
                    path(10, 7, 10, 8)
                    path(14, 7, 14, 8)
                    path(10, 12, 10, 13)
                    path(14, 12, 14, 13)
                    path(10, 21, 10, 17, 14, 17, 14, 21)
                }
                Symbol.Briefcase -> {
                    path(3, 7, 21, 7, 21, 20, 3, 20, 3, 7)
                    path(8, 7, 8, 4, 16, 4, 16, 7)
                    path(3, 12, 21, 12)
                    path(12, 11, 12, 14)
                }
                Symbol.Qr -> {
                    path(2, 8, 2, 2, 8, 2)
                    path(16, 2, 22, 2, 22, 8)
                    path(22, 16, 22, 22, 16, 22)
                    path(8, 22, 2, 22, 2, 16)
                    drawRect(color, Offset(7f, 7f), Size(4f, 4f))
                    drawRect(color, Offset(13f, 7f), Size(4f, 4f))
                    drawRect(color, Offset(7f, 13f), Size(4f, 4f))
                    path(14, 14, 14, 17, 17, 17)
                }
                Symbol.Panel -> {
                    path(3, 3, 3, 21, 22, 21)
                    path(8, 16, 8, 12)
                    path(13, 16, 13, 8)
                    path(18, 16, 18, 4)
                }
                Symbol.People -> {
                    drawCircle(color, 3.5f, Offset(12f, 7f), style = stroke)
                    drawPath(Path().apply {
                        moveTo(4f, 21f)
                        cubicTo(4f, 11f, 20f, 11f, 20f, 21f)
                    }, color, style = stroke)
                }
                Symbol.Group -> {
                    drawCircle(color, 3f, Offset(9f, 7f), style = stroke)
                    drawPath(Path().apply {
                        moveTo(2f, 21f)
                        lineTo(2f, 19f)
                        cubicTo(2f, 16f, 4f, 14f, 7f, 14f)
                        lineTo(11f, 14f)
                        cubicTo(14f, 14f, 16f, 16f, 16f, 19f)
                        lineTo(16f, 21f)
                        moveTo(16f, 4f)
                        cubicTo(20f, 5f, 20f, 9f, 16f, 10f)
                        moveTo(18f, 14f)
                        cubicTo(21f, 15f, 22f, 17f, 22f, 19f)
                        lineTo(22f, 21f)
                    }, color, style = stroke)
                }
                Symbol.Clock -> {
                    drawCircle(color, 9f, Offset(12f, 12f), style = stroke)
                    path(12, 6, 12, 12, 16, 14)
                }
                Symbol.Calendar -> {
                    path(3, 5, 21, 5, 21, 21, 3, 21, 3, 5)
                    path(3, 10, 21, 10)
                    path(8, 2, 8, 7)
                    path(16, 2, 16, 7)
                }
                Symbol.Refresh -> {
                    drawArc(color, 35f, 290f, false, Offset(4f, 4f), Size(16f, 16f), style = stroke)
                    path(20, 3, 20, 9, 14, 9)
                }
                Symbol.Exchange -> {
                    path(3, 8, 21, 8, 17, 4)
                    path(21, 8, 17, 12)
                    path(21, 16, 3, 16, 7, 12)
                    path(3, 16, 7, 20)
                }
                Symbol.Left -> path(15, 5, 8, 12, 15, 19)
                Symbol.Right -> path(9, 5, 16, 12, 9, 19)
                Symbol.Down -> path(5, 9, 12, 16, 19, 9)
                Symbol.Phone -> path(3, 4, 7, 3, 10, 8, 7, 10, 10, 14, 14, 17, 16, 14, 21, 17, 20, 21, 15, 21, 9, 18, 5, 13, 3, 8, 3, 4)
                Symbol.Lock -> {
                    path(5, 10, 19, 10, 19, 21, 5, 21, 5, 10)
                    drawArc(color, 180f, 180f, false, Offset(8f, 3f), Size(8f, 8f), style = stroke)
                    path(12, 14, 12, 17)
                }
                Symbol.Backspace -> {
                    path(2, 12, 8, 5, 21, 5, 21, 19, 8, 19, 2, 12)
                    path(11, 9, 17, 15)
                    path(17, 9, 11, 15)
                }
                Symbol.Information -> {
                    drawCircle(color, 9f, Offset(12f, 12f), style = stroke)
                    drawCircle(color, 1f, Offset(12f, 8f))
                    path(12, 11, 12, 16)
                }
                Symbol.Present -> {
                    drawCircle(color, 9f, Offset(12f, 12f), style = stroke)
                    path(7, 12, 10, 15, 16, 9)
                }
                Symbol.Absent -> {
                    drawCircle(color, 9f, Offset(12f, 12f), style = stroke)
                    path(9, 9, 15, 15)
                    path(15, 9, 9, 15)
                }
                Symbol.Camera -> {
                    path(3, 7, 7, 7, 9, 4, 15, 4, 17, 7, 21, 7, 21, 20, 3, 20, 3, 7)
                    drawCircle(color, 4f, Offset(12f, 13f), style = stroke)
                }
                Symbol.Plus -> {
                    path(12, 4, 12, 20)
                    path(4, 12, 20, 12)
                }
                Symbol.Download -> {
                    path(12, 3, 12, 15, 7, 10)
                    path(12, 15, 17, 10)
                    path(3, 16, 3, 21, 21, 21, 21, 16)
                }
                Symbol.Check -> path(4, 12, 9, 17, 20, 6)
                Symbol.Close -> {
                    path(5, 5, 19, 19)
                    path(19, 5, 5, 19)
                }
                Symbol.Logout -> {
                    path(12, 4, 4, 4, 4, 20, 12, 20)
                    path(9, 12, 21, 12, 17, 8)
                    path(21, 12, 17, 16)
                }
                Symbol.Search -> {
                    drawCircle(color, 6.5f, Offset(10f, 10f), style = stroke)
                    path(15, 15, 21, 21)
                }
                Symbol.Edit -> {
                    path(4, 16, 16, 4, 20, 8, 8, 20, 3, 21, 4, 16)
                    path(13, 7, 17, 11)
                }
                Symbol.Entry -> {
                    path(13, 4, 21, 4, 21, 20, 13, 20)
                    path(3, 12, 15, 12, 11, 8)
                    path(15, 12, 11, 16)
                }
                Symbol.Exit -> {
                    path(11, 4, 3, 4, 3, 20, 11, 20)
                    path(9, 12, 21, 12, 17, 8)
                    path(21, 12, 17, 16)
                }
                Symbol.Home -> {
                    path(3, 11, 12, 4, 21, 11)
                    path(6, 10, 6, 21, 18, 21, 18, 10)
                    path(10, 21, 10, 15, 14, 15, 14, 21)
                }
                Symbol.Pin -> {
                    drawCircle(color, 2.8f, Offset(12f, 10f), style = stroke)
                    drawPath(Path().apply {
                        moveTo(12f, 21f)
                        cubicTo(8f, 16f, 5f, 15f, 5f, 10f)
                        cubicTo(5f, 1f, 19f, 1f, 19f, 10f)
                        cubicTo(19f, 15f, 16f, 16f, 12f, 21f)
                    }, color, style = stroke)
                }
                Symbol.Settings -> {
                    drawCircle(color, 3f, Offset(12f, 12f), style = stroke)
                    path(10, 3, 14, 3, 15, 6, 18, 6, 20, 9, 18, 12, 20, 15, 18, 18, 15, 18, 14, 21, 10, 21,
                        9, 18, 6, 18, 4, 15, 6, 12, 4, 9, 6, 6, 9, 6, 10, 3)
                }
            }
        }
    }
}
