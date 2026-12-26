package com.cuscus.ffmpeggui.projects

import com.cuscus.ffmpeggui.VideoEncodingChoice
import com.cuscus.ffmpeggui.core.model.Framerate
import com.cuscus.ffmpeggui.core.model.Resolution
import com.cuscus.ffmpeggui.core.model.OverlayLook
import android.net.Uri
import com.cuscus.ffmpeggui.AudioClip
import com.cuscus.ffmpeggui.ConversionSettings
import com.cuscus.ffmpeggui.EditorSource
import com.cuscus.ffmpeggui.ImageOverlay
import com.cuscus.ffmpeggui.NestedEdit
import com.cuscus.ffmpeggui.OpenEditor
import com.cuscus.ffmpeggui.PartDraft
import com.cuscus.ffmpeggui.core.stack.DraftTree
import com.cuscus.ffmpeggui.core.stack.NestedKind
import com.cuscus.ffmpeggui.core.stack.StackHop
import com.cuscus.ffmpeggui.ShapeLayer
import com.cuscus.ffmpeggui.core.model.LayerBlend
import com.cuscus.ffmpeggui.core.model.AudioEffects
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.project.Json
import com.cuscus.ffmpeggui.core.project.ModelJson
import com.cuscus.ffmpeggui.core.project.jsonObject

/**
 * A recent project as kept on the phone: the editor's state ([settings]) and
 * what the home screen shows about it. Undo history is not kept.
 */
data class SavedProject(
    val id: String,
    /** The name of the file the project was opened with. */
    val name: String,
    val format: OutputFormat,
    val createdAtMs: Long,
    val editedAtMs: Long,
    /** Absolute path of the last file exported from it, if any. */
    val lastExport: String? = null,
    val settings: ConversionSettings,
)

/**
 * The project file, `project.json`: plain, indented JSON with the editor's own
 * field names, so anyone can open it and see exactly what was kept. A header
 * says what the file is. Unknown fields are ignored and missing ones take
 * their defaults, so files of other versions of the app still open.
 */
object ProjectJson {

    const val KIND = "FFmpeg GUI project"
    const val VERSION = 1
    private const val ABOUT =
        "Kept only on this phone, in FFmpeg GUI's private storage, so that editing can go on later. " +
            "It never leaves the device: the app has no internet access. " +
            "Settings > Recent projects shows it and deletes it."

    fun write(project: SavedProject): Json.Obj = jsonObject {
        put("kind", KIND)
        put("version", VERSION)
        put("about", ABOUT)
        put("id", project.id)
        put("name", project.name)
        put("format", project.format)
        put("createdAtMs", project.createdAtMs)
        put("editedAtMs", project.editedAtMs)
        put("lastExport", project.lastExport)
        put("settings", write(project.settings))
    }

    /** The project in [o], or null when it is not one (another kind of file, no id, an unknown format). */
    fun project(o: Json.Obj): SavedProject? {
        if (o.string("kind", "") != KIND) return null
        val id = o.stringOrNull("id")?.takeIf { it.isNotBlank() } ?: return null
        val formatName = o.stringOrNull("format") ?: return null
        val format = OutputFormat.entries.firstOrNull { it.name == formatName } ?: return null
        val created = o.long("createdAtMs", 0L)
        return SavedProject(
            id = id,
            name = o.string("name", ""),
            format = format,
            createdAtMs = created,
            editedAtMs = o.long("editedAtMs", created),
            lastExport = o.stringOrNull("lastExport"),
            settings = o.obj("settings")?.let(::settings) ?: return null,
        )
    }

    // -----------------------------------------------------------------
    // The editor's state
    // -----------------------------------------------------------------

