# MCLectric

A realistic electricity plugin for **Paper 26.3** (Java 25). Build a power grid from generation to the light bulb:

```
Generators ─► Generating Station ─► Step-up Transformer ─► Poles / Lines ─► Step-down Transformer ─► Panel ─► Breaker (circuit) ─► Switch ─► Lamp
```

## Building

```powershell
$env:JAVA_HOME = "$PWD\.jdk\jdk-25.0.5.1+2"; .\gradlew.bat build
```

The jar is written to `build/libs/MCLectric-<version>.jar`. Drop it into the server's `plugins/` folder.

For a step-by-step build of a complete power plant with battery backup, see [POWER_PLANT_GUIDE.md](POWER_PLANT_GUIDE.md). The full player guide is [TUTORIAL.md](TUTORIAL.md).

## Components

| Item | Block | Role |
|---|---|---|
| Solar Panel (Tier 1/2/3) | daylight detector | 400 W / 800 W / 1.6 kW, following the sun. Rain cuts output to 30 %, a thunderstorm to 15 %. Needs open sky. |
| Wind Turbine (Tier 1/2/3) | lightning rod | 2.5 / 5 / 10 kW. Stronger higher up and in storms; nearby blocks rob it of wind; it feathers above 25 m/s. |
| Gas / Oil / Coal Generator (Tier 1/2/3) | smoker / blast furnace / furnace | Gas 8 / 16 / 32 kW, oil 15 / 30 / 60 kW, coal 6 / 12 / 24 kW, burning Gas Cans / Oil Barrels / coal (hoppers can feed them). Modes AUTO / ON / OFF. |
| Grid Battery (Tier 1/2/3) | lodestone | 13.5 / 27 / 54 kWh. Charges from surplus generation, discharges to cover shortfalls; modes AUTO / CHARGE / OFF. |
| Generating Station | chiseled polished blackstone | The hub of a power plant. Generators link into it (any number), and it exports their combined output to a step-up. Generators can only reach the grid through a station. Its screen shows total output. |
| Battery Charger | waxed cut copper | Charges batteries from utility power (one-way); lets a battery on a transfer switch stay full until an outage. Has a status screen. |
| Automatic Transfer Switch | dark oak sign | Utility on the main input, generator or battery on the backup input, output to a panel. Starts the generator and transfers when the utility fails, then transfers back when it returns. |
| Utility Pole Insulator | end rod | Junction for line segments. Carries any voltage. Lightning can burn it out. |
| Step-Up / Step-Down Transformer | iron block | Output = input × secondary/primary. Taps (120 V / 230 V / 7.2 kV / 14.4 kV) are set in its GUI while de-energized; its kVA rating can be changed at any time. A status screen on the side facing whoever placed it shows taps, load, voltages and heat. |
| Electrical Panel (120 V / 230 V) | pale oak sign | Holds a main breaker plus 12 circuit breakers. Must be fed by a transformer. A lit status screen over the sign shows live amps, load, status and tripped circuits. |
| Circuit Breakers 15–50 A, Main 100/200 A | — | Installed in the panel GUI. Trip on overcurrent: thermal (time-delayed) or instant at 5×. |
| Light Switch (120 V / 230 V) | lever | Optional between a circuit and its lamps. |
| Redstone Lamp (120 V / 230 V) | redstone lamp | 60 W load. Controlled only by the grid, not by vanilla redstone. |
| Transmission Step-Up (230 V → 138 kV) / Substation Transformer (138 kV → 7.2 kV) | iron block | 500 kVA units for long-range power: step a power plant up to 138 kV, then step back down to neighbourhood distribution voltage at a substation. |
| Overhead Cable | — | Neighbourhood distribution line: rated 14.4 kV, spans up to 32 blocks, single black wire. |
| Underground Cable | — | Buried distribution line: rated 14.4 kV, spans up to 24 blocks, lightning-proof. |
| High-Voltage Cable | — | Long-range transmission line: rated 230 kV, spans up to 64 blocks, ~5× less resistance; drawn as three silver conductors. |
| Lineman's Linking Tool | blaze rod | Makes, cuts and inspects connections. |

Tier 1 is house-scale. Each tier above is about twice the one below and burns fuel to match, so a big power plant is many generators feeding a Generating Station rather than one huge furnace. Several plants of any mix can feed one grid; solar and wind are dispatched first, then fuel, then batteries. Open the **equipment catalog** with `/mcl menu`.

## Wiring with the Linking Tool

1. Carry cable in your inventory. The tool picks High-Voltage Cable for transmission voltages and Overhead Cable otherwise; hold a cable in your off hand to force that kind.
2. Right-click the **upstream** component, then the **downstream** one. For a panel, choose the circuit (breaker slot) in the window that opens.
   - The tool **remembers the source**: after linking, keep clicking more lamps or switches from the same breaker or switch.
   - Linking to a pole moves the source to that pole, for stringing lines.
   - Right-click the source again, left-click, right-click the air, or sneak + right-click the ground to deselect it and start fresh.
