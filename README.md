<div align="center">

![BetterHud](https://github.com/toxicity188/BetterHud/assets/114675706/ccbf4bd3-9133-44ee-b277-985eae4349ae)

# BetterHud (Client-Side Shader Animations Fork)


[Original Fork Repository](https://github.com/KeylHenrih/BetterHUD-fork) | [Original Repository (Upstream)](https://github.com/toxicity188/BetterHud)

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Build Status](https://img.shields.io/github/actions/workflow/status/KeylHenrih/BetterHUD-fork/gradle.yml?branch=client-animations&style=for-the-badge&logo=github)](https://github.com/KeylHenrih/BetterHUD-fork/actions)

</div>

---

A fork of [KeylHenrih/BetterHud](https://github.com/KeylHenrih/BetterHUD-fork) of [toxicity188/BetterHud](https://github.com/toxicity188/BetterHud) (MIT, © 2024–2025 toxicity188) that offloads popup and progress bar animations to the client's GPU using Core Shaders.

## Good to Know

- This fork is a drop-in replacement for the original plugin. Do **not** run both JARs at the same time.
- With `animation-mode: server` (and for Bedrock Edition players), it behaves identically to upstream BetterHud.
- Core animations have been tested in-game on Minecraft 26.1.2; newer fork features (the TAB shader and `corner-radius`) were tested on Minecraft 26.3. See the [Testing Status](#testing-status) section for details.

## What's New

- **GPU-Accelerated Animations (144+ FPS).** Movement, opacity, and bar fills are calculated inside vertex shaders (`text.vsh`, `text.fsh`) using `GameTime` on every frame instead of being pushed 20 times a second from the server.
- **Exact Text Colors.** `text-client-mode: exact` passes through full 24-bit RGB—including MiniMessage hex colors, gradients, and placeholders—with zero palette quantization.
- **Colored Shadows.** `text-shadow-mode: dual` renders two copies of the text (shadow + foreground) so both colors are preserved regardless of the Z-buffer.
- **Separate Dispatch ID Pools.** Client and server layouts use isolated ID pools (1024 available, under 6% used) and separate `_client.json` fonts, allowing per-player mode switching.
- **On-the-Fly Switching.** `/hud animation-mode <player|self> <client|server|auto>` changes popup modes without a reload. Note that per-player modes and Bedrock detection (GeyserMC / Floodgate) only apply to popups; persistent HUD elements (`ImageType.LISTENER`, `LOOP`) share a single layout driven by `animation-mode` in `shader.yml`.
- **TAB List Styling (Minecraft 26.3+).** An overridden `gui` core shader rounds the outer corners of the player list panel and strips the individual row backgrounds in favor of a single solid fill. Controlled via `tab-solid-background`, `tab-rounded-corners`, and `tab-corner-radius` in `shader.yml`.
- **Rounded Corners for HUD Images.** Any image in `images/*.yml` can specify `corner-radius: <px>` (default `0`, disabled). Rounding is handled in the `text` shader with SDF anti-aliasing and scales cleanly with the image. Example:
  ```yaml
  hudui_frame:
    type: single
    corner-radius: 4
    file: "huds/hudui/frame.png"
  ```
  Works for `single`, `listener`, and `sequence` types, including inside popups and `children` images. For client-mode `listener` bars, all four corners of the visible filled portion stay rounded at every progress step (`split-type: left`, `right`, `up`, `down`). In server-sliced mode, rounding is applied before the bar is split into frames. Enabling `corner-radius` does not disable client-side popup animations.
- **Debugging Tools.** When `debug: true` is set in `plugins/BetterHud/config.yml` (followed by `/hud reload`), admins with `betterhud.admin` get access to `/hud debug-anim`, `/hud debug-popup`, `/hud debug-color`, and `/hud debug-italic` (details below). The `debug_probe_popup` matrix probe also requires `animation-debug-probe: true`.

---

## HUD Elements & Progress Bars (Listener Bars)

### Supported in Client Mode (144+ FPS)
Client-side shaders handle smooth, hardware-accelerated fills for `type: listener` progress bars:
- **Health Bar:** smooth interpolation as hearts/health drain or regenerate.
- **Food Bar:** fluid filling and draining of the hunger meter.
- **Experience Bar:** seamless level progress updates.
- **Air / Oxygen Bar:** smooth underwater oxygen depletion.
- **Custom RPG Stats (Mana, Stamina, Energy, Shield):** any bar wired up to numeric placeholders (e.g., `(number)string:player-mana`).

### How the Mode is Decided
1. The image config (`images/<name>.yml`) uses `type: listener`.
2. If `mode: client` is set under `setting:` or at the top level (or globally via `animation-mode: client` / `hybrid`), BetterHud skips slicing the image into 25–200 sprites and generates a single texture (`_client.png`) instead.
3. The server encodes `from` (`Color.g`), `to` (`Color.b`), and the start tick `tStart` (`Color.r`) into vertex colors. The vertex shader then interpolates the texture clip (`hudFill.x`) against `GameTime` using your chosen easing function (`linear`, `ease_out_cubic`, `ease_out_quad`, etc.).

### What Stays on the Server (SERVER Mode)
- **Discrete Icons (`Sequence`):** frame-by-frame sprites or individual heart icons that don't use a smooth clip.
- **Player Heads (`Head`):** rendered server-side because dynamic skins don't support shader UV modifications.
- **Text Counters (HP/Mana numbers):** numeric placeholders (`HP: 18/20`) still tick at the server rate (20 TPS), while the graphical bar underneath glides at your monitor's refresh rate (144+ FPS).
- **Static Backgrounds (`Single`):** bar backplates (`empty_bar.png`) that don't animate dynamically.

---

## Testing Status

> [!NOTE]
> **Actual verification status:**
> - **Verified in-game:** Core animations were tested on **Minecraft 26.1.2** (Purpur 26.1.2 server, vanilla client and Fabulously Optimized, **GUI scale 2 & 3**). Features from fork.8+ (TAB styling, `corner-radius` for HUD images and listener bars, popups) were tested on **Minecraft 26.3** (Paper 26.3, Fabulously Optimized).
> - **Fabulously Optimized (Sodium, Iris):** Works cleanly with standard resource packs. Third-party Iris/OptiFine shader packs that override the text rendering pipeline haven't been tested; if you hit visual artifacts, switch the affected player to server mode with `/hud animation-mode self server`.
> - **Bedrock Edition (Geyser / Floodgate):** Automatic fallback to server mode for Bedrock players is implemented, though it hasn't been tested with a live Bedrock client yet.
> - **Other Minecraft Overlays:** The `betterhud_1_21_4`, `betterhud_1_21_6`, `betterhud_26_2`, and `betterhud_26_3` overlays pass automated shader syntax/compile checks (`ShaderLintTest` / `glslangValidator`), but haven't been run in-game on those versions.

---

## Configuration (`shader.yml`)

Client-side animation settings live in `plugins/BetterHud/shader.yml`:

```yaml
# Animation execution mode:
# - client: compute in client vertex shaders (where supported).
# - server: classic server-side rendering (100% vanilla compatible).
# - hybrid: client mode for Java players, server mode for Bedrock players (Floodgate/Geyser). Implemented, not yet tested on a live Bedrock client.
animation-mode: client

# Text rendering mode for client-side popups:
# - exact: true 24-bit RGB without palette quantization.
# - off: server-side text rendering (20 TPS).
text-client-mode: exact

# Text shadow mode for client-side popups:
# - dual: renders two copies (shadow layer + text layer) with exact colors for both.
# - off: single-copy text without a shadow (saves vertex buffer space).
text-shadow-mode: dual

# Fallback behavior when a shadow can't be rendered (e.g., duration exceeds the M=120 window):
# - exact: smooth client animation with exact text colors, but no shadow.
# - server: server-side rendering with vanilla shadows (20 TPS).
text-shadow-fallback: exact

# Safe backup and refresh of plugins/BetterHud/shaders on startup/reload.
# When enabled, existing shaders are renamed to shaders.bak-<timestamp> (keeps up to 3 backups).
# Default: false
delete-shaders-on-start: false

# Maximum tick lookahead to compensate for player network latency.
animation-lookahead-max: 5

# Slow-motion multiplier for debugging animations (1.0 = normal speed).
animation-debug-slowmo: 1.0

# Enables the debug probe and color test matrix (development only).
animation-debug-probe: false

# TAB list window styling (Minecraft 26.3+):
# - tab-solid-background: removes individual player row backgrounds (solid panel fill).
# - tab-rounded-corners: rounds the outer corners of the panel (bottom corners if a footer is present).
# - tab-corner-radius: corner radius in GUI pixels (0..16, 0 disables).
tab-solid-background: true
tab-rounded-corners: true
tab-corner-radius: 4
```

> [!TIP]
> **Refreshing Shaders (`delete-shaders-on-start`):**
> Setting this to `true` makes the plugin automatically back up your current folder to `shaders.bak-<timestamp>` (retaining up to 3 archives) and extract fresh shader templates on startup or reload. It defaults to `false` so your custom edits stay safe.

---

## Known Limitations

1. **Duration Cap for Shadows (`text-shadow-mode: dual`):**
   - The dual scheme splits alpha ranges into `1..M` (text) and `M+1..2M` (shadow), which caps `2M` at `240` (under `255`).
   - That limits client-side popups with shadows to roughly 115 ticks (`M <= 120`).
   - Longer popups automatically follow `text-shadow-fallback` (`exact` without a shadow, or `server` at 20 Hz).
2. **Text Formatting & Styles:**
   - `bold` and `italic` are fully supported (italic slant is compensated for inside the GLSL shader).
   - `underlined`, `strikethrough`, and `obfuscated`: when `<u>`, `<st>`, or `<obf>` tags are detected, the layout falls back to server mode with a console warning to avoid vanilla font-line geometry glitches.
3. **Shadow Alpha Channel:**
   - Minecraft's vanilla component generator strips the alpha channel from text colors (alpha is always `255`). Only RGB is passed to the shadow quad; custom shadow transparency is ignored.
4. **Vertex Count in Dual Mode:**
   - Because dual mode draws two copies of every shadowed string, it doubles the vertex buffer usage for those lines.
5. **Player Heads:**
   - Rendered on the server (`[SERVER]`) due to dynamic skin fetching over Mojang's network.
6. **Bedrock Edition (Geyser / Floodgate):**
   - Bedrock clients don't support Java Edition Core Shaders and are automatically routed to server-side rendering.

---

## Admin Commands

- `/hud popup show <player|all> <popup>`: Shows a popup to a player or everyone (e.g., `/hud popup show all damage_indicator_1` or `/hud popup show Keyl item_pickup`).
- `/hud animation-mode <self|player> [client|server|auto]`: Checks or toggles the animation mode for yourself or another player without reloading. (Applies to popups; persistent HUD elements follow the global `animation-mode` in `shader.yml`.)
  - `auto`: client mode for Java Edition, server mode for Bedrock Edition.
  - `server`: forces classic server-side rendering (20 TPS).
  - `client`: forces GPU client-side mode (144+ FPS).
- `/hud reload`: Safely reloads BetterHud configs and rebuilds the shader resource packs.

### Debug Commands (requires `betterhud.admin` and `debug: true` in `config.yml`)
> [!NOTE]
> Set `debug: true` in `plugins/BetterHud/config.yml` and run `/hud reload` to enable these.
> The hardware matrix probe (`debug_probe_popup`) also needs `animation-debug-probe: true`, while the italic slant test (`debug_italic_popup`) only needs `debug: true`.

- `/hud debug-anim [player|all]`: Prints the registered HUD element tree along with each element's mode (`[CLIENT]`/`[SERVER]`), `M` divisor, and alpha lookahead values.
- `/hud debug-popup <popup> [hold|stop]`: Spawns and holds a popup on screen for visual inspection (`hold` keeps it up indefinitely, `stop` hides it).
- `/hud debug-color <#hex>`: Verifies exact color formatting.
- `/hud debug-italic`: Spawns the `debug_italic_popup` test popup to check italic rendering.

---

## Building from Source

### Requirements
- JDK 25 or newer (e.g., Eclipse Adoptium Temurin 25 or OpenJDK 26)
- Git

### Build Commands
```bash
# Clone the fork
git clone https://github.com/KeylHenrih/BetterHUD-fork.git
cd BetterHUD-fork

# Build all modules and run tests
./gradlew build --no-daemon

# Build the Bukkit / Paper / Purpur plugin JAR
./gradlew :bootstrap:bukkit:shadowJar --no-daemon

# Output JAR: build/libs/BetterHud-bukkit-2.2.0-fork.13.jar
```

---

## Architecture & Technical Specs

For the math behind time synchronization ($M$, $L$, lookahead), quad bitmasks, GLSL code generation, and the dispatch ID architecture, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
For guidance on picking loop animation periods and a table of divisors of `24000`, see [docs/ANIMATIONS.md](docs/ANIMATIONS.md).

---

## License

- Original project: [BetterHud](https://github.com/toxicity188/BetterHud) by toxicity188.
- Licensed under the [MIT License](LICENSE).
- Copyright © 2024–2025 toxicity188.
- Fork modifications: Copyright © 2026 KeylHenrih.