    fun write(s: ConversionSettings): Json.Obj = jsonObject {
        putList("sources", s.sources) { write(it) }
        put("timeline", ModelJson.write(s.timeline))
        put("trimStartMs", s.trimStartMs)
        put("trimEndMs", s.trimEndMs)
        // "P1080" as the fixed sizes of before were written, so that an older app still reads those.
        put("resolution", if (s.resolution.isOriginal) "ORIGINAL" else "P${s.resolution.side}")
        // "FPS30" as the fixed rates of before were written, so that an older app still reads those.
        put("framerate", if (s.framerate.isOriginal) "ORIGINAL" else "FPS${s.framerate.value}")
        put("qualityLevel", s.qualityLevel)
        put("keepHdr", s.keepHdr)
        put("videoCodec", s.videoEncoding.codec)
        put("videoSoundCodec", s.videoEncoding.sound)
        put("smoothSeeking", s.videoEncoding.smoothSeeking)
        put("wholeEffects", ModelJson.write(s.wholeEffects))
        put("projectRatio", s.projectRatio)
        put("projectFit", s.projectFit)
        put("normalizeAudio", s.normalizeAudio)
        put("audioEffects", ModelJson.write(s.audioEffects))
        put("audioEncoding", ModelJson.write(s.audioEncoding))
        put("gif", ModelJson.write(s.gif))
        put("imageEdit", ModelJson.write(s.imageEdit))
        putList("audioClips", s.audioClips) { write(it) }
        putList("textOverlays", s.textOverlays) { ModelJson.write(it) }
        put("customCommand", s.customCommand)
        put("isManualMode", s.isManualMode)
        put("manualCommandOverride", s.manualCommandOverride)
        putList("commandFiles", s.commandFiles) { f ->
            Json.Obj(mapOf("alias" to Json.of(f.alias), "uri" to Json.of(f.uri), "name" to Json.of(f.name)))
        }
        putList("imageOverlays", s.imageOverlays) { write(it) }
        put("subtitleUri", s.subtitleUri?.toString())
        put("subtitleName", s.subtitleName)
        put("subtitleStyle", ModelJson.write(s.subtitleStyle))
        put("subtitleFileAllTexts", s.subtitleFileAllTexts)
        put("subtitleSidecar", s.subtitleSidecar)
        // The words heard in each file: their times on one line, their text in one string.
        putList("spokenWords", s.spokenWords.entries.toList()) { (sourceId, words) ->
            Json.Obj(mapOf("source" to Json.of(sourceId)) + ModelJson.writeWords(words).fields)
        }
        put("useStreamCopy", s.useStreamCopy)
        put("frameExtractionMode", s.frameExtractionMode)
        put("frameExtractionRate", s.frameExtractionRate)
        put("frameExtractionTimecode", s.frameExtractionTimecode)
        put("stabilize", s.stabilize)
        put("stabilizeShakiness", s.stabilizeShakiness)
        put("stabilizeSmoothing", s.stabilizeSmoothing)
        put("splitMode", s.splitMode)
        put("splitValue", s.splitValue)
        put("tags", ModelJson.write(s.tags))
        put("coverUri", s.coverUri?.toString())
        put("openAbove", s.openAbove, ::writeOpen)
        // Flat, each with its whole path: the file grows no deeper however far up they lie.
        if (s.drafts.isNotEmpty()) putList("drafts", s.drafts) { writeDraft(it) }
        if (s.openAt.isNotEmpty()) putList("openAt", s.openAt) { writeHop(it) }
    }

    /** A draft (see PartDraft): its path, its file, and its project as it was left. */
    private fun writeDraft(d: PartDraft): Json.Obj = jsonObject {
        putList("path", d.path) { writeHop(it) }
        put("title", d.title)
        put("fromUri", d.fromUri.toString())
        put("fromName", d.fromName)
        put("offsetMs", d.offsetMs)
        put("format", d.format.name)
        put("changed", d.changed)
        put("settings", write(d.settings))
    }

