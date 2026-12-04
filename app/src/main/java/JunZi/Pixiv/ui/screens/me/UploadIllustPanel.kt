package JunZi.Pixiv.ui.screens.me

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun UploadIllustPanel(
    isUploading: Boolean,
    uploadStatus: String?,
    onUploadIllust: (String, String, List<String>, String, Int, String, Boolean, Int, List<Uri>) -> Unit,
    onUploadNovel: (String, String, String, List<String>, Int, String, Boolean, Int, Boolean, Uri?) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var tagsText by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("illust") }
    var novelText by remember { mutableStateOf("") }
    var visibilityScope by remember { mutableIntStateOf(1) }
    var xRestrict by remember { mutableStateOf("none") }
    var isSexual by remember { mutableStateOf(false) }
    var illustAiType by remember { mutableIntStateOf(1) }
    var isOriginal by remember { mutableStateOf(true) }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var novelCover by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        selectedUris = uris.take(20)
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        novelCover = uri
    }

    val typeOptions = remember {
        listOf(
            "illust" to "插画",
            "manga" to "漫画",
            "novel" to "小说",
        )
    }
    val selectedTypeIndex = typeOptions.indexOfFirst { it.first == type }.takeIf { it >= 0 } ?: 0
    val isNovel = type == "novel"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text("发布作品", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Pixiv 投稿队列",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            PrimaryTabRow(
                selectedTabIndex = selectedTypeIndex,
                containerColor = Color.Transparent,
            ) {
                typeOptions.forEachIndexed { index, (value, label) ->
                    Tab(
                        selected = selectedTypeIndex == index,
                        onClick = { type = value },
                        text = { Text(label) },
                    )
                }
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("标题") },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
            )
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (isNovel) "简介" else "说明") },
                minLines = 2,
                shape = RoundedCornerShape(8.dp),
            )
            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("标签，空格、半角逗号、全角逗号均可分隔") },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
            )
            if (isNovel) {
                OutlinedTextField(
                    value = novelText,
                    onValueChange = { novelText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("正文（支持 [newpage] 分章节）") },
                    minLines = 8,
                    shape = RoundedCornerShape(8.dp),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = visibilityScope == 1, onClick = { visibilityScope = 1 }, label = { Text("公开") })
                FilterChip(selected = visibilityScope == 2, onClick = { visibilityScope = 2 }, label = { Text("好友") })
                FilterChip(selected = visibilityScope == 3, onClick = { visibilityScope = 3 }, label = { Text("非公开") })
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = xRestrict == "none", onClick = { xRestrict = "none" }, label = { Text("全年龄") })
                FilterChip(selected = xRestrict == "r18", onClick = { xRestrict = "r18" }, label = { Text("R18") })
                FilterChip(selected = xRestrict == "r18g", onClick = { xRestrict = "r18g" }, label = { Text("R18G") })
                FilterChip(selected = isSexual, onClick = { isSexual = !isSexual }, label = { Text("性描写") })
                FilterChip(selected = illustAiType == 2, onClick = { illustAiType = if (illustAiType == 2) 1 else 2 }, label = { Text("AI 辅助") })
                if (isNovel) {
                    FilterChip(selected = isOriginal, onClick = { isOriginal = !isOriginal }, label = { Text("原创") })
                }
            }
            if (isNovel) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = { coverPicker.launch("image/*") },
                        modifier = Modifier.weight(1f),
                        enabled = !isUploading,
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (novelCover == null) "选择封面（可选）" else "已选择封面")
                    }
                    Button(
                        onClick = {
                            val tags = tagsText.split(Regex("""[\s,，]+"""))
                            onUploadNovel(
                                title,
                                caption,
                                novelText,
                                tags,
                                visibilityScope,
                                xRestrict,
                                isSexual,
                                illustAiType,
                                isOriginal,
                                novelCover,
                            )
                        },
                        enabled = !isUploading,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("提交小说")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = { picker.launch("image/*") },
                        modifier = Modifier.weight(1f),
                        enabled = !isUploading,
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (selectedUris.isEmpty()) "选择图片" else "${selectedUris.size} 张图片")
                    }
                    Button(
                        onClick = {
                            val tags = tagsText.split(Regex("""[\s,，]+"""))
                            onUploadIllust(title, caption, tags, type, visibilityScope, xRestrict, isSexual, illustAiType, selectedUris)
                        },
                        enabled = !isUploading,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("提交")
                    }
                }
            }
            uploadStatus?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
