package com.cuscus.ffmpeggui.settings

import com.cuscus.ffmpeggui.core.tools.AddButtons
import com.cuscus.ffmpeggui.core.tools.FormatMemory
import com.cuscus.ffmpeggui.core.tools.PreviewSize
import com.cuscus.ffmpeggui.core.tools.ToolPins
import android.content.Context
import androidx.datastore.core.DataStore
import com.cuscus.ffmpeggui.core.model.CpuEncoderSpeed
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * The settings, kept with DataStore (Preferences) in the app's own files.
 * [settings] is null until they have been read once (the splash screen waits
 * for it, so that the first frame already has the right colours); [current]
 * is the same with the defaults meanwhile, for code that cannot wait.
 */
class SettingsRepository(context: Context) {

    private val store = context.applicationContext.settingsStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings: StateFlow<AppSettings?> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** The settings now, the defaults until they are read. */
    val current: AppSettings get() = settings.value ?: AppSettings()

    /** Changes the settings with [change]; written in the background. */
    fun update(change: (AppSettings) -> AppSettings) {
        scope.launch {
            store.edit { prefs -> prefs.write(change(prefs.toSettings())) }
        }
    }

    /** Back to the defaults (the welcome, once seen, does not come back by itself). */
    fun reset() {
        scope.launch {
            store.edit { prefs ->
                val onboarded = prefs[ONBOARDED]
                prefs.clear()
                if (onboarded != null) prefs[ONBOARDED] = onboarded
            }
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = this[THEME]?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } } ?: defaults.themeMode,
            dynamicColor = this[DYNAMIC_COLOR] ?: defaults.dynamicColor,
            pureBlack = this[PURE_BLACK] ?: defaults.pureBlack,
            monochrome = this[MONOCHROME] ?: defaults.monochrome,
            haptics = this[HAPTICS] ?: defaults.haptics,
            saveCopies = this[SAVE_COPIES] ?: defaults.saveCopies,
            stickerCopies = this[STICKER_COPIES] ?: defaults.stickerCopies,
            liveUpdates = this[LIVE_UPDATES] ?: defaults.liveUpdates,
            hardwareVideo = this[HARDWARE_VIDEO] ?: defaults.hardwareVideo,
            cpuSpeed = this[CPU_SPEED]?.let { name -> CpuEncoderSpeed.entries.firstOrNull { it.name == name } } ?: defaults.cpuSpeed,
            saveProjects = this[SAVE_PROJECTS] ?: defaults.saveProjects,
            projectsLimit = this[PROJECTS_LIMIT]?.takeIf { it in AppSettings.PROJECTS_LIMITS } ?: defaults.projectsLimit,
            clipWaveforms = this[CLIP_WAVEFORMS] ?: defaults.clipWaveforms,
            audioSpectrum = this[AUDIO_SPECTRUM] ?: defaults.audioSpectrum,
            landscapeLayout = this[LANDSCAPE_LAYOUT]?.let { name -> LandscapeLayout.entries.firstOrNull { it.name == name } } ?: defaults.landscapeLayout,
            onboarded = this[ONBOARDED] ?: defaults.onboarded,
            keepAndroidOpenBanner = this[KEEP_ANDROID_OPEN] ?: defaults.keepAndroidOpenBanner,
            simpleShapes = this[SIMPLE_SHAPES] ?: defaults.simpleShapes,
            pinnedTools = this[PINNED_TOOLS]?.let(ToolPins::decode) ?: defaults.pinnedTools,
            // Never set: the defaults; set to none (an empty line): none.
            addButtons = this[ADD_BUTTONS]?.let(AddButtons::decode) ?: defaults.addButtons,
            addBar = this[ADD_BAR] ?: defaults.addBar,
            previewShare = this[PREVIEW_SHARE]?.let(PreviewSize::clamp) ?: defaults.previewShare,
            recentFormats = FormatMemory.decodeRecent(this[RECENT_FORMATS]),
            soundBitrates = FormatMemory.decodeBitrates(this[SOUND_BITRATES]),
            liftMode = this[LIFT_MODE]?.let { name -> LiftMode.entries.firstOrNull { it.name == name } } ?: defaults.liftMode,
            liftHoleTransparent = this[LIFT_HOLE_TRANSPARENT] ?: defaults.liftHoleTransparent,
            liftHoleColor = this[LIFT_HOLE_COLOR] ?: defaults.liftHoleColor,
            liftHoleOpaque = this[LIFT_HOLE_OPAQUE] ?: defaults.liftHoleOpaque,
        )
    }

    private fun MutablePreferences.write(settings: AppSettings) {
        this[THEME] = settings.themeMode.name
        this[DYNAMIC_COLOR] = settings.dynamicColor
        this[PURE_BLACK] = settings.pureBlack
        this[MONOCHROME] = settings.monochrome
        this[HAPTICS] = settings.haptics
        this[SAVE_COPIES] = settings.saveCopies
        this[STICKER_COPIES] = settings.stickerCopies
        this[LIVE_UPDATES] = settings.liveUpdates
        this[HARDWARE_VIDEO] = settings.hardwareVideo
        this[CPU_SPEED] = settings.cpuSpeed.name
        this[SAVE_PROJECTS] = settings.saveProjects
        this[PROJECTS_LIMIT] = settings.projectsLimit
        this[CLIP_WAVEFORMS] = settings.clipWaveforms
        this[AUDIO_SPECTRUM] = settings.audioSpectrum
        this[LANDSCAPE_LAYOUT] = settings.landscapeLayout.name
        this[ONBOARDED] = settings.onboarded
        this[KEEP_ANDROID_OPEN] = settings.keepAndroidOpenBanner
        this[SIMPLE_SHAPES] = settings.simpleShapes
        this[PINNED_TOOLS] = ToolPins.encode(settings.pinnedTools)
        this[ADD_BUTTONS] = AddButtons.encode(settings.addButtons)
        this[ADD_BAR] = settings.addBar
        this[PREVIEW_SHARE] = PreviewSize.clamp(settings.previewShare)
        this[RECENT_FORMATS] = FormatMemory.encodeRecent(settings.recentFormats)
        this[SOUND_BITRATES] = FormatMemory.encodeBitrates(settings.soundBitrates)
        // The first default (0.45) was written for everyone, set or not: dropped.
        remove(OLD_PREVIEW_SHARE)
        this[LIFT_MODE] = settings.liftMode.name
        this[LIFT_HOLE_TRANSPARENT] = settings.liftHoleTransparent
        this[LIFT_HOLE_COLOR] = settings.liftHoleColor
        this[LIFT_HOLE_OPAQUE] = settings.liftHoleOpaque
    }

    private companion object {
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        val MONOCHROME = booleanPreferencesKey("monochrome")
        val HAPTICS = booleanPreferencesKey("haptics")
        val SAVE_COPIES = booleanPreferencesKey("save_copies")
        val STICKER_COPIES = booleanPreferencesKey("sticker_copies")
        val LIVE_UPDATES = booleanPreferencesKey("live_updates")
        val HARDWARE_VIDEO = booleanPreferencesKey("hardware_video")
        val CPU_SPEED = stringPreferencesKey("cpu_speed")
        val SAVE_PROJECTS = booleanPreferencesKey("save_projects")
        val PROJECTS_LIMIT = intPreferencesKey("projects_limit")
        val CLIP_WAVEFORMS = booleanPreferencesKey("clip_waveforms")
        val AUDIO_SPECTRUM = booleanPreferencesKey("audio_spectrum")
        val LANDSCAPE_LAYOUT = stringPreferencesKey("landscape_layout")
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val KEEP_ANDROID_OPEN = booleanPreferencesKey("keep_android_open_banner")
        val SIMPLE_SHAPES = booleanPreferencesKey("simple_shapes")
        val PINNED_TOOLS = stringPreferencesKey("pinned_tools")
        val ADD_BUTTONS = stringPreferencesKey("add_buttons")
        val ADD_BAR = booleanPreferencesKey("add_bar")
        val PREVIEW_SHARE = floatPreferencesKey("preview_size")
        val RECENT_FORMATS = stringPreferencesKey("recent_formats")
        val SOUND_BITRATES = stringPreferencesKey("sound_bitrates")
        val OLD_PREVIEW_SHARE = floatPreferencesKey("preview_share")
        val LIFT_MODE = stringPreferencesKey("lift_mode")
        val LIFT_HOLE_TRANSPARENT = booleanPreferencesKey("lift_hole_transparent")
        val LIFT_HOLE_COLOR = longPreferencesKey("lift_hole_color")
        val LIFT_HOLE_OPAQUE = longPreferencesKey("lift_hole_opaque")
    }
}
