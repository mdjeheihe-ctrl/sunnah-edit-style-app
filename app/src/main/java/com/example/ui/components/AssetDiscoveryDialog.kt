package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.model.AiTaskState
import com.example.model.SceneAssetType
import com.example.model.SceneClip
import com.example.model.StockMediaResult
import com.example.model.StockSearchState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun AssetDiscoveryDialog(
    scene: SceneClip,
    stockState: StockSearchState,
    imageGenState: AiTaskState,
    onDismiss: () -> Unit,
    onSearchStock: (String) -> Unit,
    onSelectStock: (StockMediaResult) -> Unit,
    onGenerateAiImage: (String) -> Unit,
    onAttachLocalMedia: (Uri, SceneAssetType) -> Unit,
    onKeepPlaceholder: () -> Unit
) {
    var query by remember(scene.id) {
        mutableStateOf(scene.searchKeywords.ifBlank { scene.title })
    }
    var aiPrompt by remember(scene.id) {
        mutableStateOf(scene.visualDescription.ifBlank { scene.title })
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onAttachLocalMedia(uri, SceneAssetType.IMAGE) }

    val screenshotPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onAttachLocalMedia(uri, SceneAssetType.SCREENSHOT) }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onAttachLocalMedia(uri, SceneAssetType.SCREEN_RECORDING) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ElectricBlue,
        unfocusedBorderColor = StudioBorder,
        focusedContainerColor = StudioPanel,
        unfocusedContainerColor = StudioPanel,
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioCharcoal,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Visual Assets • Scene ${scene.orderIndex + 1}",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = scene.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ElectricBlueBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close asset picker", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    // 1. Upload My Own Asset (Image / Video / Screen Rec / Screenshot)
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StudioPanel,
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Upload My Own Asset", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Image", style = MaterialTheme.typography.labelLarge)
                                    }
                                    OutlinedButton(
                                        onClick = { screenshotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Screenshot, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Shot", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.DesktopWindows, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Screen Rec", style = MaterialTheme.typography.labelLarge)
                                    }
                                    OutlinedButton(
                                        onClick = onKeepPlaceholder,
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("keep_placeholder_button")
                                    ) {
                                        Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Keep Slate", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }

                    // 2. Gemini AI Image Generation
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StudioPanel,
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Generate Original AI Image", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text(
                                    "Powered by Gemini (gemini-nano-banana-2.1). Takes 30–60s; requires Firebase Blaze plan.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                OutlinedTextField(
                                    value = aiPrompt,
                                    onValueChange = { aiPrompt = it },
                                    label = { Text("Image Prompt") },
                                    minLines = 2,
                                    maxLines = 4,
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                when (imageGenState) {
                                    is AiTaskState.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ElectricBlueBright)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(imageGenState.status, style = MaterialTheme.typography.bodyMedium, color = ElectricBlueBright)
                                    }
                                    is AiTaskState.Error -> Text(imageGenState.message, style = MaterialTheme.typography.bodyMedium, color = CinemaRed)
                                    is AiTaskState.Success -> Text(imageGenState.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
                                    AiTaskState.Idle -> {}
                                }
                                Button(
                                    onClick = { onGenerateAiImage(aiPrompt) },
                                    enabled = imageGenState !is AiTaskState.Running && aiPrompt.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("generate_ai_image_button")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Generate AI Image")
                                }
                            }
                        }
                    }

                    // 3. Stock Footage & Photos (Pexels / Pixabay)
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StudioPanel,
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Stock Video & Photos (Pexels / Pixabay)", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = query,
                                        onValueChange = { query = it },
                                        singleLine = true,
                                        label = { Text("Keywords") },
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = { onSearchStock(query) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                        modifier = Modifier.height(52.dp).testTag("search_stock_button")
                                    ) {
                                        Icon(Icons.Rounded.Search, contentDescription = "Search stock")
                                    }
                                }
                                when (stockState) {
                                    StockSearchState.Idle -> Text(
                                        "Searches official licensed Pexels/Pixabay APIs only. Never scrapes websites.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    StockSearchState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ElectricBlueBright)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Contacting stock media API...", style = MaterialTheme.typography.bodyMedium, color = ElectricBlueBright)
                                    }
                                    is StockSearchState.NotConfigured -> Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = AmberContainer
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                                            Icon(Icons.Rounded.Info, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stockState.message, style = MaterialTheme.typography.bodyMedium, color = AmberWarning)
                                        }
                                    }
                                    is StockSearchState.Error -> Text(stockState.message, style = MaterialTheme.typography.bodyMedium, color = CinemaRed)
                                    is StockSearchState.Results -> if (stockState.items.isEmpty()) {
                                        Text("No relevant stock matches found. Try broader keywords or AI Image Gen.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    }
                                }
                            }
                        }
                    }

                    if (stockState is StockSearchState.Results && stockState.items.isNotEmpty()) {
                        items(stockState.items, key = { it.id }) { res ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = StudioPanelElevated,
                                border = BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectStock(res) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 78.dp, height = 54.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(StudioPanel),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(
                                            model = res.previewUrl,
                                            contentDescription = res.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (res.isVideo) {
                                            Icon(Icons.Rounded.VideoFile, contentDescription = "Video", tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(res.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${res.source} • ${if (res.isVideo) "${res.durationSec}s Video" else "Photo"} • ${res.author}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricBlueBright
                                        )
                                        Text(res.license, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
