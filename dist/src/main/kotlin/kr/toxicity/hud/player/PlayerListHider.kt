package kr.toxicity.hud.player

import kr.toxicity.hud.api.player.HudPlayer
import kr.toxicity.hud.util.task
import java.util.*

/**
 * Removes the player entries from one viewer's player list. The players stay visible in the world.
 * The Bukkit calls are looked up at runtime, so this does nothing on other platforms or without unlist support.
 */
class PlayerListHider(private val player: HudPlayer) {
    //Only entries hidden here are shown again, so vanish and tab plugins keep their own
    private val hidden = HashSet<UUID>()

    fun hide() = onMainThread { bukkit ->
        val viewer = bukkit.viewer() ?: return@onMainThread
        (bukkit.server.getMethod("getOnlinePlayers").invoke(null) as Collection<*>).filterNotNull().forEach {
            if (bukkit.unlist.invoke(viewer, it) == true) hidden.add(bukkit.uuid(it))
        }
    }

    fun show() = onMainThread { bukkit ->
        val viewer = bukkit.viewer()
        if (viewer != null) hidden.forEach {
            val other = bukkit.server.getMethod("getPlayer", UUID::class.java).invoke(null, it)
            if (other != null && bukkit.canSee.invoke(viewer, other) == true) bukkit.list.invoke(viewer, other)
        }
        hidden.clear()
    }

    private inner class Bukkit(loader: ClassLoader) {
        val server: Class<*> = Class.forName("org.bukkit.Bukkit", false, loader)
        private val playerClass = Class.forName("org.bukkit.entity.Player", false, loader)
        val unlist = playerClass.getMethod("unlistPlayer", playerClass)
        val list = playerClass.getMethod("listPlayer", playerClass)
        val canSee = playerClass.getMethod("canSee", playerClass)
        private val uniqueId = playerClass.getMethod("getUniqueId")

        fun uuid(target: Any) = uniqueId.invoke(target) as UUID
        fun viewer(): Any? = server.getMethod("getPlayer", UUID::class.java).invoke(null, player.uuid())
    }

    private fun onMainThread(block: (Bukkit) -> Unit) {
        val bukkit = runCatching {
            Bukkit(player.handle().javaClass.classLoader)
        }.getOrNull() ?: return
        val action = {
            synchronized(hidden) {
                runCatching {
                    block(bukkit)
                }
            }
            Unit
        }
        if (bukkit.server.getMethod("isPrimaryThread").invoke(null) == true) action()
        else runCatching {
            task(player.location(), action)
        }
    }
}
