// foolsEngine - A custom 3D game engine in Java
// Copyright (C) 2026  melon_444
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see <https://www.gnu.org/licenses/>.
package com.melon.foolsEngine.core.async;

import com.melon.foolsEngine.api.util.AsyncScheduler;

import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Fixed-size JDK worker pool with a shared FIFO queue. */
public final class JavaAsyncScheduler implements AsyncScheduler, AutoCloseable {
    private final ThreadPoolExecutor executor;
    private final ThreadLocal<Boolean> worker = new ThreadLocal<>();

    public JavaAsyncScheduler(int workers) {
        AtomicInteger threadIds = new AtomicInteger();
        executor = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(),
                work -> {
                    Thread thread = new Thread(() -> {
                        worker.set(true);
                        work.run();
                    }, "FoolsEngine-Async-" + threadIds.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                });
    }

    @Override
    public <T> Task<T> submit(Callable<T> work) {
        JavaTask<T> task = new JavaTask<>(Objects.requireNonNull(work, "work"));
        executor.execute(task);
        return task;
    }

    public boolean isWorkerThread() {
        return Boolean.TRUE.equals(worker.get());
    }

    /** Stops accepting work and lets all accepted work finish. Call from outside the pool. */
    @Override
    public void close() {
        if (isWorkerThread()) {
            throw new IllegalStateException("Close the scheduler from outside its worker pool");
        }
        executor.shutdown();
        boolean interrupted = false;
        while (!executor.isTerminated()) {
            try {
                executor.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
            } catch (InterruptedException exception) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    private final class JavaTask<T> extends FutureTask<T> implements Task<T> {
        private JavaTask(Callable<T> work) {
            super(work);
        }

        @Override
        public T await() throws InterruptedException, ExecutionException {
            // Help with queued work when a worker waits on its own pool, even with a single worker.
            if (!isDone() && isWorkerThread() && executor.remove(this)) {
                run();
            }
            return get();
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            boolean cancelled = super.cancel(mayInterruptIfRunning);
            if (cancelled) executor.remove(this);
            return cancelled;
        }
    }
}
