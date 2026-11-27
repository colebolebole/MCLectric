package dev.mclectric;

import dev.mclectric.core.ElectricalConfig;
import dev.mclectric.core.generation.GeneratorRegistry;
import dev.mclectric.effects.FailureEffects;
import dev.mclectric.generation.EnvironmentSampler;
import dev.mclectric.gui.GuiService;
import dev.mclectric.items.ItemService;
import dev.mclectric.network.NetworkManager;
import dev.mclectric.render.TurbineAnimator;
import dev.mclectric.render.WireRenderer;

/**
 * Service locator handed to every subsystem. Fields are assigned once during
 * {@link MCLectricPlugin#onEnable()} in dependency order:
 * config, generators, items, effects, sampler, network, gui, wires, turbines.
 * Subsystems must not read services in their constructors other than plugin/config/items.
 */
public final class Services {
    public MCLectricPlugin plugin;
    public ElectricalConfig config;
    public GeneratorRegistry generators;
    public ItemService items;
    public FailureEffects effects;
    public EnvironmentSampler sampler;
    public NetworkManager network;
    public GuiService gui;
    public WireRenderer wires;
    public TurbineAnimator turbines;
}
