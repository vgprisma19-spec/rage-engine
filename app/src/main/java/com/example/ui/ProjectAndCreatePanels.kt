package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.SoseAcousticReport
import com.example.model.*
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.RageColors
import com.example.viewmodel.ProjectDialogType
import com.example.viewmodel.RageUiState
import com.example.viewmodel.RageViewModel
import java.util.Locale

@Composable
fun CategoryFlyoutPanel(
    category: EditorCategory,
    state: RageUiState,
    viewModel: RageViewModel,
    onPickProjectOrSceneFile: () -> Unit,
    onPickAssetFiles: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0xF5151E25),
        border = BorderStroke(1.2.dp, Color(0xFF47575F)),
        shadowElevation = 8.dp,
        modifier = modifier.widthIn(min = 215.dp, max = 275.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1C272F))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = category.label,
                    fontFamily = DmMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = RageColors.AccentMint
                )
                IconButton(
                    onClick = viewModel::closeCategory,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = RageColors.TextSecondary, modifier = Modifier.size(16.dp))
                }
            }
            HorizontalDivider(color = RageColors.Border)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (category) {
                    EditorCategory.OBJETOS -> ObjetosFlyoutContent(viewModel)
                    EditorCategory.SCRIPTS -> ScriptsFlyoutContent(state, viewModel)
                    EditorCategory.CENARIO -> CenarioFlyoutContent(state, viewModel, onPickProjectOrSceneFile, onPickAssetFiles)
                    EditorCategory.LUZES -> LuzesFlyoutContent(viewModel)
                    EditorCategory.UI -> UiFlyoutContent(viewModel)
                    EditorCategory.EFEITOS -> EfeitosFlyoutContent(viewModel)
                    EditorCategory.SONS -> SonsFlyoutContent(state, viewModel)
                }
            }
        }
    }
}

@Composable
private fun ObjetosFlyoutContent(viewModel: RageViewModel) {
    val primitives = listOf(
        ObjectKind.CUBE to Icons.Default.CheckBoxOutlineBlank,
        ObjectKind.SPHERE to Icons.Default.Circle,
        ObjectKind.CYLINDER to Icons.Default.ViewColumn,
        ObjectKind.CONE to Icons.Default.ChangeHistory,
        ObjectKind.CIRCLE to Icons.Default.RadioButtonUnchecked,
        ObjectKind.TORUS to Icons.Default.DonutLarge,
        ObjectKind.CAPSULE to Icons.Default.Medication,
        ObjectKind.HALF_CAPSULE to Icons.Default.RoundedCorner,
        ObjectKind.SQUARE to Icons.Default.CropSquare,
        ObjectKind.SQUARE_FORWARD to Icons.Default.CropPortrait,
        ObjectKind.CAMERA to Icons.Default.ViewInAr
    )
    Text("OBJETOS GEOMÉTRICOS", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextMuted)
    primitives.chunked(2).forEach { pair ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            pair.forEach { (kind, icon) ->
                CompactActionTile(
                    label = kind.labelPt,
                    icon = icon,
                    onClick = { viewModel.addObject(kind) },
                    modifier = Modifier.weight(1f).testTag("add_${kind.wireName}_button")
                )
            }
        }
    }
    HorizontalDivider(color = RageColors.Border, modifier = Modifier.padding(vertical = 2.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CompactActionTile("Terrain", Icons.Default.Terrain, { viewModel.addObject(ObjectKind.TERRAIN) }, Modifier.weight(1f))
        CompactActionTile("Group", Icons.Default.Folder, { viewModel.addObject(ObjectKind.GROUP) }, Modifier.weight(1f))
    }
}

@Composable
private fun ScriptsFlyoutContent(state: RageUiState, viewModel: RageViewModel) {
    val selected = state.selectedObject
    RageHelperCopy(
        if (selected != null) "Objeto selecionado: ${selected.name}"
        else "Selecione um objeto na cena para vincular scripts."
    )
    RageWideButton(
        text = "Adicionar Script",
        icon = Icons.Default.Add,
        primary = true,
        onClick = { viewModel.openScriptCreator(selected?.id) },
        modifier = Modifier.testTag("flyout_add_script_button")
    )
    val scriptAssets = remember(state.project.assets) {
        state.project.assets.filter { it.kind == AssetKind.SCRIPT || it.folder == "Scripts" }
    }
    if (scriptAssets.isNotEmpty()) {
        Text("VINCULAR EXISTENTE (SCRIPTS)", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextMuted)
        scriptAssets.forEach { asset ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF1D282F))
                    .border(1.dp, Color(0xFF304047), RoundedCornerShape(5.dp))
                    .clickable { viewModel.attachExistingScriptToSelected(asset) }
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Code, contentDescription = null, tint = RageColors.AccentLime, modifier = Modifier.size(15.dp))
                Text(asset.name, fontSize = 11.sp, color = RageColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("Vincular", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.AccentMint)
            }
        }
    }
}

