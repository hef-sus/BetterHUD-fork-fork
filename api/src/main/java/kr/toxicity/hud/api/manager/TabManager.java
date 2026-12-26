package kr.toxicity.hud.api.manager;

import kr.toxicity.hud.api.BetterHud;
import kr.toxicity.hud.api.player.HudPlayer;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Set;

/**
 * Manages the HUDs shown in the player list (TAB) header.
 * Tabs are loaded from the "tabs" folder and written like HUDs.
 */
@SuppressWarnings("unused")
public interface TabManager {

    /**
     * Gets the tab manager.
     * @return tab manager
     */
    static @NotNull TabManager inst() {
        return BetterHud.getInstance().getTabManager();
    }

    /**
     * Gets every loaded tab name.
     * @return tab names
     */
    @NotNull Set<String> getAllNames();

    /**
     * Gets the tabs shown to a player.
     * @param player target
     * @return tab names
     */
    @NotNull List<String> getTabs(@NotNull HudPlayer player);

    /**
     * Adds a tab to a player.
     * @param player target
     * @param name tab name
     * @return false if the tab doesn't exist or is already shown
     */
    boolean addTab(@NotNull HudPlayer player, @NotNull String name);

    /**
     * Removes a tab from a player.
     * @param player target
     * @param name tab name
     * @return false if the tab isn't shown
     */
    boolean removeTab(@NotNull HudPlayer player, @NotNull String name);

    /**
     * Replaces every tab of a player with the given tab.
     * @param player target
     * @param name tab name
     * @return false if the tab doesn't exist
     */
    boolean setTab(@NotNull HudPlayer player, @NotNull String name);

    /**
     * Returns a player to the default tabs.
     * @param player target
     */
    void resetTabs(@NotNull HudPlayer player);
}
