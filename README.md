# ERYDON Oikos

[![Verify](https://github.com/erydon-mod/oikos/actions/workflows/verify.yml/badge.svg)](https://github.com/erydon-mod/oikos/actions/workflows/verify.yml)

A furniture mod for **Minecraft 1.21.1 on NeoForge**. Combine polished building blocks, lighting, bedroom furniture, mirrors, sofas, tables, chairs, wall panelling, decorative cabinets, double-sided bookshelves and hidden doors in polished walnut, oak and ebony. Fit a bathroom in white ceramic and bronze. Choose dark leather or pale alum-tawed bindings for the books.

> **NeoForge 1.21.1 source port.** Start with Forgified Fabric API and its Indigo renderer. Oikos registers directly with NeoForge. Existing Oikos item IDs and block states are retained. Back up a save before opening it in a newer game version. This port uses the native connected models, light fittings, biome water and mirror material. The optional shader hooks target Iris 1.8.8+mc1.21.1 and Sodium 0.6.13+mc1.21.1 with the recognised Complementary shader sources. Check lighting, water and mirrors in game with your chosen pack.

**1.0.67** centres furniture, lights and joinery in the inventory and Axiom item palette. The sofa icon shows two seats. Place one seat at a time and add more side by side.

**1.0.66** uses ERYDON Cinzel type and stone controls in the block options and lighting menus. Use the shared **J** shortcut for Creative builders. Aim at a block to preview its options, then choose **Apply**. Drag the preview to turn it. Use **Shift + J** for the switch designer. Aim at a light and press **J** to edit just that fitting.

Right-click to use a fitting. Click the exposed face with a matching piece to make it thicker. **Shift + right-click** places a separate block. With matching [panelling](#building-a-panelled-wall), Shift thickens all faces together. With a configured [switch](#light-switches), it adds another circuit.

The debug stick selects with left-click and changes with right-click. Sneak to cycle backwards.

**1.0.64** fixes lighting across sofa cushions and backs. Light can now pass through the gaps between the carved frame and the seat.

**1.0.63** adds [sofas](#sofas-and-silk) in three styles and three woods. Match the upholstery to your bedding and table lamps with seven silk colours.

**1.0.62** fixes a freeze during map previews of baths. Place shower blocks on top or on the sides to extend the enclosure. Each section can have a different height.

**1.0.61** lets you raise entire shower enclosures and position a sink across a join without occupying its neighbours. Bath taps move to the middle as the bath widens. Pedestal sink rims are one block high and toilet seats match the bidet rim.

**1.0.60** gives each bathroom suite a single resizable sink. Extend a shower in either direction to make a walk-in enclosure. Directional light passes through the shower glass and reaches the openings beneath the fittings.

**1.0.59** added [three bathroom suites](#fitting-a-bathroom) with running water. Choose Modern, Georgian or Gothic fittings, widen a bath or shower, or fit a basin to a table or cabinet.

**1.0.55** softens candles and restores each fitting’s shorter range. Modern and Georgian flush lights cast a soft glow across the ceiling and nearby walls while keeping their downward beam. Light reaches the inside of closed blinds, the recessed fields of thin panelling and individual spiral stair treads. Oak, walnut and ebony herringbone have shallow joints with LabPBR parallax enabled.

**1.0.51** gave every Oikos room light the spotlight’s eight-block reach with compatible shaders. Electric lights still start fading at four blocks and reach half strength at six in both sizes.

**1.0.50** adds [spiral stairs](docs/spiral-stairs.png) and [Georgian and Gothic windows](docs/timber-windows.png) in oak, walnut and ebony. You can [turn a corner](docs/panelling-corners.png) with panelling in one block space. Existing panels keep their placement, thickness and inlay. Modern door icons show the straight bronze lever in all three woods. The slats on [lowered, open blinds](docs/blinds.png) now slope down towards the front. With compatible shaders, sconces on thin panelling can light the recessed door and arch beside them.

**1.0.49** keeps [inlaid borders](docs/inlay-stairs.png) the same size across landings and stair treads. Matching herringbone runs right up to the inlay. Modern doors have a straight bronze lever. Fitted doors have a continuous top rail on both faces and nearby sconces can light the recessed carving. The [nine timber door and arch combinations](docs/fitted-arch-matrix.png) show how the same carving follows a Gothic point, a Georgian curve or a Modern arch.

**1.0.48** fixes fitted doors in timber arches where part or all of the passage is empty. Existing doors refit when the area loads.

**1.0.47** fixes panel doors in stone arches with an empty centre. Existing doors refit when the area loads. The middle panels now sit flush with the sides under a Georgian arch.

**1.0.46** adds [fitted panel doors](docs/fitted-panel-doors.png) that take their shape from an arch. [Gothic timber arches](docs/gothic-arch.png) now share the carved quatrefoils and diamond inlays of the matching panelling.

**1.0.45** gives spotlights a brighter centre and longer reach. The **Brightness** slider now adjusts the light on bottles and shelves inside switched-on wine racks with compatible shaders. The [arch offset](docs/panel-door-placement.png) aligns the front of a panel door with the face of the arch.

**1.0.44** adds [recessed spotlights](docs/spotlights.png) in brass, silver, gloss black and gloss white. Each fitting follows the underside of its ceiling and casts a 20° beam with compatible shaders.

**1.0.43** adds [named bronze plaques](docs/switch-plaques.png) and up to four independent switches per block. Filter the room preview by fitting, open wine racks with items in hand and run railings over lawn and Conquest layers. [Macassar ebony](docs/ebony.png) is 30% darker than in 1.0.42.

**1.0.42** adds [hinged bronze and crystal doors](docs/wine-rack-swing.gif) and recessed lighting to wine racks. Metal railings follow [all eight layer heights](docs/railing-layers.png), with more pronounced Modern and Gothic piers. Ebony is a further 20% darker. Lithotheca can read the full Oikos catalogue again.

**1.0.41** brings [Macassar ebony](docs/ebony.png) to every wood range. Build [glazed wine racks](#building-a-wine-rack), [stackable metal railings](#building-a-railing) and [Georgian timber walls](#building-a-georgian-wall). Panel doors have new carvings and a closer arch fit. Compatible Complementary mirrors lift dark reflections.

**1.0.40** adds a shallow archway position, new door furniture and eight directions for desk lamps. Panel doors keep their swing with connected textures. Dressing tables stand one metre high, the flush light icons show the fittings from below and compatible shaders give the mirrors a sharper reflection.

**1.0.39** fixes a world loading freeze with Starlight. Checking the light at the edge of a chunk could wait for the very terrain being loaded. Fittings and connected furniture keep their normal shapes when you click them.

**1.0.38** adds opening panel doors, matching timber versions of ERYDON arches, alcoves and fireplace surrounds, and three-position blind controls. Look for **ERYDON Oikos** in Creative, Controls and the mod list. The mod ID remains `oikos` and existing brightness settings carry over.

With Lithotheca 1.0.4, point at furniture or select it in the hotbar. **Forms** finds companion pieces such as a panel door and its matching wall panels. **Finishes** keeps the shape while you compare woods. An imported profile takes priority over the included catalogue.

[Bathrooms](docs/bathrooms.png) · [Lighting](docs/lighting.png) · [Switches](docs/light-switches.png) · [Ceilings](docs/coffered-ceiling.png) · [Cornices](docs/cornices.png) · [Parquet](docs/parquet.png) · [Boards](docs/floorboards.png) · [Inlay](docs/floor-inlays.png) · [Tables](docs/tables.png) · [Chairs](docs/chairs.png) · [Wall panelling](docs/panelling.png) · [Cabinets](docs/cabinets.png) · [Tall cupboards](docs/cabinet-stacks.png) · [Displays](docs/cabinet-displays.png) · [Leather shelves](docs/bookshelf.png) · [Alum-tawed shelves](docs/alum-tawed-library.png) · [Hidden doors](docs/alum-tawed-doors.png) · [Report an issue](https://github.com/erydon-mod/oikos/issues)

![Polished walnut, oak and ebony shelves with all twelve pairs of leather bindings](docs/bookshelf.png)

## Building a library

Look for **ERYDON Oikos** or **Functional Blocks** in Creative. Search for `bookshelf`, `alum-tawed` or the name of the wood. The first two rows face you when you place the shelf. The other side has two rows in a different arrangement. The top, bottom and ends are solid polished wood.

| Finish | Give command |
| --- | --- |
| Walnut, leather | `/give @s oikos:walnut_leather_bookshelf` |
| Oak, leather | `/give @s oikos:oak_leather_bookshelf` |
| Ebony, leather | `/give @s oikos:ebony_leather_bookshelf` |
| Walnut, alum-tawed | `/give @s oikos:walnut_alum_tawed_bookshelf` |
| Oak, alum-tawed | `/give @s oikos:oak_alum_tawed_bookshelf` |
| Ebony, alum-tawed | `/give @s oikos:ebony_alum_tawed_bookshelf` |

All six shelves count towards enchanting power. The books are decorative. There is no book storage or crafting recipe. An axe mines the shelf quickly and it drops intact.

The [leather shelves](docs/arrangements.png) mix individual 3D books with short runs of matching volumes. Look for the numbered oxblood pair, the blind-stamped vine on tobacco leather and the crescent on espresso. Each of the twelve designs has a companion binding.

The [24 alum-tawed designs](docs/alum-tawed.png) give the [pale library](docs/alum-tawed-library.png) 48 different spines. Slim volumes, broad folios, small stacks and sets of up to four books break up the rows of ivory and gilt. Both collections keep their arrangements when you reload the world. Reversing a block's facing swaps the two main book selections.

Place shelves with the same wood and binding side by side to build [one continuous case](docs/bookwall.png). Individual books span the joins, even if you place some shelves from the other side. The outer frame is three pixels thick at 64×. Each inner shelf is two pixels thick, including where blocks stack. Break the row and the exposed ends regain their uprights. A change of wood or binding, a corner or a step in the shelf height keeps a solid end where the cases meet.

![Front and reverse of six connected walnut shelves](docs/library.png)

The illustrations render the actual models and textures offline. This divider uses north-facing shelves at X 11–13, Y 64–65, Z 3 to show all twelve upper rows across six blocks.

## Building a wine rack

Search for **Wine Rack** or use `/give @s oikos:ebony_wine_rack`. The rack sits in the back half of the block, with its bottles facing you. Leave space behind it to see through the empty bins.

Use matching wood and face the racks the same way. The first row has diamond bins on a plinth. The second presents bottles at 45° with their labels facing out. Higher rows have square cubbies. If you remove the base, the two rows immediately above adapt to their new heights.

Right-click the cabinet or either open door, even while holding an item. To extend the rack, use a matching rack on the side, top or bottom of the case. Sneak to place other blocks against it. The [paired doors](docs/wine-rack-swing.gif) on the front and back of the whole connected run swing out together. Leave half a block clear behind the rack for the rear doors. Click again to close them. The bottles are decorative. Each tier has six arrangements, chosen by position so the bottles stay put.

Each row has a recessed light strip. Press **Shift + J** in Creative and select the rack in the [switch designer](#light-switches). One marker controls the connected run, independently of the doors. The strips start off and emit Minecraft light level 12 when switched on. With Iris and Complementary Unbound r5, **Brightness** adjusts the light on the bottles and shelves in each case. Opening the glass leaves the lighting alone.

With ERYDON high-polish glazing enabled in supported Complementary shaders, the glass uses the same reflections as ERYDON crystal. The bronze frames have open diamonds, diagonal corner braces and paired pulls.

![Three tiers of glazed wine racks in walnut, oak and ebony](docs/wine-racks.png)

## Upgrading to 1.0.15

**Back up your world before updating.** The old `*_plain_cabinet` and `*_antique_cabinet` identifiers have changed to `*_modern_cabinet` and `*_georgian_cabinet`. Replace those blocks and items in a test copy. They have no automatic migration and can disappear on save. Glazed cabinet IDs are unchanged.

Chairs retain their IDs. Break and replace any old chairs to add their taller backs.

## Fitting a bathroom

Find **Shower Cubicle**, **Bath**, **Sink**, **Toilet** and **Bidet** in ERYDON Oikos or Functional Blocks. All [three suites](docs/bathrooms.png) use white ceramic and bronze fittings.

| Creative search | Details | Example |
| --- | --- | --- |
| `#style:modern` | Soft corners, flat spouts and a square rain head | `/give @s oikos:modern_shower_cubicle` |
| `#style:georgian` | Rounded roll-top bath, turned feet and cross taps | `/give @s oikos:georgian_bath` |
| `#style:gothic` | Faceted bowls and pointed arches moulded into the ceramic | `/give @s oikos:gothic_sink` |

**Extend a [shower](docs/bathroom-expansion.png)** by placing a matching shower against one of its sides. Each section starts with a tray and a head two blocks high. Leave the front open for access. The controls stay on the rear wall.

**Raise a section** by placing another shower on its top face. You can also aim at the floor of the tray from above. Each extra block raises just that section by one block. Break the top extension to bring its head back down. Repeat on neighbouring sections to make an even top.

**Widen a bath** by placing matching sections side by side at the same height and facing. Start at the foot and leave space for the tap end. One set of taps sits in the middle, even when the centre falls between two sections.

**Resize a [sink](docs/bathroom-sinks.png)** by pressing **J** in Creative and changing **Large**. Both sizes occupy one block and the bowl can overlap neighbouring blocks. You can also use the debug stick's `large` setting.

**Position a sink** with **Offset** in the same menu or the debug stick. Choose `centre` for a wide basin that reaches into the blocks on both sides. Choose `left` or `right` to shift it half a block and centre it over a join. Existing wide basins keep their position.

**Change the pedestal** by sneaking and right-clicking with both hands empty. Sinks start without a pedestal on Oikos tables and cabinets. A pedestal sink's ceramic rim is one block above the floor. Leave room above for the taps. Toilet seats and bidet rims sit at the same height.

**Change the [Georgian bath](docs/georgian-bath.png) to solid bronze** with the vanilla debug stick. In Creative with operator permissions, left-click until `bronze` is selected. Right-click to change the entire bath. Set `bronze` back to `false` for white ceramic. This finish is exclusive to the Georgian bath.

**Right-click** any part to [switch the water on or off](docs/bathroom-states.png). A joined bath or shower switches together. The toilet lid lifts and the bowl swirls until you switch it off. The settings survive a reload. Water stays inside the fixture. Use a pickaxe to recover each section. A sink, bath section or two-block shower section drops one item in Survival. Each extra shower block you place also returns one item.

### Water and shaders

With the reviewed shader APIs, the water uses Daedalon’s stationary basin material. The client passes the water surface, streams and shower spray lines to the shader separately from the ceramic, glass and bronze. Oikos uses Daedalon’s bridge when that build provides its water hook. The standalone bridge supports Iris 1.8.8+mc1.21.1 and Sodium 0.6.13+mc1.21.1. Without an active shader the water takes its colour from the biome. The illustrations show the geometry in an offline studio, with a sample colour for water.

The client animates drops and ripples for up to 12 nearby fittings within 14 blocks and plays water sounds for the nearest four. The Minimal particle setting leaves the steady streams and pools visible.

![The three suites, from modern to Gothic](docs/bathrooms.png)

## Building a table

Search for **Table** in Creative. Place one section for a **half-block coffee table**. Place another of the same kind on top to raise it to **dining height** within the same block. Click the side to extend the table. Shift and click the top to place a separate table above it. Breaking a full table section in Survival returns both items. Existing dining tables keep their height.

Click the side to lengthen a table, add another row to widen it, or turn a corner. Each fresh section starts low. Only sections of the same wood, style and height join. The legs sit about three pixels in from each edge on the 64-pixel grid. A rectangle has four legs at any size. An L has six, including a shared post where the two inner rails meet. Fill in that corner and the extra post disappears. Remove a section to move the legs and trim back to the new edges.

| Style | Detail | Walnut | Oak | Ebony |
| --- | --- | --- | --- | --- |
| Modern | Plain top, a thin line at the edge and tapered legs | `oikos:walnut_modern_table` | `oikos:oak_modern_table` | `oikos:ebony_modern_table` |
| Georgian | Turned legs and a star on the reeded apron | `oikos:walnut_georgian_table` | `oikos:oak_georgian_table` | `oikos:ebony_georgian_table` |
| Gothic | Chamfered posts and a continuous band of open arches | `oikos:walnut_gothic_table` | `oikos:oak_gothic_table` | `oikos:ebony_gothic_table` |

The Gothic apron has three pierced arches per block. Its lozenges meet at each joint. The moulding and the inlay both turn the corner on L-shaped layouts.

![Walnut dining tables with pairs of oak dining and coffee tables](docs/tables.png)

## Choosing a chair

Search for **Chair** in Creative. All five designs come in oak, walnut and ebony. They face you when placed on the floor. Allow a one-block footprint and two clear blocks of height. The four period chairs stand **1.5 blocks** tall with seats at **45/64** of a block. The Shell has a lower, reclined back that reaches **79/64 of a block** (about 1.23 m). Breaking either half in Survival drops one chair. The chairs are decorative and have no sitting action.

**To tuck a chair in**, face it towards the side of a full-height table. Right-click the seat or back with an empty hand or a different item. Click again to pull it out. This works with every chair and either wood. The Klismos, Shell, Georgian and Gothic chairs slide 26/64 of a block (about 41 cm). The Thronos moves 5/64 (about 8 cm) so its arms clear the edge.

If two chairs face the same table section at right angles, pull one out before tucking the other in. The Thronos stops short enough to share that corner. Removing the table in front of a tucked chair pulls it back out.

| Design | Creative search | Walnut | Oak | Ebony |
| --- | --- | --- | --- | --- |
| [Klismos](docs/klismos.png) | `#style:greek` | `oikos:walnut_klismos_chair` | `oikos:oak_klismos_chair` | `oikos:ebony_klismos_chair` |
| Thronos | `#style:greek` | `oikos:walnut_thronos_chair` | `oikos:oak_thronos_chair` | `oikos:ebony_thronos_chair` |
| Georgian | `#style:georgian` | `oikos:walnut_georgian_chair` | `oikos:oak_georgian_chair` | `oikos:ebony_georgian_chair` |
| Gothic | `#style:gothic` | `oikos:walnut_gothic_chair` | `oikos:oak_gothic_chair` | `oikos:ebony_gothic_chair` |
| [Shell](docs/shell.png) | `#style:modern` | `oikos:walnut_shell_chair` | `oikos:oak_shell_chair` | `oikos:ebony_shell_chair` |

The klismos has sabre legs and a bowed back with a scalloped crest. The broader thronos has curved arms and a seven-leaf palmette beneath a raised, gilded Greek key. Gilt bands wrap the leg capitals and feet. A narrow strip of contrasting wood runs around the seat.

The Georgian chair has cabriole legs and a pierced vase splat. The star on its crest matches the Georgian wall panels. The Gothic chair repeats the twin lancets and quatrefoil of the Gothic panels above three diamond inlays. In each design with inlay, walnut and ebony take oak, and oak takes walnut.

The Shell has a dished wooden seat sized to pass between the table legs with a downturned front edge. Two bentwood arches support the seat. A single curved spine carries the wraparound back. Look for the contrasting ply along both edges and two wooden pins on the back.

![Klismos, thronos, Georgian, Gothic and Shell chairs in walnut above and oak below](docs/chairs.png)

## Sofas and silk

Search for **Sofa** in Creative. Choose Modern, Georgian Chesterfield or Gothic in oak, walnut or ebony. One block makes an armchair. Place another of the same style and wood beside either arm to extend it. The new seat copies the direction and silk, and the arms move to the ends. Break a seat to shorten or split the sofa.

Choose `silk` with the debug stick to recolour the whole sofa. Choose `facing` to turn an armchair or reverse a joined sofa. A Modern sofa starts in moss, a Georgian in dark blue and a Gothic in burgundy.

[The seven colours](docs/silks.png) are duck egg, burgundy, ivory, white, light grey, dark blue and moss. The same dyes work on bedding and fabric table lampshades. With supported versions of Complementary Unbound, the second thread colour catches the light as you move. Without the shader, the cloth keeps its base colour.

## Furnishing a bedroom

Search for **Four-Poster Bed**, **Bedside Table**, **Dressing Table** or **Mirror** in Creative. Each comes in oak, walnut and ebony, in Georgian, Gothic and Modern styles. The matching tall cabinets serve as wardrobes.

**Beds** need two free blocks from foot to head and three blocks of clear height. Add matching beds along either long side to extend the canopy. Set `bedding` with the debug stick on any part to change all the joined bedding to one of the seven [silks](#sofas-and-silk). Each mattress still has its own sleeping place and respawn point. Click a mattress or post to sleep.

**Dressing tables** stand one metre high. Place matching sections side by side to extend a dressing table or bedside table. Put a chair in front of a dressing table, empty both hands and right-click to tuck it in. Bedside tables are five eighths of a block tall. Desk and [table lamps](#lighting) sit on any section with a free block above it.

[See the dressing tables with lamps](docs/dressing-tables.png)

**Mirrors** follow the depth of the panelling behind them. Place matching tiles on the same plane to extend the glass across or upwards. The stepped bronze trim, Georgian shells or Gothic spandrels move to the new perimeter. With Iris 1.8.8+mc1.21.1 and supported Complementary Unbound r5 shaders, the nearest visible mirror projects the surrounding room. You can look straight into it and see the wall behind you. Joined tiles share one view. This local view uses nearby loaded blocks and leaves out entities, fluids and other mirrors. Distant mirrors and uncovered areas keep their normal material, including ERYDON Silver Gloss where available. Without shaders the glass is plain silver.

## Building in polished wood

Search for **Polished Oak**, **Polished Walnut** or **Polished Ebony** in Creative. All three woods include a full block, horizontal and vertical layers, a square vertical slice, regular stairs and both sections of a shallow stair. They share the 6×6 grain map with the furniture.

- **Layer** — Click above or below a block to lay a horizontal board. On a side face, click high to start at the ceiling or low to start on the floor.
- **Vertical Layer** — Place it against a wall to cover the whole face. Click the exposed face with another layer to thicken it.
- **Vertical Slice** — Aim at a corner of the floor to start a square post. Click either inside face to widen it. To fill the joint between two walls of panelling, start at 1/8, widen to taste, then click the top to continue the post in the same corner. Each segment has its own thickness.
- **Shallow Stairs** — Face uphill. Place the Bottom section, then the Top one block farther along at the same level. Together they rise one block in four quarter-height steps. Repeat the pair one block higher. Both sections turn corners.

The three layer shapes grow in eighths up to 8/8. Click a broad face of a horizontal layer to add another. Hold Shift to place a separate piece on the face you click. Mining returns one item per layer.

## Building a spiral stair

Leave a 3×3 space and place **Spiral Stairs** in the centre. Stack the posts to add four steps and a quarter turn per block. Four sections make a full turn. The top post carries the landing, which moves up or down when you add or remove a section. You can also extend the stair downwards. Try `/give @s oikos:oak_polished_stairs_spiral_large`.

![Four stacked sections in each wood](docs/spiral-stairs.png)

## Fitting timber windows

Search for **Window** in the Oikos tab. Georgian, Gothic, Modern, Romanesque and Byzantine windows come in oak, walnut and ebony. Each Byzantine column has its own sun fan, even when several windows stand side by side. Stack three blocks for two columns of five tall crystal panes beneath the fan. The glazing bars match the timber frame.

- Place matching blocks side by side or stack them. The frame lines up with the edge of a 2/8 vertical layer or single wall of panelling. The top row is fixed. Build at least two rows for opening leaves.
- At a free end, face across the run and click the window with another matching window to turn the corner in the same block. Sneak to extend the run instead.
- Right-click a vertical face to open or close the connected windows. Use a matching piece to keep building. Wide windows open at the ends. Redstone can open a run, which stays open when power is removed.
- Aim at a window and press **J** in Creative to change the glass, put the sill inside or outside, or remove it. The two mirrored glass options put the reflective surface on opposite faces. Moving the sill from outside to inside reverses that surface.

![Georgian and Gothic windows closed and open in all three woods](docs/timber-windows.png)

## Laying parquet

Search for **Floorboard**, **Herringbone** or **Basketweave** in Creative. Oak, walnut and ebony herringbone use square-ended staves laid parallel to the block edges. They meet at right angles to form a diagonal zigzag. The basketweave has oak ribbons with walnut centres and small oak diamonds set into walnut squares.

With LabPBR parallax enabled, the narrow joints sit slightly below the polished staves in all three woods. Ebony keeps the fine grain of plain ebony, following the direction of each stave.

| Pattern | Block | Layer | Stairs |
| --- | --- | --- | --- |
| Oak floorboards | `oikos:oak_floorboards_block` | `oikos:oak_floorboards_layer` | `oikos:oak_floorboards_stairs` |
| Walnut floorboards | `oikos:walnut_floorboards_block` | `oikos:walnut_floorboards_layer` | `oikos:walnut_floorboards_stairs` |
| Ebony floorboards | `oikos:ebony_floorboards_block` | `oikos:ebony_floorboards_layer` | `oikos:ebony_floorboards_stairs` |
| Oak herringbone | `oikos:oak_herringbone_block` | `oikos:oak_herringbone_layer` | `oikos:oak_herringbone_stairs` |
| Walnut herringbone | `oikos:walnut_herringbone_block` | `oikos:walnut_herringbone_layer` | `oikos:walnut_herringbone_stairs` |
| Ebony herringbone | `oikos:ebony_herringbone_block` | `oikos:ebony_herringbone_layer` | `oikos:ebony_herringbone_stairs` |
| Oak and walnut basketweave | `oikos:basketweave_block` | `oikos:basketweave_layer` | `oikos:basketweave_stairs` |

Lay a floor with full blocks or click a horizontal layer with another matching piece to build up in eighths. Stairs turn like ordinary wood stairs. The pattern follows the floor across all three shapes, including the treads of a turning staircase. Each pattern has its own 6×6 Synapheia sheet with matching LabPBR maps.

![Oak and walnut herringbone and two-wood basketweave on blocks, layers and stairs](docs/parquet.png)

Each floorboard is **⅓ m wide and 2 m long**. The boards run east to west. A six-metre square holds eighteen rows of three lengths. The butt joints stagger across the repeat, so a board can start in one block and finish two blocks away.

![Oak and walnut floorboards with staggered joints and all three building shapes](docs/floorboards.png)

### Laying a connected border

Inlaid blocks, layers and stairs carry the border on their exposed sides and underside as well as on top. Use the same blocks for a floor, a wall or a ceiling. Each surface forms its own border automatically. Thin edges show the corresponding slice of the full pattern.

Search for **Inlay** in Creative. Choose the Georgian compass rose, Gothic quatrefoil or Modern square key. All three fit polished timber, floorboards, herringbone and basketweave. The line is oak in walnut and ebony, or walnut in oak. All three basketweave borders meet the same plain two-wood centre.

1. For a continuous herringbone floor, fill the whole area with one block such as `oikos:oak_herringbone_gothic_block`. Only the perimeter shows the inlay. A different wood or trim starts a separate border.
2. You can also lay a one-block rim of polished inlay around plain herringbone of the same wood. For a 5 × 5 square, try 16 `oikos:oak_polished_gothic_block` around 9 `oikos:oak_herringbone_block`. The parquet continues under the trim, including at the corners. Each face follows its own neighbours. Where several plain patterns meet, that face keeps its polished grain. For irregular shapes, use the inlaid herringbone throughout.
3. Extend the run onto matching stairs or layers. A top-aligned or full-height layer meets a full block. A stair can carry the line across a rise of up to half a block, including the step between successive stair blocks. The interior stair riser stays plain, just as it does on stone stairs.

The 6 × 6 timber repeat and 47 border tiles are independent. Synapheia selects a border tile for each direction and maps each tread to its part of the top tile. A fully surrounded face shows the grain alone. Inlaid floorboards, basketweave and herringbone always keep their chosen pattern.

![Full-size borders crossing stairs and landings, with a Gothic frame around plain herringbone](docs/inlay-stairs.png)

![Georgian, Gothic and Modern borders on walnut and oak herringbone, including inside corners](docs/floor-inlays.png)

## Building a panelled wall

**Upgrading from 1.0.12 or earlier** — All six panelling identifiers have changed. Back up your world first. Existing panels and stored panelling items can disappear when an older world is saved. Square becomes Modern and Antique becomes Georgian. Gothic replaces Raised and Fielded. There is no automatic migration.

Type `#style:modern`, `#style:georgian` or `#style:gothic` in Creative search to find the panelling alongside matching ERYDON blocks. Use `#style:greek` for the klismos and thronos. These searches also work with Oikos alone.

Search for **Panelling** in Creative. Each panel starts at **1/8** of a block and has the same carving on both sides. Panelling uses the same placement controls as ERYDON multiface layers.

- **Choose sides** in Creative with **J**. Toggle North, South, East, West, Ceiling or Floor. Add a second side before switching the last one off. The preview updates immediately. Choose **Apply** to save the layout, layers and inlay together.
- **Start a run** by right-clicking the wall, floor or ceiling you want to line. The panel sits against that surface.
- **Turn a corner** with a matching panel in hand. Right-click the side of the small centre post facing the wall you want to cover. You can also click the adjoining wall directly. The post helps you aim and leaves the passage clear.
- **Thicken the panelling** with **Shift + right-click** while holding the same panel. This keeps ordinary clicks free to add faces. All faces in that block grow together by **1/8**, up to **8/8**.
- **Copy a corner** in Creative with Ctrl + Pick Block. Place it in an empty space to repeat the layout, thickness and inlay.

Floor and ceiling faces automatically use the matching coffered ceiling design in the chosen wood. Wall faces retain their panelling, including at corners. Georgian and Gothic inlay choices carry through to the coffers.

All six faces can share a block space. Use the same wood and style throughout that block. Each wall follows the height of its own run, so a tall arch can meet a low dado at a corner. Panels placed in earlier builds already work as the first face.

Use the debug stick to cycle `layers` on a single block. Mining a panel in Survival returns one item per layer.

| Profile | Walnut | Oak | Ebony |
| --- | --- | --- | --- |
| Modern | `/give @s oikos:walnut_modern_panelling` | `/give @s oikos:oak_modern_panelling` | `/give @s oikos:ebony_modern_panelling` |
| Gothic | `/give @s oikos:walnut_gothic_panelling` | `/give @s oikos:oak_gothic_panelling` | `/give @s oikos:ebony_gothic_panelling` |
| Georgian | `/give @s oikos:walnut_georgian_panelling` | `/give @s oikos:oak_georgian_panelling` | `/give @s oikos:ebony_georgian_panelling` |

Match the wood, profile, edge and thickness to join panels. At full depth, opposite edges on the same axis also join. A single row makes a low dado. Stack two rows to give the Gothic and Georgian designs a tall centre panel. A third row adds a separate dado below it. Taller walls repeat the lower panels beneath the crown. Modern panelling keeps its regular grid. Adjacent panels share the upright where their frames line up.

Gothic panelling and tall Gothic cupboards share one pointed arch over twin lancets. The four lobes of the quatrefoil and the diamonds are inlaid with oak on walnut or walnut on oak. Single wall panels have solid diamonds and two-block panels have pairs of outlined diamonds. The separate dado on taller walls repeats the inlay under three narrow arches.

Georgian panelling and cabinets share a cornice with 19 dentils across each block. The spacing continues across the join, even where one panel above a bookcase meets a tall arch. Modern and Gothic panels share the stepped trim of Modern, Gothic and Glazed cabinets.

To hide or restore the Gothic inlay or Georgian star, sneak and right-click either face with both hands empty. This changes both faces of the selected panel, including both halves of a tall arch. The Gothic dado can be changed separately. You can also use the debug stick's `inlay` property.

![Modern, Gothic and Georgian panelling in walnut and oak with four example thicknesses](docs/panelling.png)

![Inside and outside corners in Gothic oak, Georgian walnut and Modern ebony](docs/panelling-corners.png)

## Fitting a panel door

Search for **Panel Door** and choose oak, walnut or ebony. Modern doors have four recessed bands and straight bronze levers. Georgian doors have six raised panels, a compass inlay and faceted knobs. Gothic doors pair lancets with linenfold carving and pointed drop pulls. The carving and [bronze fittings](docs/door-ironmongery.png) appear on both faces.

1. Start with one block. Stack a second above it to make a walk-through opening. Add matching pieces to either side for a wider door.
2. Right-click the face to swing the whole door. One column opens on a single hinge. Wider doors open at both outer edges, with any extra centre sections retracting towards the hinges. The swing uses the same timing as the cupboards and hidden doors.
3. For an Oikos or ERYDON arch, face the opening and place the door blocks in the row immediately in front. Use the same wood and door style throughout the door. The arch can be a different style or material.
4. Cover the full width and height of the arch with door sections. The passage behind the door can be empty or contain invisible arch sections, in both Oikos timber and ERYDON stone arches. A three-wide, four-high arch takes twelve pieces. When the rectangles match, the timber moves flush with the arch and the handles project towards you. Taking out a section restores the ordinary design.

The arch sets the outline on both faces. The door style sets the carving. Gothic doors have folded boards with a broad inlaid border, Georgian doors pair fine reeds with a narrower bead, and Modern doors have slim battens and a square rebate. On a wide door the centre point tucks into the outer leaf as it swings. Existing fitted doors use the new profiles without replacing any blocks.

Use the debug stick to select `offset` for a manual position. The default `centre` fits automatically when complete. Choose `arch` to keep the flush position even while building, `reveal` for a slight recess or `arch_centre` for the halfway position. The `front` and `back` settings stay in the door’s own block.

With compatible shaders, nearby Oikos lights reach the recessed panels on both faces of a closed door. The solid timber still stops the light passing through to the next room.

![Plan view of an incomplete door and its automatic fit when finished](docs/panel-door-placement.png)

![Modern, Georgian and Gothic doors fitted to timber arches](docs/fitted-panel-doors.png)

[Watch the three doors swing](docs/panel-door-swing.gif)

![Single doors, paired leaves and recessed panel doors in all three styles](docs/panel-doors.png)

## Arches, alcoves and fireplace surrounds

Search for **Arch**, **Alcove** or **Fireplace Surround**. Choose Georgian, Gothic or Modern timber in any of the three woods. Use matching sections facing the same way. The profiles, mouldings and openings follow the corresponding ERYDON pieces.

- Arches span up to six columns before starting another arch. Aim through the opening to use the door. Hold a matching arch piece or the debug stick to select an empty section of the arch itself.
- Alcoves join in widths of one to three. Four columns form two equal niches.
- For a fireplace, start with three columns and three rows. Leave out the bottom centre block for a surround without a hearth.

Search for **Arch Layer** to build a shallow arch in oak, walnut or ebony. Place the first piece against a wall. Click its edge, top or underside to extend the opening. Each section starts at **1/8** of a block. Click the exposed front with the same item to add an eighth. Hold Shift to place a separate piece in front. You can thicken individual sections up to **8/8**. Mining returns one item per layer. Use the regular **Arch** for automatically fitted panel doors.

![Georgian walnut, Gothic oak and Modern ebony arches at one, three and eight layers](docs/arch-layers.png)

On an older assembly, add or remove a section to refresh the whole design.

The two corners above the opening on a Gothic arch carry the same four-lobed carving and contrasting wood as the wall panelling. Both sides have the detail, even without a door.

Gothic alcoves carry the same inlaid carving on the front. A single alcove has two small quatrefoils. Wider niches add diamond inlays beside each quatrefoil.

![Gothic oak arch with walnut inlay beside matching wall panels](docs/gothic-arch.png)

![Timber versions of ERYDON arches, alcoves and surrounds](docs/joinery.png)

## Building a railing

Search for **Railing** in Creative. Modern railings have horizontal blades between square piers with broad caps. Georgian railings have a row of rings beneath spearheads, with collars on alternate bars. Gothic railings have paired lancets, pointed arches and fluted piers with pointed finials. Choose forged iron or polished bronze for each section.

- **Build a run.** Place matching styles side by side, diagonally or two blocks along and one across. Leave the intervening spaces clear for a diagonal. Iron joins bronze within the same style. Runs can meet a wall, a single square, circular or Gothic ERYDON column, a DAEDALON entasis column or a compatible upright pillar. The end rails reach farther into narrow shafts.
- **Make it taller.** Place another row directly on top. Matching panels carry their uprights through the join, with feet at the bottom and finials at the top. Extend just part of a row for a stepped screen.
- **Follow a stair.** Place sections on slabs, ordinary stairs or shallow stairs and continue onto the landings. A second row follows the incline of the first. The railings also recognise ERYDON ramps and sloping glazing.
- **Follow a layered floor.** Place the railings on Oikos, ERYDON, Botanikos lawn or Conquest layers. Other layered floors with a full, flat surface are measured to the nearest eighth of a block. Each upright sits on its own support and the rails slope between them. Straight runs can continue from eight layers up to the next block row. For angled runs keep the sections in one block row. For an older floating run, change the post spacing once to refit the whole run to the floor. Cycle back to the original spacing if you want to keep it.
- **Change the posts.** Right-click the side with an empty hand or a different item. The whole connected run, including stacked sections, cycles through decorative posts every two, three, four or five blocks, at junctions only, or none. The default is every four. Slim uprights stay in place when the decorative posts are off.

![Iron and bronze railings in three styles, with a stair, oblique return and double-height screen](docs/railings.png)

## Building a Georgian wall

Search for **Georgian Wall** or use `/give @s oikos:oak_georgian_wall`. Oak, walnut and ebony follow the stone wall’s turned balusters, fluted piers and moulded coping. Mix the three woods in a run or turn a corner. The same empty-hand spacing control works across the connected wall. Follow ordinary or shallow stairs from one landing to the next.

![Georgian timber walls with a pier, stair flight and oblique turn](docs/georgian-walls.png)

## Slatted blinds

Place matching blinds side by side or stack them in the same plane. Right-click any section to cycle **raised → lowered with slats open → lowered with slats closed**. Click the headrail when the blind is raised.

A [switch](#light-switches) linked only to blinds follows the same three steps. If the linked blinds start in different positions, the first press raises them together. Add any lights to the switch and the lights decide the next position. Switching on raises the blinds. Switching off lowers them and closes the slats.

![The three positions of oak and walnut slatted blinds](docs/blinds.png)

## Lighting

Find the twenty fittings in Creative by searching for a fitting or using the ERYDON Oikos tab.

| Style | Freestanding | Wall | Ceiling |
| --- | --- | --- | --- |
| Modern | Curved desk lamp and polished bronze cube table lamp | Angled picture light and shaded sconce | Spotlights, flush disc and wide bar pendant |
| Georgian | Brass desk lamp and slim table lamp with a silk shade | Bronze picture light and Selenephos uplighter | Flush bowl and suspended Selenephos uplighter |
| Gothic | Desk candlestick and brass urn table lamp with a fluted silk shade | Two or three candles | Eight or twelve candles on a wheel |

**Plan the reach.** With Iris and Complementary Unbound r5, electric fittings hold their main beam at full strength for four blocks. It falls to half at six blocks and zero at eight. Measure vertically from the opening. For candles, measure in any direction from the flame group. Standard and large candles reach 1.69 and 2.25 blocks on a desk, 2.17 and 2.75 on a wall and 3.47 and 3.88 on a chandelier. Beam width, shadows, the angle of the surface and the soft glow around a shade still affect how bright the surface looks. Wine rack strips light only the inside of their case.

**Fit a spotlight** by clicking the underside of a solid ceiling, top slab, Oikos or ERYDON coffer, horizontal layer or ERYDON ceiling cover. Leave the block directly underneath free. The fitting follows the surface through all eight layer heights. It measures 12 cm across with a 2 cm rim and projects 1 cm into the room.

The 20° beam shines straight down. Three blocks below the lens the pool of light is about 1.06 m across. Without those shaders the lens still lights up. Right-click the fitting to switch it, or choose **Spotlights** in the switch designer to link a group.

![Brass, silver, gloss black and gloss white spotlights with the lens lit and unlit](docs/spotlights.png)

**Hang a pendant** under a solid ceiling. Place another of the same pendant on its underside to lower the fitting one block. Repeat to lengthen the drop. Break the lowest section to shorten it. The Gothic chandelier and Georgian bowl each have one central extension chain, with three supports fanning out from the bottom. The Modern bar hangs from two cables. The two flush ceiling lights stay against the ceiling.

**Switch any fitting** by right-clicking it. You can keep a block or tool in hand. Sneak with a block to build against the fitting. The debug stick still edits properties. On a pendant you can click the ceiling plate, the drop or the fitting itself. The whole pendant switches together and keeps its setting as you extend it. A pickaxe removes a fitting. Ceiling and tabletop fittings drop if you remove their support. Picture lights and sconces stay in place.

**Enlarge a Gothic candle fitting** with the debug stick. Left-click to select `size`, then right-click to change `standard` to `large`. The desk and wall versions gain a taller centre candle. The chandelier gains a wider wheel and four more candles. You can change its size from any part of the drop.

**Mount a picture light or sconce** by clicking a side or the underside of an overhang. A top or bottom click turns the fitting towards you. You can remove a temporary mounting block and rotate the fitting with the debug stick. Leave the adjacent space clear. The plate follows the wood from 1/8 to 8/8 as you add layers. Place a picture light a block above the frame. The [Georgian Picture Light](docs/georgian-picture-light.png) has a stepped rose on Georgian panelling, a quatrefoil on Gothic and a plain disc on Modern. Its bronze shade houses [two frosted candle bulbs](docs/georgian-picture-light-bulbs.png).

**Light an alcove** by placing a wall fitting in the air just in front of its upper section. Select `offset` with the debug stick and right-click to slide the whole fitting inward, in eighths of a block. Start with `4` on an ERYDON alcove. The default `0` follows the wall or panelling. The deepest setting is 7/8 including any automatic panel recess. The click target and light source follow the fitting.

**Light a sculpture** by setting `extended=true` on either picture light. The longer arm puts the aperture 55/64 of a block out from the plate. Both styles direct their wash back towards the supporting wall, including on the long arm. Use the short arm for paintings. DAEDALON busts and statues cast shadows from a smaller solid core so that light can reach the carved surface.

**Place a desk lamp, table lamp or candlestick** on a bedside table, either half of a dressing table, a coffee or dining table, a solid top face, a slab or a flat horizontal layer. Leave the block above the surface free. The base, click target and light follow the exact height of the top, even on the thinnest board.

**Turn a desk lamp** by selecting `facing` with the debug stick. Right-click to turn it 45° or sneak and right-click to go backwards. Placement also follows the nearest of eight directions. The Georgian and Modern beams follow the lamp head. The Gothic candlestick casts light in all directions.

**For a seven-candle candelabrum**, aim at the Gothic Desk Candlestick in Creative and press **J**. Choose **Size → Grand** and **Apply**. Small has one candle and Large has three. Grand sits on a single block and measures 1.37 blocks across and 1.31 blocks high. With supported shaders its light reaches up to 4.75 blocks. Like the other candles, it leaves vanilla light levels unchanged.

[Compare the eight angles and the new flush light icons](docs/lamp-directions.png)

**Choose a table lamp** by searching for `Table Lamp` in Creative. Fabric shades start in ivory. Use the debug stick to set `silk` on a Modern or Georgian lamp, or `shade` on a Gothic lamp. The Modern lamp keeps its separate `shade` control for square and round shapes. On the Georgian lamp, `facing` chooses which side the toggle sits on.

[Gothic candle tips](docs/candlelight.gif) move between three poses at staggered intervals. With compatible shaders the light on nearby surfaces also varies slightly. This leaves Minecraft light levels unchanged.

![Gothic silk shades and flame positions](docs/gothic-lighting.png)

Existing Georgian and Gothic table lamps keep their positions and switch links. After the update, a placed Georgian lamp takes the new slender design and a Gothic table lantern becomes the urn lamp.

**In the reference Minecraft 1.20.1 shader configuration**, Iris 1.7.6 and Complementary Unbound r5 add visible light on nearby surfaces. Select labPBR under RP Support for the polished metal. Directional Blocklight controls how surfaces catch light. Georgian sconces and suspended bowls send most light upwards, with a softer glow through the bowl. Both flush lights cast a soft glow onto the ceiling and nearby walls alongside their downward beam. Picture lights wash the frame, desk lamps light the work surface and the Modern pendant casts a broad strip along the table. Table lamps cast light down onto the top and a softer glow through the shade. Opaque shades keep the light below them. Gothic tapers cast a short glow in every direction. The range varies from about 1.7 blocks for the single desk candle to just under four for the large chandelier. The wax scatters light around the candle body while the flame, wick and metalwork keep their own finishes.

![Georgian, Gothic and Modern table lamps at the same scale](docs/table-lamps.png)

The effect is visual. Minecraft light levels and mob spawning stay unchanged. Without a compatible shader, fittings still switch, but leave the surrounding surfaces unlit. Oikos applies the lighting in memory and leaves the installed pack unchanged.

![Modern bar, Georgian bowl and Gothic chandelier suspended above Oikos tables](docs/lighting.png)

## Light switches

1. Stand in the room and press **Shift + J** in Creative, or right-click a blank switch. For an individual fitting, aim at it in Creative and press **J**. Preview its options and choose **Apply** to change that light. The shortcut is under **ERYDON Oikos** in Controls. In Survival it opens an existing switch in your inventory.
2. Drag to turn the room, or choose **Plan** for a view from above. Use the slider or scroll over the room to set a radius of 2–18 blocks. The designer remembers it when you close the screen or restart Minecraft. The teal diamond marks your position. The preview looks around columns, cuts away the near wall and hides the ceiling. Hanging lanterns have simplified models so you can see where they sit. Walls, windows and closed bookcases limit the view. Reopen the designer after moving or adding fittings.
3. Click a **+** to link a fitting. Click its tick or its name to unlink it. Open **All devices** to show just the markers you want, such as **Spotlights**, **Lanterns**, **Wine racks** or **Blinds**. **Lights only** excludes racks and blinds. **Link shown** adds all the matches in range, up to 64 devices per switch. The radius and filter leave your existing links intact. **Test switch** still operates the whole circuit.
4. Each connected blind or wine rack has one marker. Give the switch a name of up to 28 characters, choose Georgian, Gothic or Modern and select **Add to inventory**. Editing a switch item updates that item in its existing slot.
5. Place the switch on a solid wall or either broad face of panelling, within 48 blocks of its linked positions in the same dimension. A bronze plaque appears automatically below it, in the matching style. Right-click the switch or its name to operate it. Sneak and right-click with an empty hand to edit just that switch. To change the style, edit the item by using it in the air.
6. To add another switch to the same block, hold a configured switch of the same style and **sneak and right-click** a fitted one. Up to four share a block, each with its own name and links. Mining the block in Survival returns the switches separately with their settings.

![Georgian, Gothic and Modern bronze plaques with sample lettering and groups of two, three and four switches](docs/switch-plaques.png)

**Adjusting brightness.** Drag **Brightness** from 25% to 250% or use the arrow to return to 100%. With compatible shaders this changes Oikos lighting for you, including the strips inside wine racks. The room preview updates when you release the slider. The slider leaves Minecraft light levels and other players’ settings unchanged.

**Making room for a switch.** In Creative, the designer tries the hotbar, any extra Lithotheca slots, then the main inventory. If they are all full, select a slot and check the stack shown. **Drop and save** drops the entire stack at your feet and puts your switch in its place. **Back** or **Esc** returns to the editor with your name and links intact. If the chosen stack changes, the designer asks you to choose again.

**Finding a saved switch.** The switch you just saved appears first, with its slot shown beneath its name. Press **Shift + J** and choose **Inventory** to see every switch you carry, including those made in earlier builds. Lithotheca numbers start at 1 in its extra strip. Count bag rows from the top and slots from the left. Click the name to edit its links.

Choose **Hold** to close the designer with the switch in hand. A switch in either hotbar stays in its slot. A switch in your bag or offhand moves to a free hotbar slot. If the hotbar is full, the two items trade places.

**Two switches for one room.** In Creative, place the same saved item by two doors. Either switch can turn the room on or off. Edit one plate to control just the desk lamps. A press checks the available lights each time. If all are on, they turn off. If any are off, the whole group comes on. You can still use individual light controls.

You can mix Oikos fittings, ERYDON wall lights, Modern lights and pendants, and DAEDALON lanterns. The other mods are optional. Pendant sections share a marker. Switching a lantern preserves its brightness setting. Missing or unloaded fittings are skipped, and switches do not load chunks. The designer previews block models and uses simplified lighting. Test in the room to see the actual shader result.

![The switch designer in Room view with a desk lamp and two sconces linked](docs/light-switches.png)

## Coffered ceilings

Search **Coffered Ceiling** in Creative. Choose Georgian dentils, Gothic lozenges or a Modern stepped frame in oak, walnut or ebony. Each block makes one square bay with the carved side facing down. Lay them side by side for a continuous grid.

A new bay starts at **1/8** against the top of its block. Click its underside with the same ceiling to add a layer downwards, up to **8/8**. Click an edge to extend the grid. Hold Shift to place a separate bay below. Breaking it returns one item per layer. Ceilings already in your world keep their full depth.

![Coffered ceiling profiles at one, three and eight layers](docs/coffer-layers.png)

Click the underside with an Oikos pendant, spotlight or flush light. A small fitting sits inside the carving. A large flush light spans the rim. The Modern bar fits inside the moulding and its two cables splay out to the light. Pendants change the length of their stays so the bowl hangs at the same height as on a flat ceiling. Add another pendant underneath to lengthen the drop.

Keep adjacent bays at the same depth around oversized fittings. A deeper neighbour can hide the edge of a large Modern or Georgian flush light or the stays of a large Georgian or Gothic pendant.

![Georgian oak coffers with a suspended bowl and flush lights](docs/coffered-ceiling.png)

## Fitting cornices

Search **Cornice** in Creative. Choose Georgian dentils, Gothic arches with contrasting diamonds or a stepped Modern profile. All three come in oak, walnut and ebony.

Click the wall in the top row immediately below the ceiling, or click the underside of the ceiling near the wall. Click an exposed end to continue a straight run. Allow one free block in front of the wall for each length. Place picture lights and sconces on the row below.

- For an inside corner, take the first run to the end of the wall. Start the next run on the adjoining wall beside the last piece. The piece at the turn mitres itself.
- For an outside corner, extend one run one block past the wall. Continue around the other face with the same cornice. The extra length becomes a short return.

The cornice drops a quarter of a block and projects 3/16 into the room. It follows either face of a panel at any thickness. The panel underneath makes space for the moulding on the fitted side and returns to its original proportions when the cornice is removed. Both the turn and the corner extensions come from nearby blocks at mesh time.

![Georgian, Gothic and Modern cornices against matching oak and walnut panelling and coffered ceilings](docs/cornices.png)

## Using cabinets

Search for **Cabinet** in Creative. Place a single cabinet under a bookshelf, or put a matching cabinet directly on top to form a pair of full-height doors. You can place blocks against the top or bottom without sneaking. A matching cabinet inherits the facing even when placed from the opposite side.

**Right-click the front** of either half to swing the doors open or closed. The doors stay where you leave them. Clicking the back, sides, top or bottom leaves the doors alone.

Cabinets are decorative and have no inventory. Items and display settings from the 1.0.5 test build do not transfer.

![Modern, Gothic, Georgian and Glazed cabinets in walnut and oak](docs/cabinets.png)

| Front | Walnut | Oak | Ebony |
| --- | --- | --- | --- |
| Modern | `/give @s oikos:walnut_modern_cabinet` | `/give @s oikos:oak_modern_cabinet` | `/give @s oikos:ebony_modern_cabinet` |
| Georgian | `/give @s oikos:walnut_georgian_cabinet` | `/give @s oikos:oak_georgian_cabinet` | `/give @s oikos:ebony_georgian_cabinet` |
| Gothic | `/give @s oikos:walnut_gothic_cabinet` | `/give @s oikos:oak_gothic_cabinet` | `/give @s oikos:ebony_gothic_cabinet` |
| Glazed | `/give @s oikos:walnut_glazed_cabinet` | `/give @s oikos:oak_glazed_cabinet` | `/give @s oikos:ebony_glazed_cabinet` |

Match both the wood and the style. Modern doors have long panels and brass handles. Georgian fronts have star inlays and ring pulls. Single Gothic cupboards have paired lozenges in a square frame with brass pendants. On tall Gothic cupboards the arch and its inlaid quatrefoil split down the middle as the doors open. Both carved designs take oak inlay on walnut and walnut on oak. Glazed doors have arched frames. In a stack of three or more, the top two blocks share a pair of tall doors. Every block below them has single cupboard doors and opens independently. The rails between cupboards line up with the wall panelling. Only the top carries a cornice.

For example, a four-block stack has two single cupboards below a double. Add another block on top and the double moves up one row. Each display stays in its original block.

![Tall walnut pairs and three-block oak stacks with single cupboards at the base](docs/cabinet-stacks.png)

### Choosing a display

Use the vanilla debug stick in Creative with operator permissions (`/give @s minecraft:debug_stick`). **Left-click** any face to select a property, then **right-click** to cycle its values. Sneak to cycle backwards.

- Select `display` on the block you want to change. The action bar shows the room and the [arrangement name](docs/cabinet-displays.png), such as **Kitchen · Glassware**, even behind closed doors. Each click changes only the targeted block.
- Each half of a tall cabinet can have its own contents. Try putting glasses above a set of blue willow dishes. When you stack a new block it starts with a complementary arrangement. Removing a neighbour or opening the doors preserves each block’s selection.
- Only the two halves of a double cupboard share `open`, `facing` and any `inlay`. The stack sets each section’s position automatically. To toggle the inlay on Georgian or Gothic cabinets, you can also sneak and right-click with both hands empty.

| Room | Arrangements |
| --- | --- |
| Kitchen | Blue willow, The larder, Copper & pewter, Glassware |
| Office | The writing desk, The map room, The counting house |
| Bedroom | House linen, The dressing table, The milliner |

## Building a hidden door

Search for **Hidden Bookshelf Door** in Creative. Use the ordinary shelf for the fixed wall and the matching door blocks for the part that opens. The door has deeper false books on the room side and a solid wood panel with a brass pull on the passage side. The bookcase and its frame sit flush with the front of the wall and take up **1/4 of a block** in depth.

| Finish | Give command |
| --- | --- |
| Walnut, leather | `/give @s oikos:walnut_leather_bookshelf_door` |
| Oak, leather | `/give @s oikos:oak_leather_bookshelf_door` |
| Ebony, leather | `/give @s oikos:ebony_leather_bookshelf_door` |
| Walnut, alum-tawed | `/give @s oikos:walnut_alum_tawed_bookshelf_door` |
| Oak, alum-tawed | `/give @s oikos:oak_alum_tawed_bookshelf_door` |
| Ebony, alum-tawed | `/give @s oikos:ebony_alum_tawed_bookshelf_door` |

1. Stand on the side you want the door to open towards and place the first door block. Click the top or underside to stack more door blocks without sneaking. The new block follows the clicked door even when you stand side-on. Sneak to place a block against a vertical face. A standing player needs an opening at least one block wide and two high.
2. Leave a block of space in front of the door and beside its hinges on the swing side. Nearby furniture can overlap the open bookcases. Right-click the front or back of a closed section from either room. The door always opens into the same room.
3. Step clear and right-click the frame or the open bookcase to close it. You can aim all the way out to the free edge, including the part that swings into the next block. The panel stays open while a player or mob would be caught in the closing bookcase.

**To make a hidden side passage**, place two rows of panelling flush with the door front and build them up to **2/8**. Run them along either side of the doorway for as far as you want to walk. Even with a solid wall directly behind the door and panelling, **3/4 of a block** stays clear. Step over the sill and turn left or right. You can close the door from behind once you are clear of its frame. Ordinary bookshelves are full depth and stop the passage.

A single column opens 90° on the left as seen from the swing side. The full 58/64 of a block between the jambs stays clear, about 91 cm.

![A one-block-wide walnut door opening fully to the left](docs/single-door.png)

Two or more columns open as a pair at 60°, leaving any middle columns clear. Each bookcase is 25 cm deep and projects just under a block. The hinged cases swing over seven ticks. On wider openings the middle columns clear immediately. The plan views show an alternative to the full-depth shelves in the front views. The side panels and backing wall are placed separately.

![The same walnut library with a two-by-two door closed and open](docs/hidden-door.png)

The [alum-tawed doors](docs/alum-tawed-doors.png) open the same way. Touching door blocks with matching wood and binding in the same wall plane form one panel. For older or pasted doors with mixed facings, the northernmost or westernmost block in the bottom row sets the swing direction. Open and close the door once to align all sections to that edge. A corner or a strip of ordinary shelves separates panels. There is no fixed width or height limit. The whole panel and its bordering cells must be loaded, and the player needs permission to modify every door block. Door blocks drop themselves and only ordinary shelves supply enchanting power.

## Debug stick controls

Left-click with a debug stick to select a property and right-click to change it. Sneak to cycle backwards. You can target either half of a chair. On a hidden bookshelf door, the stick edits the selected property even when you click the front.

| Furniture | Available settings |
| --- | --- |
| Horizontal layers | `layers` and `top` |
| Vertical layers and slices | `layers` and `facing` |
| Stairs | `facing` and, on regular stairs, `half` |
| Spiral stairs | `facing` and `cap` for the landing |
| Timber windows | `glass`, `sill_side`, `facing` and `open` across the connected windows |
| Tables | `height` (low or full) across the joined tabletop |
| Georgian baths | `bronze` across the whole bath |
| Mirrors, bedsides, dressing tables, arches, alcoves and surrounds | `facing` across the assembly |
| Arch layers | `facing` across the assembly and `layers` on the selected section |
| Four-poster beds | `bedding` across all joined mattresses |
| Slatted blinds | `position` and `facing` across the blind |
| Wine racks | `open`, `lit` and `facing` across the run. A wide run flips within its plane. |
| Railings and Georgian walls | `spacing` across connected runs and stacked sections |
| Panel doors | `facing`, `open` and `offset` across the doorway |
| Sofas | `silk` and `facing` across all joined seats |
| Chairs | `facing`, plus `tucked` when the chair can slide in or out |
| Cabinets | `display`, `facing`, `open` and, on carved doors, `inlay` |
| Panelling | `facing`, `layers` and `inlay` where the panel has a decorative motif |
| Hidden bookshelf doors | `facing` and `open` |
| Fixed bookshelves | `facing` |
| Wall lights | `facing`, `lit` and `offset`, plus `extended` on picture lights and `size` on the Gothic sconce |
| Flush ceiling lights | `lit` and `size` |
| Spotlights | `lit` |
| Gothic table lamp | `lit`, `size` and `shade` (silk colour) |
| Modern table lamp | `lit`, `size`, `silk` and `shade` (square or round) |
| Georgian table lamp | `lit`, `size`, `silk` and `facing` |
| Desk lamps | `lit`, `size` and `facing` in 45° steps |
| Pendants | `lit`, `size` and `facing` |

Turning a wide assembly reverses its facing so the pieces stay joined. Oikos manages chair halves, stack positions and the swing direction of hidden doors. The stick skips those properties. If it remembers a setting that is unavailable on the targeted block, the first click selects an available setting and leaves the block unchanged.

## Materials

Walnut has a deep chocolate grain, oak is light honey and ebony has warm stripes on a near-black ground. Each collection uses one flat gold colour for lettering and ornament. A [LabPBR](https://shaderlabs.org/wiki/LabPBR_Material_Standard) shader supplies the reflections on the gold, soft sheen on the bindings and polish on the wood. The pages stay matte. Select LabPBR in your shader's resource pack settings to see these reflections.

Cabinet sides, tops, doors and inlays use the same 6×6 Synapheia grain maps as the bookshelves. The grain stays on the boards as the doors move. The brass fittings and glass use flat colours and LabPBR maps. Moulding, angled shoulders, ring pulls and facets are modelled in the mesh. The panes use translucent rendering.

The specular and normal maps use the same texel grid as the colour artwork. The normals round the book spines and pick out the ribs and tooling. The height channel stays flat to keep the lettering and grain aligned. A namespace-specific atlas filter keeps the shader maps out of the base colour atlas.

## Requirements

- Minecraft 1.21.1, Java 21, NeoForge 21.1.269 and Forgified Fabric API 0.116.15+2.3.6+1.21.1. Install the NeoForge editions of any optional mods.
- Oikos includes Synapheia. ERYDON and the Collection packs are optional. Use compatible generation 3 builds for the other Collection mods.
- Start with Indigo. Oikos uses the rendering API supplied by Forgified Fabric API. It needs neither Connector nor a separate Fabric installation.
- In a world, the renderer supplies shelf joins, wood grain and hidden door leaves. Inventory icons and positionless previews use simplified models.

## Axiom compatibility

The published Axiom build for Minecraft 1.21.1 targets Fabric. There is no supported Axiom installation for this NeoForge port. The following describes the original integration, kept behind class-presence checks.

On compatible builds, Oikos checks cabinets, panelling, panel doors, stacked railings, spiral stairs and timber openings when Axiom finishes writing a block buffer. This covers Stack and bulk removals. The server sets each spiral section’s turn from the bottom post and moves the landing to the top. It selects the new fronts from the height of each cabinet run and keeps each cabinet’s own display. Each connected run is processed once, even across vertical section boundaries. Shelves and hidden doors already select their visible joins from neighbouring blocks when the chunk mesh is built.

For multiplayer, install the matching Oikos build on the server and clients. Existing misaligned stacks can be refreshed by removing and replacing a block in the affected column.

## How it works

The window generator joins the timber around the openings into continuous meshes, keeping the tracery recessed. The [Gothic head comparison](docs/gothic-head.png) shows how this reduces the eleven slightly different front depths to two. Oikos selects the heads, moving leaves, mitred corners and sills when building the chunk. The three woods share the geometry. Synapheia projects the grain and the renderer separates the clear glass from the timber, lead and mirrored faces.

Wine racks store their facing, door position and light setting. Synapheia checks four adjoining cells and, for supported racks, one more cell below. It chooses one of six bottle groups per tier using the same staggered random selection as the bookshelves. Wood, bronze fittings and bottles stay in the solid pass. Both glazed faces share the cabinet glass pass. The four moving leaves use the same reversible seven-tick animation as cupboards. Only the doors move into entity buffers during the swing. Both resting poses stay in terrain. The light strip uses an emissive lens and ordinary block light without a block entity.

Each railing stores its spacing, support profile and waterlogging. The same baked model serves every state of a given style and metal. At mesh time, the block selects an upright and adjoining half spans from the neighbours. Decorative posts use the same grid on every tier. A change to a stair or slab updates the support profile up the stack. Lighting queries stay independent of neighbouring chunks.

A switch block keeps up to four names and circuits in a single block entity with no ticker. The client receives only the names for the inscriptions. A brief press animates the control. Lights store their own power state and can be linked to any number of switches. The server validates the selected positions, owner item or placed switch, and modification rights. Room discovery runs on opening the editor. The preview keeps a local vertex buffer and releases it on close.

The ceiling's `layers` property defaults to 8 when loading older worlds. Item placement starts at 1. The one-layer profile has a one-pixel carving under a one-pixel deck. Deeper bays keep the original three-pixel carving. Oikos lights select their mounting geometry at mesh time. Coffers retain a fitted timber support for fixed-height vanilla chains and lanterns, Erydon pendants and Daedalon hanging lights. No extra block, block entity or stored mount property is needed. All three woods use the 36 Synapheia grain tiles. The underside of the solid deck stops the light from an uplighter.

Fittings use baked meshes. Pendant blocks share the ceiling plate, extension and lower assembly between switch states. Only the lowest block emits. The metal stays opaque. The bulbs, diffusers and flames use separate emissive LabPBR sprites. Lights have no block entities or tickers.

The optional Iris integration tracks sources through chunk palettes and edits. A long opening uses the nearest point on the aperture for lighting. Diffusers share a shadow test with the main beam. Each group of flames shares one lighting calculation. The shader models a single flame, a group or a ring, depending on the fitting. Adjacent shadow boxes merge along continuous surfaces. Each directional fitting stores the first four boxes alongside its beam and reads extra groups of four as needed. Each wine rack occupies one texel in the grid. Its light stays within the half-block case and needs no shadow lookup. Recessed cupboard fronts receive light, while the back boards and ends of shelves block light from the other side. Glass lets light through.

Beds and dressing tables cast shadows from their individual parts, leaving the space above the mattress and under the drawers open to light. The Modern lamp’s bronze base blocks light from other fittings even when the lamp itself is off.

A 3D grid groups lights into cells 2.5 blocks across. For each surface the shader looks up the fittings that can reach its cell. There is no fixed count of eight lights per room. Lighting fades at 30–32 blocks. Overlapping lights still add work. The grid uses a single texture managed through Iris. Moving the camera within a few blocks only changes the view offset unless the lights or their surroundings change.

All three woods share 12 book models per binding collection, baked in four rotations. The two collections share wooden panels, hinged cases and brass pulls across each resource reload. Six shelf types and four facings give 24 ordinary shelf states. Doors also store whether they are open and which way they swung, giving 96 door states. During a chunk rebuild, the renderer checks above, below and to either side. A matching side neighbour gets up to two diagonal checks so the shelf heights line up. Bookshelves and hidden doors have no saved join flags, block entities or ticks.

Sodium now exposes the Fabric Rendering API directly. Live models use its world and position for connected textures and individual translucent surfaces. Positionless previews and inventory models keep their own data.

Nearby hidden doors briefly draw their hinged sections between the two baked poses. The open doors share rotated book rows across timbers. Each pose is built on demand and expires when resources reload. Changing direction mid-swing reverses the motion. Server collision and clearance checks use the original block states.

Cabinet cases, resting doors and visible contents use shared meshes in the chunk buffers. The independent cupboards below a pair reuse the single doors in both poses, with separate frames for the base and intermediate rails. Closed glazed cabinets use a reduced display mesh. Closed solid cabinets skip the display entirely. An opaque full block immediately in front of a closed cabinet hides its doors and contents. During the seven-tick swing only the moving doors need per-frame drawing. The block state stores the stack position, open state, display and optional inlay. Cabinets have no block entities, inventory screens or tickers.

Each half of a chair design shares four rotated meshes across all three woods per resource reload. The frame, inlay and contrasting Shell edges follow the same Synapheia grid as the panelling. Moving a chair translates the same mesh and its hitbox together. Smaller meshes supply the inventory icons. Chairs have no entities or tickers.

Table sections read four neighbours and check diagonals only between two connected sides. Collision and rendering use the same 47 layouts at each height so the inlay, mitred rails and corner legs move together. A fully surrounded section needs just two quads, one each for the top and underside. All three woods share the same baked rails and legs. Table joins use no saved properties, entities or ticking.

The Modern table lamp base, cabinet brass and the Thronos gilt use ERYDON’s flat bronze colour (`#e5a01d`) and LabPBR specular map (`255, 255, 0, 255`). With a compatible ERYDON metal renderer and Complementary Unbound in LabPBR mode, Oikos registers its sprites for the same coloured reflections as ERYDON bronze. The lookup is built at atlas upload. Polished bronze fittings, pulls and the Thronos crest use the bronze profile. Georgian and Gothic table lamps retain their lighter brass finish. Both book collections use the embedded profile with a 70% mask for the gold leaf. Their LabPBR map uses `213, 255, 0, 255` for about 70% smoothness after Complementary squares the red channel. The green channel keeps the metallic material code. Without ERYDON, the reduced smoothness still applies but the embedded coverage adjustment is unavailable. A separate sprite keeps cabinet brass independent of copper, glass and silver. Oikos also works without ERYDON, using the shader pack’s native response.

Breaking a piece of Oikos furniture creates up to 16 dust particles, regardless of how many boxes make up its outline. Each part of a chair, bath or shower gets eight. Ordinary mining hits and other mods’ particles are unchanged.

Panelling uses static chunk geometry and the same 6×6 Synapheia wood maps and LabPBR finish. The renderer caches each profile on first use and shares the geometry across all three woods. Both faces come from the same carving, with a single surface around each exposed edge. An opaque full block against a face hides its carving. Layers one and two compress the deepest grooves to make room for both faces. The cornice keeps its full relief at every thickness. All eight depths use the grain tile at the panel’s position. Each wall in a corner chooses its carving from the matching faces above and below it. Collision follows the occupied layers on all six sides. Only players holding matching panelling see the centre target. Panels have no block entities or tickers.

Closed doors have a shallow case. A single bank of books fills the front of the case. The deepest books reach 13.5/64 of a block in from the front. The backing board starts at 14/64 and carries a second brass pull on the passage side. At the edge of a doorway, a narrow volume fills the adjoining shelf up to the jamb and a double-sided end board closes the gap behind the binding. Synapheia projects the wood at the leaf's physical dimensions before the hinge rotation, so the UVs stay on the wood and books outside the block. Fully enclosed open sections emit no geometry. The server walks the connected panel only on interaction and checks for unloaded edges and permissions before changing blocks. When closing, it checks the front quarter of the panel for occupants. A rectangle takes one check. Irregular panels still check each cell. Collision uses one precomputed cuboid for a fully open single leaf and stepped shapes for angled leaves.

Oikos uses the single-cell portion of ERYDON's Synapheia code. `SynapheiaRepeatSelection.STAGGERED_RANDOM` selects a pair of upper rows from two pools of six by position. The six-cell grid shifts the lower row within the same pool. This gives 72 arrangements per face. Adjacent blocks along any axis use opposite pools. A complete arrangement cannot repeat within a straight six-block run, even when a shelf is reversed.

Each wood starts as one continuous 384×384 grain map cut into 36 tiles. Oak has fine, straight fibres and scattered pores. Walnut has longer dark streaks and a gentler sweep. The Macassar ebony colour map is 20% darker than the first finish, about 36% darker than the original timber study. The grain relief, polish and contrasting oak keep their original values. The world-aligned grid and surface projection from ERYDON's `ErydonCtmService` and `SpiralStairCtmGeometry` operate on the final rotated cabinet. The texture phase follows the world, including at negative coordinates. Book covers keep their own UVs.

Each join uses one shared Synapheia selection for both faces. The two neighbours draw matching halves of a book within their own block boundaries. The page edges and spine meet at the same texture coordinates. Upper rows are baked once and lower rows have two heights. The two removable panels use temporary tint indices 1 and 2 in the placed template. The renderer removes these markers from the finished geometry. The inventory template is unmarked.

The case uses 28 quads alone, 21 at the end of a run and 14 in the middle. The two main book selections together use up to 133 quads for leather or 138 for alum-tawed books. Each open end adds 12 quads for the shared books across both faces. A fully occluded bank on a standalone case can be skipped. Joined cases keep both banks visible from adjacent openings.

## Development

Use a JDK 21 toolchain and the Gradle wrapper. Run `./gradlew check` or `.\gradlew.bat check` on Windows. If a sync client locks temporary results, add `-PoikosBuildDir=<local-folder>` to use a different build directory. Tests use NeoForge’s JUnit launcher, Minecraft’s model parser and quad baker, and Indigo in a headless test process.

Run `./gradlew verifyBathTapBoundary` to exercise bath tap lookups at the edge of a loaded chunk on a dedicated NeoForge GameTest server. The check fails if the lookup stalls, a neighbouring chunk appears or the test does not run. The development server uses a separate directory under the build directory. Test classes and structures stay out of the release.

The checked-in resources are ready to use. To edit the native artwork and geometry, install the Python packages in `tools/requirements.txt`.

Five shared mesh files are frozen. The joinery importer bypassed ERYDON's fitted surfaces, the spiral caps used different heights and the panelling, cabinet and chair designs contain overlapping details. Their exporters stop before writing any files. See `tools/frozen-geometry.cjs` for the affected parts. Fit each family and its inventory models together before enabling its exporter. The existing floor cutouts and thin panelling veneers retain their original treatment only for the legacy registrations and profiles. A fully open bookshelf door now meets the wall at the exact hinge plane.

Run `python -B tools/test_model_authoring.py` with Node.js available. Set `ERYDON_SOURCE` to the ERYDON checkout for the optional import and regeneration checks. The tests use temporary output folders. Check assembled areas, material boundaries, grain alignment, winding and neighbour culling before accepting any changed geometry digest.

- `tools/materials.py` defines the dark leather bindings and the two periodic wood grains.
- `tools/alum_tawed.py` defines the pale bindings and their shelf layouts.
- `tools/bookshelf.py` defines the cabinet, book shapes and shelf layouts.
- `python tools/generate.py` checks the frozen Georgian and Gothic panelling models and supported floor inlays before rebuilding the other block textures, models, states, tags and loot.
- Run `SpiralStairModelTest` and then `python tools/spiral/preview.py build/test-runtime/spiral-stairs.json` to check the assembled flight.
- `python tools/windows/generate.py <erydon-checkout> --check` compares the emitted timber windows with the stored geometry and lead texture without writing files. The importer rejects face offsets and unreviewed geometry changes before export. Run `python tools/windows/check_gothic_head.py <erydon-checkout> --preview` for the Gothic head comparison. Use `python tools/windows/window_preview.py` for Georgian and Gothic windows or add `--casements <output.png>` for Modern, Romanesque and Byzantine windows.
- `tools/moulding.cjs` defines the mitred corners. The shared tracery and inlay in `tools/gothic.cjs` are frozen with the panelling and cabinets.
- `python tools/cabinets/preview.py` renders the cabinet and interior illustrations.
- `node tools/bathroom/generate.cjs` rebuilds the shared bathroom meshes and icons. The main Python generator supplies the bathroom palette and LabPBR maps.
- `python tools/bathroom/water.py` draws the drop and ripple masks.
- `python tools/bathroom/preview.py` renders the suites, joined sections, sink sizes, Georgian finishes and water settings.
- `python tools/sofas/generate.py` cuts the three sofa designs into singles, pairs, ends and repeating centres. Use `--check` to verify the shipped bank, including the seams and smooth normals. The woods and silks share those meshes.
- `python tools/silk/generate.py` builds solid dyes, borders and their material maps from `SilkColour`. Run `python tools/silk/preview.py` to compare the bed and shade colours without shaders.
- `node tools/bedroom/generate.cjs` cuts the four-posters, dressing tables, bedsides and mirror frames into block-sized meshes. All three woods share the same rotations. Run the main Python generator for the silver and linen maps. Use `python tools/bedroom/preview.py` to check the raised tops and lamps.
- `node tools/lights/generate.cjs` rebuilds the light fittings and switch plates, including the suspension sections and inventory icons. The main Python generator uses `tools/lights/fixture.py` and `tools/lights/collection.py` for the material maps and fallback models.
- `python tools/parquet/generate.py` cuts the seven parquet and floorboard sheets into matching colour, normal and specular tiles.
- `python tools/parquet/inlay.py` generates the nine sets of 47 connected overlays and their LabPBR maps.
- After `./gradlew check`, run `python tools/parquet/border_preview.py build/test-runtime/inlay-stairs.json` to review the actual emitted stair and landing meshes. If using `oikosBuildDir`, use its `test-runtime` directory.
- `node tools/cornices/generate.cjs` builds the three cornice profiles, their mitres, short extensions and inventory models.
- `node tools/coffers/generate.cjs` rebuilds the ceiling carvings, fitting mounts and inventory views.
- After `CofferModelTest`, run `python tools/coffers/layers.py build/test-runtime/coffer-layers.json` to rebuild the depth comparison from the rendered quads.
- `python tools/lights/preview.py --plaques` renders the three bronze plaques from the packed models with sample lettering. Minecraft uses the active game font.
- `node tools/switches/icons.cjs` rebuilds the switch designer icons using the Node.js package `sharp`.
- `node tools/tables/generate.cjs` rebuilds the table tops, legs and edging.
- `python tools/tables/preview.py` renders both table heights and joined pairs.
- `python tools/chairs/preview.py` renders the chair views.
- `node tools/wine/generate.cjs` builds the frames, light strips, bottle groups and palette. Run `node tools/wine/glazing.cjs` for the paired doors and crystal maps, then `python tools/wine/preview.py` to see the assembled racks and the swing.
- `python tools/ebony.py` compares the two ebony finishes and renders both binding sets.
- `node tools/railings/wall.cjs <erydon-checkout>` imports the original Georgian wall models. Run `python tools/railings/walls.py` for the timber variants.
- `node tools/railings/generate.cjs` builds the three sets of metalwork. Run `python tools/railings/preview.py` for the assembled railings and the eight layer heights.
- Use `python tools/joinery/preview.py` to review the stored openings.
- Run `python tools/panelling/crowns.py <erydon-checkout>` to measure the timber arch meshes and ERYDON Romanesque stone reveals. Run `python tools/panelling/arch_matrix.py` to compare all nine timber pairings and the swing of a three-wide Gothic door.
- `node tools/panelling/doors.cjs` builds both faces of each door, the trim and the handles. Use `python tools/panelling/door_preview.py` with the stored panelling and joinery meshes to check the fittings, the placement plan and the single, paired and recessed doors. Add `--swing` for the animated study or `--fitted` for the arch designs and placement diagram.
- `python tools/joinery/blinds.py` and `python tools/lights/preview.py` render the blind positions, silk shades and candle poses. Add `--flicker` to the lighting preview for the animated study, `--directions` for desk lamps and flush lights or `--spotlights` for all four rim finishes.
- `python tools/panelling/preview.py` renders the panelling and thickness examples.
- After running `PanellingModelTest`, use `python tools/panelling/corners.py build/test-runtime/panelling-corners.json` to render the inside and outside of three connected corners.
- `python tools/preview.py` renders the illustrations from the generated assets.
- `python tools/alum_tawed.py` renders the alum-tawed shelves, connected library and hidden doors from the generated assets.

## Licence

The source and original artwork are available under [Oliver’s Minecraft Mods Restricted License 1.0](LICENSE). See the [notices](THIRD_PARTY_NOTICES.md) for the Gradle wrapper and the earlier MIT grant covering parts of Synapheia.

### Optional hook tests

Run `./gradlew test --tests '*NativeBindingsTest'` with the default classpath. For a separate optional integration run, add `-PoikosTestMods=/path/to/fixtures`. Place the NeoForge builds for Minecraft 1.21.1 in this directory, named `sodium.jar` (0.6.13), `iris.jar` (1.8.8) or `lithium.jar` (0.15.4). Iris also requires Sodium. The test checks class transformations. Exercise rendering and placement separately in a disposable game.
