# Changelog

## 0.1.1

Needs Golem Core 1.0.10.

- Drawing goes through Golem Core 1.0.10's packed quads, instanced before 1.21.11. `DrawBench`'s shapes through Lamia are
  then faster than through GemRender 0.2.1's canvas, or level with it, in every case from 100 to 10,000 a frame on 26.1,
  1.21.1 and 1.20.1: at 2,000 `mixed`, 0.48 against 1.24 ms on 1.21.1 and a 1.36 against 2.69 ms frame on 26.1.
- `Painter.svg` and `Image.svg`: SVG resources, sharp at any size. A picture is drawn once at the size in pixels it is shown
  at (another size on a worker thread, the nearest one standing in) and is one sprite of the batch from then on. Paths,
  shapes, strokes and dashes, gradients, groups, `use`, clip paths and simple style sheets; text, pictures, filters, masks
  and patterns are skipped and named in the log. In world panels too, as is everything below.
- `Painter.triangle` and `quad`: free corners, hard-edged as fills are. `Painter.dashed`: a dashed line with an offset
  that runs it along.
- `Painter.pushMask`: cuts to a rounded box, smooth along its edge on screens. Shapes under any number of masks draw as one
  batch; a mask inside another, and items, cut by the rectangle around it.
- On 1.21.1, 2,000 a frame (GemRender 0.2.1 in brackets): triangles 0.08 ms (0.10), dashed lines 0.24 (0.65), SVGs 0.13
  (2.00), masked fills 0.14. What was there before costs what it did.
- Dev: a Canvas page in the gallery, the same row on the demo panel, and `triangle`, `dashed`, `svg` and `masked` in the draw
  bench, run when named in `BENCH_SHAPES`.
- Dev: `DrawParity` also compares slanted and turned content, and compares again after a resource reload.

## 0.1.0 (unreleased)

Engine, style, text and world-panel performance:

- Cascade and selector matching: indexed rules in `Cascade` by subject id, class and type with precomputed rank bases
  and thread-local rank scratch; precomputed `Selector` arrays and bitmask pseudo-state matching (`Styleable.stateMask`
  and `styleClasses`), avoiding per-match iterator allocations.
- Selective style dirtying: `Cascade.affectsDescendants` checks whether a pseudo-state change can affect descendant
  selectors before dirtying subtrees, and inline `Element.style`/`clearStyle` dirty only the element itself (inherited
  changes still flow down on restyle); `Element.restyle` skips clean subtrees via `subtreeStyleDirty`.
- Animation and colour blending: `ComputedStyle` layers 1–2 animated property overrides over the cascaded base without
  cloning its property array and compares shared-base styles in O(1); `StyleAnimator` caches animation specs, resolved
  keyframes and its scratch overlay, and `Ui` tracks animating elements in swapped `ArrayList`s instead of rebuilding a
  `LinkedHashSet` each frame; `Keyframes` precomputes per-property tracks; `Colors.mix` uses a 256-entry sRGB-to-linear
  table and scalar OKLab math.
- Placement, reach culling and hit-testing: `Element` stores primitive parent-space reach coordinates, stops reach
  traversal/invalidation at clipping ancestors, checks leaf reach containment in `refreshLeafReach`, translates settled
  subtrees with a tight `shiftSubtree` path on scroll, skips `onPlaced` queuing for built-in leaves, and reuses
  already-sorted `children` for paint order; `Input.pointerMove` fast-paths unchanged hover chains; `Observable.set`
  avoids copying its listener list on single-subscriber and unchanged-subscriber updates; `Slider` and `Scrollbar` guard
  redundant thumb transform writes.
- Layout and text wrapping: `IncrementalTree.Cache` uses a compact slot-ordered array with cached `LayoutOutput`s and a
  single-node settle fast path; `LayoutTree.insets` reuses a shared zero array and `TaffyStyles` switches enums directly;
  `FontLine.wrap` and `widestWord` fast-path plain printable ASCII LTR runs using a reload-aware glyph advance-width
  cache, bypassing ICU bidi reordering; `Label` stores wrap and measure caches in flat primitive arrays.
