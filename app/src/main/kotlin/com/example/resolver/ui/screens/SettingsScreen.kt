
package com.example.resolver.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.resolver.player.OfflineDownloadManager
import com.example.resolver.player.ResolverController

private val Violet = Color(0xFF9B8CFF)
private val Blue = Color(0xFF72B8FF)
private val Green = Color(0xFF30D69A)
private val WhatsAppGreen = Color(0xFF25D366)
private val InstagramPink = Color(0xFFE1306C)

private const val INSTAGRAM_URL =
    "https://www.instagram.com/vibu_s.w/"

private const val WHATSAPP_PERSONAL_URL =
    "https://wa.me/94756327489"

private const val WHATSAPP_GROUP_URL =
    "https://chat.whatsapp.com/JM17BX8dfpbD6LxTDe3bkD?s=cl&p=a&iam=2"

@Composable
fun SettingsScreen(
    controller: ResolverController,
    darkTheme: Boolean = true,
    onThemeChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current

    val bg = if (darkTheme) Color(0xFF07080D) else Color(0xFFF4F5FA)
    val card = if (darkTheme) Color(0xFF11141D) else Color.White
    val cardAlt = if (darkTheme) Color(0xFF1A1E29) else Color(0xFFEEF0F6)
    val primary = if (darkTheme) Color(0xFFF7F8FC) else Color(0xFF202435)
    val secondary = if (darkTheme) Color(0xFF8992A5) else Color(0xFF7D8597)
    val edge = if (darkTheme) Color.White.copy(alpha = 0.075f)
    else Color(0xFF8994AA).copy(alpha = 0.18f)

    fun openLink(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show()
        }
    }

    fun openAppSettings() {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
            )
        }.onFailure {
            Toast.makeText(context, "Unable to open settings", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareApp() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "I'm using Resolver — a music experience made for your vibe."
            )
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Resolver"))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(bg),
        contentPadding = PaddingValues(
            horizontal = 19.dp,
            vertical = 22.dp
        ),
        verticalArrangement = Arrangement.spacedBy(25.dp)
    ) {

        // HEADER
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(Violet, CircleShape)
                    )
                    Text(
                        "PERSONAL CONTROL CENTER",
                        color = secondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    )
                }

                Text(
                    "Settings",
                    color = primary,
                    fontSize = 37.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1.6).sp
                )

                Text(
                    "Your music. Your world. Your rules.",
                    color = secondary,
                    fontSize = 13.sp
                )
            }
        }

        // CREATOR
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(
                    "THE CREATOR",
                    "The mind behind Resolver",
                    primary,
                    secondary
                )

                CreatorCard(
                    darkTheme = darkTheme,
                    primary = primary,
                    secondary = secondary,
                    onClick = { openLink(INSTAGRAM_URL) }
                )
            }
        }

        // SOCIAL
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(
                    "STAY CONNECTED",
                    "Find us outside the music",
                    primary,
                    secondary
                )

                SocialCard(
                    title = "Instagram",
                    subtitle = "@vibu_s.w",
                    detail = "FOLLOW THE JOURNEY",
                    icon = Icons.Rounded.CameraAlt,
                    gradient = Brush.linearGradient(
                        listOf(
                            Color(0xFF833AB4),
                            Color(0xFFE1306C),
                            Color(0xFFFCAF45)
                        )
                    ),
                    accent = InstagramPink,
                    card = card,
                    primary = primary,
                    secondary = secondary,
                    edge = edge,
                    onClick = { openLink(INSTAGRAM_URL) }
                )

                SocialCard(
                    title = "WhatsApp Personal",
                    subtitle = "+94 75 632 7489",
                    detail = "DIRECT CONTACT",
                    icon = Icons.Rounded.Chat,
                    gradient = Brush.linearGradient(
                        listOf(
                            Color(0xFF25D366),
                            Color(0xFF087E50)
                        )
                    ),
                    accent = WhatsAppGreen,
                    card = card,
                    primary = primary,
                    secondary = secondary,
                    edge = edge,
                    onClick = { openLink(WHATSAPP_PERSONAL_URL) }
                )

                SocialCard(
                    title = "WhatsApp Community",
                    subtitle = "News, updates & community",
                    detail = "JOIN THE GROUP",
                    icon = Icons.Rounded.Groups,
                    gradient = Brush.linearGradient(
                        listOf(
                            Color(0xFF37D98A),
                            Color(0xFF087A4D)
                        )
                    ),
                    accent = WhatsAppGreen,
                    card = card,
                    primary = primary,
                    secondary = secondary,
                    edge = edge,
                    onClick = { openLink(WHATSAPP_GROUP_URL) }
                )
            }
        }

        // PLAYBACK
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(
                    "LISTENING EXPERIENCE",
                    "Control how your music behaves",
                    primary,
                    secondary
                )

                SettingsGroup(card, edge) {
                    SettingsToggleRow(
                        title = "Auto Next Vibe",
                        subtitle = "Automatically find matching songs",
                        icon = Icons.Rounded.GraphicEq,
                        checked = controller.autoNextEnabled,
                        accent = Violet,
                        primary = primary,
                        secondary = secondary,
                        iconSurface = cardAlt,
                        onCheckedChange = {
                            controller.updateAutoNextEnabled(it)
                        }
                    )

                    SettingsDivider(edge)

                    SettingsInfoRow(
                        title = "Audio Engine",
                        subtitle = controller.codecLabel,
                        icon = Icons.Rounded.Bolt,
                        accent = Blue,
                        primary = primary,
                        secondary = secondary,
                        iconSurface = cardAlt
                    )

                    SettingsDivider(edge)

                    SettingsInfoRow(
                        title = "Offline Downloads",
                        subtitle = "${OfflineDownloadManager.downloadedSongs.size} downloaded tracks",
                        icon = Icons.Rounded.Storage,
                        accent = Green,
                        primary = primary,
                        secondary = secondary,
                        iconSurface = cardAlt
                    )
                }
            }
        }

        // APPEARANCE
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(
                    "APPEARANCE",
                    "Make Resolver yours",
                    primary,
                    secondary
                )

                SettingsGroup(card, edge) {
                    SettingsToggleRow(
                        title = if (darkTheme) "Dark Appearance" else "Light Appearance",
                        subtitle = if (darkTheme) {
                            "OLED-inspired dark interface"
                        } else {
                            "Clean and bright interface"
                        },
                        icon = if (darkTheme) Icons.Rounded.DarkMode
                        else Icons.Rounded.LightMode,
                        checked = darkTheme,
                        accent = Violet,
                        primary = primary,
                        secondary = secondary,
                        iconSurface = cardAlt,
                        onCheckedChange = onThemeChange
                    )
                }
            }
        }

        // MORE
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(
                    "GENERAL",
                    "More about your application",
                    primary,
                    secondary
                )

                SettingsGroup(card, edge) {
                    SettingsActionRow(
                        title = "Share Resolver",
                        subtitle = "Share the experience",
                        icon = Icons.Rounded.Share,
                        accent = Blue,
                        primary = primary,
                        secondary = secondary,
                        iconSurface = cardAlt,
                        onClick = { shareApp() }
                    )

                    SettingsDivider(edge)

                    SettingsActionRow(
                        title = "App Information",
                        subtitle = "Permissions, storage and details",
                        icon = Icons.Rounded.Info,
                        accent = Violet,
                        primary = primary,
                        secondary = secondary,
                        iconSurface = cardAlt,
                        onClick = { openAppSettings() }
                    )

                    SettingsDivider(edge)

                    SettingsActionRow(
                        title = "System Settings",
                        subtitle = "Manage Resolver on this device",
                        icon = Icons.Rounded.Settings,
                        accent = Green,
                        primary = primary,
                        secondary = secondary,
                        iconSurface = cardAlt,
                        onClick = { openAppSettings() }
                    )
                }
            }
        }

        // FOOTER
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp, bottom = 120.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(43.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Violet, Color(0xFF5D75D8))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }

                Text(
                    "RESOLVER",
                    color = primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp
                )

                Text(
                    "Made for your vibe.",
                    color = secondary,
                    fontSize = 11.sp
                )

                Text(
                    "CREATED BY VIBHU  ·  2026",
                    color = secondary.copy(alpha = 0.65f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
            }
        }
    }
}

