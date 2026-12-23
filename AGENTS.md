# Lamia UI: notes for agents

The shared rules are in `../AGENTS.md`; this file adds what is specific to Lamia UI. It is a retained-mode UI
framework in the vein of LDLib2, built on Golem Core, on every Golem Core node (26.4/26.3/26.2/26.1 and 1.21.11/1.21.1
on Fabric and NeoForge, 1.20.1 on Fabric and Forge).

## Layout

| Path | What |
|---|---|
| `src/main/java/dev/lamia/ui/engine` | Element tree, `Ui` document (clock; popup, modal and overlay layers), observables, events, `Input` routing (drag and drop through `DragDrop`), `TextEditor`. Headless |
| `src/main/java/dev/lamia/ui/style` | Stylesheet parser (rules and `@keyframes`), selectors, cascade, property registry, easing, `StyleAnimator`. Headless |
| `src/main/java/dev/lamia/ui/layout` | Lamia's layout API; the only package that names taffy. Headless |
| `src/main/java/dev/lamia/ui/paint` | `Painter`, `TextLine`, background kinds. Headless |
| `src/main/java/dev/lamia/ui/svg` | `SvgImage`: reads an SVG and draws it to pixels with Java 2D, on any thread. Headless; `host.SvgTextures` keeps the textures |
| `src/main/java/dev/lamia/ui/sync` | `SyncTable`, `ValueCodec`: the menu sync protocol. Headless |
| `src/main/java/dev/lamia/ui/menu` | Common: `LamiaMenu`, `Uis` and `UiMenu` (the UI factory), the two payloads, `MenuNetwork`, `FluidAmount`, `FluidSlots`, `Fields`. Loads on a dedicated server |
| `src/main/java/dev/lamia/ui/host` | Client glue: `LamiaScreen`, `LamiaContainerScreen`, `LamiaHud`, `WorldPanel`, `GuiPainter` and `WorldPainter` (both `ClientPainter`s), `Crosshair`, `HostInput`, `Viewers`, inspector, tooltips, stylesheet loader |
| `src/main/java/dev/lamia/ui/element` | The controls: `Label`, `Image`, `SpriteBar`, `ItemView`, `Button`, `Toggle`, `Slider`, `TextField`, `TextArea`, `ScrollView`, `ListView`, `TabView`, `Dropdown`, `Canvas`, `ItemSlot`, `ProgressBar`, `FluidGauge`, `FluidSlot`, `EnergyGauge`, `SceneView`, `SplitView`, `ToggleGroup`, `TreeList`, `SearchBox`, `TagField`, `ColorPicker`, `CodeEditor`, `NbtEditor`, `PropertyInspector`, `Templates`, `ContextMenu`, `Dialog`, `Toasts` |
| `src/main/java/dev/lamia/ui/platform` | Loader entrypoints only |
| `src/main/java/dev/lamia/ui/gametest` | Gallery, demo machine, `MenuGameTests`, `lamiaui` harness query, harness widget list; stripped from release jars |
| `src/main/resources/data/lamiaui/structure/empty.nbt` | The GameTests' 1x1x1 structure (1.21.1 and 1.20.1 have no `minecraft:empty`); not in release jars |
| `src/main/resources/assets/<ns>/lamia/*.lss` | Stylesheets, id `<ns>:<name>`; `lamiaui:default` is the theme |
| `src/test/java` | JUnit for the headless packages |
| `harness/scenarios` | Harness scenarios (`GalleryScreen`, `DemoMachine`) |
| `gradle/lamia.gradle.kts` | taffy nesting, JUnit, the headless boundary check |
| `src/bench-gemrender/java`, `gradle/bench.gradle.kts` | GemRender's canvas as the draw bench's second backend: 1.21.1 NeoForge only, built with `-Pbench=gemrender` |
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
- **Menu slots are Golem Core `CompatSlot`s**, never `new Slot(...)`: 26.4's constructor takes a section. Command
  arguments on 26.4 must be vanilla's serializable ones; `stonecutter.gradle.kts` maps Brigadier's `greedyString`, as
  Golem Core maps its own. `build.fabric.gradle.kts` skips Loom 1.16's LWJGL upgrade step on 26.4, as Golem Core does.
