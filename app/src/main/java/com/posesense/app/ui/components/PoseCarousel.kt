package com.posesense.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.posesense.app.model.PoseTemplate

@Composable
fun PoseCarousel(
    poses: List<PoseTemplate>,
    selectedPoseId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(poses, key = { it.id }) { pose ->
            val active = pose.id == selectedPoseId
            Column(
                modifier = Modifier
                    .width(116.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (active) Color(0x3300E676) else Color(0x66000000))
                    .clickable { onSelect(pose.id) }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PoseThumbnail(
                    pathData = pose.svgPathData,
                    color = if (active) Color(0xFF00E676) else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(width = 52.dp, height = 68.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = pose.name,
                    color = Color.White,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(28.dp)
                )
                Text(
                    text = "${(pose.sceneTags.take(1).firstOrNull() ?: pose.category).uppercase()} • ${pose.subjectCount}P",
                    color = if (active) Color(0xFF00E676) else Color.White.copy(alpha = 0.65f),
                    fontSize = 8.sp,
                    maxLines = 1
                )
            }
        }
    }
}
