package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceFileItem
import com.example.data.model.FileCategoryTab
import com.example.ui.components.SkeletonListPlaceholder
import com.example.ui.components.TactileActionButton
import com.example.ui.components.TactileCard
import com.example.ui.components.TactileDashedChip
import com.example.ui.components.TactileHeaderBar
import com.example.ui.components.TactilePillChip
import com.example.util.Formatters
import java.io.File

@Composable
fun SendPickerScreen(
    activeTab: FileCategoryTab,
    searchQuery: String,
    isLoading: Boolean,
    files: List<DeviceFileItem>,
    selectedFiles: Map<String, DeviceFileItem>,
    isFolderBrowseMode: Boolean,
    currentFolder: File?,
    onBack: () -> Unit,
    onSelectTab: (FileCategoryTab) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleFolderBrowse: (Boolean) -> Unit,
    onNavigateFolderUp: () -> Unit,
    onItemClick: (DeviceFileItem) -> Unit,
    onClearSelection: () -> Unit,
    onProceedToConnect: () -> Unit
) {
    val selectedTotalBytes = selectedFiles.values.sumOf { it.sizeBytes }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (selectedFiles.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedFiles.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = Formatters.formatBytes(selectedTotalBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TactileActionButton(
                            text = "Send Now",
                            onClick = onProceedToConnect,
                            modifier = Modifier.testTag("picker_send_now_button")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TactileHeaderBar(
                title = activeTab.title,
                subtitle = "Select items to transfer",
                leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                onLeadingClick = onBack,
                trailingIcon = if (selectedFiles.isNotEmpty()) Icons.Rounded.Close else null,
                onTrailingClick = if (selectedFiles.isNotEmpty()) onClearSelection else null
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search ${activeTab.title.lowercase()}...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .testTag("picker_search_input")
            )

            Spacer(Modifier.height(10.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(FileCategoryTab.entries) { tab ->
                    TactilePillChip(
                        text = tab.title,
                        selected = activeTab == tab,
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier.testTag("picker_tab_${tab.name.lowercase()}")
                    )
                }
            }

            if (activeTab == FileCategoryTab.FILES) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TactileDashedChip(
                        text = "All Documents",
                        isActive = !isFolderBrowseMode,
                        onClick = { onToggleFolderBrowse(false) }
                    )
                    TactileDashedChip(
                        text = "Browse Folders",
                        icon = Icons.Rounded.FolderOpen,
                        isActive = isFolderBrowseMode,
                        onClick = { onToggleFolderBrowse(true) }
                    )
                }
                if (isFolderBrowseMode && currentFolder != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    ) {
                        TextButton(onClick = onNavigateFolderUp) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Up")
                        }
                        Text(
                            text = currentFolder.absolutePath,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
            }

            if (isLoading) {
                SkeletonListPlaceholder(count = 6)
            } else if (files.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No ${activeTab.title.lowercase()} found",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Check Storage & Media permissions in Quick Setup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(files, key = { it.id }) { item ->
                        val isSelected = selectedFiles.containsKey(item.id)
                        FilePickerRow(
                            item = item,
                            isSelected = isSelected,
                            onClick = { onItemClick(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilePickerRow(
    item: DeviceFileItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val icon = when {
        item.isDirectory -> Icons.Rounded.Folder
        item.category == FileCategoryTab.APPS -> Icons.Rounded.Apps
        item.category == FileCategoryTab.PHOTOS -> Icons.Rounded.Image
        item.category == FileCategoryTab.VIDEOS -> Icons.Rounded.VideoFile
        item.category == FileCategoryTab.MUSIC -> Icons.Rounded.AudioFile
        else -> Icons.Rounded.Description
    }

    TactileCard(
        onClick = onClick,
        cornerRadius = 14.dp,
        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("file_row_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (item.isDirectory) item.subtitle
                    else "${Formatters.formatBytes(item.sizeBytes)} • ${item.subtitle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!item.isDirectory) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                    contentDescription = if (isSelected) "Selected" else "Select",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
