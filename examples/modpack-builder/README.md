# Modpack Builder examples

**Supply Chain Skyblock (2.4.0)** gives each player a starting meadow. Craft a workbench to reveal the copper island and its bridge. Smelt and turn in four copper ingots to reveal the orchard, then use the marked portal from the copper island. The network saves its unlocks and ownership in each territory.

Install `bundles/supply-chain-skyblock-2.4.0.zip` with Worlds Unwritten 2.4.0. Import the bundle or edit `supply-chain-skyblock-2.4.0-source/` to switch to team territories, replace the templates, or change the unlocks. The example uses vanilla resources on all three supported loaders.

**Skyblock Workshop (2.3.0)** provides a meadow homestead and a birch orchard with different supplies. Players choose their island on a locked server. Import the bundle in an authoring instance to compare the builds or make your own revision. Editable templates and the manifest live in `skyblock-workshop-2.3.0-source/`.

These four self-contained presets use the rich island generator and format-3 new-world policy. Install matching Worlds Unwritten 1.8.0 and NeoForge 26.3.0.103 on clients and servers. Each preset requires `minecraft` and `worldsunwritten`.

| Archive | New-world layout | Lock |
| --- | --- | --- |
| `modpack-classic-1.8.0.zip` | One shared island with a chest, saplings, ice, food, a lava bucket and a contained water source | Full |
| `modpack-choice-1.8.0.zip` | 64 personal slots; players choose a pre-generated classic or custom orchard island | Full |
| `modpack-teams-1.8.0.zip` | 64 slots; first successful scoreboard-team choice reserves its shared island | Full |
| `modpack-mixed-1.8.0.zip` | Personal Overworld islands, a shared Nether island and the native End | Partial; protection settings remain editable |

Place the selected archive from `bundles/` in `config/worldsunwritten/bundles/` and select its filename in `config/worldsunwritten/developer.json` with developer mode disabled. Each `*-source` folder contains the corresponding manifest, preset and embedded resources. Keep generation properties omitted in a clean server's `server.properties` so the bundle supplies its seed and preset defaults.

Create scoreboard teams before players join the team example. A player without a team receives an individual assignment; joining a team later retains that reserved personal slot. Choice layouts fix every slot's type before generation and show the remaining capacity for each type. Starter inventories do not refill.

Use the [guided authoring workflow](../../docs/wiki/Modpack-Quick-Start.md) to create and export your own version. Existing worlds retain their archived templates, assignments, settings and generation rules when you install a revised bundle.
