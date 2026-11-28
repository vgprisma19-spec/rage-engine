package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine3d.RageViewportView
import com.example.model.TransformTool
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.RageColors
import com.example.viewmodel.RageUiState
import com.example.viewmodel.RageViewModel

@Composable
fun ViewportSection(
    state: RageUiState,
    viewModel: RageViewModel,
    compactMode: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF11181D))
    ) {
        RageViewportView(
            objects = state.objects,
            assets = state.project.assets,
            selectedId = state.selectedId,
            tool = state.tool,
            showGrid = state.showGrid,
            renderSettings = state.project.renderSettings,
            playing = state.playing,
            onSelect = viewModel::selectObject,
            onTransform = viewModel::applyTransformFromViewport,
            onRendererError = viewModel::setRendererError,
            onListenerPose = viewModel::updateListenerPose,
            modifier = Modifier.fillMaxSize()
        )

        // Top-Left Floating Rounded Pill with 3 Transform Icons (faithful to sketch)
        if (!state.playing) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, top = 10.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xDD151E25))
                    .border(1.2.dp, Color(0xFF47575F), RoundedCornerShape(20.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SketchTransformPillButton(
                    icon = Icons.Default.OpenWith,
                    contentDescription = "Mover",
                    active = state.tool == TransformTool.MOVE,
                    onClick = {
                        viewModel.setTool(
                            if (state.tool == TransformTool.MOVE) TransformTool.SELECT else TransformTool.MOVE
                        )
                    },
                    testTag = "viewport_tool_move"
                )
                SketchTransformPillButton(
                    icon = Icons.Default.Sync,
                    contentDescription = "Girar",
                    active = state.tool == TransformTool.ROTATE,
                    onClick = {
                        viewModel.setTool(
                            if (state.tool == TransformTool.ROTATE) TransformTool.SELECT else TransformTool.ROTATE
                        )
                    },
                    testTag = "viewport_tool_rotate"
                )
                SketchTransformPillButton(
                    icon = Icons.Default.AspectRatio,
                    contentDescription = "Escalar",
                    active = state.tool == TransformTool.SCALE,
                    onClick = {
                        viewModel.setTool(
                            if (state.tool == TransformTool.SCALE) TransformTool.SELECT else TransformTool.SCALE
                        )
                    },
                    testTag = "viewport_tool_scale"
                )
            }

            // Compact top-right utility cluster (Grid + Play + Save)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 8.dp, top = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCC151E25))
                    .border(1.dp, Color(0xFF334149), RoundedCornerShape(14.dp))
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = viewModel::showProjectHub, modifier = Modifier.size(34.dp).testTag("viewport_home_button")) {
                    Icon(Icons.Default.Home, contentDescription = "Projetos", tint = RageColors.TextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { viewModel.setProjectSettingsVisible(true) }, modifier = Modifier.size(34.dp).testTag("viewport_project_settings_button")) {
                    Icon(Icons.Default.Settings, contentDescription = "Configurações do projeto", tint = RageColors.TextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = viewModel::toggleGrid,
                    modifier = Modifier.size(34.dp).testTag("viewport_grid_toggle")
                ) {
                    Icon(
                        Icons.Default.GridOn,
                        contentDescription = "Grid",
                        tint = if (state.showGrid) RageColors.AccentLime else RageColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = viewModel::togglePlaying,
                    modifier = Modifier.size(34.dp).testTag("viewport_play_button")
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_toggle),
                        tint = RageColors.AccentLime,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Subtle scene badge bottom-left
        if (!state.playing && !compactMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xAA11181D))
                    .border(0.5.dp, Color(0xFF2D3940), RoundedCornerShape(4.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "${state.activeScene?.name ?: "Cena"} · ${state.objects.size} obj",
                    fontFamily = DmMonoFontFamily,
                    fontSize = 9.sp,
                    color = Color(0xFF9AABB0)
                )
            }
        }

        // Shader / OpenGL error card
        if (state.rendererError != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xF211181D),
                border = BorderStroke(1.dp, Color(0xFF765449)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
                    .fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Viewport 3D indisponível", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFFFFD0BD))
                    Text(state.rendererError, fontSize = 12.sp, color = Color(0xFFD4D8DC))
                    Text("Verifique o suporte a OpenGL ES 3.0 neste dispositivo.", fontSize = 11.sp, color = Color(0xFF9CABB2))
                }
            }
        }

        // Play Mode HUD Overlay
        if (state.playing) {
            PlayModeOverlay(
                hasCamera = state.objects.any { it.visible && it.type == com.example.model.ObjectKind.CAMERA && (it.camera?.primary != false) },
                onStop = viewModel::togglePlaying
            )
        }
    }
}

@Composable
private fun SketchTransformPillButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Color(0xFF314836) else Color(0xFF1D2830))
            .border(
                1.dp,
                if (active) RageColors.AccentLime else Color(0xFF47575F),
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) RageColors.AccentMint else RageColors.TextPrimary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun BoxScope.PlayModeOverlay(
    hasCamera: Boolean,
    onStop: () -> Unit
) {
    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xCC0B1114))
            .border(1.dp, Color(0xFF3A484D), RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.play_mode_badge),
            fontFamily = DmMonoFontFamily,
            fontSize = 9.sp,
            letterSpacing = 1.4.sp,
            color = Color(0xFFA6DF81)
        )
        Text(
            text = if (hasCamera) "Play · Câmera de cena" else "Sem câmera · viewport preto",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = RageColors.TextPrimary
        )
        Text(
            text = if (hasCamera) "Visão da câmera primária" else "Adicione uma câmera para visualizar a cena",
            fontSize = 10.sp,
            color = Color(0xFF8B9B9F)
        )
    }

    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Button(
            onClick = onStop,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFA2DC79),
                contentColor = Color(0xFF172116)
            ),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("stop_play_button")
        ) {
            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.play_mode_stop), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}
