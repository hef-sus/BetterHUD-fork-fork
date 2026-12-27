package kr.toxicity.hud.layout

import kr.toxicity.hud.animation.EasingType
import kr.toxicity.hud.api.yaml.YamlArray
import kr.toxicity.hud.api.yaml.YamlObject
import kr.toxicity.hud.image.enums.ImageType
import kr.toxicity.hud.element.ImageElement
import kr.toxicity.hud.location.PixelLocation
import kr.toxicity.hud.manager.ImageManager
import kr.toxicity.hud.manager.PlaceholderManagerImpl
import kr.toxicity.hud.placeholder.PlaceholderBuilder
import kr.toxicity.hud.shader.HudShader
import kr.toxicity.hud.shader.ShaderGroup
import kr.toxicity.hud.util.ifNull
import kr.toxicity.hud.util.toTextColor
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor

interface ImageLayout : HudLayout<ImageElement> {
    val color: TextColor
    val scale: Double
    val space: Int
    val stack: PlaceholderBuilder<*>?
    val maxStack: PlaceholderBuilder<*>?
    val reversed: Boolean
    val clearListener: Boolean
    /** Clockwise angle in degrees; a number or a placeholder. */
    val rotation: PlaceholderBuilder<*>?
    /** Set when the rotation is a constant. */
    val staticRotation: Double?
    val rotationSteps: Int
    val rotationOffset: Double
    val rotationReversed: Boolean
    /** Rotated and eased by the shader instead of using pre-rendered steps. */
    val rotationClient: Boolean
    val rotationDuration: Int
    val rotationEasing: EasingType

    fun applyRotation(degree: Double): Double = (if (rotationReversed) -degree else degree) + rotationOffset

    fun identifier(shader: HudShader, ascent: Int, fileName: String): HudLayout.Identifier {
        return ImageIdentifier(
            ShaderGroup(shader, fileName, ascent),
            this
        )
    }

    class ImageIdentifier(
        val delegate: HudLayout.Identifier,
        layout: ImageLayout
    ) : HudLayout.Identifier by delegate {
        val scale = layout.scale
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ImageIdentifier) return false

            if (scale != other.scale) return false
            if (delegate != other.delegate) return false

            return true
        }

        override fun hashCode(): Int {
            var result = scale.hashCode()
            result = 31 * result + delegate.hashCode()
            return result
        }
    }

    class Impl(
        override val source: ImageElement,
        group: LayoutGroup,
        yamlObject: YamlObject,
        loc: PixelLocation,
    ) : ImageLayout, HudLayout<ImageElement> by HudLayout.Impl(source, group, loc, yamlObject) {
        constructor(
            s: String,
            group: LayoutGroup,
            yamlObject: YamlObject,
            loc: PixelLocation,
        ): this(
            yamlObject["name"]?.asString().ifNull { "name value not set: $s" }.let { n ->
                ImageManager.getImage(n).ifNull { "this image doesn't exist: $n" }
            },
            group,
            yamlObject,
            loc
        )
        override val color: TextColor = yamlObject["color"]?.asString()?.toTextColor() ?: NamedTextColor.WHITE
        override val scale: Double = yamlObject.getAsDouble("scale", 1.0)
        override val space: Int = yamlObject.getAsInt("space", 1)
        override val stack: PlaceholderBuilder<*>? = yamlObject["stack"]?.asString()?.let {
            PlaceholderManagerImpl.find(it, this).assertNumber("this placeholder is not a number: $it")
        }
        override val maxStack: PlaceholderBuilder<*>? = yamlObject["max-stack"]?.asString()?.let {
            PlaceholderManagerImpl.find(it, this).assertNumber("this placeholder is not a number: $it")
        }
        override val reversed: Boolean = yamlObject.getAsBoolean("reversed", false)
        override val clearListener: Boolean = yamlObject.getAsBoolean("clear-listener", false)

        // "[papi:player_yaw]" and the unquoted [papi:player_yaw] (a YAML list) both work.
        private val rotationText: String? = yamlObject["rotation"]?.let {
            if (it is YamlArray) it.joinToString(",") { e -> e.asString() } else it.asString()
        }?.trim()?.removeSurrounding("[", "]")?.takeIf { it.isNotEmpty() }
        override val staticRotation: Double? = rotationText?.toDoubleOrNull()
        override val rotation: PlaceholderBuilder<*>? = rotationText?.let {
            PlaceholderManagerImpl.find(it, this)
        }
        override val rotationSteps: Int = yamlObject.getAsInt("rotation-steps", 72).coerceIn(4, 360)
        override val rotationOffset: Double = yamlObject.getAsDouble("rotation-offset", 0.0)
        override val rotationReversed: Boolean = yamlObject.getAsBoolean("rotation-reversed", false)

        override val rotationClient: Boolean = yamlObject["rotation-mode"]?.asString()?.lowercase() != "server"
        override val rotationDuration: Int = yamlObject.getAsInt("rotation-duration", 4).coerceIn(1, 100)
        override val rotationEasing: EasingType = EasingType.fromString(yamlObject["rotation-easing"]?.asString() ?: "ease_out_quad")

        init {
            if (rotation != null) {
                if (source.type == ImageType.LISTENER) throw RuntimeException("rotation is not supported for listener images: ${source.id}")
                if (stack != null || maxStack != null) throw RuntimeException("rotation cannot be combined with stack: ${source.id}")
            }
        }
    }
}