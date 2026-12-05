package com.example.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.sin

enum class MontageStyleTemplate(
    val key: String,
    val labelAr: String,
    val labelEn: String,
    val badgeAr: String,
    val badgeEn: String,
    val emoji: String
) {
    FILM(
        key = "film",
        labelAr = "قالب فيلم",
        labelEn = "Cinema Film",
        badgeAr = "فيلم سينمائي",
        badgeEn = "FEATURE FILM",
        emoji = "🎬"
    ),
    SERIES(
        key = "series",
        labelAr = "قالب مسلسل",
        labelEn = "TV Series",
        badgeAr = "مسلسل تلفزيوني",
        badgeEn = "TV SERIES",
        emoji = "📺"
    ),
    CLASSIC_CINEMA(
        key = "classic_cinema",
        labelAr = "سينما قديمة",
        labelEn = "Classic Cinema",
        badgeAr = "سينما كلاسيكية",
        badgeEn = "CLASSIC CINEMA",
        emoji = "🎞️"
    );

    fun localizedLabel(isArabic: Boolean): String = if (isArabic) labelAr else labelEn

    fun localizedBadge(isArabic: Boolean): String = if (isArabic) badgeAr else badgeEn

    companion object {
        fun fromKey(key: String?): MontageStyleTemplate =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: FILM
    }
}

data class MontageIntroSlide(
    val primaryText: String,
    val secondaryText: String = "",
    val tertiaryText: String = "",
    val isMandatoryBrand: Boolean = false
)

data class MontageCredits(
    val title: String = "",
    val leadActor: String = "",
    val leadActress: String = "",
    val actors: List<String> = emptyList(),
    val guests: String = "",
    val honorGuests: String = "",
    val director: String = "",
    val distributor: String = "",
    val episodeLabel: String = ""
) {
    companion object {
        const val MANDATORY_INTRO_OPENING = "omran Group للأنتاج الفنى تقدم"
        const val OUTRO_WITH_PREFIX = "كنتم مع"
        const val OUTRO_END_WORD = "النهاية"
    }

    fun resolvedTitle(): String = title.trim().ifBlank { "إنتاج خاص" }

    fun resolvedActors(): List<String> = actors
        .flatMap { it.split(",", "،", "\n") }
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()

    fun buildIntroCreditLines(): List<Pair<String, String>> = buildList {
        leadActor.trim().takeIf { it.isNotBlank() }?.let { add("بطولة الفنان" to it) }
        leadActress.trim().takeIf { it.isNotBlank() }?.let { add("بطولة الفنانة" to it) }
        resolvedActors().forEach { add("تمثيل" to it) }
        guests.trim().takeIf { it.isNotBlank() }?.let { add("الضيوف" to it) }
        honorGuests.trim().takeIf { it.isNotBlank() }?.let { add("ضيوف الشرف" to it) }
        director.trim().takeIf { it.isNotBlank() }?.let { add("المخرج" to it) }
        distributor.trim().takeIf { it.isNotBlank() }?.let { add("الموزع" to it) }
    }

    /**
     * All acting credits and production details are shown sequentially in the Opening Intro ONLY.
     */
    fun buildIntroSlides(template: MontageStyleTemplate): List<MontageIntroSlide> = buildList {
        // 1. Mandatory production house intro
        add(
            MontageIntroSlide(
                primaryText = MANDATORY_INTRO_OPENING,
                secondaryText = when (template) {
                    MontageStyleTemplate.FILM -> "عمل سينمائي متكامل"
                    MontageStyleTemplate.SERIES -> episodeLabel.trim().ifBlank { "مسلسل تلفزيوني" }
                    MontageStyleTemplate.CLASSIC_CINEMA -> "عرض كلاسيكي خاص"
                },
                isMandatoryBrand = true
            )
        )
        // 2. Work title card
        add(
            MontageIntroSlide(
                primaryText = resolvedTitle(),
                secondaryText = if (template == MontageStyleTemplate.SERIES && episodeLabel.isNotBlank()) {
                    episodeLabel.trim()
                } else {
                    template.badgeAr
                }
            )
        )
        // 3. Lead Actor & Lead Actress
        leadActor.trim().takeIf { it.isNotBlank() }?.let {
            add(MontageIntroSlide(primaryText = it, secondaryText = "بطولة الفنان"))
        }
        leadActress.trim().takeIf { it.isNotBlank() }?.let {
            add(MontageIntroSlide(primaryText = it, secondaryText = "بطولة الفنانة"))
        }
        // 4. Sequential Actors list (each artist appears sequentially one after another)
        resolvedActors().forEach { actorName ->
            add(MontageIntroSlide(primaryText = actorName, secondaryText = "تمثيل"))
        }
        // 5. Guests & Honor Guests
        val g = guests.trim()
        val h = honorGuests.trim()
        if (g.isNotBlank() || h.isNotBlank()) {
            add(
                MontageIntroSlide(
                    primaryText = if (g.isNotBlank()) "الضيوف: $g" else "ضيوف الشرف: $h",
                    secondaryText = if (g.isNotBlank() && h.isNotBlank()) "ضيوف الشرف: $h" else ""
                )
            )
        }
        // 6. Director & Distributor (in Opening Intro only)
        val dir = director.trim()
        val dist = distributor.trim()
        if (dir.isNotBlank() || dist.isNotBlank()) {
            add(
                MontageIntroSlide(
                    primaryText = if (dir.isNotBlank()) "إخراج: $dir" else "توزيع: $dist",
                    secondaryText = if (dir.isNotBlank() && dist.isNotBlank()) "توزيع: $dist" else ""
                )
            )
        }
    }

    /**
     * Ending slate shows ONLY: "كنتم مع" -> Film Title -> "النهاية".
     */
    fun buildEndSlateLines(): List<String> = listOf(
        OUTRO_WITH_PREFIX,
        resolvedTitle(),
        OUTRO_END_WORD
    )
}

