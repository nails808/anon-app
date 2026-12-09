package com.anon.privacy.ui.widgets

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberVectorPainter
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonColumn
import androidx.compose.material3.SegmentedButtonItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawArc
import androidx.compose.ui.graphics.drawscope.fill
import androidx.compose.ui.graphics.drawscope.stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.anon.privacy.ui.theme.AnonColors
import com.anon.privacy.ui.theme.AnonTypography
import androidx.compose.material.icons.Icons

@Composable
fun BrandHeader(compact: Boolean = false, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val shieldSize = if (compact) 64.dp else 96.dp
        val letterSize = if (compact) 20.sp else 32.sp
        val glow = AnonColors.purple.toArgb()

        BoxWithGlow(
            modifier = Modifier.size(shieldSize * 0.62f),
            glow = glow
        ) {
            Image(
                painter = rememberVectorPainter { ShieldIcon() },
                contentDescription = null,
                modifier = Modifier.size(shieldSize * 0.72f),
                contentScale = ContentScale.Fit
            )
            Text(
                text = "A",
                style = AnonTypography.displayLarge.copy(
                    fontSize = letterSize,
                    letterSpacing = 0.sp
                ),
                modifier = Modifier.align(alignment = Alignment.Center)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "ANON",
            style = AnonTypography.displayLarge.copy(
                fontSize = if (compact) 26.sp else 40.sp,
                letterSpacing = (if (compact) 4.0 else 6.0).sp
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        Card(
            modifier = Modifier
                .width(if (compact) 200.dp else 260.dp)
                .height(40.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0x8828143C.toInt())
            ),
            border = CardDefaults.cardBorder(
                width = 1.dp,
                color = Color(AnonColors.purple)
            ),
            shape = RoundedCornerShape(30.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.ui.layout.HorizontalArrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = Color(AnonColors.purpleSoft),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "PROTECTED BY ANON",
                    style = AnonTypography.labelMedium.copy(
                        fontSize = 12.sp,
                        letterSpacing = 1.6.sp,
                        color = Color(0xFFF1DCFF.toInt())
                    )
                )
            }
        }
    }
}

@Composable
private fun BoxWithGlow(
    modifier: Modifier = Modifier,
    glow: Int,
    content: @Composable () -> Unit
) {
    androidx.compose.foundation.layout.Box(
        modifier = modifier.drawBehind {
            val c = size.center
            val radius = (size.minDimension / 2f)
            drawArc(
                color = Color(glow).copy(alpha = 0.28f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = true,
                style = stroke(width = 1f)
            )
            drawArc(
                color = Color(glow).copy(alpha = 0.10f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = true,
                style = fill()
            )
        }
    ) {
        content()
    }
}

/** Simple shield outline vector. */
private fun PathBuilder.ShieldIcon() {
    moveTo(0.5f, 0.06f)
    cubicTo(0.18f, 0.18f, 0.02f, 0.5f, 0.02f, 0.82f)
    lineTo(0.5f, 0.98f)
    lineTo(0.98f, 0.82f)
    cubicTo(0.98f, 0.5f, 0.82f, 0.18f, 0.5f, 0.06f)
}

@Composable
fun AuthSegmentedButton(
    selected: Boolean,
    onClick: () -> Unit,
    label: String
) {
    SegmentedButtonItem(
        onClick = onClick,
        selected = selected,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = AnonTypography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.W600
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
fun BottomNavSegment(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    label: String
) {
    SegmentedButtonItem(
        onClick = onClick,
        selected = selected,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.ui.layout.HorizontalArrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = AnonTypography.labelMedium.copy(
                    fontSize = 11.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.W600
                )
            )
        }
    }
}
