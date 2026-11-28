package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.*
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.RageColors
import com.example.viewmodel.RageUiState
import com.example.viewmodel.RageViewModel
import java.util.Locale

@Composable
fun HierarchyPanel(
    state: RageUiState,
    viewModel: RageViewModel,
    modifier: Modifier = Modifier
) {
    val objects = state.objects
    val query = state.hierarchySearch.trim()
    val filteredIds = remember(objects, query) {
        if (query.isEmpty()) objects.map { it.id }.toSet()
        else objects.filter { it.name.contains(query, ignoreCase = true) }.map { it.id }.toSet()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (filteredIds.isEmpty()) {
            RageHelperCopy(stringResource(R.string.empty_hierarchy))
        } else {
            HierarchyTreeLevel(
                objects = objects,
                filteredIds = filteredIds,
                selectedId = state.selectedId,
                contextMenuObjectId = state.contextMenuObjectId,
                parentId = null,
                depth = 0,
                viewModel = viewModel,
                onSelect = { viewModel.selectAndInspect(it) },
                onToggleVisible = { viewModel.toggleVisibility(it) }
            )
        }
    }
}

@Composable
private fun HierarchyTreeLevel(
    objects: List<SceneObject>,
    filteredIds: Set<String>,
    selectedId: String?,
    contextMenuObjectId: String?,
    parentId: String?,
    depth: Int,
    viewModel: RageViewModel,
    onSelect: (String) -> Unit,
    onToggleVisible: (String) -> Unit
) {
    val children = objects.filter { it.parentId == parentId }
    children.forEach { obj ->
        val showSelf = obj.id in filteredIds || objects.any { it.parentId == obj.id && it.id in filteredIds }
        if (showSelf) {
            val isChosen = obj.id == selectedId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (depth * 10).dp)
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isChosen) RageColors.AccentMutedGreen else Color(0xFF1A2229))
                    .border(
                        1.dp,
                        if (isChosen) RageColors.BorderActive else Color(0xFF2B363F),
                        RoundedCornerShape(4.dp)
                    )
                    .pointerInput(obj.id) {
                        detectTapGestures(
                            onTap = { onSelect(obj.id) },
                            onLongPress = { viewModel.showHierarchyContextMenu(obj.id) }
                        )
                    }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
                    .testTag("hierarchy_item_${obj.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = obj.name.uppercase(),
                    color = if (isChosen) RageColors.AccentMint else RageColors.TextPrimary,
                    fontFamily = DmMonoFontFamily,
                    fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { onToggleVisible(obj.id) },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = if (obj.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = stringResource(R.string.cd_toggle_visibility),
                        tint = if (obj.visible) RageColors.TextSecondary else RageColors.TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                }
                DropdownMenu(
                    expanded = contextMenuObjectId == obj.id,
                    onDismissRequest = { viewModel.showHierarchyContextMenu(null) }
                ) {
                    DropdownMenuItem(text = { Text("Adicionar filho: Cubo") }, onClick = {
                        viewModel.showHierarchyContextMenu(null)
                        viewModel.addChildObject(ObjectKind.CUBE)
                    })
                    DropdownMenuItem(text = { Text("Adicionar filho: Grupo") }, onClick = {
                        viewModel.showHierarchyContextMenu(null)
                        viewModel.addChildObject(ObjectKind.GROUP)
                    })
                    DropdownMenuItem(text = { Text("Adicionar filho: Câmera") }, onClick = {
                        viewModel.showHierarchyContextMenu(null)
                        viewModel.addChildObject(ObjectKind.CAMERA)
                    })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Duplicar objeto e filhos") }, onClick = viewModel::duplicateSelected)
                    DropdownMenuItem(text = { Text("Renomear") }, onClick = viewModel::promptRenameSelected)
                    DropdownMenuItem(text = { Text("Copiar subárvore") }, onClick = viewModel::copySelectedToClipboard)
                    DropdownMenuItem(text = { Text("Colar como filho") }, onClick = viewModel::pasteClipboardAsChild)
                    DropdownMenuItem(text = { Text("Salvar como prefab") }, onClick = viewModel::saveSelectedAsPrefab)
                    if (obj.parentId != null) {
                        DropdownMenuItem(text = { Text("Desvincular pai") }, onClick = viewModel::unparentSelected)
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Excluir objeto e filhos", color = RageColors.Danger) },
                        onClick = viewModel::removeSelected
                    )
                }
            }
            if (objects.any { it.parentId == obj.id }) {
                HierarchyTreeLevel(
                    objects = objects,
                    filteredIds = filteredIds,
                    selectedId = selectedId,
                    contextMenuObjectId = contextMenuObjectId,
                    parentId = obj.id,
                    depth = depth + 1,
                    viewModel = viewModel,
                    onSelect = onSelect,
                    onToggleVisible = onToggleVisible
                )
            }
        }
    }
}

