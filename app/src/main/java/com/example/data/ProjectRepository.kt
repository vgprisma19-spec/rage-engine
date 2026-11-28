package com.example.data

import android.content.Context
import com.example.model.RageProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ProjectRepository(context: Context) {

    private val appContext = context.applicationContext
    private val projectsDir = File(appContext.filesDir, "rage_projects").apply { mkdirs() }
    private val prefs = appContext.getSharedPreferences("rage_engine_prefs", Context.MODE_PRIVATE)

    suspend fun saveProjectLocal(project: RageProject) = withContext(Dispatchers.IO) {
        val file = File(projectsDir, "${project.id}.rageproj")
        val tmp = File(projectsDir, "${project.id}.rageproj.tmp")
        tmp.writeText(RageJsonCodec.serializeProject(project), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
            tmp.delete()
        }
        prefs.edit().putString(KEY_LAST_PROJECT_ID, project.id).apply()
    }

    suspend fun listLocalProjects(): List<RageProject> = withContext(Dispatchers.IO) {
        val files = projectsDir.listFiles { f -> f.isFile && f.extension == "rageproj" } ?: emptyArray()
        files.mapNotNull { file ->
            runCatching { RageJsonCodec.parseProject(file.readText(Charsets.UTF_8)) }.getOrNull()
        }.sortedByDescending { it.updatedAt }
    }

    suspend fun loadLastProject(): RageProject? = withContext(Dispatchers.IO) {
        val lastId = prefs.getString(KEY_LAST_PROJECT_ID, null)
        if (!lastId.isNullOrBlank()) {
            val target = File(projectsDir, "$lastId.rageproj")
            if (target.isFile) {
                val parsed = runCatching { RageJsonCodec.parseProject(target.readText(Charsets.UTF_8)) }.getOrNull()
                if (parsed != null) return@withContext parsed
            }
        }
        listLocalProjects().firstOrNull()
    }

    suspend fun deleteLocalProject(projectId: String) = withContext(Dispatchers.IO) {
        File(projectsDir, "$projectId.rageproj").delete()
    }

    private companion object {
        const val KEY_LAST_PROJECT_ID = "last_project_id"
    }
}
