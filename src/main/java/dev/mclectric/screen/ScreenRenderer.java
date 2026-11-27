package dev.mclectric.screen;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.data.type.HangingSign;
import org.bukkit.block.data.type.WallHangingSign;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Draws {@link Screen}s as three text displays floating on a surface: the coloured header strip,
 * the dark opaque body, and the big reading at twice the size just in front of the body. Displays
 * are lit, have no hitbox (clicks reach the block behind) and are never saved; a chunk unloading
 * removes them and the next {@link #show} puts them back. Only changed text is re-sent.
 * Main thread only.
 */
public final class ScreenRenderer {

    /** Where a screen sits relative to its block. */
    public enum Mount {
        /** Sign on the side of a block. */
        WALL(0.53, -0.36, 0.40),
        /** Sign on a post. */
        STANDING(0.77, 0.08, 0.40),
        /** Hanging sign. */
        HANGING(0.31, 0.08, 0.34),
        /** Flat on one face of a full block (transformers). */
        BLOCK_FACE(0.50, 0.515, 0.36);

        final double centreY;
        /** Distance in front of the block centre, along the facing. */
        final double depth;
        /** One screen pixel = scale / 40 blocks, so a {@link Screen#LINE_WIDTH} line spans the board. */
        final double scale;

        Mount(double centreY, double depth, double scale) {
            this.centreY = centreY;
            this.depth = depth;
            this.scale = scale;
        }
    }

    private static final Color BODY = Color.fromARGB(0xFF, 0x10, 0x14, 0x18);
    private static final Color CLEAR = Color.fromARGB(0, 0, 0, 0);
    /** The big reading floats this far in front of the body so the two never z-fight. */
    private static final double BIG_LIFT = 0.01;

    private record Shown(String world, String place, UUID header, UUID body, UUID big, int bodyLines,
                         Screen.Tone tone, Component headerText, Component bodyText, Component bigText) { }

    private final NamespacedKey tag;
    private final Map<UUID, Shown> shown = new HashMap<>();

    public ScreenRenderer(Plugin plugin) {
        this.tag = new NamespacedKey(plugin, "screen");
        for (World w : Bukkit.getWorlds()) {
            for (TextDisplay d : w.getEntitiesByClass(TextDisplay.class)) {
                if (d.getPersistentDataContainer().has(tag)) d.remove();
            }
        }
    }

    /**
     * Shows (or updates) the screen for a device.
     *
     * @return true if the displays were (re)spawned, false if an existing screen was updated in place
     */
    public boolean show(UUID id, Block block, Mount mount, BlockFace facing, Screen screen) {
        World world = block.getWorld();
        Component h = screen.header(), b = screen.body(), g = screen.bigText();
        int lines = screen.bodyLines();
        String place = block.getX() + "," + block.getY() + "," + block.getZ() + "," + mount + "," + facing;
        Shown s = shown.get(id);
        if (s != null && s.world().equals(world.getName()) && s.place().equals(place) && intact(world, s)
                && s.bodyLines() == lines && (s.big() == null) == (g == null)) {
            if (!s.headerText().equals(h)) display(world, s.header()).text(h);
            if (!s.tone().equals(screen.tone())) display(world, s.header()).setBackgroundColor(color(screen.tone()));
            if (!s.bodyText().equals(b)) display(world, s.body()).text(b);
            if (g != null && !g.equals(s.bigText())) display(world, s.big()).text(g);
            shown.put(id, new Shown(s.world(), place, s.header(), s.body(), s.big(), lines, screen.tone(), h, b, g));
            return false;
        }
        if (s != null) take(s);

        double fx = facing.getDirection().getX(), fz = facing.getDirection().getZ();
        double len = Math.hypot(fx, fz);
        fx = len == 0 ? 0 : fx / len;
        fz = len == 0 ? 1 : fz / len;
        float yaw = (float) Math.toDegrees(Math.atan2(-fx, fz));

        double pixel = mount.scale / 40.0;
        double bodyH = height(mount, lines);
        double bottom = mount.centreY - (height(mount, 1) + bodyH) / 2.0;
        float scale = (float) mount.scale;

        UUID header = spawn(block, id, fx, fz, mount.depth, bottom + bodyH, yaw, scale, h, color(screen.tone()),
                TextDisplay.TextAlignment.LEFT);
        UUID body = spawn(block, id, fx, fz, mount.depth, bottom, yaw, scale, b, BODY, TextDisplay.TextAlignment.CENTER);
        UUID big = null;
        if (g != null) {
            double rowsCentre = bottom + bodyH - pixel * (1 + 5 * Screen.BIG_LINES);
            big = spawn(block, id, fx, fz, mount.depth + BIG_LIFT, rowsCentre - 12 * pixel, yaw, scale * 2f, g, CLEAR,
                    TextDisplay.TextAlignment.CENTER);
        }
        shown.put(id, new Shown(world.getName(), place, header, body, big, lines, screen.tone(), h, b, g));
        return true;
    }

    public void remove(UUID id) {
        Shown s = shown.remove(id);
        if (s != null) take(s);
    }

    /** Removes screens in {@code world} whose device is no longer in {@code keep}. */
    public void retain(String world, Set<UUID> keep) {
        for (Iterator<Map.Entry<UUID, Shown>> it = shown.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Shown> e = it.next();
            if (!e.getValue().world().equals(world) || keep.contains(e.getKey())) continue;
            take(e.getValue());
            it.remove();
        }
    }

    public void removeAll() {
        for (Shown s : shown.values()) take(s);
        shown.clear();
    }

    /** Mount for a sign block. */
    public static Mount signMount(BlockData data) {
        if (data instanceof WallSign) return Mount.WALL;
        if (data instanceof WallHangingSign || data instanceof HangingSign) return Mount.HANGING;
        return Mount.STANDING;
    }

    /** The way a sign's text faces, or null for blocks without a facing. */
    public static BlockFace signFacing(BlockData data) {
        if (data instanceof Directional d) return d.getFacing();
        if (data instanceof Rotatable r) return r.getRotation();
        return null;
    }

    // ---- internals ---------------------------------------------------------------------

    private static double height(Mount mount, int lines) {
        return (lines * 10 + 2) * mount.scale / 40.0;
    }

    private UUID spawn(Block block, UUID id, double fx, double fz, double depth, double y, float yaw, float scale,
                       Component text, Color background, TextDisplay.TextAlignment align) {
        Location at = new Location(block.getWorld(), block.getX() + 0.5 + fx * depth, block.getY() + y,
                block.getZ() + 0.5 + fz * depth, yaw, 0f);
        return block.getWorld().spawn(at, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.getPersistentDataContainer().set(tag, PersistentDataType.STRING, id.toString());
            d.setBillboard(Display.Billboard.FIXED);
            d.setAlignment(align);
            d.setLineWidth(Screen.LINE_WIDTH);
            d.setDefaultBackground(false);
            d.setBackgroundColor(background);
            d.setShadowed(true);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                    new Vector3f(scale, scale, scale), new AxisAngle4f()));
            d.text(text);
        }).getUniqueId();
    }

    private static Color color(Screen.Tone tone) {
        return Color.fromARGB(0xFF, tone.rgb() >> 16 & 0xFF, tone.rgb() >> 8 & 0xFF, tone.rgb() & 0xFF);
    }

    private static TextDisplay display(World world, UUID id) {
        return (TextDisplay) world.getEntity(id);
    }

    private static boolean valid(World world, UUID id) {
        return world.getEntity(id) instanceof TextDisplay d && d.isValid();
    }

    private static boolean intact(World world, Shown s) {
        return valid(world, s.header()) && valid(world, s.body()) && (s.big() == null || valid(world, s.big()));
    }

    private static void take(Shown s) {
        World world = Bukkit.getWorld(s.world());
        if (world == null) return;
        for (UUID id : new UUID[] {s.header(), s.body(), s.big()}) {
            Entity e = id == null ? null : world.getEntity(id);
            if (e != null) e.remove();
        }
    }
}