- Rendering and formatting: `Background.Sdf` caches its corner-radii array, `NineSlice` unrolls row draws, `GuiPainter`
  and `WorldPainter` use primitive opacity stacks (and `WorldPainter` uses a flat 6-float affine transform stack),
  `FontLine.draw(GuiShapes.Batch, ...)` passes plain ASCII slices directly to `GuiShapes.Batch.text` without wrapping
  in `FormattedCharSequence`, `WorldPainter`/`WorldPanel` clip quads with scratch buffers, emit packed vertex arrays
  via `SubmitSink.CustomGeometry`, skip identity clip inversion, and cache panel normals, and `TextBuffer` provides a
  headless zero-allocation `CharSequence` formatter. Combined with Golem Core's frame-scoped vertex arena and 2-slot
  multi-texture batching on 1.21.11+, 26.1 `DrawBench` 2,000-shape allocations dropped from 346 KB to 2.5 KB (`mixed`
  from 3,097 KB to 2.6 KB, `text` from 2,456 KB to 49.5 KB) and 500-card `static`/`hover`/`scroll` allocations from
  475 / 2,315 / 2,831 KB to 42.7 / 43.7 / 41.9 KB.
- Verified with `UiStress` at 500 cards (10,006 elements): on 26.1 / 1.21.1 NeoForge, `scroll` update dropped from
  2.31 / 1.91 ms to 0.17 / 0.15 ms (paint from 1.97 / 2.22 ms to 0.19 / 0.75 ms), `animated` update from 1.09 / 0.75 ms
  to 0.17 / 0.15 ms, `hover` update from 0.25 / 0.22 ms to 0.009 / 0.008 ms, and `all` frame time from 11.58 / 11.60 ms
  to 3.18 / 3.03 ms (paint from 2.29 / 3.10 ms to 0.23 / 0.88 ms, allocations per frame from 10.4 / 10.0 MB to
  3.67 / 3.74 MB); Golem Profiler 10s 500-card `all` captures rose from 973 / 953 frames to 3,237 / 3,149 frames (p50
  frame time 10.34 / 9.61 ms to 2.07 / 2.09 ms).

Minecraft 26.4:

- Supported versions: 26.4, 26.3, 26.2, 26.1, 1.21.11 and 1.21.1 on Fabric and NeoForge, 1.20.1 on Fabric and Forge.
  26.4 runs on Fabric Loader 0.20.1 with Fabric API 0.169.2 and on NeoForge 26.4.0.25-beta.
- Machine slots are Golem Core `CompatSlot`s with 26.4's slot sections: `UiMenu.slot(container, index)` gives a
  container slot; the demo machine's input and output are input and result slots.
