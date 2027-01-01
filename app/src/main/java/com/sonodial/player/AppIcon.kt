package com.sonodial.player

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap

private class IconColor(val id: String, val name: Int, val color: Color, val dark: Int, val light: Int)

private val COLORS = listOf(
    IconColor("verde", R.string.classic, Color.White, R.mipmap.ic_icon_verde_oscuro, R.mipmap.ic_icon_verde_claro),
    IconColor("coral", R.string.coral, Color(0xFFFF6A5C), R.mipmap.ic_icon_coral_oscuro, R.mipmap.ic_icon_coral_claro),
    IconColor("naranja", R.string.orange, Color(0xFFFF8A3D), R.mipmap.ic_icon_naranja_oscuro, R.mipmap.ic_icon_naranja_claro),
    IconColor("azul", R.string.blue, Color(0xFF4AA8FF), R.mipmap.ic_icon_azul_oscuro, R.mipmap.ic_icon_azul_claro),
    IconColor("morado", R.string.purple, Color(0xFFB980FF), R.mipmap.ic_icon_morado_oscuro, R.mipmap.ic_icon_morado_claro)
)

/** The icon on the home screen. Android keeps one entry per picture and only one of them is on. */
object AppIcon {
    private const val FIRST = "verde_oscuro"
    private fun name(context: Context, v: String) = ComponentName(context, "com.sonodial.player.Icon_$v")

    fun current(context: Context): String = COLORS.flatMap { listOf(it.id + "_oscuro", it.id + "_claro") }.firstOrNull {
        context.packageManager.getComponentEnabledSetting(name(context, it)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    } ?: FIRST

    fun set(context: Context, v: String) {
        val old = current(context)
        if (old == v) return
        val m = context.packageManager
        m.setComponentEnabledSetting(name(context, v), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        m.setComponentEnabledSetting(name(context, old), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
}

@Composable
private fun Picture(icon: Int, size: Dp) {
    val context = LocalContext.current
    val image = remember(icon) { ContextCompat.getDrawable(context, icon)?.toBitmap(216, 216)?.asImageBitmap() }
    val shape = RoundedCornerShape(size * .23f)
    if (image != null) Image(image, null, Modifier.size(size).clip(shape).border(1.dp, Outline, shape))
}

@Composable
fun iconName(): String {
    val context = LocalContext.current
    val now = AppIcon.current(context)
    return stringResource(COLORS.first { now.startsWith(it.id) }.name) + " · " + stringResource(if (now.endsWith("claro")) R.string.light else R.string.dark)
}

@Composable
fun IconPicker(onDone: () -> Unit) {
    val context = LocalContext.current
    val now = remember { AppIcon.current(context) }
    var color by remember { mutableStateOf(COLORS.first { now.startsWith(it.id) }) }
    var light by remember { mutableStateOf(now.endsWith("claro")) }
    Label(stringResource(R.string.app_icon), Modifier.padding(horizontal = 20.dp), 18.sp, FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally)) {
        for (l in listOf(false, true)) Column(
            Modifier.clip(Corner).border(1.5.dp, if (light == l) Color.White else Color.Transparent, Corner).tap { light = l }.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Picture(if (l) color.light else color.dark, 74.dp)
            Label(stringResource(if (l) R.string.light else R.string.dark), Modifier.padding(top = 8.dp), 14.sp, FontWeight.SemiBold)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
        for (c in COLORS) {
            val name = stringResource(c.name)
            Box(Modifier.size(38.dp).clip(CircleShape).border(2.dp, if (c === color) Color.White else Color.Transparent, CircleShape).tap { color = c }.semantics { contentDescription = name }.padding(5.dp).clip(CircleShape).background(c.color))
        }
    }
    Label(stringResource(color.name), Modifier.fillMaxWidth().padding(top = 6.dp), 13.sp, color = Soft, align = TextAlign.Center)
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
        for (sky in listOf(listOf(Color(0xFF1B2735), Color(0xFF3A1C52)), listOf(Color(0xFFBFD8E8), Color(0xFFF3E3D3)))) Column(
            Modifier.weight(1f).height(112.dp).clip(Corner).background(Brush.verticalGradient(sky)), Arrangement.Center, Alignment.CenterHorizontally
        ) {
            Picture(if (light) color.light else color.dark, 52.dp)
            Label("Sonodial", Modifier.padding(top = 6.dp), 12.sp, FontWeight.Medium, if (sky[0].red > .5f) Color.Black else Color.White)
        }
    }
    Label(stringResource(R.string.icon_about), Modifier.padding(horizontal = 20.dp), 13.sp, color = Muted, lines = 3, align = TextAlign.Center)
    WhiteButton(stringResource(R.string.apply), Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        AppIcon.set(context, color.id + if (light) "_claro" else "_oscuro")
        onDone()
    }
}
