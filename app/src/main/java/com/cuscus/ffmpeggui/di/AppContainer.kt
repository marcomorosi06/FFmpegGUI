package com.cuscus.ffmpeggui.di

import android.content.Context
import com.cuscus.ffmpeggui.conversion.ConversionMessages
import com.cuscus.ffmpeggui.export.AndroidExportNotifier
import com.cuscus.ffmpeggui.work.WorkNotifier
import com.cuscus.ffmpeggui.work.WorkReports
import com.cuscus.ffmpeggui.export.ExportNotifier
import com.cuscus.ffmpeggui.export.ExportedFiles
import com.cuscus.ffmpeggui.export.PublicCopies
import com.cuscus.ffmpeggui.projects.ProjectStore
import com.cuscus.ffmpeggui.settings.SettingsRepository
import com.cuscus.ffmpeggui.core.command.CommandBuilder
import com.cuscus.ffmpeggui.core.command.ManualCommandResolver
import com.cuscus.ffmpeggui.core.engine.ConversionEngine
import com.cuscus.ffmpeggui.core.engine.CoverArtist
import com.cuscus.ffmpeggui.core.engine.DrawingRenderer
import com.cuscus.ffmpeggui.core.engine.FfmpegExecutor
import com.cuscus.ffmpeggui.core.engine.LoudnessMeter
import com.cuscus.ffmpeggui.core.engine.MediaProbe
import com.cuscus.ffmpeggui.core.engine.MetadataReader
import com.cuscus.ffmpeggui.core.engine.TextSourceReader
import com.cuscus.ffmpeggui.core.engine.ProgressParser
import com.cuscus.ffmpeggui.core.engine.ScratchStorage
import com.cuscus.ffmpeggui.core.engine.StillMaker
import com.cuscus.ffmpeggui.core.output.OutputPlanner
import com.cuscus.ffmpeggui.media.AndroidCoverArtist
import com.cuscus.ffmpeggui.media.AndroidDrawingRenderer
import com.cuscus.ffmpeggui.media.AndroidImageRecoder
import com.cuscus.ffmpeggui.media.AndroidMediaProbe
import com.cuscus.ffmpeggui.media.AndroidMetadataReader
import com.cuscus.ffmpeggui.media.AndroidPictureTagger
import com.cuscus.ffmpeggui.media.AndroidStillMaker
import com.cuscus.ffmpeggui.media.StillGainMaps
import com.cuscus.ffmpeggui.hdr.AndroidHdrPictureMaker
import com.cuscus.ffmpeggui.media.AppOutputDirectory
import com.cuscus.ffmpeggui.media.CacheJanitor
import com.cuscus.ffmpeggui.media.CacheSourceStager
import com.cuscus.ffmpeggui.media.ContentTextReader
import com.cuscus.ffmpeggui.media.FfmpegKitExecutor
import com.cuscus.ffmpeggui.media.FfmpegLoudnessMeter
import com.cuscus.ffmpeggui.media.HardwareCalibration
import com.cuscus.ffmpeggui.media.SystemFontProvider
import com.cuscus.ffmpeggui.speech.SmartFeatures
import com.cuscus.ffmpeggui.subtitles.SubtitleFonts
import com.cuscus.ffmpeggui.core.command.FontProvider

/**
 * Hand-written dependency graph.
 *
 * This is the one place where interfaces from :core are bound to their Android
 * implementations from :media. Nothing else in the app constructs these
 * objects, and nothing is a global singleton: the container is owned by the
 * Application and passed down explicitly (see ConversionViewModel.Factory).
 */