    /**
     * A draft read back; null when this version does not know a kind on its
     * way, or it is incomplete. Its project's own drafts and way, which a
     * draft never has, are left out if a file has them.
     */
    private fun draft(o: Json.Obj): PartDraft? {
        val path = hops(o, "path") ?: return null
        if (path.isEmpty()) return null
        val from = o.stringOrNull("fromUri") ?: return null
        val format = OutputFormat.entries.firstOrNull { it.name == o.stringOrNull("format") } ?: path.last().kind.format
        val settings = o.obj("settings")?.let(::innerSettings) ?: return null
        return PartDraft(
            path = path,
            title = o.string("title", ""),
            fromUri = Uri.parse(from),
            fromName = o.string("fromName", ""),
            offsetMs = o.long("offsetMs", 0L).coerceAtLeast(0L),
            format = format,
            settings = settings,
            changed = o.bool("changed", true),
        )
    }

    private fun writeHop(h: StackHop): Json.Obj = jsonObject {
        put("partId", h.partId)
        put("kind", h.kind.name)
    }

    /**
     * The hops listed at [key]; null when one of them is of a kind this
     * version does not know or lacks its part (the whole way is then unknown),
     * or when the way is deeper than the stack goes.
     */
    private fun hops(o: Json.Obj, key: String): List<StackHop>? {
        val items = (o.fields[key] as? Json.Arr)?.items ?: return emptyList()
        if (items.size > DraftTree.MAX_DEPTH) return null
        return items.map { item ->
            val h = item as? Json.Obj ?: return null
            val part = h.stringOrNull("partId")?.takeIf { it.isNotEmpty() } ?: return null
            val kind = NestedKind.named(h.stringOrNull("kind")) ?: return null
            StackHop(part, kind)
        }
    }

    /** The drafts of a project read back, checked as a tree (see DraftTree.of): what cannot be one is left out. */
    private fun drafts(o: Json.Obj): List<PartDraft> {
        val read = o.list("drafts", emptyList()) { (it as? Json.Obj)?.let(::draft) }
        return DraftTree.of(read.map { it.path to it }).all.map { it.second }
    }

    /** The settings of an editor that is not the project (nested, left open, a draft): no drafts nor way of their own. */
    private fun innerSettings(o: Json.Obj): ConversionSettings = settings(o).copy(drafts = emptyList(), openAt = emptyList())

    /** An editor left open on top (see OpenEditor), the one on top of it inside its settings. */
    private fun writeOpen(e: OpenEditor): Json.Obj = jsonObject {
        put("partId", e.partId)
        put("kind", e.kind.name)
        put("title", e.title)
        put("fromUri", e.fromUri.toString())
        put("fromName", e.fromName)
        put("offsetMs", e.offsetMs)
        put("format", e.format.name)
        put("settings", write(e.settings))
    }

    /** An editor left open read back; null when this version does not know it, or it is incomplete. */
    private fun openEditor(o: Json.Obj): OpenEditor? {
        val kind = com.cuscus.ffmpeggui.core.stack.NestedKind.named(o.stringOrNull("kind")) ?: return null
        val part = o.stringOrNull("partId") ?: return null
        val from = o.stringOrNull("fromUri") ?: return null
        val format = OutputFormat.entries.firstOrNull { it.name == o.stringOrNull("format") } ?: kind.format
        val settings = o.obj("settings")?.let(::innerSettings) ?: return null
        return OpenEditor(
            partId = part,
            kind = kind,
            title = o.string("title", ""),
            fromUri = Uri.parse(from),
            fromName = o.string("fromName", ""),
            offsetMs = o.long("offsetMs", 0L),
            format = format,
            settings = settings,
        )
    }

