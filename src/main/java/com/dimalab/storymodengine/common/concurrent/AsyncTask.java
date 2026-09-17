package com.dimalab.storymodengine.common.concurrent;

import com.dimalab.storymodengine.api.concurrent.AsyncResult;
import com.dimalab.storymodengine.api.concurrent.AsyncShutdownException;
import com.dimalab.storymodengine.api.concurrent.CancellationToken;
import com.dimalab.storymodengine.api.concurrent.ExecutorKind;
import com.dimalab.storymodengine.api.concurrent.TaskCancelledException;
import com.dimalab.storymodengine.api.concurrent.TaskState;
import com.dimalab.storymodengine.api.concurrent.TaskTimeoutException;
import com.dimalab.storymodengine.common.concurrent.cancel.CancellationSource;
import com.dimalab.storymodengine.common.concurrent.executor.AsyncExecutors;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

public final class AsyncTask<T> {

    private final long id;
    private final String name;
    private final ExecutorKind kind;
    private final Long parentId;
    private final long createdAtNanos;
    private final CancellationSource cancellation;
    private final CompletableFuture<T> future;

    private volatile TaskState state = TaskState.PENDING;
    private volatile Long startedAtNanos;
    private volatile Long finishedAtNanos;
    private volatile boolean failureObserved;
    private volatile String errorSummary;

    private AsyncTask(String name, ExecutorKind kind, Long parentId, CancellationSource cancellation, CompletableFuture<T> future) {
        this.id = AsyncRegistry.nextId();
        this.name = name;
        this.kind = kind;
        this.parentId = parentId;
        this.createdAtNanos = System.nanoTime();
        this.cancellation = cancellation;
        this.future = future;
        cancellation.token().onCancel(() -> future.cancel(false));
        future.whenComplete(this::onSettled);
        AsyncRegistry.register(this);
    }

    static <T> AsyncTask<T> submit(ExecutorKind kind, Executor executor, Callable<T> body, CancellationToken externalToken, String name) {
        CancellationSource cancellation = CancellationSource.create();
        if (externalToken != null) {
            cancellation.linkTo(externalToken);
        }
        CompletableFuture<T> future = new CompletableFuture<>();
        AsyncTask<T> task = new AsyncTask<>(name, kind, null, cancellation, future);

        if (!AsyncExecutors.current().isAccepting()) {
            AsyncRegistry.recordRejected(kind);
            future.completeExceptionally(new AsyncShutdownException("Rejected — engine concurrency is not accepting new work"));
            return task;
        }

        CancellationToken token = cancellation.token();
        try {
            executor.execute(() -> task.runBody(body, token));
        } catch (java.util.concurrent.RejectedExecutionException e) {
            AsyncRegistry.recordRejected(kind);
            future.completeExceptionally(new AsyncShutdownException("Rejected by executor — shutting down"));
        }
        return task;
    }

    public static <T> AsyncTask<T> adopt(String name, ExecutorKind kind, CancellationSource cancellation, CompletableFuture<T> future) {
        return new AsyncTask<>(name, kind, null, cancellation, future);
    }

    private void runBody(Callable<T> body, CancellationToken token) {
        if (state == TaskState.CANCELLED || future.isDone()) {
            return;
        }
        startedAtNanos = System.nanoTime();
        state = TaskState.RUNNING;
        try {
            token.throwIfCancelled();
            T result = body.call();
            future.complete(result);
        } catch (TaskCancelledException e) {
            future.cancel(false);
        } catch (Throwable t) {
            future.completeExceptionally(t);
        }
    }

    private void onSettled(T value, Throwable throwable) {
        finishedAtNanos = System.nanoTime();
        TaskState terminal;
        if (isEffectivelyCancelled(throwable)) {
            terminal = TaskState.CANCELLED;
        } else if (throwable != null) {
            terminal = TaskState.FAILED;
            Throwable real = unwrap(throwable);
            errorSummary = real.getClass().getSimpleName() + ": " + real.getMessage();
            scheduleUnobservedFailureCheck(real);
        } else {
            terminal = TaskState.COMPLETED;
        }
        state = terminal;
        AsyncRegistry.unregister(this, terminal);
    }

    private boolean isEffectivelyCancelled(Throwable throwable) {
        return future.isCancelled() || unwrap(throwable) instanceof java.util.concurrent.CancellationException;
    }

    private void scheduleUnobservedFailureCheck(Throwable real) {
        try {
            AsyncExecutors.current().scheduled().schedule(() -> {
                if (!failureObserved) {
                    EngineLog.channel("Async").error("Unobserved failure in async task '" + name + "'", real);
                }
            }, 50, TimeUnit.MILLISECONDS);
        } catch (RuntimeException e) {
            if (!failureObserved) {
                EngineLog.channel("Async").error("Unobserved failure in async task '" + name + "'", real);
            }
        }
    }

    private static Throwable unwrap(Throwable t) {
        if (t instanceof CompletionException && t.getCause() != null) {
            return t.getCause();
        }
        return t;
    }

    public long id() {
        return id;
    }

    public String name() {
        return name;
    }

    public ExecutorKind kind() {
        return kind;
    }

    public TaskState state() {
        return state;
    }

    public boolean isDone() {
        return future.isDone();
    }

    public boolean isCancelled() {
        return state == TaskState.CANCELLED;
    }

    TaskInfo toInfo() {
        return new TaskInfo(id, name, kind, state, parentId, createdAtNanos, startedAtNanos, finishedAtNanos, errorSummary);
    }

