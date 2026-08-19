package com.lehuang.frontend.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.lehuang.frontend.model.VaultEntry
import com.lehuang.frontend.ui.SyncStatus
import com.lehuang.frontend.ui.components.EmptyState
import com.lehuang.frontend.ui.components.PageTitle
import com.lehuang.frontend.ui.components.VaultEntryCard
import com.lehuang.frontend.ui.theme.AppSpacing

@Composable
fun VaultListScreen(
    entries: List<VaultEntry>,
    syncStatus: SyncStatus,
    onEntry: (String) -> Unit,
    onAdd: () -> Unit,
    onArchive: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    val active = entries.filterNot(VaultEntry::archived)
    val categories = active.map(VaultEntry::category).filter(String::isNotBlank).distinct().sorted()
    val filtered = active.filter {
        (category.isBlank() || it.category == category) &&
            (query.isBlank() || it.title.contains(query, true) || it.username.contains(query, true))
    }
    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Rounded.Add, contentDescription = "添加账密")
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            item {
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
                    PageTitle("密码库", subtitle = "${active.size} 个平台", modifier = Modifier.weight(1f))
                    SyncLabel(syncStatus)
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索平台或账号") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.sm),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
            }
            if (categories.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        item { InputChip(selected = category.isBlank(), onClick = { category = "" }, label = { Text("全部") }) }
                        items(categories, key = { it }) { item ->
                            InputChip(selected = category == item, onClick = { category = item }, label = { Text(item) })
                        }
                    }
                }
            }
            if (filtered.isEmpty()) {
                item { EmptyState(if (query.isBlank()) "还没有账密" else "没有匹配结果", Inventory2Icon) }
            } else {
                items(filtered, key = VaultEntry::id) { entry ->
                    VaultEntryCard(
                        entry = entry,
                        onClick = { onEntry(entry.id) },
                        modifier = Modifier.animateItem(),
                        trailing = {
                            IconButton(onClick = { onArchive(entry.id) }) {
                                Icon(Icons.Rounded.Archive, contentDescription = "归档 ${entry.title}")
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun ArchiveScreen(
    entries: List<VaultEntry>,
    onEntry: (String) -> Unit,
    onRestore: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val archived = entries.filter(VaultEntry::archived)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        item { PageTitle("归档", subtitle = "${archived.size} 个项目") }
        if (archived.isEmpty()) item { EmptyState("归档为空", Icons.Rounded.Inventory2) }
        items(archived, key = VaultEntry::id) { entry ->
            VaultEntryCard(
                entry,
                { onEntry(entry.id) },
                modifier = Modifier.animateItem(),
                trailing = {
                    Row {
                        IconButton(onClick = { onRestore(entry.id) }) {
                            Icon(Icons.Rounded.Restore, contentDescription = "恢复 ${entry.title}")
                        }
                        IconButton(onClick = { deleting = entry.id }) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = "彻底删除 ${entry.title}", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )
        }
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("彻底删除？") },
            text = { Text("此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = { onDelete(id); deleting = null }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun SyncLabel(status: SyncStatus) {
    val text = when (status) {
        SyncStatus.Synced -> "已同步"
        SyncStatus.Pending -> "待同步"
        SyncStatus.Syncing -> "同步中"
        SyncStatus.Conflict -> "有冲突"
    }
    Text(text, style = MaterialTheme.typography.labelLarge, color = if (status == SyncStatus.Conflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
}

private val Inventory2Icon = Icons.Rounded.Inventory2