    fun settings(o: Json.Obj): ConversionSettings {
        val d = ConversionSettings()
        return ConversionSettings(
            sources = o.list("sources", d.sources) { (it as? Json.Obj)?.let(::source) },
            timeline = o.obj("timeline")?.let(ModelJson::timeline) ?: d.timeline,
            trimStartMs = o.long("trimStartMs", d.trimStartMs),
            trimEndMs = o.longOrNull("trimEndMs", d.trimEndMs),
            resolution = Resolution.parse(o.string("resolution", "")) ?: d.resolution,
            framerate = Framerate.parse(o.string("framerate", "")) ?: d.framerate,
            qualityLevel = o.float("qualityLevel", d.qualityLevel),
            keepHdr = o.bool("keepHdr", d.keepHdr),
            videoEncoding = VideoEncodingChoice(
                codec = o.enum("videoCodec", d.videoEncoding.codec),
                sound = o.enum("videoSoundCodec", d.videoEncoding.sound),
                smoothSeeking = o.bool("smoothSeeking", d.videoEncoding.smoothSeeking),
            ),
            wholeEffects = o.obj("wholeEffects")?.let(ModelJson::effects) ?: d.wholeEffects,
            projectRatio = o.enum("projectRatio", d.projectRatio),
            projectFit = o.enum("projectFit", d.projectFit),
            normalizeAudio = o.bool("normalizeAudio", d.normalizeAudio),
            audioEffects = o.obj("audioEffects")?.let(ModelJson::audioEffects) ?: d.audioEffects,
            audioEncoding = o.obj("audioEncoding")?.let(ModelJson::audioEncoding) ?: d.audioEncoding,
            gif = o.obj("gif")?.let(ModelJson::gifSettings) ?: d.gif,
            imageEdit = o.obj("imageEdit")?.let(ModelJson::imageEdit) ?: d.imageEdit,
            audioClips = o.list("audioClips", d.audioClips) { (it as? Json.Obj)?.let(::audioClip) },
            textOverlays = o.list("textOverlays", d.textOverlays) { (it as? Json.Obj)?.let(ModelJson::textOverlay) },
            customCommand = o.string("customCommand", d.customCommand),
            isManualMode = o.bool("isManualMode", d.isManualMode),
            manualCommandOverride = o.string("manualCommandOverride", d.manualCommandOverride),
            commandFiles = o.list("commandFiles", d.commandFiles) { item ->
                (item as? Json.Obj)?.let { f ->
                    val alias = f.string("alias", "")
                    val uri = f.string("uri", "")
                    if (alias.isEmpty() || uri.isEmpty()) null else com.cuscus.ffmpeggui.core.command.CommandFile(alias, uri, f.string("name", alias))
                }
            },
            imageOverlays = o.list("imageOverlays", d.imageOverlays) { (it as? Json.Obj)?.let(::imageOverlay) },
            subtitleUri = o.stringOrNull("subtitleUri")?.let(Uri::parse),
            subtitleName = o.string("subtitleName", d.subtitleName),
            subtitleStyle = o.obj("subtitleStyle")?.let(ModelJson::subtitleStyle) ?: d.subtitleStyle,
            subtitleFileAllTexts = o.bool("subtitleFileAllTexts", d.subtitleFileAllTexts),
            subtitleSidecar = o.bool("subtitleSidecar", d.subtitleSidecar),
            spokenWords = o.list("spokenWords", emptyList<Pair<String, List<com.cuscus.ffmpeggui.core.subtitles.SpokenWord>>>()) { item ->
                val entry = item as? Json.Obj ?: return@list null
                val sourceId = entry.stringOrNull("source") ?: return@list null
                ModelJson.spokenWords(entry)?.let { sourceId to it }
            }.toMap(),
            useStreamCopy = o.bool("useStreamCopy", d.useStreamCopy),
            frameExtractionMode = o.enum("frameExtractionMode", d.frameExtractionMode),
            frameExtractionRate = o.float("frameExtractionRate", d.frameExtractionRate),
            frameExtractionTimecode = o.string("frameExtractionTimecode", d.frameExtractionTimecode),
            stabilize = o.bool("stabilize", d.stabilize),
            stabilizeShakiness = o.int("stabilizeShakiness", d.stabilizeShakiness),
            stabilizeSmoothing = o.int("stabilizeSmoothing", d.stabilizeSmoothing),
            splitMode = o.enum("splitMode", d.splitMode),
            splitValue = o.int("splitValue", d.splitValue),
            tags = o.obj("tags")?.let(ModelJson::metadataTags) ?: d.tags,
            coverUri = o.stringOrNull("coverUri")?.let(Uri::parse),
            openAbove = o.obj("openAbove")?.let(::openEditor),
            drafts = drafts(o),
            openAt = hops(o, "openAt").orEmpty(),
        )
    }