- Golem Core: `CompatSlot` (a slot with 26.4's section, ignored before 26.4) and `FormattedTexts.visit` (a text's
  styled runs, across 26.4's rename to `visitUnbounded`).
- Dev: `/lamiaui_demo player` takes vanilla's serializable string argument on 26.4, which rejects Brigadier's own.
- Golem Core fixes found in game on 26.4: container screens drew no tree (the background hook was never called) and
  moved slots were clicked at their opening positions. `Gpu.finish` replaces the draw bench's `glFinish`, which
  aborted the 26.4 client (no OpenGL context).
- Dev: the stress benchmark's `single` workload no longer fails on a grid of 0 cards.

Vector drawing:

- `Painter.line`, `polyline` and `arc`: anti-aliased lines with butt or round ends, round-jointed polylines, and arcs of
  a ring or disc (sectors, rings, discs), drawn by Golem Core's distance-field shapes on screens and in world panels.
- Fills, gradients, text, rounded shapes, lines and arcs painted in a row draw as one Golem Core shape batch, pixel for
  pixel as before (fills and text as vanilla draws them), at a fraction of the cost: 2000 a frame on 1.21.1, shapes and
  fills from about 6 ms to 0.3 ms and text from 24 ms to 4 ms. `Painter.flush` draws what a painter holds back; `Ui`
  calls it after each paint.
- Textures join the batch too before 1.21.11, so a screen of themed controls on 1.21.1 or 1.20.1 is a few draw calls
  instead of hundreds.
- Painting skips subtrees that reach nothing on screen or inside the clips above them: a scroll view paints what shows,
  not all its content. An element's reach is its box, its content's `contentReach` (a label's text running past it)
  and its children's reach, cached until style, placement or content changes (`invalidateReach`). `Element.paint` is
  final; custom drawing goes through `paintContent`.
- A label keeps wrapped lines per width and the layout's latest answer to each kind of measure; a new text that gives
  the same answers (a counter, a percentage of the same width) needs no layout pass.
- `ProgressBar` paints its `.fill` where layout would put it instead of resizing it, so a moving bar needs no layout.
- Text draws from Golem Core's glyph cache instead of through vanilla's font each frame, and batches no longer allocate
  as they record: 2000 strings a frame on 1.21.1 from 2.7 ms to 1.2 ms, a still screen of 200 cards from 1.0 ms of
  painting to 0.5, pixel for pixel as before.
- Children's paint order is kept until a child is added, moved or removed or its z-index changes.
- Layout is incremental. A label or other measured element whose content changes is asked again what the layout asked
  it last pass, and only an ancestor whose answers change is laid out again; taffy's cache keeps eight answers per
  kind of question instead of one, so untouched siblings answer from it; only moved subtrees are rounded and placed,
  and `onPlaced` runs for the elements a pass placed. Every box comes out as taffy's own cache gives it
  (`-Dlamia.layout.incremental=false` switches back). One changed title among 200 cards: layout from 17 ms to 0.06 ms
  headless, a frame's update 0.07 ms in game.
- At 200 cards in `UiStress`, a frame of bars and titles changing every tick went from about 50 ms (26.1) and 113 ms
  (1.21.1) to about 3 ms, and a still screen on 1.21.1 from 63 ms to 2 ms. A `single` stress case rewrites one title a
  frame.
- Dev: the `DrawParity` scenario draws the same fills, text and textures with vanilla and with Lamia and compares every
  pixel.
- Dev: the `UiStress` scenario (`lamiaui_stress` query) times a scrolling grid of up to 500 cards made of Lamia's controls
  under static, ticking, animated, hover and scroll workloads: update and paint time, frame time, allocation, layouts.
- `Canvas(Painting)`: free drawing with the painter, which a world panel draws as geometry instead of through an
  offscreen texture. `Canvas(Drawing)` still draws with vanilla's GUI graphics.
- Dev: a dial, a pie and a line graph on the gallery's gauges page, a dial on the demo panel, and a draw bench (the
  `DrawBench` scenario and `lamiaui_bench` query) with GemRender's canvas as a second backend on 1.21.1 NeoForge
  (`-Pbench=gemrender`).

Opening UIs, syncing data, more components:

- `Uis.block`, `Uis.item`, `Uis.player`: container UIs with no menu class. A declaration runs on both sides and
  declares the menu's values, actions, requests and slots (`UiMenu`); `UiScreens.register` builds the tree on the client;
  `Uis.open` opens one for a block, the item in a hand or the player. One shared menu type, opened with the UI's id.
- Menu requests (`request(name, codec, resultCodec, handler)`): the client's `send` returns a future the server's answer
  completes, carried with the next values.
- Block entity fields from Golem Core (`fields().add(...).saved().synced()`) bind to elements through `Fields.observe`.
- `FluidSlot` and `FluidSlots`: a tank filled and emptied with any fluid container on the cursor.
- Components: `SplitView`, `ToggleGroup`, `TreeList` (virtualised), `SearchBox`, `TagField`, `ColorPicker`,
  `CodeEditor` (gutter, Tab, a highlighter), `NbtEditor` (SNBT), `PropertyInspector`, `Templates`.
- Dev: the gallery's Tools and Editors pages, `/lamiaui_demo block|item|player`, the `Components` and `FactoryUis`
  scenarios and three more GameTests.

Interaction patterns and entities:

- `DragDrop.source` and `DragDrop.target`: drag a value from one element to another. `:dragging` and `:drag-over`
  style both ends, a ghost follows the pointer, Escape cancels, and a click stays a click under 4 pixels.
- `ContextMenu` (with submenus, separators, keys), `Dialog` (message, confirm, prompt, choose; modal) and `Toasts`.
- `Ui.openModal` and `Ui.openOverlay`: layers that block everything behind them, or that the pointer passes through.
- `Uis.entity`: a factory UI on any entity, closed once it is gone or out of reach. Entity fields from Golem Core
  (`EntityFields.declare(...).saved().synced()`) bind through `Fields.observe` like block entity fields.
- Dev: the gallery's Actions page, `/lamiaui_demo entity <target>`, the `Interactions` scenario, two more GameTests.

Trees outside screens:

- `LamiaHud.add(namespace, path, root)`: a tree on the in-game HUD, built at its first draw and open only while shown
  (`shownWhen`), so its bindings stop while it is hidden.
- `WorldPanel`: a tree on a flat panel in the world (`onFace` or `place`), drawn from a block entity's renderer by a
  world painter: quads depth-tested against the world, never sorted, each layer over the last as on a screen, with
  clips cut exactly on the CPU; text from the game's own glyphs, rounded shapes by a world variant of Golem Core's
  shader, and items, canvases and 3D scenes through textures the game's GUI draws a frame behind. Crisp at any distance.
- The crosshair is the pointer of the HUD and of world panels: hover follows it, the use key presses a clickable
  element and the wheel scrolls a scrollable one; anything else still reaches the world. The block outline behind a
  panel is hidden.
- `ClientPainter` (items and free GUI drawing) is the one seam elements use for what only the game can draw.
- Dev: F9 shows a demo HUD, the demo machine carries a panel on its north face, and `WorldPanels` checks both.

After milestone 5:

- Fluent setters (`addClass`, `style`, `id`, `on`, ...) return the type they are assigned to, so
  `Label l = new Label("").addClass("x")` compiles.
- A menu sends its synced values once as it opens; vanilla's open sequence made every Lamia menu send them twice.
- `LamiaContainerScreen` takes any menu, so an existing machine's menu can get a Lamia screen; a `LamiaMenu` adds the
  synced values and actions.
- `SpriteBar`: a texture region revealed from one edge by whole pixels, 1:1, as container textures draw gauges and
  arrows; its region can change with the machine's mode.
- Centred text sits where vanilla's centred strings do: an odd-width line was one pixel left.
- Tried on NTM-Continuum's electric furnace and assembly machine screens (26.1 NeoForge, then reverted there): the
  Lamia trees drew pixel-identical screens and tooltips, and the slots, slot clicks and recipe button worked.
- `ItemView`: an item drawn outside a slot, read each frame (a button's icon, a recipe input's ghost).
- Menu sync GameTests (`MenuGameTests`): the opening snapshot, changes only, and the server's checks on client writes,
  actions, other declarations and closed menus. `runGameTestServer` on NeoForge and Forge, `runGametest` on Fabric.

Milestone 5: more elements and recipe viewers.

- Popup layers (`Ui.openLayer`): content above the whole tree, laid out against the screen, drawn last (above slot
  items in container screens, where the slots beneath are hidden) and hit first; a press outside closes it.
- `TabView` (vanilla-style tabs joined to their page; Left and Right move between them), `Dropdown` (a list in a
  popup that opens up or down to fit; keys, outside presses and Escape), `TextArea` (multi-line, both-way scrolling,
  desktop keys), `FluidGauge` (a tiled, tinted still sprite with name and mB tooltip), `EnergyGauge` and
  `SceneView` (an orbitable 3D view of blocks and live block entities, drag to turn, wheel to zoom, the block under
  the pointer picked and named).
- `TextField` and `TextArea` share an editing model with undo and redo (Control+Z, Control+Y or Control+Shift+Z); a
  run of typing undoes as one step.
- `FluidAmount` and its value codec for menus, by registry name.
- Recipe viewers: Lamia screens tell JEI, REI and EMI (through Golem Core) which areas to keep clear (every panel and
  popup), which elements take dragged items or fluids (`Viewers.itemTarget`/`fluidTarget`), which open recipes on a
  click (`Viewers.recipes`), and when a text input has focus, so JEI's R/U/A and the like stop firing while typing.
- `ListView` takes a height per item (`new ListView<>(item -> height, ...)`, `refreshHeights()`) as well as one fixed
  height, still building only the rows in view.
- One recipe viewer in the dev client on every node: `-Pviewer=jei` (the default), `rei`, `emi` (1.20.1, 1.21.1) or
  `none` (`gradle/dev-viewers.gradle.kts`). The `ViewerDrops` scenario checks each viewer's exclusion areas and a drop
  on the demo machine's filter.
- The gallery is in three tabs (basics, text and choice, gauges and 3D); the demo machine shows a synced tank,
  stored energy and a name the player edits.

Milestone 4: shapes and motion.

- `sdf(fill, radius[, stroke-width, stroke-color])` backgrounds: anti-aliased rounded rectangles with a radius per
  corner (CSS order), a colour or vertical gradient fill and an inside stroke, drawn by Golem Core's GUI shader.
- CSS transitions (`transition: opacity 0.2s ease-out, background 150ms`): they start when a cascaded value changes,
  run from the value on screen and turn back as CSS does. Lengths, colours (blended in OKLab, as LDLib2), opacity,
  transforms, z-index and backgrounds (colours, gradients and rounded rectangles into one another) animate. A
  rotation keeps the angle written, so `rotate(360deg)` turns once.
- Keyframe animations: `@keyframes` blocks in stylesheets and the `animation` shorthand (duration, easing, delay,
  iteration count, direction, fill mode, play state); `!important` declarations stay above them.
- Easing: CSS's keywords, `cubic-bezier()` and `steps()`, plus sine, quad, cubic and back curves.
- Java: `Element.animate(Keyframes, AnimationSpec)` and `animateTo(property, value, seconds, easing)`, which keeps
  the end value inline; `transition-end` and `animation-end` events; `Ui.clock` for tests and `Ui.isAnimating`.

Milestone 3: container screens.

- `LamiaMenu`: declare synced values, client-writable values with a server validator, and actions; changes go out
  once a tick, everything when the menu opens. Client writes carry sequence numbers so a late echo cannot undo a
  newer edit; a refused write is corrected by the server's value. Malformed or oversized input is refused.
- `LamiaContainerScreen`: a Lamia tree over a vanilla container menu. Slots stay vanilla's (items, clicks, drag
  splitting, shift-click, recipe viewers) and are moved under `ItemSlot` elements; the container box follows the
  layout. `ProgressBar` and a slot theme.
