package kr.toxicity.hud.bootstrap.bukkit.player.head

import kr.toxicity.hud.api.player.HudPlayer
import kr.toxicity.hud.manager.PlayerHeadManager
import kr.toxicity.hud.player.head.PlayerSkinProvider
import net.skinsrestorer.api.SkinsRestorerProvider
import net.skinsrestorer.api.event.SkinApplyEvent
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

class SkinsRestorerSkinProvider : PlayerSkinProvider {
    init {
        // Refresh the head shortly after /skin changes it. Fails harmlessly in SkinsRestorer proxy mode.
        runCatching {
            Bukkit.getPluginManager().getPlugin("BetterHud")?.let { plugin ->
                SkinsRestorerProvider.get().eventBus.subscribe(plugin, SkinApplyEvent::class.java, Consumer { event ->
                    val name = event.getPlayer(Player::class.java).name
                    CompletableFuture.delayedExecutor(1, TimeUnit.SECONDS).execute {
                        PlayerHeadManager.refreshHead(name)
                    }
                })
            }
        }
    }

    override fun provide(player: HudPlayer): String? {
        return provide(player.uuid(), player.name())
    }

    override fun provide(playerName: String): String? {
        @Suppress("DEPRECATION") //It is not deprecated in Paper.
        return provide(Bukkit.getServer().getOfflinePlayer(playerName).uniqueId, playerName)
    }

    private fun provide(uuid: UUID, name: String): String? {
        val storage = SkinsRestorerProvider.get().playerStorage
        // A skin set with /skin first, otherwise whatever SkinsRestorer would apply to this name.
        val set = storage.getSkinOfPlayer(uuid)
        return (if (set.isPresent) set else storage.getSkinForPlayer(uuid, name, Bukkit.getServer().onlineMode)).map {
            it.value
        }.orElse(null)
    }
}