// SECTION TITLE
@Composable
private fun SectionTitle(
    title: String,
    subtitle: String,
    primary: Color,
    secondary: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            title,
            color = primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.5.sp
        )
        Text(
            subtitle,
            color = secondary,
            fontSize = 11.sp
        )
    }
}

// CREATOR HERO CARD
@Composable
private fun CreatorCard(
    darkTheme: Boolean,
    primary: Color,
    secondary: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = 0.75f,
            stiffness = 500f
        ),
        label = "creatorScale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(
                Brush.linearGradient(
                    if (darkTheme) {
                        listOf(
                            Color(0xFF30264F),
                            Color(0xFF171B30),
                            Color(0xFF111722)
                        )
                    } else {
                        listOf(
                            Color(0xFFE6DFFF),
                            Color(0xFFDCE5FF),
                            Color(0xFFF7F4FF)
                        )
                    }
                )
            )
            .border(
                1.dp,
                Color.White.copy(alpha = 0.13f),
                RoundedCornerShape(30.dp)
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(21.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(17.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.Verified,
                        contentDescription = null,
                        tint = Violet,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        "CREATOR",
                        color = primary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.5.sp
                    )
                }

                Text(
                    "SRI LANKA",
                    color = secondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(67.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFFBDAAFF),
                                    Color(0xFF7164C9),
                                    Color(0xFF454A8C)
                                )
                            )
                        )
                        .border(
                            1.dp,
                            Color.White.copy(alpha = 0.35f),
                            RoundedCornerShape(23.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "V",
                        color = Color.White,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "VIBHU",
                        color = primary,
                        fontSize = 29.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.8.sp
                    )
                    Text(
                        "Creator of Resolver",
                        color = secondary,
                        fontSize = 12.sp
                    )
                }
            }

            Text(
                "Built around music, creativity and the little details that make an experience feel personal.",
                color = primary.copy(alpha = 0.82f),
                fontSize = 12.sp,
                lineHeight = 19.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "RESOLVER AUDIO",
                    color = secondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        "VISIT PROFILE",
                        color = Violet,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = Violet,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

// SOCIAL CARD
@Composable
private fun SocialCard(
    title: String,
    subtitle: String,
    detail: String,
    icon: ImageVector,
    gradient: Brush,
    accent: Color,
    card: Color,
    primary: Color,
    secondary: Color,
    edge: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 550f
        ),
        label = "socialScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(card)
            .border(1.dp, edge, RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 15.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Box(
            modifier = Modifier
                .size(49.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(gradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(23.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                title,
                color = primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                subtitle,
                color = secondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                detail,
                color = accent,
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp
            )
        }

        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open $title",
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

// GROUP
@Composable
private fun SettingsGroup(
    surface: Color,
    edge: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(25.dp))
            .background(surface)
            .border(1.dp, edge, RoundedCornerShape(25.dp))
            .animateContentSize(
                spring(
                    dampingRatio = 0.88f,
                    stiffness = 380f
                )
            )
            .padding(horizontal = 14.dp, vertical = 5.dp),
        content = content
    )
}

@Composable
private fun SettingsDivider(edge: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 53.dp)
            .height(1.dp)
            .background(edge)
    )
}

