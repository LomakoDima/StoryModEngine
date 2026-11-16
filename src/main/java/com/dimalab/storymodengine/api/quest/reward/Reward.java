package com.dimalab.storymodengine.api.quest.reward;

import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.quest.QuestSystem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Consumer;

public interface Reward {

    String description();

    Flow compile();

    static Reward item(ResourceLocation itemId, int count) {
        return new Reward() {
            @Override
            public String description() {
                return count + "x " + itemId;
            }

            @Override
            public Flow compile() {
                return Flow.action(ctx -> {
                    Item item = ForgeRegistries.ITEMS.getValue(itemId);
                    if (item == null) {
                        EngineLog.channel("Quest").warn("Reward.item({}): unknown item id", itemId);
                        return;
                    }
                    giveItem(ctx.player(), new ItemStack(item, count));
                });
            }
        };
    }

    static Reward item(String itemId, int count) {
        ResourceLocation parsed = ResourceLocation.tryParse(itemId);
        if (parsed == null) {
            throw new IllegalArgumentException("Not a valid namespaced id: '" + itemId + "' — expected 'namespace:path'");
        }
        return item(parsed, count);
    }

    static Reward experience(int amount) {
        return new Reward() {
            @Override
            public String description() {
                return amount + " XP";
            }

            @Override
            public Flow compile() {
                return Flow.action(ctx -> ctx.player().giveExperiencePoints(amount));
            }
        };
    }

    static Reward command(String command) {
        return new Reward() {
            @Override
            public String description() {
                return "Run: " + command;
            }

            @Override
            public Flow compile() {
                return Flow.action(ctx -> {
                    ServerPlayer player = ctx.player();
                    player.getServer().getCommands().performPrefixedCommand(
                            player.createCommandSourceStack().withPermission(com.dimalab.storymodengine.common.core.SmeCommandRoot.PERMISSION_LEVEL),
                            command);
                });
            }
        };
    }

    static Reward action(String description, Consumer<ServerPlayer> action) {
        return new Reward() {
            @Override
            public String description() {
                return description;
            }

            @Override
            public Flow compile() {
                return Flow.action(ctx -> action.accept(ctx.player()));
            }
        };
    }

    static Reward unlockQuest(ResourceLocation questId) {
        return new Reward() {
            @Override
            public String description() {
                return "Unlocks " + questId;
            }

            @Override
            public Flow compile() {
                return Flow.action(ctx -> QuestSystem.start(ctx.player(), questId));
            }
        };
    }

    static Reward unlockQuest(String questId) {
        ResourceLocation parsed = ResourceLocation.tryParse(questId);
        if (parsed == null) {
            throw new IllegalArgumentException("Not a valid namespaced id: '" + questId + "' — expected 'namespace:path'");
        }
        return unlockQuest(parsed);
    }

    private static void giveItem(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