    fun write(s: EditorSource): Json.Obj = jsonObject {
        put("id", s.id)
        put("uri", s.uri.toString())
        put("fileName", s.fileName)
        put("info", s.info, ModelJson::write)
        put("originalUri", s.originalUri?.toString())
        put("nested", s.nested, ::writeNested)
        put("loudnessLufs", s.loudnessLufs)
    }

    /** A nested edit (see NestedEdit): its project written as a project's settings are, nested ones in it too. */
    private fun writeNested(n: NestedEdit): Json.Obj = jsonObject {
        put("kind", n.kind.name)
        put("fromUri", n.fromUri.toString())
        put("fromName", n.fromName)
        put("offsetMs", n.offsetMs)
        put("settings", write(n.settings))
    }

    /** A nested edit read back; null when it is of a kind this version does not know, or incomplete. */
    private fun nested(o: Json.Obj): NestedEdit? {
        val kind = com.cuscus.ffmpeggui.core.stack.NestedKind.named(o.stringOrNull("kind")) ?: return null
        val from = o.stringOrNull("fromUri") ?: return null
        val settings = o.obj("settings")?.let(::innerSettings) ?: return null
        return NestedEdit(
            kind = kind,
            fromUri = Uri.parse(from),
            fromName = o.string("fromName", ""),
            settings = settings,
            offsetMs = o.long("offsetMs", 0L),
        )
    }

    fun source(o: Json.Obj): EditorSource? {
        val id = o.stringOrNull("id") ?: return null
        val uri = o.stringOrNull("uri") ?: return null
        return EditorSource(
            id = id,
            uri = Uri.parse(uri),
            fileName = o.string("fileName", ""),
            info = o.objOrNull("info", null, ModelJson::mediaInfo),
            originalUri = o.stringOrNull("originalUri")?.let(Uri::parse),
            nested = o.obj("nested")?.let(::nested),
            loudnessLufs = o.doubleOrNull("loudnessLufs"),
        )
    }

    fun write(a: AudioClip): Json.Obj = jsonObject {
        put("id", a.id)
        put("uri", a.uri.toString())
        put("name", a.name)
        put("span", ModelJson.write(a.span))
        put("volume", a.volume)
        put("muted", a.muted)
        put("fadeInSeconds", a.fadeInSeconds)
        put("fadeOutSeconds", a.fadeOutSeconds)
        put("keepPitch", a.keepPitch)
        put("pitchSemitones", a.pitchSemitones)
        put("bassDb", a.bassDb)
        put("midDb", a.midDb)
        put("trebleDb", a.trebleDb)
        put("normalize", a.normalize)
        put("loudnessLufs", a.loudnessLufs)
        put("aiVoice", a.aiVoice)
        put("effects", ModelJson.write(a.effects))
        with(ModelJson) { putKeyframes(a.keyframes) }
        put("nested", a.nested, ::writeNested)
        put("stemOf", a.stemOf)
    }

    fun audioClip(o: Json.Obj): AudioClip? {
        val id = o.stringOrNull("id") ?: return null
        val uri = o.stringOrNull("uri") ?: return null
        val span = o.obj("span")?.let(ModelJson::soundSpan) ?: return null
        val d = AudioClip(id = id, uri = Uri.parse(uri), name = "", span = span)
        return d.copy(
            name = o.string("name", d.name),
            volume = o.float("volume", d.volume),
            muted = o.bool("muted", d.muted),
            fadeInSeconds = o.float("fadeInSeconds", d.fadeInSeconds),
            fadeOutSeconds = o.float("fadeOutSeconds", d.fadeOutSeconds),
            keepPitch = o.bool("keepPitch", d.keepPitch),
            pitchSemitones = o.float("pitchSemitones", d.pitchSemitones),
            bassDb = o.float("bassDb", d.bassDb),
            midDb = o.float("midDb", d.midDb),
            trebleDb = o.float("trebleDb", d.trebleDb),
            normalize = o.bool("normalize", d.normalize),
            loudnessLufs = o.doubleOrNull("loudnessLufs", d.loudnessLufs),
            aiVoice = o.stringOrNull("aiVoice"),
            effects = o.obj("effects")?.let(ModelJson::audioEffects) ?: AudioEffects.NONE,
            keyframes = ModelJson.keyframes(o),
            nested = o.obj("nested")?.let(::nested),
            stemOf = o.stringOrNull("stemOf"),
        )
    }