// IOS TOGGLE
@Composable
private fun IosToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 3.dp,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 520f
        ),
        label = "toggleThumb"
    )

    Box(
        modifier = Modifier
            .size(width = 49.dp, height = 29.dp)
            .clip(CircleShape)
            .background(
                if (checked) Color(0xFF34C759)
                else Color(0xFF858B98).copy(alpha = 0.42f)
            )
            .border(
                0.7.dp,
                if (checked) Color(0xFF5FE47E).copy(alpha = 0.65f)
                else Color.White.copy(alpha = 0.12f),
                CircleShape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(23.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

// TOGGLE ROW
@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    accent: Color,
    primary: Color,
    secondary: Color,
    iconSurface: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIcon(icon, accent, iconSurface)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                title,
                color = primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                color = secondary,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
        }

        IosToggle(checked, onCheckedChange)
    }
}

// INFO ROW
@Composable
private fun SettingsInfoRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    primary: Color,
    secondary: Color,
    iconSurface: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIcon(icon, accent, iconSurface)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                title,
                color = primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                color = secondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = secondary.copy(alpha = 0.65f),
            modifier = Modifier.size(20.dp)
        )
    }
}

// ACTION ROW
@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    primary: Color,
    secondary: Color,
    iconSurface: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = 0.8f,
            stiffness = 500f
        ),
        label = "actionScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIcon(icon, accent, iconSurface)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                title,
                color = primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                color = secondary,
                fontSize = 10.sp
            )
        }

        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = secondary.copy(alpha = 0.65f),
            modifier = Modifier.size(20.dp)
        )
    }
}

// ICON
@Composable
private fun SettingsIcon(
    icon: ImageVector,
    accent: Color,
    surface: Color
) {
    Box(
        modifier = Modifier
            .size(41.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(surface)
            .border(
                1.dp,
                accent.copy(alpha = 0.16f),
                RoundedCornerShape(14.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(19.dp)
        )
    }
}
