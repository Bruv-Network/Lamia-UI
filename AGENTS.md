# Lamia UI: notes for agents

The shared rules are in `../AGENTS.md`; this file adds what is specific to Lamia UI. It is a retained-mode UI
framework in the vein of LDLib2, built on Golem Core, on every Golem Core node (26.3/26.2/26.1 and 1.21.11/1.21.1
on Fabric and NeoForge, 1.20.1 on Fabric and Forge).

## Layout

| Path | What |
|---|---|
| `src/main/java/dev/lamia/ui/engine` | Element tree, `Ui` document (clock, popup layers), observables, events, `Input` routing, `TextEditor`. Headless |
| `src/main/java/dev/lamia/ui/style` | Stylesheet parser (rules and `@keyframes`), selectors, cascade, property registry, easing, `StyleAnimator`. Headless |
| `src/main/java/dev/lamia/ui/layout` | Lamia's layout API; the only package that names taffy. Headless |
| `src/main/java/dev/lamia/ui/paint` | `Painter`, `TextLine`, background kinds. Headless |
| `src/main/java/dev/lamia/ui/sync` | `SyncTable`, `ValueCodec`: the menu sync protocol. Headless |
| `src/main/java/dev/lamia/ui/menu` | Common: `LamiaMenu`, the two payloads, `MenuNetwork`, `FluidAmount`. Loads on a dedicated server |
| `src/main/java/dev/lamia/ui/host` | Client glue: `LamiaScreen`, `LamiaContainerScreen`, `LamiaHud`, `WorldPanel`, `GuiPainter` and `WorldPainter` (both `ClientPainter`s), `Crosshair`, `HostInput`, `Viewers`, inspector, tooltips, stylesheet loader |
| `src/main/java/dev/lamia/ui/element` | The controls: `Label`, `Image`, `SpriteBar`, `ItemView`, `Button`, `Toggle`, `Slider`, `TextField`, `TextArea`, `ScrollView`, `ListView`, `TabView`, `Dropdown`, `Canvas`, `ItemSlot`, `ProgressBar`, `FluidGauge`, `EnergyGauge`, `SceneView` |
| `src/main/java/dev/lamia/ui/platform` | Loader entrypoints only |
| `src/main/java/dev/lamia/ui/gametest` | Gallery, demo machine, `MenuGameTests`, `lamiaui` harness query, harness widget list; stripped from release jars |
| `src/main/resources/data/lamiaui/structure/empty.nbt` | The GameTests' 1x1x1 structure (1.21.1 and 1.20.1 have no `minecraft:empty`); not in release jars |
| `src/main/resources/assets/<ns>/lamia/*.lss` | Stylesheets, id `<ns>:<name>`; `lamiaui:default` is the theme |
| `src/test/java` | JUnit for the headless packages |
| `harness/scenarios` | Harness scenarios (`GalleryScreen`, `DemoMachine`) |
| `gradle/lamia.gradle.kts` | taffy nesting, JUnit, the headless boundary check |
| `tools/make_textures.py` | Generates the theme textures; edit it, not the PNGs |

The design decisions and milestones are in the approved plan; the short form:

- Element tree, flexbox and grid layout through taffy-java (`dev.vfyjxf:taffy`, MIT), CSS-like stylesheets with
  origin priority default < stylesheet < inline < animation, `!important` above all, then specificity, then order.
- Sizes are border-box (as Yoga and LDLib2). `flex-direction` defaults to `row` and `display` to `flex`.
- UIs are built in Java; stylesheets come from resource packs and reload with them (F3+T).
- Container screens sync through a menu that declares values and actions; the server never builds a UI tree.
- Rounded shapes are `sdf(...)` backgrounds drawn by Golem Core's `GuiShapes`; transitions and keyframe animations
  follow CSS and blend colours in OKLab, as LDLib2 does.

## Rules specific to this mod

- **engine, style, layout and paint import nothing from Minecraft, a loader or Golem Core.** `checkHeadlessEngine`
  runs before `compileJava` and fails the build on such an import. Client types reach elements through `host`.
