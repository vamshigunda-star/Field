package com.vamshi.field.ui.dashboard.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vamshi.field.R
import com.vamshi.field.ui.theme.ElectricBlue
import com.vamshi.field.ui.theme.FieldTheme
import com.vamshi.field.ui.util.countOf
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Home's header (design.md §15): the illustrated banner from the ui-lab mockup with live text.
 *
 * The art (`res/drawable-nodpi/home_header_art.webp`, 2000 × 1000) is the mockup with its text,
 * logo and gear painted out. Everything a coach reads is drawn here, so the name, date and counts
 * are always theirs. Sizes are fractions of the banner's width, measured off the mockup, so a
 * phone and a tablet both keep its proportions. The banner is at least 2:1 and grows taller
 * rather than clipping when the system font is enlarged or a name wraps.
 */
@Composable
fun HomeHeader(
    coachFirstName: String,
    athleteCount: Int,
    eventCount: Int,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val greetingPrefix = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val name = coachFirstName.trim().ifBlank { "Coach" }
    val date = remember { SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(Date()).uppercase() }
    // The art's own corners are rounded on white at about 9 % of its height; 10 % hides the white.
    val shape = RoundedCornerShape(percent = 10)
    // A soft shadow keeps the text legible where it crosses the art's light swirls.
    val legible = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), blurRadius = 8f)

    // A picture-led banner: on tablets it is capped and centred rather than stretched.
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .clip(shape)
        ) {
            val w = maxWidth
            fun f(fraction: Float): Dp = w * fraction
            fun sp(fraction: Float) = (w.value * fraction).sp

            Image(
                painter = painterResource(R.drawable.home_header_art),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                // If the banner grows taller, keep the figures on the right in view.
                alignment = Alignment.CenterEnd,
                modifier = Modifier.matchParentSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = w / 2)
                    .padding(start = f(0.024f), end = f(0.024f), top = f(0.10f), bottom = f(0.04f))
            ) {
                // "Field — Testing" with the logo, as in the mockup.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.logo),
                        contentDescription = null,
                        modifier = Modifier
                            .size(f(0.074f))
                            .clip(CircleShape)
                            .border(2.dp, Color(0xFF0A1A3F), CircleShape)
                    )
                    Spacer(Modifier.width(f(0.026f)))
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = Color.White)) {
                                append("Field")
                            }
                            withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = Color.White.copy(alpha = 0.88f))) {
                                append(" — Testing")
                            }
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = sp(0.058f), lineHeight = sp(0.068f), shadow = legible),
                        maxLines = 1
                    )
                }

                Spacer(Modifier.weight(1f).heightIn(min = f(0.06f)))

                // The text block keeps to the left so it never runs into the figures on the right.
                Column(
                    modifier = Modifier
                        .padding(start = f(0.044f))
                        .widthIn(max = f(0.70f))
                ) {
                    Text(
                        date,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = sp(0.032f),
                            lineHeight = sp(0.04f),
                            letterSpacing = 1.sp,
                            shadow = legible
                        ),
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1
                    )
                    Spacer(Modifier.height(f(0.008f)))
                    Text(
                        "$greetingPrefix, $name",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = sp(0.058f),
                            lineHeight = sp(0.068f),
                            shadow = legible
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(f(0.010f)))
                    Text(
                        "${countOf(athleteCount, "Athlete")}  •  ${countOf(eventCount, "Event")}",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = sp(0.036f),
                            lineHeight = sp(0.046f),
                            shadow = legible
                        ),
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            // Settings, where the mockup has its gear: a white disc with a 48dp touch target.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = f(0.03f), end = f(0.03f))
                    .size(48.dp.coerceAtLeast(f(0.075f)))
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Open settings", onClick = onSettingsClick),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp.coerceAtLeast(f(0.075f)))
                        .background(Color.White.copy(alpha = 0.92f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = ElectricBlue,
                        modifier = Modifier.size(24.dp.coerceAtLeast(f(0.042f)))
                    )
                }
            }
        }
    }
}

@Preview(widthDp = 360)
@Preview(widthDp = 800)
@Composable
private fun HomeHeaderPreview() {
    FieldTheme {
        HomeHeader("Vamshi", 1, 12, onSettingsClick = {}, modifier = Modifier.padding(16.dp))
    }
}
