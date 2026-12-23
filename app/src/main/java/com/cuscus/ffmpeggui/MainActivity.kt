package com.cuscus.ffmpeggui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.animation.AccelerateInterpolator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.cuscus.ffmpeggui.ui.theme.LocalSystemBars
import com.cuscus.ffmpeggui.ui.theme.background
import com.cuscus.ffmpeggui.ui.theme.rememberSystemBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import com.cuscus.ffmpeggui.ui.adaptive.ProvideWindowLayout
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import com.cuscus.ffmpeggui.hdr.LocalStillGainMaps
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import android.net.Uri
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cuscus.ffmpeggui.core.tools.FormatMemory
import com.cuscus.ffmpeggui.core.subtitles.SubtitleTexts
import com.cuscus.ffmpeggui.core.model.FrameExtractionMode
import com.cuscus.ffmpeggui.conversion.ConversionViewModel
import com.cuscus.ffmpeggui.conversion.CutoutStatus
import com.cuscus.ffmpeggui.preview.soundWordsKey
import com.cuscus.ffmpeggui.speech.SpeechModelStore
import com.cuscus.ffmpeggui.onboarding.WelcomeScreen
import com.cuscus.ffmpeggui.translate.SubtitleTranslationUi
import com.cuscus.ffmpeggui.translate.TranslationFeatureUi
import com.cuscus.ffmpeggui.settings.AboutScreen
import com.cuscus.ffmpeggui.svgedit.SvgDrawingStore
import com.cuscus.ffmpeggui.svgedit.SvgEditorScreen
import com.cuscus.ffmpeggui.svgedit.SvgEditorViewModel
import com.cuscus.ffmpeggui.settings.AppSettings
import com.cuscus.ffmpeggui.settings.ExportsUsage
import com.cuscus.ffmpeggui.settings.SettingsCategory
import com.cuscus.ffmpeggui.settings.SettingsCategoryScreen
import com.cuscus.ffmpeggui.settings.SettingsScreen
import com.cuscus.ffmpeggui.settings.SmartFeaturesUi
import com.cuscus.ffmpeggui.conversion.SpeechStatus
import com.cuscus.ffmpeggui.conversion.VoiceStatus
import com.cuscus.ffmpeggui.conversion.DubStatus
import com.cuscus.ffmpeggui.settings.VoiceFeatureUi
import com.cuscus.ffmpeggui.settings.DubFeatureUi
import com.cuscus.ffmpeggui.dub.DubEditing
import com.cuscus.ffmpeggui.settings.CutoutFeatureUi
import com.cuscus.ffmpeggui.settings.RefineFeatureUi
import com.cuscus.ffmpeggui.ui.theme.AppIcon
import com.cuscus.ffmpeggui.ui.theme.FFmpegGUITheme
import com.cuscus.ffmpeggui.ui.theme.LocalAppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The splash screen's timing and hand-over come from WiFi Audio Streaming for Android
// (https://github.com/marcomorosi06/WiFiAudioStreaming-Android), by the same author, EUPL-1.2.
private const val SPLASH_CHOREOGRAPHY_MS = 900L
private const val SPLASH_HANDOFF_MS = 160L

/** Wait before the custom format's studio opens: longer than the command preview's own delay. */
private const val CUSTOM_STUDIO_DELAY_MS = 300L

