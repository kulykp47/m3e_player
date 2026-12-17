package com.kulykp47.m3eplayer.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.kulykp47.m3eplayer.R
import com.kulykp47.m3eplayer.data.model.Album
import com.kulykp47.m3eplayer.data.model.Track
import com.kulykp47.m3eplayer.ui.i18n.displayArtistName
import com.kulykp47.m3eplayer.ui.i18n.displayTrackTitle
import com.kulykp47.m3eplayer.ui.i18n.pluralStr
import com.kulykp47.m3eplayer.ui.i18n.str

/**
 * Expressive dialog for manually editing a song's title, artist, album, and cover image.
 */
@Composable
fun EditTrackDialog(
    track: Track,
    currentArtworkPath: String?,
    onDismiss: () -> Unit,
    onSave: (
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newCoverUri: Uri?,
        resetCoverToAuto: Boolean
    ) -> Unit,
    onResetTags: () -> Unit
) {
    val initialTitle = displayTrackTitle(track.title)
    val initialArtist = displayArtistName(track.artist)
    var title by remember(track.contentUri) { mutableStateOf(initialTitle) }
    var artist by remember(track.contentUri) { mutableStateOf(initialArtist) }
    var album by remember(track.contentUri) {
        mutableStateOf(if (track.hasRealAlbum) track.album else "")
    }
    var pickedCoverUri by remember(track.contentUri) { mutableStateOf<Uri?>(null) }
    var resetCoverToAuto by remember(track.contentUri) { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            pickedCoverUri = uri
            resetCoverToAuto = false
        }
    }

    val cs = MaterialTheme.colorScheme

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = cs.surfaceContainerHigh,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = cs.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = str(R.string.edit_track_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Cover preview + manual gallery picker
                CoverEditorSection(
                    currentArtworkPath = currentArtworkPath,
                    pickedCoverUri = pickedCoverUri,
                    resetCoverToAuto = resetCoverToAuto,
                    hintText = if (album.trim().isNotEmpty()) {
                        str(R.string.edit_track_cover_hint_album)
                    } else {
                        str(R.string.edit_track_cover_hint_single)
                    },
                    onPickCover = { imagePicker.launch("image/*") },
                    onResetCoverToAuto = {
                        pickedCoverUri = null
                        resetCoverToAuto = true
                    }
                )

                Spacer(modifier = Modifier.height(18.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(str(R.string.field_song_title)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text(str(R.string.field_artist)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text(str(R.string.field_album)) },
                    placeholder = { Text(str(R.string.field_album_single_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (track.hasCustomMetadata) {
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(
                        onClick = {
                            onResetTags()
                            onDismiss()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(str(R.string.action_restore_original_tags))
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(str(R.string.action_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(
                                title,
                                artist,
                                album,
                                pickedCoverUri,
                                resetCoverToAuto
                            )
                            onDismiss()
                        },
                        enabled = title.isNotBlank(),
                        shape = CircleShape
                    ) {
                        Text(str(R.string.action_save), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Expressive dialog for manually editing an album's title, artist, and unified cover art
 * applied across every track in the album.
 */
@Composable
fun EditAlbumDialog(
    album: Album,
    currentArtworkPath: String?,
    onDismiss: () -> Unit,
    onSave: (
        newTitle: String,
        newArtist: String,
        newCoverUri: Uri?,
        resetCoverToAuto: Boolean
    ) -> Unit
) {
    val initialArtist = displayArtistName(album.artist)
    var title by remember(album.albumKey) { mutableStateOf(album.title) }
    var artist by remember(album.albumKey) { mutableStateOf(initialArtist) }
    var pickedCoverUri by remember(album.albumKey) { mutableStateOf<Uri?>(null) }
    var resetCoverToAuto by remember(album.albumKey) { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            pickedCoverUri = uri
            resetCoverToAuto = false
        }
    }

    val cs = MaterialTheme.colorScheme

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = cs.surfaceContainerHigh,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = cs.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = str(R.string.edit_album_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                CoverEditorSection(
                    currentArtworkPath = currentArtworkPath,
                    pickedCoverUri = pickedCoverUri,
                    resetCoverToAuto = resetCoverToAuto,
                    hintText = pluralStr(R.plurals.edit_album_cover_hint, album.trackCount, album.trackCount),
                    onPickCover = { imagePicker.launch("image/*") },
                    onResetCoverToAuto = {
                        pickedCoverUri = null
                        resetCoverToAuto = true
                    }
                )

                Spacer(modifier = Modifier.height(18.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(str(R.string.field_album_title)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text(str(R.string.field_album_artist)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(str(R.string.action_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(
                                title,
                                artist,
                                pickedCoverUri,
                                resetCoverToAuto
                            )
                            onDismiss()
                        },
                        enabled = title.isNotBlank(),
                        shape = CircleShape
                    ) {
                        Text(str(R.string.action_save), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverEditorSection(
    currentArtworkPath: String?,
    pickedCoverUri: Uri?,
    resetCoverToAuto: Boolean,
    hintText: String,
    onPickCover: () -> Unit,
    onResetCoverToAuto: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onPickCover),
            contentAlignment = Alignment.Center
        ) {
            when {
                pickedCoverUri != null -> {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(pickedCoverUri)
                            .crossfade(200)
                            .build(),
                        contentDescription = str(R.string.cd_selected_cover),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                resetCoverToAuto -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(cs.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = cs.onSecondaryContainer,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                else -> {
                    AlbumArtImage(
                        localPath = currentArtworkPath,
                        contentDescription = null,
                        shape = RoundedCornerShape(22.dp),
                        iconSize = 32.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            FilledTonalButton(
                onClick = onPickCover,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(str(R.string.action_choose_cover))
            }

            Spacer(modifier = Modifier.height(6.dp))

            OutlinedButton(
                onClick = onResetCoverToAuto,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    if (resetCoverToAuto) {
                        str(R.string.action_auto_cover_selected)
                    } else {
                        str(R.string.action_find_auto_cover)
                    }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = hintText,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}