@Composable
private fun LuzesFlyoutContent(viewModel: RageViewModel) {
    Text("CONFIGURAÇÕES DE LUZES", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextMuted)
    RageWideButton("Sun", Icons.Default.WbSunny, onClick = { viewModel.addLight(LightType.SUN) }, modifier = Modifier.testTag("add_light_sun"))
    RageWideButton("Point", Icons.Default.Lightbulb, onClick = { viewModel.addLight(LightType.POINT) }, modifier = Modifier.testTag("add_light_point"))
    RageWideButton("Spot", Icons.Default.FlashlightOn, onClick = { viewModel.addLight(LightType.SPOT) }, modifier = Modifier.testTag("add_light_spot"))
}

@Composable
private fun UiFlyoutContent(viewModel: RageViewModel) {
    Text("SISTEMA DE UI", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextMuted)
    UiComponentKind.entries.forEach { kind ->
        val icon = when (kind) {
            UiComponentKind.WIDGETS -> Icons.Default.Widgets
            UiComponentKind.SCROLL_VIEW -> Icons.Default.ViewList
            UiComponentKind.LAYOUTS -> Icons.Default.Dashboard
            UiComponentKind.CONTROLLER -> Icons.Default.Gamepad
            UiComponentKind.UI_3D -> Icons.Default.ViewInAr
        }
        RageWideButton(
            text = kind.label,
            icon = icon,
            onClick = { viewModel.addUiElement(kind) },
            modifier = Modifier.testTag("add_ui_${kind.wireName}")
        )
    }
    RageHelperCopy("Versão PC também inclui: uGUI, UI Toolkit e IMGUI.")
}

@Composable
private fun EfeitosFlyoutContent(viewModel: RageViewModel) {
    Text("EFEITOS", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextMuted)
    EffectKind.entries.forEach { kind ->
        val icon = when (kind) {
            EffectKind.PARTICLE_EMITTER -> Icons.Default.AutoAwesome
            EffectKind.TRAIL_RENDERER -> Icons.Default.Timeline
            EffectKind.WIND_EFFECT -> Icons.Default.Air
        }
        RageWideButton(
            text = kind.label,
            icon = icon,
            onClick = { viewModel.addEffect(kind) },
            modifier = Modifier.testTag("add_effect_${kind.wireName}")
        )
    }
}

@Composable
private fun SonsFlyoutContent(state: RageUiState, viewModel: RageViewModel) {
    Text("SISTEMA DE ÁUDIO S-O-S-E (AUTOMÁTICO)", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.AccentMint)
    RageHelperCopy("Ativo automaticamente: lê geometria, paredes, teto, corredores e propaga ondas invisíveis com atenuação direcional.")
    RageWideButton(
        text = "Adicionar Fonte Sonora",
        icon = Icons.Default.VolumeUp,
        primary = true,
        onClick = { viewModel.addSoseNode(SoseNodeKind.SOURCE) },
        modifier = Modifier.testTag("add_sose_source")
    )
    RageWideButton(
        text = "Adicionar Ouvinte Espacial",
        icon = Icons.Default.Hearing,
        onClick = { viewModel.addSoseNode(SoseNodeKind.LISTENER) },
        modifier = Modifier.testTag("add_sose_listener")
    )
    state.soseReport?.let { SoseTelemetryCard(it) }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RageWideButton(
            text = "Testar Pulso",
            icon = Icons.Default.GraphicEq,
            primary = true,
            onClick = { viewModel.triggerSoseAcousticPulse() },
            modifier = Modifier.weight(1f).testTag("sose_pulse_button")
        )
    }
}

