package dev.mclectric.core;

import dev.mclectric.core.generation.BatteryStorage;
import dev.mclectric.core.generation.FuelGenerator;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Steady-state electrical solver.
 *
 * <h2>Model</h2>
 * <ol>
 *   <li><b>Buses.</b> Generators, poles, transformer terminals and panel inputs joined by cables form
 *       electrically common "buses" (union-find). A transformer has two terminals (primary, secondary)
 *       on two different buses. Burnt poles are open circuits.</li>
 *   <li><b>Bus DAG.</b> Each healthy transformer is an edge primary-bus -> secondary-bus. Buses in or
 *       downstream of a cycle are shut down ({@link NodeStatus#LOOP_FAULT}).</li>
 *   <li><b>Voltage pass</b> (topological). Bus voltage = max(output voltage of producing generators,
 *       parent voltage x transformer ratio). A transformer whose primary sees more than its rating
 *       (plus tolerance) burns out. Generators back-fed with a higher voltage burn out.</li>
 *   <li><b>Panels and circuits.</b> Overvoltage at a panel burns the panel, its breakers and every
 *       lower-rated device reachable through closed breakers/switches. Otherwise lights draw
 *       {@code P = Prated (V/Vrated)^2}; circuit amps = W / V; breakers trip thermally
 *       ({@code heat += dt (r^2-1)/k}) or instantly at {@code r >= instantMultiple}.</li>
 *   <li><b>Demand pass</b> (reverse topological). Panel demand + transformer pass-through (/efficiency)
 *       + I^2R cable losses along a BFS spanning tree of each bus. Transformers overheat when kVA
 *       exceeds rating for long enough.</li>
 *   <li><b>Islands.</b> Per connected island, if demand exceeds supply all voltages sag by
 *       supply/demand; loads under the brownout threshold stop working (no damage). Demand is
 *       computed for loads that <em>try</em> to draw, so the brownout is stable rather than flickering.</li>
 * </ol>
 *
 * The solver mutates component state (burnt flags, breaker state/heat, transformer heat) and
 * reports what happened as {@link SimEvent}s. Main thread only.
 */
public final class Simulator {

    private final ElectricalConfig cfg;

    public Simulator(ElectricalConfig cfg) {
        this.cfg = cfg;
    }

    /**
     * @param graph     the world's grid
     * @param available watts each generator could produce right now (missing = 0)
     * @param dt        seconds since the previous solve (for thermal accumulation); 0 for an instant re-solve
     */
    public SimulationResult solve(GridGraph graph, Map<UUID, Double> available, double dt) {
        return new Solve(graph, available, Math.max(0, dt)).run();
    }

    // =====================================================================================

    private static final class Bus {
        final int index;
        final List<Node> gens = new ArrayList<>();
        final List<Node> poles = new ArrayList<>();
        final List<Node> panels = new ArrayList<>();
        /**
         * Coupling devices fed from this bus (loads of this bus): transformers by their primary, and
         * transfer switches by whichever input they are currently connected to.
         */
        final List<Node> trIn = new ArrayList<>();
        /** Coupling devices whose output is this bus (sources of this bus). */
        final List<Node> trOut = new ArrayList<>();
        final List<Link> links = new ArrayList<>();
        final List<Edge> children = new ArrayList<>();
        final List<Edge> parents = new ArrayList<>();
        boolean loop;
        boolean selfLoop;
        double voltage;
        double demand;
        int island = -1;
        final Map<UUID, Double> panelDemand = new HashMap<>();
        final Map<UUID, Double> trInput = new HashMap<>();

        Bus(int index) { this.index = index; }
    }

    /** A coupling device (transformer or transfer switch) and the bus on its other side. */
    private record Edge(Node transformer, Bus bus) { }

    /**
     * Energy balance of one electrically connected island. Batteries are dispatched last: they
     * discharge only to cover what primary generation can't, and charge from what it has spare.
     */
    private static final class Island {
        /** Available renewable (solar, wind, ...) and fuel-burning generation, W. */
        double renew;
        double fuel;
        double dischargeCap;
        double chargeCap;
        double demand;
        double sag = 1;
        double renewUtil;
        double fuelUtil;
        double dischargeFrac;
        double chargeFrac;

        /**
         * Merit order: renewables first (free), then fuel generators, then batteries. Spare
         * generation (renewables first) charges the batteries.
         */
        void dispatch() {
            double need = demand;
            double r = Math.min(need, renew);
            need -= r;
            double f = Math.min(need, fuel);
            need -= f;
            double d = Math.min(need, dischargeCap);
            need -= d;

            double spareRenew = renew - r, spareFuel = fuel - f;
            double charge = d > 0 ? 0 : Math.min(chargeCap, spareRenew + spareFuel);
            double fromRenew = Math.min(charge, spareRenew);
            double fromFuel = charge - fromRenew;

            renewUtil = renew > 0 ? (r + fromRenew) / renew : 0;
            fuelUtil = fuel > 0 ? (f + fromFuel) / fuel : 0;
            dischargeFrac = dischargeCap > 0 ? d / dischargeCap : 0;
            chargeFrac = chargeCap > 0 ? charge / chargeCap : 0;
            sag = need <= demand * 1e-6 || demand <= 0 ? 1 : (demand - need) / demand;
        }

        double supply() { return renew + fuel + dischargeCap; }
    }

    private record LitLight(Node light, double voltage, double watts) { }

    /** Tentative load of one circuit; committed only if its breaker holds. */
    private static final class CircuitLoad {
        double watts;
        final List<LitLight> lights = new ArrayList<>();
        final List<Node> switches = new ArrayList<>();
        final Map<UUID, LinkReport> links = new HashMap<>();
    }

    private final class Solve {
        final GridGraph g;
        final Map<UUID, Double> avail;
        final double dt;
        final double tol = cfg.overvoltageTolerance;

        final Map<UUID, NodeReport> nodeReports = new HashMap<>();
        final Map<UUID, LinkReport> linkReports = new HashMap<>();
        final List<SimEvent> events = new ArrayList<>();

        final Map<UUID, Integer> termIn = new HashMap<>();
        final Map<UUID, Integer> termOut = new HashMap<>();
        /** Transfer switches only: the backup (generator) input terminal. termIn is the main input. */
        final Map<UUID, Integer> termBackup = new HashMap<>();
        final java.util.Set<UUID> startRequests = new java.util.HashSet<>();
        boolean resolveSoon;
        int[] parent;
        final Map<Integer, Bus> busByRoot = new LinkedHashMap<>();
        final List<Bus> topo = new ArrayList<>();
        final List<LitLight> pendingLights = new ArrayList<>();
        final List<Node> pendingSwitches = new ArrayList<>();

        double totalSupply;
        double totalDemand;

        Solve(GridGraph g, Map<UUID, Double> avail, double dt) {
            this.g = g;
            this.avail = avail == null ? Map.of() : avail;
            this.dt = dt;
        }

        SimulationResult run() {
            for (Node n : g.nodes()) nodeReports.put(n.id(), new NodeReport());
            buildBuses();
            buildDag();
            voltagePass();
            transferSwitches();
            for (Bus b : busByRoot.values()) panelPass(b);
            demandPass();
            islandsAndFinalize();
            for (Node n : g.nodes()) if (n.burnt()) nodeReports.get(n.id()).status = NodeStatus.BURNT;
            return new SimulationResult(nodeReports, linkReports, events, totalSupply, totalDemand,
                    startRequests, resolveSoon);
        }

        // ---- helpers -------------------------------------------------------------------

        NodeReport rep(Node n) { return nodeReports.get(n.id()); }

        double availableOf(Node gen) {
            if (gen.burnt()) return 0;
            Double w = avail.get(gen.id());
            return w == null ? 0 : Math.max(0, w);
        }

        boolean producing(Node gen) {
            return availableOf(gen) > 0 && gen.generator().outputVoltage() > 0;
        }

        boolean over(double volts, double rated) {
            return rated > 0 && volts > rated * (1 + tol);
        }

        void burn(Node n, double volts, String reason) {
            if (n.burnt()) return;
            n.setBurnt(true);
            events.add(new SimEvent(SimEvent.Type.BURN, n.id(), SimEvent.NONE, volts, reason));
        }

        void burnBreaker(Node panel, int circuit, BreakerSlot slot, double volts) {
            if (slot == null || slot.burnt()) return;
            slot.setBurnt(true);
            events.add(new SimEvent(SimEvent.Type.BURN, panel.id(), circuit, volts,
                    "Breaker destroyed by " + fmtV(volts) + " surge"));
        }

        double ohms(Link l) {
            ElectricalConfig.CableSpec spec = cfg.cable(l.cable());
            return spec == null ? 0 : spec.ohmsPerBlock() * l.length();
        }

        int find(int x) {
            while (parent[x] != x) {
                parent[x] = parent[parent[x]];
                x = parent[x];
            }
            return x;
        }

        void union(int a, int b) {
            int ra = find(a), rb = find(b);
            if (ra != rb) parent[ra] = rb;
        }

        Bus busOf(int terminal) { return busByRoot.get(find(terminal)); }
        Bus busIn(Node n) { return busOf(termIn.get(n.id())); }
        Bus busOut(Node n) { return busOf(termOut.get(n.id())); }
        Bus busBackup(Node ts) { return busOf(termBackup.get(ts.id())); }

        /** The bus a coupling device draws from: a transformer's primary, a transfer switch's selected input. */
        Bus busFeed(Node n) {
            return n.type() == NodeType.TRANSFER_SWITCH && n.onBackup() ? busBackup(n) : busIn(n);
        }

        boolean isCoupler(Node n) {
            return n.type() == NodeType.TRANSFORMER || n.type() == NodeType.TRANSFER_SWITCH
                    || n.type() == NodeType.CHARGER;
        }

        /** The terminal a link lands on at its downstream end. */
        int inTerminal(Node to, Link l) {
            if (to.type() == NodeType.TRANSFER_SWITCH && l.circuit() == NodeType.INPUT_BACKUP) {
                return termBackup.get(to.id());
            }
            return termIn.get(to.id());
        }

        boolean isOpen(Node n) { return (n.type() == NodeType.POLE || n.type() == NodeType.STATION) && n.burnt(); }

        boolean isBusLink(Node from, Node to) {
            return from.type().isBusMember() && from.type() != NodeType.PANEL && to.type().isBusMember();
        }

        // ---- 1. buses ------------------------------------------------------------------

        void buildBuses() {
            int next = 0;
            for (Node n : g.nodes()) {
                if (!n.type().isBusMember()) continue;
                if (n.type() == NodeType.TRANSFORMER || n.type() == NodeType.CHARGER) {
                    termIn.put(n.id(), next++);
                    termOut.put(n.id(), next++);
                } else if (n.type() == NodeType.TRANSFER_SWITCH) {
                    termIn.put(n.id(), next++);
                    termBackup.put(n.id(), next++);
                    termOut.put(n.id(), next++);
                } else {
                    termIn.put(n.id(), next);
                    termOut.put(n.id(), next);
                    next++;
                }
            }
            parent = new int[next];
            for (int i = 0; i < next; i++) parent[i] = i;

            List<Link> busLinks = new ArrayList<>();
            for (Link l : g.links()) {
                Node from = g.node(l.from()), to = g.node(l.to());
                if (from == null || to == null || !isBusLink(from, to)) continue;
                if (isOpen(from) || isOpen(to)) continue;
                union(termOut.get(from.id()), inTerminal(to, l));
                busLinks.add(l);
            }
            for (int t = 0; t < next; t++) {
                int root = find(t);
                busByRoot.computeIfAbsent(root, r -> new Bus(busByRoot.size()));
            }
            for (Node n : g.nodes()) {
                switch (n.type()) {
                    case GENERATOR -> busIn(n).gens.add(n);
                    case POLE, STATION -> busIn(n).poles.add(n);
                    case PANEL -> busIn(n).panels.add(n);
                    case TRANSFORMER, TRANSFER_SWITCH, CHARGER -> {
                        busFeed(n).trIn.add(n);
                        busOut(n).trOut.add(n);
                    }
                    default -> { }
                }
            }
            for (Link l : busLinks) busOut(g.node(l.from())).links.add(l);
        }

        // ---- 2. DAG + loop detection ---------------------------------------------------

        void buildDag() {
            for (Node t : g.nodes()) {
                if (!isCoupler(t) || t.burnt()) continue;
                Bus a = busFeed(t), b = busOut(t);
                if (a == b) {
                    a.selfLoop = true;
                    continue;
                }
                a.children.add(new Edge(t, b));
                b.parents.add(new Edge(t, a));
            }
            Map<Bus, Integer> indeg = new HashMap<>();
            Deque<Bus> queue = new ArrayDeque<>();
            for (Bus b : busByRoot.values()) {
                int d = b.parents.size() + (b.selfLoop ? 1 : 0);
                indeg.put(b, d);
                if (d == 0) queue.add(b);
            }
            while (!queue.isEmpty()) {
                Bus b = queue.poll();
                topo.add(b);
                for (Edge e : b.children) {
                    int d = indeg.merge(e.bus(), -1, Integer::sum);
                    if (d == 0) queue.add(e.bus());
                }
            }
            for (Bus b : busByRoot.values()) {
                if (indeg.get(b) > 0) {
                    b.loop = true;
                    topo.add(b); // keep every bus in the list; loop buses stay dead
                }
            }
        }

        // ---- 3. voltages ---------------------------------------------------------------

        void voltagePass() {
            for (Bus bus : topo) {
                if (bus.loop) {
                    bus.voltage = 0;
                    continue;
                }
                double v = 0;
                for (Node gen : bus.gens) if (producing(gen)) v = Math.max(v, gen.generator().outputVoltage());
                for (Edge e : bus.parents) {
                    Node t = e.transformer();
                    double vin = e.bus().voltage;
                    NodeReport tr = rep(t);
                    tr.voltage = vin;
                    if (t.burnt() || vin <= 0) continue;
                    if (t.type() == NodeType.TRANSFER_SWITCH) {
                        // A closed contactor: passes its selected input straight through.
                        if (over(vin, t.ratedVoltage())) {
                            burn(t, vin, fmtV(vin) + " into a " + fmtV(t.ratedVoltage()) + " transfer switch");
                            continue;
                        }
                        tr.secondaryVoltage = vin;
                        v = Math.max(v, vin);
                        continue;
                    }
                    if (t.type() == NodeType.CHARGER) {
                        // A charger accepts household voltage and outputs whatever its batteries need.
                        if (over(vin, t.ratedVoltage())) {
                            burn(t, vin, fmtV(vin) + " into a " + fmtV(t.ratedVoltage()) + " battery charger");
                            continue;
                        }
                        double vout = 0;
                        for (Node gen : bus.gens) {
                            if (BatteryStorage.is(gen) && !gen.burnt()) vout = Math.max(vout, gen.generator().outputVoltage());
                        }
                        if (vout <= 0) continue;
                        tr.secondaryVoltage = vout;
                        v = Math.max(v, vout);
                        continue;
                    }
                    TransformerState ts = t.transformer();
                    if (over(vin, ts.primaryVoltage())) {
                        burn(t, vin, fmtV(vin) + " into a " + fmtV(ts.primaryVoltage()) + " primary");
                        continue;
                    }
                    double vout = vin * ts.ratio();
                    tr.secondaryVoltage = vout;
                    v = Math.max(v, vout);
                }
                bus.voltage = v;
                for (Node gen : bus.gens) {
                    if (!gen.burnt() && over(v, gen.generator().outputVoltage())) {
                        burn(gen, v, "Back-fed " + fmtV(v) + " into a " + fmtV(gen.generator().outputVoltage()) + " generator");
                    }
                }
            }
        }

        // ---- 3b. automatic transfer switches ---------------------------------------------

        /**
         * Each transfer switch watches both inputs. Utility healthy: stay on (or return to) MAIN.
         * Utility lost: ask the generators on the backup input to start, and transfer to BACKUP as
         * soon as it is live. A change takes effect on the next solve ({@link #resolveSoon}).
         */
        void transferSwitches() {
            double healthy = cfg.brownoutThreshold * minDistributionVoltage();
            for (Node ts : g.nodes()) {
                if (ts.type() != NodeType.TRANSFER_SWITCH) continue;
                Bus main = busIn(ts), backup = busBackup(ts);
                double vm = main.loop ? 0 : main.voltage;
                double vb = backup.loop ? 0 : backup.voltage;
                NodeReport r = rep(ts);
                r.mainVoltage = vm;
                r.backupVoltage = vb;
                r.onBackup = ts.onBackup();
                if (ts.burnt() || main == backup) continue;

                boolean mainOk = vm >= healthy;
                if (!mainOk) for (Node gen : backup.gens) if (!gen.burnt()) startRequests.add(gen.id());
                boolean want = mainOk ? false : (vb >= healthy || ts.onBackup());
                if (want != ts.onBackup()) {
                    ts.setOnBackup(want);
                    resolveSoon = true;
                    events.add(new SimEvent(SimEvent.Type.TRANSFER, ts.id(), SimEvent.NONE, want ? 1 : 0,
                            want ? "Utility power lost - transferred to backup power"
                                 : "Utility power restored - transferred back to main"));
                }
            }
        }

        double minDistributionVoltage() {
            double min = Double.MAX_VALUE;
            for (double v : cfg.distributionVoltages) min = Math.min(min, v);
            return min == Double.MAX_VALUE ? 120 : min;
        }

        // ---- 4. panels & circuits ------------------------------------------------------

        void panelPass(Bus bus) {
            for (Node panel : bus.panels) {
                NodeReport pr = rep(panel);
                PanelState ps = panel.panel();
                for (int i = 0; i < ps.slotCount(); i++) {
                    CircuitReport cr = new CircuitReport(i);
                    BreakerSlot s = ps.circuit(i);
                    cr.rating = s == null ? 0 : s.amps();
                    pr.circuits.add(cr);
                }
                if (bus.loop) {
                    pr.status = NodeStatus.LOOP_FAULT;
                    continue;
                }
                double v = bus.voltage;
                if (v <= 0) continue;
                pr.voltage = v;
                double demand = evaluatePanel(panel, bus, pr, v);
                bus.panelDemand.put(panel.id(), demand);
            }
        }

        double evaluatePanel(Node panel, Bus bus, NodeReport pr, double v) {
            PanelState ps = panel.panel();
            if (panel.burnt()) return 0;
            if (!bus.gens.isEmpty()) {
                pr.status = NodeStatus.NO_SERVICE_TRANSFORMER;
                return 0;
            }
            BreakerSlot main = ps.main();
            if (over(v, panel.ratedVoltage())) {
                // Surge: everything behind closed breakers sees the overvoltage before failing.
                boolean mainClosed = main != null && main.conducting();
                burn(panel, v, fmtV(v) + " into a " + fmtV(panel.ratedVoltage()) + " panel");
                for (int i = 0; i < ps.slotCount(); i++) {
                    BreakerSlot s = ps.circuit(i);
                    if (s == null) continue;
                    if (mainClosed && s.conducting()) surgeCircuit(panel, i, v);
                    burnBreaker(panel, i, s, v);
                    pr.circuits.get(i).status = NodeStatus.BURNT;
                }
                burnBreaker(panel, SimEvent.MAIN, main, v);
                return 0;
            }
            if (main == null) {
                pr.status = NodeStatus.NO_MAIN_BREAKER;
                return 0;
            }
            if (!main.conducting()) {
                NodeStatus st = main.burnt() ? NodeStatus.BURNT
                        : main.state() == BreakerState.TRIPPED ? NodeStatus.TRIPPED : NodeStatus.OFF;
                pr.status = st;
                for (int i = 0; i < ps.slotCount(); i++) {
                    if (ps.circuit(i) != null) {
                        pr.circuits.get(i).status = st;
                        markCircuit(panel, i, st);
                    }
                }
                return 0;
            }

            List<CircuitLoad> committed = new ArrayList<>();
            List<Integer> committedIdx = new ArrayList<>();
            double total = 0;
            for (int i = 0; i < ps.slotCount(); i++) {
                BreakerSlot s = ps.circuit(i);
                CircuitReport cr = pr.circuits.get(i);
                if (s == null) continue;
                if (s.burnt()) {
                    cr.status = NodeStatus.BURNT;
                    markCircuit(panel, i, NodeStatus.UNPOWERED);
                    continue;
                }
                if (s.state() != BreakerState.ON) {
                    cr.status = s.state() == BreakerState.TRIPPED ? NodeStatus.TRIPPED : NodeStatus.OFF;
                    markCircuit(panel, i, cr.status);
                    continue;
                }
                CircuitLoad load = evaluateCircuit(panel, i, v);
                double amps = load.watts / v;
                if (thermalTrip(s, amps)) {
                    s.setState(BreakerState.TRIPPED);
                    s.setHeat(0);
                    events.add(new SimEvent(SimEvent.Type.TRIP, panel.id(), i, amps,
                            String.format("%s tripped at %.1fA on a %dA breaker", ps.circuitName(i), amps, s.amps())));
                    cr.status = NodeStatus.TRIPPED;
                    markCircuit(panel, i, NodeStatus.TRIPPED);
                    continue;
                }
                cr.status = NodeStatus.POWERED;
                cr.voltage = v;
                cr.amps = amps;
                cr.watts = load.watts;
                total += load.watts;
                committed.add(load);
                committedIdx.add(i);
            }

            double mainAmps = total / v;
            if (thermalTrip(main, mainAmps)) {
                main.setState(BreakerState.TRIPPED);
                main.setHeat(0);
                events.add(new SimEvent(SimEvent.Type.TRIP, panel.id(), SimEvent.MAIN, mainAmps,
                        String.format("Main breaker tripped at %.1fA (%dA rating)", mainAmps, main.amps())));
                pr.status = NodeStatus.TRIPPED;
                for (int idx : committedIdx) {
                    CircuitReport cr = pr.circuits.get(idx);
                    cr.status = NodeStatus.TRIPPED;
                    cr.amps = 0;
                    cr.watts = 0;
                    markCircuit(panel, idx, NodeStatus.TRIPPED);
                }
                return 0;
            }
            for (CircuitLoad load : committed) {
                pendingLights.addAll(load.lights);
                pendingSwitches.addAll(load.switches);
                linkReports.putAll(load.links);
            }
            pr.status = NodeStatus.POWERED;
            pr.current = mainAmps;
            pr.watts = total;
            return total;
        }

        /** Updates breaker heat; returns true if it trips now. */
        boolean thermalTrip(BreakerSlot s, double amps) {
            if (s.amps() <= 0) return false;
            double r = amps / s.amps();
            if (r >= cfg.breakerInstantMultiple) return true;
            if (r > 1.0) {
                s.setHeat(s.heat() + dt * (r * r - 1) / cfg.breakerTripConstant);
            } else {
                s.setHeat(Math.max(0, s.heat() - dt / cfg.breakerCoolTime));
            }
            return s.heat() >= 1.0;
        }

        CircuitLoad evaluateCircuit(Node panel, int circuit, double v) {
            CircuitLoad load = new CircuitLoad();
            for (Link l : g.downstreamOf(panel.id())) {
                if (l.circuit() != circuit) continue;
                Node d = g.node(l.to());
                double p = 0;
                if (d.type() == NodeType.LIGHT) {
                    p = energizeLight(d, v, load);
                } else if (d.type() == NodeType.SWITCH) {
                    p = energizeSwitch(d, v, load);
                }
                load.watts += p + linkLoss(l, p, v, load);
            }
            return load;
        }

        double energizeSwitch(Node sw, double v, CircuitLoad load) {
            if (sw.burnt()) return 0;
            if (over(v, sw.ratedVoltage())) {
                burn(sw, v, fmtV(v) + " across a " + fmtV(sw.ratedVoltage()) + " switch");
                if (sw.switchOn()) surgeLights(sw, v);
                return 0;
            }
            load.switches.add(sw);
            if (!sw.switchOn()) {
                for (Link l2 : g.downstreamOf(sw.id())) {
                    Node light = g.node(l2.to());
                    if (!light.burnt()) rep(light).status = NodeStatus.OFF;
                }
                return 0;
            }
            double p = 0;
            for (Link l2 : g.downstreamOf(sw.id())) {
                Node light = g.node(l2.to());
                double pl = energizeLight(light, v, load);
                p += pl + linkLoss(l2, pl, v, load);
            }
            return p;
        }

        double energizeLight(Node light, double v, CircuitLoad load) {
            if (light.burnt()) return 0;
            if (over(v, light.ratedVoltage())) {
                burn(light, v, fmtV(v) + " into a " + fmtV(light.ratedVoltage()) + " lamp");
                return 0;
            }
            double rated = light.ratedVoltage() > 0 ? light.ratedVoltage() : v;
            double w = light.watts() * (v / rated) * (v / rated);
            load.lights.add(new LitLight(light, v, w));
            return w;
        }

        double linkLoss(Link l, double watts, double v, CircuitLoad load) {
            double i = v > 0 ? watts / v : 0;
            double loss = i * i * ohms(l);
            LinkReport r = new LinkReport();
            r.voltage = v;
            r.current = i;
            r.lossWatts = loss;
            load.links.put(l.id(), r);
            return loss;
        }

        /** Overvoltage reaching a circuit through closed breakers: burn every device it reaches. */
        void surgeCircuit(Node panel, int circuit, double v) {
            for (Link l : g.downstreamOf(panel.id())) {
                if (l.circuit() != circuit) continue;
                Node d = g.node(l.to());
                if (d.type() == NodeType.LIGHT) {
                    if (!d.burnt() && over(v, d.ratedVoltage())) burn(d, v, fmtV(v) + " surge into a lamp");
                } else if (d.type() == NodeType.SWITCH) {
                    boolean passes = d.switchOn() && !d.burnt();
                    if (!d.burnt() && over(v, d.ratedVoltage())) burn(d, v, fmtV(v) + " surge across a switch");
                    if (passes) surgeLights(d, v);
                }
            }
        }

        void surgeLights(Node sw, double v) {
            for (Link l2 : g.downstreamOf(sw.id())) {
                Node light = g.node(l2.to());
                if (!light.burnt() && over(v, light.ratedVoltage())) burn(light, v, fmtV(v) + " surge into a lamp");
            }
        }

        /** Sets a status on every (non-burnt) device of a de-energized circuit. */
        void markCircuit(Node panel, int circuit, NodeStatus status) {
            for (Link l : g.downstreamOf(panel.id())) {
                if (l.circuit() != circuit) continue;
                Node d = g.node(l.to());
                if (!d.burnt()) rep(d).status = status;
                if (d.type() == NodeType.SWITCH) {
                    for (Link l2 : g.downstreamOf(d.id())) {
                        Node light = g.node(l2.to());
                        if (!light.burnt()) rep(light).status = status;
                    }
                }
            }
        }

        // ---- 5. demand, losses, transformer loading --------------------------------------

        void demandPass() {
            for (int k = topo.size() - 1; k >= 0; k--) {
                Bus bus = topo.get(k);
                if (bus.loop || bus.voltage <= 0) continue;
                double v = bus.voltage;

                // Transformer pass-through loads hanging off this bus.
                for (Edge e : bus.children) {
                    Node t = e.transformer();
                    Bus child = e.bus();
                    if (t.burnt() || child.loop || child.voltage <= 0) continue;
                    int feeders = 0;
                    for (Edge pe : child.parents) {
                        if (!pe.transformer().burnt() && pe.bus().voltage > 0 && !pe.bus().loop) feeders++;
                    }
                    double share = child.demand / Math.max(1, feeders);
                    boolean transformer = t.type() == NodeType.TRANSFORMER;
                    double input = transformer ? share / cfg.transformerEfficiency : share;
                    bus.trInput.put(t.id(), input);
                    NodeReport tr = rep(t);
                    tr.watts = share;
                    tr.loadKva = share / 1000.0;
                    tr.current = input / v;
                    if (transformer) transformerHeat(t, tr.loadKva);
                }

                // Sinks on this bus: panels and transformer primaries.
                Map<UUID, Double> sinks = new HashMap<>();
                bus.panelDemand.forEach((id, w) -> { if (w > 0) sinks.put(id, w); });
                bus.trInput.forEach((id, w) -> { if (w > 0) sinks.merge(id, w, Double::sum); });

                double losses = busLosses(bus, sinks, v);
                double sum = 0;
                for (double w : sinks.values()) sum += w;
                bus.demand = sum + losses;
            }
        }

        void transformerHeat(Node t, double kva) {
            TransformerState ts = t.transformer();
            double rating = ts.kvaRating();
            if (rating <= 0) return;
            double r = kva / rating;
            if (r > 1.0) {
                ts.setHeat(ts.heat() + dt * (r * r - 1) / cfg.transformerHeatConstant);
            } else {
                ts.setHeat(Math.max(0, ts.heat() - dt / cfg.transformerCoolTime));
            }
            if (ts.heat() >= 1.0) {
                ts.setHeat(0);
                events.add(new SimEvent(SimEvent.Type.OVERHEAT, t.id(), SimEvent.NONE, kva,
                        String.format("Transformer overheated at %.1f kVA (%.0f kVA rating)", kva, rating)));
                burn(t, 0, "Overheated");
            }
        }

        /**
         * Routes each sink's power from the nearest source along a BFS spanning tree of the bus
         * and computes I^2R loss per cable. Records link reports for the bus cables.
         */
        double busLosses(Bus bus, Map<UUID, Double> sinks, double v) {
            Map<UUID, List<Link>> adj = new HashMap<>();
            for (Link l : bus.links) {
                adj.computeIfAbsent(l.from(), x -> new ArrayList<>()).add(l);
                adj.computeIfAbsent(l.to(), x -> new ArrayList<>()).add(l);
            }
            Map<UUID, Link> via = new HashMap<>();
            Deque<UUID> queue = new ArrayDeque<>();
            Map<UUID, Boolean> seen = new HashMap<>();
            for (Node gen : bus.gens) if (producing(gen)) { queue.add(gen.id()); seen.put(gen.id(), true); }
            for (Edge e : bus.parents) {
                Node t = e.transformer();
                if (!t.burnt() && e.bus().voltage > 0) { queue.add(t.id()); seen.put(t.id(), true); }
            }
            while (!queue.isEmpty()) {
                UUID cur = queue.poll();
                for (Link l : adj.getOrDefault(cur, Collections.emptyList())) {
                    UUID nb = l.other(cur);
                    if (seen.containsKey(nb)) continue;
                    seen.put(nb, true);
                    via.put(nb, l);
                    queue.add(nb);
                }
            }
            Map<UUID, Double> flow = new HashMap<>();
            for (Map.Entry<UUID, Double> sink : sinks.entrySet()) {
                UUID cur = sink.getKey();
                int guard = 0;
                while (via.containsKey(cur) && guard++ < 100_000) {
                    Link l = via.get(cur);
                    flow.merge(l.id(), sink.getValue(), Double::sum);
                    cur = l.other(cur);
                }
            }
            double losses = 0;
            for (Link l : bus.links) {
                double p = flow.getOrDefault(l.id(), 0.0);
                double i = p / v;
                double loss = i * i * ohms(l);
                LinkReport r = new LinkReport();
                r.voltage = v;
                r.current = i;
                r.lossWatts = loss;
                linkReports.put(l.id(), r);
                losses += loss;
                ElectricalConfig.CableSpec spec = cfg.cable(l.cable());
                if (spec != null && over(v, spec.maxVoltage())) {
                    events.add(new SimEvent(SimEvent.Type.LINE_FAULT, l.from(), SimEvent.NONE, v,
                            fmtV(v) + " flashed over a line rated " + fmtV(spec.maxVoltage()), l.id()));
                }
            }
            return losses;
        }

        // ---- 6. islands, sag, final statuses --------------------------------------------

        void islandsAndFinalize() {
            // Union buses joined by live transformers.
            int n = busByRoot.size();
            int[] ip = new int[n];
            for (int i = 0; i < n; i++) ip[i] = i;
            List<Bus> buses = new ArrayList<>(busByRoot.values());
            for (Bus b : buses) {
                if (b.loop) continue;
                for (Edge e : b.children) {
                    if (e.transformer().burnt() || e.bus().loop) continue;
                    int ra = ufFind(ip, b.index), rb = ufFind(ip, e.bus().index);
                    if (ra != rb) ip[ra] = rb;
                }
            }
            // Per island: primary generation, battery discharge/charge capability, and demand.
            Map<Integer, Island> islands = new HashMap<>();
            for (Bus b : buses) {
                if (b.loop || b.voltage <= 0) continue;
                b.island = ufFind(ip, b.index);
                Island is = islands.computeIfAbsent(b.island, x -> new Island());
                boolean floating = chargerLive(b);
                for (Node gen : b.gens) {
                    if (BatteryStorage.is(gen)) {
                        // A battery on a live charger floats: it charges, it doesn't discharge.
                        if (producing(gen) && !floating) is.dischargeCap += availableOf(gen);
                        if (canCharge(gen)) is.chargeCap += cfg.batteryRateWatts(gen.generator().tier());
                    } else if (producing(gen)) {
                        if (FuelGenerator.is(gen.generator().typeId())) is.fuel += availableOf(gen);
                        else is.renew += availableOf(gen);
                    }
                }
                boolean liveParent = false;
                for (Edge e : b.parents) {
                    if (!e.transformer().burnt() && e.bus().voltage > 0 && !e.bus().loop) liveParent = true;
                }
                if (!liveParent) is.demand += b.demand;
            }
            Map<Integer, Double> sag = new HashMap<>();
            for (Map.Entry<Integer, Island> e : islands.entrySet()) {
                Island is = e.getValue();
                is.dispatch();
                sag.put(e.getKey(), is.sag);
                totalSupply += is.supply();
                totalDemand += is.demand;
            }

            for (Bus b : buses) {
                double s = b.island >= 0 ? sag.getOrDefault(b.island, 1.0) : 0;
                Island is = b.island >= 0 ? islands.get(b.island) : null;
                double v = b.voltage * s;
                NodeStatus dead = b.loop ? NodeStatus.LOOP_FAULT : NodeStatus.UNPOWERED;

                for (Node gen : b.gens) {
                    NodeReport r = rep(gen);
                    r.availableWatts = availableOf(gen);
                    if (BatteryStorage.is(gen)) {
                        finalizeBattery(gen, r, b.loop ? null : is, v, chargerLive(b));
                        continue;
                    }
                    if (b.loop) { r.status = NodeStatus.LOOP_FAULT; continue; }
                    if (!producing(gen)) { r.status = NodeStatus.IDLE; continue; }
                    r.status = NodeStatus.POWERED;
                    r.voltage = v;
                    double util = is == null ? 0
                            : FuelGenerator.is(gen.generator().typeId()) ? is.fuelUtil : is.renewUtil;
                    r.deliveredWatts = r.availableWatts * util;
                    r.watts = r.deliveredWatts;
                    r.current = v > 0 ? r.deliveredWatts / v : 0;
                }
                for (Node pole : b.poles) {
                    NodeReport r = rep(pole);
                    r.voltage = v;
                    r.status = v > 0 ? NodeStatus.POWERED : dead;
                }
                for (Node t : b.trIn) {
                    NodeReport r = rep(t);
                    if (t.type() == NodeType.TRANSFER_SWITCH) continue; // finalized below
                    if (b.loop || busOut(t).loop) { r.status = NodeStatus.LOOP_FAULT; continue; }
                    r.voltage = v;
                    r.secondaryVoltage *= s;
                    r.status = v > 0 && r.secondaryVoltage > 0 ? NodeStatus.POWERED : NodeStatus.UNPOWERED;
                }
                for (Node panel : b.panels) {
                    NodeReport r = rep(panel);
                    if (b.loop) { r.status = NodeStatus.LOOP_FAULT; continue; }
                    r.voltage = v;
                    for (CircuitReport c : r.circuits) c.voltage *= s;
                }
            }

            for (Node ts : g.nodes()) {
                if (ts.type() != NodeType.TRANSFER_SWITCH) continue;
                NodeReport r = rep(ts);
                Bus out = busOut(ts);
                if (out.loop || busFeed(ts).loop) { r.status = NodeStatus.LOOP_FAULT; continue; }
                double s = out.island >= 0 ? sag.getOrDefault(out.island, 1.0) : 0;
                r.voltage = out.voltage * s;
                r.status = r.voltage > 0 ? NodeStatus.POWERED : NodeStatus.UNPOWERED;
            }

            for (LitLight lit : pendingLights) {
                NodeReport r = rep(lit.light());
                Bus b = busIn(g.node(rootPanelOf(lit.light())));
                double s = b.island >= 0 ? sag.getOrDefault(b.island, 1.0) : 0;
                double applied = lit.voltage() * s;
                double rated = lit.light().ratedVoltage() > 0 ? lit.light().ratedVoltage() : lit.voltage();
                r.voltage = applied;
                r.watts = lit.watts() * s * s;
                r.current = applied > 0 ? r.watts / applied : 0;
                r.status = applied >= cfg.brownoutThreshold * rated ? NodeStatus.POWERED : NodeStatus.BROWNOUT;
            }
            for (Node sw : pendingSwitches) {
                NodeReport r = rep(sw);
                Bus b = busIn(g.node(rootPanelOf(sw)));
                double s = b.island >= 0 ? sag.getOrDefault(b.island, 1.0) : 0;
                r.voltage = b.voltage * s;
                r.status = sw.switchOn() ? NodeStatus.POWERED : NodeStatus.OFF;
                double w = 0;
                if (sw.switchOn()) {
                    for (Link l2 : g.downstreamOf(sw.id())) w += rep(g.node(l2.to())).watts;
                }
                r.watts = w;
                r.current = r.voltage > 0 ? w / r.voltage : 0;
            }
        }

        boolean canCharge(Node bat) {
            GeneratorState gs = bat.generator();
            return !bat.burnt() && !GeneratorState.OFF.equals(gs.mode())
                    && gs.storedKwh() < cfg.batteryCapacityKwh(gs.tier()) - 1e-6;
        }

        /** True when a live battery charger feeds this bus. */
        boolean chargerLive(Bus b) {
            for (Edge e : b.parents) {
                Node c = e.transformer();
                if (c.type() == NodeType.CHARGER && !c.burnt() && !e.bus().loop && e.bus().voltage > 0) return true;
            }
            return false;
        }

        /** Battery output for this solve (negative = charging) and its state of charge. */
        void finalizeBattery(Node bat, NodeReport r, Island is, double v, boolean floating) {
            GeneratorState gs = bat.generator();
            double cap = cfg.batteryCapacityKwh(gs.tier());
            double delivered = 0;
            if (is != null && v > 0) {
                if (is.dischargeFrac > 0 && producing(bat) && !floating) {
                    delivered = availableOf(bat) * is.dischargeFrac;
                } else if (is.chargeFrac > 0 && canCharge(bat)) {
                    delivered = -cfg.batteryRateWatts(gs.tier()) * is.chargeFrac;
                }
            }
            double kwh = gs.storedKwh();
            if (delivered > 0) kwh -= delivered / cfg.batteryEfficiency * dt / 3.6e6;
            else if (delivered < 0) kwh += -delivered * cfg.batteryEfficiency * dt / 3.6e6;
            gs.setStoredKwh(Math.min(cap, kwh));

            r.voltage = v;
            r.deliveredWatts = delivered;
            r.watts = delivered;
            r.current = v > 0 ? Math.abs(delivered) / v : 0;
            r.chargeFraction = cap > 0 ? gs.storedKwh() / cap : 0;
            r.status = delivered != 0 || producing(bat) ? NodeStatus.POWERED : NodeStatus.IDLE;
        }

        /** Walks upstream from a switch/light to the panel feeding it. */
        UUID rootPanelOf(Node device) {
            UUID cur = device.id();
            for (int guard = 0; guard < 4; guard++) {
                Node n = g.node(cur);
                if (n.type() == NodeType.PANEL) return cur;
                List<Link> up = g.upstreamOf(cur);
                if (up.isEmpty()) break;
                cur = up.getFirst().from();
            }
            return cur;
        }

        int ufFind(int[] p, int x) {
            while (p[x] != x) {
                p[x] = p[p[x]];
                x = p[x];
            }
            return x;
        }
    }

    public static String fmtV(double v) {
        if (v >= 100_000) return String.format("%.0fkV", v / 1000.0);
        if (v >= 1000) return String.format("%.1fkV", v / 1000.0);
        return String.format("%.0fV", v);
    }
}
