package com.example.blockesp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.*;

public final class EspScanner {
    public record Hit(BlockPos pos, Block block) {}

    private static final int MAX_HITS = 4000;
    private static volatile List<Hit> hits = List.of();
    private static final Map<Block, Integer> COLORS = new HashMap<>();
    private static final Set<Block> FILLER = Set.of(
        Blocks.STONE, Blocks.DEEPSLATE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.NETHERRACK,
        Blocks.BEDROCK, Blocks.GRAVEL, Blocks.SAND, Blocks.END_STONE, Blocks.TUFF,
        Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE
    );

    private EspScanner() {}

    public static List<Hit> hits() { return hits; }
    public static void clear() { hits = List.of(); }

    private static boolean isTarget(BlockState st) {
        if (st.isAir() || !st.getFluidState().isEmpty()) return false;
        Block b = st.getBlock();
        if (EspConfig.allMode) return !FILLER.contains(b);
        return EspConfig.BLOCKS.containsKey(b);
    }

    public static int autoColor(Block b) {
        return COLORS.computeIfAbsent(b, blk -> {
            String p = BuiltInRegistries.BLOCK.getKey(blk).getPath();
            if (p.contains("diamond")) return 0x33E6E6;
            if (p.contains("emerald")) return 0x22DD44;
            if (p.contains("gold")) return 0xFFD700;
            if (p.contains("iron")) return 0xD8AF93;
            if (p.contains("coal")) return 0x555555;
            if (p.contains("redstone")) return 0xFF2020;
            if (p.contains("lapis")) return 0x2850E0;
            if (p.contains("copper")) return 0xE07B39;
            if (p.contains("debris")) return 0x8B4513;
            if (p.contains("spawner")) return 0xB030FF;
            float hue = ((p.hashCode() & 0x7fffffff) % 360) / 360f;
            return Mth.hsvToRgb(hue, 0.8f, 1.0f);
        });
    }

    public static void scan(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) { clear(); return; }

        int r = EspConfig.range;
        if (EspConfig.allMode) r = Math.min(r, 32); // keep "all blocks" mode cheap
        BlockPos o = player.blockPosition();
        long r2 = (long) r * r;

        int minCx = (o.getX() - r) >> 4, maxCx = (o.getX() + r) >> 4;
        int minCz = (o.getZ() - r) >> 4, maxCz = (o.getZ() + r) >> 4;

        List<Hit> out = new ArrayList<>();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection s = sections[i];
                    if (s.hasOnlyAir()) continue;
                    int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                    if (baseY > o.getY() + r || baseY + 15 < o.getY() - r) continue;
                    if (!EspConfig.allMode && !s.maybeHas(EspScanner::isTarget)) continue;
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                BlockState st = s.getBlockState(x, y, z);
                                if (!isTarget(st)) continue;
                                int wx = (cx << 4) + x, wy = baseY + y, wz = (cz << 4) + z;
                                long dx = wx - o.getX(), dy = wy - o.getY(), dz = wz - o.getZ();
                                if (dx * dx + dy * dy + dz * dz > r2) continue;
                                out.add(new Hit(new BlockPos(wx, wy, wz), st.getBlock()));
                            }
                        }
                    }
                }
            }
        }
        out.sort(Comparator.comparingDouble(h -> h.pos().distSqr(o)));
        hits = out.size() > MAX_HITS ? new ArrayList<>(out.subList(0, MAX_HITS)) : out;
    }
}
