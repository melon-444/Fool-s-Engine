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
package com.melon.foolsEngine.api.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;

/**
 * Schedules independent work and returns handles for its results. Tasks may run concurrently.
 * Callers are responsible for thread-safe inputs and for publishing results on the proper thread.
 * ECS structural changes and graphics calls still follow the engine's thread ownership rules.
 */
public interface AsyncScheduler {
    /** Submits work, or throws {@link RejectedExecutionException} if the scheduler cannot accept it. */
    <T> Task<T> submit(Callable<T> work);

    default Task<Void> submit(Runnable work) {
        Objects.requireNonNull(work, "work");
        return submit(() -> {
            work.run();
            return null;
        });
    }

    /**
     * Submits a batch and waits for every accepted task before returning or throwing,
     * even if a task fails, a later submission is rejected, or the caller is interrupted.
     * Interrupt status is restored, and later task failures are attached to the first failure.
     */
    default void runBatch(List<? extends Runnable> work) {
        List<? extends Runnable> batch = List.copyOf(work);
        List<Task<Void>> accepted = new ArrayList<>(batch.size());
        Throwable failure = null;
        try {
            for (Runnable item : batch) {
                accepted.add(submit(item));
            }
        } catch (RuntimeException | Error exception) {
            failure = exception;
        }

        boolean interrupted = false;
        for (Task<Void> task : accepted) {
            while (true) {
                try {
                    task.await();
                    break;
                } catch (InterruptedException exception) {
                    if (failure == null) failure = exception;
                    interrupted = true;
                } catch (ExecutionException | CancellationException exception) {
                    Throwable cause = exception instanceof ExecutionException ? exception.getCause() : exception;
                    if (failure == null) failure = cause;
                    else if (failure != cause) failure.addSuppressed(cause);
                    break;
                }
            }
        }

        if (interrupted) Thread.currentThread().interrupt();
        if (failure instanceof RuntimeException runtime) throw runtime;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new IllegalStateException("Async batch failed", failure);
    }

    interface Task<T> {
        /**
         * Waits for the result. Tasks awaiting work on the same scheduler must have acyclic
         * dependencies. Implementations may run a pending task in the waiting worker.
         *
         * @throws ExecutionException if the task failed
         * @throws InterruptedException if the wait was interrupted
         * @throws CancellationException if the task was cancelled
         */
        T await() throws InterruptedException, ExecutionException;

        /** Returns true once this handle has a result, a failure, or a cancellation. */
        boolean isDone();

        /**
         * Attempts to cancel this task. If requested, interruption of running work is
         * cooperative. A cancelled handle may become done before the work exits.
         */
        boolean cancel(boolean mayInterruptIfRunning);
    }
}