- A focused `TextField` keeps every key but Escape and Tab, so typing in a container screen does not close it.
- Input made in the tick a container screen closes is sent before the close; input from a client whose menu
  declares different entries is refused; values over 32 KiB fail where they are made, snapshots go out in parts,
  and coalescing never moves a write past an action.
- Slots are only placed where they show whole: inside `overflow: hidden` ancestors and under translations; the
  tree lays out before it paints on every node.
- Dev-only demo machine and the `DemoMachine` harness scenario.

Milestone 2: input, controls and the first consumer.

- Input: capture and bubble events with stop and consume, pointer capture for drags, clicks on the common ancestor
  of press and release, `:hover` and `:active` on the whole chain, focus with HTML Tab order, Enter/Space activation.
  Key codes map through vanilla's constants, so 26.3's SDL codes work unchanged.
- Controls: `Button`, `Toggle`, `Slider`, `TextField` (caret, selection, clipboard, word jumps, hint), `ScrollView`,
  virtualised `ListView` (a pool of rows rebound as it scrolls), `Canvas` for free drawing, vanilla tooltips.
- A vanilla-style theme for every control, drawn by `tools/make_textures.py`, and a `:checked` pseudo-class.
- Inspector overlay (F7 in development, bindable otherwise): box model, matched rules, non-default values.
- Layout settles within a frame when elements react to their new size (`onPlaced`), and scrolling moves children
  without a layout pass.
