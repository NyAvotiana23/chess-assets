package io.github.nyavotiana23.chessassets.ui.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.Dp

/** A decorative photo that fills its bounds; screen readers skip it. */
@Composable
fun Photo(@DrawableRes photo: Int, modifier: Modifier = Modifier, alignment: Alignment = Alignment.Center) {
    Image(painterResource(photo), contentDescription = null, modifier, alignment, ContentScale.Crop)
}

/** The photo at the top of a screen, inside the side padding. */
@Composable
fun PhotoBanner(@DrawableRes photo: Int, height: Dp, modifier: Modifier = Modifier) {
    Photo(photo, modifier.padding(horizontal = Spacing.m).fillMaxWidth().height(height).clip(MaterialTheme.shapes.medium))
}

/** Dark enough under the text for AA on any photo; it starts well above the text, so its edge does not show. */
private val Scrim = Brush.verticalGradient(
    0f to Color.Transparent,
    0.4f to Color.Black.copy(alpha = 0.62f),
    1f to Color.Black.copy(alpha = 0.82f),
)

/** A feature as a photo with its name on it. The colours are the same in both themes because the photo is. */
@Composable
fun PhotoTile(
    @DrawableRes photo: Int,
    label: String,
    hint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labelStyle: TextStyle = ChessAssetsType.titleM,
    alignment: Alignment = Alignment.Center,
) {
    Card(onClick, modifier, colors = CardDefaults.cardColors(containerColor = DarkColors.surface, contentColor = DarkColors.text)) {
        Box(Modifier.fillMaxWidth().weight(1f), Alignment.BottomStart) {
            Photo(photo, Modifier.matchParentSize(), alignment)
            Column(
                Modifier.fillMaxWidth().background(Scrim).padding(start = Spacing.m, top = Spacing.xl, end = Spacing.m, bottom = Spacing.s),
                Arrangement.Bottom,
            ) {
                Text(label, style = labelStyle)
                // A narrow tile with a large font has no room for some long words.
                Text(hint, style = ChessAssetsType.bodyS.copy(hyphens = Hyphens.Auto))
            }
        }
    }
}
