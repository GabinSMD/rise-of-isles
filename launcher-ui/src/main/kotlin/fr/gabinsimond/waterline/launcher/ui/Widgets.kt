package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/** Ce qui se clique partagé par tous : main au survol, cadre doré au clavier. */
@Composable
private fun Modifier.pressable(
    source: MutableInteractionSource, enabled: Boolean, role: Role, onClick: () -> Unit,
): Modifier {
    val focused by source.collectIsFocusedAsState()
    return this
        .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
        .clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
        .then(if (focused) Modifier.border(3.dp, Ink.Gold) else Modifier)
}

/** La grande planche clouée. Il n'y en a qu'une dans la fenêtre. */
@Composable
fun Plank(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    val tint = when {
        !enabled -> Ink.Brown.copy(alpha = .45f)
        hovered -> Color.White.copy(alpha = .14f)
        else -> null
    }
    Box(
        modifier.height(88.dp)
            .offset(y = if (pressed) 3.dp else 0.dp)
            .pressable(source, enabled, Role.Button, onClick)
            .semantics { contentDescription = label }
            .material(Material.LightWood, border = true, tint = tint)
            .nails(),
        Alignment.Center,
    ) { Title(label, 22, Engraving.BURNT) }
}

/** Un onglet sur la planche du haut. */
@Composable
fun Tab(label: String, current: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.height(44.dp)
            .pressable(source, true, Role.Tab, onClick)
            .semantics { selected = current }
            .background(if (current) Ink.Cloth else if (hovered) Ink.Brown.copy(alpha = .15f) else Color.Transparent)
            .padding(horizontal = 18.dp),
        Alignment.Center,
    ) { BasicText(label, style = text(20, if (current) Ink.Gold else Ink.Brown, bold = true)) }
}

/** Une action secondaire : un mot souligné, jamais un second gros bouton. */
@Composable
fun Link(label: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(Modifier.pressable(source, true, Role.Button, onClick).padding(vertical = 8.dp)) {
        BasicText(
            label,
            style = text(18, if (hovered) Ink.Gold else Ink.Sail, bold = true)
                .copy(textDecoration = TextDecoration.Underline))
    }
}

enum class Glyph(val label: String) { MINIMIZE("Réduire"), CLOSE("Fermer") }

@Composable
fun WindowButton(glyph: Glyph, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.size(44.dp).pressable(source, true, Role.Button, onClick)
            .semantics { contentDescription = glyph.label }
            .background(
                when {
                    !hovered -> Color.Transparent
                    glyph == Glyph.CLOSE -> Ink.Red
                    else -> Ink.Brown.copy(alpha = .15f)
                }),
        Alignment.Center,
    ) {
        val color = if (hovered && glyph == Glyph.CLOSE) Ink.Sail else Ink.Brown
        Canvas(Modifier.size(15.dp)) {
            val unit = size.width / 5
            when (glyph) {
                Glyph.MINIMIZE -> drawRect(color, Offset(0f, 3 * unit), Size(5 * unit, unit))
                Glyph.CLOSE -> for (i in 0..4) {
                    drawRect(color, Offset(i * unit, i * unit), Size(unit, unit))
                    drawRect(color, Offset((4 - i) * unit, i * unit), Size(unit, unit))
                }
            }
        }
    }
}

/** Une feuille de parchemin pendue par deux bouts de corde. */
@Composable
fun Sheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth()
                .drawBehind { drawRect(Color.Black.copy(alpha = .35f), Offset(6.dp.toPx(), 8.dp.toPx())) }
                .material(Material.Parchment)
                .border(3.dp, Ink.Faded.copy(alpha = .45f))
                .padding(PaddingValues(24.dp, 22.dp)),
            Arrangement.spacedBy(10.dp), content = content)
        for (side in listOf(Alignment.TopStart, Alignment.TopEnd)) {
            Box(
                Modifier.align(side).padding(horizontal = 44.dp).offset(y = (-6).dp)
                    .size(40.dp, 12.dp).material(Material.Rope))
        }
    }
}

/** @param total zéro quand on ne sait pas combien il en reste : la barre ne ment pas, elle attend. */
@Composable
fun Progress(done: Int, total: Int, modifier: Modifier = Modifier) {
    val share = if (total > 0) done / total.toFloat() else null
    Box(
        modifier.height(16.dp).semantics {
            progressBarRangeInfo = share?.let { ProgressBarRangeInfo(it, 0f..1f) }
                ?: ProgressBarRangeInfo.Indeterminate
        }.background(Ink.Edge).padding(3.dp)
    ) {
        if (share != null) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(Color(0xFFC08F3C), size = Size(size.width * share, size.height))
            }
        } else {
            Waiting(Modifier.matchParentSize())
        }
    }
}