- **taffy is named only in `layout`.** It is nested as a Jar-in-Jar, not relocated; fastutil comes from the game.
  Every fastutil method taffy 1.1.5 calls exists in 8.5.9 (1.20.1's). NeoForge and Forge test runs use 8.5.9;
  Fabric's Loom pins a newer fastutil on its test classpath, so the Forge nodes are the ones that check this.
- `TaffyRect`'s constructor is (left, right, top, bottom); its `ltrb` factory takes (left, top, right, bottom).
- Lamia's stylesheet folder is `lamia/`, not LDLib2's `lss/`, so the two never parse each other's sheets.
- **Key codes are compared through vanilla's `InputConstants` names**, never as numbers: 26.3's codes are SDL's
  (Tab is 43 there, 258 elsewhere). Modifiers and text shortcuts come from Golem Core's `KeyInput`.
- **A scrolling element or the row holding it needs `min-height: 0`.** CSS's automatic minimum size otherwise lets
  content push it taller; a `ListView` then pools more rows and grows again. The theme sets it on `scroll` and
  `list`; a container that should shrink below its content (World Radio's `.main`) sets it too.
- Elements change only their own subtree from `onPlaced`; `Ui.update` re-runs style, layout and placement up to
  three times a frame so such changes show at once.
- Fluent setters return the type they are assigned to (`Label l = new Label("").addClass("x")`), through an unchecked
  cast in `Element.self()`: assigning to an unrelated element type compiles and fails at run time. A chain ending in a
  subclass method still needs the subclass call first (`new Label("").text(t).addClass("x")`).
- **A client-bound payload is declared in common code and handled on the client**: `declarePlayToClient` in
  `MenuNetwork.declare()`, `registerPlayToClient` in `MenuNetwork.client()`. Registering the handler from common
  code leaves the server unable to send it (Forge rejects it as an invalid message).
- Container slots are vanilla's: `LamiaContainerScreen` moves each under its `ItemSlot` in `prepareFrame`, before
  vanilla reads them, and fits `leftPos`/`imageWidth` to the root's children (Golem Core's `Slots.move`,
  `setContainerBox`). An `ItemSlot` passes presses to vanilla (`passToHost`).
- Menu values and actions are declared in the constructor in the same order on both sides; `SyncTable.signature()`
  catches a mismatch. Values travel as `java.io` bytes; enums by name.
- **The opening snapshot goes out from `sendAllDataToRemote`**, as vanilla sends the slots. Vanilla's `initMenu`
  broadcasts from `addSlotListener` before the synchronizer exists and Golem Core adds a second listener after it, so
  a menu that sent from `broadcastChanges` alone sent its values twice; `MenuGameTests` holds it to one.
- `LamiaContainerScreen` works over any menu. A machine whose values reach the client another way (a block entity
  packet) polls them in `beforeFrame`; a texture-drawn gauge is a `SpriteBar` set in whole pixels, as 1.7 GUIs do.
  `FluidGauge` takes vanilla fluids only; a mod with its own fluid registry or tank drawing draws tanks in a `Canvas`.
- Text rules that need no font (`TextEdits`) live in `engine`, so the old ModDev nodes, whose test class path has
  no Minecraft, can test them.
- **Animations run on the `Ui` clock** (`Ui.clock`, seconds). A transition starts only when an element's *cascaded*
  value changes (a class, state or inline style), never from another animation, and runs from the value on screen.
  An inherited value an element does not declare follows its parent, animation included, with no transition of its own.
  `Element.animate` starts at the next frame's style pass, not at the call. `animation-end` listeners and `animateTo`'s
  inline commit run after the style pass, so they may restyle freely.
- **Popups are `Ui` layers**, separate roots painted after the tree and hit first. `LamiaContainerScreen` paints them
  in its tooltip pass above slot items and moves vanilla slots under an open layer off screen.
- `SceneView` draws through Golem Core's `GuiScenes`: at most four scenes a frame on 1.21.11 and later, clipped to the
  clip in force, but an ancestor's `transform` does not move it.
- **Trees outside screens**: `LamiaHud` paints with `GuiPainter` into a HUD layer; `WorldPanel` paints with
  `WorldPainter` into a block entity's `SubmitSink`. The world painter's rules:
  - Every quad is depth-tested but writes no depth and is never sorted; each run of one render type is a later
    `SubmitSink.order`, so later layers cover earlier ones. Panels order far to near (4096 runs a panel).
  - Clips are cut on the CPU with their texture coordinates (`WorldPainter.cut`); rounded shapes take the clip in their
    own space through `GuiShapes.world`, whose half size travels in UV2 so a cut quad keeps its distance field.
  - Text is the game's glyph quads from Golem Core's `TextQuads`, replayed and cut like sprites.
  - A depth-only seal over the whole rectangle ends the panel, a hair behind the plane (it draws with the opaque
    features, before the panel), so glass and water behind stay hidden.
  - Items, `Canvas` and `SceneView` go through `ClientPainter.gui`, which in the world is Golem Core's `OffscreenGui`:
    drawn by the game's GUI at the next frame's start at the GUI scale, rows bottom to top (the painter flips v). Item
    models drawn straight into the world looked different on every era (flattened, culled, lit by the level).
- The crosshair (`Crosshair`) points into the HUD (at its centre, distance 0) and into world panels (a ray from the eye,
  8 blocks, stopped by the block or entity hit). It takes the use key and the wheel through Golem Core's `UseInput`
  and `ScrollInput` only while the element under it listens for clicks or scrolls.
- Recipe viewers see Lamia screens through Golem Core's `ViewerScreen` (`host/Viewers`): never name JEI, REI or EMI
  here. The dev client carries one viewer, `-Pviewer=jei|rei|emi|none` (JEI by default; the harness takes it from
  `ORG_GRADLE_PROJECT_viewer`), from `gradle/dev-viewers.gradle.kts`. REI's and EMI's own drags do not start from the
  harness's mouse, even on vanilla screens, so `ViewerDrops` drops through their handler registries there.
- A version difference goes into Golem Core (`GuiDraw.pushClip`, `GuiDraw.text(FormattedCharSequence)`, `GuiShapes`,
  `FluidSprites` and `ViewerScreen` came from this mod). Lamia keeps zero era guards:
  `grep -rn '//? if ' src | grep -E '>=|<=|<[0-9]|>[0-9]' | wc -l` gives 0.

## Verification baselines

| Check | Expected |
|---|---|
| `./gradlew :<node>:test` | 85 tests, 0 failures, on every node |
| `:<node>:runGameTestServer` (NeoForge, Forge), `:<node>:runGametest` (Fabric) | the 3 `lamiaui:menu_*` tests pass; 26.x and 1.21.11 report 4 required (vanilla adds one), older nodes 3 |
| `checkHeadlessEngine` log line | `50 files clean` (grows with the engine) |
| Client log after resource load | `Loaded 3 stylesheets ... default theme present` in dev (`gallery` and `demo_machine` are dev-only; a release jar loads 1) |
| `harness run GalleryScreen.java` | panel 220 wide; every control driven; rounded shapes drawn, keyframes advancing, hover transition to scale 1.3 and back; text area, dropdown in a layer (closes on pick and outside press), lava tank 0.625, scene picks and turns; 1 tick binding after reopen; `gallery`, `motion`, `controls`, `dropdown`, `text`, `gauges` screenshots |
| `harness run DemoMachine.java` | slots under their elements; clicks move items; progress, tank, actions, speed and name sync; with JEI, `u` opens uses until the name field has focus, then stays quiet |
| `harness run WorldPanels.java` | the demo panel draws (text, button, item, pill, canvas, scene, list cut to its box) with no glyph dropped and the offscreen count rising; use presses Count without placing the held block; the wheel scrolls the list 20+ px; looking away clears hover; F9's HUD button takes a use click. Screenshots `panel`, `panel-pressed`, `panel-scrolled`, `hud` |
| `harness run ViewerDrops.java` (per `-Pviewer`) | the viewer's exclusion areas hold the panel; JEI offers the filter as a ghost target and a real drag lands; REI and EMI accept a drop on the filter and refuse one beside it |
| World Radio `harness run RadioGlobe.java` | the ported screen: globe, list, search, play a live station, Stop (needs radio.garden) |

From 26.1 a screen gets mouse movement, and so drags, only while its window is active; the harness keeps windows
unfocused, so `GalleryScreen` and `ViewerDrops` skip their drag steps on a client the status reports unfocused and say so.
On 26.1 Fabric with REI, typed characters can crash any screen (vanilla chat too) in some launches: Architectury's
input delegate and Fabric's screen events disagree about the order they wrap in. It is not Lamia's; relaunch.

On 26.3 the harness's minimised window can stall the first frame (`Cannot acquire minimized window`); start 26.3
clients with `harness up --show`.
