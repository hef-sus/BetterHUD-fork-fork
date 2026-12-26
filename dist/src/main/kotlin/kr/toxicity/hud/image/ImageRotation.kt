package kr.toxicity.hud.image

import kr.toxicity.hud.api.component.PixelComponent
import kr.toxicity.hud.api.component.WidthComponent
import kr.toxicity.hud.layout.ImageLayout
import kr.toxicity.hud.layout.enums.LayoutAlign
import kr.toxicity.hud.pack.PackGenerator
import kr.toxicity.hud.shader.HudShader
import kr.toxicity.hud.util.*
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import kotlin.math.*

/**
 * Rotation is done by pre-rendering one glyph per angle step, so it needs no shader changes
 * and works the same on every client version.
 */
object ImageRotation {
    private const val MAX_GLYPH = 256
    private const val MAX_SUPERSAMPLE = 4.0

    /**
     * Rotates clockwise around the image center into a square canvas which fits every angle.
     * Only empty columns are trimmed, so all frames keep the same height.
     */
    fun rotate(source: BufferedImage, degree: Double): LoadedImage {
        val diagonal = ceil(hypot(source.width.toDouble(), source.height.toDouble())).toInt()
        val size = (diagonal * min(MAX_SUPERSAMPLE, MAX_GLYPH.toDouble() / diagonal)).roundToInt().coerceIn(1, MAX_GLYPH)
        val scale = size.toDouble() / diagonal
        val canvas = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        canvas.createGraphics().run {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
            translate(size / 2.0, size / 2.0)
            rotate(Math.toRadians(degree))
            scale(scale, scale)
            translate(-source.width / 2.0, -source.height / 2.0)
            drawImage(source, 0, 0, null)
            dispose()
        }
        return canvas.removeEmptyWidth() ?: LoadedImage(canvas, 0, 0)
    }

    fun angleIndex(degree: Double, steps: Int): Int {
        if (!degree.isFinite()) return 0
        return Math.floorMod((degree.mod(360.0) * steps / 360.0).roundToInt(), steps)
    }

    /**
     * Registers the glyphs of every angle of one image. Returns an empty list if the layout has no rotation.
     *
     * @param height height of the unrotated glyph in GUI pixels
     * @param x position of the unrotated glyph
     */
    fun glyphs(
        layout: ImageLayout,
        align: LayoutAlign,
        image: NamedLoadedImage,
        height: Int,
        x: Int,
        y: Int,
        shader: HudShader,
        font: Key,
        json: () -> com.google.gson.JsonArray?,
        newChar: () -> String,
        space: (Int) -> String
    ): List<PixelComponent> {
        if (layout.rotation == null) return emptyList()
        val source = image.image.image
        val steps = layout.rotationSteps
        val degrees = layout.staticRotation?.let {
            listOf(layout.applyRotation(it).mod(360.0))
        } ?: (0..<steps).map { it * 360.0 / steps }

        val guiPerPixel = height.toDouble() / source.height
        val diagonal = ceil(hypot(source.width.toDouble(), source.height.toDouble())).toInt()
        val canvasHeight = (diagonal * guiPerPixel).roundToInt()
        val widthDiff = (canvasHeight - (source.width * guiPerPixel).roundToInt()) / 2
        val ascent = y - (canvasHeight - height) / 2
        val alignedX = x + when (align) {
            LayoutAlign.LEFT -> -widthDiff
            LayoutAlign.CENTER -> 0
            LayoutAlign.RIGHT -> widthDiff
        }
        val array = json()
        fun spaceOf(width: Int) = if (width == 0) "" else space(width)

        return degrees.map { degree ->
            val frame = NamedLoadedImage("rot${(degree * 1000).roundToInt()}_${image.name}", rotate(source, degree))
            val texture = frame.image.image
            PackGenerator.addTask(listOf("assets", NAME_SPACE_ENCODED, "textures", frame.name)) {
                texture.toByteArray()
            }
            val glyphScale = canvasHeight.toDouble() / texture.height
            val lead = (frame.image.xOffset * glyphScale).roundToInt()
            val glyphWidth = (texture.width * glyphScale).roundToInt()
            val fileName = "$NAME_SPACE_ENCODED:${frame.name}"
            val component = image(layout.identifier(shader, ascent, fileName)) {
                val char = newChar()
                val content = spaceOf(lead) + char + spaceOf(-1) + spaceOf(canvasHeight - lead - glyphWidth)
                createAscent(shader, ascent) { encoded ->
                    array?.let {
                        it += jsonObjectOf(
                            "type" to "bitmap",
                            "file" to fileName,
                            "ascent" to encoded,
                            "height" to canvasHeight,
                            "chars" to jsonArrayOf(char)
                        )
                    }
                }
                WidthComponent(Component.text().font(font).content(content), canvasHeight)
            }
            component.toPixelComponent(alignedX)
        }
    }
}