    fun write(i: ImageOverlay): Json.Obj = jsonObject {
        put("id", i.id)
        put("uri", i.uri?.toString())
        put("fileName", i.fileName)
        put("x", i.x)
        put("y", i.y)
        put("scaleW", i.scaleW)
        put("opacity", i.opacity)
        put("clipId", i.clipId)
        put("startMs", i.startMs)
        put("endMs", i.endMs)
        put("fadeInSeconds", i.fadeInSeconds)
        put("fadeOutSeconds", i.fadeOutSeconds)
        put("rotationDegrees", i.rotationDegrees)
        put("flipHorizontal", i.flipHorizontal)
        put("flipVertical", i.flipVertical)
        put("brightness", i.brightness)
        put("contrast", i.contrast)
        put("saturation", i.saturation)
        put("video", i.video, ModelJson::write)
        put("aspect", i.aspect)
        put("hasAudio", i.hasAudio)
        put("volume", i.volume)
        put("muted", i.muted)
        put("key", i.key, ModelJson::write)
        with(ModelJson) { putKeyframes(i.keyframes) }
        put("look", i.look.takeUnless { it == OverlayLook.NONE }, ModelJson::write)
        put("layer", i.layer)
        put("blend", i.blend)
        put("shape", i.shape, ::writeShape)
        put("effect", i.effect)
        put("hue", i.hue)
        put("shade", i.shade)
        put("lookSpeed", i.lookSpeed)
        put("lookAmount", i.lookAmount)
        put("hidden", i.hidden)
        put("locked", i.locked)
        put("stretch", i.stretch)
        put("nested", i.nested, ::writeNested)
    }

    fun writeShape(s: ShapeLayer): Json.Obj = jsonObject {
        put("kind", s.kind)
        put("fill", s.fill)
        put("fillColor", s.fillColor)
        put("gradientColor", s.gradientColor)
        put("gradientAngle", s.gradientAngle)
        put("outlineWidth", s.outlineWidth)
        put("outlineColor", s.outlineColor)
        put("aspect", s.aspect)
        put("roundness", s.roundness)
    }

    fun shapeLayer(o: Json.Obj): ShapeLayer {
        val d = ShapeLayer()
        return ShapeLayer(
            kind = o.enum("kind", d.kind),
            fill = o.enum("fill", d.fill),
            fillColor = o.long("fillColor", d.fillColor),
            gradientColor = o.long("gradientColor", d.gradientColor),
            gradientAngle = o.float("gradientAngle", d.gradientAngle),
            outlineWidth = o.float("outlineWidth", d.outlineWidth),
            outlineColor = o.long("outlineColor", d.outlineColor),
            aspect = o.float("aspect", d.aspect),
            roundness = o.float("roundness", d.roundness),
        )
    }