class MainActivity : ComponentActivity() {
    override fun onStop() {
        super.onStop()
        // The launcher icon follows the colours setting once the app is out of sight:
        // some launchers redraw the entry when it changes.
        val settings = (application as FfmpegGuiApp).container.settingsRepository.settings.value
        if (settings != null && !isChangingConfigurations) AppIcon.sync(this, settings.dynamicColor)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        val splashStartedAt = SystemClock.uptimeMillis()
        val container = (application as FfmpegGuiApp).container
        val settingsRepository = container.settingsRepository
        val projectStore = container.projectStore
        splash.setKeepOnScreenCondition {
            settingsRepository.settings.value == null ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SystemClock.uptimeMillis() - splashStartedAt < SPLASH_CHOREOGRAPHY_MS)
        }
        splash.setOnExitAnimationListener { provider ->
            val finish = { runCatching { provider.remove() }.let { } }
            val root = runCatching { provider.view }.getOrNull()
            if (root == null) {
                finish()
            } else {
                runCatching {
                    ObjectAnimator.ofFloat(root, View.ALPHA, 1f, 0f).apply {
                        duration = SPLASH_HANDOFF_MS
                        interpolator = AccelerateInterpolator(1.6f)
                        addListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) = finish()
                            override fun onAnimationCancel(animation: Animator) = finish()
                        })
                        start()
                    }
                }.onFailure { finish() }
            }
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        @Suppress("DEPRECATION")
        val versionName = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()

        com.cuscus.ffmpeggui.debug.DebugBench.init(this)
        setContent {
            val storedSettings by settingsRepository.settings.collectAsState()
            val appSettings = storedSettings ?: AppSettings()
            val loaded = storedSettings != null
            LaunchedEffect(loaded, appSettings.dynamicColor) {
                if (loaded) AppIcon.update(appSettings.dynamicColor)
                if (loaded && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    getSplashScreen().setSplashScreenTheme(
                        if (appSettings.dynamicColor) R.style.Theme_FFmpegGUI_Splash else R.style.Theme_FFmpegGUI_Splash_Teal,
                    )
                }
            }
            FFmpegGUITheme(settings = appSettings) {
                // Vibration off: every haptic of the app does nothing. The setting is read when a
                // haptic is played, not when the screen was made: a gesture handler or an effect
                // that keeps the feedback it started with (the welcome's pages, the timeline)
                // goes quiet as soon as the switch is turned off, and speaks as soon as it is on.
                val platformHaptics = LocalHapticFeedback.current
                val hapticsOn = rememberUpdatedState(appSettings.haptics)
                val haptics = remember(platformHaptics) { SettingsHaptics(platformHaptics) { hapticsOn.value } }
                // Behind the status bar and the navigation bar: the background of the screen shown.
                val systemBars = rememberSystemBars()
                CompositionLocalProvider(
                    LocalHapticFeedback provides haptics,
                    LocalAppSettings provides appSettings,
                    LocalExportFonts provides container.subtitleFonts,
                    LocalSystemBars provides systemBars,
                    LocalStillGainMaps provides container.stillGainMaps,
                    LocalDenoiseSampler provides container.denoiseSampler,
                    LocalAssPictures provides container.assPictures,
                    LocalAudioDenoiseSampler provides container.audioDenoiseSampler,
                ) {
                // The window as the screens get it (inside the system bars and a camera's
                // notch at the side), measured once for all of them (see WindowLayout).
                ProvideWindowLayout(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(systemBars.background(MaterialTheme.colorScheme.background))
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    // Nothing until the settings are read (the splash screen is up meanwhile):
                    // whether the welcome shows first depends on them.
                    if (!loaded) return@Surface
                    val navController = rememberNavController()
                    val vm: ConversionViewModel = viewModel(factory = ConversionViewModel.Factory)
                    // The SVG editor's drawing, kept with the activity (opened from home, edited on its screen).
                    val svgEditor: SvgEditorViewModel = viewModel()
                    val svgBlankName = stringResource(R.string.svg_blank_name)
                    // The SVG editor's drawings, shown with the recent projects.
                    val drawingStore = remember { SvgDrawingStore.get(this@MainActivity) }
                    val drawingCards by drawingStore.cards.collectAsState()
                    svgEditor.keepDrawings = appSettings.saveProjects

                    // Top-level state
                    val inputUri by vm.inputUri.collectAsState()
                    val inputFileName by vm.inputFileName.collectAsState()
                    val mediaInfo by vm.mediaInfo.collectAsState()
                    val selectedFormat by vm.selectedFormat.collectAsState()
                    val conversionState by vm.conversionState.collectAsState()
                    val commandPreview by vm.commandPreview.collectAsState()
                    val exportSource by vm.exportSource.collectAsState()
                    val canUndo by vm.canUndo.collectAsState()
                    val canRedo by vm.canRedo.collectAsState()

                    // All editing settings in one flow
                    val s by vm.settings.collectAsState()

                    // The recent projects (kept only on this phone, see ProjectStore).
                    val projectCards by projectStore.cards.collectAsState()
                    // Starting from nothing: the user's own blanks, and where a blank is made.
                    val blankPresets by container.blankPresets.presets.collectAsState()
                    val blankScope = rememberCoroutineScope()
                    val blankFailed = stringResource(R.string.blank_failed)
                    val blankDefault = stringResource(R.string.blank_default_name)
                    val openFailed = stringResource(R.string.projects_open_failed)

                    // A file shared from another app may go into a project already under way
                    // (see IntakeProjects): the file, the project whose ways are being asked,
                    // the one it is going into, and the one a frame of it is chosen for.
                    var sharedFile by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Uri?>(null) }
                    var intakeAsking by remember { mutableStateOf<String?>(null) }
                    var intakeAdding by remember { mutableStateOf<String?>(null) }
                    var intakeFrameFor by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
                    val intakeFailed = stringResource(R.string.intake_failed, "%s")
                    val addShared: (com.cuscus.ffmpeggui.projects.ProjectCard, com.cuscus.ffmpeggui.core.project.IntoProject, Long) -> Unit = { project, way, frameMs ->
                        val shared = sharedFile
                        if (shared != null && intakeAdding == null) {
                            intakeAdding = project.name
                            vm.addToProject(
                                project.id,
                                PickedFile(shared, inputFileName),
                                way,
                                frameMs,
                                onAdded = {
                                    intakeAdding = null
                                    // As if the project had been opened from the home screen: back goes to its formats.
                                    navController.navigate(Screen.Config.route) { popUpTo(Screen.FormatPicker.route) }
                                },
                                onFailed = {
                                    intakeAdding = null
                                    android.widget.Toast.makeText(this@MainActivity, intakeFailed.replace("%s", project.name), android.widget.Toast.LENGTH_SHORT).show()
                                    projectStore.refresh()
                                },
                            )
                        }
                    }
                    val chooseIntakeWay: (com.cuscus.ffmpeggui.projects.ProjectCard, com.cuscus.ffmpeggui.core.project.IntoProject) -> Unit = { project, way ->
                        if (way == com.cuscus.ffmpeggui.core.project.IntoProject.FRAME_OVERLAY) {
                            // A video over a picture: its frame is chosen first.
                            intakeFrameFor = project.id
                            navController.navigate(Screen.IntakeFrame.route)
                        } else {
                            addShared(project, way, 0L)
                        }
                    }
                    // Back in front (resumed, or touched again beside another window): a project another
                    // window took meanwhile opens again from what it saved.
                    val reclaim = {
                        vm.reclaimProject(onGone = {
                            android.widget.Toast.makeText(this@MainActivity, openFailed, android.widget.Toast.LENGTH_SHORT).show()
                            navController.popBackStack(Screen.Home.route, inclusive = false)
                        })
                    }
                    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                        reclaim()
                        onPauseOrDispose { }
                    }
                    val windowFocused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
                    LaunchedEffect(windowFocused) { if (windowFocused) reclaim() }
                    val duplicateName = stringResource(R.string.projects_copy_name, "%s")

                    // An export shows its progress in a notification: before every export, while
                    // notifications are not allowed, they are asked for first (Android's question, or
                    // the way to its settings once it no longer asks); the export starts after the answer.
                    val notificationsFirst = com.cuscus.ffmpeggui.export.rememberNotificationsFirst()
                    // [adjust] changes what this one export makes, not the project.
                    val startExportOf: ((ConversionSettings) -> ConversionSettings) -> Unit = { adjust ->
                        notificationsFirst {
                            vm.startConversion(adjust)
                            navController.navigate(Screen.Processing.route)
                        }
                    }
                    val startExport: () -> Unit = { startExportOf { it } }

                    // Data the live preview needs beyond the settings themselves
                    val subtitleCues by vm.subtitleCues.collectAsState()
                    val subtitleFileStyled by vm.subtitleFileStyled.collectAsState()
                    val subtitleScript by vm.subtitleScript.collectAsState()
                    // Subtitles made from what is said: where the run is, the words it found so far.
                    val speech by vm.speech.collectAsState()
                    val liveWords by vm.liveWords.collectAsState()
                    val translation by vm.translation.collectAsState()
                    val translationModels by container.smartFeatures.translationStore.models.collectAsState()
                    val speechModel by container.smartFeatures.speechState.collectAsState()
                    // The subject cut-out of the key panels: its model, and where cutting a picture out is.
                    val cutoutModel by container.smartFeatures.cutoutState.collectAsState()
                    val cutout by vm.cutout.collectAsState()
                    val refineModel by container.smartFeatures.refineState.collectAsState()
                    val subjectCut = SubjectCut(
                        ready = cutoutModel is SpeechModelStore.State.Ready,
                        refine = container.smartFeatures.refineEngine.takeIf { refineModel is SpeechModelStore.State.Ready },
                        status = cutout,
                        onCut = vm::cutOutSubject,
                        onStop = vm::stopCutout,
                        onOpenSmartFeatures = { com.cuscus.ffmpeggui.settings.SmartPageRequest.next = com.cuscus.ffmpeggui.settings.SmartPage.CUTOUT; navController.navigate(Screen.settingsCategory(SettingsCategory.SMART)) },
                    )
                    // The magic eraser: its two models, the one chosen and the run.
                    val eraseVariant by container.smartFeatures.eraseVariant.collectAsState()
                    val eraseFast by container.smartFeatures.eraseStores.getValue(com.cuscus.ffmpeggui.erase.EraseVariant.FAST).state.collectAsState()
                    val erasePrecise by container.smartFeatures.eraseStores.getValue(com.cuscus.ffmpeggui.erase.EraseVariant.PRECISE).state.collectAsState()
                    val eraseStatus by vm.erase.collectAsState()
                    // The long press that erases behind a subject needs a magic eraser's model: once
                    // none is on the phone any more (deleted, or failed its check), it copies again.
                    val eraseGone = eraseFast !is SpeechModelStore.State.Ready && erasePrecise !is SpeechModelStore.State.Ready &&
                        eraseFast !is SpeechModelStore.State.Importing && erasePrecise !is SpeechModelStore.State.Importing
                    LaunchedEffect(eraseGone, appSettings.liftMode) {
                        if (eraseGone && appSettings.liftMode == com.cuscus.ffmpeggui.settings.LiftMode.ERASE) {
                            settingsRepository.update { it.copy(liftMode = com.cuscus.ffmpeggui.settings.LiftMode.COPY) }
                        }
                    }
                    val magicErase = com.cuscus.ffmpeggui.erase.MagicEraseUi(
                        variant = eraseVariant,
                        ready = mapOf(
                            com.cuscus.ffmpeggui.erase.EraseVariant.FAST to (eraseFast is SpeechModelStore.State.Ready),
                            com.cuscus.ffmpeggui.erase.EraseVariant.PRECISE to (erasePrecise is SpeechModelStore.State.Ready),
                        ),
                        onChoose = container.smartFeatures::chooseErase,
                        status = eraseStatus,
                        refine = container.smartFeatures.refineEngine.takeIf { refineModel is SpeechModelStore.State.Ready },
                        onErase = vm::magicErase,
                        onStop = vm::stopErase,
                        onDismiss = vm::dismissErase,
                        onOpenSmartFeatures = { com.cuscus.ffmpeggui.settings.SmartPageRequest.next = com.cuscus.ffmpeggui.settings.SmartPage.ERASE; navController.navigate(Screen.settingsCategory(SettingsCategory.SMART)) },
                    )
                    // The voice set apart from the rest of the sound: its model, the run, the files done.
                    val voiceModel by container.smartFeatures.voiceState.collectAsState()
                    val voiceStatus by vm.voice.collectAsState()
                    val voiceStems by vm.voiceStems.collectAsState()
                    val stemTracks by vm.stemTracks.collectAsState()
                    val songSplits by vm.songSplits.collectAsState()
                    val instrumentsModel by container.smartFeatures.instrumentsState.collectAsState()
                    // Dubbing in the subtitles' language: its model and the run.
                    val dubModel by container.smartFeatures.dubState.collectAsState()
                    val dubStatus by vm.dub.collectAsState()
                    val autoDubStatus by vm.autoDub.collectAsState()
                    val piperVoices by container.smartFeatures.piperStore.voices.collectAsState()
                    val dubSpeakers = remember(dubModel, piperVoices) {
                        com.cuscus.ffmpeggui.dub.DubSpeaker.all(dubModel is SpeechModelStore.State.Ready, piperVoices)
                    }
                    val reversedSoundFiles by vm.reversedSounds.collectAsState()
                    val reversingProgress by vm.reversing.collectAsState()
                    val stemPremixFiles by vm.stemPremixes.collectAsState()
                    val stemRejoining by vm.stemRejoining.collectAsState()
                    val voiceEditing = VoiceEditing(
                        modelReady = voiceModel is SpeechModelStore.State.Ready,
                        status = voiceStatus,
                        stems = voiceStems,
                        instrumentsReady = instrumentsModel is SpeechModelStore.State.Ready,
                        tracks = stemTracks,
                        onPlaceTracks = vm::placeStemTracks,
                        soundOnly = remember(s.sources) { s.sources.filter { it.info?.isVideo == false }.map { it.id }.toSet() },
                        songSplits = songSplits,
                        onSeparate = vm::separateVoice,
                        onStop = vm::stopVoiceSeparation,
                        onDismissProblem = vm::dismissVoiceProblem,
                        onLevels = vm::setVoiceLevels,
                        onOpenSmartFeatures = { com.cuscus.ffmpeggui.settings.SmartPageRequest.next = com.cuscus.ffmpeggui.settings.SmartPage.VOICE; navController.navigate(Screen.settingsCategory(SettingsCategory.SMART)) },
                        premixes = stemPremixFiles,
                        onPremixesNeeded = vm::wantStemPremixes,
                        laid = remember(s.audioClips, s.timeline) { laidStems(s.audioClips, s.timeline.clips.map { it.id }.toSet()) },
                        rejoining = stemRejoining,
                        onRejoin = vm::rejoinStems,
                    )

                    LaunchedEffect(Unit) {
                        // Only on a fresh launch: after a configuration change the view
                        // model already holds the file and the user's edits.
                        if (savedInstanceState == null) {
                            openedFile(intent, packageName)?.let { uri ->
                                sharedFile = uri
                                vm.setInputUri(uri)
                                navController.navigate(Screen.FormatPicker.route)
                            }
                        }
                    }

                    // The welcome on the very first launch; a file opened from another app goes first.
                    val startRoute = remember {
                        val opening = savedInstanceState == null && openedFile(intent, packageName) != null
                        if (appSettings.onboarded || opening) Screen.Home.route else Screen.Welcome.route
                    }

                    val studioStore = container.commandStudio
                    val studioCatalog by studioStore.catalog.collectAsState()
                    val studioReading by studioStore.reading.collectAsState()
                    val studioTopics by studioStore.topics.collectAsState()
                    val studioHistory by studioStore.history.collectAsState()
                    val studioFavourites by studioStore.favourites.collectAsState()
                    val commandAliases by vm.commandAliases.collectAsState()
                    val studioScope = rememberCoroutineScope()
                    val commandStudio = com.cuscus.ffmpeggui.command.CommandStudioUi(
                        catalog = studioCatalog,
                        reading = studioReading,
                        topics = studioTopics,
                        aliases = commandAliases,
                        files = s.commandFiles,
                        history = studioHistory,
                        favourites = studioFavourites,
                        onNeedCatalog = studioStore::ensureCatalog,
                        onRequestHelp = studioStore::requestHelp,
                        onAddFiles = { uris ->
                            studioScope.launch {
                                val taken = commandAliases.map { it.alias }.toMutableSet()
                                uris.forEach { uri ->
                                    studioStore.importFile(uri, taken)?.let { file ->
                                        taken += file.alias
                                        vm.addCommandFile(file)
                                    }
                                }
                            }
                        },
                        onRenameFile = vm::renameCommandFile,
                        onRemoveFile = vm::removeCommandFile,
                        onRemember = studioStore::remember,
                        onForget = studioStore::forget,
                        onFavourite = studioStore::setFavourite,
                    )

                    // The sticker gallery (StickerLibrary): what the editors save and lay again.
                    val savedStickers by container.stickerLibrary.stickers.collectAsState()
                    val stickerScope = rememberCoroutineScope()
                    val stickerHaptics = LocalHapticFeedback.current
                    val stickerContext = androidx.compose.ui.platform.LocalContext.current
                    val stickerShelf = com.cuscus.ffmpeggui.stickers.StickerShelf(
                        stickers = savedStickers,
                        // Saved: a confirming haptic, nothing on screen (the sheet shows it next
                        // time). Not saved: a short message says why.
                        onSave = { uri, key, matrix ->
                            stickerScope.launch {
                                val problem = try {
                                    // Already there: nothing is written again (see StickerLibrary.savedAs).
                                    container.stickerLibrary.save(uri, key, matrix)
                                    null
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: com.cuscus.ffmpeggui.stickers.StickerLibrary.NothingToSave) {
                                    R.string.stickers_save_empty
                                } catch (e: Exception) {
                                    android.util.Log.w("Stickers", "Could not save the sticker", e)
                                    R.string.stickers_save_failed
                                }
                                if (problem == null) {
                                    stickerHaptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm)
                                } else {
                                    stickerHaptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Reject)
                                    android.widget.Toast.makeText(stickerContext, problem, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onDelete = { id ->
                            stickerHaptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOff)
                            container.stickerLibrary.delete(id)
                        },
                        savedAs = { uri, key, matrix -> container.stickerLibrary.savedAs(uri, key, matrix) },
                    )

                    // Old models deleted from the phone (RetiredModels): said once, with a way to the new ones.
                    val retiredModels by container.smartFeatures.retiredModels.collectAsState()
                    com.cuscus.ffmpeggui.cutout.RetiredModelsDialog(
                        removed = retiredModels,
                        onSetUp = { area ->
                            container.smartFeatures.acknowledgeRetiredModels()
                            com.cuscus.ffmpeggui.settings.SmartPageRequest.next = when (area) {
                                com.cuscus.ffmpeggui.cutout.RetiredModels.Area.SPEECH -> com.cuscus.ffmpeggui.settings.SmartPage.SPEECH
                                com.cuscus.ffmpeggui.cutout.RetiredModels.Area.CUTOUT -> com.cuscus.ffmpeggui.settings.SmartPage.CUTOUT
                                com.cuscus.ffmpeggui.cutout.RetiredModels.Area.VOICE -> com.cuscus.ffmpeggui.settings.SmartPage.VOICE
                            }
                            navController.navigate(Screen.settingsCategory(SettingsCategory.SMART))
                        },
                        onDismiss = container.smartFeatures::acknowledgeRetiredModels,
                    )

                    // Dub and eraser models deleted for want of the AI marks (MarkingSweep): said once, with the way to the marks.
                    val clearedForMarks by container.smartFeatures.clearedForMarks.collectAsState()
                    com.cuscus.ffmpeggui.marking.ModelsClearedDialog(
                        removed = clearedForMarks,
                        onSetUp = {
                            container.smartFeatures.acknowledgeClearedForMarks()
                            com.cuscus.ffmpeggui.settings.SmartPageRequest.next = com.cuscus.ffmpeggui.settings.SmartPage.MARKS
                            navController.navigate(Screen.settingsCategory(SettingsCategory.SMART))
                        },
                        onDismiss = container.smartFeatures::acknowledgeClearedForMarks,
                    )
                    // A dub or eraser model to be imported before the AI marks (MarkingGate): why they come first.
                    val markRefusals by com.cuscus.ffmpeggui.marking.MarkingGate.refusals.collectAsState()
                    var answeredRefusals by remember { mutableStateOf(markRefusals) }
                    if (markRefusals > answeredRefusals) {
                        com.cuscus.ffmpeggui.marking.MarkersFirstDialog(
                            onSetUp = {
                                answeredRefusals = markRefusals
                                com.cuscus.ffmpeggui.settings.SmartPageRequest.next = com.cuscus.ffmpeggui.settings.SmartPage.MARKS
                                navController.navigate(Screen.settingsCategory(SettingsCategory.SMART))
                            },
                            onDismiss = { answeredRefusals = markRefusals },
                        )
                    }

                    // The file the AI check reads (picked from the home, or again on its screen).
                    var aiCheckUri by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Uri?>(null) }
                    CompositionLocalProvider(
                        com.cuscus.ffmpeggui.stickers.LocalStickerShelf provides stickerShelf,
                        LocalSubjectCut provides subjectCut,
                        com.cuscus.ffmpeggui.erase.LocalMagicErase provides magicErase,
                        com.cuscus.ffmpeggui.faces.LocalFaceEngine provides container.faceEngine,
                        com.cuscus.ffmpeggui.command.LocalCommandStudio provides commandStudio,
                    ) {
                    NavHost(
                        navController = navController,
                        startDestination = startRoute,
                    ) {
                        composable(Screen.Welcome.route) {
                            val calibration by container.hardwareCalibration.state.collectAsState()
                            WelcomeScreen(
                                settings = appSettings,
                                onChange = settingsRepository::update,
                                calibration = calibration,
                                // Not while an export uses FFmpeg and the chip.
                                canCalibrate = conversionState !is ConversionState.Processing,
                                onCalibrate = container.hardwareCalibration::start,
                                onStopCalibration = container.hardwareCalibration::stop,
                                speechReady = speechModel is SpeechModelStore.State.Ready,
                                cutoutReady = cutoutModel is SpeechModelStore.State.Ready,
                                projects = projectCards.orEmpty(),
                                onDeleteAllProjects = projectStore::deleteAll,
                                onKeepProjects = projectStore::keepAtMost,
                                onFinish = { openSmart ->
                                    settingsRepository.update { it.copy(onboarded = true) }
                                    // Home becomes the bottom of the stack: back from it leaves the app.
                                    navController.navigate(Screen.Home.route) {
                                        popUpTo(navController.graph.id) { inclusive = true }
                                    }
                                    if (openSmart) navController.navigate(Screen.settingsCategory(SettingsCategory.SMART))
                                },
                            )
                        }

                        composable(Screen.Home.route) {
                            // Back home: a file of a project may have gone meanwhile.
                            LaunchedEffect(Unit) { projectStore.refresh() }
                            // The compressor and the AI check open on a file already picked.
                            val compressPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                                if (uri != null) {
                                    vm.setInputUri(uri)
                                    navController.navigate(Screen.Compress.route)
                                }
                            }
                            val aiCheckPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                                if (uri != null) {
                                    aiCheckUri = uri
                                    navController.navigate(Screen.AiCheck.route)
                                }
                            }
                            HomeScreen(
                                onFileSelected = { uri ->
                                    vm.setInputUri(uri)
                                    navController.navigate(Screen.FormatPicker.route)
                                },
                                onNewRecording = vm::newRecordingUri,
                                onRecordingDiscarded = vm::discardRecording,
                                onOpenSettings = { navController.navigate(Screen.Settings.route) },
                                showKeepAndroidOpen = appSettings.keepAndroidOpenBanner,
                                onCloseKeepAndroidOpen = { settingsRepository.update { it.copy(keepAndroidOpenBanner = false) } },
                                projects = if (appSettings.saveProjects) (projectCards.orEmpty() + drawingCards).sortedByDescending { it.editedAtMs } else emptyList(),
                                onOpenProject = { project ->
                                    if (project.drawing) {
                                        svgEditor.openDrawing(project.id)
                                        navController.navigate(Screen.SvgEditor.route)
                                        return@HomeScreen
                                    }
                                    vm.openProject(
                                        project.id,
                                        onOpened = {
                                            // As if the format had just been picked: back goes to the formats.
                                            navController.navigate(Screen.FormatPicker.route)
                                            // A custom project is a command: it opens in the studio, not in the editor.
                                            if (vm.selectedFormat.value == com.cuscus.ffmpeggui.core.model.OutputFormat.CUSTOM) {
                                                navController.navigate(Screen.CustomCommand.route)
                                            } else {
                                                navController.navigate(Screen.Config.route)
                                            }
                                        },
                                        onFailed = {
                                            android.widget.Toast.makeText(this@MainActivity, openFailed, android.widget.Toast.LENGTH_SHORT).show()
                                            projectStore.refresh()
                                        },
                                    )
                                },
                                onDuplicateProject = { project ->
                                    if (project.drawing) {
                                        drawingStore.duplicate(project.id) { duplicateName.replace("%s", it) }
                                    } else {
                                        projectStore.duplicate(project.id) { duplicateName.replace("%s", it) }
                                    }
                                },
                                onDeleteProject = { project -> if (project.drawing) drawingStore.delete(project.id) else projectStore.delete(project.id) },
                                onCompress = { compressPicker.launch(arrayOf("video/*", "audio/*", "image/*")) },
                                onCheckAi = { aiCheckPicker.launch(arrayOf("image/*", "audio/*", "video/*")) },
                                onEditSvg = { uri ->
                                    svgEditor.open(uri)
                                    navController.navigate(Screen.SvgEditor.route)
                                },
                                onNewSvg = {
                                    svgEditor.blank(1080, 1080, null, svgBlankName)
                                    navController.navigate(Screen.SvgEditor.route)
                                },
                                blankPresets = blankPresets,
                                onCreateBlank = { spec ->
                                    blankScope.launch {
                                        val made = withContext(Dispatchers.IO) { container.blankMaker.make(spec) }
                                        if (made == null) {
                                            android.widget.Toast.makeText(this@MainActivity, blankFailed, android.widget.Toast.LENGTH_SHORT).show()
                                            return@launch
                                        }
                                        val sane = spec.sane()
                                        vm.setInputUri(Uri.parse(made), sane.name.ifBlank { blankDefault.format(sane.width, sane.height) } + ".png")
                                        navController.navigate(Screen.FormatPicker.route)
                                    }
                                },
                                onSaveBlank = { spec -> container.blankPresets.save(spec.copy(name = spec.name.ifBlank { blankDefault.format(spec.width, spec.height) })) },
                                onDeleteBlank = { spec -> container.blankPresets.delete(spec.name) },
                            )
                        }

                        composable(Screen.SvgEditor.route) {
                            val another = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                                if (uri != null) svgEditor.open(uri)
                            }
                            SvgEditorScreen(
                                vm = svgEditor,
                                onPickAnother = { another.launch(arrayOf("image/svg+xml")) },
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable(Screen.Compress.route) {
                            CompressScreen(
                                fileName = inputFileName,
                                mediaInfo = mediaInfo,
                                pickedAlready = true,
                                onPick = { vm.setInputUri(it) },
                                onStart = { format, adjust ->
                                    vm.selectFormat(format)
                                    startExportOf(adjust)
                                },
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable(Screen.AiCheck.route) {
                            val checker = remember {
                                com.cuscus.ffmpeggui.provenance.AiCheck(this@MainActivity, container.smartFeatures.marker, container.smartFeatures.extractor)
                                    .also { it.sweep() }
                            }
                            val another = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                                if (uri != null) aiCheckUri = uri
                            }
                            AiCheckScreen(
                                uri = aiCheckUri,
                                check = checker::check,
                                onPickAnother = { another.launch(arrayOf("image/*", "audio/*", "video/*")) },
                                onOpenMarks = { navController.navigate(Screen.settingsCategory(SettingsCategory.SMART)) },
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable(Screen.FormatPicker.route) {
                            // A video's sound listened to: a recording made muted has a track of silence.
                            val listenContext = androidx.compose.ui.platform.LocalContext.current
                            val audible by produceState<Boolean?>(initialValue = null, inputUri, mediaInfo) {
                                val uri = inputUri
                                val info = mediaInfo
                                value = if (uri == null || info == null || !info.isVideo || !info.hasAudio) {
                                    null
                                } else {
                                    withContext(Dispatchers.IO) {
                                        kotlinx.coroutines.runInterruptible { com.cuscus.ffmpeggui.preview.soundIsAudible(listenContext, uri) }
                                    }
                                }
                            }
                            // A shared file: the projects it can go into, those that cannot greyed.
                            val intakeKind = com.cuscus.ffmpeggui.core.project.ProjectIntake.kindOf(mediaInfo, audible)
                            val intakeChoices = remember(intakeKind, projectCards, sharedFile, inputUri, appSettings.saveProjects) {
                                if (intakeKind == null || sharedFile == null || sharedFile != inputUri || !appSettings.saveProjects) {
                                    emptyList()
                                } else {
                                    intakeOptions(intakeKind, projectCards.orEmpty())
                                }
                            }
                            androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                                FormatPickerScreen(
                                    fileName = inputFileName,
                                    mediaInfo = mediaInfo,
                                    recentFormats = appSettings.recentFormats,
                                    soundBitrates = appSettings.soundBitrates,
                                    onClearRecent = { settingsRepository.update { it.copy(recentFormats = emptyList()) } },
                                    onFormatSelected = { format ->
                                        // At the bitrate it was last given, and first in the list next time (issue #52).
                                        vm.selectFormat(format, FormatMemory.bitrateFor(format, appSettings.soundBitrates))
                                        settingsRepository.update { it.copy(recentFormats = FormatMemory.used(it.recentFormats, format)) }
                                        val picture = s.source(EditorSource.MAIN_ID)?.takeIf { it.isStill }
                                        when {
                                            // An SVG made of a picture is made in the SVG editor: an SVG opens as it is,
                                            // any other picture is traced into shapes there.
                                            format == com.cuscus.ffmpeggui.core.model.OutputFormat.SVG && inputFileName.endsWith(".svg", ignoreCase = true) && inputUri != null -> {
                                                svgEditor.open(inputUri!!)
                                                navController.navigate(Screen.SvgEditor.route)
                                            }
                                            format == com.cuscus.ffmpeggui.core.model.OutputFormat.SVG && (picture != null || mediaInfo?.isStill == true) -> {
                                                svgEditor.trace(picture?.uri ?: inputUri!!, inputFileName)
                                                navController.navigate(Screen.SvgEditor.route)
                                            }
                                            // A command written by hand: the studio alone, the video editor never shows.
                                            format == com.cuscus.ffmpeggui.core.model.OutputFormat.CUSTOM -> navController.navigate(Screen.CustomCommand.route)
                                            // Listened to and shown beside the player, to be read through and corrected.
                                            format.isTranscript -> navController.navigate(Screen.Transcript.route)
                                            // A picture of a video: its exact frame is chosen first.
                                            format.isImage && mediaInfo?.isVideo == true && s.playingClips.firstOrNull()?.let { s.source(it.sourceId) }?.isStill != true ->
                                                navController.navigate(Screen.FramePicker.route)
                                            else -> navController.navigate(Screen.Config.route)
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
                                    transcriptReady = speechModel is SpeechModelStore.State.Ready,
                                    onOpenSmartFeatures = { com.cuscus.ffmpeggui.settings.SmartPageRequest.next = com.cuscus.ffmpeggui.settings.SmartPage.SPEECH; navController.navigate(Screen.settingsCategory(SettingsCategory.SMART)) },
                                    audible = audible,
                                    addToProject = if (intakeKind != null && intakeChoices.any { it.fits }) {
                                        @Composable { modifier: Modifier ->
                                            IntakeProjectsSection(
                                                kind = intakeKind,
                                                options = intakeChoices,
                                                onPick = { option ->
                                                    val only = option.ways.singleOrNull()
                                                    if (only != null) chooseIntakeWay(option.project, only) else intakeAsking = option.project.id
                                                },
                                                modifier = modifier,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                )
                                IntakeAddingVeil(intakeAdding)
                            }
                            val asking = intakeAsking?.let { id -> intakeChoices.firstOrNull { it.project.id == id && it.fits } }
                            if (asking != null && intakeKind != null) {
                                IntakeWaysSheet(
                                    project = asking.project,
                                    fileName = inputFileName,
                                    kind = intakeKind,
                                    ways = asking.ways,
                                    onDismiss = { intakeAsking = null },
                                    onChoose = { way ->
                                        intakeAsking = null
                                        chooseIntakeWay(asking.project, way)
                                    },
                                )
                            }
                        }

                        composable(Screen.IntakeFrame.route) {
                            // The frame of a shared video laid over a picture project. What was known of the
                            // video when the screen opened stays: the project takes its place in the editor
                            // once the frame is in, while this screen goes.
                            val shared = remember { sharedFile }
                            val info = remember { mediaInfo }
                            val target = intakeFrameFor?.let { id -> projectCards.orEmpty().firstOrNull { it.id == id } }
                            if (shared == null || info == null || target == null) {
                                FramePickerLoading()
                                LaunchedEffect(Unit) { if (shared == null || info == null) navController.popBackStack() }
                                return@composable
                            }
                            androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                                FramePickerScreen(
                                    uri = shared,
                                    fileName = inputFileName.takeIf { inputUri == shared } ?: target.name,
                                    info = info,
                                    format = target.format,
                                    rangeStartMs = 0L,
                                    rangeEndMs = info.durationMs.coerceAtLeast(1L),
                                    initialMs = 0L,
                                    onEditAsPhoto = { fileMs -> addShared(target, com.cuscus.ffmpeggui.core.project.IntoProject.FRAME_OVERLAY, fileMs) },
                                    onExportFrames = { _, _, _ -> },
                                    onBack = { navController.popBackStack() },
                                    placeInto = target.name,
                                )
                                IntakeAddingVeil(intakeAdding)
                            }
                        }

                        composable(Screen.FramePicker.route) {
                            val format = selectedFormat
                            val first = s.playingClips.firstOrNull()
                            val source = first?.let { s.source(it.sourceId) }
                            if (format == null) {
                                navController.popBackStack()
                                return@composable
                            }
                            // The file is still being looked at: in a moment.
                            if (first == null || source == null || source.info == null) {
                                FramePickerLoading()
                                return@composable
                            }
                            // A picture has one frame: straight to the editor.
                            if (source.isStill) {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.Config.route) { popUpTo(Screen.FramePicker.route) { inclusive = true } }
                                }
                                return@composable
                            }
                            // The clip the picture comes from, in its file.
                            val clipEnd = first.endMs ?: source.durationMs
                            FramePickerScreen(
                                uri = source.uri,
                                fileName = inputFileName,
                                info = source.info,
                                format = format,
                                rangeStartMs = first.startMs,
                                rangeEndMs = clipEnd.coerceAtLeast(first.startMs + 1),
                                initialMs = first.startMs + s.imageEdit.frameMs,
                                onEditAsPhoto = { fileMs ->
                                    vm.chooseFrame(fileMs - first.startMs)
                                    navController.navigate(Screen.Config.route)
                                },
                                onExportFrames = { framesPerSecond, fromMs, toMs ->
                                    // The first clip starts the sequence: its clock is the sequence's.
                                    startExportOf { settings ->
                                        settings.copy(
                                            frameExtractionMode = FrameExtractionMode.SEQUENCE,
                                            frameExtractionRate = framesPerSecond,
                                            frameRangeStartMs = (fromMs - first.startMs).coerceAtLeast(0L),
                                            frameRangeEndMs = (toMs - first.startMs).takeIf { it > 0L },
                                        )
                                    }
                                },
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable(Screen.Transcript.route) {
                            val format = selectedFormat
                            val uri = inputUri
                            if (format == null || uri == null || !format.isTranscript) {
                                navController.popBackStack()
                                return@composable
                            }
                            val info = mediaInfo
                            // Joined once per change of either, not at every recomposition (hours of words).
                            val keptWords = s.spokenWords[EditorSource.MAIN_ID]
                            val foundWords = liveWords[EditorSource.MAIN_ID]
                            val transcriptWords = remember(keptWords, foundWords) {
                                when {
                                    foundWords.isNullOrEmpty() -> keptWords.orEmpty()
                                    keptWords.isNullOrEmpty() -> foundWords
                                    else -> keptWords + foundWords
                                }
                            }
                            TranscriptScreen(
                                fileName = inputFileName,
                                uri = uri,
                                isVideo = info?.isVideo == true,
                                videoRatio = if (info != null && info.width > 0 && info.height > 0) info.width.toFloat() / info.height else 0f,
                                format = format,
                                words = transcriptWords,
                                speech = speech,
                                heard = EditorSource.MAIN_ID in s.spokenWords,
                                style = s.subtitleStyle,
                                onListen = { vm.generateSubtitles() },
                                onStop = vm::stopSpeech,
                                onEditLine = { start, end, text -> vm.editSpokenLine(EditorSource.MAIN_ID, start, end, text) },
                                onSave = startExport,
                                onBack = {
                                    vm.stopSpeech()
                                    navController.popBackStack()
                                },
                            )
                        }

                        composable(Screen.CustomCommand.route) {
                            // Under the studio's own window: a plain surface, no editor behind it.
                            androidx.compose.material3.Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxSize(),
                            ) {}
                            // The command of the custom format is rebuilt after a short rest: the studio waits for it.
                            var ready by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) {
                                kotlinx.coroutines.delay(CUSTOM_STUDIO_DELAY_MS)
                                ready = true
                            }
                            if (ready) {
                                com.cuscus.ffmpeggui.command.CommandStudioDialog(
                                    initial = s.customCommand.ifBlank { commandPreview },
                                    onTextChange = vm::setCustomCommand,
                                    onDismiss = { navController.popBackStack() },
                                    onRun = startExport,
                                )
                            }
                        }

                        composable(Screen.Config.route) {
                            val format = selectedFormat ?: run {
                                navController.popBackStack()
                                return@composable
                            }
                            // Editors in a stack (see core.stack): a part of a project opened in the editor made
                            // for it, on top of this one, as many deep as wanted; the map says where one is.
                            val stackSteps by vm.editorStack.collectAsState()
                            val nestedApply by vm.nestedApply.collectAsState()
                            // Drafts (see core.stack.Drafts): the parts of this editor they hold, how many
                            // hold changes not applied, and the last change refused because of one.
                            val heldParts by vm.heldParts.collectAsState()
                            val pendingDrafts by vm.pendingDrafts.collectAsState()
                            var refusal by remember { mutableStateOf<com.cuscus.ffmpeggui.conversion.HeldRefusal?>(null) }
                            LaunchedEffect(vm) { vm.heldRefusals.collect { refusal = it } }
                            // The changes not applied about to be thrown away (asked first): the way to their
                            // editor, its name, and how many further up go with them.
                            var discardAsk by remember { mutableStateOf<Triple<List<com.cuscus.ffmpeggui.core.stack.StackHop>, String, Int>?>(null) }
                            val askDiscard: (List<com.cuscus.ffmpeggui.core.stack.StackHop>, String) -> Unit = { way, title ->
                                discardAsk = Triple(way, title, vm.draftsFurtherUp(way))
                            }
                            // Applying while editors further up hold changes not applied: asked first.
                            var applyAsk by remember { mutableStateOf(0) }
                            // Anywhere on the map (the hops from the project): the editors left on the way are
                            // kept as drafts, so nothing is lost and nothing needs asking.
                            val go: (List<com.cuscus.ffmpeggui.core.stack.StackHop>) -> Unit = { hops -> vm.navigateStack(hops) }
                            val stackBack: () -> Unit = { go(vm.stackHops().dropLast(1)) }
                            // The map of the editors, open over the editor.
                            var mapOpen by remember { mutableStateOf(false) }
                            // Back, when nothing in the editor takes it: down to the editor under this one.
                            androidx.activity.compose.BackHandler(enabled = stackSteps.isNotEmpty()) { stackBack() }
                            val stackEditing = EditorStackEditing(
                                nested = stackSteps.isNotEmpty(),
                                canOpen = vm::canOpenNested,
                                onOpen = { clipId, kind -> vm.openNested(clipId, kind) },
                                onApply = {
                                    val above = vm.draftsAboveHere()
                                    if (above > 0) applyAsk = above else vm.applyNested()
                                },
                                steps = stackSteps,
                                onShowMap = { mapOpen = true },
                                held = heldParts,
                                heldBy = vm::heldBy,
                                onGo = { way ->
                                    refusal = null
                                    go(way)
                                },
                                onDiscard = { way ->
                                    refusal = null
                                    askDiscard(way, vm.heldBy(
                                        com.cuscus.ffmpeggui.core.stack.HeldPart(way.last().partId, way.last().kind.part),
                                    )?.title.orEmpty())
                                },
                                refusal = refusal,
                                onRefusalSeen = { refusal = null },
                                pendingDrafts = pendingDrafts,
                                hasMap = remember(stackSteps, s, heldParts, pendingDrafts) { vm.hasMap() },
                            )
                            // Each editor of the stack keeps its own state (the clip selected, the tool open)
                            // while one is open on top of it; what is left for good forgets it.
                            val levels = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                            val level = (stackSteps.size - 1).coerceAtLeast(0)
                            var deepest by remember { mutableStateOf(level) }
                            LaunchedEffect(level) {
                                if (level < deepest) ((level + 1)..deepest).forEach { levels.removeState(it) }
                                deepest = level
                            }
                            Box(modifier = Modifier.fillMaxSize()) {
                            levels.SaveableStateProvider(level) {
                            if (format.isTextArt) {
                                // A picture saved as text: an editor of its own.
                                com.cuscus.ffmpeggui.textart.TextArtEditorScreen(
                                    inputUri = inputUri,
                                    format = format,
                                    fileName = inputFileName,
                                    sources = s.sources,
                                    playingClips = s.playingClips,
                                    imageEdit = s.imageEdit,
                                    onImageEdit = vm::updateImageEdit,
                                    wholeEffects = s.wholeEffects,
                                    onUpdateEffects = vm::updateEffects,
                                    glyphs = container.glyphAtlas,
                                    canUndo = canUndo,
                                    canRedo = canRedo,
                                    onUndo = vm::undo,
                                    onRedo = vm::redo,
                                    onStart = startExport,
                                    onBack = { navController.popBackStack() },
                                )
                            } else if (format.isImage) {
                                ImageEditorScreen(
                                    inputUri = inputUri,
                                    format = format,
                                    fileName = inputFileName,
                                    sources = s.sources,
                                    playingClips = s.playingClips,
                                    imageEdit = s.imageEdit,
                                    onImageEdit = vm::updateImageEdit,
                                    onAddStroke = vm::addStroke,
                                    onUndoStroke = vm::removeLastStroke,
                                    onClearStrokes = vm::clearStrokes,
                                    wholeEffects = s.wholeEffects,
                                    onUpdateEffects = vm::updateEffects,
                                    textOverlays = s.textOverlays,
                                    imageOverlays = s.imageOverlays,
                                    onAddText = vm::addText,
                                    onRemoveTextOverlay = vm::removeTextOverlay,
                                    onUpdateText = vm::updateText,
                                    onAddOverlays = { files, onAdded -> vm.addOverlays(files, 0L, oneAfterAnother = false, onAdded = onAdded) },
                                    onAddPlacedSticker = { overlay, onAdded -> vm.addPlacedOverlay(overlay, onAdded) },
                                    onReplaceOverlay = vm::replaceOverlay,
                                    onRemoveImageOverlay = vm::removeImageOverlay,
                                    onUpdateImage = vm::updateImage,
                                    onReplacePicture = vm::replacePicture,
                                    onArrangeImage = vm::arrangeImage,
                                    onPlaceLayer = vm::placeLayer,
                                    onAddShape = vm::addShape,
                                    onPictureCanvas = vm::setPictureCanvas,
                                    onFitPictureOnCanvas = vm::fitPictureOnCanvas,
                                    onUpdateShape = vm::updateShape,
                                    onLandscapeLayout = { layout -> settingsRepository.update { it.copy(landscapeLayout = layout) } },
                                    onDuplicateOverlay = vm::duplicateOverlay,
                                    tags = s.tags,
                                    onTags = vm::updateTags,
                                    commandPreview = commandPreview,
                                    isManualMode = s.isManualMode,
                                    manualCommand = s.manualCommandOverride,
                                    onManualCommandChange = vm::setManualCommand,
                                    onResetManualMode = vm::resetManualMode,
                                    canUndo = canUndo,
                                    canRedo = canRedo,
                                    onUndo = vm::undo,
                                    onRedo = vm::redo,
                                    onStart = startExport,
                                    onBack = { if (stackSteps.isNotEmpty()) stackBack() else navController.popBackStack() },
                                    stack = stackEditing,
                                    // The Trace tool's shapes, drawn on in the SVG editor.
                                    onEditTraced = { image, name ->
                                        svgEditor.openTraced(image, image.width, image.height, name)
                                        navController.navigate(Screen.SvgEditor.route)
                                    },
                                )
                            } else {
                            // A debug build makes the editor again when its sound path changes (see DebugBench).
                            androidx.compose.runtime.key(com.cuscus.ffmpeggui.debug.DebugBench.soundTrial) {
                                ConfigScreen(
                                    inputUri = inputUri,
                                    format = format,
                                    fileName = inputFileName,
                                    // Settings - unpacked from the single flow
                                    timeline = s.timeline,
                                    sources = s.sources,
                                    trimStartMs = s.trimStartMs,
                                    trimEndMs = s.trimEndMs,
                                    resolution = s.resolution,
                                    framerate = s.framerate,
                                    exportSource = exportSource,
                                    qualityLevel = s.qualityLevel,
                                    keepHdr = s.keepHdr,
                                    videoEncoding = s.videoEncoding,
                                    stabilize = s.stabilize,
                                    stabilizeShakiness = s.stabilizeShakiness,
                                    stabilizeSmoothing = s.stabilizeSmoothing,
                                    onStabilize = vm::setStabilize,
                                    onStabilizeShakiness = vm::setStabilizeShakiness,
                                    onStabilizeSmoothing = vm::setStabilizeSmoothing,
                                    wholeEffects = s.wholeEffects,
                                    onUpdateEffects = vm::updateEffects,
                                    onTransitionForAll = vm::setTransitionForAll,
                                    onSoloClipSound = vm::soloClipSound,
                                    projectRatio = s.projectRatio,
                                    projectFit = s.projectFit,
                                    customCommand = s.customCommand,
                                    commandPreview = commandPreview,
                                    isManualMode = s.isManualMode,
                                    manualCommand = s.manualCommandOverride,
                                    normalizeAudio = s.normalizeAudio,
                                    audioEffects = s.audioEffects,
                                    onAudioEffects = vm::updateAudioEffects,
                                    onClearSoundEffects = vm::clearSoundEffects,
                                    gif = s.gif,
                                    onGif = vm::updateGif,
                                    audioEncoding = s.audioEncoding,
                                    onAudioEncoding = { change ->
                                        val before = vm.settings.value.audioEncoding.bitrateKbps
                                        vm.updateAudioEncoding(change)
                                        val kbps = vm.settings.value.audioEncoding.bitrateKbps
                                        // A new bitrate is the format's own from now on.
                                        if (kbps != before) settingsRepository.update { it.copy(soundBitrates = FormatMemory.withBitrate(it.soundBitrates, format, kbps)) }
                                    },
                                    tags = s.tags,
                                    onTags = vm::updateTags,
                                    coverUri = s.coverUri,
                                    onSetCover = vm::setCover,
                                    splitMode = s.splitMode,
                                    splitValue = s.splitValue,
                                    onSplit = vm::setSplit,
                                    audioClips = s.audioClips,
                                    textOverlays = s.textOverlays,
                                    // The picture editor's own picture on its canvas is not a picture laid over the video.
                                    imageOverlays = s.imageOverlays.filter { !it.isPhoto },
                                    subtitles = SubtitleEditing(
                                        fileUri = s.subtitleUri,
                                        fileName = s.subtitleName,
                                        fileCues = subtitleCues,
                                        fileStyled = subtitleFileStyled,
                                        fileScript = subtitleScript,
                                        words = s.spokenWords,
                                        liveWords = liveWords,
                                        style = s.subtitleStyle,
                                        speech = speech,
                                        modelReady = speechModel is SpeechModelStore.State.Ready,
                                        unheardFiles = s.playingClips.map { it.sourceId }.distinct().mapNotNull(s::source)
                                            .count { !it.isStill && it.info?.hasAudio != false && it.id !in s.spokenWords } +
                                            // The sounds placed on the video are listened to as well.
                                            s.audioClips.filter { !it.muted }.distinctBy { it.uri }.count { soundWordsKey(it.uri) !in s.spokenWords },
                                        fonts = container.subtitleFonts,
                                        sourceNames = s.sources.associate { it.id to it.fileName } + s.audioClips.associate { soundWordsKey(it.uri) to it.name },
                                        onSetFile = vm::setSubtitle,
                                        onGenerate = vm::generateSubtitles,
                                        onStop = vm::stopSpeech,
                                        onDismissProblem = vm::dismissSpeechProblem,
                                        onStyle = vm::updateSubtitleStyle,
                                        onClearSpoken = vm::clearSpokenSubtitles,
                                        onToTexts = vm::spokenSubtitlesToTexts,
                                        onEditLine = vm::editSpokenLine,
                                        srt = vm::subtitlesSrt,
                                        srtName = vm.subtitlesFileName(),
                                        speechTexts = s.textOverlays.count { SubtitleTexts.wanted(it, allTexts = false) },
                                        otherTexts = s.textOverlays.count { !it.fromSpeech && SubtitleTexts.wanted(it, allTexts = true) },
                                        allTexts = s.subtitleFileAllTexts,
                                        onAllTexts = vm::setSubtitleFileAllTexts,
                                        sidecar = s.subtitleSidecar,
                                        onSidecar = vm::setSubtitleSidecar,
                                        onOpenSmartFeatures = { com.cuscus.ffmpeggui.settings.SmartPageRequest.next = com.cuscus.ffmpeggui.settings.SmartPage.SPEECH; navController.navigate(Screen.settingsCategory(SettingsCategory.SMART)) },
                                        onLyrics = vm::lyricsFromSpeech,
                                        singingModelReady = instrumentsModel is SpeechModelStore.State.Ready,
                                        dub = DubEditing(
                                            speakers = dubSpeakers,
                                            voiceModelReady = voiceModel is SpeechModelStore.State.Ready,
                                            status = dubStatus,
                                            guess = { withContext(Dispatchers.Default) { vm.dubLanguageGuess() } },
                                            linesKey = Triple(s.subtitleUri, subtitleCues.size, s.spokenWords),
                                            onDub = vm::dubSubtitles,
                                            onStop = vm::stopDub,
                                            onDismiss = vm::dismissDub,
                                            onSample = { speaker, speed ->
                                                runCatching { container.smartFeatures.dubber.sample(speaker, speaker.sample, speed) }.getOrNull()
                                            },
                                            onOpenModels = { com.cuscus.ffmpeggui.settings.SmartPageRequest.next = com.cuscus.ffmpeggui.settings.SmartPage.DUB; navController.navigate(Screen.settingsCategory(SettingsCategory.SMART)) },
                                        ),
                                        translation = SubtitleTranslationUi(
                                            models = translationModels,
                                            status = translation,
                                            lines = vm::subtitleLines,
                                            linesKey = Triple(s.subtitleUri, subtitleCues.size, s.spokenWords),
                                            onTranslate = vm::translateSubtitles,
                                            onStop = vm::stopTranslation,
                                            onDismiss = vm::dismissTranslation,
                                        ),
                                    ),
                                    voice = voiceEditing,
                                    reversedSounds = ReversedSounds(
                                        files = reversedSoundFiles,
                                        progress = reversingProgress,
                                        onNeeded = vm::wantReversedSounds,
                                        onStop = vm::stopReversing,
                                    ),
                                    autoDub = com.cuscus.ffmpeggui.dub.AutoDubUi(
                                        speakers = dubSpeakers,
                                        status = autoDubStatus,
                                        hasSubtitles = remember(s.subtitleUri, s.spokenWords, s.playingClips) { vm.autoDubHasSubtitles() },
                                        guess = { withContext(Dispatchers.Default) { vm.dubLanguageGuess() } },
                                        linesKey = Triple(s.subtitleUri, subtitleCues.size, s.spokenWords),
                                        speechReady = speechModel is SpeechModelStore.State.Ready,
                                        voiceModelReady = voiceModel is SpeechModelStore.State.Ready,
                                        separationNeeded = remember(s.playingClips, voiceStems, voiceStatus) { vm.autoDubNeedsSeparation() },
                                        canTranslate = { from, to -> translationModels.isNotEmpty() && vm.canTranslate(from, to) },
                                        onStart = vm::autoDub,
                                        onSample = { speaker, speed ->
                                            runCatching { container.smartFeatures.dubber.sample(speaker, speaker.sample, speed) }.getOrNull()
                                        },
                                        onStop = vm::stopAutoDub,
                                        onDismiss = vm::dismissAutoDub,
                                        onOpenModels = { com.cuscus.ffmpeggui.settings.SmartPageRequest.next = com.cuscus.ffmpeggui.settings.SmartPage.DUB; navController.navigate(Screen.settingsCategory(SettingsCategory.SMART)) },
                                    ),
                                    useStreamCopy = s.useStreamCopy,
                                    frameExtractionMode = s.frameExtractionMode,
                                    frameExtractionRate = s.frameExtractionRate,
                                    frameExtractionTimecode = s.frameExtractionTimecode,
                                    // Callbacks
                                    onAddText = vm::addText,
                                    onRemoveTextOverlay = vm::removeTextOverlay,
                                    onUpdateText = vm::updateText,
                                    onAddClips = vm::addClips,
                                    onSplitClip = vm::splitClipAt,
                                    onFreezeFrame = vm::insertFreezeFrame,
                                    onRemoveClip = vm::removeClip,
                                    onDuplicateClip = vm::duplicateClip,
                                    onMoveClip = vm::moveClip,
                                    onTrimClip = vm::trimClip,
                                    onTrimWindow = vm::setTrimWindow,
                                    onResolution = vm::setResolution,
                                    onFramerate = vm::setFramerate,
                                    onQualityLevel = vm::setQualityLevel,
                                    onKeepHdr = vm::setKeepHdr,
                                    onVideoEncoding = vm::updateVideoEncoding,
                                    onProjectRatioChange = vm::setProjectRatio,
                                    onProjectFitChange = vm::setProjectFit,
                                    onCustomCommand = vm::setCustomCommand,
                                    onManualCommandChange = vm::setManualCommand,
                                    onResetManualMode = vm::resetManualMode,
                                    onNormalizeAudio = vm::setNormalizeAudio,
                                    onAddAudioClips = vm::addAudioClips,
                                    onUpdateAudioClip = vm::updateAudioClip,
                                    onRemoveAudioClip = vm::removeAudioClip,
                                    onDuplicateAudioClip = vm::duplicateAudioClip,
                                    onSplitAudioClip = vm::splitAudioClip,
                                    onReplaceAudioClip = vm::replaceAudioClip,
                                    onAudioClipNormalize = vm::setAudioClipNormalize,
                                    onStart = startExport,
                                    onAddOverlays = { files, atMs, onAdded, onFailed -> vm.addOverlays(files, atMs, oneAfterAnother = true, onAdded = onAdded, onFailed = onFailed) },
                                    onReplaceOverlay = vm::replaceOverlay,
                                    onRemoveImageOverlay = vm::removeImageOverlay,
                                    onUpdateImage = vm::updateImage,
                                    onArrangeImage = vm::arrangeImage,
                                    onPlaceLayer = vm::placeLayer,
                                    onAddShape = vm::addShape,
                                    onAddEffect = vm::addEffect,
                                    onChangeEffect = vm::changeEffect,
                                    onUpdateShape = vm::updateShape,
                                    onLandscapeLayout = { layout -> settingsRepository.update { it.copy(landscapeLayout = layout) } },
                                    onPinnedTools = { pins -> settingsRepository.update { it.copy(pinnedTools = pins) } },
                                    onAddButtons = { buttons -> settingsRepository.update { it.copy(addButtons = buttons) } },
                                    onPreviewShare = { share -> settingsRepository.update { it.copy(previewShare = share) } },
                                    onSetOverlaySpan = vm::setOverlaySpan,
                                    onDuplicateOverlay = vm::duplicateOverlay,
                                    onSplitOverlay = vm::splitOverlay,
                                    onUseStreamCopy = vm::setUseStreamCopy,
                                    onFrameExtractionMode = vm::setFrameExtractionMode,
                                    onFrameExtractionRate = vm::setFrameExtractionRate,
                                    onFrameExtractionTimecode = vm::setFrameExtractionTimecode,
                                    onBack = { if (stackSteps.isNotEmpty()) stackBack() else navController.popBackStack() },
                                    stack = stackEditing,
                                    onFormat = { chosen ->
                                        // As the format screen does it (see FormatPickerScreen).
                                        vm.selectFormat(chosen, FormatMemory.bitrateFor(chosen, appSettings.soundBitrates))
                                        settingsRepository.update { it.copy(recentFormats = FormatMemory.used(it.recentFormats, chosen)) }
                                    },
                                    canUndo = canUndo,
                                    canRedo = canRedo,
                                    onUndo = vm::undo,
                                    onRedo = vm::redo,
                                )
                            }
                            }
                            }
                            NestedApplyOverlay(
                                state = nestedApply,
                                onStop = vm::stopApplying,
                                onRetry = {
                                    vm.dismissApplyProblem()
                                    vm.applyNested()
                                },
                                onDismiss = vm::dismissApplyProblem,
                            )
                            }
                            if (mapOpen) {
                                // Built again as the editors change (an apply, a clip cut, a draft thrown away).
                                val graph = remember(stackSteps, s, heldParts, pendingDrafts) { vm.stackGraph() }
                                StackGraphSheet(
                                    graph = graph,
                                    onDismiss = { mapOpen = false },
                                    onGo = { hops ->
                                        mapOpen = false
                                        go(hops)
                                    },
                                    onDiscard = { node -> askDiscard(node.path, node.title) },
                                )
                            }
                            discardAsk?.let { (way, title, others) ->
                                DiscardDraftDialog(
                                    title = title,
                                    others = others,
                                    onDiscard = {
                                        discardAsk = null
                                        // The editor open now, or a draft elsewhere on the map.
                                        if (way == vm.stackHops()) vm.discardHere() else vm.discardDraft(way)
                                    },
                                    onKeep = { discardAsk = null },
                                )
                            }
                            if (applyAsk > 0) {
                                ApplyPastDraftsDialog(
                                    drafts = applyAsk,
                                    onApply = {
                                        applyAsk = 0
                                        vm.applyNested()
                                    },
                                    onKeep = { applyAsk = 0 },
                                )
                            }
                        }

                        composable(Screen.Processing.route) {
                            // Cancelled from the notification: back to the editor.
                            LaunchedEffect(conversionState) {
                                if (conversionState == ConversionState.Idle &&
                                    navController.currentDestination?.route == Screen.Processing.route
                                ) {
                                    navController.popBackStack()
                                }
                            }
                            ProcessingScreen(
                                state = conversionState,
                                onCancel = {
                                    vm.cancelConversion()
                                    navController.popBackStack()
                                },
                                onNewConversion = {
                                    vm.resetConversionState()
                                    navController.popBackStack(Screen.Home.route, false)
                                },
                                onBackToEditor = {
                                    vm.resetConversionState()
                                    navController.popBackStack()
                                },
                                fileName = inputFileName,
                                format = selectedFormat,
                            )
                        }

                        composable(Screen.Settings.route) {
                            SettingsScreen(
                                settings = appSettings,
                                speechReady = speechModel is SpeechModelStore.State.Ready,
                                cutoutReady = cutoutModel is SpeechModelStore.State.Ready,
                                versionName = versionName,
                                onOpenCategory = { category -> navController.navigate(Screen.settingsCategory(category)) },
                                onOpenAbout = { navController.navigate(Screen.About.route) },
                                onOpenWelcome = { navController.navigate(Screen.Welcome.route) },
                                onReset = settingsRepository::reset,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        SettingsCategory.entries.forEach { category ->
                            composable(Screen.settingsCategory(category)) {
                                var usageRefresh by remember { mutableIntStateOf(0) }
                                // The video chip's test: where it is, and what it found.
                                val calibration by container.hardwareCalibration.state.collectAsState()
                                // The speech model of the smart features.
                                val smart = container.smartFeatures
                                val speechLoaded by smart.engine.loaded.collectAsState()
                                val cutoutLoaded by smart.cutoutEngine.inMemory.collectAsState()
                                val refineLoaded by smart.refineEngine.inMemory.collectAsState()
                                val cutoutTest by smart.cutoutTest.collectAsState()
                                // Which cut-out model is chosen, and where every one is.
                                val cutoutVariant by smart.cutoutVariant.collectAsState()
                                val cutoutVariants = smart.cutoutStores.mapValues { (_, store) -> store.state.collectAsState().value }
                                val translationModels by smart.translationStore.models.collectAsState()
                                val translationImport by smart.translationStore.importing.collectAsState()
                                val translatorLoaded by smart.translator.inMemory.collectAsState()
                                val voiceLoaded by smart.voiceSeparator.inMemory.collectAsState()
                                // Which build of Bandit is chosen, and where each one is.
                                val banditBuild by smart.banditBuild.collectAsState()
                                val banditBuilds = smart.voiceStores.mapValues { (_, store) -> store.state.collectAsState().value }
                                val voiceKept by smart.voiceSeparator.kept.collectAsState()
                                val instrumentsModelState by smart.instrumentsStore.state.collectAsState()
                                val dubLoaded by smart.dubber.inMemory.collectAsState()
                                val piperVoicesHere by smart.piperStore.voices.collectAsState()
                                val piperImporting by smart.piperStore.importing.collectAsState()
                                val fastKernels by smart.fastKernels.collectAsState()
                                val eraseLoaded by smart.eraser.inMemory.collectAsState()
                                val markerModel by smart.markerStore.state.collectAsState()
                                val usage by produceState<ExportsUsage?>(null, usageRefresh) {
                                    value = withContext(Dispatchers.IO) { container.exportedFiles.usage() }
                                }
                                val scope = rememberCoroutineScope()
                                SettingsCategoryScreen(
                                    category = category,
                                    settings = appSettings,
                                    onChange = settingsRepository::update,
                                    exportsUsage = usage,
                                    // Not while an export is being written into the same folder.
                                    canDeleteExports = conversionState !is ConversionState.Processing,
                                    onDeleteExports = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { container.exportedFiles.deleteAll() }
                                            usageRefresh++
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
                                    projects = projectCards,
                                    onDeleteProject = projectStore::delete,
                                    onDeleteAllProjects = projectStore::deleteAll,
                                    onKeepProjects = projectStore::keepAtMost,
                                    calibration = calibration,
                                    onCalibrate = container.hardwareCalibration::start,
                                    onStopCalibration = container.hardwareCalibration::stop,
                                    // Not while an export uses FFmpeg and the chip.
                                    canCalibrate = conversionState !is ConversionState.Processing,
                                    smart = SmartFeaturesUi(
                                        model = speechModel,
                                        loaded = speechLoaded,
                                        // Not while the editor is making subtitles with the model.
                                        idle = speech !is SpeechStatus.Working,
                                        onImport = smart.store::import,
                                        onStopImport = smart.store::stop,
                                        onVerify = smart.store::verify,
                                        onDelete = smart::deleteModel,
                                        onUnload = smart.engine::unload,
                                        translation = TranslationFeatureUi(
                                            models = translationModels,
                                            importing = translationImport,
                                            loaded = translatorLoaded,
                                            onImport = smart.translationStore::import,
                                            onStopImport = smart.translationStore::stop,
                                            onDismissImport = smart.translationStore::dismiss,
                                            onDelete = { id ->
                                                smart.translator.unload()
                                                smart.translationStore.delete(id)
                                            },
                                            onVerify = { id -> withContext(Dispatchers.IO) { smart.translationStore.verify(id) } },
                                            onUnload = smart.translator::unload,
                                        ),
                                        voice = VoiceFeatureUi(
                                            model = voiceModel,
                                            build = banditBuild,
                                            builds = banditBuilds,
                                            onChooseBuild = smart::chooseBandit,
                                            loaded = voiceLoaded,
                                            // Not while the editor sets a voice apart with the model.
                                            idle = voiceStatus !is VoiceStatus.Working,
                                            keptFiles = voiceKept.files,
                                            keptBytes = voiceKept.bytes,
                                            // The chosen build's store, whichever it is when tapped.
                                            onImport = { uris -> smart.voiceStore.import(uris) },
                                            onStopImport = { smart.voiceStore.stop() },
                                            onVerify = { smart.voiceStore.verify() },
                                            onDelete = { smart.deleteVoiceModel() },
                                            onUnload = smart.voiceSeparator::unload,
                                            onDeleteKept = smart.voiceSeparator::deleteAll,
                                            instruments = instrumentsModelState,
                                            onImportInstruments = smart.instrumentsStore::import,
                                            onStopImportInstruments = smart.instrumentsStore::stop,
                                            onVerifyInstruments = smart.instrumentsStore::verify,
                                            onDeleteInstruments = smart::deleteInstrumentsModel,
                                        ),
                                        dub = DubFeatureUi(
                                            model = dubModel,
                                            loaded = dubLoaded,
                                            // Not while the editor dubs a video with the model.
                                            idle = dubStatus !is DubStatus.Speaking,
                                            onImport = smart.dubStore::import,
                                            onStopImport = smart.dubStore::stop,
                                            onVerify = smart.dubStore::verify,
                                            onDelete = smart::deleteDubModel,
                                            onUnload = smart.dubber::unload,
                                            piper = com.cuscus.ffmpeggui.dub.PiperFeatureUi(
                                                voices = piperVoicesHere,
                                                importing = piperImporting,
                                                idle = dubStatus !is DubStatus.Speaking,
                                                onImport = smart.piperStore::import,
                                                onStopImport = smart.piperStore::stop,
                                                onDismissImport = smart.piperStore::dismiss,
                                                onDelete = smart::deletePiperVoice,
                                                hasEspeak = remember(piperVoicesHere, dubModel) { smart.piperStore.espeakData() != null },
                                            ),
                                        ),
                                        erase = com.cuscus.ffmpeggui.settings.EraseFeatureUi(
                                            variant = eraseVariant,
                                            variants = mapOf(
                                                com.cuscus.ffmpeggui.erase.EraseVariant.FAST to eraseFast,
                                                com.cuscus.ffmpeggui.erase.EraseVariant.PRECISE to erasePrecise,
                                            ),
                                            onChoose = smart::chooseErase,
                                            loaded = eraseLoaded,
                                            idle = eraseStatus !is com.cuscus.ffmpeggui.conversion.EraseStatus.Working,
                                            onImport = { variant, uri -> smart.eraseStores.getValue(variant).import(listOf(uri)) },
                                            onStopImport = { variant -> smart.eraseStores.getValue(variant).stop() },
                                            onVerify = { variant -> smart.eraseStores.getValue(variant).verify() },
                                            onDelete = smart::deleteEraseModel,
                                            onUnload = smart.eraser::unload,
                                        ),
                                        marks = com.cuscus.ffmpeggui.settings.MarksFeatureUi(
                                            model = markerModel,
                                            loaded = false,
                                            onImport = smart.markerStore::import,
                                            onStopImport = smart.markerStore::stop,
                                            onVerify = smart.markerStore::verify,
                                            onDeleteAll = smart::deleteMarkersAndGenerativeModels,
                                            onUnload = smart.marker::unload,
                                        ),
                                        fastKernels = fastKernels,
                                        onFastKernels = smart::setFastKernels,
                                        cutout = CutoutFeatureUi(
                                            variant = cutoutVariant,
                                            variants = cutoutVariants,
                                            onChoose = smart::chooseCutout,
                                            model = cutoutModel,
                                            loaded = cutoutLoaded,
                                            test = cutoutTest,
                                            // Not while a picture is being cut out with the model.
                                            idle = cutout !is CutoutStatus.Working,
                                            onImport = { uri -> smart.cutoutStores.getValue(cutoutVariant).import(uri) },
                                            onStopImport = { smart.cutoutStores.getValue(cutoutVariant).stop() },
                                            onVerify = { smart.cutoutStores.getValue(cutoutVariant).verify() },
                                            onDelete = { smart.deleteCutoutModel(cutoutVariant) },
                                            onTest = smart::runCutoutTest,
                                            onStopTest = smart::stopCutoutTest,
                                            onUnload = smart.cutoutEngine::unload,
                                            refine = RefineFeatureUi(
                                                model = refineModel,
                                                loaded = refineLoaded,
                                                onImport = smart.refineStore::import,
                                                onStopImport = smart.refineStore::stop,
                                                onVerify = smart.refineStore::verify,
                                                onDelete = smart::deleteRefineModel,
                                                onUnload = smart.refineEngine::unload,
                                            ),
                                        ),
                                    ),
                                    eraseReady = eraseFast is SpeechModelStore.State.Ready || erasePrecise is SpeechModelStore.State.Ready,
                                    onGetEraseModel = {
                                        com.cuscus.ffmpeggui.settings.SmartPageRequest.next = com.cuscus.ffmpeggui.settings.SmartPage.ERASE
                                        navController.navigate(Screen.settingsCategory(SettingsCategory.SMART))
                                    },
                                )
                            }
                        }

                        composable(Screen.About.route) {
                            AboutScreen(versionName = versionName, onBack = { navController.popBackStack() }, life = container.ffmpegLife)
                        }
                    }
                    // Only in a build that can be debugged: the floating dashboard (issue #35's trials).
                    com.cuscus.ffmpeggui.debug.DebugDashboard()
                    }
                }
                }
                }
            }
        }
    }
}

