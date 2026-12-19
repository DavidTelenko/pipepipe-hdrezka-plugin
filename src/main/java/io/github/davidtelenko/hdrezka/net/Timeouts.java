package io.github.davidtelenko.hdrezka.net;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Bounds calls to the host downloader, which exposes no timeout parameter. */
final class Timeouts {
    private static final ExecutorService POOL = Executors.newCachedThreadPool(r -> {
        final Thread t = new Thread(r, "rezka-timeout");
        t.setDaemon(true);
        return t;
    });

    private Timeouts() {
    }

    /** @return the call's result, or {@code null} when it failed or timed out. */
    static <T> T callOrNull(final Callable<T> call, final long millis) {
        final Future<T> future = POOL.submit(call);
        try {
            return future.get(millis, TimeUnit.MILLISECONDS);
        } catch (final TimeoutException | ExecutionException e) {
            future.cancel(true);
            return null;
        } catch (final InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            return null;
        }
    }
}
