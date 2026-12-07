package com.example.ui.player

import android.content.Context
import java.io.File

enum class Anime4KMode(val shortLabel: String) {
    OFF("Off"),
    A("Mode A"),
    B("Mode B"),
    C("Mode C"),
    A_PLUS("A+"),
    B_PLUS("B+"),
    C_PLUS("C+"),
    ARTCNN("ArtCNN"),
}

enum class Anime4KQuality(val suffix: String) {
    FAST("S"),
    BALANCED("M"),
    HIGH("L"),
}

data class Anime4KFilterConfig(
    val mode: Anime4KMode = Anime4KMode.A,
    val quality: Anime4KQuality = Anime4KQuality.BALANCED,
    val darken: Boolean = true,
    val thin: Boolean = true,
    val deblur: Boolean = false,
)

/**
 * Manages bundled Anime4K & ArtCNN GLSL shaders (from mpvRx) in internal storage
 * and builds the ordered `glsl-shaders` pipeline for libmpv.
 */
class Anime4KManager(private val context: Context) {

    companion object {
        private const val ASSET_DIRECTORY = "shaders/anime4k"
        private const val INSTALL_DIRECTORY = "shaders/anime4k"

        val requiredFiles = listOf(
            "Anime4K_Clamp_Highlights.glsl",
            "Anime4K_AutoDownscalePre_x2.glsl",
            "Anime4K_Restore_CNN_S.glsl",
            "Anime4K_Restore_CNN_M.glsl",
            "Anime4K_Restore_CNN_L.glsl",
            "Anime4K_Restore_CNN_Soft_S.glsl",
            "Anime4K_Restore_CNN_Soft_M.glsl",
            "Anime4K_Restore_CNN_Soft_L.glsl",
            "Anime4K_Upscale_CNN_x2_S.glsl",
            "Anime4K_Upscale_CNN_x2_M.glsl",
            "Anime4K_Upscale_CNN_x2_L.glsl",
            "Anime4K_Upscale_Denoise_CNN_x2_S.glsl",
            "Anime4K_Upscale_Denoise_CNN_x2_M.glsl",
            "Anime4K_Upscale_Denoise_CNN_x2_L.glsl",
            "Anime4K_Darken_Fast.glsl",
            "Anime4K_Darken_HQ.glsl",
            "Anime4K_Darken_VeryFast.glsl",
            "Anime4K_Thin_Fast.glsl",
            "Anime4K_Thin_HQ.glsl",
            "Anime4K_Thin_VeryFast.glsl",
            "Anime4K_Deblur_DoG.glsl",
            "Anime4K_Deblur_Original.glsl",
            "Ani4Kv2_ArtCNN_C4F32_i2_CMP.glsl",
        )
    }

    private val shaderDir = File(context.filesDir, INSTALL_DIRECTORY)

    @Volatile
    private var initialized = false

    fun ensureInitialized(): Boolean {
        if (initialized && requiredFiles.all { File(shaderDir, it).let { f -> f.exists() && f.length() > 0L } }) {
            return true
        }
        return runCatching {
            if (!shaderDir.exists() && !shaderDir.mkdirs()) {
                return false
            }
            for (fileName in requiredFiles) {
                val dest = File(shaderDir, fileName)
                if (!dest.exists() || dest.length() == 0L) {
                    context.assets.open("$ASSET_DIRECTORY/$fileName").use { input ->
                        dest.outputStream().use { out ->
                            input.copyTo(out)
                        }
                    }
                }
            }
            initialized = requiredFiles.all { File(shaderDir, it).let { f -> f.exists() && f.length() > 0L } }
            initialized
        }.getOrDefault(false)
    }

    fun buildShaderChain(config: Anime4KFilterConfig): List<String> {
        if (config.mode == Anime4KMode.OFF) return emptyList()
        if (!ensureInitialized()) return emptyList()

        val q = config.quality.suffix
        val files = mutableListOf<File>()
        files += File(shaderDir, "Anime4K_Clamp_Highlights.glsl")

        when (config.mode) {
            Anime4KMode.A -> {
                files += File(shaderDir, "Anime4K_Restore_CNN_$q.glsl")
                files += File(shaderDir, "Anime4K_Upscale_CNN_x2_$q.glsl")
                files += File(shaderDir, "Anime4K_AutoDownscalePre_x2.glsl")
                files += File(shaderDir, "Anime4K_Upscale_CNN_x2_$q.glsl")
            }
            Anime4KMode.B -> {
                files += File(shaderDir, "Anime4K_Restore_CNN_Soft_$q.glsl")
                files += File(shaderDir, "Anime4K_Upscale_CNN_x2_$q.glsl")
                files += File(shaderDir, "Anime4K_AutoDownscalePre_x2.glsl")
                files += File(shaderDir, "Anime4K_Upscale_CNN_x2_$q.glsl")
            }
            Anime4KMode.C -> {
                files += File(shaderDir, "Anime4K_Upscale_Denoise_CNN_x2_$q.glsl")
                files += File(shaderDir, "Anime4K_AutoDownscalePre_x2.glsl")
                files += File(shaderDir, "Anime4K_Upscale_CNN_x2_$q.glsl")
            }
            Anime4KMode.A_PLUS -> {
                files += File(shaderDir, "Anime4K_Restore_CNN_$q.glsl")
                files += File(shaderDir, "Anime4K_Upscale_CNN_x2_$q.glsl")
                files += File(shaderDir, "Anime4K_AutoDownscalePre_x2.glsl")
                files += File(shaderDir, "Anime4K_Restore_CNN_$q.glsl")
                files += File(shaderDir, "Anime4K_Upscale_CNN_x2_$q.glsl")
            }
            Anime4KMode.B_PLUS -> {
                files += File(shaderDir, "Anime4K_Restore_CNN_Soft_$q.glsl")
                files += File(shaderDir, "Anime4K_Upscale_CNN_x2_$q.glsl")
                files += File(shaderDir, "Anime4K_AutoDownscalePre_x2.glsl")
                files += File(shaderDir, "Anime4K_Restore_CNN_Soft_$q.glsl")
                files += File(shaderDir, "Anime4K_Upscale_CNN_x2_$q.glsl")
            }
            Anime4KMode.C_PLUS -> {
                files += File(shaderDir, "Anime4K_Upscale_Denoise_CNN_x2_$q.glsl")
                files += File(shaderDir, "Anime4K_AutoDownscalePre_x2.glsl")
                files += File(shaderDir, "Anime4K_Restore_CNN_$q.glsl")
                files += File(shaderDir, "Anime4K_Upscale_CNN_x2_$q.glsl")
            }
            Anime4KMode.ARTCNN -> {
                files += File(shaderDir, "Ani4Kv2_ArtCNN_C4F32_i2_CMP.glsl")
            }
            Anime4KMode.OFF -> Unit
        }

        if (config.deblur) {
            files += File(shaderDir, "Anime4K_Deblur_DoG.glsl")
        }
        if (config.darken) {
            val darkenFile = if (config.quality == Anime4KQuality.FAST) {
                "Anime4K_Darken_Fast.glsl"
            } else {
                "Anime4K_Darken_HQ.glsl"
            }
            files += File(shaderDir, darkenFile)
        }
        if (config.thin) {
            val thinFile = if (config.quality == Anime4KQuality.FAST) {
                "Anime4K_Thin_Fast.glsl"
            } else {
                "Anime4K_Thin_HQ.glsl"
            }
            files += File(shaderDir, thinFile)
        }

        return files.filter { it.exists() }.map { it.absolutePath }
    }
}
