package com.dimalab.storymodengine.common.concurrent.example;

import com.dimalab.storymodengine.api.concurrent.CancellationToken;
import com.dimalab.storymodengine.common.concurrent.Async;
import com.dimalab.storymodengine.common.concurrent.AsyncTask;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.time.Duration;

public final class AsyncExamples {

    private AsyncExamples() {
    }

    static void basics() {
        Async.run(() -> EngineLog.channel("Async").info("background work ran"));
        AsyncTask<Integer> result = Async.supply(AsyncExamples::expensiveOperation);
        result.onSuccess(value -> EngineLog.channel("Async").info("got {}", value));
    }

    static void chaining() {
        Async.run(() -> {
        }).thenRun(() -> EngineLog.channel("Async").info("ran, then ran again"));

        Async.supply(AsyncExamples::loadData)
                .thenApply(AsyncExamples::process)
                .thenAccept(processed -> EngineLog.channel("Async").info("processed: {}", processed));
    }

    static void delay() {
        Async.delay(Duration.ofSeconds(2), () -> EngineLog.channel("Async").info("two seconds later"));
    }

    static void backgroundToMain() {
        Async.io().supply(AsyncExamples::readFromDisk)
                .thenApply(AsyncExamples::parse)
                .thenMain(parsed -> EngineLog.channel("Async").info("parsed {} on the main thread", parsed));
    }

    static void mainToBackgroundToMain() {
        Async.main().supply(AsyncExamples::readMainThreadState)
                .thenAsync(AsyncExamples::heavyWork)
                .thenMain(processed -> EngineLog.channel("Async").info("back on main with {}", processed));
    }

    static void observers() {
        Async.supply(AsyncExamples::expensiveOperation)
                .onSuccess(value -> EngineLog.channel("Async").info("succeeded: {}", value))
                .onFailure(error -> EngineLog.channel("Async").error("failed: {}", error.getMessage()))
                .onCancel(() -> EngineLog.channel("Async").warn("cancelled"));
    }

    static void cooperativeCancellation() {
        CancellationToken token = com.dimalab.storymodengine.common.concurrent.cancel.CancellationSource.create().token();
        Async.run(token, () -> {
            while (true) {
                token.throwIfCancelled();
                break;
            }
        });
    }

    static void combinators() {
        AsyncTask<Integer> a = Async.supply(() -> 1);
        AsyncTask<Integer> b = Async.supply(() -> 2);
        Async.parallel(a, b).onSuccess(list -> EngineLog.channel("Async").info("all done: {}", list));

        AsyncTask<Integer> fast = Async.supply(() -> 1);
        AsyncTask<Integer> slow = Async.supply(AsyncExamples::expensiveOperation);
        Async.race(fast, slow).onSuccess(winner -> EngineLog.channel("Async").info("winner: {}", winner));

        Async.supply(AsyncExamples::expensiveOperation)
                .timeout(Duration.ofSeconds(5))
                .onFailure(error -> EngineLog.channel("Async").error("timed out or failed: {}", error.getMessage()));
    }

    static Flow questObjectiveThatFetchesRemoteData() {
        return Flow.await(
                ctx -> Async.io().supply(AsyncExamples::readFromDisk),
                (ctx, data) -> EngineLog.channel("Async").info("Flow resumed with {} for {}", data, ctx.player().getGameProfile().getName())
        );
    }

    private static int expensiveOperation() {
        return 42;
    }

    private static String loadData() {
        return "raw";
    }

    private static String process(String raw) {
        return raw.toUpperCase();
    }

    private static String readFromDisk() {
        return "disk-data";
    }

    private static String parse(String raw) {
        return raw + "-parsed";
    }

    private static boolean readMainThreadState() {
        return true;
    }

    private static String heavyWork(boolean flag) {
        return "computed:" + flag;
    }
}
