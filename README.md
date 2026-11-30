# MCLectric

**A realistic electricity plugin for Paper 26.3.** Generate power, step it up, carry it across the map on power lines, step it down, and light up houses through real panels, breakers and switches.

```
Generators ─► Generating Station ─► Step-Up ─► Power lines ─► Step-Down ─► Panel ─► Breaker ─► Switch ─► Lamp
```

- **Real electrical behaviour:** voltage, current, line losses and supply versus demand are simulated every second.
- **Consequences:** the wrong voltage burns parts out with sparks and smoke, overloads trip breakers, and weak grids brown out.
- **Power plants:** solar, wind, gas, oil and coal generators in three tiers, plus grid batteries, all pooled through a Generating Station.
- **Backup power:** automatic transfer switches and battery chargers keep houses lit through a blackout.
- **No resource pack:** everything is built from vanilla blocks, with live status screens and drawn power lines.

## Documentation

| Guide | What's in it |
|---|---|
| [TUTORIAL.md](TUTORIAL.md) | Full player guide: getting parts, your first grid, transmission, generators, failures, config, troubleshooting |
| [POWER_PLANT_GUIDE.md](POWER_PLANT_GUIDE.md) | Step by step: a solar, wind and gas plant with battery backup, connected to a town |

## Quick start