@Composable
fun InspectorPanel(
    state: RageUiState,
    viewModel: RageViewModel,
    modifier: Modifier = Modifier
) {
    val selected = state.selectedObject
    val objects = state.objects
    val assets = state.project.assets
    val textureAssets = remember(assets) { assets.filter { it.kind == AssetKind.TEXTURE } }
    val scriptAssets = remember(assets) { assets.filter { it.kind == AssetKind.SCRIPT || it.folder == "Scripts" } }
    var showColorDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(RageColors.Surface)
            .border(0.5.dp, RageColors.Border)
    ) {
        if (selected == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF1A2229))
                            .border(1.dp, RageColors.Border, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("SEM SELEÇÃO", fontFamily = DmMonoFontFamily, fontSize = 11.sp, color = RageColors.TextMuted)
                    }
                    Spacer(Modifier.height(10.dp))
                    RageHelperCopy(stringResource(R.string.empty_inspector))
                }
            }
            return
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            // Top selected object name box (e.g. CUBE) matching the sketch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF1D2730))
                    .border(1.dp, Color(0xFF3E4D55), RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BasicTextField(
                    value = selected.name,
                    onValueChange = { next -> viewModel.updateSelected { it.copy(name = next) } },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = RageColors.TextPrimary,
                        fontFamily = DmMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    ),
                    cursorBrush = SolidColor(RageColors.AccentLime),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { viewModel.removeSelected() },
                    modifier = Modifier.size(28.dp).testTag("inspector_delete_icon")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_delete_object), tint = RageColors.Danger, modifier = Modifier.size(15.dp))
                }
            }

            Spacer(Modifier.height(6.dp))

            // Sketch Tabs: [cube icon] MOVIMENTO and OPÇÕES
            val movSelected = state.inspectorTab == InspectorTab.MOVIMENTO
            Surface(
                onClick = { viewModel.setInspectorTab(InspectorTab.MOVIMENTO) },
                shape = RoundedCornerShape(4.dp),
                color = if (movSelected) Color(0xFF283B30) else Color(0xFF1A2229),
                border = BorderStroke(1.dp, if (movSelected) RageColors.BorderActive else Color(0xFF344149)),
                modifier = Modifier.fillMaxWidth().testTag("inspector_tab_movimento")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ViewInAr,
                        contentDescription = null,
                        tint = if (movSelected) RageColors.AccentLime else RageColors.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "MOVIMENTO",
                        fontFamily = DmMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (movSelected) RageColors.AccentMint else RageColors.TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(5.dp))

            val opcSelected = state.inspectorTab == InspectorTab.OPCOES
            Surface(
                onClick = { viewModel.setInspectorTab(InspectorTab.OPCOES) },
                shape = RoundedCornerShape(4.dp),
                color = if (opcSelected) Color(0xFF283B30) else Color(0xFF1A2229),
                border = BorderStroke(1.dp, if (opcSelected) RageColors.BorderActive else Color(0xFF344149)),
                modifier = Modifier.wrapContentWidth().testTag("inspector_tab_opcoes")
            ) {
                Text(
                    text = "OPÇÕES",
                    fontFamily = DmMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = if (opcSelected) RageColors.AccentMint else RageColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = RageColors.Border)

            // Scrollable properties body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 6.dp, bottom = 44.dp)
            ) {
                if (state.inspectorTab == InspectorTab.MOVIMENTO) {
                    RageVectorRow("POSIÇÃO", selected.position, onVectorChange = { v -> viewModel.updateSelected { it.copy(position = v) } })
                    HorizontalDivider(color = Color(0xFF2A353D))
                    RageVectorRow("ROTAÇÃO", selected.rotation, onVectorChange = { v -> viewModel.updateSelected { it.copy(rotation = v) } })
                    HorizontalDivider(color = Color(0xFF2A353D))
                    RageVectorRow("ESCALA", selected.scale, onVectorChange = { v -> viewModel.updateSelected { it.copy(scale = v) } })
                    HorizontalDivider(color = Color(0xFF2A353D))

                    val descendants = remember(selected.id, objects) { viewModel.descendantsOf(selected.id) }
                    val groupOptions = remember(objects, selected.id, descendants) {
                        listOf("" to "Raiz da cena") +
                            objects.filter { it.id != selected.id && it.id !in descendants }
                                .map { it.id to it.name }
                    }
                    val parentLabel = groupOptions.firstOrNull { it.first == (selected.parentId ?: "") }?.second ?: "Raiz da cena"
                    RageDropdownField(
                        label = "Objeto pai",
                        selectedLabel = parentLabel,
                        options = groupOptions,
                        onSelect = { pid -> viewModel.setParentForSelected(pid.ifEmpty { null }) }
                    )
                } else {
                    InspectorOptionsTabContent(
                        selected = selected,
                        state = state,
                        textureAssets = textureAssets,
                        scriptAssets = scriptAssets,
                        viewModel = viewModel,
                        onOpenColorPicker = { showColorDialog = true }
                    )
                }
            }
        }

        // Bottom-right anchored ADD button matching the sketch
        Surface(
            onClick = { viewModel.setShowInspectorAddSheet(true) },
            shape = RoundedCornerShape(4.dp),
            color = Color(0xFF24332C),
            border = BorderStroke(1.dp, Color(0xFF4D6652)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .testTag("inspector_add_button")
        ) {
            Text(
                text = "ADD",
                fontFamily = DmMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = RageColors.AccentMint,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }

    if (showColorDialog && selected != null) {
        val currentHex = if (selected.type == ObjectKind.MODEL) selected.materialColor ?: "#ffffff" else selected.color
        RageColorPickerDialog(
            initialHex = currentHex,
            onDismiss = { showColorDialog = false },
            onConfirm = { newHex ->
                showColorDialog = false
                viewModel.updateSelected {
                    if (it.type == ObjectKind.MODEL) it.copy(materialColor = newHex) else it.copy(color = newHex)
                }
            }
        )
    }
}

@Composable
private fun InspectorOptionsTabContent(
    selected: SceneObject,
    state: RageUiState,
    textureAssets: List<ProjectAsset>,
    scriptAssets: List<ProjectAsset>,
    viewModel: RageViewModel,
    onOpenColorPicker: () -> Unit
) {
    RageSectionHeader("COLISÃO & FÍSICA")
    RageHelperCopy("Nada é adicionado automaticamente. Estes componentes e parâmetros são salvos no projeto; a simulação física ainda não está implementada no renderer atual.")
    val collider = selected.collider
    var collisionMaskInput by remember(selected.id, collider?.collisionMask) {
        mutableStateOf(collider?.collisionMask?.toString().orEmpty())
    }
    if (collider == null) {
        RageWideButton("Adicionar colisor…", Icons.Default.Add, onClick = { viewModel.setShowInspectorAddSheet(true) })
    } else {
        RageDropdownField(
            label = "Forma do colisor",
            selectedLabel = collider.shape.labelPt,
            options = ColliderShape.entries.map { it to it.labelPt },
            onSelect = { shape -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(shape = shape, fitToGeometry = shape == ColliderShape.MESH)) } }
        )
        RageCheckField("Colisor ativo", collider.enabled, { enabled -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(enabled = enabled)) } })
        RageCheckField("Trigger (sem resposta física)", collider.isTrigger, { trigger -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(isTrigger = trigger)) } })
        if (collider.shape == ColliderShape.MESH) {
            RageCheckField("Ajustar à geometria exata", collider.fitToGeometry, { fit -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(fitToGeometry = fit)) } })
            RageCheckField("Malha convexa", collider.convex, { convex -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(convex = convex)) } })
        } else {
            RageVectorRow("DIMENSÕES", collider.dimensions, onVectorChange = { dimensions -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(dimensions = dimensions)) } })
        }
        if (collider.shape == ColliderShape.SPHERE || collider.shape == ColliderShape.CAPSULE) {
            RageSliderField(String.format(Locale.US, "Raio · %.2f", collider.radius), collider.radius, 0.01f..10f, { radius -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(radius = radius)) } })
        }
        if (collider.shape == ColliderShape.CAPSULE) {
            RageSliderField(String.format(Locale.US, "Altura · %.2f", collider.height), collider.height, 0.02f..20f, { height -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(height = height)) } })
        }
        RageVectorRow("CENTRO", collider.center, onVectorChange = { center -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(center = center)) } })
        RageSliderField("Camada · ${collider.layer}", collider.layer.toFloat(), 1f..32f, { layer -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(layer = layer.toInt().coerceIn(1, 32))) } })
        OutlinedTextField(
            value = collisionMaskInput,
            onValueChange = { raw ->
                collisionMaskInput = raw
                raw.toIntOrNull()?.let { mask -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(collisionMask = mask)) } }
            },
            label = { Text("Máscara (-1 = todas)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        RageSliderField(String.format(Locale.US, "Atrito · %.2f", collider.friction), collider.friction, 0f..1.5f, { friction -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(friction = friction)) } })
        RageSliderField(String.format(Locale.US, "Restituição · %.2f", collider.restitution), collider.restitution, 0f..1f, { bounce -> viewModel.updateSelected { it.copy(collider = (it.collider ?: collider).copy(restitution = bounce)) } })
        RageWideButton("Remover colisor", Icons.Default.Delete, onClick = viewModel::removeColliderFromSelected)
    }

    val body = selected.physicsBody
    if (body == null) {
        RageWideButton("Adicionar corpo físico…", Icons.Default.Add, onClick = { viewModel.setShowInspectorAddSheet(true) })
    } else {
        RageDropdownField(
            label = "Tipo de corpo",
            selectedLabel = body.bodyType.labelPt,
            options = PhysicsBodyType.entries.map { it to it.labelPt },
            onSelect = { type -> viewModel.updateSelected { it.copy(physicsBody = (it.physicsBody ?: body).copy(bodyType = type)) } }
        )
        RageSliderField(String.format(Locale.US, "Massa · %.2f kg", body.mass), body.mass, 0.1f..100f, { mass -> viewModel.updateSelected { it.copy(physicsBody = (it.physicsBody ?: body).copy(mass = mass)) } })
        RageCheckField("Usar gravidade", body.useGravity, { gravity -> viewModel.updateSelected { it.copy(physicsBody = (it.physicsBody ?: body).copy(useGravity = gravity)) } })
        RageSliderField(String.format(Locale.US, "Amortecimento linear · %.2f", body.linearDamping), body.linearDamping, 0f..1f, { damping -> viewModel.updateSelected { it.copy(physicsBody = (it.physicsBody ?: body).copy(linearDamping = damping)) } })
        RageSliderField(String.format(Locale.US, "Amortecimento angular · %.2f", body.angularDamping), body.angularDamping, 0f..1f, { damping -> viewModel.updateSelected { it.copy(physicsBody = (it.physicsBody ?: body).copy(angularDamping = damping)) } })
        RageCheckField("Colisão contínua", body.continuousCollision, { continuous -> viewModel.updateSelected { it.copy(physicsBody = (it.physicsBody ?: body).copy(continuousCollision = continuous)) } })
        RageCheckField("Congelar rotação", body.freezeRotation, { frozen -> viewModel.updateSelected { it.copy(physicsBody = (it.physicsBody ?: body).copy(freezeRotation = frozen)) } })
        RageWideButton("Remover corpo físico", Icons.Default.Delete, onClick = viewModel::removePhysicsBodyFromSelected)
    }
    HorizontalDivider(color = Color(0xFF2A353D), modifier = Modifier.padding(vertical = 8.dp))

    // 1. Adicionar Scripts section (available on every object!)
    RageSectionHeader("ADICIONAR SCRIPTS")
    RageWideButton(
        text = "Adicionar Script",
        icon = Icons.Default.Add,
        primary = true,
        onClick = { viewModel.openScriptCreator(selected.id) },
        modifier = Modifier.testTag("inspector_add_script_button")
    )

    if (selected.attachedScripts.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
            selected.attachedScripts.forEach { script ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF1B262D))
                        .border(1.dp, Color(0xFF32424A), RoundedCornerShape(5.dp))
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Checkbox(
                        checked = script.enabled,
                        onCheckedChange = { viewModel.toggleScriptEnabledOnSelected(script.assetId) },
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(script.name, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = RageColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(script.language, fontFamily = DmMonoFontFamily, fontSize = 8.sp, color = RageColors.AccentLime)
                    }
                    IconButton(
                        onClick = {
                            scriptAssets.firstOrNull { it.id == script.assetId }?.let(viewModel::openScriptEditor)
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar", tint = RageColors.TextSecondary, modifier = Modifier.size(13.dp))
                    }
                    IconButton(
                        onClick = { viewModel.detachScriptFromSelected(script.assetId) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Desvincular", tint = RageColors.Danger, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }

    // 2. Material section for mesh / model objects
    if (selected.type !in setOf(ObjectKind.GROUP, ObjectKind.LIGHT, ObjectKind.AUDIO_SOURCE, ObjectKind.AUDIO_LISTENER, ObjectKind.CAMERA)) {
        HorizontalDivider(color = Color(0xFF2A353D), modifier = Modifier.padding(top = 8.dp))
        RageSectionHeader("MATERIAL")
        val activeHex = if (selected.type == ObjectKind.MODEL) selected.materialColor ?: "#ffffff" else selected.color
        val previewColor = remember(activeHex) {
            runCatching { Color(android.graphics.Color.parseColor(activeHex)) }.getOrDefault(Color(0xFF83AEB2))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 40.dp)
                .clickable(onClick = onOpenColorPicker)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Cor base", color = Color(0xFFAAB8B9), fontSize = 11.sp)
            Box(
                modifier = Modifier
                    .size(width = 34.dp, height = 22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(previewColor)
                    .border(1.dp, RageColors.Border, RoundedCornerShape(4.dp))
            )
        }
        RageSliderField(
            label = String.format(Locale.US, "Rugosidade · %.2f", selected.roughness ?: 0.72f),
            value = selected.roughness ?: 0.72f,
            valueRange = 0f..1f,
            onValueChange = { r -> viewModel.updateSelected { it.copy(roughness = r) } }
        )
        RageSliderField(
            label = String.format(Locale.US, "Metallicidade · %.2f", selected.metalness ?: 0.05f),
            value = selected.metalness ?: 0.05f,
            valueRange = 0f..1f,
            onValueChange = { m -> viewModel.updateSelected { it.copy(metalness = m) } }
        )
        val texOptions = listOf("" to "Sem textura") + textureAssets.map { it.id to it.name }
        RageDropdownField(
            label = "Textura (Base)",
            selectedLabel = texOptions.firstOrNull { it.first == (selected.textureAssetId ?: "") }?.second ?: "Sem textura",
            options = texOptions,
            onSelect = { tid -> viewModel.updateSelected { it.copy(textureAssetId = tid.ifEmpty { null }) } }
        )
    }

    // 3. Light config (Sun / Point / Spot)
    if (selected.type == ObjectKind.CAMERA) {
        HorizontalDivider(color = Color(0xFF2A353D), modifier = Modifier.padding(top = 8.dp))
        RageSectionHeader("CÂMERA DE CENA")
        val camera = selected.camera ?: CameraSettings()
        RageCheckField("Câmera primária do Play", camera.primary, { primary -> viewModel.updateSelected { it.copy(camera = camera.copy(primary = primary)) } })
        RageSliderField(String.format(Locale.US, "Campo de visão · %.0f°", camera.fieldOfView), camera.fieldOfView, 20f..120f, { fov -> viewModel.updateSelected { it.copy(camera = camera.copy(fieldOfView = fov)) } })
        RageSliderField(String.format(Locale.US, "Plano próximo · %.2f m", camera.nearClip), camera.nearClip, 0.01f..2f, { near -> viewModel.updateSelected { it.copy(camera = camera.copy(nearClip = near.coerceAtMost(camera.farClip - 0.1f))) } })
        RageSliderField(String.format(Locale.US, "Plano distante · %.0f m", camera.farClip), camera.farClip, 20f..2000f, { far -> viewModel.updateSelected { it.copy(camera = camera.copy(farClip = far.coerceAtLeast(camera.nearClip + 0.1f))) } })
    }

    if (selected.type == ObjectKind.LIGHT) {
        HorizontalDivider(color = Color(0xFF2A353D), modifier = Modifier.padding(top = 8.dp))
        RageSectionHeader("LUZ (${(selected.lightType ?: LightType.POINT).labelPt.uppercase()})")
        val lt = selected.lightType ?: LightType.POINT
        RageDropdownField(
            label = "Tipo de luz",
            selectedLabel = lt.labelPt,
            options = LightType.entries.map { it to it.labelPt },
            onSelect = { next -> viewModel.updateSelected { it.copy(lightType = next) } }
        )
        RageWideButton("Cor da luz", Icons.Default.Palette, onClick = onOpenColorPicker)
        RageSliderField(
            label = String.format(Locale.US, "Intensidade · %.1f", selected.lightIntensity ?: 45f),
            value = selected.lightIntensity ?: 45f,
            valueRange = 0f..(if (lt == LightType.SUN) 10f else 180f),
            onValueChange = { v -> viewModel.updateSelected { it.copy(lightIntensity = v) } }
        )
        if (lt != LightType.SUN) {
            RageSliderField(
                label = "Alcance · ${(selected.lightDistance ?: 18f).toInt()} m",
                value = selected.lightDistance ?: 18f,
                valueRange = 2f..80f,
                onValueChange = { v -> viewModel.updateSelected { it.copy(lightDistance = v) } }
            )
        }
        if (lt == LightType.SPOT) {
            RageSliderField(
                label = "Abertura · ${(selected.lightAngle ?: 38f).toInt()}°",
                value = selected.lightAngle ?: 38f,
                valueRange = 5f..85f,
                onValueChange = { v -> viewModel.updateSelected { it.copy(lightAngle = v) } }
            )
        }
    }

    // 4. Terrain config
    if (selected.type == ObjectKind.TERRAIN) {
        HorizontalDivider(color = Color(0xFF2A353D), modifier = Modifier.padding(top = 8.dp))
        RageSectionHeader("TERRENO")
        RageSliderField(
            label = String.format(Locale.US, "Relevo · %.2f m", selected.terrainAmplitude ?: 1.35f),
            value = selected.terrainAmplitude ?: 1.35f,
            valueRange = 0.1f..5f,
            onValueChange = { a -> viewModel.updateSelected { it.copy(terrainAmplitude = a) } }
        )
        RageSliderField(
            label = String.format(Locale.US, "Frequência · %.2f", selected.terrainFrequency ?: 0.28f),
            value = selected.terrainFrequency ?: 0.28f,
            valueRange = 0.08f..0.65f,
            onValueChange = { f -> viewModel.updateSelected { it.copy(terrainFrequency = f) } }
        )
        RageWideButton("Nova formação", Icons.Default.Layers, onClick = {
            viewModel.updateSelected { it.copy(terrainSeed = (it.terrainSeed ?: 7) + 1) }
        })
    }

    // 5. UI component config
    if (selected.type == ObjectKind.UI_ELEMENT) {
        HorizontalDivider(color = Color(0xFF2A353D), modifier = Modifier.padding(top = 8.dp))
        RageSectionHeader("COMPONENTE UI")
        val uk = selected.uiKind ?: UiComponentKind.WIDGETS
        RageDropdownField(
            label = "Tipo de UI",
            selectedLabel = uk.label,
            options = UiComponentKind.entries.map { it to it.label },
            onSelect = { next -> viewModel.updateSelected { it.copy(uiKind = next) } }
        )
    }

    // 6. Effect config
    if (selected.type == ObjectKind.EFFECT) {
        HorizontalDivider(color = Color(0xFF2A353D), modifier = Modifier.padding(top = 8.dp))
        RageSectionHeader("EFEITO")
        val ek = selected.effectKind ?: EffectKind.PARTICLE_EMITTER
        RageDropdownField(
            label = "Tipo de efeito",
            selectedLabel = ek.label,
            options = EffectKind.entries.map { it to it.label },
            onSelect = { next -> viewModel.updateSelected { it.copy(effectKind = next) } }
        )
        RageSliderField(
            label = "Taxa · ${(selected.effectRate ?: 24f).toInt()}/s",
            value = selected.effectRate ?: 24f,
            valueRange = 4f..80f,
            onValueChange = { r -> viewModel.updateSelected { it.copy(effectRate = r) } }
        )
        RageSliderField(
            label = String.format(Locale.US, "Intensidade · %.2f", selected.effectStrength ?: 1.5f),
            value = selected.effectStrength ?: 1.5f,
            valueRange = 0.2f..4f,
            onValueChange = { s -> viewModel.updateSelected { it.copy(effectStrength = s) } }
        )
    }

    // 7. S-O-S-E Audio config
    if (selected.type == ObjectKind.AUDIO_SOURCE || selected.type == ObjectKind.AUDIO_LISTENER) {
        HorizontalDivider(color = Color(0xFF2A353D), modifier = Modifier.padding(top = 8.dp))
        RageSectionHeader("ÁUDIO S-O-S-E (GEOMETRIA REAL)")
        val cfg = selected.soseConfig ?: SoseAudioConfig()
        RageSliderField(
            label = "Nível sonoro · ${cfg.sourceGainDb.toInt()} dB",
            value = cfg.sourceGainDb,
            valueRange = 20f..110f,
            onValueChange = { v -> viewModel.updateSelected { it.copy(soseConfig = cfg.copy(sourceGainDb = v)) } }
        )
        RageSliderField(
            label = "Limiar de eco · ${cfg.echoThresholdDb.toInt()} dB",
            value = cfg.echoThresholdDb,
            valueRange = 20f..95f,
            onValueChange = { v -> viewModel.updateSelected { it.copy(soseConfig = cfg.copy(echoThresholdDb = v)) } }
        )
        RageSliderField(
            label = "Alcance base · ${cfg.maxRangeMeters.toInt()} m",
            value = cfg.maxRangeMeters,
            valueRange = 5f..150f,
            onValueChange = { v -> viewModel.updateSelected { it.copy(soseConfig = cfg.copy(maxRangeMeters = v)) } }
        )
        RageSliderField(
            label = String.format(Locale.US, "Escala de velocidade · %.2fx", cfg.speedScale),
            value = cfg.speedScale,
            valueRange = 0.3f..2.5f,
            onValueChange = { v -> viewModel.updateSelected { it.copy(soseConfig = cfg.copy(speedScale = v)) } }
        )
        RageCheckField(
            label = "Oclusão por espessura de parede",
            checked = cfg.occlusionEnabled,
            onCheckedChange = { c -> viewModel.updateSelected { it.copy(soseConfig = cfg.copy(occlusionEnabled = c)) } }
        )
        state.soseReport?.let { SoseTelemetryCard(it) }
        Spacer(Modifier.height(4.dp))
        RageWideButton("Testar Pulso S-O-S-E", Icons.Default.GraphicEq, primary = true, onClick = { viewModel.triggerSoseAcousticPulse() })
    }
}
