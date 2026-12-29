package ca.gamegrid.games.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.gamegrid.games.R
import ca.gamegrid.games.core.ManagedGame

// GameGrid's look, the same as on the website: navy, light blue, the red of the seams and the Barlow fonts.

val Navy = Color(0xFF0B2545)
val Navy2 = Color(0xFF13315C)
val SkyBlue = Color(0xFF8ECAE6)
val SeamRed = Color(0xFFD62F3C)
val BallparkBlue = Color(0xFF1D5FBF)
private val LogoRed = Color(0xFFE63946)
private val Led = Color(0xFFFFD166)
private val LedBoard = Color(0xFF07172C)

private val Barlow = FontFamily(Font(R.font.barlow_regular), Font(R.font.barlow_medium, FontWeight.Medium), Font(R.font.barlow_semibold, FontWeight.SemiBold))
/** For headings, scores, numbers and buttons. */
val Condensed = FontFamily(Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold), Font(R.font.barlow_condensed_bold, FontWeight.Bold))

private val type = Typography().run {
    fun TextStyle.barlow() = copy(fontFamily = Barlow, letterSpacing = 0.sp)
    fun TextStyle.condensed(weight: FontWeight = FontWeight.Bold) = copy(fontFamily = Condensed, fontWeight = weight, letterSpacing = 0.2.sp)
    copy(displayLarge.condensed(), displayMedium.condensed(), displaySmall.condensed(), headlineLarge.condensed(), headlineMedium.condensed(), headlineSmall.condensed(),
        titleLarge.condensed(), titleMedium.barlow().copy(fontSize = 17.sp), titleSmall.barlow(), bodyLarge.barlow(), bodyMedium.barlow(), bodySmall.barlow().copy(fontSize = 13.sp),
        labelLarge.barlow().copy(fontWeight = FontWeight.SemiBold), labelMedium.barlow(), labelSmall.barlow())
}

private val light = lightColorScheme(primary = SeamRed, onPrimary = Color.White, secondary = BallparkBlue, secondaryContainer = Color(0xFFE6ECF4), onSecondaryContainer = Navy,
    background = Color(0xFFF3F6FA), surface = Color(0xFFF3F6FA), onBackground = Color(0xFF0F1B2D), onSurface = Color(0xFF0F1B2D), onSurfaceVariant = Color(0xFF5D6B80),
    surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color.White,
    outline = Color(0xFF8393AB), outlineVariant = Color(0xFFD9E1EC))
private val dark = darkColorScheme(primary = Color(0xFFFF8A90), onPrimary = Color(0xFF4A0008), secondary = Color(0xFF8EC5FF), secondaryContainer = Color(0xFF1D3A5F), onSecondaryContainer = Color(0xFFDCE9FA),
    background = LedBoard, surface = LedBoard, onBackground = Color(0xFFF1F5FB), onSurface = Color(0xFFF1F5FB), onSurfaceVariant = Color(0xFF9FB4CF),
    surfaceContainerLow = Color(0xFF0F2746), surfaceContainer = Color(0xFF14305A), surfaceContainerHigh = Color(0xFF14305A), surfaceContainerHighest = Color(0xFF14305A),
    outline = Color(0xFF6F8AAE), outlineVariant = Color(0xFF2A4870))

@Composable
fun GameGridTheme(content: @Composable () -> Unit) = MaterialTheme(if (isSystemInDarkTheme()) dark else light,
    shapes = Shapes(extraSmall = RoundedCornerShape(11.dp), medium = RoundedCornerShape(16.dp)), typography = type, content = content)

/** Text that belongs to a drawing and shouldn't grow with the phone's font size. */
@Composable
private fun fixed(size: Dp) = with(LocalDensity.current) { size.toSp() }

/** The GameGrid mark and the name, for on navy. */
@Composable
fun BrandLogo(modifier: Modifier = Modifier, size: Dp = 32.dp) {
    Row(modifier.clearAndSetSemantics { contentDescription = "GameGrid" }, Arrangement.spacedBy(size * 0.28f), Alignment.CenterVertically) {
        Image(painterResource(R.drawable.brand_mark), null, Modifier.size(size).clip(RoundedCornerShape(size * 0.23f)))
        Text(buildAnnotatedString {
            append("Game")
            withStyle(SpanStyle(SkyBlue)) { append("Grid") }
        }, color = Color.White, fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = fixed(size * 0.72f), lineHeight = fixed(size * 0.8f), maxLines = 1)
    }
}

/** Navy with the lines of a ballpark seen from above: behind the sign-in form and the scoreboard. */
fun Modifier.ballpark(landscape: Boolean = false) = clipToBounds().drawBehind {
    drawRect(Brush.linearGradient(listOf(Color(0xFF1B4A87), Navy2, Navy, LedBoard)))
    // the field is 340 high, from the fence to home plate; on a scoreboard the diamond fills it
    val scale = if (landscape) maxOf(size.width / 1200, size.height / 300) else maxOf(size.width / 600, size.height / 560)
    withTransform({
        translate(size.width / 2, size.height / 2)
        scale(scale, scale, Offset.Zero)
        translate(-600f, if (landscape) -150f else -120f)
    }) { ballparkLines(if (landscape) 0.7f else 0.45f) }
}