@Composable
fun SoseTelemetryCard(report: SoseAcousticReport) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF1A252B))
            .border(1.dp, Color(0xFF334743), RoundedCornerShape(6.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text("LEITURA GEOMÉTRICA S-O-S-E (TEMPO REAL)", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.AccentLime)
        val ceilingLabel = if (report.isOpenSky) "Céu aberto" else String.format(Locale.US, "Teto %.1fm (esp. %.2fm)", report.ceilingHeightMeters, report.ceilingThicknessMeters)
        Text(
            text = String.format(Locale.US, "Sala: %.1fm × %.1fm · %s", report.roomWidthMeters, report.roomDepthMeters, ceilingLabel),
            fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextPrimary
        )
        Text(
            text = String.format(Locale.US, "Paredes esp. %.2fm · Aberturas %.0f%% · Corredor %.0f%%", report.avgWallThicknessMeters, report.openingRatio * 100f, report.corridorFactor * 100f),
            fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextSecondary
        )
        Text(
            text = String.format(Locale.US, "Velocidade: %.0f m/s · Alcance: %.1fm · Oclusão: %d (%.2fm)", report.speedOfSoundMps, report.maxTravelDistanceMeters, report.occlusionWallCount, report.occlusionThicknessMeters),
            fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextSecondary
        )
        Text(
            text = String.format(Locale.US, "Ondas: %d raios · Chegada %.1fms · Direção: %s (%.2fx)", report.activeWaveCount, report.waveArrivalMs, report.directionLabel, report.directionalGain),
            fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextSecondary
        )
        Text(
            text = if (report.echoTriggered) {
                String.format(Locale.US, "Eco: ATIVO (%.0fms · cauda %.2fs)", report.echoDelayMs, report.reverbTailSeconds)
            } else {
                "Eco: INATIVO (nível ou espaço aberto)"
            },
            fontFamily = DmMonoFontFamily,
            fontSize = 9.sp,
            color = if (report.echoTriggered) RageColors.AccentMint else RageColors.TextMuted
        )
    }
}

@Composable
private fun CenarioFlyoutContent(
    state: RageUiState,
    viewModel: RageViewModel,
    onPickProjectOrSceneFile: () -> Unit,
    onPickAssetFiles: () -> Unit
) {
    val rs = state.project.renderSettings
    val project = state.project
    Text("PROJETO & CENAS", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextMuted)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CompactActionTile("Novo", Icons.Default.NoteAdd, { viewModel.openDialog(ProjectDialogType.NEW) }, Modifier.weight(1f))
        CompactActionTile("Abrir", Icons.Default.FolderOpen, { viewModel.openDialog(ProjectDialogType.LIBRARY) }, Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CompactActionTile("Importar", Icons.Default.Upload, onPickProjectOrSceneFile, Modifier.weight(1f))
        CompactActionTile("Exportar", Icons.Default.Save, viewModel::requestExportProject, Modifier.weight(1f))
    }
    RageWideButton("Nova Cena", Icons.Default.Add, onClick = viewModel::createNewScene)
    project.scenes.forEach { sc ->
        val active = sc.id == project.activeSceneId
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(5.dp))
                .background(if (active) Color(0xFF283A2F) else Color(0xFF1A2329))
                .clickable { viewModel.switchScene(sc.id) }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sc.name, fontSize = 11.sp, color = RageColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (active) Text("●", color = RageColors.AccentLime, fontSize = 10.sp)
        }
    }

    HorizontalDivider(color = RageColors.Border)
    Text("ATMOSFERA & RENDER", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.TextMuted)
    RageDropdownField("Ambiente", rs.environment.labelPt, EnvironmentPreset.entries.map { it to it.labelPt }, { e -> viewModel.updateRenderSettings { it.copy(environment = e) } })
    RageDropdownField("Qualidade", rs.quality.labelPt, RenderQuality.entries.map { it to it.labelPt }, { q -> viewModel.updateRenderSettings { it.copy(quality = q) } })
    RageDropdownField("Clima", rs.weather.labelPt, WeatherPreset.entries.map { it to it.labelPt }, viewModel::applyWeatherPreset)
    RageCheckField("Sombras em tempo real", rs.shadows, { s -> viewModel.updateRenderSettings { it.copy(shadows = s) } })
    RageCheckField("Nuvens volumétricas", rs.clouds, { c -> viewModel.updateRenderSettings { it.copy(clouds = c) } })
    RageSliderField(String.format(Locale.US, "Hora · %.1fh", rs.timeOfDay), rs.timeOfDay, 0f..24f, { t -> viewModel.updateRenderSettings { it.copy(timeOfDay = t) } })
    RageSliderField(String.format(Locale.US, "Exposição · %.2f", rs.exposure), rs.exposure, 0.5f..2.0f, { e -> viewModel.updateRenderSettings { it.copy(exposure = e) } })

    HorizontalDivider(color = RageColors.Border)
    Text("NUVENS NUBIS & ATMOSFERA", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.AccentLime)
    RageDropdownField("Formação", rs.cloudFormation.labelPt, CloudFormation.entries.map { it to it.labelPt }, { f -> viewModel.updateRenderSettings { it.copy(cloudFormation = f) } })
    RageSliderField(String.format(Locale.US, "Cobertura · %.0f%%", rs.cloudCoverage * 100f), rs.cloudCoverage, 0f..1f, { v -> viewModel.updateRenderSettings { it.copy(cloudCoverage = v) } })
    RageSliderField(String.format(Locale.US, "Densidade · %.2f", rs.cloudDensity), rs.cloudDensity, 0.1f..1.8f, { v -> viewModel.updateRenderSettings { it.copy(cloudDensity = v) } })
    RageSliderField(String.format(Locale.US, "Precipitação · %.0f%%", rs.precipitation * 100f), rs.precipitation, 0f..1f, { v -> viewModel.updateRenderSettings { it.copy(precipitation = v) } })
    RageSliderField(String.format(Locale.US, "Vento X · %.2f", rs.windX), rs.windX, -2.5f..2.5f, { v -> viewModel.updateRenderSettings { it.copy(windX = v) } })
    RageSliderField(String.format(Locale.US, "Vento Z · %.2f", rs.windZ), rs.windZ, -2.5f..2.5f, { v -> viewModel.updateRenderSettings { it.copy(windZ = v) } })
    RageCheckField("Reprojeção Temporal (TAA)", rs.temporalClouds, { v -> viewModel.updateRenderSettings { it.copy(temporalClouds = v) } })
    RageCheckField("God Rays (raios crepusculares)", rs.godRays, { v -> viewModel.updateRenderSettings { it.copy(godRays = v) } })
    RageCheckField("Sombras de nuvens no terreno", rs.cloudShadows, { v -> viewModel.updateRenderSettings { it.copy(cloudShadows = v) } })
    RageSliderField(String.format(Locale.US, "Rayleigh (céu) · %.2f", rs.atmosphereRayleigh), rs.atmosphereRayleigh, 0.2f..2.0f, { v -> viewModel.updateRenderSettings { it.copy(atmosphereRayleigh = v) } })
    RageSliderField(String.format(Locale.US, "Mie (névoa solar) · %.2f", rs.atmosphereMie), rs.atmosphereMie, 0.0f..2.5f, { v -> viewModel.updateRenderSettings { it.copy(atmosphereMie = v) } })

    RageWideButton("Importar Assets", Icons.Default.Inventory2, onClick = onPickAssetFiles)
}

