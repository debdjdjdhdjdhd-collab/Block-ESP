package com.example.blockesp;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class EspConfig {
    public static volatile boolean enabled = false;
    /** When true, every block except air, fluids and common filler is highlighted. */
    public static volatile boolean allMode = false;
    public static volatile int range = 48;
    public static volatile float alpha = 0.40f;

    /** Tracked block -> custom RGB colour, or -1 for automatic colour. */
    public static final Map<Block, Integer> BLOCKS = Collections.synchronizedMap(new LinkedHashMap<>());

    public static final String[] ORES = {
        "coal_ore", "deepslate_coal_ore", "iron_ore", "deepslate_iron_ore", "copper_ore", "deepslate_copper_ore",
        "gold_ore", "deepslate_gold_ore", "redstone_ore", "deepslate_redstone_ore", "lapis_ore",
        "deepslate_lapis_ore", "diamond_ore", "deepslate_diamond_ore", "emerald_ore", "deepslate_emerald_ore"
    };
    public static final String[] NETHER = {
        "ancient_debris", "nether_gold_ore", "nether_quartz_ore", "gilded_blackstone"
    };
    public static final String[] VALUABLES = {
        "diamond_block", "emerald_block", "gold_block", "netherite_block", "beacon", "spawner",
        "chest", "trapped_chest", "ender_chest", "barrel", "end_portal_frame", "enchanting_table"
    };
    private static final String[] DEFAULTS = {
        "diamond_ore", "deepslate_diamond_ore", "emerald_ore", "deepslate_emerald_ore",
        "ancient_debris", "gold_ore", "deepslate_gold_ore", "nether_gold_ore",
        "iron_ore", "deepslate_iron_ore", "lapis_ore", "deepslate_lapis_ore",
        "redstone_ore", "deepslate_redstone_ore", "spawner"
    };

    private EspConfig() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("blockesp.txt");
    }

    public static Optional<Block> parse(String text) {
        Identifier id = Identifier.tryParse(text.trim().toLowerCase(Locale.ROOT));
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return Optional.empty();
        Block b = BuiltInRegistries.BLOCK.getValue(id);
        return b == Blocks.AIR ? Optional.empty() : Optional.of(b);
    }

    public static String idOf(Block b) {
        return BuiltInRegistries.BLOCK.getKey(b).toString();
    }

    public static void add(Block b) { BLOCKS.putIfAbsent(b, -1); }

    public static void addAll(String... ids) {
        for (String s : ids) parse(s).ifPresent(EspConfig::add);
    }

    public static int colorOf(Block b) {
        Integer v = BLOCKS.get(b);
        return (v != null && v >= 0) ? v : EspScanner.autoColor(b);
    }

    public static void resetColors() {
        synchronized (BLOCKS) { BLOCKS.replaceAll((k, v) -> -1); }
    }

    public static void load() {
        BLOCKS.clear();
        Path f = file();
        if (!Files.exists(f)) {
            addAll(DEFAULTS);
            save();
            return;
        }
        try {
            for (String line : Files.readAllLines(f)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("range=")) {
                    try { range = Math.max(4, Math.min(128, Integer.parseInt(line.substring(6).trim()))); }
                    catch (NumberFormatException ignored) {}
                } else if (line.startsWith("all=")) {
                    allMode = Boolean.parseBoolean(line.substring(4).trim());
                } else if (line.startsWith("alpha=")) {
                    try { alpha = Math.max(0.05f, Math.min(1f, Float.parseFloat(line.substring(6).trim()))); }
                    catch (NumberFormatException ignored) {}
                } else {
                    String idPart = line;
                    int color = -1;
                    int eq = line.indexOf('=');
                    if (eq > 0) {
                        idPart = line.substring(0, eq);
                        try { color = Integer.parseInt(line.substring(eq + 1).trim().replace("#", ""), 16) & 0xFFFFFF; }
                        catch (NumberFormatException ignored) {}
                    }
                    final int c = color;
                    parse(idPart).ifPresent(b -> BLOCKS.put(b, c));
                }
            }
        } catch (IOException e) {
            BlockEspClient.LOGGER.warn("Could not read blockesp.txt", e);
        }
    }

    public static void save() {
        List<String> lines = new ArrayList<>();
        lines.add("# Block ESP config. Format: block_id or block_id=#RRGGBB");
        lines.add("range=" + range);
        lines.add("all=" + allMode);
        lines.add("alpha=" + alpha);
        synchronized (BLOCKS) {
            for (Map.Entry<Block, Integer> e : BLOCKS.entrySet()) {
                int v = e.getValue();
                lines.add(idOf(e.getKey()) + (v >= 0 ? String.format("=#%06X", v) : ""));
            }
        }
        try {
            Files.write(file(), lines);
        } catch (IOException e) {
            BlockEspClient.LOGGER.warn("Could not save blockesp.txt", e);
        }
    }
}
