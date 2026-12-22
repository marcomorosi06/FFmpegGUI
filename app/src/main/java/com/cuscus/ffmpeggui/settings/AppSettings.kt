package com.cuscus.ffmpeggui.settings

import com.cuscus.ffmpeggui.core.model.CpuEncoderSpeed
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.tools.AddButtons
import com.cuscus.ffmpeggui.core.tools.PreviewSize

/** Light, dark, or as the system is. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * How the editors lay themselves out on a screen wider than it is tall: as
 * the window's size suggests (side by side on a phone, the timeline across
 * the bottom on a tablet), or always side by side with the player on the left
 * or on the right of the tools.
 */
enum class LandscapeLayout { AUTO, PLAYER_LEFT, PLAYER_RIGHT }

/**
 * What a long press on a subject does in the photo editor: [COPY] lays a copy
 * of it as a sticker and leaves the photo as it was; [CUT] does the same and
 * leaves a hole where it was (see-through, or a colour); [ERASE] fills that
 * place in with the magic eraser (only while its model is on the phone).
 */
enum class LiftMode { COPY, CUT, ERASE }

/**
 * What the user chose in the settings. The defaults are what a fresh install
 * gets: wallpaper colours, the system's theme, vibration on, a copy of every
 * export in the phone's own folders, Live Updates where Android has them,
 * recent projects kept (only on the phone) so editing can go on later.
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Colours from the wallpaper (Android 12+); off, the teal of the app's icon. */
    val dynamicColor: Boolean = true,
    /**
     * Greys only, for every screen: no colour to take the eye off the work. It
     * takes the place of the wallpaper's colours or the teal while it is on.
     */
    val monochrome: Boolean = false,
    /** Black backgrounds in the dark theme, for OLED screens. */
    val pureBlack: Boolean = false,
    /** Light taps under buttons, sliders and the timeline. */
    val haptics: Boolean = true,
    /** Every finished file also goes to Movies, Music, Pictures or Download (Android 10+). */
    val saveCopies: Boolean = true,
    /**
     * Stickers saved to the app's own gallery also go to Pictures/FFmpegGUI/Stickers,
     * where the phone's gallery finds them. Off: they stay in the app only.
     */
    val stickerCopies: Boolean = false,
    /**
     * MP4 and MKV pictures encoded by the phone's video chip (the processor takes over
     * when it fails). Off until the chip's test in the settings has passed.
     */
    val hardwareVideo: Boolean = false,
    /** How hard x264 works when the processor encodes a video (also after the chip failed). */
    val cpuSpeed: CpuEncoderSpeed = CpuEncoderSpeed.FAST,
    /** The export's notification as a Live Update (Android 16+). */
    val liveUpdates: Boolean = true,
    /** The editor's work is kept as a recent project, in the app's private storage only. */
    val saveProjects: Boolean = true,
    /** How many recent projects are kept; the oldest goes when there are more. */
    val projectsLimit: Int = DEFAULT_PROJECTS_LIMIT,
    /** The video editor's timeline draws each clip's own sound along the bottom of its frames. */
    val clipWaveforms: Boolean = true,
    /** The audio editor shows the spectrum of what plays under its waveform (when there is room). */
    val audioSpectrum: Boolean = true,
    /** Where the player goes when the screen is wider than it is tall. */
    val landscapeLayout: LandscapeLayout = LandscapeLayout.AUTO,
    /** The welcome has been gone through (or skipped to its end): it shows on the first launch only. */
    val onboarded: Boolean = false,
    /**
     * The home's card for Keep Android Open (keepandroidopen.org), the
     * campaign against Google's registration of every Android developer.
     * Closed from the home, it comes back from the settings (Appearance).
     */
    val keepAndroidOpenBanner: Boolean = true,
    /**
     * The plain look (issue #44): circles for every badge, button and picture
     * that would take a MaterialShapes cookie, flower or burst, and the phone's
     * own font for the big titles (issue #43). Off: the app's own look.
     */
    val simpleShapes: Boolean = false,
    /**
     * The tools pinned to the start of the video editor's tool row (issue #46),
     * by key, in their order (see core.tools.ToolPins). Pinned from the row or
     * from "All tools" with a long press.
     */
    val pinnedTools: List<String> = emptyList(),
    /**
     * The "add" buttons above the video editor's tool row (issue #46), by key,
     * in their order (see core.tools.AddButtons); none hides the row of them.
     */
    val addButtons: List<String> = AddButtons.DEFAULT,
    /**
     * The "add" buttons above the tool row (on), or the timeline's own ways to
     * add as before them (off): "+ Text" and the others on its lanes, and the
     * "+" after the clips.
     */
    val addBar: Boolean = true,
    /**
     * How much of the window the video editor's preview may take, a phone held
     * upright (see core.tools.PreviewSize): set with the grip under it.
     */
    val previewShare: Float = PreviewSize.DEFAULT,
    /** The formats chosen last, the last one first (issue #52): offered above the others. */
    val recentFormats: List<OutputFormat> = emptyList(),
    /** The bitrate each sound format was last given, in kbit/s: a new file starts at it. */
    val soundBitrates: Map<OutputFormat, Int> = emptyMap(),
    /** What a long press on a subject does in the photo editor. */
    val liftMode: LiftMode = LiftMode.COPY,
    /** With [LiftMode.CUT]: the hole is see-through; else it is [liftHoleColor]. */
    val liftHoleTransparent: Boolean = true,
    /** The hole's colour when it is not see-through (ARGB). */
    val liftHoleColor: Long = 0xFFFFFFFFL,
    /** What shows in a see-through hole in a file that holds no transparency (JPG...), ARGB. */
    val liftHoleOpaque: Long = 0xFFFFFFFFL,
) {
    companion object {
        const val DEFAULT_PROJECTS_LIMIT = 20

        /** The choices offered for [projectsLimit]. */
        val PROJECTS_LIMITS = listOf(5, 10, 20, 50)
    }
}

/** How much the exports kept in the app take. */
data class ExportsUsage(val files: Int, val bytes: Long)
