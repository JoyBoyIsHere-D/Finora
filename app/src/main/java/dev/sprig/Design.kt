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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Pine = Color(0xFF114E42)
private val Mint = Color(0xFFBFEF9D)
internal val NightSky = Color(0xFF101110)
internal val Moonlight = Color(0xFFF3F5EF)
internal val DistantHills = Color(0xFF19974B)
internal val NearHills = Color(0xFF0B542D)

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

@OptIn(ExperimentalTextApi::class)
private val Jakarta = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(
            R.font.plus_jakarta_sans, weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
        )
    }
)

val FinoraTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Jakarta),
        displayMedium = displayMedium.copy(fontFamily = Jakarta),
        displaySmall = displaySmall.copy(fontFamily = Jakarta),
        headlineLarge = headlineLarge.copy(fontFamily = Jakarta),
        headlineMedium = headlineMedium.copy(fontFamily = Jakarta),
        headlineSmall = headlineSmall.copy(fontFamily = Jakarta),
        titleLarge = titleLarge.copy(fontFamily = Jakarta),
        titleMedium = titleMedium.copy(fontFamily = Jakarta),
        titleSmall = titleSmall.copy(fontFamily = Jakarta),
        bodyLarge = bodyLarge.copy(fontFamily = Jakarta),
        bodyMedium = bodyMedium.copy(fontFamily = Jakarta),
        bodySmall = bodySmall.copy(fontFamily = Jakarta),
        labelLarge = labelLarge.copy(fontFamily = Jakarta),
        labelMedium = labelMedium.copy(fontFamily = Jakarta),
        labelSmall = labelSmall.copy(fontFamily = Jakarta)
    )
}

val FinoraDark = darkColorScheme(
    primary = Color(0xFF46DF80), onPrimary = Color(0xFF052510),
    primaryContainer = Color(0xFF134528), onPrimaryContainer = Color(0xFFC6F9D5),
    secondary = Color(0xFFF3F5EF), onSecondary = Color(0xFF161916),
    secondaryContainer = Color(0xFF173C25), onSecondaryContainer = Color(0xFF77F29C),
    tertiary = Moonlight, onTertiary = Color(0xFF422D0C),
    tertiaryContainer = Color(0xFF594222), onTertiaryContainer = Color(0xFFFFE6BD),
    background = Color(0xFF0F0F0F), onBackground = Color(0xFFF3F5EF),
    surface = Color(0xFF1B1C1B), onSurface = Color(0xFFF3F5EF),
    surfaceDim = Color(0xFF121312), surfaceBright = Color(0xFF393B39),
    surfaceContainerLowest = Color(0xFF090909), surfaceContainerLow = Color(0xFF171817),
    surfaceContainer = Color(0xFF222422), surfaceContainerHigh = Color(0xFF292C29),
    surfaceContainerHighest = Color(0xFF353735), surfaceTint = Color(0xFF8B938C),
    surfaceVariant = Color(0xFF353735), onSurfaceVariant = Color(0xFFBDBFBD),
    outline = Color(0xFF858A85), outlineVariant = Color(0xFF414441),
    inverseSurface = Color(0xFFF3F5EF), inverseOnSurface = Color(0xFF161816),
    inversePrimary = Pine, error = Color(0xFFFF9385), onError = Color(0xFF551912)
)

internal val DetailAccent: Color
    @Composable get() = if (isSystemInDarkTheme()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary

private val EmeraldFinish = Brush.linearGradient(
    0f to Color(0xFF24563F),
    0.32f to Color(0xFF103A2B),
    0.55f to Color(0xFF1D5039),
    0.67f to Color(0xFF35664D),
    0.78f to Color(0xFF21543B),
    1f to Color(0xFF0B3024)
)

private val EmeraldRim = Brush.linearGradient(
    0f to Color(0x8096DEB0),
    0.42f to Color(0x1552AA77),
    0.7f to Color(0x75BCF3CD),
    1f to Color(0x2247AE75)
)

private val BalanceLabel: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFFDCF1E3) else Color(0xFFCBE4DA)

val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val Positive: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF43DF80) else MaterialTheme.colorScheme.secondary
val Negative: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFF8276) else Color(0xFFC62828)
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
    val shape = RoundedCornerShape(28.dp)
    val card = Modifier.fillMaxWidth().clip(shape)
    Box(if (dark) card.background(EmeraldFinish).border(1.dp, EmeraldRim, shape) else card.background(Pine)) {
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
                    color = if (dark) Color(0xFFFFDBBE) else Color(0xFFFFC6A1), fontSize = 12.sp, lineHeight = 16.sp,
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
                    FlowTotal("Income", income, Icons.Rounded.SouthWest, if (dark) Color(0xFF88F7AF) else Mint, cell)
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
        val center = Offset(w * .70f, h * .35f)
        val radius = w * .115f
        if (dark) {
            val disc = Path().apply { addOval(Rect(center, radius)) }
            val shadow = Path().apply {
                addOval(Rect(center + Offset(radius * .43f, -radius * .38f), radius * .93f))
            }
            drawPath(Path.combine(PathOperation.Difference, disc, shadow), Moonlight)
            drawCircle(Moonlight, 1.3.dp.toPx(), Offset(w * .42f, h * .38f))
            drawCircle(Moonlight, 0.9.dp.toPx(), Offset(w * .54f, h * .19f))
            drawCircle(Moonlight, 1.dp.toPx(), Offset(w * .87f, h * .24f))
        } else {
            drawCircle(Mint, radius, center)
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
        hill(.02f, .40f, .35f, if (dark) Color(0xFF468060) else Color(0xFF39836B))
        hill(.22f, .74f, .49f, if (dark) Color(0xFF286044) else Color(0xFF236857))
        for ((x, y) in listOf(.72f to .57f, .81f to .48f, .89f to .60f)) {
            drawOval(if (dark) Color(0xFF103A2B) else Pine, Offset(w * x, h * y), Size(.055f * w, .35f * h))
        }
        hill(.33f, .82f, .76f, if (dark) Color(0xFF194B35) else Color(0xFF155747))
    }
}
