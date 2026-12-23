package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.SportsMartialArts
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.domain.model.MovesetCategory
import com.example.ui.theme.CatAirComboColor
import com.example.ui.theme.CatAwakeningColor
import com.example.ui.theme.CatComboColor
import com.example.ui.theme.CatNinjutsuColor
import com.example.ui.theme.CatSwitchColor
import com.example.ui.theme.CatThrowColor
import com.example.ui.theme.CatUltimateColor
import com.example.ui.theme.CatUnknownColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun MovesetCategory.accentColor(): Color = when (this) {
    MovesetCategory.COMBO_1,
    MovesetCategory.COMBO_2,
    MovesetCategory.COMBO_3 -> CatComboColor
    MovesetCategory.AIR_COMBO -> CatAirComboColor
    MovesetCategory.THROW -> CatThrowColor
    MovesetCategory.NINJUTSU_1,
    MovesetCategory.NINJUTSU_2 -> CatNinjutsuColor
    MovesetCategory.ULTIMATE_JUTSU -> CatUltimateColor
    MovesetCategory.AWAKENING -> CatAwakeningColor
    MovesetCategory.LEADER_SWITCH -> CatSwitchColor
    MovesetCategory.UNKNOWN -> CatUnknownColor
}

fun MovesetCategory.icon(): ImageVector = when (this) {
    MovesetCategory.COMBO_1,
    MovesetCategory.COMBO_2,
    MovesetCategory.COMBO_3 -> Icons.Rounded.SportsMartialArts
    MovesetCategory.AIR_COMBO -> Icons.Rounded.FlashOn
    MovesetCategory.THROW -> Icons.Rounded.PanTool
    MovesetCategory.NINJUTSU_1,
    MovesetCategory.NINJUTSU_2 -> Icons.Rounded.ElectricBolt
    MovesetCategory.ULTIMATE_JUTSU -> Icons.Rounded.AutoAwesome
    MovesetCategory.AWAKENING -> Icons.Rounded.Bolt
    MovesetCategory.LEADER_SWITCH -> Icons.Rounded.SwapHoriz
    MovesetCategory.UNKNOWN -> Icons.Rounded.HelpOutline
}

fun formatHexOffset(offset: Int): String =
    "0x" + offset.toUInt().toString(16).uppercase(Locale.US).padStart(6, '0')

fun formatHexPointer(pointer: Long): String =
    "0x" + pointer.toString(16).uppercase(Locale.US).padStart(8, '0')

fun formatByteSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

fun formatTimestamp(ms: Long): String {
    val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
    return sdf.format(Date(ms))
}
