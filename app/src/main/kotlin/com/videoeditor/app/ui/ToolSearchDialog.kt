package com.videoeditor.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.videoeditor.core.EditorTool
import com.videoeditor.core.ToolSearch

@Composable
internal fun ToolSearchDialog(
    onDismiss: () -> Unit,
    unavailable: (EditorTool) -> String?,
    onChoose: (EditorTool) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val results = remember(query) { ToolSearch.suggestions(query) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = Panel) {
            Column(Modifier.fillMaxWidth().heightIn(max = 540.dp).padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Search tools", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close tool search") }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(80) },
                    modifier = Modifier.fillMaxWidth().testTag("toolSearchInput"),
                    placeholder = { Text("e.g. Remove BG, sound effect") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear search") } },
                    singleLine = true,
                )
                Spacer(Modifier.height(12.dp))
                Text(if(query.isBlank()) "All tools" else "Suggestions", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (results.isEmpty()) {
                    Text("No matching tool. Try a shorter word.", color = Color.LightGray, modifier = Modifier.padding(vertical = 18.dp))
                } else {
                    LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).testTag("toolSuggestions")) {
                        items(results, key = { it.name }) { item ->
                            val reason = unavailable(item)
                            Column(
                                Modifier.fillMaxWidth()
                                    .testTag("toolResult_${item.name}")
                                    .clickable(enabled = reason == null) { onChoose(item) }
                                    .padding(vertical = 13.dp, horizontal = 6.dp)
                            ) {
                                Text(item.label, color = if(reason == null) Color.White else Color.LightGray, fontWeight = FontWeight.SemiBold)
                                if(reason != null) Text(reason, color = Color.LightGray, fontSize = 11.sp)
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }
                    }
                }
            }
        }
    }
}
