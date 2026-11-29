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
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class JavaAsyncSchedulerTest {
    @Test
    void workerCanWaitForNestedWorkEvenWithOneThread() {
        try (JavaAsyncScheduler scheduler = new JavaAsyncScheduler(1)) {
            CountDownLatch releaseWorker = new CountDownLatch(1);
            AsyncScheduler.Task<Integer> parent = scheduler.submit(() -> {
                releaseWorker.await();
                return scheduler.submit(() -> 42).await();
            });
            try {
                AsyncScheduler.Task<Void> cancelled = scheduler.submit(() -> {
                    fail("Cancelled task ran");
                });
                assertTrue(cancelled.cancel(false));
                assertThrows(CancellationException.class, cancelled::await);
                releaseWorker.countDown();
                assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertEquals(42, parent.await()));
            } finally {
                parent.cancel(true);
            }
        }
    }

    @Test
    void waitsForSuccessfulAndFailedTasksInTheSameBatch() {
        try (JavaAsyncScheduler scheduler = new JavaAsyncScheduler(2)) {
            IllegalStateException first = new IllegalStateException("first");
            IllegalArgumentException second = new IllegalArgumentException("second");
            AtomicBoolean finished = new AtomicBoolean();
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> scheduler.runBatch(List.of(
                            () -> { throw first; },
                            () -> finished.set(true),
                            () -> { throw second; })));
            assertTrue(finished.get());
            assertSame(first, failure);
            assertArrayEquals(new Throwable[]{second}, failure.getSuppressed());
        }
    }
}
