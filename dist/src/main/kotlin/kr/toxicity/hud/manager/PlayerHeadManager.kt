package kr.toxicity.hud.manager

import kr.toxicity.hud.api.player.HudPlayerHead
import kr.toxicity.hud.api.plugin.ReloadInfo
import kr.toxicity.hud.element.HeadElement
import kr.toxicity.hud.layout.HudLayout
import kr.toxicity.hud.pack.PackGenerator
import kr.toxicity.hud.player.head.GameProfileSkinProvider
import kr.toxicity.hud.player.head.HudPlayerHeadImpl
import kr.toxicity.hud.player.head.PlayerSkinProvider
import kr.toxicity.hud.resource.GlobalResource
import kr.toxicity.hud.util.*
import net.jodah.expiringmap.ExpirationPolicy
import net.jodah.expiringmap.ExpiringMap
import net.kyori.adventure.text.format.TextColor
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object PlayerHeadManager : BetterHudManager {

    override val managerName: String = "Player head"
    override val supportExternalPacks: Boolean = true

    private val skinProviders = ArrayList<PlayerSkinProvider>()
    private val defaultProviders = GameProfileSkinProvider()
    private class CachedHead(val head: HudPlayerHeadImpl, val expireAt: Long)

    private const val REFRESH_MILLIS = 5 * 60 * 1000L
    private const val RETRY_MILLIS = 30 * 1000L

    private val loadingNames = ConcurrentHashMap.newKeySet<String>()
    private val headCache = ExpiringMap.builder()
        .expiration(10, TimeUnit.MINUTES)
        .expirationPolicy(ExpirationPolicy.ACCESSED)
        .build<String, CachedHead>()
    private val headMap = HashMap<String, HeadElement>()

    private val headNameComponent = ConcurrentHashMap<HudLayout.Identifier, String>()


    fun getHead(group: HudLayout.Identifier) = headNameComponent[group]
    fun setHead(group: HudLayout.Identifier, string: String) {
        headNameComponent[group] = string
    }

    private val loadingHeadMap = HashMap<String, HudPlayerHeadImpl>()
    private var loadingHead: (String) -> HudPlayerHeadImpl = {
        HudPlayerHeadImpl.allBlack
    }

    private var customFallback: HudPlayerHeadImpl? = null

    //A .png name is read from the assets folder: either a full skin or just a face
    private fun loadCustomFallback(info: ReloadInfo) {
        val name = ConfigManagerImpl.fallbackHead
        customFallback = if (name.endsWith(".png", true)) runCatching {
            val image = File(DATA_FOLDER.subFolder("assets"), name).toImage()
            val isSkin = image.width >= 64 && image.height >= 32 && image.width % 64 == 0
            val colors = (0..63).map { i ->
                if (isSkin) {
                    val size = image.width / 64
                    val face = image.getRGB((8 + i % 8) * size, (8 + i / 8) * size)
                    val hat = image.getRGB((40 + i % 8) * size, (8 + i / 8) * size)
                    TextColor.color(if (hat ushr 24 > 0) hat else face)
                } else {
                    TextColor.color(image.getRGB((i % 8 * 2 + 1) * image.width / 16, (i / 8 * 2 + 1) * image.height / 16))
                }
            }
            HudPlayerHeadImpl(colors, emptyMap())
        }.handleFailure(info) {
            "Unable to load the fallback head: $name"
        }.getOrNull() else null
    }

    //Shown when no skin can be found for a player
    private fun fallbackHead() = customFallback
        ?: loadingHeadMap[ConfigManagerImpl.fallbackHead]
        ?: loadingHeadMap["steve"]
        ?: HudPlayerHeadImpl.allBlack

    fun addSkinProvider(provider: PlayerSkinProvider) {
        skinProviders += provider
    }

    override fun start() {
        PLUGIN.loadAssets("skin") { s, stream ->
            val image = stream.toImage()
            loadingHeadMap[s.substringBeforeLast('.')] = HudPlayerHeadImpl((0..63).map { i ->
                TextColor.color(image.getRGB(i % 8, i / 8))
            }, emptyMap())
        }
    }

    fun provideSkin(playerName: String): String = provideSkin(playerName, false)

    fun provideSkin(playerName: String, quiet: Boolean): String {
        val online = PlayerManagerImpl.getHudPlayer(playerName)
        // The live profile is what other clients see, so it wins (SkinsRestorer writes into it).
        online?.let { player ->
            runCatching {
                defaultProviders.provide(player)
            }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        for (skinProvider in skinProviders) {
            runCatching {
                val value = online?.let {
                    skinProvider.provide(it)
                } ?: skinProvider.provide(playerName)
                if (!value.isNullOrEmpty()) return value
            }.onFailure {
                if (!quiet) it.handle("Unable to provide skin for $playerName from ${skinProvider.javaClass.simpleName}")
            }
        }
        //Last resort for real accounts that aren't online, also on online-mode servers
        return runCatching {
            mojangSkin(playerName)
        }.getOrElse {
            if (!quiet && warned.add(playerName)) warn("No skin found for $playerName: ${it.message ?: it.javaClass.simpleName}")
            ""
        }
    }

    private val warned = ConcurrentHashMap.newKeySet<String>()
    private val accountName = Regex("[A-Za-z0-9_]{1,16}")

    private fun mojangSkin(playerName: String): String {
        if (!accountName.matches(playerName)) throw IllegalArgumentException("not a Minecraft account name")
        val id = mojangJson("https://api.minecraftservices.com/minecraft/profile/lookup/name/$playerName")
            .getAsJsonPrimitive("id").asString
        return mojangJson("https://sessionserver.mojang.com/session/minecraft/profile/$id")
            .getAsJsonArray("properties")
            .get(0)
            .asJsonObject
            .getAsJsonPrimitive("value")
            .asString
    }

    private fun mojangJson(url: String) = httpClient {
        val response = send(HttpRequest.newBuilder().uri(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() != 200) throw RuntimeException("Mojang answered HTTP ${response.statusCode()} (${URI.create(url).host})")
        parseJson(response.body()).asJsonObject
    }.getOrThrow()

    fun provideHead(playerName: String): HudPlayerHead = provideHead(playerName, false)

    fun provideHead(playerName: String, quiet: Boolean): HudPlayerHead {
        val cached = headCache[playerName]
        if (cached == null || System.currentTimeMillis() >= cached.expireAt) load(playerName, quiet)
        return (headCache[playerName] ?: cached)?.head ?: loadingHead(playerName)
    }

    /**
     * Reloads a head which is already in use (e.g. after a skin change). The old one stays visible meanwhile.
     */
    fun refreshHead(playerName: String) {
        if (headCache.containsKey(playerName)) load(playerName)
    }

    private fun load(playerName: String, quiet: Boolean = false) {
        if (!loadingNames.add(playerName)) return
        CompletableFuture.runAsync {
            try {
                val head = HudPlayerHeadImpl.of(playerName, quiet)
                val now = System.currentTimeMillis()
                headCache[playerName] = if (head !== HudPlayerHeadImpl.allBlack) {
                    CachedHead(head, now + REFRESH_MILLIS)
                } else {
                    CachedHead(headCache[playerName]?.head ?: fallbackHead(), now + RETRY_MILLIS)
                }
            } finally {
                loadingNames.remove(playerName)
            }
        }
    }

    fun getHead(name: String) = synchronized(headMap) {
        headMap[name]
    }

    override fun preReload() {
        headMap.clear()
        headNameComponent.clear()
        loadingNames.clear()
        headCache.clear()
        warned.clear()
    }

    override fun reload(workingDirectory: File, info: ReloadInfo, resource: GlobalResource) {
        loadingHead = when (val name = ConfigManagerImpl.loadingHead) {
            "random" -> {
                //Picked by name so that it doesn't change on every update while the skin is loading
                { playerName ->
                    if (loadingHeadMap.isNotEmpty()) loadingHeadMap.values.elementAt(Math.floorMod(playerName.hashCode(), loadingHeadMap.size)) else HudPlayerHeadImpl.allBlack
                }
            }
            else -> {
                {
                    loadingHeadMap[name] ?: HudPlayerHeadImpl.allBlack
                }
            }
        }
        loadCustomFallback(info)
        workingDirectory.subFolder("heads").forEachAllYaml(info.sender) { file, s, yamlObject ->
            runCatching {
                headMap.putSync("head") {
                    val head = HeadElement(s, yamlObject)
                    val pixel = head.pixel
                    PackGenerator.addTask(resource.textures + "${"pixel_$pixel".encodeKey(EncodeManager.EncodeNamespace.TEXTURES)}.png") {
                        BufferedImage(pixel, pixel, BufferedImage.TYPE_INT_ARGB).apply {
                            createGraphics().run {
                                color = Color.WHITE
                                fillRect(0, 0, pixel, pixel)
                                dispose()
                            }
                        }.toByteArray()
                    }
                    head
                }
            }.handleFailure(info) {
                "Unable to load this head: $s in ${file.name}"
            }
        }
    }

    override fun postReload() {
        headNameComponent.clear()
    }

    override fun end() {
    }
}