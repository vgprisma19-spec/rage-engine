package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.*
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.RageColors
import com.example.viewmodel.RageUiState
import com.example.viewmodel.RageViewModel
import java.util.Locale

@Composable
fun ProjectHubScreen(
    state: RageUiState,
    viewModel: RageViewModel,
    onCreateProject: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RageColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF24382B)).border(1.dp, RageColors.BorderActive, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("R", fontFamily = DmMonoFontFamily, fontWeight = FontWeight.Black, fontSize = 26.sp, color = RageColors.AccentLime)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("RAGE ENGINE", fontFamily = DmMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = RageColors.TextPrimary, letterSpacing = 1.4.sp)
                Text("Workspace de cenas 3D", fontSize = 11.sp, color = RageColors.TextSecondary)
            }
            IconButton(onClick = { viewModel.setProjectSettingsVisible(true) }) {
                Icon(Icons.Default.Settings, contentDescription = "Configurações", tint = RageColors.AccentMint)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Crie ou continue um projeto", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = RageColors.TextPrimary)
            Text("Projetos locais, cenas de exemplo e ferramentas de render em um só lugar.", fontSize = 12.sp, color = RageColors.TextSecondary)
        }
        RageWideButton("Novo projeto", Icons.Default.NoteAdd, primary = true, onClick = onCreateProject)

        RageSectionHeader("PROJETOS RECENTES")
        if (state.localProjects.isEmpty()) {
            RageHelperCopy("Ainda não há projetos locais salvos. Crie um projeto novo ou abra um exemplo para começar.")
        } else {
            state.localProjects.forEach { project ->
                Surface(
                    onClick = { viewModel.openLocalProject(project) },
                    shape = RoundedCornerShape(8.dp),
                    color = RageColors.SurfaceElevated,
                    border = BorderStroke(1.dp, RageColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = RageColors.AccentLime)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(project.name, color = RageColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${project.scenes.size} cena(s) · ${project.assets.size} asset(s)", color = RageColors.TextMuted, fontFamily = DmMonoFontFamily, fontSize = 9.sp)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = "Abrir", tint = RageColors.TextSecondary)
                    }
                }
            }
        }

        RageSectionHeader("PROJETOS DE EXEMPLO")
        ExampleProjectCard(
            title = "Cena inicial com câmera",
            description = "Objetos-base e câmera de cena pronta para testar Play.",
            icon = Icons.Default.ViewInAr,
            onClick = { viewModel.createExampleProject("Cena inicial com câmera") }
        )
        ExampleProjectCard(
            title = "Cenário de iluminação",
            description = "Câmera principal e luzes para explorar as configurações do renderer.",
            icon = Icons.Default.WbSunny,
            onClick = { viewModel.createExampleProject("Cenário de iluminação") }
        )
        ExampleProjectCard(
            title = "Materiais e texturas",
            description = "Cena demonstrativa com material PBR e objetos de referência.",
            icon = Icons.Default.Palette,
            onClick = { viewModel.createExampleProject("Materiais e texturas") }
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ExampleProjectCard(title: String, description: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF1B272E),
        border = BorderStroke(1.dp, Color(0xFF33434A)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = RageColors.AccentMint, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = RageColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text(description, color = RageColors.TextSecondary, fontSize = 10.sp)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = RageColors.TextMuted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun ProjectSettingsScreen(
    state: RageUiState,
    viewModel: RageViewModel,
    onAppLanguageChange: (AppLanguage) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var projectName by remember(state.project.id) { mutableStateOf(state.project.name) }
    val render = state.project.renderSettings

    Surface(modifier = modifier.fillMaxSize(), color = RageColors.Background) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().background(RageColors.Surface).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, contentDescription = "Voltar", tint = RageColors.TextPrimary) }
                Column(modifier = Modifier.weight(1f)) {
                    Text("CONFIGURAÇÕES", fontFamily = DmMonoFontFamily, fontSize = 9.sp, color = RageColors.AccentLime, letterSpacing = 1.sp)
                    Text("Projeto e aplicativo", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = RageColors.TextPrimary)
                }
            }
            HorizontalDivider(color = RageColors.Border)
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RageSectionHeader("GERAL")
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it; viewModel.updateProjectName(it) },
                    label = { Text("Nome do projeto") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                RageDropdownField(
                    label = "Idioma do aplicativo",
                    selectedLabel = state.appLanguage.label,
                    options = AppLanguage.entries.map { it to it.label },
                    onSelect = onAppLanguageChange
                )
                RageHelperCopy("A preferência de idioma é salva neste dispositivo. Parte dos rótulos do editor ainda está fixa em português.")

                RageSectionHeader("PERFIL GRÁFICO")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    RageWideButton("Low", Icons.Default.BatterySaver, onClick = { viewModel.applyOptimizationProfile("low") }, modifier = Modifier.weight(1f))
                    RageWideButton("Mid", Icons.Default.Tune, onClick = { viewModel.applyOptimizationProfile("mid") }, modifier = Modifier.weight(1f))
                    RageWideButton("High", Icons.Default.HighQuality, onClick = { viewModel.applyOptimizationProfile("high") }, modifier = Modifier.weight(1f))
                }
                RageDropdownField("Qualidade do renderer", render.quality.labelPt, RenderQuality.entries.map { it to it.labelPt }, { value -> viewModel.updateRenderSettings { it.copy(quality = value) } })
                RageCheckField("Sombras em tempo real", render.shadows, { value -> viewModel.updateRenderSettings { it.copy(shadows = value) } })
                RageCheckField("Nuvens volumétricas", render.clouds, { value -> viewModel.updateRenderSettings { it.copy(clouds = value) } })
                RageCheckField("Reprojeção temporal de nuvens", render.temporalClouds, { value -> viewModel.updateRenderSettings { it.copy(temporalClouds = value) } })
                RageCheckField("God rays", render.godRays, { value -> viewModel.updateRenderSettings { it.copy(godRays = value) } })
                RageCheckField("Sombras de nuvens", render.cloudShadows, { value -> viewModel.updateRenderSettings { it.copy(cloudShadows = value) } })
                RageCheckField("Otimizar custo de nuvens", render.optimizeClouds, { value -> viewModel.updateRenderSettings { it.copy(optimizeClouds = value) } })
                RageSliderField("Exposição · ${String.format(Locale.US, "%.2f", render.exposure)}", render.exposure, 0.5f..2f, { value -> viewModel.updateRenderSettings { it.copy(exposure = value) } })
                RageDropdownField("Limite de FPS", "${render.targetFps} FPS", listOf(30 to "30 FPS", 45 to "45 FPS", 60 to "60 FPS"), { value -> viewModel.updateRenderSettings { it.copy(targetFps = value) } })
                RageDropdownField("Resolução máxima de textura", "${render.maxTextureResolution} × ${render.maxTextureResolution}", listOf(1024 to "1K · 1024²", 2048 to "2K · 2048²", 4096 to "4K · 4096²"), { value -> viewModel.updateRenderSettings { it.copy(maxTextureResolution = value) } })
                RageHelperCopy("Perfil e opções ajustam apenas recursos existentes no renderer OpenGL ES 3.0. RTGI, Vulkan e upscalers FSR/ASR ainda não fazem parte desta build.")

                RageSectionHeader("BUILD")
                RageWideButton(
                    "Exportar manifesto de build (.ragebuild.json)",
                    Icons.Default.Android,
                    onClick = viewModel::requestExportBuildManifest
                )
                RageHelperCopy("O manifesto descreve a configuração do projeto; não gera APK executável do jogo. O workflow do GitHub Actions compila o APK do editor Android.")
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