- **A scrolling element or the row holding it needs `min-height: 0`.** CSS's automatic minimum size otherwise lets
  content push it taller; a `ListView` then pools more rows and grows again. The theme sets it on `scroll` and
  `list`; a container that should shrink below its content (World Radio's `.main`) sets it too.
- Elements change only their own subtree from `onPlaced`; `Ui.update` re-runs style, layout and placement up to
  three times a frame so such changes show at once. `onPlaced` runs only for elements the pass placed (moved, resized,
  scrolled, attached, or above one that was), so it may read its own box and subtree, not distant elements.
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
- **Popups are `Ui` layers**, separate roots painted after the tree and hit first. A modal layer (`Dialog`) also
  stops the hit search at its backdrop and keeps Tab and keys inside; an overlay (toasts, a custom drag ghost) is never
  hit. A drag without its own ghost repaints the source in the layer pass, so hosts paint layers while one runs. `LamiaContainerScreen` paints them
  in its tooltip pass above slot items and moves vanilla slots under an open layer off screen.
- **Fills, gradients, text, textures, rounded shapes, lines and arcs in a row are one `GuiShapes.Batch`** (two textures
  a batch from 1.21.11 via `Sampler0`/`Sampler1`, seven before): one GUI element backed by a frame-scoped vertex arena
  from 1.21.11, one draw call before. The vanilla ones are vanilla's pixel for pixel (`DrawParity` holds them to that).
  Items, canvases and clip changes draw the batch first and are vanilla's own: up to 1.21.1 a draw call with a fresh
  shader setup each, from 1.21.11 an element vanilla's GUI state tests against every earlier one
  (`GuiRenderState.hasIntersection`). `Ui` ends each paint with `Painter.flush`; anything painting a tree some other way
  must too. Text in a batch is replayed from Golem Core's glyph cache (`TextQuads.replayed()` counts it); plain ASCII
  slices replay directly without `FormattedCharSequence`, while effects, shadow colours and off-grid text go through
  vanilla.
- **Painting is culled to each subtree's reach**: its box plus two pixels, `contentReach` for content past the box,
  and its children's reach, clipped by `overflow: hidden`. Content drawn outside that is not reliably shown; an element
  whose reach changes without a style, placement or child change calls `invalidateReach`. Under a transform, clips from
  above are in another space, so culling there starts again at the next clip.
- **Layout is incremental** (`layout/IncrementalTree`, a `TaffyTree` subclass). A measured element's content change
  (`invalidateMeasure`) is settled before the next pass: the node is asked again what its cache answered, and only an
  ancestor whose answers differ is asked in turn, so a label in a fixed-width card lays out the card, not the page. A
  style or child change dirties up to the root as in taffy. The cache keeps eight sizes per kind of query (taffy keeps
  one and thrashed); a node that dropped one can no longer vouch for its parent and dirties it instead. Only subtrees
  whose unrounded layout changed are rounded and placed. `IncrementalLayoutTest` holds every box equal to taffy's own;
  `-Dlamia.layout.incremental=false` switches back to taffy's cache to tell a suspected layout bug apart.
- Values that change every tick should still change paint, not layout: `ProgressBar` paints its fill, and a label
  whose new text measures the same skips the layout pass entirely.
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
- **The UI factory** (`Uis`) keeps the rule that the server builds no tree: a UI's declaration runs on both sides and
  only declares (values, actions, requests, slots, kept for the screen with `UiMenu.state`); the client's
  `UiScreens` builder makes the tree. The opening tag carries the UI id and the block position, entity id or hand; tags are read
  through Golem Core's `Tags`, whose getters hide 26.1's `Optional` ones.
- A request's answer travels in the next `MenuSyncPayload` (`replies`), keyed by the action index and the request's
  sequence number, which the client numbers.
- Block entity and entity data that is not menu-only lives in Golem Core's `BlockFields` and `EntityFields`; Lamia
  binds to either (`Fields.observe` takes any `FieldValue`) and never declares its own sync for them. Mock players in
  GameTests never start tracking entities, so entity field tracking is checked in `FactoryUis`.
- Element ids and texts that scenarios find must be unique across a screen's tabs: the dump walks hidden pages too.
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
| `./gradlew :<node>:test` | 113 tests, 0 failures, on every node |
| `:<node>:runGameTestServer` (NeoForge, Forge), `:<node>:runGametest` (Fabric) | the 8 `lamiaui:*` tests pass (menu sync, block fields, entity fields, factory requests, fluid slot, entity UI); 26.x and 1.21.11 report 9 required (vanilla adds one), older nodes 8. 26.4 and 26.3 on both loaders: 9 of 9 |
| `checkHeadlessEngine` log line | `54 files clean` (grows with the engine) |
| Client log after resource load | `Loaded 6 stylesheets with 239 rules (0 problems); default theme present` in dev (`gallery`, `demo_machine`, `demo_panel`, `demo_hud` and `stress` are dev-only; a release jar loads 1) |
| `harness run GalleryScreen.java` | panel 220 wide; every control driven; rounded shapes drawn, keyframes advancing, hover transition to scale 1.3 and back; text area, dropdown in a layer (closes on pick and outside press), lava tank 0.625, dial 44 and graph 96 wide drawing lines and arcs each frame, at least 5 shapes a batch, scene picks and turns; 1 tick binding after reopen; `gallery`, `motion`, `controls`, `dropdown`, `text`, `gauges` screenshots |
| `harness run UiStress.java` (`up --show`, `STRESS_CARDS=0,50,200,500`) | every case reports; about 20 elements a card. 2026-12-22, median ms at 200 cards, 26.1 then 1.21.1: static paint 0.15 and 0.73, frame 1.67 and 1.56, alloc 42.8 and 95.6 KB; single update 0.06 and 0.06 (90th 0.91 and 0.84); ticking frame 1.85 and 1.67 (1-in-10 layout 3.22 and 2.82, 0.82 and 0.88 MB/frame); animated update 0.07 and 0.06; hover update 0.008 and 0.008; scroll update 0.08 and 0.06; all update 0.28 and 0.22, paint 0.20 and 0.79, frame 2.22 and 2.04. At 500 cards (10,006 elements): static paint 0.16 and 0.72, alloc 42.7 and 95.6 KB; single update 0.06 and 0.06 (90th 2.57 and 2.68); animated update 0.17 and 0.15; hover update 0.009 and 0.008; scroll update 0.17 and 0.15, paint 0.19 and 0.75, alloc 41.9 and 93.4 KB; all update 0.80 and 0.74, paint 0.23 and 0.88, frame 3.18 and 3.03, alloc 3.67 and 3.74 MB/frame (down from 11.58 and 11.60 ms, 10.44 and 9.98 MB/frame before the 2026-12-22 passes) |
| `harness run DrawParity.java` | 0 pixels differ between vanilla's and Lamia's fills, gradients, textures and text (styles, translucency, scale, a fill over text, non-Latin, slanted, turned), before and after a resource reload, with Lamia's text replayed from cached glyphs (`text_replayed` above 0); 2026-12-23: 71235 drawn on 1.20.1 and 1.21.1 (both loaders), 71251 on 1.21.11 NeoForge, 26.1 (both), 26.2 and 26.3 NeoForge and 26.4 (both). Run it before a scenario that earns an advancement: a toast over the right half differs |
| `harness run DrawBench.java` (`up --show`; 1.21.1 NeoForge with `ORG_GRADLE_PROJECT_bench=gemrender`) | every case reports; only figures from one run compare, and runs swing by half. 2026-12-23, 2000 a frame, median ms over six rounds that alternate the backends, against GemRender 0.2.1 (Lamia then GemRender). 1.21.1, until the GPU's finish: fill 0.08 and 0.10, rounded 0.09 and 0.12, line 0.08 and 0.12, arc 0.10 and 0.15, text 0.35 and 0.94, mixed 0.48 and 1.24. 1.20.1 Forge the same within 0.07. 26.1, the whole frame (0.76 with nothing drawn): fill 0.83 and 0.93, rounded 0.85 and 0.94, line 0.85 and 0.95, arc 0.73 and 0.96, text 1.18 and 2.00, mixed 1.36 and 2.69. `BENCH_SHAPES=triangle,dashed,svg,masked` adds what the plain run leaves out, on 1.21.1: triangle 0.08 and 0.10, dashed 0.24 and 0.65, svg 0.13 and 2.00, masked 0.14 (GemRender has no such mask). GemRender 0.2.1 is CurseForge file 10498807 (1.21.1, in `bench.gemrender`), 10498809 (26.1) and 10498804 (1.20.1) |
| `harness run DemoMachine.java` | slots under their elements; clicks move items; progress, tank, actions, speed and name sync; with JEI, `u` opens uses until the name field has focus, then stays quiet |
| `harness run Components.java` | toggle group, search pick, tags added and removed, tree opened and a node chosen; colour from the square, Tab and typing in code, an NBT value edited. Screenshots `tools`, `editors` |
| `harness run FactoryUis.java` | `/lamiaui_demo block`: the charge label follows the synced field, `Answer 42`, a water bucket fills the fluid slot to 0.25, Reset charge works; an entity UI's `Pets` count follows its synced entity field and survives the client losing and regaining the pig; player and item UIs answer. Screenshots `block-ui`, `entity-ui`, `player-ui` |
| `harness run Interactions.java` | right-click menu and submenu by mouse and keys; a click behind a modal dialog does nothing; confirm, prompt, choose and Escape; a toast; a card dragged into a bin (only with the window focused). Screenshots `submenu`, `confirm`, `toast`, `dragging` |
| `harness run WorldPanels.java` | the demo panel draws (text, button, item, pill, canvas, scene, list cut to its box) with no glyph dropped and the offscreen count rising; use presses Count without placing the held block; the wheel scrolls the list 20+ px; looking away clears hover; F9's HUD button takes a use click. Screenshots `panel`, `panel-pressed`, `panel-scrolled`, `hud` |
| `harness run ViewerDrops.java` (per `-Pviewer`) | the viewer's exclusion areas hold the panel; JEI offers the filter as a ghost target and a real drag lands; REI and EMI accept a drop on the filter and refuse one beside it |
| World Radio `harness run RadioGlobe.java` | the ported screen: globe, list, search, play a live station, Stop (needs radio.garden) |

From 26.1 a screen gets mouse movement, and so drags, only while its window is active; the harness keeps windows
unfocused, so `GalleryScreen` and `ViewerDrops` skip their drag steps on a client the status reports unfocused and say so.
On 26.1 Fabric with REI, typed characters can crash any screen (vanilla chat too) in some launches: Architectury's
input delegate and Fabric's screen events disagree about the order they wrap in. It is not Lamia's; relaunch.

On 26.3 the harness's minimised window can stall the first frame (`Cannot acquire minimized window`); start 26.3
clients with `harness up --show`.

26.4 renders through Vulkan or Direct3D 12 with no OpenGL context: any `GL11` call aborts the JVM, so the draw bench
waits through Golem Core's `Gpu.finish`, which returns at once there (its `total_ms` equals `cpu_ms`). Every scenario
above but `ViewerDrops` (no 26.4 viewer yet) passed on both 26.4 loaders.