3. **Sneak + left-click** cycles the tool's mode: CONNECT → DISCONNECT → INSPECT. Disconnecting refunds the cable.
4. **Sneak + right-click** cuts a line in any mode except INSPECT:
   - It cuts the line between the selected part and the one clicked.
   - A part with only one line has it cut at once.
   - A part with several lines becomes the selection: sneak + right-click the other end next.

Every status screen (transformers, generators, batteries, chargers) goes on the side facing whoever placed the part. Parts placed before 0.4.1 turn their screen once toward the nearest player.

Rules:
- **Allowed connections:** generator → generating station / transfer switch / charger; station → pole/transformer/transfer switch/charger; pole → pole/transformer/panel; transformer → pole/transformer/panel; panel circuit → switch/lamp; switch → lamp.
- **Cable ratings:** every cable is rated for a maximum voltage. The linking tool refuses a cable that's too weak for the line, and if the voltage later rises past the rating (for example, after a transformer is re-tapped) the line flashes over and is destroyed. High-voltage cable is only for links between stations, poles and transformers.
- **Single feed:** transformers, panels, switches and lamps each accept exactly one feed.
- **Overhead lines** (grid-level) need a clear line of sight. Max span is 32 blocks; 1 cable item covers 8 blocks.
- **Underground lines** (grid-level) must run through at least 80 % solid ground. Max span is 24 blocks; 1 cable item covers 4 blocks. Lightning can't touch them.
- **The service drop** (the line into a panel) goes through the house wall like a real service entrance. It isn't path-checked and is only drawn up to where it enters the house.
- **House wiring** (from a panel or switch) runs inside the walls: it isn't path-checked, only the span limit applies, and it's never drawn.

## The simulation

The grid is solved once per second, and again right away after any change.

- **Voltage:**
  - Each generator outputs its selected voltage (120 V or 230 V, set in its GUI).
  - Transformers multiply voltage by their ratio.
  - A panel wired straight to generation (no transformer) won't energize.
- **Overvoltage burns things out.** Anything that sees more than 110 % of its rating burns out, with sparks, smoke and a message, and must be broken and replaced:
  - The surge travels through closed breakers and switches, so feeding 230 V into a 120 V panel destroys the panel, its breakers, and the 120 V switches and lamps behind it.
  - An open breaker protects its circuit.
  - A higher voltage back-fed into a lower-voltage generator burns that generator out.
- **Undervoltage** (below 80 %): loads brown out and stay dark, but take no damage.
- **Current:**
  - Lamps draw `P = 60 W × (V/Vrated)²`.
  - Circuit amps = W / V.
  - Breakers heat up while overloaded (about 10 s at 2×, about 53 s at 1.25×) and trip instantly at 5×. Reset them in the panel.
- **Transformers** overheat and burn out under a sustained load above their kVA rating.
- **Line losses:**
  - Every cable loses `I²R`. Stepping up to 7.2 kV for long runs cuts losses by about 1000× compared with 230 V.
  - Losses are added to demand.
- **Supply and demand:** when an island of the grid asks for more than its generators can give, voltage sags in proportion. Below 80 % the lamps go dark.
- **Loops:** loops through transformers are shut down as a fault.

## Commands

| Command | Permission | |
|---|---|---|
| `/mclectric` | — | Clickable help. |
| `/mclectric menu` | — | Equipment catalog window (also: sneak + right-click air with the linking tool). Admins take items; others see recipes. |
| `/mclectric kits` / `guide <kit>` | — | Ready-made grids (starter, home, solar, wind, neighborhood, transmission, backup, battery, coal, oil) and their build steps. |
| `/mclectric kit <kit> [players]` | `mclectric.admin` | Hand out everything for a grid, plus its build steps. |
| `/mclectric get <item> [amount]` | `mclectric.admin` | Give yourself items (`/mclectric items` lists the ids). |
| `/mclectric give <players> <item> [amount]` | `mclectric.admin` | Give items to players. |
| `/mclectric inspect` | — | Readout of the component you're looking at. |
| `/mclectric name <circuit> [name]` | — | Nickname a circuit of the panel you're looking at, e.g. `Circuit 3 \| Basement`. In the panel window you can also press Q on a circuit, or click it with a renamed Name Tag. |
| `/mclectric debug` | `mclectric.admin` | Grid statistics and recent events. |
| `/mclectric reload` | `mclectric.admin` | Re-read `config.yml`. |

Alias: `/mcl`. Placing, wiring and operating components needs `mclectric.use` (granted by default).

## Adding power sources

Implement `dev.mclectric.core.generation.GeneratorType` (id, display name, rated watts, `outputWatts(EnvironmentSample, Node)`) and register it with `GeneratorRegistry` in `ConfigLoader`. Then add an `McItem` that creates `Node.generator(key, "<your id>", volts)`; players link it into a Generating Station like any other generator. The simulator itself needs no changes.

## Layout

- `core/` — pure-Java model and solver (`Simulator`). Unit-tested; no Bukkit imports.
- `network/NetworkManager` — owns the per-world graphs, the tick loop, and applies results to the world.
- `storage/NetworkStore` — `plugins/MCLectric/networks/<world>.json`.
- `items/`, `recipes/`, `command/`, `listener/`, `linking/`, `render/`, `gui/`, `effects/`, `generation/` — the Bukkit-facing subsystems.
