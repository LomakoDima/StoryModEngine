package com.dimalab.storymodengine.client.creative;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.mixin.client.creative.CreativeModeTabsAccessor;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.CreativeModeTabRegistry;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class CreativeTabs {

    public static final String PROJECT_PACK_ID = "file/SME Project";

    private static volatile Map<ResourceLocation, SmeCreativeTab> tabs = Map.of();
    private static volatile CreativeLayout layout = CreativeLayout.EMPTY;
    private static volatile int version;
    private static List<CreativeModeTab> cachedInput = List.of();
    private static int cachedVersion = -1;
    private static List<CreativeModeTab> cachedOutput = List.of();

    private CreativeTabs() {
    }

    public static void reload(ResourceManager manager) {
        Map<ResourceLocation, CreativeTabDefinition> definitions = new TreeMap<>();
        for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources(CreativeTabDefinition.FOLDER, location -> location.getPath().endsWith(".json")).entrySet()) {
            ResourceLocation id = CreativeTabDefinition.tabIdOfFile(entry.getKey());
            if (id == null) continue;
            if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id)) {
                EngineLog.channel("CreativeTabs").warn("Вкладка {} совпадает с зарегистрированной вкладкой и пропущена", id);
                continue;
            }
            try (Reader reader = entry.getValue().openAsReader()) {
                definitions.put(id, CreativeTabDefinition.parse(id, com.google.gson.JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (Exception e) {
                EngineLog.channel("CreativeTabs").warn("Вкладка {} не разобрана: {}", id, e.toString());
            }
        }
        CreativeLayout primary = null;
        CreativeLayout merged = CreativeLayout.EMPTY;
        for (Map.Entry<ResourceLocation, Resource> entry : new TreeMap<>(manager.listResources("sme_creative", location -> location.getPath().equals(CreativeLayout.PATH))).entrySet()) {
            try (Reader reader = entry.getValue().openAsReader()) {
                CreativeLayout parsed = CreativeLayout.parse(com.google.gson.JsonParser.parseReader(reader).getAsJsonObject());
                if (primary == null && PROJECT_PACK_ID.equals(entry.getValue().sourcePackId())) primary = parsed;
                else merged = merged.mergedWith(parsed);
            } catch (Exception e) {
                EngineLog.channel("CreativeTabs").warn("Раскладка {} не разобрана: {}", entry.getKey(), e.toString());
            }
        }
        apply(definitions.values(), primary == null ? merged : primary.mergedWith(merged));
    }

    public static synchronized void apply(java.util.Collection<CreativeTabDefinition> definitions, CreativeLayout nextLayout) {
        Map<ResourceLocation, SmeCreativeTab> next = new LinkedHashMap<>();
        for (CreativeTabDefinition definition : definitions) {
            SmeCreativeTab tab = tabs.get(definition.id());
            if (tab == null) {
                tab = SmeCreativeTab.create(definition);
            } else {
                tab.setDefinition(definition);
            }
            next.put(definition.id(), tab);
        }
        tabs = Collections.unmodifiableMap(next);
        layout = nextLayout;
        EngineLog.channel("CreativeTabs").info("Вкладок SME: {}, порядок: {}, скрыто: {}, дополнено вкладок: {}",
                next.size(), nextLayout.order().size(), nextLayout.hidden().size(), nextLayout.additions().size());
        invalidate();
    }

    public static Map<ResourceLocation, SmeCreativeTab> tabs() {
        return tabs;
    }

    public static CreativeLayout layout() {
        return layout;
    }

    public static ResourceLocation idOf(CreativeModeTab tab) {
        if (tab instanceof SmeCreativeTab custom) return custom.id();
        return BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
    }

    public static CreativeModeTab byId(ResourceLocation id) {
        SmeCreativeTab custom = tabs.get(id);
        if (custom != null) return custom;
        return BuiltInRegistries.CREATIVE_MODE_TAB.get(id);
    }

    public static void invalidate() {
        version++;
        CreativeModeTabsAccessor.storymodengine$setCachedParameters(null);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof CreativeModeInventoryScreen && minecraft.player != null) {
            LocalPlayer player = minecraft.player;
            minecraft.setScreen(new CreativeModeInventoryScreen(player, player.connection.enabledFeatures(), minecraft.options.operatorItemsTab().get()));
        }
    }

    public static boolean ensureContents() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) return false;
        boolean permissions = player.canUseGameMasterBlocks() && minecraft.options.operatorItemsTab().get();
        CreativeModeTabs.tryRebuildTabContents(player.connection.enabledFeatures(), permissions, player.level().registryAccess());
        return true;
    }

    public static synchronized List<CreativeModeTab> forgeOrder() {
        CreativeModeTabRegistry.getSortedCreativeModeTabs();
        return cachedInput;
    }

    public static synchronized List<CreativeModeTab> ordered(List<CreativeModeTab> forgeSorted) {
        if (cachedVersion == version && cachedInput.equals(forgeSorted)) return cachedOutput;
        Map<ResourceLocation, CreativeModeTab> byId = new LinkedHashMap<>();
        List<CreativeModeTab> anonymous = new ArrayList<>();
        for (CreativeModeTab tab : forgeSorted) {
            ResourceLocation id = idOf(tab);
            if (id == null) anonymous.add(tab);
            else byId.put(id, tab);
        }
        List<ResourceLocation> natural = new ArrayList<>(byId.keySet());
        for (ResourceLocation id : tabs.keySet()) {
            if (!byId.containsKey(id)) byId.put(id, tabs.get(id));
        }
        List<ResourceLocation> order = orderIds(natural, new ArrayList<>(tabs.keySet()), layout.order(), byId.keySet());
        List<CreativeModeTab> out = new ArrayList<>();
        for (ResourceLocation id : order) {
            if (layout.isHidden(id)) continue;
            CreativeModeTab tab = byId.get(id);
            if (tab != null) out.add(tab);
        }
        out.addAll(anonymous);
        cachedInput = List.copyOf(forgeSorted);
        cachedVersion = version;
        cachedOutput = Collections.unmodifiableList(out);
        return cachedOutput;
    }

    public static List<ResourceLocation> orderIds(List<ResourceLocation> natural, List<ResourceLocation> custom, List<ResourceLocation> saved, java.util.Set<ResourceLocation> known) {
        List<ResourceLocation> result = new ArrayList<>();
        for (ResourceLocation id : saved) {
            if (known.contains(id) && !result.contains(id)) result.add(id);
        }
        for (int i = 0; i < natural.size(); i++) {
            ResourceLocation id = natural.get(i);
            if (result.contains(id)) continue;
            int insertAt = 0;
            for (int j = i - 1; j >= 0; j--) {
                int index = result.indexOf(natural.get(j));
                if (index >= 0) {
                    insertAt = index + 1;
                    break;
                }
            }
            result.add(insertAt, id);
        }
        for (ResourceLocation id : custom) {
            if (!result.contains(id)) result.add(id);
        }
        return result;
    }

    static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        ResourceLocation id = event.getTabKey().location();
        if (event.getTabKey().equals(CreativeModeTabs.SEARCH)) {
            for (SmeCreativeTab tab : tabs.values()) {
                tab.rebuild(event.getParameters());
                for (ItemStack stack : tab.getSearchTabDisplayItems()) event.accept(stack.copy(), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            }
            return;
        }
        List<CreativeTabDefinition.Entry> additions = layout.additionsFor(id);
        if (additions.isEmpty()) return;
        for (ItemStack stack : CreativeTabContents.manual(additions, event.getFlags())) {
            event.accept(stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    public static boolean renderTabIcon(GuiGraphics graphics, CreativeModeTab tab, int x, int y) {
        if (!(tab instanceof SmeCreativeTab custom)) return false;
        ResourceLocation texture = custom.iconTexture();
        if (texture == null) return false;
        RenderSystem.enableBlend();
        graphics.blit(texture, x, y, 0f, 0f, 16, 16, 16, 16);
        return true;
    }
}