    public void cancel() {
        cancellation.cancel();
    }

    public AsyncTask<Void> thenRun(Runnable action) {
        return derive("thenRun", executorFor(kind), ignored -> {
            action.run();
            return null;
        });
    }

    public <U> AsyncTask<U> thenApply(Function<T, U> fn) {
        return derive("thenApply", executorFor(kind), fn);
    }

    public AsyncTask<Void> thenAccept(Consumer<T> action) {
        return derive("thenAccept", executorFor(kind), value -> {
            action.accept(value);
            return null;
        });
    }

    public AsyncTask<Void> thenMain(Consumer<T> action) {
        return derive("thenMain", AsyncExecutors.current().main(), value -> {
            action.accept(value);
            return null;
        }, ExecutorKind.MAIN);
    }

    public <U> AsyncTask<U> thenAsync(Function<T, U> fn) {
        return derive("thenAsync", executorFor(ExecutorKind.CPU), fn, ExecutorKind.CPU);
    }

    public <U> AsyncTask<U> thenIo(Function<T, U> fn) {
        return derive("thenIo", executorFor(ExecutorKind.IO), fn, ExecutorKind.IO);
    }

    private <U> AsyncTask<U> derive(String stageName, Executor executor, Function<T, U> fn) {
        return derive(stageName, executor, fn, kind);
    }

    private <U> AsyncTask<U> derive(String stageName, Executor executor, Function<T, U> fn, ExecutorKind stageKind) {
        failureObserved = true;
        CancellationSource childCancellation = cancellation.createChild();
        CompletableFuture<U> derived = future.thenApplyAsync(value -> {
            childCancellation.token().throwIfCancelled();
            return fn.apply(value);
        }, executor);
        return new AsyncTask<>(name + "." + stageName, stageKind, id, childCancellation, derived);
    }

    public AsyncTask<T> onSuccess(Consumer<T> action) {
        failureObserved = true;
        future.whenComplete((value, throwable) -> {
            if (throwable == null && !future.isCancelled()) {
                action.accept(value);
            }
        });
        return this;
    }

    public AsyncTask<T> onFailure(Consumer<Throwable> action) {
        failureObserved = true;
        future.whenComplete((value, throwable) -> {
            if (throwable != null && !isEffectivelyCancelled(throwable)) {
                action.accept(unwrap(throwable));
            }
        });
        return this;
    }

    public AsyncTask<T> onCancel(Runnable action) {
        failureObserved = true;
        future.whenComplete((value, throwable) -> {
            if (isEffectivelyCancelled(throwable)) {
                action.run();
            }
        });
        return this;
    }

    public AsyncTask<T> onComplete(Consumer<AsyncResult<T>> action) {
        failureObserved = true;
        future.whenComplete((value, throwable) -> action.accept(toResult(value, throwable)));
        return this;
    }

    private AsyncResult<T> toResult(T value, Throwable throwable) {
        if (isEffectivelyCancelled(throwable)) {
            return AsyncResult.cancelled();
        }
        if (throwable != null) {
            return AsyncResult.failure(unwrap(throwable));
        }
        return AsyncResult.success(value);
    }

    public AsyncTask<T> timeout(Duration duration) {
        failureObserved = true;
        CompletableFuture<T> combined = new CompletableFuture<>();
        java.util.concurrent.atomic.AtomicBoolean timedOut = new java.util.concurrent.atomic.AtomicBoolean(false);
        CancellationSource combinedCancellation = CancellationSource.create();
        combinedCancellation.token().onCancel(this::cancel);
        ScheduledFuture<?> timeoutJob = AsyncExecutors.current().scheduled().schedule(() -> {
            if (!future.isDone() && timedOut.compareAndSet(false, true)) {
                cancel();
                combined.completeExceptionally(new TaskTimeoutException("Timed out after " + duration));
            }
        }, duration.toMillis(), TimeUnit.MILLISECONDS);
        future.whenComplete((value, throwable) -> {
            timeoutJob.cancel(false);
            if (timedOut.get()) {
                return;
            }
            if (isEffectivelyCancelled(throwable)) {
                combined.cancel(false);
            } else if (throwable != null) {
                combined.completeExceptionally(throwable);
            } else {
                combined.complete(value);
            }
        });
        return new AsyncTask<>(name + ".timeout", kind, id, combinedCancellation, combined);
    }

    public CompletableFuture<T> toCompletableFuture() {
        return future;
    }

    public T blockingGet(Duration timeout) {
        if (AsyncExecutors.current().main().isMainThread()) {
            throw new IllegalStateException("blockingGet() must never be called on the Minecraft main thread — use thenMain(...)/await instead");
        }
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        } catch (java.util.concurrent.ExecutionException e) {
            throw new RuntimeException(unwrap(e.getCause() != null ? e.getCause() : e));
        } catch (java.util.concurrent.TimeoutException e) {
            throw new TaskTimeoutException("blockingGet timed out after " + timeout);
        }
    }

    private static Executor executorFor(ExecutorKind kind) {
        AsyncExecutors executors = AsyncExecutors.current();
        return switch (kind) {
            case CPU, IO -> executors.executorFor(kind);
            case SCHEDULED -> executors.scheduled();
            case MAIN -> executors.main();
        };
    }

    @Override
    public String toString() {
        return "AsyncTask{#" + id + " " + name + " kind=" + kind + " state=" + state + "}";
    }
}
