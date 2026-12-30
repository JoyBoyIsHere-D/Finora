package dev.sprig

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Pine = Color(0xFF114E42)
private val Mint = Color(0xFFBFEF9D)
internal val NightSky = Color(0xFF253047)
internal val Moonlight = Color(0xFFFFE3AE)
internal val DistantHills = Color(0xFF536B93)
internal val NearHills = Color(0xFF35496B)

val FinoraLight = lightColorScheme(
    primary = Pine, onPrimary = Color.White, primaryContainer = Mint, onPrimaryContainer = Pine,
    secondary = Color(0xFF08785B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9F0DC), onSecondaryContainer = Pine,
    background = Color(0xFFF4F6F1), onBackground = Color(0xFF192E27),
    surface = Color.White, onSurface = Color(0xFF192E27),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF2F6F2), surfaceContainerHigh = Color(0xFFF0F5EF),
    surfaceContainerHighest = Color(0xFFE2EBE4),
    surfaceVariant = Color(0xFFE6EEE6), onSurfaceVariant = Color(0xFF586B62),
    outline = Color(0xFF778A80), outlineVariant = Color(0xFFDBE3DD), error = Color(0xFFB7432B)
)

val FinoraDark = darkColorScheme(
    primary = Color(0xFF89D6B2), onPrimary = Color(0xFF0D3528),
    primaryContainer = Color(0xFF25483E), onPrimaryContainer = Color(0xFFC0EBD7),
    secondary = Color(0xFFA6BFEA), onSecondary = Color(0xFF162E50),
    secondaryContainer = Color(0xFF35445B), onSecondaryContainer = Color(0xFFDCE8FF),
    tertiary = Moonlight, onTertiary = Color(0xFF422D0C),
    tertiaryContainer = Color(0xFF594222), onTertiaryContainer = Color(0xFFFFE6BD),
    background = Color(0xFF111318), onBackground = Color(0xFFE8EAF0),
    surface = Color(0xFF1C2027), onSurface = Color(0xFFE8EAF0),
    surfaceDim = Color(0xFF15181E), surfaceBright = Color(0xFF383E49),
    surfaceContainerLowest = Color(0xFF0D0F13), surfaceContainerLow = Color(0xFF191D24),
    surfaceContainer = Color(0xFF222730), surfaceContainerHigh = Color(0xFF2B313C),
    surfaceContainerHighest = Color(0xFF353C48), surfaceTint = Color(0xFFA6BFEA),
    surfaceVariant = Color(0xFF353C48), onSurfaceVariant = Color(0xFFADB5C3),
    outline = Color(0xFF8892A2), outlineVariant = Color(0xFF404753),
    inverseSurface = Color(0xFFE3E6ED), inverseOnSurface = Color(0xFF1B2028),
    inversePrimary = Pine, error = Color(0xFFFFA398), onError = Color(0xFF551912)
)

internal val DetailAccent: Color
    @Composable get() = if (isSystemInDarkTheme()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary

private val BalanceLabel: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFFCAD4E6) else Color(0xFFCBE4DA)

val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val Positive: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF79D8A7) else MaterialTheme.colorScheme.secondary
val Negative: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFF8585) else Color(0xFFC62828)
val Coral: Color @Composable get() = MaterialTheme.colorScheme.error

data class Badge(val icon: ImageVector, val color: Color, val emoji: String? = null)
fun categoryBadge(symbol: String): Badge {
    val style = categorySymbols[symbol]
    return Badge(Icons.Rounded.Category, style?.let { Color(it.tint) } ?: MutedBadge, style?.emoji ?: symbol)
}

private val MutedBadge = Color(0xFF81958B)

fun Category.badge() = categoryBadge(symbol)

