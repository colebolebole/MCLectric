package dev.mclectric.core;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SimulatorTest {

    private ElectricalConfig cfg;
    private Simulator sim;
    private GridGraph g;
    private Map<UUID, Double> avail;
    private int nextX;
    /** Generating station in front of each grid part generators are linked to (see {@link #link}). */
    private Map<UUID, Node> stations;

    @BeforeEach
    void setUp() {
        cfg = new ElectricalConfig();
        sim = new Simulator(cfg);
        g = new GridGraph("w");
        avail = new HashMap<>();
        nextX = 0;
        stations = new HashMap<>();
    }

    // ---- helpers ------------------------------------------------------------------------

    private BlockKey key(int spacing) {
        BlockKey k = new BlockKey("w", nextX, 64, 0);
        nextX += spacing;
        return k;
    }

    private Node add(Node n) {
        g.addNode(n);
        return n;
    }

    private Node gen(double volts, double watts) {
        Node n = add(Node.generator(key(5), "solar", volts));
        avail.put(n.id(), watts);
        return n;
    }

    private Node transformer(double pri, double sec) {
        return add(Node.transformer(key(5), pri, sec, 25));
    }

    private Node panel(double volts, int mainAmps, int... breakers) {
        Node p = add(Node.panel(key(5), volts, 12));
        p.panel().setMain(new BreakerSlot(mainAmps));
        for (int i = 0; i < breakers.length; i++) p.panel().setCircuit(i, new BreakerSlot(breakers[i]));
        return p;
    }

    private Node lamp(double volts, double watts) {
        return add(Node.light(key(1), volts, watts));
    }

    private Node sw(double volts, boolean on) {
        Node s = add(Node.lightSwitch(key(1), volts));
        s.setSwitchOn(on);
        return s;
    }

    private Link link(Node a, Node b) {
        return link(a, b, -1, CableType.OVERHEAD);
    }

    private Link link(Node a, Node b, int circuit, CableType cable) {
        if (a.type() == NodeType.GENERATOR && (b.type() == NodeType.POLE || b.type() == NodeType.TRANSFORMER)) {
            // Generators reach the grid through a station: put one in front of b (electrically just a junction).
            Node st = stations.get(b.id());
            if (st == null) {
                st = add(Node.station(key(2)));
                stations.put(b.id(), st);
                link(st, b, -1, cable);
            }
            return link(a, st, -1, cable);
        }
        String err = LinkRules.validate(g, a, b, circuit);
        assertNull(err, err);
        if (b.type() == NodeType.TRANSFER_SWITCH) circuit = LinkRules.transferInputFor(a);
        Link l = Link.create(a, b, circuit, cable);
        g.addLink(l);
        return l;
    }

    private SimulationResult solve() {
        return sim.solve(g, avail, 1.0);
    }

    /** gen(230) -> T1 230/7200 -> pole -> T2 7200/secondary -> panel(panelV) */
    private Node standardFeed(double secondary, double panelV, int... breakers) {
        Node gen = gen(230, 50_000);
        Node t1 = transformer(230, 7200);
        Node pole = add(Node.pole(key(5)));
        Node t2 = transformer(7200, secondary);
        Node panel = panel(panelV, 100, breakers);
        link(gen, t1);
        link(t1, pole);
        link(pole, t2);
        link(t2, panel);
        return panel;
    }

    private long burnEvents(SimulationResult r) {
        return r.events().stream().filter(e -> e.type() == SimEvent.Type.BURN).count();
    }

    // ---- tests --------------------------------------------------------------------------

    @Test
    void nominalChainPowersLamp() {
        Node panel = standardFeed(120, 120, 15);
        Node s = sw(120, true);
        Node l = lamp(120, 60);
        link(panel, s, 0, CableType.UNDERGROUND);
        link(s, l);

        SimulationResult r = solve();
        NodeReport lr = r.node(l.id());
        assertEquals(NodeStatus.POWERED, lr.status);
        assertEquals(120, lr.voltage, 0.5);
        assertEquals(0.5, lr.current, 0.01);
        assertEquals(NodeStatus.POWERED, r.node(panel.id()).status);
        assertEquals(0.5, r.node(panel.id()).circuit(0).amps, 0.01);
        assertEquals(0, burnEvents(r));
    }

    @Test
    void feeding230VIntoA120VPanelBurnsEverythingDownstream() {
        Node panel = standardFeed(230, 120, 15);
        Node s = sw(120, true);
        Node l = lamp(120, 60);
        link(panel, s, 0, CableType.UNDERGROUND);
        link(s, l);

        SimulationResult r = solve();
        assertTrue(panel.burnt());
        assertTrue(panel.panel().circuit(0).burnt());
        assertTrue(panel.panel().main().burnt());
        assertTrue(s.burnt());
        assertTrue(l.burnt());
        assertEquals(NodeStatus.BURNT, r.node(l.id()).status);
        assertTrue(burnEvents(r) >= 5);
    }

    @Test
    void breakerOffProtectsCircuitFromSurge() {
        Node panel = standardFeed(230, 120, 15);
        panel.panel().circuit(0).setState(BreakerState.OFF);
        Node l = lamp(120, 60);
        link(panel, l, 0, CableType.UNDERGROUND);

        solve();
        assertTrue(panel.burnt());
        assertFalse(l.burnt(), "an open breaker isolates the lamp from the surge");
    }

    @Test
    void lamp120OnA230CircuitBurnsButPanelSurvives() {
        Node panel = standardFeed(230, 230, 15);
        Node l = lamp(120, 60);
        link(panel, l, 0, CableType.UNDERGROUND);

        SimulationResult r = solve();
        assertFalse(panel.burnt());
        assertTrue(l.burnt());
        assertEquals(NodeStatus.POWERED, r.node(panel.id()).status);
    }

    @Test
    void lamp230OnA120CircuitBrownsOutWithoutDamage() {
        Node panel = standardFeed(120, 120, 15);
        Node l = lamp(230, 60);
        link(panel, l, 0, CableType.UNDERGROUND);

        SimulationResult r = solve();
        assertFalse(l.burnt());
        assertEquals(NodeStatus.BROWNOUT, r.node(l.id()).status);
    }

    @Test
    void transformerPrimaryOvervoltageBurnsTransformer() {
        Node gen = gen(230, 50_000);
        Node t1 = transformer(120, 7200); // mistapped: expects 120V, gets 230V
        Node pole = add(Node.pole(key(5)));
        link(gen, t1);
        link(t1, pole);

        SimulationResult r = solve();
        assertTrue(t1.burnt());
        assertEquals(NodeStatus.UNPOWERED, r.node(pole.id()).status);
    }

    @Test
    void wrongStepDownTapGivesLowVoltageBrownout() {
        Node panel = standardFeed(120, 120, 15);
        // re-tap the step-down to expect 14.4kV: output halves to 60V
        Node t2 = g.nodes().stream().filter(n -> n.type() == NodeType.TRANSFORMER
                && n.transformer().secondaryVoltage() == 120).findFirst().orElseThrow();
        t2.transformer().setPrimaryVoltage(14400);
        Node l = lamp(120, 60);
        link(panel, l, 0, CableType.UNDERGROUND);

        SimulationResult r = solve();
        assertFalse(l.burnt());
        assertEquals(60, r.node(l.id()).voltage, 0.5);
        assertEquals(NodeStatus.BROWNOUT, r.node(l.id()).status);
    }

    @Test
    void overloadedBreakerTripsThermally() {
        Node panel = standardFeed(120, 120, 15);
        for (int i = 0; i < 40; i++) link(panel, lamp(120, 60), 0, CableType.UNDERGROUND); // ~20A
        BreakerSlot b = panel.panel().circuit(0);

        SimulationResult first = solve();
        assertEquals(BreakerState.ON, b.state(), "1.33x overload should not trip instantly");
        assertEquals(20, first.node(panel.id()).circuit(0).amps, 0.5);

        boolean tripped = false;
        for (int i = 0; i < 120 && !tripped; i++) {
            SimulationResult r = solve();
            tripped = r.events().stream().anyMatch(e -> e.type() == SimEvent.Type.TRIP && e.circuit() == 0);
        }
        assertTrue(tripped);
        assertEquals(BreakerState.TRIPPED, b.state());
        assertEquals(NodeStatus.TRIPPED, solve().node(panel.id()).circuit(0).status);
    }

    @Test
    void massiveOverloadTripsInstantly() {
        Node panel = standardFeed(120, 120, 15);
        link(panel, lamp(120, 10_000), 0, CableType.UNDERGROUND); // ~83A on 15A
        SimulationResult r = sim.solve(g, avail, 0);
        assertEquals(BreakerState.TRIPPED, panel.panel().circuit(0).state());
        assertTrue(r.events().stream().anyMatch(e -> e.type() == SimEvent.Type.TRIP));
    }

    @Test
    void mainBreakerTripsWhenCircuitsSumTooHigh() {
        Node panel = standardFeed(120, 120, 50, 50, 50);
        panel.panel().setMain(new BreakerSlot(100));
        for (int c = 0; c < 3; c++) link(panel, lamp(120, 5400), c, CableType.UNDERGROUND); // 45A each
        boolean tripped = false;
        for (int i = 0; i < 200 && !tripped; i++) {
            tripped = solve().events().stream().anyMatch(e -> e.circuit() == SimEvent.MAIN);
        }
        assertTrue(tripped);
        assertEquals(BreakerState.TRIPPED, panel.panel().main().state());
    }

    @Test
    void insufficientSupplyCausesBrownoutNotDamage() {
        Node panel = standardFeed(120, 120, 15);
        avail.replaceAll((id, w) -> 30.0); // 30W available, 60W lamp
        Node l = lamp(120, 60);
        link(panel, l, 0, CableType.UNDERGROUND);

        SimulationResult r = solve();
        assertFalse(l.burnt());
        assertEquals(NodeStatus.BROWNOUT, r.node(l.id()).status);
        assertTrue(r.node(l.id()).voltage < 120 * cfg.brownoutThreshold);
    }

    @Test
    void transmissionVoltageReducesLineLoss() {
        double lossHigh = longLineLoss(7200);
        setUp();
        double lossLow = longLineLoss(230);
        assertTrue(lossLow > lossHigh * 100, "low=" + lossLow + " high=" + lossHigh);
    }

    private double longLineLoss(double lineVolts) {
        Node gen = gen(230, 100_000);
        Node t1 = transformer(230, lineVolts);
        Node p1 = add(Node.pole(key(200)));
        Node p2 = add(Node.pole(key(5)));
        Node t2 = transformer(lineVolts, 120);
        t2.transformer().setKvaRating(100);
        Node panel = panel(120, 200, 50);
        link(gen, t1);
        link(t1, p1);
        Link longLink = link(p1, p2);
        link(p2, t2);
        link(t2, panel);
        link(panel, lamp(120, 4000), 0, CableType.UNDERGROUND);
        SimulationResult r = solve();
        assertEquals(NodeStatus.POWERED, r.node(panel.id()).status);
        return r.link(longLink.id()).lossWatts;
    }

    @Test
    void transformerLoopIsAFault() {
        Node gen = gen(230, 10_000);
        Node p1 = add(Node.pole(key(5)));
        Node t1 = transformer(230, 7200);
        Node p2 = add(Node.pole(key(5)));
        Node t2 = transformer(7200, 230);
        link(gen, p1);
        link(p1, t1);
        link(t1, p2);
        link(p2, t2);
        link(t2, p1);

        SimulationResult r = solve();
        assertEquals(NodeStatus.LOOP_FAULT, r.node(p1.id()).status);
        assertEquals(NodeStatus.LOOP_FAULT, r.node(p2.id()).status);
        assertEquals(0, burnEvents(r));
    }

    @Test
    void panelNeedsAServiceTransformer() {
        Node gen = gen(120, 10_000);
        Node pole = add(Node.pole(key(5)));
        Node panel = panel(120, 100, 15);
        Node l = lamp(120, 60);
        link(gen, pole);
        link(pole, panel);
        link(panel, l, 0, CableType.UNDERGROUND);

        SimulationResult r = solve();
        assertEquals(NodeStatus.NO_SERVICE_TRANSFORMER, r.node(panel.id()).status);
        assertEquals(NodeStatus.UNPOWERED, r.node(l.id()).status);
    }

    @Test
    void switchControlsLoadAndIsOptional() {
        Node panel = standardFeed(120, 120, 15, 15);
        Node s = sw(120, false);
        Node switched = lamp(120, 60);
        Node direct = lamp(120, 60);
        link(panel, s, 0, CableType.UNDERGROUND);
        link(s, switched);
        link(panel, direct, 1, CableType.UNDERGROUND);

        SimulationResult r = solve();
        assertEquals(NodeStatus.OFF, r.node(switched.id()).status);
        assertEquals(NodeStatus.POWERED, r.node(direct.id()).status);
        assertEquals(0, r.node(panel.id()).circuit(0).amps, 1e-9);

        s.setSwitchOn(true);
        r = solve();
        assertEquals(NodeStatus.POWERED, r.node(switched.id()).status);
        assertEquals(0.5, r.node(panel.id()).circuit(0).amps, 0.01);
    }

    @Test
    void backFeedingAHigherVoltageBurnsLowerGenerator() {
        Node g230 = gen(230, 1000);
        Node g120 = gen(120, 1000);
        Node pole = add(Node.pole(key(5)));
        link(g230, pole);
        link(g120, pole);
        solve();
        assertTrue(g120.burnt());
        assertFalse(g230.burnt());
    }

    @Test
    void sustainedTransformerOverloadOverheats() {
        Node panel = standardFeed(120, 120, 50, 50, 50, 50);
        panel.panel().setMain(new BreakerSlot(400));
        for (int c = 0; c < 4; c++) for (int i = 0; i < 2; i++) link(panel, lamp(120, 2500), c, CableType.UNDERGROUND);
        // 20 kW on each circuit pair -> ~20kW total... push past 25 kVA with more lamps on extra circuits
        for (int c = 4; c < 8; c++) {
            panel.panel().setCircuit(c, new BreakerSlot(50));
            link(panel, lamp(120, 2500), c, CableType.UNDERGROUND);
        }
        boolean overheated = false;
        for (int i = 0; i < 600 && !overheated; i++) {
            overheated = solve().events().stream().anyMatch(e -> e.type() == SimEvent.Type.OVERHEAT);
        }
        assertTrue(overheated);
    }

    @Test
    void burntPoleOpensTheLine() {
        Node panel = standardFeed(120, 120, 15);
        Node l = lamp(120, 60);
        link(panel, l, 0, CableType.UNDERGROUND);
        Node pole = g.nodes().stream().filter(n -> n.type() == NodeType.POLE).findFirst().orElseThrow();
        pole.setBurnt(true);
        assertEquals(NodeStatus.UNPOWERED, solve().node(l.id()).status);
    }

    @Test
    void transmissionChainPowersANeighbourhood() {
        // plant: gen -> 230V/138kV step-up -> HV line -> tower -> HV line -> substation 138kV/7.2kV
        // neighbourhood: overhead distribution -> pole transformer 7.2kV/120V -> panel -> lamp
        Node gen = gen(230, 100_000);
        Node plant = add(Node.transformer(key(5), 230, 138_000, 500));
        Node tower1 = add(Node.pole(key(60)));
        Node tower2 = add(Node.pole(key(60)));
        Node sub = add(Node.transformer(key(5), 138_000, 7200, 500));
        Node pole = add(Node.pole(key(30)));
        Node step = transformer(7200, 120);
        Node panel = panel(120, 100, 15);
        Node l = lamp(120, 60);
        link(gen, plant);
        Link hv1 = link(plant, tower1, -1, CableType.HIGH_VOLTAGE);
        link(tower1, tower2, -1, CableType.HIGH_VOLTAGE);
        link(tower2, sub, -1, CableType.HIGH_VOLTAGE);
        link(sub, pole);
        link(pole, step);
        link(step, panel);
        link(panel, l, 0, CableType.UNDERGROUND);

        SimulationResult r = solve();
        assertEquals(NodeStatus.POWERED, r.node(l.id()).status);
        assertEquals(120, r.node(l.id()).voltage, 1.0);
        assertEquals(138_000, r.link(hv1.id()).voltage, 1.0);
        assertTrue(r.events().stream().noneMatch(e -> e.type() == SimEvent.Type.LINE_FAULT));
    }

    @Test
    void transmissionVoltageOnDistributionCableFlashesOver() {
        Node gen = gen(230, 100_000);
        Node plant = add(Node.transformer(key(5), 230, 138_000, 500));
        Node pole = add(Node.pole(key(20)));
        Link bad = link(plant, pole, -1, CableType.OVERHEAD); // rated 14.4kV, carries 138kV
        link(gen, plant);

        SimulationResult r = solve();
        SimEvent fault = r.events().stream().filter(e -> e.type() == SimEvent.Type.LINE_FAULT)
                .findFirst().orElseThrow();
        assertEquals(bad.id(), fault.link());
        assertEquals(138_000, fault.value(), 1.0);
    }

    @Test
    void distributionVoltageIsFineOnEveryCable() {
        Node gen = gen(230, 10_000);
        Node t = transformer(230, 14_400);
        Node p1 = add(Node.pole(key(10)));
        Node p2 = add(Node.pole(key(10)));
        Node p3 = add(Node.pole(key(10)));
        link(gen, t);
        link(t, p1, -1, CableType.OVERHEAD);
        link(p1, p2, -1, CableType.UNDERGROUND);
        link(p2, p3, -1, CableType.HIGH_VOLTAGE);
        assertTrue(solve().events().stream().noneMatch(e -> e.type() == SimEvent.Type.LINE_FAULT));
    }

    // ---- backup power ------------------------------------------------------------------

    /** Utility feed into a transfer switch: gen -> 230/7200 -> pole -> 7200/120 -> ATS. */
    private Node utilityInto(Node ats, double watts) {
        Node gen = gen(230, watts);
        Node t1 = transformer(230, 7200);
        Node pole = add(Node.pole(key(10)));
        Node t2 = transformer(7200, 120);
        link(gen, t1);
        link(t1, pole);
        link(pole, t2);
        link(t2, ats);
        return gen;
    }

    @Test
    void transferSwitchStartsGeneratorAndTransfersOnOutage() {
        Node ats = add(Node.transferSwitch(key(2), 240));
        Node utility = utilityInto(ats, 50_000);
        Node backup = add(Node.generator(key(3), "gas", 120));
        avail.put(backup.id(), 0.0); // engine not running yet
        link(backup, ats);
        Node panel = panel(120, 100, 15);
        link(ats, panel);
        Node l = lamp(120, 60);
        link(panel, l, 0, CableType.UNDERGROUND);

        SimulationResult r = solve();
        assertEquals(NodeStatus.POWERED, r.node(l.id()).status, "on utility power");
        assertFalse(ats.onBackup());
        assertTrue(r.startRequests().isEmpty());

        avail.put(utility.id(), 0.0); // utility outage
        r = solve();
        assertEquals(NodeStatus.UNPOWERED, r.node(l.id()).status);
        assertTrue(r.startRequests().contains(backup.id()), "asks the generator to start");
        assertFalse(ats.onBackup(), "waits for the generator to come up");

        avail.put(backup.id(), 8000.0); // generator running
        r = solve();
        assertTrue(ats.onBackup());
        assertTrue(r.resolveSoon());
        assertTrue(r.events().stream().anyMatch(e -> e.type() == SimEvent.Type.TRANSFER && e.value() == 1));
        r = solve();
        assertEquals(NodeStatus.POWERED, r.node(l.id()).status, "on generator power");
        assertEquals(120, r.node(l.id()).voltage, 0.5);
        assertTrue(r.node(backup.id()).deliveredWatts > 50);

        avail.put(utility.id(), 50_000.0); // utility restored
        r = solve();
        assertFalse(ats.onBackup(), "returns to main");
        assertTrue(r.startRequests().isEmpty(), "generator may stop");
        r = solve();
        assertEquals(NodeStatus.POWERED, r.node(l.id()).status);
        assertEquals(0, r.node(backup.id()).deliveredWatts, 1e-9);
    }

    @Test
    void transferSwitchPassesSurgeAndBurnsOnOvervoltage() {
        Node ats = add(Node.transferSwitch(key(2), 240));
        Node gen = gen(230, 10_000);
        Node t = transformer(230, 7200); // mistake: 7.2kV straight into the switch
        link(gen, t);
        link(t, ats);
        solve();
        assertTrue(ats.burnt());
    }

    private Node battery(double volts, double kwh) {
        Node b = add(Node.generator(key(3), "battery", volts));
        b.generator().setStoredKwh(kwh);
        avail.put(b.id(), kwh > 0 ? cfg.batteryRateWatts(1) : 0.0);
        return b;
    }

    @Test
    void batteryCoversShortfallThenChargesFromSurplus() {
        Node solar = gen(230, 100); // only 100W of sun
        Node bat = battery(230, 10);
        Node pole = add(Node.pole(key(5)));
        Node t = transformer(230, 120);
        Node panel = panel(120, 100, 15);
        link(solar, pole);
        link(bat, pole);
        link(pole, t);
        link(t, panel);
        Node[] lamps = new Node[4];
        for (int i = 0; i < 4; i++) {
            lamps[i] = lamp(120, 60);
            link(panel, lamps[i], 0, CableType.UNDERGROUND);
        }

        SimulationResult r = sim.solve(g, avail, 60);
        for (Node l : lamps) assertEquals(NodeStatus.POWERED, r.node(l.id()).status, "battery fills the gap");
        assertTrue(r.node(bat.id()).deliveredWatts > 100, "discharging");
        assertEquals(100, r.node(solar.id()).deliveredWatts, 1e-6, "solar used first, fully");
        assertTrue(bat.generator().storedKwh() < 10);

        // Lights off: the sun's 100W now charges the battery.
        for (Link lk : g.downstreamOf(panel.id())) g.removeLink(lk.id());
        double before = bat.generator().storedKwh();
        r = sim.solve(g, avail, 60);
        assertTrue(r.node(bat.id()).deliveredWatts < 0, "charging");
        assertTrue(bat.generator().storedKwh() > before);
    }

    @Test
    void emptyBatteryCannotDischargeAndChargeModeHoldsReserve() {
        Node solar = gen(230, 50);
        Node bat = battery(230, 5);
        bat.generator().setMode(GeneratorState.CHARGE);
        avail.put(bat.id(), 0.0); // CHARGE mode never discharges
        Node pole = add(Node.pole(key(5)));
        Node t = transformer(230, 120);
        Node panel = panel(120, 100, 15);
        link(solar, pole);
        link(bat, pole);
        link(pole, t);
        link(t, panel);
        for (int i = 0; i < 4; i++) link(panel, lamp(120, 60), 0, CableType.UNDERGROUND);
        SimulationResult r = solve();
        assertEquals(0, r.node(bat.id()).deliveredWatts, 1e-9);
        assertEquals(5, bat.generator().storedKwh(), 1e-9, "reserve held");
    }

    @Test
    void batteryIsAnInstantBackupOnATransferSwitch() {
        Node ats = add(Node.transferSwitch(key(2), 240));
        Node utility = utilityInto(ats, 50_000);
        Node bat = battery(120, 20);
        link(bat, ats);
        Node panel = panel(120, 100, 15);
        link(ats, panel);
        Node l = lamp(120, 60);
        link(panel, l, 0, CableType.UNDERGROUND);
        solve();
        avail.put(utility.id(), 0.0);
        SimulationResult r = solve();
        assertTrue(ats.onBackup(), "battery is live, so the switch transfers at once");
        r = solve();
        assertEquals(NodeStatus.POWERED, r.node(l.id()).status);
    }

    @Test
    void fuelGeneratorNeedsRunningEngineAndFuel() {
        var gas = gasType();
        Node n = Node.generator(key(1), "gas", 120);
        assertEquals(0, gas.outputWatts(null, n), 1e-9);
        n.generator().setRunning(true);
        assertEquals(0, gas.outputWatts(null, n), 1e-9, "no fuel");
        n.generator().setFuel(2);
        assertEquals(8000, gas.outputWatts(null, n), 1e-9);
        assertEquals(1.0, gas.burn(1, 8000, 15 * 60), 1e-9, "one 2 kWh can per 15 min at 8 kW");
        assertEquals(0.3, gas.burn(1, 0, 15 * 60), 1e-9, "idle burn");
    }

    private static dev.mclectric.core.generation.FuelGenerator gasType() {
        return new dev.mclectric.core.generation.FuelGenerator("gas", "Gas Generator", 2.0,
                new dev.mclectric.core.generation.FuelGenerator.TierSpec[] {
                        new dev.mclectric.core.generation.FuelGenerator.TierSpec(8_000, 8, 3),
                        new dev.mclectric.core.generation.FuelGenerator.TierSpec(60_000, 64, 10),
                        new dev.mclectric.core.generation.FuelGenerator.TierSpec(250_000, 256, 20)}, 0.3);
    }

    @Test
    void tiersScaleOutputAndFuelUse() {
        var gas = gasType();
        Node t3 = Node.generator(key(1), "gas", 230);
        t3.generator().setTier(3);
        t3.generator().setRunning(true);
        t3.generator().setFuel(10);
        assertEquals(250_000, gas.outputWatts(null, t3), 1e-9);
        assertTrue(gas.burn(3, 250_000, 60) > gas.burn(1, 8_000, 60) * 20, "big engines drink more");

        var solar = new dev.mclectric.core.generation.SolarGenerator(400, 0.3, 0.15);
        assertEquals(1_600, solar.ratedWatts(3), 1e-9, "each tier doubles");
        var wind = new dev.mclectric.core.generation.WindGenerator(2500, 3, 12, 25);
        assertEquals(5_000, wind.ratedWatts(2), 1e-9);
        assertEquals(54, cfg.batteryCapacityKwh(3), 1e-9);

        Node legacyCoal = Node.generator(key(1), "coal", 230);
        assertEquals(2, legacyCoal.generator().tier(), "old coal plants load as Tier 2");
        assertEquals(1, Node.generator(key(1), "gas", 120).generator().tier());
    }

    @Test
    void meritOrderUsesRenewablesBeforeFuel() {
        // Two plants on one bus: 5 kW of sun and a running 8 kW gas generator, 3 kW of load.
        Node solar = gen(230, 5000);
        Node gas = add(Node.generator(key(3), "gas", 230));
        avail.put(gas.id(), 8000.0);
        Node pole = add(Node.pole(key(5)));
        Node t = transformer(230, 120);
        Node panel = panel(120, 100, 30);
        link(solar, pole);
        link(gas, pole);
        link(pole, t);
        link(t, panel);
        link(panel, lamp(120, 3000), 0, CableType.UNDERGROUND);

        SimulationResult r = solve();
        assertTrue(r.node(solar.id()).deliveredWatts > 2900, "solar carries the load");
        assertEquals(0, r.node(gas.id()).deliveredWatts, 1e-6, "gas idles while the sun covers it");

        avail.put(solar.id(), 1000.0); // clouds: solar can only give 1 kW
        r = solve();
        assertEquals(1000, r.node(solar.id()).deliveredWatts, 1e-6, "all the solar is used");
        assertTrue(r.node(gas.id()).deliveredWatts > 1900, "gas makes up the rest");
    }

    @Test
    void chargerKeepsBackupBatteryFullAndBatteryTakesOverInOutage() {
        Node ats = add(Node.transferSwitch(key(2), 240));
        Node utility = utilityInto(ats, 50_000);
        Node t2 = g.nodes().stream().filter(n -> n.type() == NodeType.TRANSFORMER
                && n.transformer().secondaryVoltage() == 120).findFirst().orElseThrow();
        Node charger = add(Node.charger(key(2), 240));
        link(t2, charger);
        Node bat = battery(120, 5);
        link(charger, bat);
        link(bat, ats);
        Node panel = panel(120, 100, 15);
        link(ats, panel);
        Node l = lamp(120, 60);
        link(panel, l, 0, CableType.UNDERGROUND);

        double before = bat.generator().storedKwh();
        SimulationResult r = sim.solve(g, avail, 60);
        assertFalse(ats.onBackup(), "utility is up");
        assertEquals(NodeStatus.POWERED, r.node(l.id()).status);
        assertTrue(r.node(bat.id()).deliveredWatts < 0, "charger charges the battery from the utility");
        assertTrue(bat.generator().storedKwh() > before);

        avail.put(utility.id(), 0.0); // outage: charger goes dead, battery is live on the backup input
        r = solve();
        assertTrue(ats.onBackup(), "transfers to the battery at once");
        r = solve();
        assertEquals(NodeStatus.POWERED, r.node(l.id()).status);
        assertTrue(r.node(bat.id()).deliveredWatts > 50, "battery powers the house");
    }

    @Test
    void chargerOnlyFeedsBatteries() {
        Node charger = add(Node.charger(key(2), 240));
        Node solarGen = gen(230, 100);
        assertNotNull(LinkRules.validate(g, charger, solarGen, -1));
        assertNotNull(LinkRules.validate(g, charger, panel(120, 100, 15), -1));
    }

    @Test
    void generatorsExportOnlyThroughAStation() {
        Node a = gen(230, 4000);
        Node b = add(Node.generator(key(3), "gas", 230));
        avail.put(b.id(), 8000.0);
        Node pole = add(Node.pole(key(5)));
        Node t = transformer(230, 7200);
        assertNotNull(LinkRules.validate(g, a, pole, -1), "no generator straight onto a pole");
        assertNotNull(LinkRules.validate(g, a, t, -1), "no generator straight into a transformer");

        Node station = add(Node.station(key(2)));
        assertNull(LinkRules.validate(g, a, station, -1));
        g.addLink(Link.create(a, station, -1, CableType.OVERHEAD));
        g.addLink(Link.create(b, station, -1, CableType.OVERHEAD));
        assertNull(LinkRules.validate(g, station, t, -1), "the station exports to the grid");
        g.addLink(Link.create(station, t, -1, CableType.OVERHEAD));
        Node t2 = transformer(7200, 120);
        g.addLink(Link.create(t, pole, -1, CableType.OVERHEAD));
        g.addLink(Link.create(pole, t2, -1, CableType.OVERHEAD));
        Node panel = panel(120, 100, 50);
        g.addLink(Link.create(t2, panel, -1, CableType.OVERHEAD));
        Node l = lamp(120, 5000);
        g.addLink(Link.create(panel, l, 0, CableType.UNDERGROUND));

        SimulationResult r = solve();
        assertEquals(NodeStatus.POWERED, r.node(station.id()).status);
        assertEquals(NodeStatus.POWERED, r.node(l.id()).status);
        assertEquals(4000, r.node(a.id()).deliveredWatts, 1e-6, "the station pools both generators");
        assertTrue(r.node(b.id()).deliveredWatts > 500, "gas covers the rest");

        // A station on a transfer switch is a backup source.
        Node ats = add(Node.transferSwitch(key(2), 240));
        assertEquals(NodeType.INPUT_BACKUP, LinkRules.transferInputFor(station));
        assertNull(LinkRules.validate(g, station, ats, -1));
    }

    @Test
    void circuitNicknamesAreCleanedAndUsedInTripMessages() {
        Node panel = standardFeed(120, 120, 15, 15);
        PanelState ps = panel.panel();
        assertEquals("Circuit 1", ps.circuitName(0));
        assertEquals("Basement", ps.setLabel(0, "  Basement  "));
        assertEquals("Circuit 1 | Basement", ps.circuitName(0));
        assertNull(ps.setLabel(1, "   "), "blank clears");
        assertEquals("Circuit 2", ps.circuitName(1));
        assertEquals("Garage", ps.setLabel(1, "§cGar§lage"), "formatting codes stripped");
        assertEquals(PanelState.MAX_LABEL, ps.setLabel(1, "x".repeat(60)).length(), "capped");
        ps.setLabel(1, null);

        // Swapping the breaker keeps the circuit's name.
        ps.setCircuit(0, null);
        ps.setCircuit(0, new BreakerSlot(15));
        assertEquals("Circuit 1 | Basement", ps.circuitName(0));

        link(panel, lamp(120, 10_000), 0, CableType.UNDERGROUND); // ~83A on 15A: instant trip
        SimulationResult r = sim.solve(g, avail, 0);
        SimEvent trip = r.events().stream().filter(e -> e.type() == SimEvent.Type.TRIP).findFirst().orElseThrow();
        assertTrue(trip.reason().startsWith("Circuit 1 | Basement tripped"), trip.reason());
    }

    @Test
    void linkRulesEnforceHierarchy() {
        Node gen = gen(230, 1000);
        Node panel = panel(120, 100, 15);
        Node l = lamp(120, 60);
        Node s = sw(120, true);
        assertNotNull(LinkRules.validate(g, gen, panel, -1), "generator cannot feed a panel directly");
        assertNotNull(LinkRules.validate(g, gen, l, -1));
        assertNotNull(LinkRules.validate(g, l, s, -1), "light cannot feed a switch");
        assertNotNull(LinkRules.validate(g, panel, l, 5), "slot without breaker");
        assertNull(LinkRules.validate(g, panel, s, 0));
        g.addLink(Link.create(panel, s, 0, CableType.UNDERGROUND));
        Node panel2 = panel(120, 100, 15);
        assertNotNull(LinkRules.validate(g, panel2, s, 0), "switch already fed");
    }
}
