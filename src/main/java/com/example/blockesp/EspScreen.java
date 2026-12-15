package com.example.blockesp;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

public class EspScreen extends Screen {
    private static final int ROWS = 5;
    private static final int[] PALETTE = {
        0xFF3030, 0xFF8000, 0xFFD700, 0xE6E633, 0x22DD44, 0x33E6E6,
        0x2850E0, 0xB030FF, 0xFF55CC, 0xFFFFFF, 0x8B4513, 0x888888
    };
    private static List<Block> ALL;

    // state (survives resize)
    private int tab = 0;
    private String query = "";
    private int allPage = 0, trackedPage = 0;
    private Block selected = null;

    // layout
    private int lx, rx, pw;

    // widgets
    private final List<AbstractWidget> blocksTab = new ArrayList<>();
    private final List<AbstractWidget> settingsTab = new ArrayList<>();
    private Button tabBlocksBtn, tabSettingsBtn;
    private EditBox search;
    private final Button[] leftBtns = new Button[ROWS];
    private final Button[] rightBtns = new Button[ROWS];
    private final Button[] removeBtns = new Button[ROWS];
    private final Block[] leftBlocks = new Block[ROWS];
    private final Block[] rightBlocks = new Block[ROWS];
    private Button leftPrev, leftNext, rightPrev, rightNext;
    private final Button[] paletteBtns = new Button[PALETTE.length];
    private ValueSlider rS, gS, bS;
    private Button autoBtn;
    private Button espToggle, allToggle;

    private List<Block> allFiltered = new ArrayList<>();
    private List<Block> tracked = new ArrayList<>();

    public EspScreen() {
        super(Component.literal("Block ESP"));
    }

    private static List<Block> allBlocks() {
        if (ALL == null) {
            List<Block> l = new ArrayList<>();
            for (Block b : BuiltInRegistries.BLOCK) {
                if (b != Blocks.AIR && b != Blocks.CAVE_AIR && b != Blocks.VOID_AIR) l.add(b);
            }
            l.sort(Comparator.comparing(EspConfig::idOf));
            ALL = l;
        }
        return ALL;
    }

