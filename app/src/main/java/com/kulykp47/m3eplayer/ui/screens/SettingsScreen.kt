package com.kulykp47.m3eplayer.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kulykp47.m3eplayer.data.model.AlbumPaletteStyle
import com.kulykp47.m3eplayer.data.model.AudioFolder
import com.kulykp47.m3eplayer.data.model.ColorThemeSource
import com.kulykp47.m3eplayer.data.model.ThemeMode
import com.kulykp47.m3eplayer.data.model.UserSettings
import com.kulykp47.m3eplayer.ui.components.formatRussianCount
import com.kulykp47.m3eplayer.ui.state.CacheStats

@Composable
fun SettingsScreen(
    settings: UserSettings,
    hasActiveArtworkColor: Boolean,
    folders: List<AudioFolder>,
    cacheStats: CacheStats,
    bottomPadding: Dp,
    onColorSourceChange: (ColorThemeSource) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onPaletteStyleChange: (AlbumPaletteStyle) -> Unit,
    onAutoFetchChange: (Boolean) -> Unit,
    onToggleMediaStoreFolder: (String) -> Unit,
    onSelectAllFolders: () -> Unit,
    onClearAllFolders: () -> Unit,
    onPickCustomFolder: () -> Unit,
    onToggleSafFolder: (String, Boolean) -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onRescanLibrary: () -> Unit,
    onPickAudioFiles: () -> Unit,
    onClearCache: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val supportsSystemDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "settings_header") {
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                Text(
                    text = "Настройки",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = cs.onSurface
                )
                Text(
                    text = "Material 3 Expressive • цвета, папки и медиатека",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }

        // Live active palette showcase card
        item(key = "palette_preview") {
            LivePalettePreviewCard(
                colorThemeSource = settings.colorThemeSource,
                hasActiveArtworkColor = hasActiveArtworkColor
            )
        }

        // Section 1: Interface Color Source (Album Art vs System Colors vs Default)
        item(key = "color_source_section") {
            SectionTitle("Цвет интерфейса")
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ColorSourceOptionCard(
                    title = "Из обложки песни",
                    subtitle = "Интерфейс автоматически подстраивается под цвета обложки текущего трека. Если обложка не найдена — применяется стандартная палитра",
                    icon = Icons.Rounded.Image,
                    selected = settings.colorThemeSource == ColorThemeSource.ALBUM_ART,
                    onClick = { onColorSourceChange(ColorThemeSource.ALBUM_ART) }
                )

                ColorSourceOptionCard(
                    title = "Цвета системы (Material You)",
                    subtitle = if (supportsSystemDynamicColor) {
                        "Использовать динамическую системную палитру из обоев вашего телефона"
                    } else {
                        "Требуется Android 12+ (на этой версии используется стандартная палитра)"
                    },
                    icon = Icons.Rounded.PhoneAndroid,
                    selected = settings.colorThemeSource == ColorThemeSource.SYSTEM,
                    onClick = { onColorSourceChange(ColorThemeSource.SYSTEM) }
                )

                ColorSourceOptionCard(
                    title = "Стандартный цвет",
                    subtitle = "Всегда использовать фирменную палитру Material 3 Expressive",
                    icon = Icons.Rounded.Palette,
                    selected = settings.colorThemeSource == ColorThemeSource.DEFAULT,
                    onClick = { onColorSourceChange(ColorThemeSource.DEFAULT) }
                )
            }
        }

        // Expressive album palette style (visible when Album Art color mode is active)
        item(key = "palette_style_section") {
            AnimatedVisibility(visible = settings.colorThemeSource == ColorThemeSource.ALBUM_ART) {
                Column {
                    SectionTitle("Характер палитры из обложки")
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = cs.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExpressiveSegmentChip(
                                label = "Expressive",
                                selected = settings.albumPaletteStyle == AlbumPaletteStyle.EXPRESSIVE,
                                onClick = { onPaletteStyleChange(AlbumPaletteStyle.EXPRESSIVE) },
                                modifier = Modifier.weight(1f)
                            )
                            ExpressiveSegmentChip(
                                label = "Яркая",
                                selected = settings.albumPaletteStyle == AlbumPaletteStyle.VIBRANT,
                                onClick = { onPaletteStyleChange(AlbumPaletteStyle.VIBRANT) },
                                modifier = Modifier.weight(1f)
                            )
                            ExpressiveSegmentChip(
                                label = "Тональная",
                                selected = settings.albumPaletteStyle == AlbumPaletteStyle.TONAL_SPOT,
                                onClick = { onPaletteStyleChange(AlbumPaletteStyle.TONAL_SPOT) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Section 2: Light / Dark / System Theme Mode
        item(key = "theme_mode_section") {
            SectionTitle("Тема оформления")
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = cs.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExpressiveSegmentChip(
                        label = "Система",
                        icon = Icons.Rounded.SettingsBrightness,
                        selected = settings.themeMode == ThemeMode.SYSTEM,
                        onClick = { onThemeModeChange(ThemeMode.SYSTEM) },
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveSegmentChip(
                        label = "Светлая",
                        icon = Icons.Rounded.LightMode,
                        selected = settings.themeMode == ThemeMode.LIGHT,
                        onClick = { onThemeModeChange(ThemeMode.LIGHT) },
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveSegmentChip(
                        label = "Тёмная",
                        icon = Icons.Rounded.DarkMode,
                        selected = settings.themeMode == ThemeMode.DARK,
                        onClick = { onThemeModeChange(ThemeMode.DARK) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Section 3: Selectable Music Folders for Import
        item(key = "folders_section") {
            SectionTitle("Папки для импорта песен")
            Spacer(modifier = Modifier.height(8.dp))

            val mediaFolders = folders.filter { !it.isSafTree }
            val enabledCount = folders.count { it.isEnabled }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = cs.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = if (folders.isEmpty()) {
                            "Выберите папки на устройстве, из которых нужно импортировать музыку"
                        } else if (!settings.folderFilterEnabled) {
                            "Импортируются все папки ($enabledCount из ${folders.size}) — снимите галочки с лишних (например, диктофона)"
                        } else {
                            "Выбрано папок для импорта: $enabledCount из ${folders.size}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    FilledTonalButton(
                        onClick = onPickCustomFolder,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Добавить папку с устройства", fontWeight = FontWeight.Bold)
                    }

                    if (mediaFolders.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onSelectAllFolders) {
                                Text("Выбрать все")
                            }
                            TextButton(onClick = onClearAllFolders) {
                                Text("Снять все")
                            }
                        }
                    }

                    if (folders.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        folders.forEachIndexed { idx, folder ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = cs.outlineVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                            FolderSelectionRow(
                                folder = folder,
                                onToggle = {
                                    if (folder.isSafTree && folder.treeUri != null) {
                                        onToggleSafFolder(folder.treeUri, !folder.isEnabled)
                                    } else {
                                        onToggleMediaStoreFolder(folder.folderPath)
                                    }
                                },
                                onRemove = if (folder.isSafTree && folder.treeUri != null) {
                                    { onRemoveSafFolder(folder.treeUri) }
                                } else null
                            )
                        }
                    }
                }
            }
        }

        // Section 4: Metadata Auto-fetch & Library Management
        item(key = "metadata_section") {
            SectionTitle("Обложки, тексты и медиатека")
            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = cs.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Автозагрузка обложек и текстов",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Искать обложки альбомов/треков и синхронизированные тексты по названию и исполнителю",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = settings.autoFetchMetadata,
                            onCheckedChange = onAutoFetchChange
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMiniPill("Треки", cacheStats.trackCount, Modifier.weight(1f))
                        StatMiniPill("Альбомы", cacheStats.albumCount, Modifier.weight(1f))
                        StatMiniPill("Артисты", cacheStats.artistCount, Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMiniPill("Обложек в кэше", cacheStats.cachedCoversCount, Modifier.weight(1f))
                        StatMiniPill("Текстов в кэше", cacheStats.cachedLyricsCount, Modifier.weight(1f))
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onRescanLibrary,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Сканировать")
                        }
                        FilledTonalButton(
                            onClick = onPickAudioFiles,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Файлы")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onClearCache,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Очистить кэш авто-обложек и текстов")
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderSelectionRow(
    folder: AudioFolder,
    onToggle: () -> Unit,
    onRemove: (() -> Unit)?
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (folder.isEnabled) cs.primaryContainer else cs.surfaceContainerHigh,
            contentColor = if (folder.isEnabled) cs.onPrimaryContainer else cs.onSurfaceVariant,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (folder.isSafTree) Icons.Rounded.FolderSpecial else Icons.Rounded.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (folder.isEnabled) cs.onSurface else cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val countLabel = formatRussianCount(folder.trackCount, "трек", "трека", "треков")
            Text(
                text = "${folder.parentPath} • $countLabel",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Удалить папку",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Checkbox(
            checked = folder.isEnabled,
            onCheckedChange = { onToggle() }
        )
    }
}

@Composable
private fun LivePalettePreviewCard(
    colorThemeSource: ColorThemeSource,
    hasActiveArtworkColor: Boolean
) {
    val cs = MaterialTheme.colorScheme
    val shape1 = MaterialShapes.Cookie9Sided.toShape()
    val shape2 = MaterialShapes.Clover4Leaf.toShape()
    val shape3 = MaterialShapes.SoftBurst.toShape()
    val shape4 = MaterialShapes.Sunny.toShape()

    val statusText = when (colorThemeSource) {
        ColorThemeSource.ALBUM_ART -> if (hasActiveArtworkColor) {
            "Активна палитра из обложки текущего трека"
        } else {
            "Обложка не выбрана или не найдена — стандартная палитра"
        }
        ColorThemeSource.SYSTEM -> "Активна системная палитра Material You"
        ColorThemeSource.DEFAULT -> "Активна стандартная палитра M3 Expressive"
    }

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = cs.primaryContainer.copy(alpha = 0.52f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.ColorLens,
                    contentDescription = null,
                    tint = cs.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Живая палитра интерфейса",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = cs.onSurface
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                PaletteSwatchBadge("Primary", cs.primary, shape1)
                PaletteSwatchBadge("Secondary", cs.secondary, shape2)
                PaletteSwatchBadge("Tertiary", cs.tertiary, shape3)
                PaletteSwatchBadge("Container", cs.tertiaryContainer, shape4)
            }
        }
    }
}

@Composable
private fun PaletteSwatchBadge(
    label: String,
    color: Color,
    shape: androidx.compose.ui.graphics.Shape
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(shape)
                .background(color)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ColorSourceOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = if (selected) cs.primaryContainer.copy(alpha = 0.72f) else cs.surfaceContainerLow,
        border = if (selected) BorderStroke(2.dp, cs.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (selected) cs.primary else cs.surfaceContainerHigh,
                contentColor = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) cs.primary else cs.outline
            )
        }
    }
}

@Composable
private fun ExpressiveSegmentChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) cs.primary else Color.Transparent,
        contentColor = if (selected) cs.onPrimary else cs.onSurfaceVariant,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StatMiniPill(
    label: String,
    value: Int,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = cs.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}