@Composable
private fun CompactActionTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = RageColors.SurfaceElevated,
        border = BorderStroke(1.dp, Color(0xFF33434B)),
        modifier = modifier.defaultMinSize(minHeight = 46.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = RageColors.AccentLime, modifier = Modifier.size(14.dp))
            Text(label, fontSize = 10.sp, color = RageColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun BottomFileManagerPanel(
    state: RageUiState,
    viewModel: RageViewModel,
    onPickAssetFiles: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTab = state.bottomFileTab
    val allAssets = state.project.assets
    val filteredAssets = remember(allAssets, activeTab, state.assetSearch) {
        allAssets.filter { asset ->
            val matchesTab = when (activeTab) {
                BottomFileTab.TEXTURAS -> asset.kind == AssetKind.TEXTURE || asset.folder == "Textures"
                BottomFileTab.MODELOS -> asset.kind == AssetKind.MODEL || asset.folder == "Models"
                BottomFileTab.SCRIPTS -> asset.kind == AssetKind.SCRIPT || asset.folder == "Scripts"
                BottomFileTab.PRESETS -> asset.folder == "Presets" || asset.kind == AssetKind.PREFAB || asset.kind == AssetKind.SCENE
            }
            matchesTab && (state.assetSearch.isBlank() || asset.name.contains(state.assetSearch, ignoreCase = true))
        }
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(RageColors.Surface)
            .border(1.dp, RageColors.Border)
    ) {
        // Top row: 4 folder tabs (TEXTURAS, MODELOS, SCRIPTS, PRESETS) + ADD button on top-right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomFileTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) Color(0xFF25372D) else Color.Transparent)
                            .border(
                                1.dp,
                                if (selected) RageColors.BorderActive else Color.Transparent,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { viewModel.setBottomFileTab(tab) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("file_tab_${tab.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = tab.label,
                            tint = if (selected) RageColors.AccentLime else RageColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = tab.label,
                            fontFamily = DmMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) RageColors.AccentMint else RageColors.TextSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            // Sketch ADD button top-right
            Surface(
                onClick = { viewModel.setShowFileManagerAddSheet(true) },
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF24332C),
                border = BorderStroke(1.dp, Color(0xFF4D6652)),
                modifier = Modifier.testTag("file_manager_add_button")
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

        // Content area + right-edge vertical scrollbar track matching the sketch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(start = 10.dp, end = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(scrollState)
            ) {
                if (filteredAssets.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = when (activeTab) {
                                BottomFileTab.TEXTURAS -> "Nenhuma textura em TEXTURAS. Toque em ADD para importar imagens."
                                BottomFileTab.MODELOS -> "Nenhum modelo 3D em MODELOS. Toque em ADD para importar GLB/GLTF."
                                BottomFileTab.SCRIPTS -> "Nenhum script salvo. Crie um script e ele aparecerá aqui automaticamente."
                                BottomFileTab.PRESETS -> "Nenhum preset salvo. Toque em ADD para salvar a cena atual como preset."
                            },
                            fontSize = 11.sp,
                            color = RageColors.TextMuted,
                            modifier = Modifier.weight(1f)
                        )
                        if (activeTab == BottomFileTab.SCRIPTS) {
                            TextButton(onClick = { viewModel.openScriptCreator(state.selectedId) }) {
                                Text("+ Script", color = RageColors.AccentLime, fontSize = 11.sp)
                            }
                        } else if (activeTab == BottomFileTab.PRESETS) {
                            TextButton(onClick = viewModel::promptSaveSceneAsPreset) {
                                Text("+ Preset", color = RageColors.AccentLime, fontSize = 11.sp)
                            }
                        } else {
                            TextButton(onClick = onPickAssetFiles) {
                                Text("+ Importar", color = RageColors.AccentLime, fontSize = 11.sp)
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filteredAssets.forEach { asset ->
                            FileAssetTile(
                                asset = asset,
                                onPrimaryClick = {
                                    when (activeTab) {
                                        BottomFileTab.TEXTURAS -> viewModel.applyTextureToSelected(asset)
                                        BottomFileTab.MODELOS -> viewModel.instantiateModelAsset(asset)
                                        BottomFileTab.SCRIPTS -> viewModel.openScriptEditor(asset)
                                        BottomFileTab.PRESETS -> viewModel.applyPresetAsset(asset)
                                    }
                                },
                                onAttachScript = if (activeTab == BottomFileTab.SCRIPTS) {
                                    { viewModel.attachExistingScriptToSelected(asset) }
                                } else null,
                                onDelete = { viewModel.deleteAsset(asset) }
                            )
                        }
                    }
                }
            }

            // Sketch vertical scrollbar track on right edge
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF11181D))
                    .border(0.5.dp, Color(0xFF334149), RoundedCornerShape(4.dp))
            ) {
                val maxScroll = scrollState.maxValue.coerceAtLeast(1)
                val fraction = (scrollState.value.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .align(Alignment.TopCenter)
                        .offset(y = (fraction * 42f).dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF4B5E66))
                )
            }
        }
    }
}

