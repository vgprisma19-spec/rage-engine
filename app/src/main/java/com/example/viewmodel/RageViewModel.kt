package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoseAcousticReport
import com.example.audio.SoseAudioEngine
import com.example.data.AssetImporter
import com.example.data.ProjectRepository
import com.example.data.RageJsonCodec
import com.example.engine3d.TransformSnapshot
import com.example.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ProjectDialogType { NEW, LIBRARY }

data class TextPromptRequest(
    val title: String,
    val initial: String,
    val onConfirm: (String) -> Unit
)

data class PendingExport(
    val fileName: String,
    val content: String
)

data class RageUiState(
    val project: RageProject = createProject(),
    val ready: Boolean = false,
    val localProjects: List<RageProject> = emptyList(),
    val showProjectHub: Boolean = true,
    val showProjectSettings: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.PT_BR,
    val selectedId: String? = "starter-cube",
    val tool: TransformTool = TransformTool.MOVE,
    val showGrid: Boolean = true,
    val playing: Boolean = false,
    val activeCategory: EditorCategory? = null,
    val categoriesCollapsed: Boolean = false,
    val inspectorTab: InspectorTab = InspectorTab.MOVIMENTO,
    val bottomFileTab: BottomFileTab = BottomFileTab.TEXTURAS,
    val showScriptCreatorDialog: Boolean = false,
    val scriptTargetObjectId: String? = null,
    val editingScriptAsset: ProjectAsset? = null,
    val showInspectorAddSheet: Boolean = false,
    val showFileManagerAddSheet: Boolean = false,
    val dialog: ProjectDialogType? = null,
    val textPrompt: TextPromptRequest? = null,
    val hierarchySearch: String = "",
    val contextMenuObjectId: String? = null,
    val clipboardObjects: List<SceneObject> = emptyList(),
    val assetSearch: String = "",
    val listenerPos: Vec3 = Vec3(0f, 1.5f, 4f),
    val listenerForward: Vec3 = Vec3(0f, 0f, -1f),
    val soseReport: SoseAcousticReport? = null,
    val notice: String = "",
    val rendererError: String? = null,
    val pendingExport: PendingExport? = null
) {
    val activeScene: SceneDocument?
        get() = project.scenes.firstOrNull { it.id == project.activeSceneId } ?: project.scenes.firstOrNull()

    val objects: List<SceneObject>
        get() = activeScene?.objects ?: emptyList()

    val selectedObject: SceneObject?
        get() = objects.firstOrNull { it.id == selectedId }
}

class RageViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProjectRepository(application)
    private val _uiState = MutableStateFlow(RageUiState())
    val uiState: StateFlow<RageUiState> = _uiState.asStateFlow()

    private var autosaveJob: Job? = null
    private var noticeJob: Job? = null

    init {
        viewModelScope.launch {
            val savedLanguage = getApplication<Application>().getSharedPreferences("rage_app_settings", 0)
                .getString("language", null)
            val localProjects = runCatching { repository.listLocalProjects() }.getOrDefault(emptyList())
            val stored = runCatching { repository.loadLastProject() }.getOrNull()
            _uiState.update { it.copy(appLanguage = AppLanguage.fromTag(savedLanguage), localProjects = localProjects) }
            if (stored != null) {
                val restored = normalizeProject(stored)
                val scene = restored.scenes.firstOrNull { it.id == restored.activeSceneId }
                val firstSelectable = scene?.objects?.firstOrNull { it.id == "starter-cube" }?.id
                    ?: scene?.objects?.firstOrNull { it.type != ObjectKind.GROUP }?.id
                    ?: scene?.objects?.firstOrNull()?.id
                _uiState.update {
                    it.copy(
                        project = restored,
                        selectedId = firstSelectable,
                        ready = true
                    )
                }
            } else {
                _uiState.update { it.copy(ready = true) }
                scheduleAutosave()
            }
            refreshSoseAnalysis()
        }
    }

    private fun updateProject(transform: (RageProject) -> RageProject) {
        _uiState.update { state ->
            val updated = transform(state.project).copy(updatedAt = nowIsoUtc())
            state.copy(project = updated)
        }
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        if (!_uiState.value.ready) return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(550)
            runCatching { repository.saveProjectLocal(_uiState.value.project) }
                .onFailure { showNotice("Não foi possível salvar localmente. Exporte o projeto.") }
        }
    }

    fun showNotice(message: String) {
        noticeJob?.cancel()
        _uiState.update { it.copy(notice = message) }
        noticeJob = viewModelScope.launch {
            delay(4500)
            _uiState.update { it.copy(notice = "") }
        }
    }

    fun setRendererError(message: String?) {
        _uiState.update { it.copy(rendererError = message) }
    }

    fun showProjectHub() {
        _uiState.update { it.copy(showProjectHub = true, activeCategory = null, playing = false) }
        viewModelScope.launch {
            val projects = runCatching { repository.listLocalProjects() }.getOrDefault(emptyList())
            _uiState.update { it.copy(localProjects = projects) }
        }
    }

    fun setProjectSettingsVisible(show: Boolean) {
        _uiState.update { it.copy(showProjectSettings = show) }
    }

    fun setAppLanguage(language: AppLanguage) {
        _uiState.update { it.copy(appLanguage = language) }
        getApplication<Application>().getSharedPreferences("rage_app_settings", 0)
            .edit().putString("language", language.tag).apply()
    }

    fun showHierarchyContextMenu(id: String?) {
        _uiState.update { state -> state.copy(contextMenuObjectId = id, selectedId = id ?: state.selectedId) }
    }

    fun selectObject(id: String?) {
        _uiState.update { it.copy(selectedId = id) }
        refreshSoseAnalysis()
    }

    fun selectAndInspect(id: String) {
        _uiState.update { it.copy(selectedId = id) }
        refreshSoseAnalysis()
    }

    fun setTool(tool: TransformTool) {
        _uiState.update { it.copy(tool = tool) }
    }

    fun toggleGrid() {
        _uiState.update { it.copy(showGrid = !it.showGrid) }
    }

    fun togglePlaying() {
        _uiState.update { it.copy(playing = !it.playing, activeCategory = null) }
    }

    // --- Sketch Layout Navigation ---

    fun toggleCategory(category: EditorCategory) {
        _uiState.update { state ->
            if (state.activeCategory == category) {
                state.copy(activeCategory = null)
            } else {
                state.copy(activeCategory = category, categoriesCollapsed = false)
            }
        }
    }

    fun closeCategory() {
        _uiState.update { it.copy(activeCategory = null) }
    }

    fun toggleCategoriesCollapsed() {
        _uiState.update { state ->
            val next = !state.categoriesCollapsed
            state.copy(
                categoriesCollapsed = next,
                activeCategory = if (next) null else state.activeCategory
            )
        }
    }

    fun setInspectorTab(tab: InspectorTab) {
        _uiState.update { it.copy(inspectorTab = tab) }
    }

    fun setBottomFileTab(tab: BottomFileTab) {
        _uiState.update { it.copy(bottomFileTab = tab) }
    }

    fun setShowInspectorAddSheet(show: Boolean) {
        _uiState.update { it.copy(showInspectorAddSheet = show) }
    }

    fun setShowFileManagerAddSheet(show: Boolean) {
        _uiState.update { it.copy(showFileManagerAddSheet = show) }
    }

    fun setHierarchySearch(query: String) {
        _uiState.update { it.copy(hierarchySearch = query) }
    }

    fun setAssetSearch(query: String) {
        _uiState.update { it.copy(assetSearch = query) }
    }

    fun openDialog(dialog: ProjectDialogType?) {
        _uiState.update { it.copy(dialog = dialog) }
        if (dialog == ProjectDialogType.LIBRARY) {
            viewModelScope.launch {
                val list = runCatching { repository.listLocalProjects() }.getOrDefault(emptyList())
                _uiState.update { it.copy(localProjects = list) }
            }
        }
    }

    fun dismissTextPrompt() {
        _uiState.update { it.copy(textPrompt = null) }
    }

    fun clearPendingExport() {
        _uiState.update { it.copy(pendingExport = null) }
    }

    // --- Scene Objects ---

    fun addObject(
        kind: ObjectKind,
        assetId: String? = null,
        lightTypeOverride: LightType? = null,
        uiKindOverride: UiComponentKind? = null,
        effectKindOverride: EffectKind? = null,
        parentId: String? = null
    ) {
        val objects = _uiState.value.objects
        var item = makeObject(
            type = kind,
            n = objects.size + 1,
            assetId = assetId,
            lightTypeOverride = lightTypeOverride,
            uiKindOverride = uiKindOverride,
            effectKindOverride = effectKindOverride
        )
        if (kind == ObjectKind.MODEL) {
            val modelCount = objects.count { it.type == ObjectKind.MODEL }
            item = item.copy(position = Vec3(modelCount * 1.5f, 0.5f, 0f))
        }
        item = item.copy(parentId = parentId)
        updateObjects { it + item }
        _uiState.update { it.copy(selectedId = item.id, activeCategory = null) }
        refreshSoseAnalysis()
        showNotice("${item.name} adicionado")
    }

    fun addLight(lightType: LightType) {
        addObject(ObjectKind.LIGHT, lightTypeOverride = lightType)
    }

    fun addUiElement(uiKind: UiComponentKind) {
        addObject(ObjectKind.UI_ELEMENT, uiKindOverride = uiKind)
    }

    fun addEffect(effectKind: EffectKind) {
        addObject(ObjectKind.EFFECT, effectKindOverride = effectKind)
    }

    fun addSoseNode(nodeKind: SoseNodeKind) {
        val objKind = if (nodeKind == SoseNodeKind.SOURCE) ObjectKind.AUDIO_SOURCE else ObjectKind.AUDIO_LISTENER
        addObject(objKind)
    }

    fun addChildObject(kind: ObjectKind) {
        val parent = _uiState.value.selectedObject ?: return showNotice("Selecione um objeto pai primeiro.")
        addObject(kind, parentId = parent.id)
    }

    fun addColliderToSelected(shape: ColliderShape = ColliderShape.BOX) {
        val selected = _uiState.value.selectedObject ?: return
        if (selected.collider != null) return showNotice("Este objeto já tem um colisor.")
        updateSelected { it.copy(collider = ColliderComponent(shape = shape, fitToGeometry = shape == ColliderShape.MESH)) }
        showNotice(if (shape == ColliderShape.MESH) "Componente de malha configurado para ajustar à geometria; simulação/cooking ainda não disponível." else "Colisor adicionado manualmente.")
    }

    fun removeColliderFromSelected() {
        updateSelected { it.copy(collider = null) }
        showNotice("Colisor removido")
    }

    fun addPhysicsBodyToSelected() {
        val selected = _uiState.value.selectedObject ?: return
        if (selected.physicsBody != null) return showNotice("Este objeto já tem um componente físico.")
        updateSelected { it.copy(physicsBody = PhysicsBodyComponent()) }
        showNotice("Componente de física adicionado ao objeto")
    }

    fun removePhysicsBodyFromSelected() {
        updateSelected { it.copy(physicsBody = null) }
        showNotice("Componente de física removido")
    }

    private fun updateObjects(updater: (List<SceneObject>) -> List<SceneObject>) {
        updateProject { current ->
            current.copy(
                scenes = current.scenes.map { scene ->
                    if (scene.id == current.activeSceneId) scene.copy(objects = updater(scene.objects)) else scene
                }
            )
        }
    }

    fun updateSelected(transform: (SceneObject) -> SceneObject) {
        val id = _uiState.value.selectedId ?: return
        updateObjects { list -> list.map { if (it.id == id) transform(it) else it } }
        refreshSoseAnalysis()
    }

    fun applyTransformFromViewport(id: String, snapshot: TransformSnapshot) {
        updateObjects { list ->
            list.map {
                if (it.id == id) {
                    it.copy(
                        position = snapshot.position,
                        rotation = snapshot.rotation,
                        scale = snapshot.scale
                    )
                } else it
            }
        }
        refreshSoseAnalysis()
    }

    fun toggleVisibility(id: String) {
        updateObjects { list -> list.map { if (it.id == id) it.copy(visible = !it.visible) else it } }
        refreshSoseAnalysis()
    }

    fun descendantsOf(id: String): Set<String> {
        val objects = _uiState.value.objects
        val result = HashSet<String>()
        var changed = true
        while (changed) {
            changed = false
            for (obj in objects) {
                if (obj.parentId == id || (obj.parentId != null && obj.parentId in result)) {
                    if (result.add(obj.id)) changed = true
                }
            }
        }
        return result
    }

    fun setParentForSelected(parentId: String?) {
        val selected = _uiState.value.selectedObject ?: return
        val normalizedParent = parentId?.takeIf { it.isNotBlank() }
        if (normalizedParent == selected.id) return
        if (normalizedParent != null && normalizedParent in descendantsOf(selected.id)) return
        updateSelected { it.copy(parentId = normalizedParent) }
    }

    fun removeSelected() {
        val id = _uiState.value.selectedId ?: return
        val objects = _uiState.value.objects
        val toRemove = HashSet<String>().apply { add(id) }
        var found = true
        while (found) {
            found = false
            for (obj in objects) {
                if (obj.parentId != null && obj.parentId in toRemove && toRemove.add(obj.id)) {
                    found = true
                }
            }
        }
        updateObjects { list -> list.filterNot { it.id in toRemove } }
        _uiState.update { it.copy(selectedId = null, contextMenuObjectId = null) }
        refreshSoseAnalysis()
    }

    fun duplicateSelected() {
        val sel = _uiState.value.selectedObject ?: return
        val source = _uiState.value.objects
        val ids = descendantsOf(sel.id) + sel.id
        val subtree = source.filter { it.id in ids }
        val idMap = subtree.associate { it.id to createId("object") }
        val copies = subtree.map { obj ->
            obj.copy(
                id = idMap.getValue(obj.id),
                name = if (obj.id == sel.id) "${obj.name} Copia" else obj.name,
                parentId = obj.parentId?.let { idMap[it] ?: it }
            )
        }
        updateObjects { it + copies }
        _uiState.update { it.copy(selectedId = idMap.getValue(sel.id), contextMenuObjectId = null) }
        refreshSoseAnalysis()
        showNotice("${sel.name} e seus filhos duplicados")
    }

    fun copySelectedToClipboard() {
        val selected = _uiState.value.selectedObject ?: return
        val source = _uiState.value.objects
        val ids = descendantsOf(selected.id) + selected.id
        _uiState.update {
            it.copy(clipboardObjects = source.filter { obj -> obj.id in ids }, contextMenuObjectId = null)
        }
        showNotice("${selected.name} e seus filhos copiados")
    }

    fun pasteClipboardAsChild() {
        val source = _uiState.value.clipboardObjects
        if (source.isEmpty()) return showNotice("Nada copiado para colar.")
        val targetId = _uiState.value.selectedObject?.id
        val idMap = source.associate { it.id to createId("object") }
        val root = source.firstOrNull { it.parentId == null || source.none { parent -> parent.id == it.parentId } }
            ?: source.first()
        val pasted = source.map { obj ->
            obj.copy(
                id = idMap.getValue(obj.id),
                name = if (obj.id == root.id) "${obj.name} Copia" else obj.name,
                parentId = obj.parentId?.let { idMap[it] } ?: if (obj.id == root.id) targetId else null
            )
        }
        updateObjects { it + pasted }
        _uiState.update { it.copy(selectedId = idMap.getValue(root.id), contextMenuObjectId = null) }
        refreshSoseAnalysis()
        showNotice("Subárvore colada na cena atual")
    }

    fun promptRenameSelected() {
        val selected = _uiState.value.selectedObject ?: return
        _uiState.update { state ->
            state.copy(
                contextMenuObjectId = null,
                textPrompt = TextPromptRequest("Renomear objeto:", selected.name) { raw ->
                    val name = raw.trim().take(80)
                    if (name.isNotEmpty()) updateObjects { list -> list.map { if (it.id == selected.id) it.copy(name = name) else it } }
                }
            )
        }
    }

    fun unparentSelected() {
        val selected = _uiState.value.selectedObject ?: return
        if (selected.parentId == null) return showNotice("Este objeto já está na raiz da hierarquia.")
        updateSelected { it.copy(parentId = null) }
        _uiState.update { it.copy(contextMenuObjectId = null) }
        showNotice("${selected.name} movido para a raiz")
    }

    fun saveSelectedAsPrefab() {
        val selected = _uiState.value.selectedObject ?: return
        val ids = descendantsOf(selected.id) + selected.id
        val objects = _uiState.value.objects.filter { it.id in ids }
        val json = RageJsonCodec.serializeStandaloneScene(
            createScene("${selected.name} Prefab", objects),
            _uiState.value.project.assets
        )
        val bytes = json.toByteArray(Charsets.UTF_8)
        val asset = ProjectAsset(
            id = createId("prefab"), folder = "Prefabs", name = "${safeFileName(selected.name)}.rageprefab",
            kind = AssetKind.PREFAB, guid = createId("guid"), importer = "rage-prefab", importerVersion = 1,
            mimeType = "application/json",
            dataUrl = "data:application/json;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}",
            size = bytes.size.toLong()
        )
        updateProject { it.copy(assets = it.assets + asset, assetFolders = (it.assetFolders + "Prefabs").distinct()) }
        _uiState.update { it.copy(contextMenuObjectId = null) }
        showNotice("Prefab salvo em Arquivos/Prefabs: ${asset.name}")
    }

    // --- Script Attachment System ---

    fun openScriptCreator(targetObjectId: String? = _uiState.value.selectedId) {
        _uiState.update {
            it.copy(
                showScriptCreatorDialog = true,
                scriptTargetObjectId = targetObjectId,
                showInspectorAddSheet = false,
                showFileManagerAddSheet = false
            )
        }
    }

    fun closeScriptCreator() {
        _uiState.update { it.copy(showScriptCreatorDialog = false, scriptTargetObjectId = null) }
    }

    fun createAndAttachScript(rawName: String, language: ScriptLanguage, code: String) {
        val cleanBase = rawName.trim()
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "")
            .ifEmpty { "BehaviorScript" }
        val fileName = "$cleanBase.${language.ext}"
        val bytes = code.toByteArray(Charsets.UTF_8)
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val asset = ProjectAsset(
            id = createId("script"),
            folder = "Scripts",
            name = fileName,
            kind = AssetKind.SCRIPT,
            guid = createId("guid"),
            importer = "script-${language.ext}",
            importerVersion = 1,
            mimeType = "text/plain",
            dataUrl = "data:text/plain;base64,$b64",
            size = bytes.size.toLong()
        )
        val targetId = _uiState.value.scriptTargetObjectId ?: _uiState.value.selectedId
        updateProject { current ->
            val updatedScenes = if (targetId != null) {
                current.scenes.map { scene ->
                    if (scene.id == current.activeSceneId) {
                        scene.copy(
                            objects = scene.objects.map { obj ->
                                if (obj.id == targetId) {
                                    obj.copy(
                                        attachedScripts = obj.attachedScripts + AttachedScript(
                                            assetId = asset.id,
                                            name = asset.name,
                                            language = language.label,
                                            enabled = true
                                        )
                                    )
                                } else obj
                            }
                        )
                    } else scene
                }
            } else current.scenes
            current.copy(
                assets = current.assets + asset,
                assetFolders = (current.assetFolders + "Scripts").distinct(),
                scenes = updatedScenes
            )
        }
        _uiState.update {
            it.copy(
                showScriptCreatorDialog = false,
                scriptTargetObjectId = null,
                bottomFileTab = BottomFileTab.SCRIPTS,
                activeCategory = null
            )
        }
        val targetName = _uiState.value.objects.firstOrNull { it.id == targetId }?.name
        if (targetName != null) {
            showNotice("Script \"$fileName\" salvo em SCRIPTS e vinculado a $targetName")
        } else {
            showNotice("Script \"$fileName\" salvo em SCRIPTS")
        }
    }

    fun attachExistingScriptToSelected(asset: ProjectAsset) {
        val target = _uiState.value.selectedObject
        if (target == null) {
            showNotice("Selecione um objeto na cena primeiro para vincular o script.")
            return
        }
        if (target.attachedScripts.any { it.assetId == asset.id }) {
            showNotice("\"${asset.name}\" já está vinculado a ${target.name}")
            return
        }
        val ext = asset.name.substringAfterLast('.', "lua")
        val lang = ScriptLanguage.fromExtension(ext)
        updateSelected { obj ->
            obj.copy(
                attachedScripts = obj.attachedScripts + AttachedScript(
                    assetId = asset.id,
                    name = asset.name,
                    language = lang.label,
                    enabled = true
                )
            )
        }
        _uiState.update { it.copy(activeCategory = null) }
        showNotice("Script \"${asset.name}\" vinculado a ${target.name}")
    }

    fun detachScriptFromSelected(assetId: String) {
        updateSelected { obj ->
            obj.copy(attachedScripts = obj.attachedScripts.filterNot { it.assetId == assetId })
        }
    }

    fun toggleScriptEnabledOnSelected(assetId: String) {
        updateSelected { obj ->
            obj.copy(
                attachedScripts = obj.attachedScripts.map {
                    if (it.assetId == assetId) it.copy(enabled = !it.enabled) else it
                }
            )
        }
    }

    fun openScriptEditor(asset: ProjectAsset) {
        _uiState.update { it.copy(editingScriptAsset = asset) }
    }

    fun closeScriptEditor() {
        _uiState.update { it.copy(editingScriptAsset = null) }
    }

    fun saveScriptCode(assetId: String, newCode: String) {
        val bytes = newCode.toByteArray(Charsets.UTF_8)
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        updateProject { current ->
            current.copy(
                assets = current.assets.map { a ->
                    if (a.id == assetId) {
                        a.copy(dataUrl = "data:text/plain;base64,$b64", size = bytes.size.toLong())
                    } else a
                }
            )
        }
        _uiState.update { it.copy(editingScriptAsset = null) }
        showNotice("Script atualizado em Gerenciamento de Arquivos")
    }

    fun readScriptCode(asset: ProjectAsset): String {
        val decoded = AssetImporter.decodeDataUrl(asset.dataUrl)
        return decoded?.toString(Charsets.UTF_8) ?: ""
    }

    // --- S-O-S-E Real-Time Geometry-Driven Audio Engine ---

    fun updateListenerPose(pos: Vec3, forward: Vec3) {
        val prev = _uiState.value
        val dx = pos.x - prev.listenerPos.x
        val dy = pos.y - prev.listenerPos.y
        val dz = pos.z - prev.listenerPos.z
        val fx = forward.x - prev.listenerForward.x
        val fy = forward.y - prev.listenerForward.y
        val fz = forward.z - prev.listenerForward.z
        if ((dx * dx + dy * dy + dz * dz) < 0.002f &&
            (fx * fx + fy * fy + fz * fz) < 0.002f &&
            prev.soseReport != null
        ) {
            return
        }
        _uiState.update { it.copy(listenerPos = pos, listenerForward = forward) }
        refreshSoseAnalysis()
    }

    fun refreshSoseAnalysis() {
        val snapshot = _uiState.value
        val objects = snapshot.objects
        val selected = snapshot.selectedObject
        val sourceObj = when {
            selected?.type == ObjectKind.AUDIO_SOURCE -> selected
            else -> objects.firstOrNull { it.visible && it.type == ObjectKind.AUDIO_SOURCE } ?: selected
        }
        val settings = snapshot.project.renderSettings
        val lPos = snapshot.listenerPos
        val lFwd = snapshot.listenerForward
        viewModelScope.launch(Dispatchers.Default) {
            val report = SoseAudioEngine.analyzeSceneAcoustics(
                objects = objects,
                renderSettings = settings,
                listenerPos = lPos,
                listenerForward = lFwd,
                sourceObj = sourceObj
            )
            _uiState.update { it.copy(soseReport = report) }
        }
    }

    fun triggerSoseAcousticPulse() {
        val snapshot = _uiState.value
        val selected = snapshot.selectedObject
        val sourceObj = when {
            selected?.type == ObjectKind.AUDIO_SOURCE -> selected
            else -> snapshot.objects.firstOrNull { it.visible && it.type == ObjectKind.AUDIO_SOURCE } ?: selected
        }
        val baseFreq = sourceObj?.soseConfig?.baseFrequencyHz ?: 440f
        viewModelScope.launch(Dispatchers.Default) {
            val report = SoseAudioEngine.analyzeSceneAcoustics(
                objects = snapshot.objects,
                renderSettings = snapshot.project.renderSettings,
                listenerPos = snapshot.listenerPos,
                listenerForward = snapshot.listenerForward,
                sourceObj = sourceObj
            )
            _uiState.update { it.copy(soseReport = report) }
            SoseAudioEngine.playRealTimeAcousticPulse(report, baseFreq)
        }
        showNotice("Pulso acústico S-O-S-E calculado da geometria atual")
    }

    // --- Presets ---

    fun promptSaveSceneAsPreset() {
        val activeName = _uiState.value.activeScene?.name ?: "Preset"
        _uiState.update {
            it.copy(
                showFileManagerAddSheet = false,
                textPrompt = TextPromptRequest(
                    title = "Salvar cena atual como Preset:",
                    initial = "$activeName Preset",
                    onConfirm = { raw ->
                        val name = raw.trim().ifEmpty { "Cena Preset" }
                        val scene = _uiState.value.activeScene ?: return@TextPromptRequest
                        val json = RageJsonCodec.serializeStandaloneScene(scene, emptyList())
                        val bytes = json.toByteArray(Charsets.UTF_8)
                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        val presetAsset = ProjectAsset(
                            id = createId("preset"),
                            folder = "Presets",
                            name = "$name.ragescene",
                            kind = AssetKind.SCENE,
                            guid = createId("guid"),
                            importer = "preset",
                            importerVersion = 1,
                            mimeType = "application/json",
                            dataUrl = "data:application/json;base64,$b64",
                            size = bytes.size.toLong()
                        )
                        updateProject { p ->
                            p.copy(
                                assets = p.assets + presetAsset,
                                assetFolders = (p.assetFolders + "Presets").distinct()
                            )
                        }
                        _uiState.update { s -> s.copy(bottomFileTab = BottomFileTab.PRESETS) }
                        showNotice("Preset \"$name\" salvo em PRESETS")
                    }
                )
            )
        }
    }

    fun applyPresetAsset(asset: ProjectAsset) {
        if (asset.kind == AssetKind.PREFAB) {
            instantiatePrefabAsset(asset)
            return
        }
        val raw = AssetImporter.decodeDataUrl(asset.dataUrl)?.toString(Charsets.UTF_8)
        if (raw == null) {
            showNotice("Não foi possível abrir o preset.")
            return
        }
        val scene = RageJsonCodec.parseScene(raw)
        if (scene == null) {
            showNotice("Preset inválido.")
            return
        }
        val clean = scene.copy(id = createId("scene"), name = asset.name.removeSuffix(".ragescene"), assets = null)
        updateProject { current ->
            current.copy(
                scenes = current.scenes + clean,
                activeSceneId = clean.id
            )
        }
        _uiState.update { it.copy(selectedId = clean.objects.firstOrNull()?.id) }
        refreshSoseAnalysis()
        showNotice("Preset \"${clean.name}\" carregado como nova cena")
    }

    fun instantiatePrefabAsset(asset: ProjectAsset) {
        val raw = AssetImporter.decodeDataUrl(asset.dataUrl)?.toString(Charsets.UTF_8)
        if (raw == null) return showNotice("Não foi possível ler o prefab.")
        val prefab = RageJsonCodec.parseScene(raw)
            ?: return showNotice("Prefab inválido.")
        if (prefab.objects.isEmpty()) return showNotice("Prefab sem objetos para instanciar.")

        val state = _uiState.value
        val root = prefab.objects.firstOrNull { obj ->
            obj.parentId == null || prefab.objects.none { it.id == obj.parentId }
        } ?: prefab.objects.first()
        val objectIdMap = prefab.objects.associate { it.id to createId("object") }
        val embeddedAssets = prefab.assets.orEmpty()
        val assetIdMap = embeddedAssets.associate { incoming ->
            val collision = state.project.assets.firstOrNull { it.id == incoming.id }
            incoming.id to if (collision == null || collision == incoming) incoming.id else createId("asset")
        }
        val importedAssets = embeddedAssets.mapNotNull { incoming ->
            val newId = assetIdMap.getValue(incoming.id)
            if (state.project.assets.any { it.id == newId }) null else incoming.copy(id = newId)
        }
        fun remapAssetId(id: String?): String? = id?.let { assetIdMap[it] ?: it }
        val targetParentId = state.selectedObject?.id
        val instances = prefab.objects.map { original ->
            val isRoot = original.id == root.id
            original.copy(
                id = objectIdMap.getValue(original.id),
                name = if (isRoot) "${original.name} Instância" else original.name,
                parentId = if (isRoot) targetParentId else original.parentId?.let { objectIdMap[it] },
                assetId = remapAssetId(original.assetId),
                textureAssetId = remapAssetId(original.textureAssetId),
                normalMapAssetId = remapAssetId(original.normalMapAssetId),
                roughnessMapAssetId = remapAssetId(original.roughnessMapAssetId),
                metalnessMapAssetId = remapAssetId(original.metalnessMapAssetId),
                aoMapAssetId = remapAssetId(original.aoMapAssetId),
                soseConfig = original.soseConfig?.copy(audioAssetId = remapAssetId(original.soseConfig.audioAssetId)),
                attachedScripts = original.attachedScripts.map { script -> script.copy(assetId = remapAssetId(script.assetId) ?: script.assetId) }
            )
        }
        updateProject { project ->
            val activeId = project.activeSceneId
            project.copy(
                scenes = project.scenes.map { scene ->
                    if (scene.id == activeId) scene.copy(objects = scene.objects + instances) else scene
                },
                assets = project.assets + importedAssets,
                assetFolders = (project.assetFolders + importedAssets.mapNotNull { it.folder }).distinct()
            )
        }
        _uiState.update { it.copy(selectedId = objectIdMap.getValue(root.id), bottomFileTab = BottomFileTab.PRESETS) }
        refreshSoseAnalysis()
        showNotice("Prefab \"${root.name}\" instanciado na cena atual")
    }

    // --- Scenes ---

    fun switchScene(sceneId: String) {
        updateProject { it.copy(activeSceneId = sceneId) }
        val scene = _uiState.value.project.scenes.firstOrNull { it.id == sceneId }
        val nextSel = scene?.objects?.firstOrNull { it.type != ObjectKind.GROUP }?.id
            ?: scene?.objects?.firstOrNull()?.id
        _uiState.update { it.copy(selectedId = nextSel, hierarchySearch = "") }
        refreshSoseAnalysis()
    }

    fun createNewScene() {
        val scene = createScene("Cena ${_uiState.value.project.scenes.size + 1}")
        updateProject { it.copy(scenes = it.scenes + scene, activeSceneId = scene.id) }
        _uiState.update { it.copy(selectedId = null) }
        refreshSoseAnalysis()
        showNotice("Nova cena criada")
    }

    fun promptRenameScene(scene: SceneDocument) {
        _uiState.update {
            it.copy(
                textPrompt = TextPromptRequest(
                    title = "Nome da cena:",
                    initial = scene.name,
                    onConfirm = { raw ->
                        val trimmed = raw.trim()
                        if (trimmed.isNotEmpty()) {
                            updateProject { p ->
                                p.copy(scenes = p.scenes.map { s -> if (s.id == scene.id) s.copy(name = trimmed) else s })
                            }
                        }
                    }
                )
            )
        }
    }

    fun deleteScene(scene: SceneDocument) {
        val project = _uiState.value.project
        if (project.scenes.size <= 1) {
            showNotice("O projeto precisa ter pelo menos uma cena.")
            return
        }
        val remaining = project.scenes.filterNot { it.id == scene.id }
        val nextActive = if (scene.id == project.activeSceneId) remaining.first() else _uiState.value.activeScene ?: remaining.first()
        val nextStart = if (project.exportSettings.startSceneId == scene.id) remaining.first().id else project.exportSettings.startSceneId
        updateProject {
            it.copy(
                scenes = remaining,
                activeSceneId = nextActive.id,
                exportSettings = it.exportSettings.copy(startSceneId = nextStart)
            )
        }
        _uiState.update { it.copy(selectedId = null) }
        refreshSoseAnalysis()
    }

    // --- Projects & Import/Export ---

    fun startNewProject(name: String) {
        val next = createProject(name.trim().ifEmpty { "Meu Projeto" })
        _uiState.update {
            it.copy(
                project = next,
                selectedId = "starter-cube",
                dialog = null,
                showProjectHub = false,
                activeCategory = null
            )
        }
        scheduleAutosave()
        refreshSoseAnalysis()
        showNotice("Projeto \"${next.name}\" criado")
    }

    fun openLocalProject(item: RageProject) {
        val next = normalizeProject(item)
        val scene = next.scenes.firstOrNull { it.id == next.activeSceneId }
        val sel = scene?.objects?.firstOrNull { it.type != ObjectKind.GROUP }?.id ?: scene?.objects?.firstOrNull()?.id
        _uiState.update { it.copy(project = next, selectedId = sel, dialog = null, showProjectHub = false, activeCategory = null) }
        scheduleAutosave()
        refreshSoseAnalysis()
        showNotice("Projeto \"${next.name}\" aberto")
    }

    fun updateProjectName(name: String) {
        val clean = name.trim().take(60)
        if (clean.isNotEmpty()) updateProject { it.copy(name = clean) }
    }

    fun applyOptimizationProfile(profile: String) {
        updateRenderSettings { settings ->
            when (profile.lowercase()) {
                "low", "baixo" -> settings.copy(
                    quality = RenderQuality.PERFORMANCE, shadows = false, clouds = false,
                    temporalClouds = false, godRays = false, cloudShadows = false,
                    targetFps = 30, maxTextureResolution = 1024, optimizeClouds = true
                )
                "high", "alto" -> settings.copy(
                    quality = RenderQuality.HIGH, shadows = true, clouds = true,
                    temporalClouds = true, godRays = true, cloudShadows = true,
                    targetFps = 60, maxTextureResolution = 4096, optimizeClouds = false
                )
                else -> settings.copy(
                    quality = RenderQuality.BALANCED, shadows = true, clouds = true,
                    temporalClouds = true, godRays = false, cloudShadows = true,
                    targetFps = 45, maxTextureResolution = 2048, optimizeClouds = true
                )
            }
        }
    }

    fun createExampleProject(example: String) {
        val project = createProject(example)
        val mainScene = project.scenes.first()
        val camera = makeObject(ObjectKind.CAMERA, 1).copy(
            name = "Main Camera", position = Vec3(0f, 2.5f, 7f), rotation = Vec3(-12f, 0f, 0f)
        )
        val additions = when (example) {
            "Cenário de iluminação" -> listOf(camera, makeObject(ObjectKind.LIGHT, 2, lightTypeOverride = LightType.POINT).copy(position = Vec3(2f, 3f, 1f)))
            "Materiais e texturas" -> listOf(camera, makeObject(ObjectKind.SPHERE, 2).copy(name = "Esfera metálica", metalness = 0.9f, roughness = 0.18f))
            else -> listOf(camera)
        }
        val prepared = project.copy(scenes = listOf(mainScene.copy(objects = mainScene.objects + additions)))
        _uiState.update {
            it.copy(project = prepared, selectedId = camera.id, showProjectHub = false, dialog = null, activeCategory = null)
        }
        scheduleAutosave()
        refreshSoseAnalysis()
        showNotice("Exemplo \"$example\" aberto com câmera de cena")
    }

    fun requestExportProject() {
        val current = _uiState.value.project.copy(updatedAt = nowIsoUtc())
        viewModelScope.launch {
            runCatching { repository.saveProjectLocal(current) }
        }
        val json = RageJsonCodec.serializeProject(current)
        _uiState.update {
            it.copy(pendingExport = PendingExport("${safeFileName(current.name)}.rageproj", json))
        }
        showNotice("Projeto salvo e pronto para exportar (.rageproj)")
    }

    fun requestExportScene() {
        val scene = _uiState.value.activeScene ?: return
        val json = RageJsonCodec.serializeStandaloneScene(scene, _uiState.value.project.assets)
        _uiState.update {
            it.copy(pendingExport = PendingExport("${safeFileName(scene.name)}.ragescene", json))
        }
        showNotice("Cena pronta para exportar (.ragescene)")
    }

    fun requestExportBuildManifest() {
        val project = _uiState.value.project
        val json = RageJsonCodec.serializeBuildManifest(project)
        _uiState.update {
            it.copy(pendingExport = PendingExport("${safeFileName(project.name)}.ragebuild.json", json))
        }
        showNotice("Manifesto de build pronto para exportar")
    }

    fun importProjectOrSceneUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = getApplication<Application>().contentResolver
                    .openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Não foi possível ler o arquivo.")
                val project = RageJsonCodec.parseProject(raw)
                if (project != null) {
                    openLocalProject(project)
                    showNotice("Projeto \"${project.name}\" importado")
                    return@launch
                }
                val scene = RageJsonCodec.parseScene(raw)
                    ?: error("O arquivo não corresponde a um projeto ou cena RAGE válida.")
                val standaloneAssets = scene.assets ?: emptyList()
                val cleanScene = scene.copy(assets = null)
                updateProject { current ->
                    val mergedAssets = current.assets.filterNot { existing ->
                        standaloneAssets.any { it.id == existing.id }
                    } + standaloneAssets
                    current.copy(
                        assets = mergedAssets,
                        scenes = current.scenes + cleanScene,
                        activeSceneId = cleanScene.id
                    )
                }
                _uiState.update {
                    it.copy(
                        selectedId = cleanScene.objects.firstOrNull()?.id,
                        dialog = null
                    )
                }
                refreshSoseAnalysis()
                showNotice("Cena \"${cleanScene.name}\" adicionada ao projeto")
            }.onFailure { err ->
                showNotice(err.message ?: "Arquivo inválido ou danificado")
            }
        }
    }

    // --- Assets ---

    fun importAssetUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val result = AssetImporter.importFromUris(getApplication<Application>().contentResolver, uris)
                updateProject { current ->
                    current.copy(assets = current.assets + result.assets)
                }
                if (result.models.isNotEmpty()) {
                    val existing = _uiState.value.objects
                    val existingModels = existing.count { it.type == ObjectKind.MODEL }
                    val created = result.models.mapIndexed { idx, asset ->
                        makeObject(ObjectKind.MODEL, existing.size + idx + 1, asset.id).copy(
                            name = asset.name.replace(Regex("\\.(glb|gltf)$", RegexOption.IGNORE_CASE), ""),
                            position = Vec3((existingModels + idx) * 1.5f, 0.5f, 0f)
                        )
                    }
                    updateObjects { it + created }
                    _uiState.update {
                        it.copy(
                            selectedId = created.last().id,
                            bottomFileTab = BottomFileTab.MODELOS
                        )
                    }
                } else if (result.textures.isNotEmpty()) {
                    _uiState.update { it.copy(bottomFileTab = BottomFileTab.TEXTURAS) }
                } else if (result.assets.any { it.kind == AssetKind.SCRIPT }) {
                    _uiState.update { it.copy(bottomFileTab = BottomFileTab.SCRIPTS) }
                }
                refreshSoseAnalysis()
                showNotice("${result.assets.size} arquivo(s) importado(s) para Gerenciamento de Arquivos")
            }.onFailure { err ->
                showNotice(err.message ?: "Falha ao importar arquivos")
            }
        }
    }

    fun applyTextureToSelected(asset: ProjectAsset) {
        val sel = _uiState.value.selectedObject
        if (sel == null) {
            showNotice("Selecione um objeto na cena para aplicar a textura.")
            return
        }
        updateSelected { it.copy(textureAssetId = asset.id) }
        showNotice("Textura \"${asset.name}\" aplicada em ${sel.name}")
    }

    fun instantiateModelAsset(asset: ProjectAsset) {
        val objects = _uiState.value.objects
        val modelCount = objects.count { it.type == ObjectKind.MODEL }
        val item = makeObject(ObjectKind.MODEL, objects.size + 1, asset.id).copy(
            name = asset.name.replace(Regex("\\.(glb|gltf)$", RegexOption.IGNORE_CASE), ""),
            position = Vec3(modelCount * 1.5f, 0.5f, 0f)
        )
        updateObjects { it + item }
        _uiState.update { it.copy(selectedId = item.id) }
        refreshSoseAnalysis()
        showNotice("Modelo \"${item.name}\" adicionado à cena")
    }

    fun deleteAsset(asset: ProjectAsset) {
        updateProject { current ->
            current.copy(
                assets = current.assets.filterNot { it.id == asset.id },
                scenes = current.scenes.map { scene ->
                    scene.copy(
                        objects = scene.objects
                            .filterNot { asset.kind == AssetKind.MODEL && it.type == ObjectKind.MODEL && it.assetId == asset.id }
                            .map { obj ->
                                obj.copy(
                                    textureAssetId = if (obj.textureAssetId == asset.id) null else obj.textureAssetId,
                                    normalMapAssetId = if (obj.normalMapAssetId == asset.id) null else obj.normalMapAssetId,
                                    roughnessMapAssetId = if (obj.roughnessMapAssetId == asset.id) null else obj.roughnessMapAssetId,
                                    metalnessMapAssetId = if (obj.metalnessMapAssetId == asset.id) null else obj.metalnessMapAssetId,
                                    aoMapAssetId = if (obj.aoMapAssetId == asset.id) null else obj.aoMapAssetId,
                                    attachedScripts = obj.attachedScripts.filterNot { it.assetId == asset.id }
                                )
                            }
                    )
                }
            )
        }
        refreshSoseAnalysis()
        showNotice("Asset removido do projeto")
    }

    // --- Render & Atmosphere Settings ---

    fun updateRenderSettings(updater: (RenderSettings) -> RenderSettings) {
        updateProject { it.copy(renderSettings = updater(it.renderSettings)) }
        refreshSoseAnalysis()
    }

    fun applyWeatherPreset(weather: WeatherPreset) {
        val (cov, dens, wx, wz) = when (weather) {
            WeatherPreset.CLEAR -> listOf(0.16f, 0.45f, 0.35f, 0.1f)
            WeatherPreset.PARTLY_CLOUDY -> listOf(0.56f, 0.82f, 0.65f, 0.22f)
            WeatherPreset.OVERCAST -> listOf(0.84f, 0.95f, 0.8f, 0.35f)
            WeatherPreset.STORM -> listOf(0.96f, 1.25f, 1.45f, 0.9f)
            WeatherPreset.FOG -> listOf(0.7f, 0.65f, 0.2f, 0.08f)
        }
        val precip = when (weather) {
            WeatherPreset.CLEAR -> 0.0f
            WeatherPreset.PARTLY_CLOUDY -> 0.08f
            WeatherPreset.OVERCAST -> 0.35f
            WeatherPreset.STORM -> 0.92f
            WeatherPreset.FOG -> 0.25f
        }
        val mie = when (weather) {
            WeatherPreset.FOG -> 1.85f
            WeatherPreset.STORM -> 1.45f
            WeatherPreset.OVERCAST -> 1.25f
            else -> 1.0f
        }
        updateRenderSettings {
            it.copy(
                weather = weather,
                cloudCoverage = cov,
                cloudDensity = dens,
                windX = wx,
                windZ = wz,
                precipitation = precip,
                atmosphereMie = mie
            )
        }
    }

    fun setStartScene(sceneId: String) {
        updateProject { it.copy(exportSettings = it.exportSettings.copy(startSceneId = sceneId)) }
    }
}
