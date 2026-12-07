# Changelog

## 0.1.0 (unreleased)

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
