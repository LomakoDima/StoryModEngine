package com.dimalab.storymodengine.common.concurrent.cancel;

import com.dimalab.storymodengine.api.concurrent.CancellationToken;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.ArrayList;
import java.util.List;

public final class CancellationSource {

    private final Object lock = new Object();
    private volatile boolean cancelled;
    private List<Runnable> callbacks;
    private List<CancellationSource> children;
    private final CancellationToken token = new TokenView();

    public static CancellationSource create() {
        return new CancellationSource();
    }

    public CancellationToken token() {
        return token;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void cancel() {
        List<Runnable> toRun;
        List<CancellationSource> toCascade;
        synchronized (lock) {
            if (cancelled) {
                return;
            }
            cancelled = true;
            toRun = callbacks;
            callbacks = null;
            toCascade = children;
            children = null;
        }
        if (toRun != null) {
            for (Runnable callback : toRun) {
                runSafely(callback);
            }
        }
        if (toCascade != null) {
            for (CancellationSource child : toCascade) {
                child.cancel();
            }
        }
    }

    public CancellationSource createChild() {
        CancellationSource child = new CancellationSource();
        synchronized (lock) {
            if (!cancelled) {
                if (children == null) {
                    children = new ArrayList<>();
                }
                children.add(child);
                return child;
            }
        }
        child.cancel();
        return child;
    }

    public void linkTo(CancellationToken external) {
        if (external == CancellationToken.NONE) {
            return;
        }
        external.onCancel(this::cancel);
    }

    private static void runSafely(Runnable callback) {
        try {
            callback.run();
        } catch (Exception e) {
            EngineLog.channel("Async").error("Cancellation callback threw", e);
        }
    }

    private final class TokenView implements CancellationToken {

        @Override
        public boolean isCancelled() {
            return CancellationSource.this.isCancelled();
        }

        @Override
        public void onCancel(Runnable callback) {
            synchronized (lock) {
                if (!cancelled) {
                    if (callbacks == null) {
                        callbacks = new ArrayList<>();
                    }
                    callbacks.add(callback);
                    return;
                }
            }
            runSafely(callback);
        }
    }
}