1. Download the jar from the [latest release](https://github.com/colebolebole/MCLectric/releases) and put it in your server's `plugins/` folder.
2. Start the server. Requires **Paper 26.3** and **Java 25**.
3. In game, run `/mcl menu` to browse every part, or `/mcl kit starter` (admin) for a complete small grid with build steps.

## Components

**Generation:** every generator comes in Tiers 1–3, and each tier is about twice the one below.

| Part | Block | Tier 1 / 2 / 3 | Notes |
|---|---|---|---|
| Solar Panel | daylight detector | 400 W / 800 W / 1.6 kW | Needs open sky; weaker in rain, nothing at night |
| Wind Turbine | lightning rod | 2.5 / 5 / 10 kW | Stronger up high and in storms; blocks nearby steal wind |
| Gas Generator | smoker | 8 / 16 / 32 kW | Burns Gas Cans |
| Oil Generator | blast furnace | 15 / 30 / 60 kW | Burns Oil Barrels |
| Coal Generator | furnace | 6 / 12 / 24 kW | Burns coal; hoppers can feed any fuel generator |
| Grid Battery | lodestone | 13.5 / 27 / 54 kWh | Stores spare power, covers shortfalls |
| Generating Station | chiseled polished blackstone | — | Hub of a power plant; generators reach the grid only through one |

**Backup:**

| Part | Block | Notes |
|---|---|---|
| Automatic Transfer Switch | dark oak sign | Switches a house to its generator or battery when utility power fails |
| Battery Charger | waxed cut copper | Keeps a backup battery full from utility power; one-way |

**Lines and transformers:**

| Part | Block | Notes |
|---|---|---|
| Utility Pole Insulator | end rod | Line junction; lightning can burn it out |
| Step-Up (230 V → 7.2 kV) / Step-Down (7.2 kV → 120 V or 230 V) | iron block | Neighbourhood distribution |
| Transmission Step-Up (230 V → 138 kV) / Substation (138 kV → 7.2 kV) | iron block | Long-range transmission, 500 kVA |
| Overhead Cable | — | Up to 14.4 kV, 32-block spans |
| Underground Cable | — | Up to 14.4 kV, 24-block spans, lightning-proof |
| High-Voltage Cable | — | Up to 230 kV, 64-block spans, low loss |

**In the house:**

| Part | Block | Notes |
|---|---|---|
| Electrical Panel (120 V / 230 V) | pale oak sign | Main breaker plus 12 circuits, with a live status screen |
| Circuit Breakers 15–50 A, Main 100 / 200 A | — | Installed in the panel; trip on overload |
| Light Switch (120 V / 230 V) | lever | Optional, between a circuit and its lamps |
| Redstone Lamp (120 V / 230 V) | redstone lamp | 60 W load, lit only by the grid |
| Lineman's Linking Tool | blaze rod | Connects, cuts and inspects everything |

Transformers, generators, batteries, chargers and stations show a **status screen** on the side facing whoever placed them. Panels and transfer switches show theirs on the sign.

## The linking tool

| Action | What it does |
|---|---|
| Right-click a part, then another | Connects them (upstream first). For a panel, pick the circuit in the window that opens. |
| Keep clicking | The tool remembers its source, so you can wire many lamps from one breaker or string poles one click each. |
| Left-click, or sneak + right-click the ground | Clears the selection |
| Sneak + right-click a part | Cuts a line and refunds the cable |
| Sneak + left-click | Cycles modes: CONNECT → DISCONNECT → INSPECT |
| Sneak + right-click the air | Opens the equipment catalog |

Rules worth knowing:
- **Order:** power flows **generator → station → transformer → poles → transformer → panel → circuit → switch → lamp**.
- **Panels:** a panel must be fed through a transformer.
- **One feed:** panels, switches and lamps each take one feed. Stations, poles and transformers take several.
- **Cable ratings:** the tool picks a cable rated for the line. If a line's voltage later rises past its cable's rating, the cable flashes over and is destroyed.
- **Overhead lines** need clear line of sight. **Underground lines** need solid ground. Lines into a house and the wiring inside it go through walls and aren't drawn.

## How the simulation works

The grid is solved once per second, and immediately after any change.

- **Voltage:** generators output 120 V or 230 V, and transformers multiply it by their ratio.
- **Overvoltage:** anything that sees more than 110 % of its rating **burns out** and must be replaced. The surge travels through closed breakers and switches.
- **Undervoltage:** below 80 % of its rating, a load **browns out**. It stays dark but isn't damaged.
- **Current:** too much current **trips breakers**: slowly under a mild overload, instantly at 5× the rating. A transformer run above its kVA rating overheats and burns out.
- **Line losses:** every cable loses `I²R`, so stepping up the voltage for long runs saves a lot of power.
- **Supply and demand:** solar and wind are used first, then fuel generators, then batteries. When demand still exceeds supply, the whole grid's voltage sags.

## Commands

Alias: `/mcl`.

| Command | Who | What it does |
|---|---|---|
| `/mcl` | everyone | Clickable help |
| `/mcl menu` | everyone | Equipment catalog. Admins take items; others see recipes. |
| `/mcl kits`, `/mcl guide <kit>` | everyone | List the ready-made grids and their build steps |
| `/mcl inspect` | everyone | Readout of the part you're looking at |
| `/mcl name <circuit> [name]` | everyone | Nickname a panel circuit, e.g. `Circuit 3 \| Basement` |
| `/mcl kit <kit> [players]` | admin | Hand out everything for a grid |
| `/mcl get <item> [amount]` | admin | Give yourself items (`/mcl items` lists the ids) |
| `/mcl give <players> <item> [amount]` | admin | Give items to players |
| `/mcl debug` | admin | Grid statistics and recent events |
| `/mcl reload` | admin | Re-read `config.yml` |

**Kits:** `starter`, `home`, `solar`, `wind`, `neighborhood`, `transmission`, `power-plant`, `coal`, `oil`, `battery`, `backup`, `battery-backup`.

**Permissions:**
- `mclectric.use` (everyone by default): place, wire and operate parts.
- `mclectric.admin` (ops): the admin commands, and taking items from the catalog.

## Configuration

`plugins/MCLectric/config.yml` covers:
- generator tiers, fuel and batteries;
- cable spans and resistance;
- breaker and transformer behaviour;
- weather damage;
- recipes;
- block materials.

Most changes apply with `/mcl reload`. See [Part 8 of the tutorial](TUTORIAL.md#part-8--configuration) for every setting.

## Building from source

```powershell
$env:JAVA_HOME = "$PWD\.jdk\jdk-25.0.5.1+2"; .\gradlew.bat build
```

This writes the jar to `build/libs/MCLectric-<version>.jar` and runs the unit tests.

### Project layout

| Package | Contents |
|---|---|
| `core/` | Pure-Java grid model and solver (`Simulator`), unit-tested, no Bukkit imports |
| `network/` | `NetworkManager`: per-world grids, the tick loop, applying results to the world |
| `storage/` | Saves each world's grid to `plugins/MCLectric/networks/<world>.json` |
| `items/`, `recipes/`, `command/`, `gui/` | Items, crafting, `/mcl`, and the inventory windows |
| `listener/`, `linking/` | Block events and the linking tool |
| `render/`, `screen/`, `effects/`, `generation/` | Wires, turbines, status screens, sparks, and environment sampling |

### Adding a power source

1. Implement `core.generation.GeneratorType`: an id, a display name, rated watts per tier, and `outputWatts(EnvironmentSample, Node)`.
2. Register it in `ConfigLoader`.
3. Add an `McItem` for it.

Players link it into a Generating Station like any other generator. The simulator needs no changes.
