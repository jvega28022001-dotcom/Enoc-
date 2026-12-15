package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.AntiqueGoldBright
import com.example.ui.theme.AntiqueGoldDeep
import com.example.ui.theme.AntiqueSilver
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun EnocEmblem(
    size: Dp = 56.dp,
    modifier: Modifier = Modifier,
) {
    val gold = MaterialTheme.colorScheme.primary
    val silver = MaterialTheme.colorScheme.secondary
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height
            val inset = w * 0.08f
            val cut = w * 0.24f
            val octagon = Path().apply {
                moveTo(cut, inset)
                lineTo(w - cut, inset)
                lineTo(w - inset, cut)
                lineTo(w - inset, h - cut)
                lineTo(w - cut, h - inset)
                lineTo(cut, h - inset)
                lineTo(inset, h - cut)
                lineTo(inset, cut)
                close()
            }
            drawPath(
                path = octagon,
                brush = Brush.linearGradient(
                    colors = listOf(gold.copy(alpha = 0.22f), silver.copy(alpha = 0.12f)),
                    start = Offset.Zero,
                    end = Offset(w, h),
                ),
            )
            drawPath(
                path = octagon,
                brush = Brush.linearGradient(
                    colors = listOf(silver, gold),
                    start = Offset.Zero,
                    end = Offset(w, h),
                ),
                style = Stroke(width = w * 0.045f),
            )
        }
        Text(
            text = "E",
            style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = (size.value * 0.44f).sp,
                fontWeight = FontWeight.Bold,
            ),
            color = gold,
        )
    }
}

@Composable
fun GoldSilverDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        AntiqueSilver.copy(alpha = 0.45f),
                        AntiqueGold.copy(alpha = 0.75f),
                        AntiqueSilver.copy(alpha = 0.45f),
                        Color.Transparent,
                    )
                )
            )
    )
}

@Composable
fun MetallicBadge(
    text: String,
    icon: ImageVector? = null,
    accentGold: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val accent = if (accentGold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    val bg = if (accentGold) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(0.75.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun EnocEmptyState(
    icon: ImageVector = Icons.Outlined.AutoAwesome,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            AntiqueGoldDeep.copy(alpha = 0.25f),
                            AntiqueSilver.copy(alpha = 0.16f),
                        )
                    )
                )
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Clean lightweight Markdown renderer supporting headings, bold, inline code, bullets, and code fences.
 */
@Composable
fun FormattedAiText(
    text: String,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    val lines = text.split("\n")
    val blocks = mutableListOf<Pair<Boolean, String>>() // isCodeBlock to content
    var inCode = false
    val current = StringBuilder()

    for (line in lines) {
        if (line.trim().startsWith("```")) {
            if (current.isNotEmpty()) {
                blocks.add(inCode to current.toString().trimEnd())
                current.clear()
            }
            inCode = !inCode
        } else {
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
    }
    if (current.isNotEmpty()) {
        blocks.add(inCode to current.toString().trimEnd())
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { (isCode, blockText) ->
            if (isCode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = androidx.compose.foundation.BorderStroke(
                        0.75.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = blockText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            lineHeight = 19.sp,
                        ),
                        color = AntiqueGoldBright.takeIf { MaterialTheme.colorScheme.background.red < 0.2f }
                            ?: MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                val annotated = buildAnnotatedString {
                    val blockLines = blockText.split("\n")
                    blockLines.forEachIndexed { idx, rawLine ->
                        if (idx > 0) append('\n')
                        val trimmed = rawLine.trimStart()
                        when {
                            trimmed.startsWith("### ") -> {
                                withStyle(
                                    SpanStyle(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        color = AntiqueGold,
                                    )
                                ) {
                                    appendInlineMarkdown(trimmed.removePrefix("### "))
                                }
                            }
                            trimmed.startsWith("## ") -> {
                                withStyle(
                                    SpanStyle(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = AntiqueGold,
                                    )
                                ) {
                                    appendInlineMarkdown(trimmed.removePrefix("## "))
                                }
                            }
                            trimmed.startsWith("# ") -> {
                                withStyle(
                                    SpanStyle(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        color = AntiqueGold,
                                    )
                                ) {
                                    appendInlineMarkdown(trimmed.removePrefix("# "))
                                }
                            }
                            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                                append("•  ")
                                appendInlineMarkdown(trimmed.drop(2))
                            }
                            else -> {
                                appendInlineMarkdown(rawLine)
                            }
                        }
                    }
                }
                Text(
                    text = annotated,
                    style = MaterialTheme.typography.bodyLarge,
                    color = textColor,
                )
            }
        }
    }
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendInlineMarkdown(line: String) {
    var i = 0
    while (i < line.length) {
        if (i + 1 < line.length && line[i] == '*' && line[i + 1] == '*') {
            val end = line.indexOf("**", i + 2)
            if (end != -1) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(line.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }
        if (line[i] == '`') {
            val end = line.indexOf('`', i + 1)
            if (end != -1) {
                withStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        color = AntiqueGold,
                    )
                ) {
                    append(line.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }
        append(line[i])
        i++
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CitedSourcesStrip(
    title: String,
    sources: List<String>,
    modifier: Modifier = Modifier,
) {
    if (sources.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            sources.take(6).forEach { source ->
                val isLibrary = source.startsWith("Biblioteca:")
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isLibrary) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    },
                    border = androidx.compose.foundation.BorderStroke(
                        0.6.dp,
                        (if (isLibrary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary)
                            .copy(alpha = 0.45f),
                    ),
                ) {
                    Text(
                        text = source.take(54),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}
