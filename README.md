# Vulkan Anchor (Minecraft 1.20.1, Fabric)

English | [한국어](README.ko.md)

A Vulkan renderer for **Fabric 1.20.1 modpacks**: an unofficial, modified build of
[VulkanMod Reforged](https://github.com/TrulyRin/VulkanMod-Reforged), itself a fork of
[VulkanMod](https://github.com/xCollateral/VulkanMod). It runs large OpenGL-era modpacks on Vulkan and adds built-in
shaders, Distant Horizons support and frame generation. This branch is the Fabric 1.20.1 build; the Forge 1.20.1
build is on the `main` branch and the NeoForge 1.21.1 build on the `1.21.1` branch.

It is experimental: compatibility and feature parity are incomplete.

> **Made with AI.** Every change this build makes to VulkanMod Reforged was written by an AI coding assistant
> (Anthropic's Claude, through Claude Code) under the direction and in-game testing of mockmock69401. It is
> **not endorsed** by Rindw (VulkanMod Reforged), xCollateral and the VulkanMod contributors, the Distant Horizons
> authors, the authors of the mods named below, or AMD.

## Features

- **Modpack compatibility**: mods that draw with OpenGL directly (their own shaders, framebuffers, HUD and map mods
  such as Xaero's, screen effects) work on Vulkan.
- **Built-in shaders**, no shader pack needed: sun shadows, water reflections, realistic and anime clouds, sky, stars
  and auroras, rain, snow and sandstorms, bloom, fog and anti-aliasing (SMAA, TAA). They were written for this build
  and contain no shader-pack code.
- **Shader packs** (experimental): OptiFine and Iris shader packs from the `shaderpacks` folder, picked under "Other
  Shaders" in the shader settings window, with their own settings screens. Checked with Complementary, BSL, Photon,
  MakeUp, Arc, Noble, Glimmer, Solas and Bliss, among others.
- **Presets**: performance presets (Potato to Ultra) and Colour Themes (Lighthouse, Ethereal and Insomnia), in the
  shader settings window opened from the Graphics page of the video settings.
- **LabPBR resource packs**: terrain lit with the pack's materials, switchable in the settings.
- **Distant Horizons**: LODs drawn by the Vulkan renderer, lit and shadowed by the shaders.
- **AMD FSR 3.1**: upscaling (Native AA, Quality, Balanced and Performance) and frame generation. Frame generation
  can also use a built-in Optical Flow generator.

## Requirements

- Minecraft 1.20.1 with Fabric Loader 0.15.0 or newer (tested with 0.19.5) and Fabric API
- Java 17
- A GPU and driver with Vulkan 1.2
- For FSR 3.1 upscaling and frame generation: Windows x64 and a GPU with Vulkan 1.3
- Optional: Distant Horizons 3.3.2 or newer (tested with 3.4.1)

## Installing

1. Put `VulkanAnchor_1.20.1-fabric-<version>.jar` in the modpack's `mods` folder and remove any other VulkanMod or
   VulkanMod Reforged jar.
2. Start the game once. Vulkan Anchor turns off the mods it cannot run with (the Sodium family and the others in the
   [full list](src/main/resources/assets/vulkanmod/compat/incompatible_mod_ids.txt)), lists them and closes the game.
   Fabric keeps their files open, so they are renamed to `<name>.jar.disabled` once the game has closed. Start it
   again to play.
3. To keep one of them on, remove `.disabled` and add its mod id to `config/vulkanmod_keep_mods.txt`, one id per line.

With Mod Menu, Vulkan Anchor's entry opens its settings. Frame generation only helps when your frame rate is below
your monitor's refresh rate.

## Tested modpacks

Tested on CurseForge with the versions below. Vulkan Anchor disables these mods by itself at the first start.

| Modpack (version tested) | Disabled |
|---|---|
| Prominence II: Hasturian Era (v4.1.12) | `sodium`, `sodium-extra`, `reeses-sodium-options`, `indium`, `iris`, `IrisSearch`, `sodiumextras`, `sodiumoptionsapi`, `colorwheel`, `immersivelanterns`, `ModernUI` |

- **ImmediatelyFast** has to be turned off by hand before the first start (Prominence II ships it): it declares itself
  incompatible with VulkanMod, so Fabric Loader stops the game with "Incompatible mods found!" before Vulkan Anchor runs.
- If a mod you add later fails to load, check whether it needs one of the disabled mods.

## Building

```
./gradlew :fabric:build -x test
```

The jar is written to `fabric/build/libs/VulkanAnchor_1.20.1-fabric-<version>.jar`. The build needs JDK 17; run the
tests with `./gradlew test`.

## Known limitations

- FSR 3.1 upscaling and frame generation run on Windows only.
- With frame generation, fast-moving mobs and particles can look doubled.
- Some mods' own OpenGL shaders still fail to compile on Vulkan; their effects are skipped instead of crashing.
- The fixes for Continuity and FTB Chunks are on, but have not been tested on Fabric.
- Shader packs are experimental: parts of some packs do not run yet, and the shader settings window lists them.

## License

LGPL-3.0-only, as VulkanMod and VulkanMod Reforged: see [LICENSE](LICENSE) and [COPYING](COPYING).
[NOTICE](NOTICE) lists the authors and modifications, and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) the
third-party parts and their licences. "Vulkan Anchor" is an unofficial build; upstream names and logos remain their
owners'.