data class MontageSceneInput(
    val id: String,
    val title: String,
    val mediaUri: String,
    val durationSec: Long = 0L,
    val soundtrackUrl: String = "",
    val soundtrackTitle: String = "",
    val originalVolume: Float = 1f,
    val musicVolume: Float = 0.85f
)

data class MontageRenderResult(
    val outputFile: File,
    val durationSec: Long,
    val template: MontageStyleTemplate,
    val credits: MontageCredits
)

/**
 * Full on-device Video Montage Assembler for Channel Content Studio:
 * - Mixes optional independent soundtrack per scene before merging
 * - Prepends mandatory "omran Group للأنتاج الفنى تقدم" + Cast Opening Intro card
 * - Applies Film / TV Series / Classic Vintage Cinema visual grading & frame overlays
 * - Appends styled End Credits with Lead Actor, Lead Actress, Guests, Honor Guests, Director & Distributor
 * - Stitches all sequences seamlessly via Media3 Transformer into a playable H.264 MP4
 */
object ChannelMontageRenderer {

    private const val WIDTH = 1280
    private const val HEIGHT = 720
    private const val FPS = 24
    private const val INTRO_DURATION_MS = 4500L
    private const val OUTRO_DURATION_MS = 4500L

    private val downloadClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun assembleAndExportMontage(
        context: Context,
        scenes: List<MontageSceneInput>,
        template: MontageStyleTemplate,
        credits: MontageCredits,
        onProgress: (Int) -> Unit = {}
    ): Result<MontageRenderResult> = runCatching {
        require(scenes.isNotEmpty()) { "يرجى إضافة مشهد واحد على الأقل للمونتاج" }
        val appCtx = context.applicationContext
        val workDir = File(appCtx.cacheDir, "vyora_montage_work").apply { mkdirs() }
        val outDir = File(appCtx.cacheDir, "vyora_montage_outputs").apply { mkdirs() }
        pruneOldFiles(outDir, 6L * 60L * 60L * 1000L)

        val tempFiles = mutableListOf<File>()
        val overlayBitmaps = mutableListOf<Bitmap>()

        onProgress(3)
        try {
            // 1. Download remote scenes & mix per-scene soundtracks before merging (5% -> 45%)
            val preparedSceneFiles = ArrayList<File>(scenes.size)
            val totalScenes = scenes.size.coerceAtLeast(1)

            for ((index, scene) in scenes.withIndex()) {
                coroutineContext.ensureActive()
                val basePct = 5 + ((index.toFloat() / totalScenes) * 40f).toInt()
                onProgress(basePct.coerceIn(5, 44))

                val localSceneUri = resolveSceneToLocalUri(appCtx, workDir, scene, tempFiles)
                val normalizedSceneFile = prepareSingleSceneWithSoundtrack(
                    context = appCtx,
                    workDir = workDir,
                    sceneIndex = index,
                    localSceneUri = localSceneUri,
                    scene = scene,
                    tempFiles = tempFiles
                )
                preparedSceneFiles.add(normalizedSceneFile)
            }

            // 2. Render Mandatory Sequential Intro Card & Minimal End Slate (45% -> 62%)
            onProgress(48)
            val introFile = File(workDir, "intro_${System.currentTimeMillis()}.mp4").also { tempFiles.add(it) }
            val outroFile = File(workDir, "outro_${System.currentTimeMillis()}.mp4").also { tempFiles.add(it) }
            val introDurationMs = resolveIntroDurationMs(credits, template)

            withContext(Dispatchers.Default) {
                renderTitleCardMp4(
                    outputFile = introFile,
                    isIntro = true,
                    template = template,
                    credits = credits,
                    durationMs = introDurationMs
                )
                onProgress(55)
                renderTitleCardMp4(
                    outputFile = outroFile,
                    isIntro = false,
                    template = template,
                    credits = credits,
                    durationMs = OUTRO_DURATION_MS
                )
            }
            onProgress(62)

            // 3. Build Media3 Transformer composition with template color grading & frame overlay
            val finalFile = File(outDir, "VYORA_MONTAGE_${System.currentTimeMillis()}.mp4")
            if (finalFile.exists()) finalFile.delete()

            val styleOverlay = createStyleFrameOverlayBitmap(template, credits)
            if (styleOverlay != null) overlayBitmaps.add(styleOverlay)

            stitchWithStyleOnMain(
                context = appCtx,
                introFile = introFile,
                sceneFiles = preparedSceneFiles,
                outroFile = outroFile,
                template = template,
                styleOverlayBitmap = styleOverlay,
                outputFile = finalFile,
                onProgress = { pct ->
                    onProgress((62 + pct * 0.36).toInt().coerceIn(62, 98))
                }
            )

            require(finalFile.exists() && finalFile.length() > 2048L) {
                "تعذر إخراج ملف المونتاج النهائي"
            }

            val totalDurationSec = withContext(Dispatchers.IO) {
                probeDurationSec(appCtx, Uri.fromFile(finalFile))
            }.coerceAtLeast(5L)

            onProgress(100)
            MontageRenderResult(
                outputFile = finalFile,
                durationSec = totalDurationSec,
                template = template,
                credits = credits
            )
        } finally {
            overlayBitmaps.forEach { if (!it.isRecycled) it.recycle() }
            tempFiles.forEach { runCatching { if (it.exists()) it.delete() } }
        }
    }

