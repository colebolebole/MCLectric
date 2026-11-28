package dev.mclectric.core;

import com.google.gson.Gson;
import dev.mclectric.core.generation.EnvironmentSample;
import dev.mclectric.core.generation.SolarGenerator;
import dev.mclectric.core.generation.WindField;
import dev.mclectric.core.generation.WindGenerator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GenerationTest {

    private static final Node SOLAR_T1 = Node.generator(new BlockKey("w", 0, 64, 0), "solar", 230);

    private static EnvironmentSample env(long dayTime, boolean rain, boolean thunder, boolean sky, int y, int obstruction) {
        return new EnvironmentSample(dayTime, 100_000, rain, thunder, sky, y, obstruction, 42L);
    }

    @Test
    void solarFollowsTheSun() {
        SolarGenerator solar = new SolarGenerator(400, 0.3, 0.15);
        assertEquals(400, solar.outputWatts(env(6000, false, false, true, 70, 0), SOLAR_T1), 1e-6);
        assertEquals(0, solar.outputWatts(env(18000, false, false, true, 70, 0), SOLAR_T1), 1e-9);
        assertEquals(0, solar.outputWatts(env(0, false, false, true, 70, 0), SOLAR_T1), 1e-9);
        assertEquals(0, solar.outputWatts(env(6000, false, false, false, 70, 0), SOLAR_T1), 1e-9, "needs sky");
        assertEquals(120, solar.outputWatts(env(6000, true, false, true, 70, 0), SOLAR_T1), 1e-6);
        double morning = solar.outputWatts(env(2000, false, false, true, 70, 0), SOLAR_T1);
        assertTrue(morning > 0 && morning < 400);
    }

    @Test
    void windCurveHasCutInRatedAndCutOut() {
        WindGenerator wind = new WindGenerator(2500, 3, 12, 25);
        assertEquals(0, wind.power(2), 1e-9);
        assertEquals(2500, wind.power(15), 1e-9);
        assertEquals(0, wind.power(26), 1e-9);
        assertTrue(wind.power(7) > 0 && wind.power(7) < 2500);
    }

    @Test
    void windIsStrongerHigherAndWeakerWhenObstructed() {
        WindGenerator wind = new WindGenerator(2500, 3, 12, 25);
        double low = wind.hubSpeed(env(0, false, false, true, 64, 0));
        double high = wind.hubSpeed(env(0, false, false, true, 180, 0));
        double blocked = wind.hubSpeed(env(0, false, false, true, 180, 30));
        assertTrue(high > low * 2);
        assertTrue(blocked < high);
    }

    @Test
    void windFieldIsSmoothAndBounded() {
        double prev = WindField.baseSpeed(7, 0);
        for (long t = 20; t < 200_000; t += 20) {
            double v = WindField.baseSpeed(7, t);
            assertTrue(v >= 2 && v <= 12, "v=" + v);
            assertTrue(Math.abs(v - prev) < 0.5, "jump at " + t);
            prev = v;
        }
    }

    @Test
    void graphSurvivesJsonRoundTrip() {
        GridGraph g = new GridGraph("w");
        Node p = Node.panel(new BlockKey("w", 1, 2, 3), 120, 12);
        p.panel().setMain(new BreakerSlot(100));
        p.panel().setCircuit(3, new BreakerSlot(20));
        p.panel().setLabel(3, "Kitchen");
        Node l = Node.light(new BlockKey("w", 4, 5, 6), 120, 60);
        g.addNode(p);
        g.addNode(l);
        g.addLink(Link.create(p, l, 3, CableType.UNDERGROUND));

        Gson gson = new Gson();
        String json = gson.toJson(g.toData());
        GridGraph back = GridGraph.fromData("w", gson.fromJson(json, GridGraph.Data.class));

        assertEquals(2, back.nodes().size());
        assertEquals(1, back.links().size());
        Node p2 = back.nodeAt(new BlockKey("w", 1, 2, 3)).orElseThrow();
        assertEquals(20, p2.panel().circuit(3).amps());
        assertEquals("Circuit 4 | Kitchen", p2.panel().circuitName(3));
        assertNull(p2.panel().label(0));
        assertNull(p2.panel().circuit(0));
        assertEquals(100, p2.panel().main().amps());
        assertEquals(3, back.links().iterator().next().circuit());
    }
}
