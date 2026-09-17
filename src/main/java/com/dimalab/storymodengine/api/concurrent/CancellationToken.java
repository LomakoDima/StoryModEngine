package com.dimalab.storymodengine.api.concurrent;

public interface CancellationToken {

    CancellationToken NONE = new CancellationToken() {
        @Override
        public boolean isCancelled() {
            return false;
        }

        @Override
        public void onCancel(Runnable callback) {
        }
    };

    boolean isCancelled();

    default void throwIfCancelled() {
        if (isCancelled()) {
            throw new TaskCancelledException();
        }
    }

    void onCancel(Runnable callback);
}
