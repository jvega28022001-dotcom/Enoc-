package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.Locale

private const val INSTALLED_SKILLS_FILE = "enoc_installed_skills_v1.json"
private const val REMOTE_CATALOG_CACHE_FILE = "enoc_muse_catalog_cache_v1.json"
private const val MAX_SKILL_MARKDOWN_CHARS = 12_000
private const val MAX_REMOTE_ENTRIES = 1_500
private const val MUSE_REPO_RAW_BASE = "https://raw.githubusercontent.com/aicodedecode/awesome-muse-skills/main/"
private const val ANTHROPIC_SKILLS_API = "https://api.github.com/repos/anthropics/skills/contents/skills"
private const val ANTHROPIC_SKILLS_RAW_BASE = "https://raw.githubusercontent.com/anthropics/skills/main/"
private const val ADK_RECIPES_PLUGINS_API = "https://api.github.com/repos/google/adk-recipes/contents/plugins"
private const val ADK_RECIPES_CORE_API = "https://api.github.com/repos/google/adk-recipes/contents/core"
private const val ADK_RECIPES_RAW_BASE = "https://raw.githubusercontent.com/google/adk-recipes/main/"
private const val AWESOME_LLM_SKILLS_API = "https://api.github.com/repos/Shubhamsaboo/awesome-llm-apps/contents/agent_skills"
private const val AWESOME_LLM_RAW_BASE = "https://raw.githubusercontent.com/Shubhamsaboo/awesome-llm-apps/main/"
private const val DEER_FLOW_SKILLS_API = "https://api.github.com/repos/bytedance/deer-flow/contents/skills/public"
private const val DEER_FLOW_SKILLS_FALLBACK_API = "https://api.github.com/repos/bytedance/deer-flow/contents/skills"
private const val DEER_FLOW_RAW_BASE = "https://raw.githubusercontent.com/bytedance/deer-flow/main/"
private const val CONTENT_SKILLS_API = "https://api.github.com/repos/blotato/contentskills/contents"
private const val CONTENT_SKILLS_RAW_BASE = "https://raw.githubusercontent.com/blotato/contentskills/main/"
private const val EXPLAINER_VIDEO_SKILLS_API = "https://api.github.com/repos/kaomei/explainer-video/contents/skills/explainer-video"
private const val EXPLAINER_VIDEO_STYLES_API = "https://api.github.com/repos/kaomei/explainer-video/contents/styles"
private const val EXPLAINER_VIDEO_RAW_BASE = "https://raw.githubusercontent.com/kaomei/explainer-video/main/"
private const val COMFY_SKILLS_API = "https://api.github.com/repos/Comfy-Org/comfy-skills/contents"
private const val COMFY_SKILLS_RAW_BASE = "https://raw.githubusercontent.com/Comfy-Org/comfy-skills/main/"
private const val VIDEO_EDIT_SKILLS_API = "https://api.github.com/repos/iamaanahmad/agents-video-editing-skills/contents"
private const val VIDEO_EDIT_SKILLS_RAW_BASE = "https://raw.githubusercontent.com/iamaanahmad/agents-video-editing-skills/main/"
private const val CANVA_SKILLS_API = "https://api.github.com/repos/canva-sdks/canva-skills/contents"
private const val CANVA_SKILLS_RAW_BASE = "https://raw.githubusercontent.com/canva-sdks/canva-skills/main/"
private const val HYPERFRAMES_RAW_BASE = "https://raw.githubusercontent.com/heygen-com/hyperframes/main/"
private const val ECC_SKILLS_API = "https://api.github.com/repos/affaan-m/ECC/contents/skills"
private const val ECC_SKILLS_RAW_BASE = "https://raw.githubusercontent.com/affaan-m/ECC/main/"
private const val PROMPTS_CHAT_CSV_URL = "https://raw.githubusercontent.com/f/awesome-chatgpt-prompts/main/prompts.csv"

/**
 * Hybrid local store + zero-key GitHub catalog client for Enoc Skills Hub.
 * - Offline: Bundled Spanish playbooks + locally persisted installed/custom skills.
 * - Online: Live catalog browser reading MIT-licensed SKILL.md files from awesome-muse-skills.
 * Strictly treats SKILL.md content as plain text instructions (never executes external code).
 */
class EnocSkillsStore(private val context: Context) {

    private val installedFile: File
        get() = File(context.filesDir, INSTALLED_SKILLS_FILE)

    private val catalogCacheFile: File
        get() = File(context.filesDir, REMOTE_CATALOG_CACHE_FILE)

    private val _state = MutableStateFlow(SkillsHubState())
    val state: StateFlow<SkillsHubState> = _state.asStateFlow()

    init {
        val loadedInstalled = loadInstalledFromDisk()
        val (cachedRemote, cachedTs, cachedSummary) = loadCatalogCacheFromDisk()
        _state.value = SkillsHubState(
            installedSkills = loadedInstalled,
            remoteCatalog = cachedRemote,
            catalogLastUpdatedMs = cachedTs,
            catalogSourceSummary = cachedSummary,
        )
    }

    fun activeSkillsAsCommands(): List<CustomCommand> {
        return _state.value.installedSkills
            .filter { it.active }
            .map { toCustomCommand(it) }
    }

    fun isInstalled(skillId: String): Boolean {
        return _state.value.installedSkills.any { it.id == skillId }
    }