    private static String nameOf(Block b) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(b);
        return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
    }

    private <T extends AbstractWidget> T tabAdd(T w, List<AbstractWidget> list) {
        addRenderableWidget(w);
        list.add(w);
        return w;
    }

    @Override
    protected void init() {
        blocksTab.clear();
        settingsTab.clear();
        pw = (width - 30) / 2;
        lx = 10;
        rx = 20 + pw;

        tabBlocksBtn = addRenderableWidget(Button.builder(Component.literal("Blocks"), b -> { tab = 0; applyTab(); })
            .bounds(10, 6, 70, 18).build());
        tabSettingsBtn = addRenderableWidget(Button.builder(Component.literal("Settings"), b -> { tab = 1; applyTab(); })
            .bounds(84, 6, 70, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
            .bounds(width - 70, 6, 60, 18).build());

        // ---------- BLOCKS TAB ----------
        search = new EditBox(font, lx, 28, pw, 16, Component.literal("Search"));
        search.setHint(Component.literal("Search blocks..."));
        search.setMaxLength(64);
        search.setValue(query);
        search.setResponder(s -> { query = s; allPage = 0; refreshRows(); });
        tabAdd(search, blocksTab);

        for (int i = 0; i < ROWS; i++) {
            final int idx = i;
            int y = 48 + i * 19;
            leftBtns[i] = tabAdd(Button.builder(Component.empty(), b -> toggleBlock(leftBlocks[idx]))
                .bounds(lx + 18, y, pw - 18, 18).build(), blocksTab);
            rightBtns[i] = tabAdd(Button.builder(Component.empty(), b -> {
                    if (rightBlocks[idx] != null) { selected = rightBlocks[idx]; updateSliders(); refreshRows(); }
                }).bounds(rx + 18, y, pw - 18 - 18 - 14, 18).build(), blocksTab);
            removeBtns[i] = tabAdd(Button.builder(Component.literal("X"), b -> {
                    Block blk = rightBlocks[idx];
                    if (blk != null) removeBlock(blk);
                }).bounds(rx + pw - 18, y, 18, 18).build(), blocksTab);
        }
        leftPrev = tabAdd(Button.builder(Component.literal("<"), b -> { allPage--; refreshRows(); })
            .bounds(lx, 145, 30, 16).build(), blocksTab);
        leftNext = tabAdd(Button.builder(Component.literal(">"), b -> { allPage++; refreshRows(); })
            .bounds(lx + pw - 30, 145, 30, 16).build(), blocksTab);
        rightPrev = tabAdd(Button.builder(Component.literal("<"), b -> { trackedPage--; refreshRows(); })
            .bounds(rx, 145, 30, 16).build(), blocksTab);
        rightNext = tabAdd(Button.builder(Component.literal(">"), b -> { trackedPage++; refreshRows(); })
            .bounds(rx + pw - 30, 145, 30, 16).build(), blocksTab);

        int cell = Math.max(8, Math.min(15, pw / PALETTE.length));
        for (int j = 0; j < PALETTE.length; j++) {
            final int color = PALETTE[j];
            paletteBtns[j] = tabAdd(Button.builder(Component.empty(), b -> setSelectedColor(color))
                .bounds(rx + j * cell, 175, cell - 1, 13).build(), blocksTab);
        }
        rS = tabAdd(new ValueSlider(rx, 190, pw - 70, 13, "R", 0, 255, 255, v -> String.valueOf((int) v), v -> applyRgb()), blocksTab);
        gS = tabAdd(new ValueSlider(rx, 203, pw - 70, 13, "G", 0, 255, 255, v -> String.valueOf((int) v), v -> applyRgb()), blocksTab);
        bS = tabAdd(new ValueSlider(rx, 216, pw - 70, 13, "B", 0, 255, 255, v -> String.valueOf((int) v), v -> applyRgb()), blocksTab);
        autoBtn = tabAdd(Button.builder(Component.literal("Auto colour"), b -> {
                if (selected != null) { EspConfig.BLOCKS.put(selected, -1); updateSliders(); rescan(); }
            }).bounds(rx + pw - 66, 190, 66, 13).build(), blocksTab);

        // ---------- SETTINGS TAB ----------
        int cx = width / 2 - 100;
        espToggle = tabAdd(Button.builder(Component.empty(), b -> {
                EspConfig.enabled = !EspConfig.enabled;
                if (EspConfig.enabled) rescan(); else EspScanner.clear();
                refreshToggles();
            }).bounds(cx, 40, 200, 18).build(), settingsTab);
        allToggle = tabAdd(Button.builder(Component.empty(), b -> {
                EspConfig.allMode = !EspConfig.allMode;
                rescan();
                refreshToggles();
            }).bounds(cx, 62, 200, 18).build(), settingsTab);
        tabAdd(new ValueSlider(cx, 84, 200, 18, "Range", 4, 128, EspConfig.range,
            v -> String.valueOf((int) v), v -> { EspConfig.range = (int) v; }), settingsTab);
        tabAdd(new ValueSlider(cx, 106, 200, 18, "Opacity", 5, 100, EspConfig.alpha * 100,
            v -> (int) v + "%", v -> { EspConfig.alpha = (float) (v / 100.0); }), settingsTab);
        tabAdd(Button.builder(Component.literal("Ores"), b -> { EspConfig.addAll(EspConfig.ORES); afterListChange(); })
            .bounds(cx, 148, 64, 18).build(), settingsTab);
        tabAdd(Button.builder(Component.literal("Nether"), b -> { EspConfig.addAll(EspConfig.NETHER); afterListChange(); })
            .bounds(cx + 68, 148, 64, 18).build(), settingsTab);
        tabAdd(Button.builder(Component.literal("Valuables"), b -> { EspConfig.addAll(EspConfig.VALUABLES); afterListChange(); })
            .bounds(cx + 136, 148, 64, 18).build(), settingsTab);
        tabAdd(Button.builder(Component.literal("Clear all"), b -> {
                EspConfig.BLOCKS.clear(); selected = null; afterListChange();
            }).bounds(cx, 172, 98, 18).build(), settingsTab);
        tabAdd(Button.builder(Component.literal("Reset colours"), b -> {
                EspConfig.resetColors(); updateSliders(); rescan(); refreshRows();
            }).bounds(cx + 102, 172, 98, 18).build(), settingsTab);

        refreshToggles();
        updateSliders();
        applyTab();
    }

    // ---------- actions ----------

    private void toggleBlock(Block b) {
        if (b == null) return;
        if (EspConfig.BLOCKS.containsKey(b)) {
            removeBlock(b);
        } else {
            EspConfig.add(b);
            selected = b;
            updateSliders();
            rescan();
            refreshRows();
        }
    }

    private void removeBlock(Block b) {
        EspConfig.BLOCKS.remove(b);
        if (selected == b) selected = null;
        updateSliders();
        rescan();
        refreshRows();
    }

    private void afterListChange() {
        updateSliders();
        rescan();
        refreshRows();
    }

    private void setSelectedColor(int rgb) {
        if (selected == null) return;
        EspConfig.BLOCKS.put(selected, rgb & 0xFFFFFF);
        updateSliders();
        rescan();
    }

    private void applyRgb() {
        if (selected == null || rS == null || gS == null || bS == null) return;
        int rgb = ((int) rS.real() << 16) | ((int) gS.real() << 8) | (int) bS.real();
        EspConfig.BLOCKS.put(selected, rgb & 0xFFFFFF);
    }

    private void updateSliders() {
        if (rS == null) return;
        if (selected != null) {
            int c = EspConfig.colorOf(selected);
            rS.setReal((c >> 16) & 0xFF);
            gS.setReal((c >> 8) & 0xFF);
            bS.setReal(c & 0xFF);
        }
    }

    private void rescan() {
        if (EspConfig.enabled) EspScanner.scan(Minecraft.getInstance());
    }

    private void refreshToggles() {
        espToggle.setMessage(Component.literal("ESP: " + (EspConfig.enabled ? "ON" : "OFF")));
        allToggle.setMessage(Component.literal("All-blocks mode: " + (EspConfig.allMode ? "ON" : "OFF")));
    }

    private void applyTab() {
        for (AbstractWidget w : blocksTab) w.visible = (tab == 0);
        for (AbstractWidget w : settingsTab) w.visible = (tab == 1);
        tabBlocksBtn.active = tab != 0;
        tabSettingsBtn.active = tab != 1;
        refreshRows();
    }

    private void refreshRows() {
        // left list
        String q = query.trim().toLowerCase();
        List<Block> filtered = new ArrayList<>();
        for (Block b : allBlocks()) {
            if (q.isEmpty() || EspConfig.idOf(b).contains(q)) filtered.add(b);
        }
        allFiltered = filtered;
        int maxAll = Math.max(0, (filtered.size() - 1) / ROWS);
        allPage = Math.max(0, Math.min(allPage, maxAll));

        tracked = new ArrayList<>(EspConfig.BLOCKS.keySet());
        tracked.sort(Comparator.comparing(EspConfig::idOf));
        int maxTr = Math.max(0, (tracked.size() - 1) / ROWS);
        trackedPage = Math.max(0, Math.min(trackedPage, maxTr));

        boolean blocks = tab == 0;
        for (int i = 0; i < ROWS; i++) {
            int li = allPage * ROWS + i;
            Block lb = li < filtered.size() ? filtered.get(li) : null;
            leftBlocks[i] = lb;
            leftBtns[i].visible = blocks && lb != null;
            if (lb != null) {
                boolean on = EspConfig.BLOCKS.containsKey(lb);
                Component c = Component.literal((on ? "[x] " : "[ ] ") + nameOf(lb));
                leftBtns[i].setMessage(on ? c.copy().withStyle(ChatFormatting.GREEN) : c);
            }

            int ri = trackedPage * ROWS + i;
            Block rb = ri < tracked.size() ? tracked.get(ri) : null;
            rightBlocks[i] = rb;
            rightBtns[i].visible = blocks && rb != null;
            removeBtns[i].visible = blocks && rb != null;
            if (rb != null) {
                Component c = Component.literal(nameOf(rb));
                rightBtns[i].setMessage(rb == selected ? c.copy().withStyle(ChatFormatting.YELLOW) : c);
            }
        }
        leftPrev.active = allPage > 0;
        leftNext.active = allPage < maxAll;
        rightPrev.active = trackedPage > 0;
        rightNext.active = trackedPage < maxTr;

        boolean has = selected != null;
        for (Button pb : paletteBtns) pb.active = has;
        rS.active = gS.active = bS.active = autoBtn.active = has;
    }

    // ---------- drawing ----------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (tab == 0) {
            renderBlocksOverlay(g);
        } else {
            int cx = width / 2;
            g.drawCenteredString(font, "Quick presets (adds blocks)", cx, 136, 0xFFAAAAAA);
            g.drawCenteredString(font, "Tracked: " + EspConfig.BLOCKS.size()
                + "   Found: " + EspScanner.hits().size() + " blocks", cx, 204, 0xFFFFFFFF);
            g.drawCenteredString(font, "Config: config/blockesp.txt  |  X key = quick toggle", cx, 218, 0xFF888888);
        }
    }

    private void renderBlocksOverlay(GuiGraphics g) {
        int maxAll = Math.max(0, (allFiltered.size() - 1) / ROWS);
        int maxTr = Math.max(0, (tracked.size() - 1) / ROWS);
        g.drawCenteredString(font, (allPage + 1) + "/" + (maxAll + 1), lx + pw / 2, 149, 0xFFFFFFFF);
        g.drawCenteredString(font, (trackedPage + 1) + "/" + (maxTr + 1), rx + pw / 2, 149, 0xFFFFFFFF);
        g.drawString(font, "All blocks (" + allFiltered.size() + ")", lx, 14 + 0, 0xFF888888);
        g.drawString(font, "Tracked blocks (" + tracked.size() + ")", rx, 32, 0xFFFFFFFF);

        for (int i = 0; i < ROWS; i++) {
            int y = 48 + i * 19;
            if (leftBlocks[i] != null) {
                ItemStack st = new ItemStack(leftBlocks[i]);
                if (!st.isEmpty()) g.renderItem(st, lx, y + 1);
            }
            if (rightBlocks[i] != null) {
                ItemStack st = new ItemStack(rightBlocks[i]);
                if (!st.isEmpty()) g.renderItem(st, rx, y + 1);
                int c = 0xFF000000 | EspConfig.colorOf(rightBlocks[i]);
                int sx = rx + pw - 18 - 12;
                g.fill(sx - 1, y + 3, sx + 11, y + 15, 0xFFFFFFFF);
                g.fill(sx, y + 4, sx + 10, y + 14, c);
            }
        }

        String sel = selected == null ? "Click a tracked block to edit its colour"
            : "Colour: " + nameOf(selected);
        g.drawString(font, sel, rx, 165, selected == null ? 0xFF888888 : 0xFFFFFF55);

        int cell = Math.max(8, Math.min(15, pw / PALETTE.length));
        for (int j = 0; j < PALETTE.length; j++) {
            int x = rx + j * cell;
            g.fill(x + 2, 177, x + cell - 3, 186, 0xFF000000 | PALETTE[j]);
        }
        if (selected != null) {
            int c = 0xFF000000 | EspConfig.colorOf(selected);
            g.fill(rx + pw - 67, 205, rx + pw + 1, 231, 0xFFFFFFFF);
            g.fill(rx + pw - 66, 206, rx + pw, 230, c);
        }

        g.drawString(font, "Left: click block to add / remove", lx, 170, 0xFF888888);
        g.drawString(font, "Right: pick colour for tracked block", lx, 182, 0xFF888888);
        g.drawString(font, "Tip: GUI scale 2-3 fits best", lx, 194, 0xFF666666);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        EspConfig.save();
        rescan();
    }

    // ---------- slider helper ----------

    static class ValueSlider extends AbstractSliderButton {
        private final String label;
        private final double min, max;
        private final DoubleFunction<String> fmt;
        private final DoubleConsumer onChange;

        ValueSlider(int x, int y, int w, int h, String label, double min, double max, double cur,
                    DoubleFunction<String> fmt, DoubleConsumer onChange) {
            super(x, y, w, h, Component.empty(), (cur - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.fmt = fmt;
            this.onChange = onChange;
            updateMessage();
        }

        double real() { return min + this.value * (max - min); }

        void setReal(double v) {
            this.value = Math.max(0, Math.min(1, (v - min) / (max - min)));
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            if (label == null) return;
            setMessage(Component.literal(label + ": " + fmt.apply(real())));
        }

        @Override
        protected void applyValue() {
            if (onChange != null) onChange.accept(real());
        }
    }
}
