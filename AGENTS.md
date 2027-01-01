# ERYDON Oikos

For ERYDON-family modelling, give each visible area one intended surface. Never add, increase, reapply or automatically “fix” z-fighting with tiny coordinate changes, face-normal offsets, staggered depths, recesses or render-time depth bias. This applies to new models, edits, imports and regeneration. Prefer shared meshes, polygon unions, clipping, removal of covered faces and fitted joins. Keep simple boxes where appropriate. Preserve intentional design depth, openings, glazing, material boundaries, UVs and lighting. Overlap checks must be read-only. If a safe geometric fix is unclear, report the exact conflict and leave the source unchanged.

The public repository is [erydon-mod/oikos](https://github.com/erydon-mod/oikos) on `main`. Keep personal details, private planning links, game instances and local build output out of Git. Use the project's GitHub no-reply identity for commits.

## Verification

- Read the current build settings and README before editing. Run `./gradlew check` on Java 21 for routine validation. Only package an installable JAR when requested.
- Edit the generators under `tools/` alongside their generated resources. For artwork or geometry changes, rebuild the affected previews and check both woods, both binding styles, connected runs and door poses.
- Preserve existing block IDs. Keep model selection in Synapheia and share baked geometry where possible. Test player clearance and swing direction when changing a door.

## Versions and changelog

Use three numeric version parts. Count an existing patch bump once when pushing new mod commits. Check the working tree and remote before a requested push.

For player-visible changes, update the **CL Oikos** tab in the Erydon workbook. Check the live headers and existing entries first. Amend a matching draft or add a new entry with the actual work date, a short title and two or three player-facing sentences. Preserve automatic numbering and dropdowns. Keep test versions in Draft and leave the launch date blank until confirmed. Verify the saved rows.

## Collection block options

For every new or revised adjustable block, follow the existing Collection controls in this mod's `options` package. Check the owning block's established interactions first.

- In Creative, aim and press **J** for the target's settings. Use the one shared, remappable Block options binding and show its actual bound key in the item tooltip. Register through `OptionsClient` and the local `OptionPolicy`. Keep each mod usable alone. Avoid a second key registration or a dependency on another Collection mod.
- J on an adjustable Oikos light edits that fitting. **Shift + J** opens the Oikos switch designer. Oikos may also open the designer on plain J if there is no editable target. Give the target's owner first refusal, including when several mods are loaded.
- Preserve normal right-click use with an empty hand or a non-matching item. Where a block grows, place a matching piece on a valid face to extend or thicken it. Shift + right-click with a block normally places separately. Respect existing exceptions such as multi-face panelling, and keep buckets, tools and off-hand actions available.
- Debug Stick left-click selects a setting, right-click changes it and Shift reverses the cycle. Offer only valid, player-controlled choices. Derive connections, joins and other automatic properties from the world. Check placement, removal and Axiom bulk edits for connected blocks.
- Use the live, rotatable model preview. Edit a draft only. Reset previews defaults, Cancel or Escape discards, and Apply sends the change. Resolve the owner of multi-block builds. Recheck Creative access, reach, loaded target, original state and valid choices on the server before updating the owner and affected neighbours. Preserve existing survival interactions.
- For multiface panelling, expose the covered sides as independent choices in **J**. Keep at least one face selected. Use `PanelSides` and `PanellingBlock.withFaces` to preserve the saved layout and rotations, with shared layers and inlay. Top and bottom faces take their relief from the matching coffer.
- Use `FamilyUi` and the mod's bundled Cinzel font throughout the options UI, including headings, values, buttons, tooltips and editable fields. Measure styled text. Match ERYDON's Glacium panel, Portorium controls, Nerium preview and owner branding. Keep keyboard focus, glyph fallback and readable compact layouts independent of resource packs.
- Test key remapping, solo and combined routing, valid choices, cancel/reset/apply and stale edits. Check compact and large GUI scales with a font and widget override such as Conquest. Update player help and tests with any new option.