    fun imageOverlay(o: Json.Obj): ImageOverlay? {
        val id = o.stringOrNull("id") ?: return null
        val d = ImageOverlay(id = id)
        return ImageOverlay(
            id = id,
            uri = o.stringOrNull("uri")?.let(Uri::parse),
            fileName = o.string("fileName", d.fileName),
            x = o.float("x", d.x),
            y = o.float("y", d.y),
            scaleW = o.float("scaleW", d.scaleW),
            opacity = o.float("opacity", d.opacity),
            clipId = o.stringOrNull("clipId", d.clipId),
            startMs = o.long("startMs", d.startMs),
            endMs = o.longOrNull("endMs", d.endMs),
            fadeInSeconds = o.float("fadeInSeconds", d.fadeInSeconds),
            fadeOutSeconds = o.float("fadeOutSeconds", d.fadeOutSeconds),
            rotationDegrees = o.float("rotationDegrees", d.rotationDegrees),
            flipHorizontal = o.bool("flipHorizontal", d.flipHorizontal),
            flipVertical = o.bool("flipVertical", d.flipVertical),
            brightness = o.float("brightness", d.brightness),
            contrast = o.float("contrast", d.contrast),
            saturation = o.float("saturation", d.saturation),
            video = o.objOrNull("video", d.video, ModelJson::soundSpan),
            aspect = o.float("aspect", d.aspect),
            stretch = o.float("stretch", d.stretch),
            hasAudio = o.bool("hasAudio", d.hasAudio),
            volume = o.float("volume", d.volume),
            muted = o.bool("muted", d.muted),
            key = o.objOrNull("key", d.key, ModelJson::colorKey),
            keyframes = ModelJson.keyframes(o),
            look = o.objOrNull("look", null, ModelJson::overlayLook) ?: OverlayLook.NONE,
            layer = o.int("layer", d.layer),
            blend = LayerBlend.named(o.stringOrNull("blend")),
            shape = o.objOrNull("shape", d.shape, ::shapeLayer),
            effect = o.stringOrNull("effect", d.effect),
            hue = o.float("hue", d.hue),
            shade = o.float("shade", d.shade),
            lookSpeed = o.float("lookSpeed", d.lookSpeed),
            lookAmount = o.float("lookAmount", d.lookAmount),
            hidden = o.bool("hidden", d.hidden),
            locked = o.bool("locked", d.locked),
            nested = o.obj("nested")?.let(::nested),
        )
    }

    /**
     * Every file the project refers to: its footage, sounds, pictures,
     * subtitles and cover, what its nested edits were made of with every file
     * of their projects (opened again, they need them), and those of the
     * editors left open on top of it, and of its drafts.
     */
    fun uris(s: ConversionSettings): List<Uri> = (
        s.sources.map { it.uri } +
            (s.sources.map { it.nested } + s.audioClips.map { it.nested } + s.imageOverlays.map { it.nested })
                .flatMap { nested -> nested?.let { listOf(it.fromUri) + uris(it.settings) }.orEmpty() } +
            s.audioClips.map { it.uri } +
            s.imageOverlays.mapNotNull { it.uri } +
            listOfNotNull(s.subtitleUri, s.coverUri) +
            s.openAbove?.let { listOf(it.fromUri) + uris(it.settings) }.orEmpty() +
            s.drafts.flatMap { listOf(it.fromUri) + uris(it.settings) }
        ).distinct()

    /** [s] with every file URI passed through [map]. */
    fun mapUris(s: ConversionSettings, map: (Uri) -> Uri): ConversionSettings = s.copy(
        sources = s.sources.map { source ->
            source.copy(
                uri = map(source.uri),
                nested = source.nested?.let { mapNested(it, map) },
            )
        },
        audioClips = s.audioClips.map { it.copy(uri = map(it.uri), nested = it.nested?.let { n -> mapNested(n, map) }) },
        imageOverlays = s.imageOverlays.map { o -> (o.uri?.let { o.copy(uri = map(it)) } ?: o).copy(nested = o.nested?.let { mapNested(it, map) }) },
        subtitleUri = s.subtitleUri?.let(map),
        coverUri = s.coverUri?.let(map),
        openAbove = s.openAbove?.let { it.copy(fromUri = map(it.fromUri), settings = mapUris(it.settings, map)) },
        drafts = s.drafts.map { it.copy(fromUri = map(it.fromUri), settings = mapUris(it.settings, map)) },
    )

    private fun mapNested(n: NestedEdit, map: (Uri) -> Uri): NestedEdit = n.copy(fromUri = map(n.fromUri), settings = mapUris(n.settings, map))
}
