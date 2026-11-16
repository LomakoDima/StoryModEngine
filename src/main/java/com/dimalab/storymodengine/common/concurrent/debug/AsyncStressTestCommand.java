package com.dimalab.storymodengine.common.concurrent.debug;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.concurrent.Async;
import com.dimalab.storymodengine.common.concurrent.AsyncDebug;
import com.dimalab.storymodengine.common.concurrent.AsyncTask;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.concurrent.atomic.AtomicInteger;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class AsyncStressTestCommand {

    private static final int DEFAULT_COUNT = 1_000;
    private static final int MAX_COUNT = 10_000;

    private AsyncStressTestCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        if (!com.dimalab.storymodengine.common.core.SmeDevCommands.enabled()) {
            return;
        }
        event.getDispatcher().register(com.dimalab.storymodengine.common.core.SmeCommandRoot.literal()
                .then(Commands.literal("async")
                        .then(Commands.literal("stresstest")
                                .executes(context -> run(context, DEFAULT_COUNT))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, MAX_COUNT))
                                        .executes(context -> run(context, IntegerArgumentType.getInteger(context, "count")))))));
    }

    private static int run(CommandContext<CommandSourceStack> context, int count) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        EngineLog.channel("Async").info("stresstest: submitting {} short-lived tasks...", count).toChat(player);

        long start = System.nanoTime();
        AtomicInteger remaining = new AtomicInteger(count);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger cancelled = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        for (int i = 0; i < count; i++) {
            AsyncTask<Integer> task = Async.supply(() -> 1 + 1);
            if (i % 10 == 0) {
                task.cancel();
            }
            task.onComplete(result -> {
                if (result.isSuccess()) {
                    succeeded.incrementAndGet();
                } else if (result.isCancelled()) {
                    cancelled.incrementAndGet();
                } else {
                    failed.incrementAndGet();
                }
                if (remaining.decrementAndGet() == 0) {
                    reportDone(player, count, start, succeeded.get(), cancelled.get(), failed.get());
                }
            });
        }
        return 1;
    }

    private static void reportDone(ServerPlayer player, int count, long startNanos, int succeeded, int cancelled, int failed) {
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
        Async.main(() -> EngineLog.channel("Async").success(
                "stresstest: {} tasks in {}ms — {} succeeded, {} cancelled, {} failed — live tasks now: {}",
                count, elapsedMs, succeeded, cancelled, failed, AsyncDebug.stats().liveTasks()
        ).toChat(player));
    }
}
