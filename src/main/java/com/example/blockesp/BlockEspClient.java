package com.example.blockesp;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class BlockEspClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("blockesp");

    private static KeyMapping toggleKey;
    private static KeyMapping menuKey;
    public static volatile boolean pendingOpen = false;
    private int tick = 0;

    @Override
    public void onInitializeClient() {
        EspConfig.load();

        KeyMapping.Category category = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("blockesp", "main"));
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.blockesp.toggle", InputConstants.Type.KEYSYM, InputConstants.KEY_X, category));

        menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.blockesp.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, category));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(EspRenderer::onRender);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> registerCommands(dispatcher));
    }

    private void onTick(Minecraft mc) {
        boolean open = false;
        while (menuKey.consumeClick()) open = true;
        if (pendingOpen && mc.screen == null) { pendingOpen = false; open = true; }
        if (open && mc.screen == null && mc.level != null) mc.setScreen(new EspScreen());
        while (toggleKey.consumeClick()) {
            EspConfig.enabled = !EspConfig.enabled;
            if (mc.player != null) {
                mc.player.displayClientMessage(
                    Component.literal("Block ESP: " + (EspConfig.enabled ? "ON" : "OFF")), true);
            }
            if (EspConfig.enabled) EspScanner.scan(mc); else EspScanner.clear();
        }
        if (mc.level == null || mc.player == null) {
            EspScanner.clear();
            return;
        }
        if (EspConfig.enabled && ++tick % 20 == 0) EspScanner.scan(mc);
    }

    private static void msg(CommandContext<FabricClientCommandSource> ctx, String text) {
        ctx.getSource().sendFeedback(Component.literal(text));
    }

    private static void refresh() {
        EspConfig.save();
        if (EspConfig.enabled) EspScanner.scan(Minecraft.getInstance());
    }

    private void registerCommands(com.mojang.brigadier.CommandDispatcher<FabricClientCommandSource> d) {
        d.register(literal("blockesp")
            .then(literal("menu").executes(c -> { pendingOpen = true; return 1; }))
            .then(literal("toggle").executes(c -> {
                EspConfig.enabled = !EspConfig.enabled;
                refresh();
                msg(c, "Block ESP: " + (EspConfig.enabled ? "ON" : "OFF"));
                return 1;
            }))
            .then(literal("add").then(argument("block", StringArgumentType.greedyString())
                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.BLOCK.keySet(), b))
                .executes(c -> {
                    String in = StringArgumentType.getString(c, "block");
                    var blk = EspConfig.parse(in);
                    if (blk.isEmpty()) { msg(c, "Unknown block: " + in); return 0; }
                    EspConfig.add(blk.get());
                    refresh();
                    msg(c, "Added " + EspConfig.idOf(blk.get()));
                    return 1;
                })))
            .then(literal("remove").then(argument("block", StringArgumentType.greedyString())
                .suggests((c, b) -> {
                    List<Identifier> ids = new ArrayList<>();
                    synchronized (EspConfig.BLOCKS) {
                        for (Block x : EspConfig.BLOCKS.keySet()) ids.add(BuiltInRegistries.BLOCK.getKey(x));
                    }
                    return SharedSuggestionProvider.suggestResource(ids, b);
                })
                .executes(c -> {
                    String in = StringArgumentType.getString(c, "block");
                    var blk = EspConfig.parse(in);
                    if (blk.isEmpty() || EspConfig.BLOCKS.remove(blk.get()) == null) { msg(c, "Not in list: " + in); return 0; }
                    refresh();
                    msg(c, "Removed " + EspConfig.idOf(blk.get()));
                    return 1;
                })))
            .then(literal("list").executes(c -> {
                List<String> names = new ArrayList<>();
                synchronized (EspConfig.BLOCKS) {
                    for (Block x : EspConfig.BLOCKS.keySet()) names.add(EspConfig.idOf(x));
                }
                names.sort(String::compareTo);
                msg(c, names.isEmpty() ? "No blocks selected." : "Tracking: " + String.join(", ", names));
                return 1;
            }))
            .then(literal("clear").executes(c -> {
                EspConfig.BLOCKS.clear();
                refresh();
                msg(c, "Cleared block list.");
                return 1;
            }))
            .then(literal("range").then(argument("blocks", IntegerArgumentType.integer(4, 128)).executes(c -> {
                EspConfig.range = IntegerArgumentType.getInteger(c, "blocks");
                refresh();
                msg(c, "Range: " + EspConfig.range);
                return 1;
            })))
            .then(literal("all")
                .then(literal("on").executes(c -> {
                    EspConfig.allMode = true; refresh();
                    msg(c, "All-blocks mode ON (range capped at 32)");
                    return 1;
                }))
                .then(literal("off").executes(c -> {
                    EspConfig.allMode = false; refresh();
                    msg(c, "All-blocks mode OFF");
                    return 1;
                })))
        );
    }
}
