# Building a Power Plant with Battery Backup

This guide walks through a complete mixed power plant: solar and wind for free daytime power, gas generators for steady output, and grid batteries that store spare power and cover shortfalls. At the end you connect it to a town's grid.

It assumes you have MCLectric 0.5 or later and have built the small grid in [Part 4 of the tutorial](TUTORIAL.md#part-4--build-your-first-grid), so you know how the linking tool works.

```
 Solar ×8 ─┐
 Wind  ×4 ─┤                                   ┌─► Option A: nearby town (7.2 kV)
 Gas   ×4 ─┼─► Generating ─► Step-Up ─► Line ──┤
 Battery×2 ┘    Station      Transformer        └─► Option B: distant town (138 kV transmission)
        (all 230 V)
```

---

## How the plant behaves

Before building, it helps to know what each part does. All generators linked into one grid are dispatched in **merit order**, every second:

1. **Solar and wind first.** They're free, so they're always used up to what they're producing.
2. **Gas generators** that are running fill in what solar and wind can't.
3. **Batteries** discharge to cover whatever is still missing, so the grid doesn't brown out.

Any **spare** generation, solar and wind first and then running gas, charges the batteries.

In practice:
- **Sunny, windy day:** solar and wind carry the town and the batteries charge.
- **Night or calm weather:** gas covers the load, if it's running.
- **More demand than everything can give:** the batteries discharge to fill the gap. If they run empty, the whole grid's voltage sags and lamps go dark until the load drops or you add generation.

---

## What you need

Easiest: an admin runs **`/mcl kit power-plant`**. It hands over everything below, plus a Transmission Step-Up for Option B. Otherwise, take items from **`/mcl menu`** (admins) or craft them. Every recipe is shown in the menu.

| Item | Amount | Notes |
|---|---|---|
| Lineman's Linking Tool | 1 | |
| Generating Station | 1 | The plant's hub |
| Solar Panel (Tier 2) | 8 | 800 W each at noon |
| Wind Turbine (Tier 2) | 4 | Up to 5 kW each |
| Gas Generator (Tier 2) | 4 | 16 kW each |
| Grid Battery (Tier 2) | 2 | 27 kWh, 10 kW each |
| Gas Cans | 64 | Fuel: 2 kWh per can |
| Overhead Cable | ~48 | For links inside the plant and for Option A |
| **Option A:** Step-Up Transformer (230V → 7.2kV) | 1 | `/mcl get transformer_step_up` |
| **Option B:** Transmission Step-Up (230V → 138kV) + Substation Transformer (138kV → 7.2kV) | 1 each | |
| **Option B:** Utility Pole Insulators + High-Voltage Cable | ~8 + ~96 | Towers for the long line |

**Plant capacity:**
- Solar 6.4 kW, wind up to 20 kW and gas 64 kW, so about **90 kW** of generation.
- Batteries: **54 kWh** stored, **20 kW** of discharge.

You can scale everything up or down: a plant is simply more or fewer generators on the station.

> **Use Tier 2 or Tier 3 batteries at a plant.** Tier 1 batteries and Tier 1 gas generators default to **120 V** for house use. On a 230 V plant, a 120 V unit gets back-fed and burns out. If you use one, set it to 230 V in its window first.

---

## Step 1 — Pick the site

- **Solar** needs **open sky directly above** each panel. Rain cuts output to 30 %, a thunderstorm to 15 %, and night to zero.
- **Wind** is much stronger **high up**, and blocks near a turbine steal its wind. Hilltops and towers are ideal. Turbines work day and night and spin faster in storms.
- **Distance:** keep every generator within **32 blocks** of the station, since that's the longest overhead span. Closer is cheaper: each Overhead Cable item covers 8 blocks.

A good layout puts the station in the middle, with solar fields around it, gas generators and batteries beside it, and the turbines on the nearest high ground.

## Step 2 — Place the Generating Station

Place the **Generating Station** (chiseled polished blackstone) in the middle of your site, **facing the way you'll look at it**: its status screen goes on the side facing you as you place it. Until generators are linked, the screen reads `No generators`.

Every generator must go through a station to reach the grid. The linking tool refuses a generator linked straight onto a pole or transformer.

## Step 3 — Place the generators and batteries

1. **Place** the 8 solar panels, the 4 wind turbines, the 4 gas generators (smokers) and the 2 grid batteries (lodestones). The gas generators and batteries get a screen on the side facing you as you place them.
2. **Check the voltage of every unit: they must all output 230 V.**
   - Tier 2 units do this by default.
   - Right-click a unit to see its window; the selected voltage button glows.
   - Mixing voltages on one station burns out the lower-voltage units.
3. **Gas generators:**
   - Right-click each one and press **Refuel from inventory**. You can also click the fuel gauge with Gas Cans on your cursor.
   - A Tier 2 tank holds 16 cans, about 2 hours at full load.
   - **Hoppers** pointed into a generator keep it topped up from a chest.
4. **Batteries:** leave them on **AUTO**. AUTO charges from spare power and discharges when the grid is short. The other modes:
   - **CHARGE:** charges only, holding a full reserve.
   - **OFF:** disconnects the battery.

## Step 4 — Link everything into the station

Hold the linking tool, in **CONNECT** mode, with Overhead Cable in your inventory. Then alternate clicks:

> **generator → station → next generator → station → …**

- **Right-click a generator**, then **right-click the station**. That's one link.
- **Right-click the next generator.** The tool knows a generator can't feed another generator, so this starts a fresh selection from the new one.
- **Right-click the station again**, and so on for all 18 units, batteries included.

Each link draws a wire. The action bar confirms it, for example `Connected generator -> generating station (6.2 blocks, 1 Overhead Cable)`.

If a link fails:
- `Overhead line is blocked at x, y, z`: something is in the way. Clear the path or move the unit.
- `Too far`: the unit is more than 32 blocks away. Move it closer.

Made a mistake? **Sneak + right-click** a unit to cut its line, and the cable is refunded.

Look at the station: its screen now shows `18 gens`, how many are producing, and the plant's combined output.

## Step 5 — Add the step-up transformer

The plant runs at 230 V. To send power any distance, step it up. Pick the option that matches where the power is going.

### Option A — A nearby town on a 7.2 kV neighbourhood line
1. Place a **Step-Up Transformer (230V → 7.2kV)** next to the station.
2. **Right-click it and raise its kVA rating.**
   - New step-ups are rated only **25 kVA**. A 90 kW plant pushing more than that overheats the transformer, and it burns out.
   - Click the iron-block **Rating** button to cycle upward: left-click goes up, right-click goes down. Choose **100 kVA**, or at least the plant's full output.
   - You can change the rating at any time.
3. Link **station → step-up**.

### Option B — A distant town, over a 138 kV transmission line
1. Place a **Transmission Step-Up (230V → 138kV)** next to the station. It's already rated **500 kVA**, so it needs no change for this plant.
2. Link **station → transmission step-up**.

## Step 6 — Connect to the grid

### Option A — Join the neighbourhood line
1. Find the town's nearest **distribution pole**. With the linking tool in **INSPECT** mode (sneak + left-click cycles modes), right-click it and check it reads about **7.2 kV**. If it reads 138 kV, it's a transmission line: use Option B.
2. If the pole is more than 32 blocks away, build your own poles toward it: fence posts with a **Utility Pole Insulator** on top, up to 32 blocks apart, with clear line of sight between the tops.
3. Back in **CONNECT** mode, link **step-up → your first pole → … → the town's pole**. The tool strings pole to pole, so click each pole in order.

### Option B — Build the transmission line
1. Build tall **towers** toward the town, each topped with a **Utility Pole Insulator**, up to **64 blocks** apart with clear line of sight.
2. With **High-Voltage Cable** in your inventory, link **transmission step-up → tower → tower → …**. The tool picks HV cable automatically for 138 kV.
3. At the town, place a **Substation Transformer (138kV → 7.2kV)** and link the last tower → substation.
4. Link **substation → the town's nearest 7.2 kV pole**, using Overhead Cable from here on.

Either way, your plant now feeds the same grid as any other plants already on it. Many plants can share one grid, and merit order applies across all of them.

## Step 7 — Start it up

1. **Gas generators:** right-click each one and set it to **ON**.
   - **AUTO** only starts an engine when a house's transfer switch loses utility power, so at a plant, AUTO generators never start.
   - A Tier 2 gas generator takes about 5 seconds to warm up.
   - A running engine burns at least **30 %** of its full-load fuel even when merit order leaves it little to do.
2. **Watch the screens:**
   - **Station:** total output, units producing, and an output bar.
   - **Step-up:** load in kVA and a load bar. If its header turns orange, it's overloaded: raise its kVA rating.
   - **Batteries:** `▲ Charging` in blue when there's spare power, `▼ Discharging` in amber when they're covering a shortfall, and the charge percentage.
3. **Check a house** on the grid: its lamps should light, and its panel screen shows live amps.

## Step 8 — Choose how to run it

The batteries are your backup. How much they work depends on the gas:

| Strategy | Gas mode | What happens | Good for |
|---|---|---|---|
| **Firm plant** | ON all the time | Gas covers nights and calms; batteries only kick in when demand passes everything else. Highest reliability, steady fuel use. | A busy town |
| **Quiet plant** | OFF | Solar and wind carry the grid and charge the batteries by day; batteries carry it through the night. No fuel used. | A small town, plenty of wind |
| **Peaking** | OFF, switched ON when batteries run low | The batteries do the backup work; gas only tops the grid up when they're getting empty. | Saving fuel without risking a blackout |

**Battery runtime:** the two Tier 2 batteries hold 54 kWh. A town drawing 5 kW at night runs for about 10 hours on them alone, and 20 kW (their maximum) for about 2.5 hours.

**Fuel runtime:** one Tier 2 gas generator at full 16 kW uses a can every 7.5 minutes. At idle it uses one about every 25 minutes.

---

## Troubleshooting

| Problem | Cause | Fix |
|---|---|---|
| **"Generators export through a Generating Station"** | Linking a generator onto a pole or transformer | Link it into the station; link the station to the step-up |
| A generator or battery **burns out** when linked | It was set to 120 V on a 230 V station (Tier 1 units default to 120 V) | Replace it, set it to 230 V **before** linking |
| Step-up screen turns **orange**, then it burns out | Load above its kVA rating | Raise its kVA in its window (Step 5) before it overheats; replace it if it burnt |
| Gas generators **never start** | Left on AUTO | Set them to ON. AUTO is for house backup through a transfer switch. |
| Gas generators show **EMPTY** | Out of fuel | Refuel, or point hoppers from a chest into them |
| Batteries **never charge** | No spare power (demand ≥ generation), battery full, or mode OFF | Add generation or wait for sun or wind; check the mode |
| Batteries **never discharge** | Mode CHARGE, empty, or nothing is short | Set AUTO; let them charge |
| Station screen shows **0 producing** at night | Solar is off at night, the wind is calm, and gas is OFF | Expected: the batteries are covering. Switch gas ON if they're low. |
| Town lamps dim or go dark | Demand exceeds the plant plus batteries | Add generators to the station, or build a second plant elsewhere on the grid |
| **"This line carries 138kV - … is only rated for 14.4kV"** | Overhead Cable on a transmission line | Use High-Voltage Cable, or step down with a substation first |

For a single house's own battery backup during an outage, a battery with a charger and transfer switch, see the `battery-backup` kit and [Part 6 of the tutorial](TUTORIAL.md#part-6--generators-power-plants-batteries-and-backup-power).