@Composable
private fun FileAssetTile(
    asset: ProjectAsset,
    onPrimaryClick: () -> Unit,
    onAttachScript: (() -> Unit)?,
    onDelete: () -> Unit
) {
    val icon = when (asset.kind) {
        AssetKind.TEXTURE -> Icons.Default.Image
        AssetKind.MODEL -> Icons.Default.ViewInAr
        AssetKind.SCRIPT -> Icons.Default.Code
        else -> Icons.Default.Layers
    }
    Surface(
        onClick = onPrimaryClick,
        shape = RoundedCornerShape(6.dp),
        color = RageColors.SurfaceElevated,
        border = BorderStroke(1.dp, Color(0xFF32424A)),
        modifier = Modifier.width(122.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Icon(icon, contentDescription = null, tint = RageColors.AccentLime, modifier = Modifier.size(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (onAttachScript != null) {
                        IconButton(onClick = onAttachScript, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Default.Link, contentDescription = "Vincular ao objeto", tint = RageColors.AccentMint, modifier = Modifier.size(13.dp))
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(22.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Remover", tint = RageColors.TextMuted, modifier = Modifier.size(13.dp))
                    }
                }
            }
            Text(asset.name, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = RageColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatBytes(asset.size), fontFamily = DmMonoFontFamily, fontSize = 8.sp, color = RageColors.TextMuted)
        }
    }
}