    suspend fun refreshRemoteCatalog(): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isLoadingCatalog = true, catalogError = null)
        try {
            val collected = LinkedHashMap<String, RemoteSkillEntry>()
            val sourcesLoaded = mutableListOf<String>()

            // Try official JSON indexes in awesome-muse-skills first.
            val indexCandidates = listOf(
                "skills.json" to "Originals",
                "skills-imported.json" to "Curated Imports",
                "website/skills.json" to "Website Index",
            )
            for ((path, label) in indexCandidates) {
                val raw = runCatching { fetchText(MUSE_REPO_RAW_BASE + path, timeoutMs = 15_000) }.getOrNull()
                if (!raw.isNullOrBlank()) {
                    val parsed = parseCatalogJson(raw, label)
                    if (parsed.isNotEmpty()) {
                        parsed.forEach { entry ->
                            if (collected.size < MAX_REMOTE_ENTRIES) {
                                collected.putIfAbsent(entry.id, entry)
                            }
                        }
                        sourcesLoaded.add("$label (${parsed.size})")
                    }
                }
            }

            // Fallback: list directory directly via GitHub public Contents API (zero key needed).
            if (collected.isEmpty()) {
                val apiRaw = fetchText(
                    "https://api.github.com/repos/aicodedecode/awesome-muse-skills/contents/skills",
                    timeoutMs = 15_000,
                )
                val dirs = parseGitHubContentsFallback(apiRaw)
                dirs.forEach { entry ->
                    if (collected.size < MAX_REMOTE_ENTRIES) {
                        collected.putIfAbsent(entry.id, entry)
                    }
                }
                if (dirs.isNotEmpty()) {
                    sourcesLoaded.add("GitHub API (${dirs.size})")
                }
            }

            if (collected.isEmpty()) {
                throw IllegalStateException("No se pudo leer el índice de awesome-muse-skills.")
            }

            val list = collected.values.sortedBy { it.name.lowercase(Locale.ROOT) }
            val nowMs = System.currentTimeMillis()
            val summary = "Catálogo Híbrido (MIT + Apache-2.0) · ${list.size} skills" +
                if (sourcesLoaded.isNotEmpty()) " · ${sourcesLoaded.joinToString(" + ")}" else ""

            saveCatalogCacheToDisk(list, nowMs, summary)
            _state.value = _state.value.copy(
                remoteCatalog = list,
                isLoadingCatalog = false,
                catalogLastUpdatedMs = nowMs,
                catalogSourceSummary = summary,
                catalogError = null,
            )
            Result.success(list.size)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error al sincronizar el catálogo Muse Hub"
            _state.value = _state.value.copy(
                isLoadingCatalog = false,
                catalogError = msg,
            )
            Result.failure(e)
        }
    }

    /**
     * Fetches official plain-text SKILL.md entries from `anthropics/skills` (`agentskills.io`).
     * Strictly text-only: ignores executable scripts/ folders for Android / Play policy safety.
     */
    suspend fun refreshAnthropicSkillsCatalog(): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isLoadingCatalog = true, catalogError = null)
        try {
            val apiRaw = fetchText(ANTHROPIC_SKILLS_API, timeoutMs = 15_000)
            val arr = JSONArray(apiRaw)
            val official = mutableListOf<RemoteSkillEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("type") != "dir") continue
                val folder = obj.optString("name").trim()
                if (folder.isBlank()) continue
                val pretty = folder.replace('-', ' ').replace('_', ' ')
                    .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                val path = "skills/$folder/SKILL.md"
                official.add(
                    RemoteSkillEntry(
                        id = "anthropic_${slugify(folder)}",
                        name = pretty.take(80),
                        category = "Anthropic",
                        description = "Skill oficial del estándar abierto agentskills.io (solo lectura textual SKILL.md · scripts omitidos por seguridad).",
                        rawUrl = ANTHROPIC_SKILLS_RAW_BASE + path,
                        repoPath = path,
                        sourceCollection = "anthropics/skills",
                    )
                )
            }
            if (official.isEmpty()) {
                throw IllegalStateException("No se encontraron skills en anthropics/skills.")
            }
            // Merge cleanly with existing remote catalog entries
            val merged = LinkedHashMap<String, RemoteSkillEntry>()
            official.forEach { merged[it.id] = it }
            _state.value.remoteCatalog.forEach { merged.putIfAbsent(it.id, it) }
            val list = merged.values.toList()
            val nowMs = System.currentTimeMillis()
            val summary = "anthropics/skills (${official.size}) + Muse Hub (${list.size - official.size})"
            saveCatalogCacheToDisk(list, nowMs, summary)
            _state.value = _state.value.copy(
                remoteCatalog = list,
                isLoadingCatalog = false,
                catalogLastUpdatedMs = nowMs,
                catalogSourceSummary = summary,
                catalogError = null,
            )
            Result.success(official.size)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error al consultar anthropics/skills"
            _state.value = _state.value.copy(
                isLoadingCatalog = false,
                catalogError = msg,
            )
            Result.failure(e)
        }
    }

    /**
     * Fetches official plain-text recipes/skills from `google/adk-recipes` (Apache-2.0).
     * Strictly text-only (`SKILL.md`, `AGENTS.md`, or `README.md`): never downloads or runs scripts.
     */
    suspend fun refreshAdkRecipesCatalog(): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isLoadingCatalog = true, catalogError = null)
        try {
            val collected = mutableListOf<RemoteSkillEntry>()
            val endpoints = listOf(
                ADK_RECIPES_PLUGINS_API to "plugins",
                ADK_RECIPES_CORE_API to "core",
            )
            for ((apiUrl, section) in endpoints) {
                val apiRaw = runCatching { fetchText(apiUrl, timeoutMs = 15_000) }.getOrNull() ?: continue
                val arr = JSONArray(apiRaw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optString("type") != "dir") continue
                    val folder = obj.optString("name").trim()
                    if (folder.isBlank() || folder.startsWith(".")) continue
                    val pretty = folder.replace('-', ' ').replace('_', ' ')
                        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                    val fileName = if (section == "plugins") "SKILL.md" else "README.md"
                    val path = "$section/$folder/$fileName"
                    collected.add(
                        RemoteSkillEntry(
                            id = "adk_${section}_${slugify(folder)}",
                            name = pretty.take(80),
                            category = if (section == "plugins") "ADK Plugins" else "ADK Core",
                            description = "Receta oficial google/adk-recipes ($section · Apache-2.0 · solo lectura textual, sin ejecutar scripts).",
                            rawUrl = ADK_RECIPES_RAW_BASE + path,
                            repoPath = path,
                            sourceCollection = "google/adk-recipes",
                        )
                    )
                }
            }
            if (collected.isEmpty()) {
                throw IllegalStateException("No se encontraron recetas en google/adk-recipes.")
            }
            val merged = LinkedHashMap<String, RemoteSkillEntry>()
            collected.forEach { merged[it.id] = it }
            _state.value.remoteCatalog.forEach { merged.putIfAbsent(it.id, it) }
            val list = merged.values.toList()
            val nowMs = System.currentTimeMillis()
            val summary = "ADK Recipes (${collected.size}) · Total catálogo: ${list.size}"
            saveCatalogCacheToDisk(list, nowMs, summary)
            _state.value = _state.value.copy(
                remoteCatalog = list,
                isLoadingCatalog = false,
                catalogLastUpdatedMs = nowMs,
                catalogSourceSummary = summary,
                catalogError = null,
            )
            Result.success(collected.size)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error al consultar google/adk-recipes"
            _state.value = _state.value.copy(
                isLoadingCatalog = false,
                catalogError = msg,
            )
            Result.failure(e)
        }
    }

    /**
     * Fetches plain-text Agent Skills from `Shubhamsaboo/awesome-llm-apps/agent_skills` (Apache-2.0).
     * Strictly text-only `SKILL.md`: never downloads MCP servers or Python scripts.
     */
    suspend fun refreshAwesomeLlmSkillsCatalog(): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isLoadingCatalog = true, catalogError = null)
        try {
            val apiRaw = fetchText(AWESOME_LLM_SKILLS_API, timeoutMs = 15_000)
            val arr = JSONArray(apiRaw)
            val skills = mutableListOf<RemoteSkillEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("type") != "dir") continue
                val folder = obj.optString("name").trim()
                if (folder.isBlank() || folder.startsWith(".")) continue
                val pretty = folder.replace('-', ' ').replace('_', ' ')
                    .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                val path = "agent_skills/$folder/SKILL.md"
                skills.add(
                    RemoteSkillEntry(
                        id = "awllm_${slugify(folder)}",
                        name = pretty.take(80),
                        category = "Awesome LLM",
                        description = "Skill textual de Shubhamsaboo/awesome-llm-apps (Apache-2.0 · sin MCP ni código ejecutable).",
                        rawUrl = AWESOME_LLM_RAW_BASE + path,
                        repoPath = path,
                        sourceCollection = "Shubhamsaboo/awesome-llm-apps",
                    )
                )
            }
            if (skills.isEmpty()) {
                throw IllegalStateException("No se encontraron skills en agent_skills de awesome-llm-apps.")
            }
            val merged = LinkedHashMap<String, RemoteSkillEntry>()
            skills.forEach { merged[it.id] = it }
            _state.value.remoteCatalog.forEach { merged.putIfAbsent(it.id, it) }
            val list = merged.values.toList()
            val nowMs = System.currentTimeMillis()
            val summary = "Awesome LLM (${skills.size}) · Total catálogo: ${list.size}"
            saveCatalogCacheToDisk(list, nowMs, summary)
            _state.value = _state.value.copy(
                remoteCatalog = list,
                isLoadingCatalog = false,
                catalogLastUpdatedMs = nowMs,
                catalogSourceSummary = summary,
                catalogError = null,
            )
            Result.success(skills.size)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error al consultar awesome-llm-apps"
            _state.value = _state.value.copy(
                isLoadingCatalog = false,
                catalogError = msg,
            )
            Result.failure(e)
        }
    }

    /**
     * Fetches plain-text `SKILL.md` playbooks from `bytedance/deer-flow` (MIT).
     * Strictly text-only: never downloads Python code or executes external scripts.
     */
    suspend fun refreshDeerFlowSkillsCatalog(): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isLoadingCatalog = true, catalogError = null)
        try {
            val apiTargets = listOf(DEER_FLOW_SKILLS_API, DEER_FLOW_SKILLS_FALLBACK_API)
            val collected = mutableListOf<RemoteSkillEntry>()
            for (apiUrl in apiTargets) {
                val raw = runCatching { fetchText(apiUrl, timeoutMs = 15_000) }.getOrNull() ?: continue
                val arr = runCatching { JSONArray(raw) }.getOrNull() ?: continue
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val type = obj.optString("type")
                    val name = obj.optString("name").trim()
                    val repoPath = obj.optString("path").trim()
                    if (name.isBlank() || name.startsWith(".") || repoPath.isBlank()) continue
                    if (type == "dir") {
                        val pretty = name.replace('-', ' ').replace('_', ' ')
                            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                        val skillPath = "$repoPath/SKILL.md"
                        collected.add(
                            RemoteSkillEntry(
                                id = "deerflow_${slugify(name)}",
                                name = pretty.take(80),
                                category = "DeerFlow",
                                description = "Skill textual de bytedance/deer-flow (MIT · sin scripts ejecutables).",
                                rawUrl = DEER_FLOW_RAW_BASE + skillPath,
                                repoPath = skillPath,
                                sourceCollection = "bytedance/deer-flow",
                            )
                        )
                    } else if (type == "file" && name.endsWith(".md", ignoreCase = true) && !name.equals("README.md", ignoreCase = true)) {
                        val pretty = name.removeSuffix(".md").replace('-', ' ').replace('_', ' ')
                            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                        collected.add(
                            RemoteSkillEntry(
                                id = "deerflow_${slugify(name.removeSuffix(".md"))}",
                                name = pretty.take(80),
                                category = "DeerFlow",
                                description = "Playbook Markdown de bytedance/deer-flow (MIT · solo texto).",
                                rawUrl = DEER_FLOW_RAW_BASE + repoPath,
                                repoPath = repoPath,
                                sourceCollection = "bytedance/deer-flow",
                            )
                        )
                    }
                }
                if (collected.isNotEmpty()) break
            }
            if (collected.isEmpty()) {
                throw IllegalStateException("No se encontraron skills públicas en bytedance/deer-flow.")
            }
            val merged = LinkedHashMap<String, RemoteSkillEntry>()
            collected.forEach { merged[it.id] = it }
            _state.value.remoteCatalog.forEach { merged.putIfAbsent(it.id, it) }
            val list = merged.values.toList()
            val nowMs = System.currentTimeMillis()
            val summary = "DeerFlow (${collected.size}) · Total catálogo: ${list.size}"
            saveCatalogCacheToDisk(list, nowMs, summary)
            _state.value = _state.value.copy(
                remoteCatalog = list,
                isLoadingCatalog = false,
                catalogLastUpdatedMs = nowMs,
                catalogSourceSummary = summary,
                catalogError = null,
            )
            Result.success(collected.size)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error al consultar bytedance/deer-flow"
            _state.value = _state.value.copy(isLoadingCatalog = false, catalogError = msg)
            Result.failure(e)
        }
    }

    /**
     * Fetches plain-text `SKILL.md` and style index guides from `kaomei/explainer-video` (MIT).
     * Strictly text-only: never downloads or executes Node/Chromium/JS scripts on device.
     */
    suspend fun refreshExplainerVideoCatalog(): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isLoadingCatalog = true, catalogError = null)
        try {
            val collected = mutableListOf<RemoteSkillEntry>()
            // Always register the main explainer-video SKILL.md playbook
            collected.add(
                RemoteSkillEntry(
                    id = "explv_core_skill",
                    name = "Explainer Video · SKILL.md Principal",
                    category = "Explainer Video",
                    description = "Guía oficial MIT de kaomei/explainer-video para dirigir estilos y escenas (solo texto).",
                    rawUrl = "${EXPLAINER_VIDEO_RAW_BASE}skills/explainer-video/SKILL.md",
                    repoPath = "skills/explainer-video/SKILL.md",
                    sourceCollection = "kaomei/explainer-video",
                )
            )
            // Discover additional markdown guides inside skills/explainer-video (text-only)
            val skillDirRaw = runCatching { fetchText(EXPLAINER_VIDEO_SKILLS_API, timeoutMs = 15_000) }.getOrNull()
            val skillDirArr = skillDirRaw?.let { runCatching { JSONArray(it) }.getOrNull() }
            if (skillDirArr != null) {
                for (i in 0 until skillDirArr.length()) {
                    val obj = skillDirArr.optJSONObject(i) ?: continue
                    val type = obj.optString("type")
                    val name = obj.optString("name").trim()
                    val repoPath = obj.optString("path").trim()
                    if (type == "file" && name.endsWith(".md", ignoreCase = true) && !name.equals("SKILL.md", ignoreCase = true) && repoPath.isNotBlank()) {
                        val pretty = name.removeSuffix(".md").replace('-', ' ').replace('_', ' ')
                            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                        collected.add(
                            RemoteSkillEntry(
                                id = "explv_doc_${slugify(name.removeSuffix(".md"))}",
                                name = "Explainer · ${pretty.take(64)}",
                                category = "Explainer Video",
                                description = "Referencia Markdown de kaomei/explainer-video (MIT · solo texto).",
                                rawUrl = EXPLAINER_VIDEO_RAW_BASE + repoPath,
                                repoPath = repoPath,
                                sourceCollection = "kaomei/explainer-video",
                            )
                        )
                    }
                }
            }
            // Discover style catalog folders (reading only README.md/SKILL.md if present, capped cleanly)
            val stylesRaw = runCatching { fetchText(EXPLAINER_VIDEO_STYLES_API, timeoutMs = 15_000) }.getOrNull()
            val stylesArr = stylesRaw?.let { runCatching { JSONArray(it) }.getOrNull() }
            if (stylesArr != null) {
                var added = 0
                for (i in 0 until stylesArr.length()) {
                    if (added >= 60) break
                    val obj = stylesArr.optJSONObject(i) ?: continue
                    val type = obj.optString("type")
                    val name = obj.optString("name").trim()
                    val repoPath = obj.optString("path").trim()
                    if (name.isBlank() || name.startsWith(".") || repoPath.isBlank()) continue
                    if (type == "dir") {
                        val pretty = name.replace('-', ' ').replace('_', ' ')
                            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                        val readmePath = "$repoPath/README.md"
                        collected.add(
                            RemoteSkillEntry(
                                id = "explv_style_${slugify(name)}",
                                name = "Estilo: ${pretty.take(64)}",
                                category = "Explainer Video",
                                description = "Ficha visual inspiradora de kaomei/explainer-video (MIT · solo lectura textual).",
                                rawUrl = EXPLAINER_VIDEO_RAW_BASE + readmePath,
                                repoPath = readmePath,
                                sourceCollection = "kaomei/explainer-video",
                            )
                        )
                        added++
                    }
                }
            }
            val merged = LinkedHashMap<String, RemoteSkillEntry>()
            collected.forEach { merged[it.id] = it }
            _state.value.remoteCatalog.forEach { merged.putIfAbsent(it.id, it) }
            val list = merged.values.toList()
            val nowMs = System.currentTimeMillis()
            val summary = "Explainer Video (${collected.size}) · Total catálogo: ${list.size}"
            saveCatalogCacheToDisk(list, nowMs, summary)
            _state.value = _state.value.copy(
                remoteCatalog = list,
                isLoadingCatalog = false,
                catalogLastUpdatedMs = nowMs,
                catalogSourceSummary = summary,
                catalogError = null,
            )
            Result.success(collected.size)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error al consultar kaomei/explainer-video"
            _state.value = _state.value.copy(isLoadingCatalog = false, catalogError = msg)
            Result.failure(e)
        }
    }

    /**
     * Fetches plain-text `SKILL.md` / Markdown playbooks from the verified audiovisual repos:
     * `Comfy-Org/comfy-skills` (MIT), `iamaanahmad/agents-video-editing-skills`,
     * `canva-sdks/canva-skills`, and `heygen-com/hyperframes` (Apache-2.0).
     * Strictly text-only: zero script execution or binary downloads.
     */
    suspend fun refreshAudiovisualSkillsCatalog(): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isLoadingCatalog = true, catalogError = null)
        try {
            val collected = mutableListOf<RemoteSkillEntry>()

            fun scanRepoDir(
                apiUrl: String,
                rawBase: String,
                prefix: String,
                category: String,
                sourceRepo: String,
                descSuffix: String,
                limit: Int = 25,
            ) {
                val raw = runCatching { fetchText(apiUrl, timeoutMs = 12_000) }.getOrNull() ?: return
                val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return
                var count = 0
                for (i in 0 until arr.length()) {
                    if (count >= limit) break
                    val obj = arr.optJSONObject(i) ?: continue
                    val type = obj.optString("type")
                    val name = obj.optString("name").trim()
                    val repoPath = obj.optString("path").trim()
                    if (name.isBlank() || name.startsWith(".") || repoPath.isBlank()) continue
                    if (type == "dir" && name !in setOf("docs", "assets", "scripts", "tests", ".github", "node_modules")) {
                        val pretty = name.replace('-', ' ').replace('_', ' ')
                            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                        val skillPath = "$repoPath/SKILL.md"
                        collected.add(
                            RemoteSkillEntry(
                                id = "${prefix}_${slugify(name)}",
                                name = pretty.take(72),
                                category = category,
                                description = "Skill textual de $sourceRepo ($descSuffix).",
                                rawUrl = rawBase + skillPath,
                                repoPath = skillPath,
                                sourceCollection = sourceRepo,
                            )
                        )
                        count++
                    } else if (type == "file" && name.endsWith(".md", ignoreCase = true) && !name.equals("README.md", true)) {
                        val pretty = name.removeSuffix(".md").replace('-', ' ').replace('_', ' ')
                            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                        collected.add(
                            RemoteSkillEntry(
                                id = "${prefix}_${slugify(name.removeSuffix(".md"))}",
                                name = pretty.take(72),
                                category = category,
                                description = "Playbook Markdown de $sourceRepo ($descSuffix).",
                                rawUrl = rawBase + repoPath,
                                repoPath = repoPath,
                                sourceCollection = sourceRepo,
                            )
                        )
                        count++
                    }
                }
            }

            scanRepoDir(COMFY_SKILLS_API, COMFY_SKILLS_RAW_BASE, "comfy", "Comfy Skills", "Comfy-Org/comfy-skills", "MIT · solo texto")
            scanRepoDir("${COMFY_SKILLS_API}/skills", COMFY_SKILLS_RAW_BASE, "comfy", "Comfy Skills", "Comfy-Org/comfy-skills", "MIT · solo texto")
            scanRepoDir(VIDEO_EDIT_SKILLS_API, VIDEO_EDIT_SKILLS_RAW_BASE, "vedit", "Edición Vídeo", "iamaanahmad/agents-video-editing-skills", "solo texto")
            scanRepoDir("${VIDEO_EDIT_SKILLS_API}/skills", VIDEO_EDIT_SKILLS_RAW_BASE, "vedit", "Edición Vídeo", "iamaanahmad/agents-video-editing-skills", "solo texto")
            scanRepoDir(CANVA_SKILLS_API, CANVA_SKILLS_RAW_BASE, "canva", "Canva Skills", "canva-sdks/canva-skills", "solo texto")
            scanRepoDir("${CANVA_SKILLS_API}/skills", CANVA_SKILLS_RAW_BASE, "canva", "Canva Skills", "canva-sdks/canva-skills", "solo texto")

            // Direct README/guide entry for HyperFrames (Apache-2.0)
            collected.add(
                RemoteSkillEntry(
                    id = "hframe_core_readme",
                    name = "HyperFrames · Guía y Bloques Apache-2.0",
                    category = "HyperFrames",
                    description = "Documentación oficial de heygen-com/hyperframes para composición HTML → MP4 (solo texto).",
                    rawUrl = "${HYPERFRAMES_RAW_BASE}README.md",
                    repoPath = "README.md",
                    sourceCollection = "heygen-com/hyperframes",
                )
            )

            val dedup = LinkedHashMap<String, RemoteSkillEntry>()
            collected.forEach { dedup.putIfAbsent(it.id, it) }
            _state.value.remoteCatalog.forEach { dedup.putIfAbsent(it.id, it) }
            val list = dedup.values.toList()
            val addedCount = collected.distinctBy { it.id }.size
            val nowMs = System.currentTimeMillis()
            val summary = "Audiovisual ($addedCount) · Total catálogo: ${list.size}"
            saveCatalogCacheToDisk(list, nowMs, summary)
            _state.value = _state.value.copy(
                remoteCatalog = list,
                isLoadingCatalog = false,
                catalogLastUpdatedMs = nowMs,
                catalogSourceSummary = summary,
                catalogError = null,
            )
            Result.success(addedCount)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error al consultar skills audiovisuales"
            _state.value = _state.value.copy(isLoadingCatalog = false, catalogError = msg)
            Result.failure(e)
        }
    }

    /**
     * Fetches plain-text `SKILL.md` guides from `affaan-m/ECC` (MIT).
     * Strictly text-only: ignores hooks, CLI installers, and executable scripts.
     */
    suspend fun refreshEccSkillsCatalog(): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isLoadingCatalog = true, catalogError = null)
        try {
            val raw = fetchText(ECC_SKILLS_API, timeoutMs = 15_000)
            val arr = JSONArray(raw)
            val collected = mutableListOf<RemoteSkillEntry>()
            val ignoredDirs = setOf("docs", "assets", "scripts", "tests", ".github", "node_modules", "hooks")
            for (i in 0 until arr.length()) {
                if (collected.size >= 60) break
                val obj = arr.optJSONObject(i) ?: continue
                val type = obj.optString("type")
                val name = obj.optString("name").trim()
                val repoPath = obj.optString("path").trim()
                if (name.isBlank() || name.startsWith(".") || repoPath.isBlank()) continue
                if (type == "dir" && name !in ignoredDirs) {
                    val pretty = name.replace('-', ' ').replace('_', ' ')
                        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                    val skillPath = "$repoPath/SKILL.md"
                    collected.add(
                        RemoteSkillEntry(
                            id = "ecc_${slugify(name)}",
                            name = pretty.take(72),
                            category = "ECC · Agente",
                            description = "Skill textual de affaan-m/ECC (MIT · solo lectura, sin hooks ni scripts).",
                            rawUrl = ECC_SKILLS_RAW_BASE + skillPath,
                            repoPath = skillPath,
                            sourceCollection = "affaan-m/ECC",
                        )
                    )
                }
            }
            val dedup = LinkedHashMap<String, RemoteSkillEntry>()
            collected.forEach { dedup.putIfAbsent(it.id, it) }
            _state.value.remoteCatalog.forEach { dedup.putIfAbsent(it.id, it) }
            val list = dedup.values.toList()
            val addedCount = collected.distinctBy { it.id }.size
            val nowMs = System.currentTimeMillis()
            val summary = "ECC MIT ($addedCount) · Total catálogo: ${list.size}"
            saveCatalogCacheToDisk(list, nowMs, summary)
            _state.value = _state.value.copy(
                remoteCatalog = list,
                isLoadingCatalog = false,
                catalogLastUpdatedMs = nowMs,
                catalogSourceSummary = summary,
                catalogError = null,
            )
            Result.success(addedCount)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error al consultar affaan-m/ECC"
            _state.value = _state.value.copy(isLoadingCatalog = false, catalogError = msg)
            Result.failure(e)
        }
    }

    /**
     * Installs/updates all 12 curated historical research skills locally (100% offline, text-only).
     */
    fun installHistoricalResearchBundle(): Int {
        val bundle = BundledEnocSkills.all.filter { it.source == SkillSource.HISTORICAL_RESEARCH }
        bundle.forEach { installBundledSkill(it) }
        return bundle.size
    }

    /**
     * Fetches plain-text content creation `SKILL.md` playbooks from `blotato/contentskills` (MIT).
     * Strictly text-only: zero code execution or remote binaries.
     */
    suspend fun refreshContentSkillsCatalog(): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isLoadingCatalog = true, catalogError = null)
        try {
            val raw = fetchText(CONTENT_SKILLS_API, timeoutMs = 15_000)
            val arr = JSONArray(raw)
            val collected = mutableListOf<RemoteSkillEntry>()
            val ignoredNames = setOf("LICENSE", "README.md", ".gitignore", ".github", "assets", "images", "docs")
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = obj.optString("type")
                val name = obj.optString("name").trim()
                val repoPath = obj.optString("path").trim()
                if (name.isBlank() || name.startsWith(".") || name in ignoredNames || repoPath.isBlank()) continue
                if (type == "dir") {
                    val pretty = name.replace('-', ' ').replace('_', ' ')
                        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                    val skillPath = "$repoPath/SKILL.md"
                    collected.add(
                        RemoteSkillEntry(
                            id = "cskill_${slugify(name)}",
                            name = pretty.take(80),
                            category = "ContentSkills",
                            description = "Playbook de contenido de blotato/contentskills (MIT · solo texto).",
                            rawUrl = CONTENT_SKILLS_RAW_BASE + skillPath,
                            repoPath = skillPath,
                            sourceCollection = "blotato/contentskills",
                        )
                    )
                } else if (type == "file" && name.endsWith(".md", ignoreCase = true)) {
                    val clean = name.removeSuffix(".md")
                    val pretty = clean.replace('-', ' ').replace('_', ' ')
                        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                    collected.add(
                        RemoteSkillEntry(
                            id = "cskill_${slugify(clean)}",
                            name = pretty.take(80),
                            category = "ContentSkills",
                            description = "Playbook Markdown de blotato/contentskills (MIT · solo texto).",
                            rawUrl = CONTENT_SKILLS_RAW_BASE + repoPath,
                            repoPath = repoPath,
                            sourceCollection = "blotato/contentskills",
                        )
                    )
                }
            }
            if (collected.isEmpty()) {
                throw IllegalStateException("No se encontraron playbooks en blotato/contentskills.")
            }
            val merged = LinkedHashMap<String, RemoteSkillEntry>()
            collected.forEach { merged[it.id] = it }
            _state.value.remoteCatalog.forEach { merged.putIfAbsent(it.id, it) }
            val list = merged.values.toList()
            val nowMs = System.currentTimeMillis()
            val summary = "ContentSkills (${collected.size}) · Total catálogo: ${list.size}"
            saveCatalogCacheToDisk(list, nowMs, summary)
            _state.value = _state.value.copy(
                remoteCatalog = list,
                isLoadingCatalog = false,
                catalogLastUpdatedMs = nowMs,
                catalogSourceSummary = summary,
                catalogError = null,
            )
            Result.success(collected.size)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error al consultar blotato/contentskills"
            _state.value = _state.value.copy(isLoadingCatalog = false, catalogError = msg)
            Result.failure(e)
        }
    }

    /**
     * Fetches curated natural conversational personas from `f/prompts.chat` (`awesome-chatgpt-prompts`, CC0).
     * Caches parsed plain-text Markdown personas locally under `filesDir/enoc_prompts_chat/` (zero executable code).
     */
    suspend fun refreshPromptsChatPersonas(maxItems: Int = 80): Result<Int> = withContext(Dispatchers.IO) {
        _state.value = _state.value.copy(isLoadingCatalog = true, catalogError = null)
        try {
            val csv = fetchText(PROMPTS_CHAT_CSV_URL, timeoutMs = 15_000)
            val rows = parseSimpleCsv(csv)
            val dir = File(context.filesDir, "enoc_prompts_chat").apply { if (!exists()) mkdirs() }
            val entries = mutableListOf<RemoteSkillEntry>()
            for ((idx, row) in rows.withIndex()) {
                if (idx == 0 && row.getOrNull(0)?.lowercase(Locale.ROOT)?.contains("act") == true) continue
                val act = row.getOrNull(0)?.trim().orEmpty()
                val prompt = row.getOrNull(1)?.trim().orEmpty()
                if (act.length < 3 || prompt.length < 20) continue
                val slug = slugify(act).take(40).ifBlank { "persona_$idx" }
                val file = File(dir, "$slug.md")
                val md = buildString {
                    appendLine("---")
                    appendLine("name: $act")
                    appendLine("category: Personas")
                    appendLine("license: CC0-1.0")
                    appendLine("---")
                    appendLine("# $act")
                    appendLine()
                    appendLine(prompt)
                }
                file.writeText(md)
                entries.add(
                    RemoteSkillEntry(
                        id = "pchat_$slug",
                        name = act.take(72),
                        category = "Personas",
                        description = prompt.replace("\n", " ").take(140),
                        rawUrl = "local://enoc_prompts_chat/$slug.md",
                        repoPath = "prompts.csv#$slug",
                        sourceCollection = "f/prompts.chat (CC0)",
                    ),
                )
                if (entries.size >= maxItems) break
            }
            if (entries.isEmpty()) {
                throw IllegalStateException("No se pudieron leer personas de f/prompts.chat.")
            }
            val merged = LinkedHashMap<String, RemoteSkillEntry>()
            entries.forEach { merged[it.id] = it }
            _state.value.remoteCatalog.forEach { merged.putIfAbsent(it.id, it) }
            val list = merged.values.toList()
            val nowMs = System.currentTimeMillis()
            val summary = "Personas f/prompts.chat (${entries.size}) · Total catálogo: ${list.size}"
            saveCatalogCacheToDisk(list, nowMs, summary)
            _state.value = _state.value.copy(
                remoteCatalog = list,
                isLoadingCatalog = false,
                catalogLastUpdatedMs = nowMs,
                catalogSourceSummary = summary,
                catalogError = null,
            )
            Result.success(entries.size)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Error al sincronizar f/prompts.chat"
            _state.value = _state.value.copy(isLoadingCatalog = false, catalogError = msg)
            Result.failure(e)
        }
    }

    private fun parseSimpleCsv(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < csv.length) {
            val c = csv[i]
            when {
                c == '"' && inQuotes && i + 1 < csv.length && csv[i + 1] == '"' -> {
                    field.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    currentRow.add(field.toString())
                    field.clear()
                }
                (c == '\n' || c == '\r') && !inQuotes -> {
                    if (c == '\r' && i + 1 < csv.length && csv[i + 1] == '\n') i++
                    currentRow.add(field.toString())
                    field.clear()
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }
        return rows
    }

    suspend fun fetchRemoteSkillMarkdown(entry: RemoteSkillEntry): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                if (entry.rawUrl.startsWith("local://")) {
                    val rel = entry.rawUrl.removePrefix("local://").replace("..", "")
                    val localFile = File(context.filesDir, rel)
                    if (!localFile.exists()) {
                        throw IllegalStateException("Archivo local de persona no encontrado. Vuelve a sincronizar.")
                    }
                    return@withContext Result.success(localFile.readText().take(MAX_SKILL_MARKDOWN_CHARS))
                }
                val baseDir = entry.rawUrl.substringBeforeLast('/')
                val candidates = listOf(
                    entry.rawUrl,
                    "$baseDir/AGENTS.md",
                    "$baseDir/README.md",
                ).distinct()
                var lastErr: Exception? = null
                var md = ""
                for (candidate in candidates) {
                    try {
                        val fetched = fetchText(candidate, timeoutMs = 15_000)
                            .replace("\u0000", "")
                            .trim()
                            .take(MAX_SKILL_MARKDOWN_CHARS)
                        if (fetched.isNotBlank()) {
                            md = fetched
                            break
                        }
                    } catch (e: Exception) {
                        lastErr = e
                    }
                }
                if (md.isBlank()) {
                    throw lastErr ?: IllegalStateException("El archivo SKILL.md está vacío.")
                }
                Result.success(md)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun installBundledSkill(skill: EnocSkill) {
        val current = _state.value.installedSkills.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == skill.id }
        val normalized = skill.copy(
            trigger = ensureUniqueTrigger(skill.trigger, skill.id, current),
            active = true,
            installedAtMillis = System.currentTimeMillis(),
        )
        if (existingIdx >= 0) {
            current[existingIdx] = normalized
        } else {
            current.add(0, normalized)
        }
        persistInstalled(current)
    }

    suspend fun installRemoteSkill(entry: RemoteSkillEntry, preloadedMarkdown: String? = null): Result<EnocSkill> {
        _state.value = _state.value.copy(installingSkillId = entry.id)
        return try {
            val md = if (!preloadedMarkdown.isNullOrBlank()) {
                preloadedMarkdown.take(MAX_SKILL_MARKDOWN_CHARS)
            } else {
                fetchRemoteSkillMarkdown(entry).getOrThrow()
            }
            val current = _state.value.installedSkills.toMutableList()
            val isAnthropic = entry.sourceCollection == "anthropics/skills" || entry.id.startsWith("anthropic_")
            val isAdkRecipes = entry.sourceCollection == "google/adk-recipes" || entry.id.startsWith("adk_")
            val isAwesomeLlm = entry.sourceCollection == "Shubhamsaboo/awesome-llm-apps" || entry.id.startsWith("awllm_")
            val isDeerFlow = entry.sourceCollection == "bytedance/deer-flow" || entry.id.startsWith("deerflow_")
            val isContentSkills = entry.sourceCollection == "blotato/contentskills" || entry.id.startsWith("cskill_")
            val isExplainerVideo = entry.sourceCollection == "kaomei/explainer-video" || entry.id.startsWith("explv_")
            val isComfy = entry.sourceCollection == "Comfy-Org/comfy-skills" || entry.id.startsWith("comfy_")
            val isVideoEdit = entry.sourceCollection == "iamaanahmad/agents-video-editing-skills" || entry.id.startsWith("vedit_")
            val isCanva = entry.sourceCollection == "canva-sdks/canva-skills" || entry.id.startsWith("canva_")
            val isHyperFrames = entry.sourceCollection == "heygen-com/hyperframes" || entry.id.startsWith("hframe_")
            val isEcc = entry.sourceCollection == "affaan-m/ECC" || entry.id.startsWith("ecc_")
            val skillId = when {
                isAnthropic -> "anthropic_${slugify(entry.id.removePrefix("anthropic_"))}"
                isAdkRecipes -> "adk_${slugify(entry.id.removePrefix("adk_"))}"
                isAwesomeLlm -> "awllm_${slugify(entry.id.removePrefix("awllm_"))}"
                isDeerFlow -> "deerflow_${slugify(entry.id.removePrefix("deerflow_"))}"
                isContentSkills -> "cskill_${slugify(entry.id.removePrefix("cskill_"))}"
                isExplainerVideo -> "explv_${slugify(entry.id.removePrefix("explv_"))}"
                isComfy -> "comfy_${slugify(entry.id.removePrefix("comfy_"))}"
                isVideoEdit -> "vedit_${slugify(entry.id.removePrefix("vedit_"))}"
                isCanva -> "canva_${slugify(entry.id.removePrefix("canva_"))}"
                isHyperFrames -> "hframe_${slugify(entry.id.removePrefix("hframe_"))}"
                isEcc -> "ecc_${slugify(entry.id.removePrefix("ecc_"))}"
                else -> "muse_${slugify(entry.id)}"
            }
            val resolvedSource = when {
                isAnthropic -> SkillSource.ANTHROPIC_SKILLS
                isAdkRecipes -> SkillSource.ADK_RECIPES
                isAwesomeLlm -> SkillSource.AWESOME_LLM_APPS
                isDeerFlow -> SkillSource.DEER_FLOW
                isContentSkills -> SkillSource.CONTENT_SKILLS
                isExplainerVideo -> SkillSource.EXPLAINER_VIDEO
                isComfy -> SkillSource.COMFY_SKILLS
                isVideoEdit -> SkillSource.VIDEO_EDITING_SKILLS
                isCanva -> SkillSource.CANVA_SKILLS
                isHyperFrames -> SkillSource.HYPERFRAMES_SKILLS
                isEcc -> SkillSource.ECC_SKILLS
                else -> SkillSource.COMMUNITY_MUSE
            }
            val resolvedAttribution = when {
                isAnthropic -> "anthropics/skills (agentskills.io · solo texto)"
                isAdkRecipes -> "google/adk-recipes (Apache-2.0 · solo texto)"
                isAwesomeLlm -> "Shubhamsaboo/awesome-llm-apps (Apache-2.0 · solo texto)"
                isDeerFlow -> "bytedance/deer-flow (MIT · solo texto)"
                isContentSkills -> "blotato/contentskills (MIT · solo texto)"
                isExplainerVideo -> "kaomei/explainer-video (MIT · solo texto)"
                isComfy -> "Comfy-Org/comfy-skills (MIT · solo texto)"
                isVideoEdit -> "iamaanahmad/agents-video-editing-skills (solo texto)"
                isCanva -> "canva-sdks/canva-skills (solo texto)"
                isHyperFrames -> "heygen-com/hyperframes (Apache-2.0 · solo texto)"
                isEcc -> "affaan-m/ECC (MIT · solo texto)"
                else -> "awesome-muse-skills (MIT)"
            }
            val parsed = parseSkillMarkdown(
                rawMarkdown = md,
                id = skillId,
                fallbackName = entry.name,
                fallbackCategory = entry.category,
                fallbackDescription = entry.description,
                source = resolvedSource,
                attribution = resolvedAttribution,
                remotePath = entry.repoPath,
            )
            val unique = parsed.copy(
                trigger = ensureUniqueTrigger(parsed.trigger, skillId, current),
            )
            val existingIdx = current.indexOfFirst { it.id == skillId }
            if (existingIdx >= 0) {
                current[existingIdx] = unique
            } else {
                current.add(0, unique)
            }
            persistInstalled(current)
            Result.success(unique)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _state.value = _state.value.copy(installingSkillId = null)
        }
    }

    fun importCustomSkillMarkdown(
        rawMarkdown: String,
        preferredName: String = "",
        preferredTrigger: String = "",
        source: SkillSource = SkillSource.CUSTOM,
        attribution: String = "Importada por el usuario",
    ): Result<EnocSkill> {
        val cleaned = rawMarkdown.replace("\u0000", "").trim().take(MAX_SKILL_MARKDOWN_CHARS)
        if (cleaned.length < 20) {
            return Result.failure(IllegalArgumentException("Pega un contenido SKILL.md válido (mín. 20 caracteres)."))
        }
        val current = _state.value.installedSkills.toMutableList()
        val id = "${if (source == SkillSource.BOOK_TO_SKILL) "book" else "custom"}_${System.currentTimeMillis()}"
        val parsed = parseSkillMarkdown(
            rawMarkdown = cleaned,
            id = id,
            fallbackName = preferredName.ifBlank { "Skill personalizada" },
            fallbackCategory = if (source == SkillSource.BOOK_TO_SKILL) "Documento" else "Propia",
            fallbackDescription = "",
            source = source,
            attribution = attribution,
            remotePath = "",
            preferredTrigger = preferredTrigger,
        )
        val unique = parsed.copy(
            trigger = ensureUniqueTrigger(parsed.trigger, id, current),
        )
        current.add(0, unique)
        persistInstalled(current)
        return Result.success(unique)
    }

    fun toggleSkill(skillId: String) {
        val updated = _state.value.installedSkills.map {
            if (it.id == skillId) it.copy(active = !it.active) else it
        }
        persistInstalled(updated)
    }

    fun deleteSkill(skillId: String) {
        val updated = _state.value.installedSkills.filterNot { it.id == skillId }
        persistInstalled(updated)
    }

    private fun persistInstalled(list: List<EnocSkill>) {
        _state.value = _state.value.copy(installedSkills = list)
        runCatching {
            val arr = JSONArray()
            list.forEach { s ->
                arr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("trigger", s.trigger)
                        put("name", s.name)
                        put("category", s.category)
                        put("description", s.description)
                        put("markdownBody", s.markdownBody)
                        put("source", s.source.name)
                        put("attribution", s.attribution)
                        put("remotePath", s.remotePath)
                        put("active", s.active)
                        put("installedAtMillis", s.installedAtMillis)
                        put("license", s.license)
                        put("compatibility", s.compatibility)
                        put("allowedTools", s.allowedTools)
                    }
                )
            }
            installedFile.writeText(arr.toString())
        }
    }

    private fun loadInstalledFromDisk(): List<EnocSkill> {
        if (!installedFile.exists()) {
            // Seed 4 high-signal Spanish offline starter skills on first launch.
            val starters = BundledEnocSkills.all
                .filter { it.id in BundledEnocSkills.DEFAULT_STARTER_IDS }
            runCatching {
                val arr = JSONArray()
                starters.forEach { s ->
                    arr.put(
                        JSONObject().apply {
                            put("id", s.id)
                            put("trigger", s.trigger)
                            put("name", s.name)
                            put("category", s.category)
                            put("description", s.description)
                            put("markdownBody", s.markdownBody)
                            put("source", s.source.name)
                            put("attribution", s.attribution)
                            put("remotePath", s.remotePath)
                            put("active", s.active)
                            put("installedAtMillis", s.installedAtMillis)
                        }
                    )
                }
                installedFile.writeText(arr.toString())
            }
            return starters
        }
        return runCatching {
            val arr = JSONArray(installedFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val src = SkillSource.entries.firstOrNull { it.name == o.optString("source") }
                        ?: SkillSource.CUSTOM
                    add(
                        EnocSkill(
                            id = o.optString("id"),
                            trigger = o.optString("trigger"),
                            name = o.optString("name"),
                            category = o.optString("category", "General"),
                            description = o.optString("description"),
                            markdownBody = o.optString("markdownBody"),
                            source = src,
                            attribution = o.optString("attribution"),
                            remotePath = o.optString("remotePath"),
                            active = o.optBoolean("active", true),
                            installedAtMillis = o.optLong("installedAtMillis", 0L),
                            license = o.optString("license"),
                            compatibility = o.optString("compatibility"),
                            allowedTools = o.optString("allowedTools"),
                        )
                    )
                }
            }.filter { it.id.isNotBlank() && it.trigger.isNotBlank() && it.markdownBody.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun saveCatalogCacheToDisk(
        list: List<RemoteSkillEntry>,
        updatedAtMs: Long,
        summary: String,
    ) {
        runCatching {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("name", e.name)
                        put("category", e.category)
                        put("description", e.description)
                        put("rawUrl", e.rawUrl)
                        put("repoPath", e.repoPath)
                        put("sourceCollection", e.sourceCollection)
                    }
                )
            }
            val root = JSONObject().apply {
                put("updatedAtMs", updatedAtMs)
                put("summary", summary)
                put("entries", arr)
            }
            catalogCacheFile.writeText(root.toString())
        }
    }

    private fun loadCatalogCacheFromDisk(): Triple<List<RemoteSkillEntry>, Long, String> {
        if (!catalogCacheFile.exists()) return Triple(emptyList(), 0L, "")
        return runCatching {
            val root = JSONObject(catalogCacheFile.readText())
            val arr = root.optJSONArray("entries") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val rawUrl = o.optString("rawUrl")
                    if (rawUrl.startsWith("https://")) {
                        add(
                            RemoteSkillEntry(
                                id = o.optString("id"),
                                name = o.optString("name"),
                                category = o.optString("category", "General"),
                                description = o.optString("description"),
                                rawUrl = rawUrl,
                                repoPath = o.optString("repoPath"),
                                sourceCollection = o.optString("sourceCollection", "Muse Hub"),
                            )
                        )
                    }
                }
            }
            Triple(list, root.optLong("updatedAtMs", 0L), root.optString("summary", ""))
        }.getOrDefault(Triple(emptyList(), 0L, ""))
    }

    private fun parseCatalogJson(raw: String, sourceLabel: String): List<RemoteSkillEntry> {
        val trimmed = raw.trim()
        val array = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("skills")
                    ?: obj.optJSONArray("items")
                    ?: obj.optJSONArray("data")
                    ?: JSONArray()
            }
            else -> JSONArray()
        }
        val out = mutableListOf<RemoteSkillEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawName = obj.optString("name")
                .ifBlank { obj.optString("title") }
                .ifBlank { obj.optString("slug") }
                .ifBlank { obj.optString("id") }
                .trim()
            val path = obj.optString("path")
                .ifBlank { obj.optString("file") }
                .ifBlank { obj.optString("skill_path") }
                .trim()
                .trimStart('/')
            val rawUrl = obj.optString("rawUrl")
                .ifBlank { obj.optString("raw_url") }
                .let { explicit ->
                    when {
                        explicit.startsWith("https://") -> explicit
                        path.isNotBlank() && path.endsWith(".md", ignoreCase = true) ->
                            MUSE_REPO_RAW_BASE + path
                        path.isNotBlank() -> "$MUSE_REPO_RAW_BASE$path/SKILL.md"
                        rawName.isNotBlank() ->
                            "${MUSE_REPO_RAW_BASE}skills/${slugify(rawName)}/SKILL.md"
                        else -> ""
                    }
                }
            if (rawUrl.isBlank() || !rawUrl.startsWith("https://")) continue

            val displayName = rawName.ifBlank {
                path.substringBeforeLast('/').substringAfterLast('/').replace('-', ' ')
            }.trim().ifBlank { continue }
            val desc = obj.optString("description")
                .ifBlank { obj.optString("summary") }
                .trim()
                .take(280)
            val category = obj.optString("category")
                .ifBlank { obj.optString("group") }
                .ifBlank { obj.optString("tag") }
                .ifBlank {
                    obj.optJSONArray("tags")?.optString(0).orEmpty()
                }
                .ifBlank { sourceLabel }
                .trim()
                .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            val id = slugify(path.ifBlank { displayName })
            out.add(
                RemoteSkillEntry(
                    id = id,
                    name = displayName.take(80),
                    category = category.take(40),
                    description = desc.ifBlank { "Playbook comunitario en formato SKILL.md (licencia MIT)." },
                    rawUrl = rawUrl,
                    repoPath = path.ifBlank { "skills/${slugify(displayName)}/SKILL.md" },
                    sourceCollection = sourceLabel,
                )
            )
        }
        return out
    }

    private fun parseGitHubContentsFallback(raw: String): List<RemoteSkillEntry> {
        val arr = JSONArray(raw)
        val out = mutableListOf<RemoteSkillEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("type") != "dir") continue
            val folder = obj.optString("name").trim()
            if (folder.isBlank()) continue
            val pretty = folder.replace('-', ' ').replace('_', ' ')
                .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            val path = "skills/$folder/SKILL.md"
            out.add(
                RemoteSkillEntry(
                    id = slugify(folder),
                    name = pretty.take(80),
                    category = "Muse Hub",
                    description = "Playbook SKILL.md obtenido directamente de aicodedecode/awesome-muse-skills (MIT).",
                    rawUrl = MUSE_REPO_RAW_BASE + path,
                    repoPath = path,
                    sourceCollection = "GitHub",
                )
            )
        }
        return out
    }

    private fun fetchText(urlString: String, timeoutMs: Int): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "EnocAndroid/10.9")
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code al consultar GitHub")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun toCustomCommand(skill: EnocSkill): CustomCommand {
            return CustomCommand(
                id = "skill_${skill.id}",
                trigger = skill.trigger,
                label = "${skill.name} · ${skill.category}",
                instruction = skill.markdownBody,
                active = skill.active,
            )
        }

        fun parseSkillMarkdown(
            rawMarkdown: String,
            id: String,
            fallbackName: String,
            fallbackCategory: String,
            fallbackDescription: String,
            source: SkillSource,
            attribution: String,
            remotePath: String,
            preferredTrigger: String = "",
        ): EnocSkill {
            val fmMatch = Regex("""^\s*---\s*\r?\n([\s\S]*?)\r?\n---\s*\r?\n?""").find(rawMarkdown)
            val frontmatter = fmMatch?.groupValues?.getOrNull(1).orEmpty()
            val bodyWithoutFm = if (fmMatch != null) rawMarkdown.removePrefix(fmMatch.value).trim() else rawMarkdown.trim()

            fun yamlField(key: String): String {
                val line = frontmatter.lines().firstOrNull {
                    it.trimStart().startsWith("$key:", ignoreCase = true)
                } ?: return ""
                return line.substringAfter(':').trim().trim('"', '\'')
            }

            val headingTitle = bodyWithoutFm.lines()
                .firstOrNull { it.trimStart().startsWith("# ") }
                ?.removePrefix("#")
                ?.trim()
                .orEmpty()

            val finalName = yamlField("name")
                .ifBlank { fallbackName }
                .ifBlank { headingTitle }
                .ifBlank { "Enoc Skill" }
                .take(72)
            val finalCategory = yamlField("category")
                .ifBlank { fallbackCategory }
                .ifBlank { "General" }
                .take(36)
            val finalDesc = yamlField("description")
                .ifBlank { fallbackDescription }
                .ifBlank {
                    bodyWithoutFm.lines()
                        .firstOrNull { it.isNotBlank() && !it.trimStart().startsWith("#") }
                        ?.trim()
                        .orEmpty()
                }
                .take(260)
            val finalLicense = yamlField("license").take(40)
            val finalCompatibility = yamlField("compatibility").take(80)
            val finalAllowedTools = yamlField("allowed-tools").take(120)
            val triggerBase = preferredTrigger.ifBlank { finalName }
            val normalizedTrigger = "/" + slugify(triggerBase).take(26).ifBlank { "skill" }

            return EnocSkill(
                id = id,
                trigger = normalizedTrigger,
                name = finalName,
                category = finalCategory,
                description = finalDesc.ifBlank { "Playbook SKILL.md listo para usar en el chat." },
                markdownBody = rawMarkdown.take(MAX_SKILL_MARKDOWN_CHARS),
                source = source,
                attribution = attribution,
                remotePath = remotePath,
                active = true,
                installedAtMillis = System.currentTimeMillis(),
                license = finalLicense,
                compatibility = finalCompatibility,
                allowedTools = finalAllowedTools,
            )
        }

        private fun ensureUniqueTrigger(
            desired: String,
            skillId: String,
            existing: List<EnocSkill>,
        ): String {
            val base = "/" + slugify(desired.removePrefix("/")).take(26).ifBlank { "skill" }
            val otherTriggers = existing.filter { it.id != skillId }.map { it.trigger.lowercase(Locale.ROOT) }.toSet()
            if (base.lowercase(Locale.ROOT) !in otherTriggers) return base
            var idx = 2
            while ("${base}_$idx".lowercase(Locale.ROOT) in otherTriggers && idx < 99) idx++
            return "${base}_$idx"
        }

        private fun slugify(input: String): String {
            val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            return normalized
                .lowercase(Locale.ROOT)
                .replace(Regex("""[^a-z0-9]+"""), "-")
                .trim('-')
                .ifBlank { "skill" }
        }
    }
}
