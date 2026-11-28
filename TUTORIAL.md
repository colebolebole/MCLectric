# MCLectric Tutorial

This guide goes from an empty server to a lit house: you install the plugin, gather the parts, build a small grid step by step, then learn what happens when things go wrong.

---

## Part 1 — Server setup

### What you need
- A **Paper 26.3** server. Paper forks such as Purpur also work.
- **Java 25** to run the server.

### Install
1. Download `MCLectric-0.5.0.jar` from the [v0.5.0 release](https://github.com/colebolebole/MCLectric/releases/tag/v0.5.0). The repo is private, so you need access. With the GitHub CLI:
   ```powershell
   gh release download v0.5.0 -R colebolebole/MCLectric
   ```
2. Copy the jar into your server's `plugins/` folder.
3. Start (or restart) the server. The console should show:
   ```
   [MCLectric] MCLectric enabled - grid simulation running.
   ```
4. The plugin creates `plugins/MCLectric/config.yml`; Part 8 covers it. Grids are saved in `plugins/MCLectric/networks/<world>.json`.

### Permissions
| Permission | Default | Allows |
|---|---|---|
| `mclectric.use` | everyone | Placing, wiring and operating components |
| `mclectric.admin` | operators | `/mcl give`, `/mcl reload`, `/mcl debug` |

### Building from source (optional)
Install JDK 25 and point `JAVA_HOME` at it, then:
```powershell
git clone https://github.com/colebolebole/MCLectric.git
cd MCLectric
.\gradlew.bat build
```
The jar appears in `build\libs\`.

---

## Part 2 — Getting the parts

### Easiest: the equipment catalog
Type **`/mcl menu`**, or **sneak + right-click the air** while holding the linking tool, to open the catalog window. Everything is sorted into categories:
- Solar & Wind
- Fuel Generators
- Power Plants (the Generating Station)
- Storage & Backup
- Lines & Transformers
- Home Wiring
- Breakers
- Tools
- Starter Kits

How it works:
- **Admins** click an item to take it: **left-click for 1**, **right-click for 8**, **shift-click for a full stack**. Clicking a kit hands out the whole kit with its build steps.
- **Everyone else** sees each item's **crafting recipe** in its tooltip; clicking prints it in chat.

### Fastest: starter kits
Type `/mcl kits` for a clickable list (or use the catalog's Starter Kits page). Each kit holds **everything for one kind of grid**, and its build steps are printed in chat when you receive it.

| Kit | What it builds |
|---|---|
| `starter` | A complete small grid: solar + wind powering one house (**start here**) |
| `home` | Wire a house to an existing 7.2 kV neighbourhood line |
| `solar` | Solar farm with a battery for the night |
| `wind` | Wind farm on high ground |
| `neighborhood` | Substation + distribution poles for several houses |
| `transmission` | Long-range 138 kV line from a plant to a town |
| `backup` | Gas generator + automatic transfer switch for a house |
| `battery-backup` | Home battery + charger + transfer switch: silent, instant backup |
| `battery` | Tier 2 grid batteries |
| `power-plant` | Mixed solar + wind + gas + battery plant around a Generating Station, exporting at 138 kV |
| `coal` | Four Tier 2 coal generators (48 kW) on a transmission line |
| `oil` | Tier 1 oil (diesel) generator |

```
/mcl kit starter             get the starter kit (admins)
/mcl kit backup @a           give everyone the backup kit
/mcl guide starter           just the build steps (anyone)
```

### Single items
```
/mcl items                   clickable list of every item
/mcl get solar_panel 8       give yourself items
/mcl give Steve gas_can 16   give someone else items
```

### Survival: crafting recipes
Every recipe is shaped. Letters: **I** iron ingot, **C** copper ingot, **G** glass, **Q** quartz, **R** redstone, **X** redstone block, **S** stick, **M** string, **W** black wool, **B** stone button, **P** polished blackstone button, **O** gold ingot, **E** emerald, **D** diamond.

| Item | Recipe (top → bottom) | Makes |
|---|---|---|
| Solar Panel | `GGG` / `QRQ` / `III` | 1 |
| Wind Turbine | ` I ` / `I⚡I` / ` X ` (⚡ = lightning rod) | 1 |
| Utility Pole Insulator | `QCQ` / ` S ` / ` S ` | 4 |
| Step-Up Transformer (230V → 7.2kV) | `CCC` / `IXI` / `III` | 1 |
| Step-Down Transformer (7.2kV → 120V) | `III` / `IXI` / `CCC` | 1 |
| Step-Down Transformer (7.2kV → 230V) | `III` / `IXI` / `CQC` | 1 |
| Transmission Step-Up (230V → 138kV) | `CCC` / `XDX` / `III` | 1 |
| Substation Transformer (138kV → 7.2kV) | `III` / `XDX` / `CCC` | 1 |
| Electrical Panel (120V) | `III` / `IRI` / `ICI` | 1 |
| Electrical Panel (230V) | `III` / `IRI` / `IQI` | 1 |
| Light Switch (120V) | lever above **C** | 1 |
| Light Switch (230V) | lever above **Q** | 1 |
| Redstone Lamp (120V) | **C** above redstone lamp | 1 |
| Redstone Lamp (230V) | **Q** above redstone lamp | 1 |
| 15A / 20A / 30A / 40A / 50A Breaker | `TBT` / ` R `, where T = C / I / O / E / D | 1 |
| 100A Main Breaker | `OPO` / `RRR` | 1 |
| 200A Main Breaker | `DPD` / `RRR` | 1 |
| Overhead Cable | `MMM` / `MCM` / `MMM` | 8 |
| Underground Cable | `WCW` | 4 |
| High-Voltage Cable | `III` / `CCC` / `III` | 8 |
| Lineman's Linking Tool | ` IC` / ` SI` / `S  ` | 1 |
| Gas Generator (Tier 1) | `III` / `I▣I` / `CRC` (▣ = furnace) | 1 |
| Oil Generator (Tier 1) | `III` / `I▣I` / `IXI` (▣ = blast furnace) | 1 |
| Coal Generator (Tier 1) | `KKK` / `K▣K` / `KXK` (K = bricks, ▣ = furnace) | 1 |
| Grid Battery (Tier 1) | `ICI` / `XXX` / `ICI` | 1 |
| Battery Charger | `CRC` / `IXI` / `CQC` | 1 |
| **Any Tier 2 generator** | `AOA`: two Tier 1 of the same kind + a gold ingot | 1 |
| **Any Tier 3 generator** | `ADA`: two Tier 2 of the same kind + a diamond | 1 |
| Generating Station | `CXC` / `IRI` / `III` | 1 |
| Automatic Transfer Switch | `ILI` / `CRC` / `III` (L = lever) | 1 |
| Gas Can | ` I ` / `I●I` / `III` (● = coal) | 2 |
| Oil Barrel | `I▤I` / `I▤I` / `III` (▤ = dried kelp block) | 1 |

> MCLectric items can't be used as ingredients in vanilla recipes, so a panel can't be crafted back into iron.

---

## Part 3 — The big picture

Power always flows **downstream** through this chain:

```
 GENERATION                        TRANSMISSION                 DISTRIBUTION                 IN THE HOUSE
┌──────────┐   ┌──────────┐   ┌────────────┐   ┌──────┐   ┌─────────────┐   ┌───────┐   ┌─────────┐   ┌────────┐   ┌──────┐
│ Solar /  │──►│Generating│──►│  Step-Up   │──►│ Poles│──►│  Step-Down  │──►│ Panel │──►│ Breaker │──►│ Switch │──►│ Lamp │
│ Wind ... │   │ Station  │   │ 230V→7.2kV │   │      │   │ 7.2kV→120V  │   │       │   │(circuit)│   │(opt.)  │   │      │
└──────────┘   └──────────┘   └────────────┘   └──────┘   └─────────────┘   └───────┘   └─────────┘   └────────┘   └──────┘
    230V           230V            7.2kV         7.2kV          120V           120V         120V          120V        120V
```

Why step up at all? Every cable wastes power as heat. Higher voltage carries the same power with less current, and the loss falls with the square of the current. A long line at 7.2 kV loses about 1000× less than the same line at 230 V.

**Allowed connections** (upstream → downstream):

| From | Can feed |
|---|---|
| Generator (any kind, incl. batteries) | Generating Station, Transfer Switch (backup input), Battery Charger |
| Generating Station | Pole, Transformer, Transfer Switch (backup input), Battery Charger |
| Pole | Pole, Transformer, Transfer Switch (main input), Panel |
| Transformer | Pole, Transformer, Transfer Switch (main input), Panel |
| Transfer Switch | Panel |
| Panel (one circuit) | Switch, Lamp |
| Switch | Lamp |

- **Generators export through a station:** a generator can't link straight onto a pole or transformer. Link every generator into a **Generating Station**, then the station into a step-up. One station takes any number of generators.
- **Feeds:** panels, switches and lamps each accept **one** feed only.
- **Transfer switches:** they have two inputs. A generator or station lands on the **backup** input; anything else lands on the **main** input.
- **Panels:** a panel **must** be fed through a transformer (or a transfer switch). A panel wired straight to a generator won't turn on.

---

## Part 4 — Build your first grid

The example uses one solar panel, a short power line and a single-room house with one switch and three lamps.

### Step 1 — Place the generator
1. Place a **Solar Panel** in an open spot. It needs clear sky directly above.
2. Right-click it to open its window. Check that the output voltage is **230V** (the default; the selected button glows). This window also shows live output. A solar panel peaks at 400 W at noon and produces nothing at night.

> **Tip:** Wind Turbines (lightning-rod blocks) give up to 2.5 kW, work at night, and are much stronger high up with open space around them. Mix both kinds for steady power. Every generator on the same line must use the **same** voltage (see Part 7).

### Step 2 — Place the Generating Station and the step-up transformer
1. Place a **Generating Station** (chiseled polished blackstone) next to the solar panel. Every generator exports through a station: it pools any number of generators and shows their combined output on its screen.
2. Place a **Step-Up Transformer (230V → 7.2kV)** beside the station. It comes pre-set, so no configuration is needed.

A live **status screen** appears on the side of the transformer that faces you as you place it, so place it facing where you'll look at it from. The screen shows:
- **Header:** turns green when it's live, grey when it's de-energized, orange when it's overloaded, and red when it's burnt out.
- **Big number:** the load in kVA.
- **Lines:** the taps (`230V → 7.2kV`), a load bar against its kVA rating, live input and output voltages, and a heat bar when it's overheating.

### Step 3 — Put up poles
Build poles from fences (or any column you like) and place a **Utility Pole Insulator** (end rod) on top of each one. Space them up to **32 blocks** apart, keeping a clear line of sight between the tops. Overhead cable can't pass through blocks.

### Step 4 — Place the step-down transformer and the panel
1. Near the house, place a **Step-Down Transformer (7.2kV → 120V)**.
2. Inside the house, place an **Electrical Panel (120V)**. It's a sign: put it on a wall for that breaker-box look, or stand it on the floor. A lit **status screen** covers the sign's face:
   ```
   ┌───────────────────────┐
   │ Panel · 120V        ⚡ │  ← header: green live, grey no power,
   ├───────────────────────┤     amber tripped, red fault/burnt
   │         1.5A          │  ← big reading: total amps
   │  Load ▮▯▯▯▯▯▯▯ 2%     │
   │    All circuits on    │
   │ Main 100A · 1/12 ckts │
   └───────────────────────┘
   ```
   When circuits trip, the header shows an amber `⚠2` and the status line names the problem: `Main breaker tripped`, `No main breaker`, `Needs a transformer`, `Burnt out`, and so on. Players can't edit the sign underneath.

### Step 5 — Install breakers
1. Right-click the panel to open its window.
2. Put the **100A Main Breaker** in the **main breaker slot** (top-middle).
3. Put a **15A Breaker** in the **Circuit 1** slot.

There are three ways to install a breaker:
- Pick it up and **click** the slot.
- Pick it up and **drag** it onto the slot.
- **Shift-click** it in your own inventory. Main breakers go to the main slot; circuit breakers fill the first empty circuit.

Controls in the panel window:
- **Left-click** a breaker to switch it ON/OFF, or to reset it after a trip.
- **Right-click** a breaker to take it out.
- Hover over a breaker to see its live load, e.g. `Load: 1.5A / 15A (10%)`.
- **Nickname a circuit** so you know what it feeds, for example `Circuit 3 | Basement`:
  - Hover over it and press **Q** (the drop key), then type the name in chat (`clear` removes it, `cancel` keeps it).
  - Or click it with a Name Tag you renamed in an anvil.
  - Or look at the panel and run `/mcl name 3 Basement`.
  - Names belong to the circuit, not the breaker, so swapping breakers keeps them. They show in the panel window, the circuit picker, inspect readouts, trip messages and the linking tool.

### Step 6 — Place the switch and lamps
Place a **Light Switch (120V)** (lever) by the door and three **Redstone Lamps (120V)** on the ceiling.

### Step 7 — Wire it up with the Linking Tool
Hold the **Lineman's Linking Tool** in your main hand and keep **cable in your inventory**. The tool picks the right kind by itself: **High-Voltage Cable** for transmission voltages, otherwise **Overhead Cable** (then Underground). To force a particular cable, hold it in your off hand.

How the tool works:
- **Right-click the upstream part first, then the downstream part.**
- **The tool remembers your source.** After a connection it stays selected, so you can keep clicking:
  - Pick a **breaker** (circuit) or a **switch** once, then click every lamp in turn.
  - When you link to a **pole**, the new pole becomes the source, so you can string a line pole → pole → pole without reselecting.
  - Clicking something the source can't feed (say, another switch) makes that the new source.
  - **Right-click the source again**, **left-click**, **right-click the air**, or **sneak + right-click the ground** to deselect it and start a new link.
  - The selection survives switching items and lasts 5 minutes; yellow sparkles mark it while you hold the tool.
- The action bar confirms every step: `Connected switch -> light (3.0 blocks, 1 Overhead Cable) - still linking from this switch`.
- Cable is used up by distance. Overhead cable covers 8 blocks per item (max span 32); underground covers 4 blocks per item (max span 24).

Make these connections in order:

| # | Click first (upstream) | Then (downstream) | Cable used |
|---|---|---|---|
| 1 | Solar Panel | Generating Station | Overhead |
| 2 | Generating Station | Step-Up Transformer | Overhead |
| 3 | Step-Up Transformer | Pole 1 | Overhead |
| 4 | Pole 1 | Pole 2 (repeat along the line) | Overhead |
| 5 | Last pole | Step-Down Transformer | Overhead |
| 6 | Step-Down Transformer | Panel | Overhead or Underground |
| 7 | Panel → choose **Circuit 1** in the window | Switch | either |
| 8 | Switch (click it to make it the source) | Lamp 1, then Lamp 2, then Lamp 3 | either |

For step 6, right-clicking a panel opens a **circuit picker**. Click the breaker slot this wire belongs to, then right-click the switch.

What you'll see:
- **Overhead cables** appear as sagging black wires.
- **The service drop** (step 5, into the panel) goes straight through the house wall, so it's never "blocked". It's drawn only up to where it meets the house, so it looks like it enters the wall.
- **Wiring inside the house** (panel → switch → lamp) runs in the walls and is never drawn.
- **Underground cables** are invisible too.

While you hold the linking tool, underground and in-house runs show as orange particle trails so you can trace them.

### Step 8 — Flip the switch
Right-click the light switch, and the lamps turn on. 🎉

Check any component with the tool's **INSPECT** mode (below) or by looking at it and typing `/mcl inspect`.

### Linking tool modes
**Sneak + left-click** cycles the mode:

| Mode | What right-click does |
|---|---|
| **CONNECT** | Upstream part, then downstream part: builds a cable |
| **DISCONNECT** | First part, then second part: removes the cable and refunds it |
| **INSPECT** | Prints a live readout: voltage, amps, watts, status |

**Quick unlink:** in CONNECT or DISCONNECT mode, **sneak + right-click** a part to cut a line without changing modes:
- If you have a part selected, it cuts the line between that part and the one you click. The selection stays, so you can cut several in a row.
- A part with only one line has that line cut straight away.
- A part with several lines becomes the selection. Sneak + right-click the other end of the line you want gone.

Cut cable is refunded either way.

---

## Part 5 — Long-range power: transmission lines

Part 4 used **distribution** lines, the neighbourhood network on short poles at 7.2 kV. To move power across the map, from a wind farm on a mountain to a distant town, build a **transmission** line, just like a real grid:

```
 POWER PLANT                    TRANSMISSION (long range)                 SUBSTATION          NEIGHBOURHOOD
┌──────────┐   ┌──────────────┐        ┌───────┐        ┌───────┐   ┌──────────────┐   ┌───────┐   ┌──────────────┐
│ Turbines │──►│ Transmission │═══════►│ Tower │═══════►│ Tower │══►│  Substation  │──►│ Poles │──►│ Pole xfmr    │──► houses
│ / Solar  │   │ Step-Up      │  HV    │       │  HV    │       │HV │ 138kV→7.2kV  │   │       │   │ 7.2kV→120V   │
└──────────┘   │ 230V→138kV   │ cable  └───────┘ cable  └───────┘   └──────────────┘   └───────┘   └──────────────┘
    230V       └──────────────┘         138kV            138kV                           7.2kV         120V
```

| | Distribution (Overhead Cable) | Transmission (High-Voltage Cable) |
|---|---|---|
| Purpose | Around a neighbourhood | Between towns and power plants |
| Voltage rating | up to 14.4 kV | up to 230 kV |
| Max span | 32 blocks | **64 blocks** |
| Resistance | 0.005 Ω/block | **0.001 Ω/block** |
| Look | Single black wire | **Three silver conductors** (three-phase), deeper sag |
| Can feed a house? | Yes (service drop into a panel) | No: step down first |

### Build it
1. **Power plant.** Link your generators into a **Generating Station**, and the station into a **Transmission Step-Up (230V → 138kV)**. Every generator must be set to **230V**.
2. **Towers.** Build tall towers (iron bars, walls or fences look great) and top each with a **Utility Pole Insulator**. Space them up to **64 blocks** apart with clear line of sight between the tops.
3. **String the line.** With **High-Voltage Cable** in your inventory (the tool picks it automatically for 138 kV), link step-up → tower → tower → … → **Substation Transformer (138kV → 7.2kV)**.
4. **Neighbourhood.** From the substation, switch to **Overhead Cable** and continue exactly as in Part 4: poles → step-down transformer (7.2kV → 120V) → panel.

### Why bother?
Line loss grows with the **square** of the current, and current falls as voltage rises.

Example: 50 kW over 640 blocks of line.

| Line | Current | Loss |
|---|---|---|
| Distribution, 7.2 kV | ≈ 7 A | ≈ 160 W |
| Transmission, 138 kV | ≈ 0.36 A | under 0.1 W |

Transmission lines also span twice as far, so you need half the towers.

> Don't run Overhead Cable off a 138 kV line. The linking tool refuses, and if the voltage changes later the cable **flashes over** and is destroyed (see Part 7).

---

## Part 6 — Generators, power plants, batteries and backup power

> **Building a full power plant?** [POWER_PLANT_GUIDE.md](POWER_PLANT_GUIDE.md) walks through a solar + wind + gas plant with battery backup, step by step, from an empty field to a lit town.

### Generator tiers
Every kind of generator comes in **three tiers**:
- **Tier 1** is house-scale, the kind you'd use to keep a home lit in a blackout.
- **Tier 2** is about twice Tier 1, and **Tier 3** about twice Tier 2. Fuel use rises to match, so a bigger unit saves space, not fuel.
- A big power plant is therefore **many generators**, not one huge furnace.

Any tier works anywhere. Craft a higher tier from two of the tier below plus a gold ingot (Tier 2) or a diamond (Tier 3). Coal is the cheapest fuel to get, so coal generators are the weakest of the fuelled ones.

| | Tier 1 | Tier 2 | Tier 3 |
|---|---|---|---|
| Solar Panel (daylight detector) | 400 W | 800 W | 1.6 kW |
| Wind Turbine (lightning rod) | 2.5 kW | 5 kW | 10 kW |
| Gas Generator (smoker), burns Gas Cans | 8 kW · tank 8 · starts in 3 s | 16 kW · 16 · 5 s | 32 kW · 32 · 8 s |
| Oil Generator (blast furnace), burns Oil Barrels | 15 kW · tank 8 · 5 s | 30 kW · 16 · 8 s | 60 kW · 32 · 12 s |
| Coal Generator (furnace), burns coal (block = 9) | 6 kW · tank 64 · 20 s | 12 kW · 128 · 25 s | 24 kW · 256 · 30 s |
| Grid Battery (lodestone) | 13.5 kWh · 5 kW | 27 kWh · 10 kW | 54 kWh · 20 kW |

- **Default output:** Tier 1 gas generators and Tier 1 batteries output **120 V** to match a house. Everything else outputs **230 V**, ready for a step-up transformer.
- **Fuel energy:** each fuel item holds a fixed amount: a Gas Can is 2 kWh, an Oil Barrel 8 kWh, one coal 2.5 kWh. So bigger tiers go through fuel faster.

### Power plants
A power plant is **many generators feeding one Generating Station**, of any mix: solar, wind, gas, coal and batteries.
1. Place a **Generating Station** and link every generator and battery into it. There's no limit on how many.
2. Link the station into a step-up: **Transmission Step-Up** for long range, or the **7.2 kV Step-Up** for a nearby neighbourhood.
3. Run the line to where the power is needed.

The station's screen shows the plant's total output, how many units are producing, and an output bar against the plant's combined rating. Generators can't link onto a pole or transformer themselves: everything that goes onto the grid passes through a station.

**Many plants can feed the same grid** from different places. The grid always dispatches them in **merit order**:
1. **Solar and wind first**, because they're free.
2. **Fuel generators** only make up what the renewables can't, so fuel lasts longer on sunny, windy days.
3. **Batteries** cover whatever is still missing.

Spare generation charges the batteries. `/mcl kit power-plant` builds a mixed solar + wind + gas + battery plant exporting at 138 kV.

### Fuel generators
Unlike sun and wind, these run whenever you want, as long as you keep them fuelled.

Right-click a generator to open its window:
- **Fuel gauge:** click it with fuel on your cursor, shift-click fuel in your inventory, or press **Refuel from inventory**.
- **Mode:**
  - **AUTO** starts the generator when a transfer switch loses utility power.
  - **ON** runs it all the time.
  - **OFF** never runs it.
- **Output voltage:** 120 V or 230 V.

Its front shows a live screen with output, fuel bar and minutes left. Running generators light up and smoke. **Hoppers** pointed into a generator feed its fuel tank, so a coal plant can run off a chest of coal. Fuel use follows the load: an idle engine still burns 30–40 % of full-load fuel. New generators start with an empty tank; breaking one drops the whole fuel items left in it.

### Grid batteries
A **Grid Battery** (lodestone; sizes in the tier table above) works like real grid storage:
- When generation exceeds demand, the surplus **charges** the battery.
- When demand exceeds generation, the battery **discharges** to cover the gap before anything browns out.
- Modes:
  - **AUTO** is the normal behaviour above.
  - **CHARGE** charges only, holding a full reserve for emergencies.
  - **OFF** disconnects it.

Wire batteries like any generator: battery → Generating Station → step-up → grid. The `solar` kit pairs eight solar panels with a Tier 2 battery, so the lights stay on at night.

### Battery Charger
A **Battery Charger** (waxed cut copper) charges batteries from a supply that can't otherwise reach them. Link power **into** the charger (a step-down, pole, transformer, even solar), then link the charger → battery. Its status screen shows the charging power, or `FULL` once the batteries are topped up.
- **While its input is live**, it keeps the battery charged. The battery floats: it charges but doesn't discharge.
- **When the input dies**, the charger goes dark, the battery is on its own, and it can never backfeed through the charger.
- It accepts household voltages (up to 240 V) and outputs whatever the battery needs.

### Automatic Transfer Switch: backup power for a house
A transfer switch (a dark sign) sits between a house's power and its panel:

```
 step-down (utility) ──► MAIN input   ┐
                                      ├─ Transfer Switch ──► Panel
 gas generator ──────► BACKUP input   ┘
```

How it behaves:
1. **Normally** the house runs on the MAIN (utility) input. The screen shows a green `MAIN`.
2. **Utility fails:** the switch tells the generator to start (it must be on **AUTO** and have fuel). After the warm-up it **transfers** the house to BACKUP, with a clunk, and the screen turns amber `GEN`.
3. **Utility returns:** it transfers back to MAIN, and the generator shuts down after a short cool-down.

To set it up (or use `/mcl kit backup`, which prints these steps):
1. With the linking tool in **DISCONNECT** mode, unlink step-down → panel.
2. Place the transfer switch near the panel.
3. In **CONNECT** mode, link step-down → transfer switch. This feed lands on the **main** input.
4. Link gas generator → transfer switch. Generators always land on the **backup** input.
5. Link transfer switch → panel, then refuel the generator.

### Silent battery backup (charger + battery + transfer switch)
Use a Tier 1 battery instead of a generator, kept full by a charger:

```
                 ┌──────────────► MAIN input    ┐
 step-down ──────┤                              ├─ Transfer Switch ──► Panel
 (utility)       └─► Charger ──► Battery ──► BACKUP input ┘
```

1. Link step-down → transfer switch (main input), and transfer switch → panel.
2. Link step-down → **Battery Charger** → **Grid Battery (Tier 1, 120 V)**.
3. Link battery → transfer switch (backup input).

How it behaves:
- **While the utility is up**, the house runs on it and the charger keeps the battery full.
- **When it fails**, the battery is already live, so the switch moves the house onto it **instantly**, with no warm-up.
- **When power returns**, the switch goes back to main and the charger refills the battery.

`/mcl kit battery-backup` hands out the parts and these steps.

---

## Part 7 — When things go wrong (on purpose or not)

MCLectric behaves like real wiring: mistakes can destroy equipment.

### Overvoltage burns parts out
Any part that receives more than **110 % of its rated voltage** burns out. You'll see sparks and smoke, hear a pop, and nearby players get a chat message. The part stops working and must be **broken and replaced**; it drops as a "Burnt …" junk item.

Try it: replace the 120V step-down with a **Step-Down (7.2kV → 230V)** while the 120V panel is still connected. The 230V surge destroys:
- the panel,
- its breakers,
- every 120V switch and lamp behind breakers that were **ON**.

An **OFF** breaker protects its circuit.

Other ways to fry things:
- A 120V lamp on a 230V circuit.
- Two generators on one line set to different voltages. The 120V one gets back-fed with 230V and burns out.
- A transformer whose primary tap is lower than the voltage reaching it.

### Undervoltage causes brownouts (no damage)
If a part gets **less than 80 %** of its rated voltage, it simply stays dark:
- A 230V lamp on a 120V circuit.
- A generator set to 120V feeding a 230V step-up (the line ends up at half voltage).
- **Not enough power:** more lamps than your generators can supply, or night-time solar. The whole grid's voltage sags until the lamps go dark. Add generation and they come back on their own.

### Overcurrent trips breakers
Each lamp draws 60 W, which is 0.5 A at 120 V. A **15A** breaker therefore handles 30 lamps.
- **Slightly over** the rating: the breaker heats up and trips after a while (about 10 seconds at 2× the rating, about 1 minute at 1.25×).
- **5× the rating or more:** it trips instantly.
- To fix it, remove some load (or install a bigger breaker), then **left-click the tripped breaker** in the panel window to reset it.

The **main breaker** protects the whole panel the same way.

### Transformers overheat
Each transformer has a **kVA rating** (default 25 kVA). Running more than that through it for a sustained time cooks it. Raise the rating in its window (10 / 25 / 50 / 100 / 250 / 500 / 1000 kVA) before you add big loads. Transmission and substation transformers start at 500 kVA.

### Wrong cable for the voltage
Every cable has a voltage rating:
- **Overhead** and **Underground Cable:** 14.4 kV.
- **High-Voltage Cable:** 230 kV.

The linking tool won't let you run a cable that's too weak for its line. If the voltage rises later (say you re-tap a transformer to 138 kV), any distribution cable on that line **flashes over**: a bang and a shower of sparks, and the cable is destroyed with no refund. Re-run it with High-Voltage Cable.

### Re-tapping a transformer
Right-click a transformer to change its primary and secondary voltages. For safety, taps can only be changed while it's **de-energized**: disconnect its feed with the tool's DISCONNECT mode, change the taps, then reconnect.

### Weather
- **Lightning** striking within 3 blocks of a pole or transformer may burn it out, or cut one of its overhead cables.
- **Underground cables are immune**, so bury critical runs. Grid-level underground runs must pass through at least 80 % solid ground.

### Loops
Wiring transformers in a circle (A → B → A) is a fault, and that section shuts down. Remove one connection to clear it.

---

## Part 8 — Configuration

Edit `plugins/MCLectric/config.yml`, then run `/mcl reload`. Item materials and recipes need a full restart.

> **Upgrading from 0.4.x:** the first start of 0.5 rebalances the generator tiers. It resets only the `generators` section of an older `config.yml` to the new defaults, keeps every other setting, and saves the old file as `config-v1.yml.bak`. Generators already wired straight onto a pole or transformer keep working, but new links must go through a Generating Station.

| Setting | Default | Meaning |
|---|---|---|
| `electrical.overvoltage-tolerance` | `0.10` | Burn-out threshold above rated voltage |
| `electrical.brownout-threshold` | `0.80` | Below this fraction of rated voltage, loads stay off |
| `electrical.generator-voltages` | `[120, 230]` | Choices in the generator window |
| `electrical.transformer-voltages` | `[120, 230, 7200, 14400, 69000, 138000]` | Transformer tap choices |
| `generators.<type>.tierN.rated-watts` | see the tier table in Part 6 | Output of each generator tier |
| `generators.<fuel>.tierN.tank-size` / `warmup-seconds` | see Part 6 | Tank size (fuel items) and start-up time |
| `generators.battery.tierN.capacity-kwh` / `rate-watts` | see Part 6 | Battery size and charge/discharge power |
| `cables.overhead.max-span` / `blocks-per-item` | `32` / `8` | Overhead reach and cable cost |
| `cables.underground.max-span` / `blocks-per-item` | `24` / `4` | Underground reach and cable cost |
| `cables.high-voltage.max-span` / `blocks-per-item` | `64` / `8` | Transmission reach and cable cost |
| `cables.*.ohms-per-block` | `0.005` / `0.004` / `0.001` | Line resistance (raise it to make losses matter more) |
| `cables.*.max-voltage` | `14400` / `14400` / `230000` | Voltage rating; more flashes the line over |
| `breakers.thermal-trip-constant` | `30` | Higher = slower thermal trips |
| `breakers.instant-trip-multiple` | `5.0` | Overload multiple that trips instantly |
| `transformers.default-kva` | `25` | Rating of newly placed transformers |
| `transformers.require-deenergized-to-retap` | `true` | Taps can only change while unpowered |
| `panels.circuit-slots` | `12` | Breaker slots per panel (max 36 shown) |
| `loads.lamp-watts` | `60` | Power drawn by each lamp |
| `weather.lightning-pole-burn-chance` | `0.35` | Chance lightning burns a nearby pole |
| `weather.lightning-cut-chance` | `0.5` | Chance lightning cuts a nearby overhead cable |
| `recipes.enabled` | `true` | Turn survival recipes off for shop/economy servers |
| `items.<id>.material` | — | Swap the block or item used for a component |

---

## Part 9 — Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| Lamps stay dark, panel says **"Needs a service transformer"** | Panel is fed straight from a generator line | Put a step-down transformer between the line and the panel |
| Lamps dark, status **Brownout** | Voltage too low: wrong taps, a 120V generator into a 230V step-up, 230V lamps on 120V, or not enough generation | Inspect each part along the chain and compare voltages; add generators |
| Lamps dark at night | Solar only | Add wind turbines |
| **"Generators export through a Generating Station"** | Linking a generator straight onto a pole or transformer | Link the generator into a Generating Station, then the station into the step-up |
| **"Overhead line is blocked at x, y, z"** | A block sits between the two ends | Clear the path, raise the poles, or use underground cable |
| **"This line carries 138kV - … is only rated for 14.4kV"** | Distribution cable on a transmission line | Use High-Voltage Cable, or step down with a substation first |
| **"High-voltage cable is for transmission lines"** | Trying to run HV cable into a house | Step down to 7.2 kV, then 120V, and use Overhead Cable for the service drop |
| **"Power line destroyed: … flashed over"** | A line's voltage rose above its cable's rating | Re-run that span with High-Voltage Cable |
| **"Underground cable must run through solid ground"** | Route is mostly air | Bury the endpoints deeper or use overhead cable |
| **"Too far"** | Span limit exceeded | Add a pole in between |
| **"You have no cable"** / **"You need High-Voltage Cable"** | No suitable cable in your inventory | Craft cable or use `/mcl kit` |
| **"That … is already fed from another source"** | Transformers, panels, switches and lamps take one feed | Disconnect the old feed first |
| **"Select a circuit in the panel first" / "Install a breaker…"** | Linking from a panel without picking an installed circuit | Install a breaker, then pick that slot in the circuit picker |
| Breaker keeps tripping | Too many lamps on the circuit | Split lamps across circuits or use a bigger breaker |
| **"De-energize the transformer first"** | Re-tapping a live transformer | Disconnect its feed, change taps, reconnect |
| Part shows **Burnt out** | Overvoltage, overheating or lightning | Break it (you get a "Burnt …" item) and place a new one |
| Want to see the numbers | — | `/mcl inspect`, the tool's INSPECT mode, or `/mcl debug` (admin) for whole-world stats |

---

## Quick reference

**Part ratings**

| Part | Rating |
|---|---|
| Solar panel | 400 W peak |
| Wind turbine | 2.5 kW rated |
| Lamp | 60 W (0.5 A @ 120V, 0.26 A @ 230V) |
| Transformer | 25 kVA default |
| Main breaker | 100 A or 200 A |

**Circuit capacity at 120V**

| Breaker | Max power | Lamps |
|---|---|---|
| 15 A | 1.8 kW | 30 |
| 20 A | 2.4 kW | 40 |
| 30 A | 3.6 kW | 60 |

**Commands**

| Command | Who | Does |
|---|---|---|
| `/mcl` | anyone | Clickable help |
| `/mcl menu` | anyone | Equipment catalog window (admins take items, others see recipes) |
| `/mcl kits` | anyone | List the starter kits |
| `/mcl guide <kit>` | anyone | Step-by-step build instructions |
| `/mcl items` | anyone | Clickable list of item ids |
| `/mcl inspect` | anyone | Readout of the component you're looking at |
| `/mcl name <circuit> [name]` | anyone | Nickname a circuit of the panel you're looking at (no name clears it) |
| `/mcl kit <kit> [players]` | admin | Hand out a kit (with its build steps) |
| `/mcl get <item> [amount]` | admin | Give yourself items |
| `/mcl give <players> <item> [amount]` | admin | Give items to players |
| `/mcl debug` | admin | World grid statistics and recent events |
| `/mcl reload` | admin | Re-read `config.yml` |
