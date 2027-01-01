package fr.gabinsimond.waterline.launcher.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import fr.gabinsimond.waterline.launcher.state.Tint

private val Corner = RoundedCornerShape(14.dp)

/** Ce qui se clique partagé par tous : main au survol, cadre clair au clavier. */
@Composable
fun Modifier.pressable(
    source: MutableInteractionSource, enabled: Boolean, role: Role, shape: Shape = Corner, onClick: () -> Unit,
): Modifier {
    val focused by source.collectIsFocusedAsState()
    return this
        .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
        .then(if (focused) Modifier.border(2.dp, Ink.Sail, shape) else Modifier)
        .clip(shape)
        .clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
}

/** Le grand bouton. Il n'y en a qu'un dans la fenêtre, et c'est la seule grande surface dorée. */
@Composable
fun BigButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    val fill by animateColorAsState(if (!enabled) Ink.Veil else if (hovered) Ink.Glow else Ink.Gold)
    Box(
        modifier.height(72.dp)
            .offset(y = if (pressed) 2.dp else 0.dp)
            .pressable(source, enabled, Role.Button, CircleShape, onClick)
            .background(fill, CircleShape),
        Alignment.Center,
    ) { BasicText(label, style = gothic(36, if (enabled) Ink.Bark else Ink.Mist)) }
}

/** Une action ordinaire. */
@Composable
fun SmallButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.height(40.dp)
            .pressable(source, enabled, Role.Button, onClick = onClick)
            .background(if (hovered && enabled) Ink.Line else Ink.Veil, Corner)
            .padding(horizontal = 16.dp),
        Alignment.Center,
    ) { BasicText(label, style = text(16, if (enabled) Ink.Sail else Ink.Mist.copy(alpha = .5f), bold = true)) }
}

@Composable
fun Tab(label: String, current: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.height(40.dp)
            .pressable(source, true, Role.Tab, CircleShape, onClick)
            .semantics { selected = current }
            .background(if (current) Ink.Sail else Color.Transparent, CircleShape)
            .padding(horizontal = 18.dp),
        Alignment.Center,
    ) { BasicText(label, style = text(17, if (current) Ink.Night else if (hovered) Ink.Sail else Ink.Mist, bold = true)) }
}

/** Une action secondaire : un mot, jamais un second gros bouton. */
@Composable
fun Link(label: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(Modifier.pressable(source, true, Role.Button, onClick = onClick).padding(vertical = 6.dp)) {
        BasicText(label, style = text(16, if (hovered) Ink.Glow else Ink.Gold, bold = true))
    }
}

/** Oui ou non, avec ce que ça change écrit à côté. */
@Composable
fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val slide by animateFloatAsState(if (on) 1f else 0f)
    Row(
        Modifier.height(40.dp).pressable(source, true, Role.Switch) { onChange(!on) }
            .semantics { toggleableState = ToggleableState(on) },
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(46.dp, 26.dp)) {
            drawRoundRect(if (on) Ink.Gold else Ink.Line, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
            val radius = size.height / 2 - 4.dp.toPx()
            val from = size.height / 2
            drawCircle(if (on) Ink.Bark else Ink.Sail, radius, Offset(from + (size.width - 2 * from) * slide, from))
        }
        BasicText(label, style = text(18))
    }
}

/** Un nombre que l'on change d'un cran. */
@Composable
fun Stepper(value: Int, range: IntRange, unit: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SmallButton("−", value > range.first) { onChange(value - 1) }
        Box(Modifier.width(76.dp), Alignment.Center) { BasicText("$value $unit", style = text(18, bold = true)) }
        SmallButton("+", value < range.last) { onChange(value + 1) }
    }
}

/** Un choix parmi quelques mots. Celui qu'on a est plein. */
@Composable
fun Choice(label: String, current: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.height(40.dp).pressable(source, enabled, Role.RadioButton, onClick = onClick)
            .semantics { selected = current }
            .background(if (current) Ink.Sail else if (hovered && enabled) Ink.Line else Ink.Veil, Corner)
            .padding(horizontal = 16.dp),
        Alignment.Center,
    ) {
        BasicText(label, style = text(
            16, if (current) Ink.Night else if (enabled) Ink.Sail else Ink.Mist.copy(alpha = .5f), bold = true))
    }
}

/** Une couleur à choisir. Celle qu'on porte est cerclée d'or. */
@Composable
fun Swatch(tint: Tint, worn: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.size(40.dp).pressable(source, enabled, Role.RadioButton, CircleShape, onClick)
            .semantics { contentDescription = tint.label; selected = worn }
            .border(3.dp, if (worn) Ink.Gold else if (hovered && enabled) Ink.Sail else Ink.Line, CircleShape)
            .padding(6.dp).background(Color(0xFF000000.toInt() or tint.patch), CircleShape))
}

enum class Glyph(val label: String) { MINIMIZE("Réduire"), CLOSE("Fermer") }

@Composable
fun WindowButton(glyph: Glyph, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.size(40.dp).pressable(source, true, Role.Button, CircleShape, onClick)
            .semantics { contentDescription = glyph.label }
            .background(if (hovered) Ink.Line else Color.Transparent, CircleShape),
        Alignment.Center,
    ) {
        Canvas(Modifier.size(12.dp)) {
            val stroke = 2.dp.toPx()
            val (w, h) = size.width to size.height
            when (glyph) {
                Glyph.MINIMIZE -> drawLine(Ink.Sail, Offset(0f, h / 2), Offset(w, h / 2), stroke, StrokeCap.Round)
                Glyph.CLOSE -> {
                    drawLine(Ink.Sail, Offset.Zero, Offset(w, h), stroke, StrokeCap.Round)
                    drawLine(Ink.Sail, Offset(w, 0f), Offset(0f, h), stroke, StrokeCap.Round)
                }
            }
        }
    }
}

/** @param total zéro quand on ne sait pas combien il en reste : la barre ne ment pas, elle attend. */
@Composable
fun Progress(done: Int, total: Int, modifier: Modifier = Modifier) {
    val share = if (total > 0) done / total.toFloat() else null
    Box(
        modifier.height(6.dp).semantics {
            progressBarRangeInfo = share?.let { ProgressBarRangeInfo(it, 0f..1f) }
                ?: ProgressBarRangeInfo.Indeterminate
        }.clip(CircleShape).background(Ink.Line)
    ) {
        if (share != null) {
            Canvas(Modifier.matchParentSize()) { drawRect(Ink.Gold, size = Size(size.width * share, size.height)) }
        } else {
            Waiting(Modifier.matchParentSize())
        }
    }
}