- The harness `screen` query lists Lamia controls, so scenarios can `clickWidget` them.
- Vanilla parity: text fields default to 32 characters, draw with shadow and take whole code points (emoji);
  slider thumbs truncate like vanilla's; list thumbs are 32 px to the track less 8; Control means Command on
  macOS on every node; lists can pick on press (`pickOnPress`).
- A tree closed and reopened, or an element removed, keeps no stale `:hover`, `:active` or `:focus`; keys no longer
  reach a focused element that was disabled or hidden; a press Lamia leaves to vanilla keeps its drag and release
  there.

Milestone 1: scaffold and static tree.

- Project on Golem Core's twelve nodes, with the headless boundary check and JUnit for the engine.
- Element tree with ids, classes, pseudo-states, inline style, observable bindings, selector queries and
  hit testing through transforms.
- Stylesheets: CSS rule syntax, type/id/class/state selectors with descendant and child combinators, origin and
  specificity cascade, inheritance, shorthands, line-numbered problems; loaded from `assets/<ns>/lamia/*.lss`.
- Layout through taffy-java: flexbox, grid and block, padding, border, margin, insets, gaps, min/max, aspect ratio.
- Painting: fill, gradient, outline, sprite, nine-slice and layered backgrounds, opacity, 2D transforms, overflow
  clipping, z-index.
- `LamiaScreen`, `Label` (wrapping, alignment, shadow) and `Image`; a vanilla-style default theme.
- Golem Core: `GuiDraw.pushClip`/`popClip` (a clip in the current transform's space on every node) and
  `GuiDraw.text` for formatted lines.
- `Ui.open`/`close`: a screen's tree detaches when the screen is removed, ending its bindings, and reattaches when
  the same screen is shown again. A resource reload re-measures every element (new language or font).
- Stylesheets follow CSS more closely: transforms compose in written order, repeated classes and ids count toward
  specificity, a rule after a nested block is kept, and malformed values (bad texture ids, `repeat` counts, spans,
  argument counts, numbers run into the next token) are reported problems instead of silent defaults or a crash.
- Adding an element that is already a child moves it; adding an element to itself or a descendant is refused.
- Label's min-content width is its widest word; hit testing respects `overflow: hidden` clips.
- Dev gallery on F8 and the `GalleryScreen` harness scenario.
