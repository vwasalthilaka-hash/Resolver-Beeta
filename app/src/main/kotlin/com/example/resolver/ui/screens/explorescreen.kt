package com.example.resolver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.resolver.LocalResolverDarkMode
import com.example.resolver.player.ResolverController

private val ExploreText = Color(0xFFF6F8FC)
private val ExploreBorder = Color(0x33FFFFFF)

@Composable
fun ExploreScreen(
    controller: ResolverController,
    onSearchMood: (String) -> Unit,
) {
    val darkTheme = LocalResolverDarkMode.current
    val categories = listOf(
        "Sinhala Songs" to Color(0xFF4A2574),
        "Sinhala New Releases" to Color(0xFF1D4E89),
        "Sinhala Hits" to Color(0xFF7A283A),
        "Sinhala Acoustic" to Color(0xFF235D56),
        "Aggressive" to Color(0xFF6E1E1E),
        "Love & Romance" to Color(0xFF7A2858),
        "English Chill" to Color(0xFF284B63),
        "Focus & Lo-Fi" to Color(0xFF4B4237)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(if (darkTheme) Color.Transparent else Color(0xFFF3F5F8)),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 22.dp,
            bottom = 165.dp
        ),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 5.dp)
            ) {
                androidx.compose.foundation.layout.Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        "DISCOVER YOUR NEXT FAVORITE",
                        color = Color(0xFF65DFFF),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.8.sp
                    )

                    Text(
                        "Explore",
                        color = if (darkTheme) ExploreText else Color(0xFF181B22),
                        fontSize = 33.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-1).sp
                    )

                    Text(
                        "Find a sound for every moment.",
                        color = Color(0xFF8995A8),
                        fontSize = 12.sp
                    )
                }
            }
        }

        items(categories.chunked(2)) { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                row.forEach { (label, tint) ->
                    val shape = RoundedCornerShape(22.dp)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(112.dp)
                            .clip(shape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        tint,
                                        Color(0xFF0B0D14),
                                        Color(0xFF111722)
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                ExploreBorder,
                                shape
                            )
                            .clickable {
                                controller.search(label)
                                onSearchMood(label)
                            }
                            .padding(15.dp),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Text(
                            label,
                            color = ExploreText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }

                if (row.size == 1) {
                    Box(
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