/**
 * The file another app gave: opened with it (VIEW, the file in the data) or
 * shared to it (SEND, the file in EXTRA_STREAM or the clip). Null otherwise,
 * and null for any URI that is not safe to take from another app (see
 * [isForeignContentUri]).
 */
private fun openedFile(intent: android.content.Intent?, ownPackage: String): android.net.Uri? {
    intent ?: return null
    val uri = when (intent.action) {
        android.content.Intent.ACTION_VIEW -> intent.data
        android.content.Intent.ACTION_SEND -> {
            val stream = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM) as? android.net.Uri
            }
            stream ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        }
        else -> null
    }
    return uri?.takeIf { isForeignContentUri(it, ownPackage) }
}

/**
 * True only for a content URI served by another app. Any app can start this
 * activity, so what it hands over must not make the app open its own private
 * files on the sender's behalf: a file URI (the app can read its own data
 * folder, which the sender cannot) or a URI of one of the app's own providers
 * (the FileProvider serves the cache, the exports and the projects) is refused.
 */
internal fun isForeignContentUri(uri: android.net.Uri, ownPackage: String): Boolean {
    if (!uri.scheme.equals(android.content.ContentResolver.SCHEME_CONTENT, ignoreCase = true)) return false
    val authority = uri.authority?.lowercase(java.util.Locale.ROOT) ?: return false
    val own = ownPackage.lowercase(java.util.Locale.ROOT)
    // An authority may list several names separated by ';' and may carry a user id ("10@...").
    return authority.split(';').map { it.substringAfterLast('@') }.none { it == own || it.startsWith("$own.") }
}

/** The phone's haptic feedback, played only while vibration is on in the settings ([enabled]). */
private class SettingsHaptics(private val phone: HapticFeedback, private val enabled: () -> Boolean) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (enabled()) phone.performHapticFeedback(hapticFeedbackType)
    }
}