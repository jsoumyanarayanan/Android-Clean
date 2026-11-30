package app.androidclean.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.androidclean.data.AppInfo
import app.androidclean.data.DeviceRepository
import app.androidclean.data.Verdict
import app.androidclean.ui.theme.LocalStatus
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Composable
fun AppIcon(app: AppInfo, repo: DeviceRepository, local: Boolean, size: Dp = 44.dp) {
    val model by produceState<Any?>(null, app.packageName, app.iconStamp) {
        value = withContext(Dispatchers.IO) {
            // Same app installed on this phone -> use its icon straight away.
            repo.localIcon(app.packageName)
                ?: repo.iconFile(app.packageName).takeIf { it.exists() }
        }
    }
    if (model != null) {
        AsyncImage(
            model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                .data(model).memoryCacheKey("${app.packageName}@${app.iconStamp}").build(),
            contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.size(size).clip(RoundedCornerShape(size / 4)),
        )
    } else {
        LetterAvatar(app.displayName, size)
    }
}

@Composable
fun LetterAvatar(name: String, size: Dp) {
    val palette = listOf(
        Color(0xFF0B6E4F), Color(0xFF3D6373), Color(0xFF7D5260), Color(0xFF6750A4),
        Color(0xFF8A5100), Color(0xFF006A6A), Color(0xFF5B5F00), Color(0xFF984061),
    )
    val c = palette[abs(name.hashCode()) % palette.size]
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(c.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?",
            color = c, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
        )
    }
}

enum class Tone { SAFE, WARN, DANGER, INFO, NEUTRAL }

@Composable
fun Pill(text: String, tone: Tone, icon: ImageVector? = null) {
    val s = LocalStatus.current
    val (fg, bg) = when (tone) {
        Tone.SAFE -> s.safe to s.safeBg
        Tone.WARN -> s.warn to s.warnBg
        Tone.DANGER -> s.danger to s.dangerBg
        Tone.INFO -> s.info to s.infoBg
        Tone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant to MaterialTheme.colorScheme.surfaceVariant
    }
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = fg, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

fun Verdict.tone(): Tone = when (this) {
    Verdict.SAFE -> Tone.SAFE
    Verdict.OPTIONAL -> Tone.INFO
    Verdict.EXPERT -> Tone.WARN
    Verdict.KEEP -> Tone.DANGER
    Verdict.UNKNOWN -> Tone.NEUTRAL
    Verdict.USER_APP -> Tone.INFO
}

@Composable
fun StatusDot(tone: Tone, size: Dp = 10.dp) {
    val s = LocalStatus.current
    val c = when (tone) {
        Tone.SAFE -> s.safe; Tone.WARN -> s.warn; Tone.DANGER -> s.danger; Tone.INFO -> s.info
        Tone.NEUTRAL -> MaterialTheme.colorScheme.outline
    }
    Box(Modifier.size(size).clip(CircleShape).background(c))
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
fun SectionTitle(text: String, sub: String? = null) {
    Column {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
