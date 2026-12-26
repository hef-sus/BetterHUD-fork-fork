package kr.toxicity.hud.manager

import kr.toxicity.hud.api.configuration.HudComponentSupplier
import kr.toxicity.hud.api.manager.TabManager
import kr.toxicity.hud.api.player.HudPlayer
import kr.toxicity.hud.api.plugin.ReloadInfo
import kr.toxicity.hud.hud.HudImpl
import kr.toxicity.hud.location.PixelLocation
import kr.toxicity.hud.player.HudPlayerImpl
import kr.toxicity.hud.resource.GlobalResource
import kr.toxicity.hud.util.*
import java.io.File
import java.util.*

object TabManagerImpl : BetterHudManager, TabManager {

    override val managerName: String = "Tab"
    override val supportExternalPacks: Boolean = true

    //The player list header starts at y = 10, the first boss bar title at y = 3
    private const val HEADER_DIFFERENCE = 7
    private const val BOSSBAR_HEIGHT = 17

    private val tabMap = LinkedHashMap<String, HudImpl>()

    override fun start() {
    }

    override fun preReload() {
        synchronized(tabMap) {
            tabMap.clear()
        }
    }

    override fun reload(workingDirectory: File, info: ReloadInfo, resource: GlobalResource) {
        val offset = PixelLocation(
            0,
            BOSSBAR_HEIGHT * (ConfigManagerImpl.bossbarResourcePackLine - 1) - HEADER_DIFFERENCE + ConfigManagerImpl.tabYOffset,
            1.0
        )
        workingDirectory.subFolder("tabs").forEachAllYaml(info.sender) { file, s, yamlObject ->
            runCatching {
                //The prefix keeps font names apart from a HUD with the same name
                val tab = HudImpl("tab_$s", resource, yamlObject, offset)
                synchronized(tabMap) {
                    tabMap.putIfAbsent(s, tab)
                }
            }.handleFailure(info) {
                "Unable to load this tab: $s in ${file.name}"
            }
        }
    }

    override fun postReload() {
        synchronized(tabMap) {
            tabMap.values.forEach {
                it.jsonArray = null
            }
        }
    }

    override fun getAllNames(): MutableSet<String> = synchronized(tabMap) {
        Collections.unmodifiableSet(LinkedHashSet(tabMap.keys))
    }

    private fun defaultTabs(): List<String> = synchronized(tabMap) {
        (ConfigManagerImpl.defaultTab.filter { it in tabMap } + tabMap.filterValues { it.isDefault }.keys).distinct()
    }

    //Players who never changed their tabs have no file and follow the config
    private fun file(player: HudPlayer) = File(File(DATA_FOLDER, ".tabs"), "${player.uuid()}.yml")

    private fun selection(player: HudPlayer): List<String>? = file(player)
        .takeIf { it.exists() }
        ?.let { f ->
            runCatching {
                f.toYaml()["tabs"]?.asArray()?.map { it.asString() } ?: emptyList()
            }.handleFailure {
                "Unable to load ${player.name()}'s tab."
            }.getOrNull()
        }

    override fun getTabs(player: HudPlayer): List<String> {
        val selected = selection(player) ?: return defaultTabs()
        return synchronized(tabMap) {
            selected.filter { it in tabMap }
        }
    }

    fun createRenderers(player: HudPlayer): List<HudComponentSupplier<*>> {
        val names = getTabs(player)
        return synchronized(tabMap) {
            names.mapNotNull { tabMap[it] }
        }.map {
            it.createRenderer(player)
        }
    }

    private fun exists(name: String) = synchronized(tabMap) { name in tabMap }

    private fun select(player: HudPlayer, names: List<String>) {
        DATA_FOLDER.subFolder(".tabs")
        linkedMapOf<String, Any>("tabs" to names).saveToYaml(file(player))
        (player as? HudPlayerImpl)?.refreshTabs()
    }

    @Synchronized
    override fun addTab(player: HudPlayer, name: String): Boolean {
        if (!exists(name)) return false
        val current = getTabs(player)
        if (name in current) return false
        select(player, current + name)
        return true
    }

    @Synchronized
    override fun removeTab(player: HudPlayer, name: String): Boolean {
        val current = getTabs(player)
        if (name !in current) return false
        select(player, current - name)
        return true
    }

    @Synchronized
    override fun setTab(player: HudPlayer, name: String): Boolean {
        if (!exists(name)) return false
        select(player, listOf(name))
        return true
    }

    @Synchronized
    override fun resetTabs(player: HudPlayer) {
        file(player).delete()
        (player as? HudPlayerImpl)?.refreshTabs()
    }

    override fun end() {
    }
}