class AppContainer(
    context: Context,
    /** Whether some screen of the app is visible now. */
    private val isAppVisible: () -> Boolean = { false },
) {

    private val appContext = context.applicationContext

    private val ffmpegExecutor: FfmpegExecutor by lazy { FfmpegKitExecutor() }

    val mediaProbe: MediaProbe by lazy { AndroidMediaProbe(appContext) }

    /** The tags of the opened file. */
    val metadataReader: MetadataReader by lazy { AndroidMetadataReader(appContext) }

    val textReader: TextSourceReader by lazy { ContentTextReader(appContext) }

    /** The command studio's knowledge of FFmpeg, history, favourites and added files. */
    val commandStudio: com.cuscus.ffmpeggui.command.CommandStudioStore by lazy {
        com.cuscus.ffmpeggui.command.CommandStudioStore(appContext, ffmpegExecutor)
    }

    val loudnessMeter: LoudnessMeter by lazy { FfmpegLoudnessMeter(appContext, ffmpegExecutor) }

    /** The video editor's denoise comparison, drawn by FFmpeg with the export's own filter. */
    /** The About page's hidden game: Conway's Life, played by FFmpeg's own life source. */
    val ffmpegLife: com.cuscus.ffmpeggui.media.FfmpegLife by lazy { com.cuscus.ffmpeggui.media.FfmpegLife(appContext, ffmpegExecutor) }

    val denoiseSampler: com.cuscus.ffmpeggui.core.engine.DenoiseSampler by lazy {
        com.cuscus.ffmpeggui.media.FfmpegDenoiseSampler(appContext, ffmpegExecutor)
    }

    /** The sound's denoise heard before and after, written by FFmpeg with the export's own filter. */
    val assPictures: com.cuscus.ffmpeggui.media.FfmpegAssPictures by lazy {
        com.cuscus.ffmpeggui.media.FfmpegAssPictures(appContext, ffmpegExecutor)
    }

    val audioDenoiseSampler: com.cuscus.ffmpeggui.core.engine.AudioDenoiseSampler by lazy {
        com.cuscus.ffmpeggui.media.FfmpegAudioDenoiseSampler(appContext, ffmpegExecutor)
    }

    /** The sound of clips played backwards in the preview, reversed by FFmpeg. */
    val soundReverser: com.cuscus.ffmpeggui.core.engine.SoundReverser by lazy {
        com.cuscus.ffmpeggui.media.FfmpegSoundReverser(appContext, ffmpegExecutor)
    }

    /** The stems of one file laid as tracks, mixed by FFmpeg for the preview (see StemPremix). */
    val stemPremixer: com.cuscus.ffmpeggui.core.engine.StemPremixer by lazy {
        com.cuscus.ffmpeggui.media.FfmpegStemPremixer(appContext, ffmpegExecutor)
    }

    val conversionMessages: ConversionMessages by lazy { ConversionMessages(appContext.resources) }

    private val cacheJanitor: CacheJanitor by lazy { CacheJanitor(appContext) }

    /** Camera recordings, stills and cache clean-up. */
    val scratchStorage: ScratchStorage get() = cacheJanitor

    /** The gain maps of Ultra HDR photos, kept beside their stills (a photo's own HDR look). */
    val stillGainMaps: StillGainMaps by lazy { StillGainMaps(appContext) }

    /** Pictures added as clips and freeze frames. */
    /** Finds the faces to cover in the photo editor (the model inside the app: see faces.FaceModel). */
    val faceEngine: com.cuscus.ffmpeggui.faces.FaceEngine by lazy {
        com.cuscus.ffmpeggui.faces.FaceEngine(appContext, com.cuscus.ffmpeggui.media.FfmpegFrameReader(appContext, ffmpegExecutor))
    }

    val stillMaker: StillMaker by lazy { AndroidStillMaker(appContext, cacheJanitor, stillGainMaps) }
    /** Pictures started from nothing, and the user's own starting points for them. */
    val blankMaker: com.cuscus.ffmpeggui.core.engine.BlankMaker by lazy { com.cuscus.ffmpeggui.media.AndroidBlankMaker(cacheJanitor) }
    val blankPresets: com.cuscus.ffmpeggui.blank.BlankPresetStore by lazy { com.cuscus.ffmpeggui.blank.BlankPresetStore(appContext) }

    /** The user's settings (DataStore). */
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }

    /** The test that finds how the phone's video chip makes correct videos with FFmpeg (run from the settings). */
    val hardwareCalibration: HardwareCalibration by lazy { HardwareCalibration(appContext, ffmpegExecutor) }

    /** The recent projects, kept only in the app's private storage (when the settings allow). */
    val projectStore: ProjectStore by lazy { ProjectStore(appContext) { settingsRepository.current } }

    /** The exports kept in the app's storage: their size, and removing them. */
    val exportedFiles: ExportedFiles by lazy { ExportedFiles { AppOutputDirectory(appContext).outputDirectory() } }

    /** Where exports are written. */
    val outputDirectory: () -> String = { AppOutputDirectory(appContext).outputDirectory() }

    /** Copies of finished exports in the phone's shared folders; the folder, or null. */
    val publicCopies: (String) -> String? = { path -> PublicCopies.save(appContext, java.io.File(path)) }

    /** Copies of the subtitles written beside an export, next to its video's copy (that folder, or null); the folder, or null. */
    val subtitleCopies: (String, String?) -> String? = { path, videoFolder -> PublicCopies.saveSubtitles(appContext, java.io.File(path), videoFolder) }

    /** The export's progress outside the app: a Live Update on Android 16 (when the settings allow), a progress notification before. */
    val exportNotifier: ExportNotifier by lazy {
        AndroidExportNotifier(appContext, isAppVisible) { settingsRepository.current.liveUpdates }
    }

    /** Cover pictures of audio files: chosen by the user, or found in the opened file. */
    val coverArtist: CoverArtist by lazy { AndroidCoverArtist(appContext, cacheJanitor) }

    /** The pictures of shape layers, drawn with the stills (see ShapeRenderer). */
    val shapeRenderer: com.cuscus.ffmpeggui.ShapeRenderer by lazy { com.cuscus.ffmpeggui.ShapeRenderer(cacheJanitor) }

    /** The drawing of a picture, laid over it at export. */
    val drawingRenderer: DrawingRenderer by lazy { AndroidDrawingRenderer(cacheJanitor) }

    /** The fonts captions and subtitles are drawn with, in the export and in the preview. */
    private val fontProvider: FontProvider by lazy { SystemFontProvider(java.io.File(appContext.noBackupFilesDir, "fonts")) }

    /** The subtitles' fonts as the preview draws them (the same files the export uses). */
    val subtitleFonts: SubtitleFonts by lazy { SubtitleFonts(fontProvider) }

    /**
     * Long work other than exports (subtitles being made, a subject cut out, a model
     * imported) outside the app: Live Updates like the exports', and a foreground service.
     */
    val workNotifier: WorkNotifier by lazy {
        WorkNotifier(appContext, isAppVisible) { settingsRepository.current.liveUpdates }
    }

    /** The editors' long work in words, for [workNotifier]. */
    val workReports: WorkReports by lazy { WorkReports(appContext, workNotifier) }

    /** The app's own gallery of stickers (subjects cut out or lifted, saved to be used again). */
    val stickerLibrary: com.cuscus.ffmpeggui.stickers.StickerLibrary by lazy {
        com.cuscus.ffmpeggui.stickers.StickerLibrary(appContext) { settingsRepository.current.stickerCopies }
    }

    /** The AI marks of the pictures opened in the app (what is exported from them says so too). */
    val aiMarks: com.cuscus.ffmpeggui.provenance.AiMarksLookup by lazy { com.cuscus.ffmpeggui.provenance.AiMarksLookup(appContext) }

    /** The speech model and what runs it: subtitles made from what is said (the settings' smart features). */
    val smartFeatures: SmartFeatures by lazy { SmartFeatures(appContext, ffmpegExecutor, workNotifier) }

    val commandBuilder: CommandBuilder by lazy { CommandBuilder(fontProvider) }

    /** The captions FFmpeg cannot draw, as pictures for the export. */
    val captionPictures: com.cuscus.ffmpeggui.conversion.CaptionPictures by lazy {
        com.cuscus.ffmpeggui.conversion.CaptionPictures(commandBuilder, subtitleFonts, cacheJanitor)
    }

    /** Finds the fonts of the captions, and makes the bold ones the phone lacks, before an editor asks for them. Not on the main thread. */
    fun warmFonts() {
        for (font in com.cuscus.ffmpeggui.core.model.TextFont.entries) for (bold in listOf(true, false)) fontProvider.fontPath(font, bold)
    }

    /** The system's monospaced font measured for text art, the same for the editor and the export. */
    val glyphAtlas: com.cuscus.ffmpeggui.core.engine.GlyphAtlasSource by lazy { com.cuscus.ffmpeggui.media.AndroidGlyphAtlas() }

    val conversionEngine: ConversionEngine by lazy { engineInto(AppOutputDirectory(appContext)) }

    /**
     * What editors stacked on one another apply (see core.stack): rendered by
     * an engine of its own into the cache, never among the exports.
     */
    val nestedRenderer: com.cuscus.ffmpeggui.core.stack.NestedRenderer by lazy {
        com.cuscus.ffmpeggui.media.FfmpegNestedRenderer(
            appContext,
            engineInto(com.cuscus.ffmpeggui.media.FfmpegNestedRenderer.workDirectoryOf(appContext)),
            ffmpegExecutor,
            cacheJanitor,
        )
    }

    /** The conversion engine writing its results into [outputDirectory]. */
    private fun engineInto(outputDirectory: com.cuscus.ffmpeggui.core.engine.OutputDirectoryProvider): ConversionEngine =
        ConversionEngine(
            commandBuilder = commandBuilder,
            manualResolver = ManualCommandResolver(),
            outputPlanner = OutputPlanner(),
            progressParser = ProgressParser(),
            executor = ffmpegExecutor,
            stager = CacheSourceStager(appContext),
            outputDirectory = outputDirectory,
            imageRecoder = AndroidImageRecoder(),
            pictureTagger = AndroidPictureTagger(),
            fonts = fontProvider,
            hdrMaker = AndroidHdrPictureMaker(stillGainMaps),
            glyphs = glyphAtlas,
            colours = com.cuscus.ffmpeggui.media.FfmpegColourProbe(),
            // A dub's export gets AudioSeal's mark on its whole sound (the models load only then).
            soundSealer = object : com.cuscus.ffmpeggui.core.provenance.SoundSeal.SoundSealer {
                override suspend fun seal(input: java.io.File, output: java.io.File, onProgress: (Float) -> Unit) =
                    com.cuscus.ffmpeggui.marking.SoundSealer(smartFeatures.marker).seal(input, output, onProgress)
            },
        )
}
