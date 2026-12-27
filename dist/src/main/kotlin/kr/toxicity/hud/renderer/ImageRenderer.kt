package kr.toxicity.hud.renderer

import kr.toxicity.hud.animation.RotationTracker
import kr.toxicity.hud.api.component.PixelComponent
import kr.toxicity.hud.api.component.WidthComponent
import net.kyori.adventure.text.format.ShadowColor
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kr.toxicity.hud.api.player.HudPlayer
import kr.toxicity.hud.api.update.PopupUpdateEvent
import kr.toxicity.hud.api.update.UpdateEvent
import kr.toxicity.hud.image.ImageComponent
import kr.toxicity.hud.image.ImageRotation
import kr.toxicity.hud.layout.ImageLayout
import kr.toxicity.hud.manager.PlaceholderManagerImpl
import kr.toxicity.hud.manager.PlayerManagerImpl
import kr.toxicity.hud.util.*
import kotlin.math.ceil
import kotlin.math.roundToInt

class ImageRenderer(
    layout: ImageLayout,
    component: ImageComponent,
    /** Whether the shader rotates the image. */
    private val smooth: Boolean = false
) : ImageLayout by layout, HudRenderer {
    private val followHudPlayer = follow?.let {
        PlaceholderManagerImpl.find(it, this).assertString("This placeholder is not a string: $it")
    }
    private val component = component.apply(outline, color)

    override fun render(event: UpdateEvent): TickProvider<HudPlayer, PixelComponent> {
        val cond = conditions build event
        val listen = component.listener(event)
        val follow = followHudPlayer?.build(event)

        val stackGetter = stack?.build(event)
        val maxStackGetter = maxStack?.build(event)
        val rotationGetter = rotation?.build(event)

        val mapper = component mapper event
        val colorApply = colorOverrides(event)
        val trackerKey = (event as? PopupUpdateEvent)?.iterator?.uuid

        val trackers = ConcurrentHashMap<UUID, RotationTracker>()

        return tickProvide(tick) build@ { player, frame ->
            val selected = mapper(player)

            val stackFrame = (stackGetter?.value(player) as? Number)?.toDouble() ?: 0.0
            val maxStackFrame = (maxStackGetter?.value(player) as? Number)?.toInt()?.coerceAtLeast(1) ?: ceil(stackFrame).toInt()

            var target = player
            follow?.let {
                PlayerManagerImpl.getHudPlayer(it.value(player).toString())?.let { p ->
                    target = p
                } ?: run {
                    if (cancelIfFollowerNotExists) return@build EMPTY_PIXEL_COMPONENT
                }
            }
            if (cond(target)) {
                if (maxStackFrame > 1) {
                    if (stackFrame <= 0.0) return@build EMPTY_PIXEL_COMPONENT
                    var empty = EMPTY_PIXEL_COMPONENT
                    val range = 0..<maxStackFrame
                    for (i in if (reversed) range.reversed() else range) {
                        val frame = ((stackFrame - i - 0.1) * selected.images.size)
                            .roundToInt()
                            .coerceAtLeast(0)
                            .coerceAtMost(selected.images.lastIndex)
                        empty = empty.append(space, selected.images[frame])
                    }
                    empty.applyColor(colorApply(target))
                } else if (rotationGetter != null && smooth) {
                    val tracker = trackers.computeIfAbsent(player.uuid()) {
                        RotationTracker(rotationDuration, rotationEasing)
                    }
                    smoothRotated(selected, listen.getValue(target), frame, degreeOf(rotationGetter.value(target)), tracker, player.worldTime())
                } else if (rotationGetter != null) {
                    rotated(selected, listen.getValue(target), frame, rotationGetter.value(target)).applyColor(colorApply(target))
                } else component.type.getComponent(listen, frame, selected, target, trackerKey).applyColor(colorApply(target))
            } else {
                if (clearListener) {
                    listen.clear(player)
                    trackerKey?.let { kr.toxicity.hud.image.enums.ImageType.removeTrackers(player.uuid(), it) }
                }
                EMPTY_PIXEL_COMPONENT
            }
        }
    }

    private fun frameIndex(selected: ImageComponent, listened: Double, frame: Long): Int {
        // Same frame choice as ImageType, but by index.
        val progress = if (listened.isNaN()) 0 else (listened * selected.images.lastIndex).roundToInt()
        return (if (progress >= 0) progress.coerceAtMost(selected.images.lastIndex) else selected.images.indexOf(selected choose frame))
            .coerceAtLeast(0)
    }

    private fun degreeOf(value: Any) = applyRotation(
        (value as? Number)?.toDouble()
            ?: value.toString().trim().replace(',', '.').toDoubleOrNull()
            ?: 0.0
    )

    private fun smoothRotated(selected: ImageComponent, listened: Double, frame: Long, degree: Double, tracker: RotationTracker, tick: Long): PixelComponent {
        val base = selected.images[frameIndex(selected, listened, frame)]
        val color = tracker.update(degree, tick)
        // The color carries the angles, and a shadow would be decoded as another angle.
        return PixelComponent(
            WidthComponent(
                base.component.component.build().toBuilder().color(color).shadowColor(ShadowColor.shadowColor(0)),
                base.component.width
            ),
            base.pixel
        )
    }

    private fun rotated(selected: ImageComponent, listened: Double, frame: Long, value: Any): PixelComponent {
        val index = frameIndex(selected, listened, frame)
        val frames = selected.rotations.getOrNull(index)
        if (frames.isNullOrEmpty()) return selected.images[index]
        if (frames.size == 1) return frames[0]
        return frames[ImageRotation.angleIndex(degreeOf(value), frames.size)]
    }

    fun max() = component.max
}