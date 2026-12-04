package com.example.movil_final.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun LaborAvatar(
    photo: ByteArray?,
    name: String,
    size: Int = 56,
    background: Color = Color(0xFFE7F0FB),
    foreground: Color = Color(0xFF235785)
) {
    val bitmap = remember(photo) { photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.size(size.dp).clip(shape).background(background),
        contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap, "Foto de $name", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(name.split(' ').filter(String::isNotBlank).take(2).joinToString("") { it.take(1).uppercase() },
                color = foreground, fontWeight = FontWeight(650))
        }
    }
}