/** The fence, the foul lines, the infield and the diamond with its bases, as on the website. */
private fun DrawScope.ballparkLines(strength: Float) {
    fun white(alpha: Float) = Color.White.copy(alpha = alpha * strength)
    fun red(alpha: Float) = LogoRed.copy(alpha = alpha * strength)
    fun dirt(alpha: Float) = Color(0xFFD68C5A).copy(alpha = alpha * strength)
    fun shape(close: Boolean = true, draw: Path.() -> Unit) = Path().apply { draw(); if (close) close() }
    val home = Offset(600f, 286f)

    drawPath(shape(close = false) { moveTo(190f, 95f); quadraticTo(600f, -190f, 1010f, 95f) }, white(0.22f), style = Stroke(4f))
    drawLine(white(0.3f), home, Offset(300f, -14f), 2.5f)
    drawLine(white(0.3f), home, Offset(900f, -14f), 2.5f)

    val infield = shape { moveTo(home.x, home.y); arcTo(Rect(Offset(600f, 249f), 185f), 216.87f, 106.26f, false) }
    drawPath(infield, dirt(0.13f))
    drawPath(infield, red(0.4f), style = Stroke(2f))
    val diamond = shape { moveTo(home.x, home.y); lineTo(700f, 186f); lineTo(600f, 86f); lineTo(500f, 186f) }
    drawPath(diamond, Color(0xFF60C88C).copy(alpha = 0.1f * strength))
    drawPath(diamond, white(0.28f), style = Stroke(2f))

    drawCircle(dirt(0.22f), 16f, Offset(600f, 190f))
    drawCircle(red(0.45f), 16f, Offset(600f, 190f), style = Stroke(2f))
    for (base in listOf(Offset(700f, 186f), Offset(600f, 86f), Offset(500f, 186f))) {
        drawPath(shape { moveTo(base.x, base.y - 10); lineTo(base.x + 10, base.y); lineTo(base.x, base.y + 10); lineTo(base.x - 10, base.y) }, white(0.75f))
    }
    drawPath(shape { moveTo(592f, 274f); lineTo(608f, 274f); lineTo(608f, 282f); lineTo(600f, 290f); lineTo(592f, 282f) }, white(0.75f))
}

/** A team's short name on a round badge: dark for the home team, white for the visitors. */
@Composable
fun Crest(side: ManagedGame.Side, home: Boolean, size: Dp = 32.dp) {
    val short = side.abbreviation ?: side.name.split(" ").filter { it.isNotEmpty() }.take(3).joinToString("") { it.take(1) }.uppercase()
    Box(Modifier.size(size).background(if (home) Navy2 else Color.White, CircleShape).border(maxOf(1.dp, size / 26), if (home) SkyBlue.copy(alpha = 0.6f) else Navy.copy(alpha = 0.75f), CircleShape)
        .clearAndSetSemantics {}, Alignment.Center) {
        val text = fixed(size * if (short.length > 3) 0.32f else 0.42f)
        Text(short, color = if (home) Color.White else Navy, fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = text, lineHeight = text, maxLines = 1)
    }
}

/** One side's runs on the scoreboard. */
@Composable
fun LedNumber(value: Int) {
    Box(Modifier.background(LedBoard, RoundedCornerShape(10.dp)).border(1.dp, Color(0xFF2F5488), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 3.dp).widthIn(min = 38.dp), Alignment.Center) {
        Text("$value", color = Led, style = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = fixed(44.dp), lineHeight = fixed(48.dp), shadow = Shadow(Led.copy(alpha = 0.55f), blurRadius = 22f)), maxLines = 1)
    }
}

/** A heading in capitals; screen readers get it as written. */
@Composable
fun Heading(title: String, modifier: Modifier = Modifier) =
    Text(title.uppercase(), modifier.clearAndSetSemantics { text = AnnotatedString(title); heading() }, color = MaterialTheme.colorScheme.onSecondaryContainer,
        fontFamily = Condensed, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, letterSpacing = 0.3.sp)

/** Capitals on the scoreboard. */
@Composable
fun BoardText(words: String, color: Color, size: TextUnit) =
    Text(words.uppercase(), Modifier.clearAndSetSemantics { text = AnnotatedString(words) }, color = color, fontFamily = Condensed, fontWeight = FontWeight.Bold,
        fontSize = size, lineHeight = size * 1.1f, letterSpacing = 0.4.sp, textAlign = TextAlign.Center)

/** The navy bar on top of every screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrandBar(title: @Composable () -> Unit, navigation: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {}) =
    TopAppBar(title, navigationIcon = navigation, actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy, scrolledContainerColor = Navy, titleContentColor = Color.White))

@Composable
fun BarTitle(text: String) = Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)

@Composable
fun BarButton(text: String, onClick: () -> Unit, enabled: Boolean = true, strong: Boolean = false) =
    TextButton(onClick, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = if (strong) Color.White else SkyBlue, disabledContentColor = Color.White.copy(alpha = 0.45f))) {
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }

/** A few values next to each other, one of them chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Segments(options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier) {
    val chosen = if (isSystemInDarkTheme()) BallparkBlue else Navy
    val colors = SegmentedButtonDefaults.colors(activeContainerColor = chosen, activeContentColor = Color.White, activeBorderColor = chosen,
        inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow, inactiveContentColor = MaterialTheme.colorScheme.onSecondaryContainer, inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant)
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (option, label) ->
            SegmentedButton(value == option, { onChange(option) }, SegmentedButtonDefaults.itemShape(i, options.size, RoundedCornerShape(11.dp)), colors = colors, icon = {}) { Text(label) }
        }
    }
}
