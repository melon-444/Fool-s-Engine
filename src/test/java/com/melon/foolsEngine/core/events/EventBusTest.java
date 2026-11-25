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
package com.melon.foolsEngine.core.events;

import static org.junit.jupiter.api.Assertions.*;

import com.melon.foolsEngine.core.annotation.InstanceBusSubscriber;
import com.melon.foolsEngine.core.annotation.SubscribeEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventBusTest {

    @BeforeEach
    void setup() {
        if (EventBus.get("SystemBus") == null) EventBus.create("SystemBus");
    }

    @InstanceBusSubscriber
    static class TestListener {
        int count;
        @SubscribeEvent
        public void on(TestEvent e) { count++; }
    }

    static class TestEvent extends Event {}

    static class NumberedEvent extends Event {
        final int number;

        NumberedEvent(int number) {
            this.number = number;
        }
    }

    @Test
    void registerAndDispatch() {
        TestListener sub = new TestListener();
        EventBus.addListener(sub);
        EventBus.get("SystemBus").emitNow(new TestEvent());
        assertEquals(1, sub.count);
    }

    @Test
    void addListenerIdempotent() {
        TestListener sub = new TestListener();
        EventBus.addListener(sub);
        EventBus.addListener(sub);
        EventBus.get("SystemBus").emitNow(new TestEvent());
        assertEquals(1, sub.count);
    }

    @Test
    void emitAndProcess() {
        TestListener sub = new TestListener();
        EventBus.addListener(sub);
        EventBus bus = EventBus.get("SystemBus");
        bus.emit(new TestEvent());
        bus.process();
        assertEquals(1, sub.count);
    }

    @Test
    void createAndGet() {
        String id = "b-" + System.nanoTime();
        EventBus.create(id);
        assertNotNull(EventBus.get(id));
    }

    @Test
    void duplicateIdThrows() {
        String id = "dup-" + System.nanoTime();
        EventBus.create(id);
        assertThrows(IllegalStateException.class, () -> EventBus.create(id));
    }

    @Test
    void typedAndAnnotatedSubscribersCanBeRemoved() {
        EventBus first = EventBus.create("first-" + System.nanoTime());
        EventBus second = EventBus.create("second-" + System.nanoTime());
        TestListener subscriber = new TestListener();
        first.registerListener(subscriber);
        second.registerListener(subscriber);
        List<Event> received = new ArrayList<>();
        EventBus.Subscription subscription = first.subscribe(Event.class, received::add);
        TestEvent event = new TestEvent();
        first.emitNow(event);
        second.emitNow(event);
        assertEquals(List.of(event), received);
        assertEquals(2, subscriber.count);

        subscription.close();
        subscription.close();
        EventBus.removeListeners(subscriber);
        first.emitNow(new TestEvent());
        second.emitNow(new TestEvent());
        assertEquals(List.of(event), received);
        assertEquals(2, subscriber.count);
    }

    @Test
    void removingAListenerSkipsItInTheCurrentDispatch() {
        EventBus bus = EventBus.create("remove-during-dispatch-" + System.nanoTime());
        TestListener subscriber = new TestListener();
        bus.subscribe(TestEvent.class, event -> EventBus.removeListeners(subscriber));
        bus.registerListener(subscriber);

        bus.emitNow(new TestEvent());
        assertEquals(0, subscriber.count);
    }

    @Test
    void queueKeepsItsOrderAfterListenerFailure() {
        EventBus bus = EventBus.create("failure-" + System.nanoTime());
        List<Integer> delivered = new ArrayList<>();
        bus.subscribe(NumberedEvent.class, event -> {
            if (event.number == 1) {
                bus.emit(new NumberedEvent(3));
                throw new IllegalArgumentException("listener failed");
            }
            delivered.add(event.number);
        });
        bus.emit(new NumberedEvent(1));
        bus.emit(new NumberedEvent(2));

        assertThrows(IllegalArgumentException.class, bus::process);
        bus.flush(1);
        assertEquals(List.of(2, 3), delivered);
    }

    @Test
    void recursiveProcessingKeepsNewEventsForNextBatch() {
        EventBus bus = EventBus.create("recursive-" + System.nanoTime());
        List<Integer> delivered = new ArrayList<>();
        bus.subscribe(NumberedEvent.class, event -> {
            delivered.add(event.number);
            if (event.number == 1) {
                bus.emit(new NumberedEvent(2));
                bus.process();
            }
        });
        bus.emit(new NumberedEvent(1));
        bus.process();
        assertEquals(List.of(1), delivered);
        bus.flush(1);
        assertEquals(List.of(1, 2), delivered);
    }

    @Test
    void concurrentProcessorsFinishTheFirstBatchBeforeStartingAnother() throws Exception {
        EventBus bus = EventBus.create("concurrent-" + System.nanoTime());
        List<Integer> delivered = new java.util.concurrent.CopyOnWriteArrayList<>();
        CountDownLatch firstHandlerStarted = new CountDownLatch(1);
        CountDownLatch releaseFirstHandler = new CountDownLatch(1);
        bus.subscribe(NumberedEvent.class, event -> {
            if (event.number == 1) {
                firstHandlerStarted.countDown();
                try {
                    assertTrue(releaseFirstHandler.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(exception);
                }
            }
            delivered.add(event.number);
        });
        bus.emit(new NumberedEvent(1));
        ExecutorService processors = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = processors.submit(bus::process);
            assertTrue(firstHandlerStarted.await(5, TimeUnit.SECONDS));
            bus.emit(new NumberedEvent(2));
            Future<?> second = processors.submit(bus::process);
            assertThrows(java.util.concurrent.TimeoutException.class, () -> second.get(100, TimeUnit.MILLISECONDS));
            releaseFirstHandler.countDown();
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
            assertEquals(List.of(1, 2), delivered);
        } finally {
            releaseFirstHandler.countDown();
            processors.shutdownNow();
        }
    }
}