    suspend fun saveMontageFileToPhone(
        context: Context,
        sourceFile: File,
        displayTitle: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.length() > 1024L) { "ملف الفيديو غير موجود" }
            val safeName = displayTitle.trim()
                .replace(Regex("[^a-zA-Z0-9\\u0600-\\u06FF_-]"), "_")
                .take(40)
                .ifBlank { "VYORA_Montage" }
            val fileName = "${safeName}_${System.currentTimeMillis()}.mp4"
            saveFileViaMediaStore(context.applicationContext, sourceFile, fileName)
        }
    }

    suspend fun downloadRemoteVideoAndSaveToPhone(
        context: Context,
        videoUrl: String,
        displayTitle: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            require(videoUrl.startsWith("https://")) { "رابط الفيديو غير صالح" }
            val appCtx = context.applicationContext
            val tmpDir = File(appCtx.cacheDir, "vyora_montage_dl").apply { mkdirs() }
            val tmpFile = File(tmpDir, "dl_${System.currentTimeMillis()}.mp4")
            try {
                downloadToFile(videoUrl, tmpFile)
                val safeName = displayTitle.trim()
                    .replace(Regex("[^a-zA-Z0-9\\u0600-\\u06FF_-]"), "_")
                    .take(40)
                    .ifBlank { "VYORA_Montage" }
                saveFileViaMediaStore(appCtx, tmpFile, "${safeName}_${System.currentTimeMillis()}.mp4")
            } finally {
                runCatching { if (tmpFile.exists()) tmpFile.delete() }
            }
        }
    }

    private suspend fun resolveSceneToLocalUri(
        context: Context,
        workDir: File,
        scene: MontageSceneInput,
        tempFiles: MutableList<File>
    ): Uri {
        val raw = scene.mediaUri.trim()
        if (raw.startsWith("http://") || raw.startsWith("https://")) {
            val dlFile = File(workDir, "scene_src_${scene.id.hashCode()}_${System.currentTimeMillis()}.mp4")
            tempFiles.add(dlFile)
            withContext(Dispatchers.IO) {
                downloadToFile(raw, dlFile)
            }
            return Uri.fromFile(dlFile)
        }
        return Uri.parse(raw)
    }

    @OptIn(UnstableApi::class)
    private suspend fun prepareSingleSceneWithSoundtrack(
        context: Context,
        workDir: File,
        sceneIndex: Int,
        localSceneUri: Uri,
        scene: MontageSceneInput,
        tempFiles: MutableList<File>
    ): File {
        val mixedUri = if (scene.soundtrackUrl.isNotBlank() || scene.originalVolume < 0.99f) {
            VideoAudioMixer.composeVideoIfNeeded(
                context = context,
                inputVideoUri = localSceneUri,
                filterPreset = FaceFilterPreset.NONE,
                audioUrl = scene.soundtrackUrl,
                originalVolume = scene.originalVolume,
                musicVolume = scene.musicVolume
            ).getOrElse { localSceneUri }
        } else {
            localSceneUri
        }
        if (mixedUri != localSceneUri && mixedUri.scheme == "file") {
            mixedUri.path?.let { tempFiles.add(File(it)) }
        }

        // Normalize resolution (1280x720) & ensure audio track exists so sequence stitching never fails
        val outFile = File(workDir, "scene_norm_${sceneIndex}_${System.currentTimeMillis()}.mp4")
        tempFiles.add(outFile)
        val hasAudio = withContext(Dispatchers.IO) { probeHasAudio(context, mixedUri) }

        val videoEffects = listOf<Effect>(
            Presentation.createForWidthAndHeight(WIDTH, HEIGHT, Presentation.LAYOUT_SCALE_TO_FIT)
        )
        val sceneItemBuilder = EditedMediaItem.Builder(MediaItem.fromUri(mixedUri))
            .setEffects(Effects(emptyList(), videoEffects))
        if (!hasAudio) {
            sceneItemBuilder.setRemoveAudio(true)
        }
        val editedScene = sceneItemBuilder.build()

        val sequences = mutableListOf<EditedMediaItemSequence>()
        if (hasAudio) {
            sequences.add(EditedMediaItemSequence.withAudioAndVideoFrom(listOf(editedScene)))
        } else {
            sequences.add(EditedMediaItemSequence.withVideoFrom(listOf(editedScene)))
            // Add a short silent AAC bed matching scene duration so all sequence items share audio+video tracks
            val durMs = withContext(Dispatchers.IO) { probeDurationMs(context, mixedUri) }.coerceIn(1000L, 7_200_000L)
            val silentAudioFile = File(workDir, "silent_${sceneIndex}_${System.currentTimeMillis()}.mp4").also {
                tempFiles.add(it)
            }
            withContext(Dispatchers.Default) {
                renderSilentAudioBedMp4(silentAudioFile, durMs)
            }
            val silentAudioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(silentAudioFile)))
                .setRemoveVideo(true)
                .build()
            sequences.add(EditedMediaItemSequence.withAudioFrom(listOf(silentAudioItem)))
        }

        runCompositionTransformerOnMain(
            context = context,
            composition = Composition.Builder(sequences).build(),
            outputFile = outFile,
            onProgress = {}
        )
        return outFile
    }

    @OptIn(UnstableApi::class)
    private suspend fun stitchWithStyleOnMain(
        context: Context,
        introFile: File,
        sceneFiles: List<File>,
        outroFile: File,
        template: MontageStyleTemplate,
        styleOverlayBitmap: Bitmap?,
        outputFile: File,
        onProgress: (Int) -> Unit
    ) {
        val sceneEffects = buildTemplateVideoEffects(template, styleOverlayBitmap)

        val introItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(introFile))).build()
        val sceneItems = sceneFiles.map { f ->
            EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(f)))
                .setEffects(Effects(emptyList(), sceneEffects))
                .build()
        }
        val outroItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(outroFile))).build()

        val fullList = buildList {
            add(introItem)
            addAll(sceneItems)
            add(outroItem)
        }
        val sequence = EditedMediaItemSequence.withAudioAndVideoFrom(fullList)
        val composition = Composition.Builder(listOf(sequence)).build()

        runCompositionTransformerOnMain(
            context = context,
            composition = composition,
            outputFile = outputFile,
            onProgress = onProgress
        )
    }

    @OptIn(UnstableApi::class)
    private fun buildTemplateVideoEffects(
        template: MontageStyleTemplate,
        overlayBitmap: Bitmap?
    ): List<Effect> = buildList {
        when (template) {
            MontageStyleTemplate.FILM -> {
                add(Contrast(0.18f))
                add(HslAdjustment.Builder().adjustSaturation(8f).build())
            }
            MontageStyleTemplate.SERIES -> {
                add(
                    RgbAdjustment.Builder()
                        .setRedScale(1.06f)
                        .setGreenScale(1.02f)
                        .setBlueScale(0.95f)
                        .build()
                )
                add(Contrast(0.10f))
            }
            MontageStyleTemplate.CLASSIC_CINEMA -> {
                add(RgbFilter.createGrayscaleFilter())
                add(
                    RgbAdjustment.Builder()
                        .setRedScale(1.16f)
                        .setGreenScale(1.02f)
                        .setBlueScale(0.76f)
                        .build()
                )
                add(Contrast(0.26f))
            }
        }
        if (overlayBitmap != null) {
            val settings = StaticOverlaySettings.Builder()
                .setOverlayFrameAnchor(0f, 0f)
                .setBackgroundFrameAnchor(0f, 0f)
                .build()
            add(OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlayBitmap, settings))))
        }
    }

    private fun createStyleFrameOverlayBitmap(
        template: MontageStyleTemplate,
        credits: MontageCredits
    ): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (template) {
            MontageStyleTemplate.FILM -> {
                // Widescreen cinema 2.39:1 top and bottom matte bars + subtle corner stamp
                val barHeight = 76f
                paint.color = Color.BLACK
                canvas.drawRect(0f, 0f, WIDTH.toFloat(), barHeight, paint)
                canvas.drawRect(0f, HEIGHT - barHeight, WIDTH.toFloat(), HEIGHT.toFloat(), paint)

                paint.color = Color.argb(120, 212, 175, 55)
                paint.strokeWidth = 2f
                canvas.drawLine(0f, barHeight, WIDTH.toFloat(), barHeight, paint)
                canvas.drawLine(0f, HEIGHT - barHeight, WIDTH.toFloat(), HEIGHT - barHeight, paint)

                val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(185, 255, 224, 130)
                    textSize = 22f
                    typeface = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD)
                }
                canvas.drawText("omran Group • فيلم", 34f, 46f, badgePaint)
            }
            MontageStyleTemplate.SERIES -> {
                // Broadcast drama subtle dark vignette edges + Series episode tag
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 6f
                    color = Color.argb(90, 56, 189, 248)
                }
                canvas.drawRect(3f, 3f, WIDTH - 3f, HEIGHT - 3f, borderPaint)

                val pillRect = RectF(28f, 24f, 310f, 70f)
                paint.color = Color.argb(150, 12, 20, 42)
                canvas.drawRoundRect(pillRect, 20f, 20f, paint)
                val label = credits.episodeLabel.trim().ifBlank { "omran Group • مسلسل" }
                val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(125, 211, 252)
                    textSize = 22f
                    typeface = Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD)
                }
                canvas.drawText(label.take(26), 46f, 55f, txtPaint)
            }
            MontageStyleTemplate.CLASSIC_CINEMA -> {
                // Vintage oval projector vignette + classic silver-sepia scratches & borders
                val vignette = RadialGradient(
                    WIDTH / 2f, HEIGHT / 2f, WIDTH * 0.62f,
                    intArrayOf(Color.TRANSPARENT, Color.argb(60, 40, 28, 12), Color.argb(190, 18, 12, 6)),
                    floatArrayOf(0.45f, 0.80f, 1.0f),
                    Shader.TileMode.CLAMP
                )
                paint.shader = vignette
                canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
                paint.shader = null

                // Subtle vertical celluloid reel scratch lines
                val scratchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(55, 255, 240, 210)
                    strokeWidth = 1.6f
                }
                canvas.drawLine(142f, 0f, 144f, HEIGHT.toFloat(), scratchPaint)
                canvas.drawLine(WIDTH - 190f, 0f, WIDTH - 188f, HEIGHT.toFloat(), scratchPaint)

                // Classic double frame border
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                    color = Color.argb(145, 232, 204, 152)
                }
                canvas.drawRect(22f, 22f, WIDTH - 22f, HEIGHT - 22f, framePaint)
                framePaint.strokeWidth = 1.8f
                canvas.drawRect(32f, 32f, WIDTH - 32f, HEIGHT - 32f, framePaint)
            }
        }
        return bmp
    }

    private fun renderTitleCardMp4(
        outputFile: File,
        isIntro: Boolean,
        template: MontageStyleTemplate,
        credits: MontageCredits,
        durationMs: Long
    ) {
        if (outputFile.exists()) outputFile.delete()
        val totalFrames = ((durationMs * FPS) / 1000L).toInt().coerceAtLeast(FPS)
        val frameDurationUs = 1_000_000L / FPS.toLong()
        val totalDurationUs = totalFrames * frameDurationUs

        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 2_800_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, 44_100, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 8192)
        }

        val videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val audioEncoder = runCatching { MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC) }.getOrNull()
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        var inputSurface: android.view.Surface? = null
        var videoTrack = -1
        var audioTrack = -1
        var muxerStarted = false
        var videoFormatReady = false
        var audioFormatReady = audioEncoder == null

        val pendingVideo = mutableListOf<Pair<ByteBuffer, MediaCodec.BufferInfo>>()
        val pendingAudio = mutableListOf<Pair<ByteBuffer, MediaCodec.BufferInfo>>()

        fun maybeStartMuxer() {
            if (!muxerStarted && videoFormatReady && audioFormatReady) {
                muxer.start()
                muxerStarted = true
                pendingVideo.forEach { (b, info) -> muxer.writeSampleData(videoTrack, b, info) }
                pendingVideo.clear()
                if (audioTrack >= 0) {
                    pendingAudio.forEach { (b, info) -> muxer.writeSampleData(audioTrack, b, info) }
                }
                pendingAudio.clear()
            }
        }

        try {
            videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            audioEncoder?.let { ae ->
                runCatching {
                    ae.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    ae.start()
                }.onFailure { audioFormatReady = true }
            }

            val vInfo = MediaCodec.BufferInfo()
            val aInfo = MediaCodec.BufferInfo()
            var emittedFrames = 0L
            var lastPts = -1L

            fun drainVideo(eos: Boolean) {
                if (eos) videoEncoder.signalEndOfInputStream()
                while (true) {
                    val idx = videoEncoder.dequeueOutputBuffer(vInfo, 10_000L)
                    if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!eos) break
                    } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        videoTrack = muxer.addTrack(videoEncoder.outputFormat)
                        videoFormatReady = true
                        maybeStartMuxer()
                    } else if (idx >= 0) {
                        val buf = videoEncoder.getOutputBuffer(idx)
                        if (buf != null && vInfo.size > 0 && (vInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val safePts = max(lastPts + 1L, emittedFrames * frameDurationUs)
                            lastPts = safePts
                            emittedFrames++
                            val copyInfo = MediaCodec.BufferInfo().apply {
                                set(0, vInfo.size, safePts, vInfo.flags)
                            }
                            buf.position(vInfo.offset)
                            buf.limit(vInfo.offset + vInfo.size)
                            if (muxerStarted) {
                                muxer.writeSampleData(videoTrack, buf, copyInfo)
                            } else {
                                val clone = ByteBuffer.allocate(vInfo.size).apply {
                                    put(buf)
                                    flip()
                                }
                                pendingVideo.add(clone to copyInfo)
                            }
                        }
                        videoEncoder.releaseOutputBuffer(idx, false)
                        if ((vInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            for (i in 0 until totalFrames) {
                val p = i.toFloat() / (totalFrames - 1).coerceAtLeast(1).toFloat()
                val canvas = inputSurface.lockCanvas(null)
                try {
                    drawStyledTitleSlateFrame(
                        canvas = canvas,
                        progress = p,
                        isIntro = isIntro,
                        template = template,
                        credits = credits
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainVideo(eos = false)
            }
            drainVideo(eos = true)

            if (audioEncoder != null && !audioFormatReady) {
                val sampleRate = 44_100
                val samplesPerFrame = 1024
                val zeroPcm = ByteArray(samplesPerFrame * 2)
                val audioStepUs = (samplesPerFrame * 1_000_000L) / sampleRate
                var audioPtsUs = 0L
                var sentEos = false

                while (true) {
                    if (!sentEos) {
                        val inIdx = audioEncoder.dequeueInputBuffer(5_000L)
                        if (inIdx >= 0) {
                            val inBuf = audioEncoder.getInputBuffer(inIdx)
                            if (audioPtsUs >= totalDurationUs) {
                                audioEncoder.queueInputBuffer(inIdx, 0, 0, audioPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sentEos = true
                            } else if (inBuf != null) {
                                inBuf.clear()
                                inBuf.put(zeroPcm)
                                audioEncoder.queueInputBuffer(inIdx, 0, zeroPcm.size, audioPtsUs, 0)
                                audioPtsUs += audioStepUs
                            }
                        }
                    }

                    val outIdx = audioEncoder.dequeueOutputBuffer(aInfo, 5_000L)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (sentEos) continue else break
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        audioTrack = muxer.addTrack(audioEncoder.outputFormat)
                        audioFormatReady = true
                        maybeStartMuxer()
                    } else if (outIdx >= 0) {
                        val outBuf = audioEncoder.getOutputBuffer(outIdx)
                        if (outBuf != null && aInfo.size > 0 && (aInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && audioTrack >= 0) {
                            val copyInfo = MediaCodec.BufferInfo().apply {
                                set(0, aInfo.size, aInfo.presentationTimeUs, aInfo.flags)
                            }
                            outBuf.position(aInfo.offset)
                            outBuf.limit(aInfo.offset + aInfo.size)
                            if (muxerStarted) {
                                muxer.writeSampleData(audioTrack, outBuf, copyInfo)
                            } else {
                                val clone = ByteBuffer.allocate(aInfo.size).apply {
                                    put(outBuf)
                                    flip()
                                }
                                pendingAudio.add(clone to copyInfo)
                            }
                        }
                        audioEncoder.releaseOutputBuffer(outIdx, false)
                        if ((aInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            } else {
                audioFormatReady = true
                maybeStartMuxer()
            }
        } finally {
            runCatching { inputSurface?.release() }
            runCatching { videoEncoder.stop() }
            runCatching { videoEncoder.release() }
            audioEncoder?.let {
                runCatching { it.stop() }
                runCatching { it.release() }
            }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun drawStyledTitleSlateFrame(
        canvas: Canvas,
        progress: Float,
        isIntro: Boolean,
        template: MontageStyleTemplate,
        credits: MontageCredits
    ) {
        val bgColors = when (template) {
            MontageStyleTemplate.FILM -> intArrayOf(Color.rgb(6, 10, 22), Color.rgb(18, 22, 40), Color.rgb(4, 6, 12))
            MontageStyleTemplate.SERIES -> intArrayOf(Color.rgb(14, 10, 32), Color.rgb(34, 18, 56), Color.rgb(10, 12, 26))
            MontageStyleTemplate.CLASSIC_CINEMA -> intArrayOf(Color.rgb(26, 20, 14), Color.rgb(46, 35, 22), Color.rgb(16, 12, 8))
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
                bgColors, null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

        // Subtle animated radial aura + border frame matching template
        val accentColor = when (template) {
            MontageStyleTemplate.FILM -> Color.rgb(245, 196, 81)
            MontageStyleTemplate.SERIES -> Color.rgb(56, 189, 248)
            MontageStyleTemplate.CLASSIC_CINEMA -> Color.rgb(228, 198, 140)
        }
        val pulse = 0.85f + 0.15f * sin(progress * Math.PI * 2.0).toFloat()
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                WIDTH / 2f, HEIGHT / 2f, 440f * pulse,
                intArrayOf(Color.argb(42, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), glowPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (template == MontageStyleTemplate.CLASSIC_CINEMA) 4f else 2.5f
            color = Color.argb(145, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        }
        canvas.drawRoundRect(RectF(36f, 36f, WIDTH - 36f, HEIGHT - 36f), 20f, 20f, borderPaint)

        if (isIntro) {
            val slides = credits.buildIntroSlides(template)
            val totalSlides = slides.size.coerceAtLeast(1)
            val rawIdx = (progress * totalSlides).toInt().coerceIn(0, totalSlides - 1)
            val sliceStart = rawIdx.toFloat() / totalSlides
            val sliceLen = 1f / totalSlides
            val localP = ((progress - sliceStart) / sliceLen).coerceIn(0f, 1f)
            val fadeIn = (localP / 0.22f).coerceIn(0f, 1f)
            val fadeOut = ((1f - localP) / 0.14f).coerceIn(0f, 1f)
            val alpha = (fadeIn * fadeOut * 255f).toInt().coerceIn(0, 255)
            val slide = slides[rawIdx]

            if (slide.isMandatoryBrand) {
                drawCenteredRtlText(
                    canvas = canvas,
                    text = slide.primaryText,
                    centerY = HEIGHT * 0.40f,
                    textSizePx = 54f,
                    color = accentColor,
                    alpha = alpha,
                    bold = true
                )
                if (slide.secondaryText.isNotBlank()) {
                    drawCenteredRtlText(
                        canvas = canvas,
                        text = slide.secondaryText,
                        centerY = HEIGHT * 0.55f,
                        textSizePx = 28f,
                        color = Color.argb(230, 240, 240, 245),
                        alpha = alpha,
                        bold = false
                    )
                }
            } else if (slide.secondaryText.isNotBlank() && !slide.primaryText.contains(":")) {
                // Role label above + Artist/Work Name below
                drawCenteredRtlText(
                    canvas = canvas,
                    text = slide.secondaryText,
                    centerY = HEIGHT * 0.34f,
                    textSizePx = 30f,
                    color = accentColor,
                    alpha = alpha,
                    bold = false
                )
                drawCenteredRtlText(
                    canvas = canvas,
                    text = slide.primaryText,
                    centerY = HEIGHT * 0.47f,
                    textSizePx = 56f,
                    color = Color.WHITE,
                    alpha = alpha,
                    bold = true
                )
            } else {
                drawCenteredRtlText(
                    canvas = canvas,
                    text = slide.primaryText,
                    centerY = HEIGHT * 0.38f,
                    textSizePx = 42f,
                    color = Color.WHITE,
                    alpha = alpha,
                    bold = true
                )
                if (slide.secondaryText.isNotBlank()) {
                    drawCenteredRtlText(
                        canvas = canvas,
                        text = slide.secondaryText,
                        centerY = HEIGHT * 0.54f,
                        textSizePx = 34f,
                        color = accentColor,
                        alpha = alpha,
                        bold = true
                    )
                }
            }
        } else {
            // Outro: Strictly "كنتم مع" + Work Title + "النهاية" ONLY
            val endLines = credits.buildEndSlateLines()
            val headerAlpha = ((progress / 0.20f).coerceIn(0f, 1f) * 255).toInt().coerceIn(0, 255)
            val titleAlpha = (((progress - 0.12f) / 0.22f).coerceIn(0f, 1f) * 255).toInt().coerceIn(0, 255)
            val endAlpha = (((progress - 0.42f) / 0.24f).coerceIn(0f, 1f) * 255).toInt().coerceIn(0, 255)

            drawCenteredRtlText(
                canvas = canvas,
                text = endLines.getOrElse(0) { MontageCredits.OUTRO_WITH_PREFIX },
                centerY = HEIGHT * 0.26f,
                textSizePx = 36f,
                color = accentColor,
                alpha = headerAlpha,
                bold = false
            )
            drawCenteredRtlText(
                canvas = canvas,
                text = endLines.getOrElse(1) { credits.resolvedTitle() },
                centerY = HEIGHT * 0.40f,
                textSizePx = 56f,
                color = Color.WHITE,
                alpha = titleAlpha,
                bold = true
            )
            drawCenteredRtlText(
                canvas = canvas,
                text = endLines.getOrElse(2) { MontageCredits.OUTRO_END_WORD },
                centerY = HEIGHT * 0.62f,
                textSizePx = 46f,
                color = accentColor,
                alpha = endAlpha,
                bold = true
            )
        }
    }

    internal fun resolveIntroDurationMs(credits: MontageCredits, template: MontageStyleTemplate): Long {
        val slidesCount = credits.buildIntroSlides(template).size
        return (slidesCount * 1900L).coerceIn(INTRO_DURATION_MS, 24_000L)
    }

    private fun drawCenteredRtlText(
        canvas: Canvas,
        text: String,
        centerY: Float,
        textSizePx: Float,
        color: Int,
        alpha: Int,
        bold: Boolean
    ) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.alpha = alpha.coerceIn(0, 255)
            this.textSize = textSizePx
            this.typeface = if (bold) Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD) else Typeface.DEFAULT
        }
        val maxWidth = (WIDTH - 140).coerceAtLeast(300)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate((WIDTH - maxWidth) / 2f, centerY)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun renderSilentAudioBedMp4(outputFile: File, durationMs: Long) {
        if (outputFile.exists()) outputFile.delete()
        val totalDurationUs = durationMs.coerceAtLeast(1000L) * 1000L
        val sampleRate = 44_100
        val samplesPerFrame = 1024
        val zeroPcm = ByteArray(samplesPerFrame * 2)
        val audioStepUs = (samplesPerFrame * 1_000_000L) / sampleRate
        val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 8192)
        }
        val audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var muxerStarted = false
        try {
            audioEncoder.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioEncoder.start()
            val info = MediaCodec.BufferInfo()
            var ptsUs = 0L
            var sentEos = false
            while (true) {
                if (!sentEos) {
                    val inIdx = audioEncoder.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = audioEncoder.getInputBuffer(inIdx)
                        if (ptsUs >= totalDurationUs) {
                            audioEncoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sentEos = true
                        } else if (inBuf != null) {
                            inBuf.clear()
                            inBuf.put(zeroPcm)
                            audioEncoder.queueInputBuffer(inIdx, 0, zeroPcm.size, ptsUs, 0)
                            ptsUs += audioStepUs
                        }
                    }
                }
                val outIdx = audioEncoder.dequeueOutputBuffer(info, 5_000L)
                if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (sentEos) continue else break
                } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(audioEncoder.outputFormat)
                    muxer.start()
                    muxerStarted = true
                } else if (outIdx >= 0) {
                    val outBuf = audioEncoder.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        muxer.writeSampleData(track, outBuf, info)
                    }
                    audioEncoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        } finally {
            runCatching { audioEncoder.stop() }
            runCatching { audioEncoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runCompositionTransformerOnMain(
        context: Context,
        composition: Composition,
        outputFile: File,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main) {
        val mainHandler = Handler(Looper.getMainLooper())
        val progressHolder = ProgressHolder()

        suspendCancellableCoroutine<Unit> { cont ->
            var finished = false
            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder()
                        .setBitrate(VyoraVideoCompressor.CHANNEL_TARGET_BITRATE_BPS)
                        .build()
                )
                .setEnableFallback(true)
                .build()
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setEncoderFactory(encoderFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(comp: Composition, exportResult: ExportResult) {
                        finished = true
                        mainHandler.removeCallbacksAndMessages(null)
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        comp: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        finished = true
                        mainHandler.removeCallbacksAndMessages(null)
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                })
                .build()

            val poller = object : Runnable {
                override fun run() {
                    if (finished || !cont.isActive) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(progressHolder.progress.coerceIn(0, 100))
                    }
                    mainHandler.postDelayed(this, 200L)
                }
            }

            cont.invokeOnCancellation {
                finished = true
                mainHandler.removeCallbacks(poller)
                runCatching { transformer.cancel() }
            }

            transformer.start(composition, outputFile.absolutePath)
            mainHandler.postDelayed(poller, 200L)
        }
    }

    private fun downloadToFile(url: String, target: File) {
        val req = Request.Builder().url(url).get().build()
        downloadClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("Empty body")
            body.byteStream().use { input ->
                FileOutputStream(target).use { out ->
                    input.copyTo(out, 32 * 1024)
                    out.flush()
                }
            }
        }
    }

    private fun saveFileViaMediaStore(context: Context, sourceFile: File, displayName: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/VYORA")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("تعذر حفظ الفيديو في الاستوديو")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, 64 * 1024)
                }
                out.flush()
            } ?: throw IllegalStateException("تعذر فتح ملف الحفظ")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
            }
            return uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    private fun probeHasAudio(context: Context, uri: Uri): Boolean {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            val meta = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            meta == null || meta.equals("yes", ignoreCase = true)
        } catch (_: Exception) {
            true
        } finally {
            runCatching { r.release() }
        }
    }

    private fun probeDurationMs(context: Context, uri: Uri): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 3_000L
        } catch (_: Exception) {
            3_000L
        } finally {
            runCatching { r.release() }
        }
    }

    private fun probeDurationSec(context: Context, uri: Uri): Long =
        (probeDurationMs(context, uri) / 1000L).coerceAtLeast(1L)

    private fun pruneOldFiles(dir: File, maxAgeMs: Long) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < cutoff) {
                runCatching { f.delete() }
            }
        }
    }
}
