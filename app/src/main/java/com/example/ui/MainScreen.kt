package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.RageColors
import com.example.viewmodel.RageUiState
import com.example.viewmodel.RageViewModel
import com.example.viewmodel.ProjectDialogType

@Composable
fun MainScreen(
    state: RageUiState,
    viewModel: RageViewModel,
    onPickProjectOrSceneFile: () -> Unit,
    onPickAssetFiles: () -> Unit,
    onAppLanguageChange: (AppLanguage) -> Unit
) {
    BackHandler(
        enabled = state.playing ||
            state.showProjectSettings ||
            state.dialog != null ||
            state.textPrompt != null ||
            state.showScriptCreatorDialog ||
            state.editingScriptAsset != null ||
            state.showInspectorAddSheet ||
            state.showFileManagerAddSheet ||
            state.activeCategory != null
    ) {
        when {
            state.showProjectSettings -> viewModel.setProjectSettingsVisible(false)
            state.textPrompt != null -> viewModel.dismissTextPrompt()
            state.showScriptCreatorDialog -> viewModel.closeScriptCreator()
            state.editingScriptAsset != null -> viewModel.closeScriptEditor()
            state.showInspectorAddSheet -> viewModel.setShowInspectorAddSheet(false)
            state.showFileManagerAddSheet -> viewModel.setShowFileManagerAddSheet(false)
            state.dialog != null -> viewModel.openDialog(null)
            state.activeCategory != null -> viewModel.closeCategory()
            state.playing -> viewModel.togglePlaying()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(RageColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val isNarrow = maxWidth < 660.dp
        val leftWidth = if (isNarrow) 118.dp else 164.dp
        val rightWidth = if (isNarrow) 132.dp else 208.dp

        if (state.showProjectHub) {
            ProjectHubScreen(
                state = state,
                viewModel = viewModel,
                onCreateProject = { viewModel.openDialog(ProjectDialogType.NEW) },
                modifier = Modifier.fillMaxSize()
            )
        } else Column(modifier = Modifier.fillMaxSize()) {
            // Top 3-column workspace matching the sketch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.71f)
            ) {
                // 1. Left Column: Categories (OBJETOS..SONS + ▲) & Hierarchy
                Column(
                    modifier = Modifier
                        .width(leftWidth)
                        .fillMaxHeight()
                        .background(RageColors.Surface)
                        .border(0.5.dp, RageColors.Border)
                ) {
                    if (!state.categoriesCollapsed) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.62f)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            EditorCategory.entries.forEach { cat ->
                                val active = state.activeCategory == cat
                                SketchCategoryButton(
                                    label = cat.label,
                                    active = active,
                                    onClick = { viewModel.toggleCategory(cat) },
                                    modifier = Modifier.testTag("category_${cat.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // Collapse / expand triangle ▲ / ▼ right above Hierarchy divider
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .background(Color(0xFF151C22))
                            .clickable { viewModel.toggleCategoriesCollapsed() }
                            .testTag("toggle_categories_collapse"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.categoriesCollapsed) Icons.Default.ArrowDropDown else Icons.Default.ArrowDropUp,
                            contentDescription = "Recolher ou expandir categorias",
                            tint = RageColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    HorizontalDivider(color = RageColors.Border)

                    // Bottom-left Hierarchy list (CUBE, etc.)
                    HierarchyPanel(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(if (state.categoriesCollapsed) 1f else 0.38f)
                    )
                }

                // 2. Center 3D Viewport + optional Category Flyout overlay
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border(0.5.dp, RageColors.Border)
                ) {
                    ViewportSection(
                        state = state,
                        viewModel = viewModel,
                        compactMode = isNarrow,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (state.activeCategory != null && !state.playing) {
                        CategoryFlyoutPanel(
                            category = state.activeCategory,
                            state = state,
                            viewModel = viewModel,
                            onPickProjectOrSceneFile = onPickProjectOrSceneFile,
                            onPickAssetFiles = onPickAssetFiles,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 6.dp, top = 6.dp, bottom = 6.dp)
                        )
                    }
                }

                // 3. Right Column: Inspector (CUBE, MOVIMENTO, OPÇÕES, ADD)
                if (!state.playing) {
                    InspectorPanel(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier
                            .width(rightWidth)
                            .fillMaxHeight()
                    )
                }
            }

            HorizontalDivider(color = RageColors.Border)

            // Bottom Full-Width Panel: Gerenciamento de Arquivos (TEXTURAS, MODELOS, SCRIPTS, PRESETS + ADD)
            if (!state.playing) {
                BottomFileManagerPanel(
                    state = state,
                    viewModel = viewModel,
                    onPickAssetFiles = onPickAssetFiles,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.29f)
                        .heightIn(min = 112.dp)
                )
            }
        }

        if (state.showProjectSettings) {
            ProjectSettingsScreen(
                state = state,
                viewModel = viewModel,
                onAppLanguageChange = onAppLanguageChange,
                onClose = { viewModel.setProjectSettingsVisible(false) },
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Toast notice
        AnimatedVisibility(
            visible = state.notice.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF263A2C),
                border = BorderStroke(1.dp, Color(0xFF55724E))
            ) {
                Text(
                    text = state.notice,
                    color = Color(0xFFDFF2D6),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }

    // Dialogs & Sheets
    state.dialog?.let { dialogType ->
        ProjectModalDialog(
            type = dialogType,
            localProjects = state.localProjects,
            onDismiss = { viewModel.openDialog(null) },
            onCreateNewProject = viewModel::startNewProject,
            onOpenLocalProject = viewModel::openLocalProject,
            onImportProjectFile = onPickProjectOrSceneFile
        )
    }

    if (state.showScriptCreatorDialog) {
        val targetName = state.objects.firstOrNull { it.id == (state.scriptTargetObjectId ?: state.selectedId) }?.name
        val existingScripts = remember(state.project.assets) {
            state.project.assets.filter { it.kind == AssetKind.SCRIPT || it.folder == "Scripts" }
        }
        ScriptCreatorDialog(
            targetObjectName = targetName,
            existingScripts = existingScripts,
            onDismiss = viewModel::closeScriptCreator,
            onCreateAndAttach = viewModel::createAndAttachScript,
            onAttachExisting = viewModel::attachExistingScriptToSelected
        )
    }

    state.editingScriptAsset?.let { asset ->
        ScriptEditorDialog(
            asset = asset,
            initialCode = viewModel.readScriptCode(asset),
            onDismiss = viewModel::closeScriptEditor,
            onSave = { newCode -> viewModel.saveScriptCode(asset.id, newCode) }
        )
    }

    if (state.showInspectorAddSheet) {
        InspectorAddDialog(
            objectName = state.selectedObject?.name ?: "Objeto",
            hasCollider = state.selectedObject?.collider != null,
            hasPhysicsBody = state.selectedObject?.physicsBody != null,
            onDismiss = { viewModel.setShowInspectorAddSheet(false) },
            onAddScript = { viewModel.openScriptCreator(state.selectedId) },
            onAddCollider = { shape ->
                viewModel.setShowInspectorAddSheet(false)
                viewModel.addColliderToSelected(shape)
            },
            onRemoveCollider = {
                viewModel.setShowInspectorAddSheet(false)
                viewModel.removeColliderFromSelected()
            },
            onAddPhysicsBody = {
                viewModel.setShowInspectorAddSheet(false)
                viewModel.addPhysicsBodyToSelected()
            },
            onRemovePhysicsBody = {
                viewModel.setShowInspectorAddSheet(false)
                viewModel.removePhysicsBodyFromSelected()
            },
            onDuplicateObject = {
                viewModel.setShowInspectorAddSheet(false)
                viewModel.duplicateSelected()
            },
            onDeleteObject = {
                viewModel.setShowInspectorAddSheet(false)
                viewModel.removeSelected()
            }
        )
    }

    if (state.showFileManagerAddSheet) {
        FileManagerAddDialog(
            onDismiss = { viewModel.setShowFileManagerAddSheet(false) },
            onImportAssets = onPickAssetFiles,
            onCreateScript = { viewModel.openScriptCreator(state.selectedId) },
            onSavePreset = viewModel::promptSaveSceneAsPreset
        )
    }

    state.textPrompt?.let { promptReq ->
        RageTextPromptDialog(
            request = promptReq,
            onDismiss = viewModel::dismissTextPrompt
        )
    }
}

@Composable
private fun SketchCategoryButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) Color(0xFF283B30) else Color(0xFF1A232A))
            .border(
                1.dp,
                if (active) RageColors.BorderActive else Color(0xFF334149),
                RoundedCornerShape(4.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontFamily = DmMonoFontFamily,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            fontSize = 10.sp,
            color = if (active) RageColors.AccentMint else RageColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = if (active) RageColors.AccentLime else RageColors.TextSecondary,
            modifier = Modifier.size(12.dp)
        )
    }
}