@Composable
internal fun CategoryChoiceIcon(
    badge: Badge,
    selected: Boolean,
    modifier: Modifier = Modifier,
    diameter: Dp = 48.dp
) {
    val glyph = requireNotNull(badge.emoji)
    val outline = if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier
    Box(
        modifier.size(diameter)
            .background(badge.color.copy(alpha = if (selected) 0.28f else 0.16f), CircleShape)
            .then(outline),
        contentAlignment = Alignment.Center
    ) {
        // Scale the emoji with its fixed-size circle, independently of the category label.
        val size = badgeTextSize(glyph, diameter)
        Text(
            glyph, Modifier.clearAndSetSemantics {},
            fontSize = size, lineHeight = size, maxLines = 1, color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun badgeTextSize(glyph: String, diameter: Dp) = with(LocalDensity.current) {
    val scale = if (glyph.startsWith("#")) minOf(0.32f, 1.35f / glyph.length) else 0.56f
    (diameter * scale).toSp()
}

@Composable
fun BadgeIcon(badge: Badge, compact: Boolean = false) {
    val diameter = if (compact) 28.dp else 42.dp
    Box(
        Modifier.size(diameter)
            .background(badge.color.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (badge.emoji != null) {
            val size = badgeTextSize(badge.emoji, diameter)
            Text(
                badge.emoji, Modifier.clearAndSetSemantics {},
                fontSize = size, lineHeight = size, maxLines = 1
            )
        } else {
            Icon(badge.icon, null, tint = badge.color, modifier = Modifier.size(if (compact) 16.dp else 22.dp))
        }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

// Give a long value its own line instead of squeezing the label to a few characters.
@Composable
internal fun LabelAndValue(
    label: @Composable () -> Unit,
    value: @Composable () -> Unit
) {
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            Box { label() }
            Box { value() }
        }
    ) { children, constraints ->
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val trailing = children[1].measure(loose)
        val remaining = width - trailing.width - 10.dp.roundToPx()
        val split = remaining < (108.dp * fontScale).roundToPx()
        val leading = children[0].measure(loose.copy(maxWidth = if (split) width else remaining))
        val gap = 4.dp.roundToPx()
        val height = if (split) leading.height + gap + trailing.height else maxOf(leading.height, trailing.height)
        layout(width, height) {
            if (split) {
                leading.placeRelative(0, 0)
                trailing.placeRelative(0, leading.height + gap)
            } else {
                leading.placeRelative(0, (height - leading.height) / 2)
                trailing.placeRelative(width - trailing.width, (height - trailing.height) / 2)
            }
        }
    }
}

@Composable
fun Heading(title: String, action: String? = null, onClick: () -> Unit = {}) {
    val heading: @Composable () -> Unit = {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    }
    if (action == null) heading()
    else LabelAndValue(heading) { TextButton(onClick = onClick) { Text(action) } }
}

@Composable
fun DetailRow(
    badge: Badge,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    status: String? = null,
    end: @Composable () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BadgeIcon(badge)
        LabelAndValue(label = {
            Column {
                Text(title, fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (status != null) Text(status, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                if (subtitle != null) Text(subtitle, color = Muted, fontSize = 13.sp)
            }
        }, value = end)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BalanceCard(balances: HomeBalances, summary: Summary) {
    val dark = isSystemInDarkTheme()
    val background = if (dark) NightSky else Pine
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(background)) {
        Landscape(Modifier.align(Alignment.TopEnd).size(146.dp, 112.dp), dark)
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Total balance", color = BalanceLabel, fontSize = 14.sp)
                if (balances.isNegative) {
                    Icon(
                        Icons.Rounded.Flag, "Negative cash and bank balance",
                        modifier = Modifier.size(18.dp), tint = Color(0xFFFF9287)
                    )
                }
            }
            val amount = displayMoney(balances.cashAndBank)
            Text(
                amount, color = Color.White, fontWeight = FontWeight.SemiBold,
                fontSize = when {
                    amount.length < 11 -> 34.sp
                    amount.length < 16 -> 25.sp
                    else -> 20.sp
                },
                modifier = Modifier.padding(top = 4.dp)
            )
            if (balances.creditOwed > 0) {
                Text(
                    "${displayMoney(-balances.creditOwed)} Credit",
                    color = Color(0xFFFFC6A1), fontSize = 12.sp, lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
                )
            } else {
                Spacer(Modifier.height(22.dp))
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                val income = displayMoney(summary.income)
                val spent = displayMoney(summary.spent)
                val longest = maxOf(income.length, spent.length, 7)
                val stack = maxWidth < with(LocalDensity.current) { 17.sp.toDp() * (longest * 1.2f) } + 12.dp
                val cell = if (stack) Modifier.fillMaxWidth() else Modifier.width((maxWidth - 12.dp) / 2)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FlowTotal("Income", income, Icons.Rounded.SouthWest, if (dark) Positive else Mint, cell)
                    FlowTotal("Spent", spent, Icons.Rounded.NorthEast, Color(0xFFFFB694), cell)
                }
            }
        }
    }
}

@Composable
private fun FlowTotal(label: String, total: String, icon: ImageVector, tint: Color, modifier: Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
            Text(label, color = BalanceLabel, fontSize = 13.sp, modifier = Modifier.padding(start = 5.dp))
        }
        Text(total, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = Color.White)
    }
}

@Composable
private fun Landscape(modifier: Modifier, dark: Boolean) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sky = if (dark) NightSky else Pine
        drawCircle(if (dark) Moonlight else Mint, w * .115f, Offset(w * .70f, h * .35f))
        if (dark) {
            drawCircle(sky, w * .105f, Offset(w * .75f, h * .30f))
            drawCircle(Moonlight, 1.4.dp.toPx(), Offset(w * .38f, h * .45f))
            drawCircle(Moonlight, 1.dp.toPx(), Offset(w * .53f, h * .22f))
            drawCircle(Moonlight, 1.dp.toPx(), Offset(w * .9f, h * .19f))
        }
        fun hill(start: Float, end: Float, peak: Float, shade: Color) {
            val path = Path().apply {
                moveTo(w * start, h)
                cubicTo(w * .55f, h * .9f, w * .80f, peak * h, w, end * h)
                lineTo(w, h)
                close()
            }
            drawPath(path, shade)
        }
        hill(.02f, .40f, .35f, if (dark) DistantHills else Color(0xFF39836B))
        hill(.22f, .74f, .49f, if (dark) NearHills else Color(0xFF236857))
        for ((x, y) in listOf(.72f to .57f, .81f to .48f, .89f to .60f)) {
            drawOval(sky, Offset(w * x, h * y), Size(.055f * w, .35f * h))
        }
        hill(.33f, .82f, .76f, if (dark) Color(0xFF2B3C59) else Color(0xFF155747))
    }
}
