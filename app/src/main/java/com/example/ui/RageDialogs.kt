package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.ProjectAsset
import com.example.model.RageProject
import com.example.model.ScriptLanguage
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.RageColors
import com.example.viewmodel.ProjectDialogType
import com.example.viewmodel.TextPromptRequest

@Composable
fun ProjectModalDialog(
    type: ProjectDialogType,
    localProjects: List<RageProject>,
    onDismiss: () -> Unit,
    onCreateNewProject: (String) -> Unit,
    onOpenLocalProject: (RageProject) -> Unit,
    onImportProjectFile: () -> Unit
) {
    var projectName by remember(type) { mutableStateOf("Meu Projeto") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RageColors.SurfaceModal,
            border = BorderStroke(1.dp, Color(0xFF3A484F)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("RAGE PROJECT MANAGER", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = Color(0xFF9AC77D), letterSpacing = 1.2.sp)
                        Text(
                            text = if (type == ProjectDialogType.NEW) "Criar projeto" else "Abrir projeto",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = RageColors.TextPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar", tint = RageColors.TextSecondary)
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (type == ProjectDialogType.NEW) {
                    OutlinedTextField(
                        value = projectName,
                        onValueChange = { projectName = it },
                        label = { Text("Nome do projeto") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    RageHelperCopy("Um projeto novo começa com uma cena principal e objetos de demonstração. O projeto atual continuará salvo localmente.")
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        RageWideButton("Cancelar", Icons.Default.Close, onClick = onDismiss, modifier = Modifier.weight(1f))
                        RageWideButton("Criar projeto", Icons.Default.NoteAdd, primary = true, onClick = { onCreateNewProject(projectName) }, modifier = Modifier.weight(1f))
                    }
                } else {
                    if (localProjects.isEmpty()) {
                        RageHelperCopy("Nenhum projeto salvo neste dispositivo. Importe um arquivo .rageproj.")
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            items(localProjects, key = { it.id }) { item ->
                                Surface(
                                    onClick = { onOpenLocalProject(item) },
                                    shape = RoundedCornerShape(7.dp),
                                    color = Color(0xFF202C33),
                                    border = BorderStroke(1.dp, Color(0xFF34434A)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color(0xFFB3E18F), modifier = Modifier.size(18.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFD6E1DF), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${item.scenes.size} cena(s) · ${item.updatedAt.take(19).replace('T', ' ')}", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = Color(0xFF87989C))
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF80918F), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        RageWideButton("Importar .rageproj", Icons.Default.Upload, onClick = {
                            onDismiss()
                            onImportProjectFile()
                        }, modifier = Modifier.weight(1f))
                        RageWideButton("Fechar", Icons.Default.Close, onClick = onDismiss, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun ScriptCreatorDialog(
    targetObjectName: String?,
    existingScripts: List<ProjectAsset>,
    onDismiss: () -> Unit,
    onCreateAndAttach: (String, ScriptLanguage, String) -> Unit,
    onAttachExisting: (ProjectAsset) -> Unit
) {
    var scriptName by remember { mutableStateOf("ObjectBehavior") }
    var selectedLang by remember { mutableStateOf(ScriptLanguage.KOTLIN) }
    var code by remember(selectedLang) { mutableStateOf(selectedLang.template(scriptName.ifBlank { "Behavior" })) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RageColors.SurfaceModal,
            border = BorderStroke(1.dp, Color(0xFF3A484F)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("SISTEMA DE SCRIPTS", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.AccentLime)
                        Text("Adicionar Script", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = RageColors.TextPrimary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar", tint = RageColors.TextSecondary)
                    }
                }

                RageHelperCopy(
                    if (targetObjectName != null) "Será vinculado a \"$targetObjectName\" e salvo automaticamente na pasta SCRIPTS."
                    else "Será salvo automaticamente na pasta SCRIPTS em Gerenciamento de Arquivos."
                )

                OutlinedTextField(
                    value = scriptName,
                    onValueChange = { next ->
                        scriptName = next
                    },
                    label = { Text("Nome do script") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("script_name_input")
                )

                Text("Linguagem de programação", fontSize = 11.sp, color = RageColors.TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScriptLanguage.entries.forEach { lang ->
                        val active = lang == selectedLang
                        Surface(
                            onClick = {
                                selectedLang = lang
                                code = lang.template(scriptName.ifBlank { "Behavior" })
                            },
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) Color(0xFF2B3F31) else Color(0xFF1D2830),
                            border = BorderStroke(1.dp, if (active) RageColors.AccentLime else Color(0xFF33434B)),
                            modifier = Modifier.testTag("script_lang_${lang.ext}")
                        ) {
                            Text(
                                text = "${lang.label} (.${lang.ext})",
                                fontFamily = DmMonoFontFamily,
                                fontSize = 10.sp,
                                color = if (active) RageColors.AccentMint else RageColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Código") },
                    textStyle = TextStyle(fontFamily = DmMonoFontFamily, fontSize = 11.sp, color = RageColors.TextPrimary),
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier.fillMaxWidth().testTag("script_code_input")
                )

                if (existingScripts.isNotEmpty() && targetObjectName != null) {
                    Text("Ou escolha um script existente em SCRIPTS:", fontSize = 11.sp, color = RageColors.TextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        existingScripts.forEach { asset ->
                            Surface(
                                onClick = {
                                    onAttachExisting(asset)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF1D2830),
                                border = BorderStroke(1.dp, Color(0xFF33434B))
                            ) {
                                Text(asset.name, fontFamily = DmMonoFontFamily, fontSize = 10.sp, color = RageColors.AccentMint, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    RageWideButton("Cancelar", Icons.Default.Close, onClick = onDismiss, modifier = Modifier.weight(1f))
                    RageWideButton(
                        text = "Salvar e Vincular",
                        icon = Icons.Default.Check,
                        primary = true,
                        onClick = { onCreateAndAttach(scriptName, selectedLang, code) },
                        modifier = Modifier.weight(1f).testTag("script_save_attach_button")
                    )
                }
            }
        }
    }
}

@Composable
fun ScriptEditorDialog(
    asset: ProjectAsset,
    initialCode: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var code by remember(asset.id) { mutableStateOf(initialCode) }
    val extension = asset.name.substringAfterLast('.', "")
    val languageLabel = ScriptLanguage.entries.firstOrNull { it.ext.equals(extension, ignoreCase = true) }?.label ?: "Source"
    val lineCount = remember(code) { code.count { it == '\n' } + 1 }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RageColors.SurfaceModal,
            border = BorderStroke(1.dp, Color(0xFF3A484F)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("EDITAR SCRIPT · ${asset.name}", fontFamily = DmMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = RageColors.AccentMint)
                Text("$languageLabel · $lineCount linhas · ${code.length} caracteres", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextMuted)
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    textStyle = TextStyle(fontFamily = DmMonoFontFamily, fontSize = 11.sp, color = RageColors.TextPrimary),
                    minLines = 7,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
                RageHelperCopy("O editor salva o código-fonte como asset. Compilação e execução de scripts ainda não estão disponíveis nesta versão.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    RageWideButton("Fechar", Icons.Default.Close, onClick = onDismiss, modifier = Modifier.weight(1f))
                    RageWideButton("Salvar", Icons.Default.Save, primary = true, onClick = { onSave(code) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun InspectorAddDialog(
    objectName: String,
    hasCollider: Boolean,
    hasPhysicsBody: Boolean,
    onDismiss: () -> Unit,
    onAddScript: () -> Unit,
    onAddCollider: (com.example.model.ColliderShape) -> Unit,
    onRemoveCollider: () -> Unit,
    onAddPhysicsBody: () -> Unit,
    onRemovePhysicsBody: () -> Unit,
    onDuplicateObject: () -> Unit,
    onDeleteObject: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = RageColors.SurfaceModal,
            border = BorderStroke(1.dp, Color(0xFF3A484F)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ADD · $objectName", fontFamily = DmMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = RageColors.AccentMint)
                Text("COMPONENTES MANUAIS", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextMuted)
                if (hasCollider) {
                    RageWideButton("Remover colisor", Icons.Default.Delete, onClick = onRemoveCollider)
                } else {
                    RageWideButton("Adicionar colisor · Caixa", Icons.Default.CropSquare, onClick = { onAddCollider(com.example.model.ColliderShape.BOX) })
                    RageWideButton("Adicionar colisor · Malha exata", Icons.Default.ViewInAr, onClick = { onAddCollider(com.example.model.ColliderShape.MESH) })
                }
                if (hasPhysicsBody) {
                    RageWideButton("Remover corpo físico", Icons.Default.Delete, onClick = onRemovePhysicsBody)
                } else {
                    RageWideButton("Adicionar corpo físico", Icons.Default.Add, onClick = onAddPhysicsBody)
                }
                HorizontalDivider(color = RageColors.Border)
                RageWideButton("Adicionar Script ao objeto", Icons.Default.Code, primary = true, onClick = onAddScript)
                RageWideButton("Duplicar objeto", Icons.Default.ContentCopy, onClick = onDuplicateObject)
                RageWideButton("Excluir objeto", Icons.Default.Delete, danger = true, onClick = onDeleteObject)
                RageWideButton("Cancelar", Icons.Default.Close, onClick = onDismiss)
            }
        }
    }
}

@Composable
fun FileManagerAddDialog(
    onDismiss: () -> Unit,
    onImportAssets: () -> Unit,
    onCreateScript: () -> Unit,
    onSavePreset: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = RageColors.SurfaceModal,
            border = BorderStroke(1.dp, Color(0xFF3A484F)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("GERENCIAMENTO DE ARQUIVOS · ADD", fontFamily = DmMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = RageColors.AccentMint)
                RageWideButton("Importar Texturas / Modelos / Arquivos", Icons.Default.Upload, primary = true, onClick = {
                    onDismiss()
                    onImportAssets()
                })
                RageWideButton("Criar novo Script", Icons.Default.Code, onClick = {
                    onDismiss()
                    onCreateScript()
                })
                RageWideButton("Salvar cena atual como Preset", Icons.Default.BookmarkAdd, onClick = {
                    onDismiss()
                    onSavePreset()
                })
                RageWideButton("Cancelar", Icons.Default.Close, onClick = onDismiss)
            }
        }
    }
}

@Composable
fun RageTextPromptDialog(
    request: TextPromptRequest,
    onDismiss: () -> Unit
) {
    var value by remember(request) { mutableStateOf(request.initial) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RageColors.SurfaceModal,
            border = BorderStroke(1.dp, Color(0xFF3A484F)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("RAGE ENGINE", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = Color(0xFF9AC77D), letterSpacing = 1.2.sp)
                Spacer(Modifier.height(4.dp))
                Text(request.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = RageColors.TextPrimary)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    RageWideButton("Cancelar", Icons.Default.Close, onClick = onDismiss, modifier = Modifier.weight(1f))
                    RageWideButton("OK", Icons.Default.Check, primary = true, onClick = {
                        request.onConfirm(value)
                        onDismiss()
                    }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun RageColorPickerDialog(
    initialHex: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val parsed = remember(initialHex) {
        runCatching { android.graphics.Color.parseColor(initialHex) }.getOrDefault(0xFF83AEB2.toInt())
    }
    var red by remember(parsed) { mutableFloatStateOf(((parsed shr 16) and 0xFF) / 255f) }
    var green by remember(parsed) { mutableFloatStateOf(((parsed shr 8) and 0xFF) / 255f) }
    var blue by remember(parsed) { mutableFloatStateOf((parsed and 0xFF) / 255f) }

    val hex = String.format(
        java.util.Locale.US,
        "#%02x%02x%02x",
        (red * 255).toInt().coerceIn(0, 255),
        (green * 255).toInt().coerceIn(0, 255),
        (blue * 255).toInt().coerceIn(0, 255)
    )

    val presets = listOf(
        "#83aeb2", "#536b5b", "#a4df79", "#fff0cf", "#f0b34b",
        "#bd8d7e", "#6e8db7", "#d7eaff", "#e59a87", "#ffffff", "#26313a"
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RageColors.SurfaceModal,
            border = BorderStroke(1.dp, Color(0xFF3A484F)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("SELECIONAR COR", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = Color(0xFF9AC77D), letterSpacing = 1.2.sp)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(red, green, blue))
                            .border(1.dp, RageColors.Border, RoundedCornerShape(8.dp))
                    )
                    Text(hex.uppercase(), fontFamily = DmMonoFontFamily, fontSize = 15.sp, color = RageColors.TextPrimary)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.take(6).forEach { pHex ->
                        val c = Color(android.graphics.Color.parseColor(pHex))
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(1.dp, RageColors.Border, CircleShape)
                                .clickable {
                                    val pc = android.graphics.Color.parseColor(pHex)
                                    red = ((pc shr 16) and 0xFF) / 255f
                                    green = ((pc shr 8) and 0xFF) / 255f
                                    blue = (pc and 0xFF) / 255f
                                }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                RageSliderField("R · ${(red * 255).toInt()}", red, 0f..1f, { red = it })
                RageSliderField("G · ${(green * 255).toInt()}", green, 0f..1f, { green = it })
                RageSliderField("B · ${(blue * 255).toInt()}", blue, 0f..1f, { blue = it })
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    RageWideButton("Cancelar", Icons.Default.Close, onClick = onDismiss, modifier = Modifier.weight(1f))
                    RageWideButton("Aplicar", Icons.Default.Check, primary = true, onClick = { onConfirm(hex) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
