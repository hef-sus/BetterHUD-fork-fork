package kr.toxicity.hud.hud

import kr.toxicity.hud.animation.AnimationType
import kr.toxicity.hud.animation.RotationAnimation
import kr.toxicity.hud.api.component.PixelComponent
import kr.toxicity.hud.api.component.WidthComponent
import kr.toxicity.hud.api.player.HudPlayer
import kr.toxicity.hud.api.update.UpdateEvent
import kr.toxicity.hud.element.ImageElement
import kr.toxicity.hud.image.ImageComponent
import kr.toxicity.hud.image.ImageRotation
import kr.toxicity.hud.layout.enums.LayoutAlign
import kr.toxicity.hud.location.PixelLocation
import kr.toxicity.hud.layout.ImageLayout
import kr.toxicity.hud.renderer.ImageRenderer
import kr.toxicity.hud.location.GuiLocation
import kr.toxicity.hud.shader.HudShader
import kr.toxicity.hud.util.*
import kr.toxicity.hud.animation.ClientAnimation
import kr.toxicity.hud.animation.SequenceAnimation
import net.kyori.adventure.text.Component
import kotlin.math.roundToInt

class HudImageParser(
    parent: HudImpl,
    private val imageLayout: ImageLayout,
    gui: GuiLocation,
    pixel: PixelLocation,
    clientAnimation: ClientAnimation? = null,
    align: LayoutAlign = LayoutAlign.LEFT
) : HudSubParser {

    private val chars = run {
        val finalPixel = imageLayout.location + pixel

        val shader = HudShader(
            gui,
            imageLayout.renderScale + pixel,
            imageLayout.layer,
            imageLayout.outline,
            finalPixel.opacity,
            imageLayout.property,
            clientAnimation
        )
        val negativeSpace = parent.getOrCreateSpace(-1)
        // A play-once layout already uses the text color for its own timing.
        val smoothRotation = imageLayout.rotation != null && imageLayout.staticRotation == null && imageLayout.rotationClient &&
            clientAnimation?.type != AnimationType.PLAY_ONCE
        fun ImageElement.toComponent(parentComponent: ImageComponent? = null): ImageComponent {
            val list = ArrayList<PixelComponent>()
            if (listener != null) {
                list.add(EMPTY_PIXEL_COMPONENT)
            }
            val isClientSeq = isClientSequence && imageLayout.rotation == null
            val rotations = ArrayList<List<PixelComponent>>()
            image.forEachIndexed { index, pair ->
                val seqAnim = if (isClientSeq) SequenceAnimation(index, image.size) else null
                val elementShader = shader.copy(
                    listenerAnimation = listenerAnimation,
                    sequenceAnimation = seqAnim,
                    cornerRadius = if (imageLayout.rotation == null && pair.image.image.height > 0) cornerRadius / pair.image.image.height else 0.0
                )
                val fileName = "$NAME_SPACE_ENCODED:${pair.name}"
                val height = (pair.image.image.height.toDouble() * imageLayout.scale * scale).roundToInt()
                val scale = height.toDouble() / pair.image.image.height
                val finalShader = if (smoothRotation) elementShader.copy(
                    rotation = RotationAnimation(pair.image.image.width * scale / 2, height / 2.0, imageLayout.rotationDuration, imageLayout.rotationEasing)
                ) else elementShader
                val ascent = finalPixel.y.coerceAtLeast(-HUD_ADD_HEIGHT).coerceAtMost(HUD_ADD_HEIGHT)
                val component = image(imageLayout.identifier(finalShader, ascent, fileName)) {
                    val c = parent.newChar
                    val comp = Component.text()
                        .font(parent.imageKey)
                    val finalWidth = WidthComponent(
                        comp.content("$c$negativeSpace"),
                        (pair.image.image.width.toDouble() * scale).roundToInt()
                    )
                    parent.jsonArray?.let { array ->
                        createAscent(finalShader, ascent) { y ->
                            array += jsonObjectOf(
                                "type" to "bitmap",
                                "file" to fileName,
                                "ascent" to y,
                                "height" to height,
                                "chars" to jsonArrayOf(c)
                            )
                        }
                    }
                    finalWidth
                }

                val x = finalPixel.x + (pair.image.xOffset * scale).roundToInt()
                list.add(component.toPixelComponent(x))
                rotations.add(if (smoothRotation) emptyList() else ImageRotation.glyphs(imageLayout, align, pair, height, x, ascent, elementShader,
                    parent.imageKey, { parent.jsonArray }, { parent.newChar }, parent::getOrCreateSpace))
            }
            return ImageComponent(this, parentComponent, list, children.entries.associate {
                it.key to it.value.toComponent()
            }, rotations)
        }
        val renderer = ImageRenderer(
            imageLayout,
            try {
                imageLayout.source.toComponent()
            } catch (_: StackOverflowError) {
                throw RuntimeException("circular reference found in ${imageLayout.source.id}")
            },
            smoothRotation
        )
        renderer.max() to renderer.render(UpdateEvent.EMPTY)
    }

    val max = chars.first

    override fun render(player: HudPlayer): (Long) -> PixelComponent = chars.second(player)

}