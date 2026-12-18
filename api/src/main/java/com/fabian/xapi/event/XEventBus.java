package com.fabian.xapi.event;

import com.fabian.xapi.scheduler.SchedulerUtil;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Thread-safe, ultra-lightweight internal event bus for cross-plugin communication
 * across the X-Projects plugin suite.
 */
public final class XEventBus {

    private static final XEventBus GLOBAL = new XEventBus();
    private static final Comparator<RegisteredHandler<?>> HANDLER_COMPARATOR = new Comparator<RegisteredHandler<?>>() {
        @Override
        public int compare(RegisteredHandler<?> a, RegisteredHandler<?> b) {
            return Integer.compare(a.priority.getSlot(), b.priority.getSlot());
        }
    };

    private final Map<Class<? extends XEvent>, List<RegisteredHandler<?>>> handlers = new ConcurrentHashMap<>();

    public XEventBus() {
    }

    /**
     * Returns the shared global {@link XEventBus} instance.
     */
    public static XEventBus global() {
        return GLOBAL;
    }

    /**
     * Creates an isolated {@link XEventBus} instance.
     */
    public static XEventBus create() {
        return new XEventBus();
    }

    // -------------------------------------------------------------------------
    // Subscriptions
    // -------------------------------------------------------------------------

    public <T extends XEvent> XSubscription subscribe(Class<T> eventClass, Consumer<T> handler) {
        return subscribe(null, eventClass, EventPriority.NORMAL, false, handler);
    }

    public <T extends XEvent> XSubscription subscribe(Class<T> eventClass, EventPriority priority, Consumer<T> handler) {
        return subscribe(null, eventClass, priority, false, handler);
    }

    public <T extends XEvent> XSubscription subscribe(Class<T> eventClass, EventPriority priority, boolean ignoreCancelled, Consumer<T> handler) {
        return subscribe(null, eventClass, priority, ignoreCancelled, handler);
    }

    public <T extends XEvent> XSubscription subscribe(Plugin plugin, Class<T> eventClass, Consumer<T> handler) {
        return subscribe(plugin, eventClass, EventPriority.NORMAL, false, handler);
    }

    public <T extends XEvent> XSubscription subscribe(Plugin plugin,
                                                      Class<T> eventClass,
                                                      EventPriority priority,
                                                      boolean ignoreCancelled,
                                                      Consumer<T> handler) {
        if (eventClass == null || handler == null) {
            throw new IllegalArgumentException("eventClass and handler cannot be null");
        }
        EventPriority p = priority != null ? priority : EventPriority.NORMAL;
        RegisteredHandler<T> registered = new RegisteredHandler<>(this, plugin, eventClass, p, ignoreCancelled, handler);

        List<RegisteredHandler<?>> list = handlers.computeIfAbsent(eventClass, k -> new CopyOnWriteArrayList<>());
        synchronized (list) {
            list.add(registered);
            sortHandlers(list);
        }
        return registered;
    }

    // -------------------------------------------------------------------------
    // Dispatch
    // -------------------------------------------------------------------------

    /**
     * Synchronously posts an event to all registered listeners matching the event's class
     * or any implemented interfaces / superclasses, in {@link EventPriority} order.
     *
     * @param event the event to dispatch
     * @return the dispatched event (useful for inspecting mutated or cancelled state)
     */
    @SuppressWarnings("unchecked")
    public <T extends XEvent> T post(T event) {
        if (event == null) return null;

        Class<?> eventType = event.getClass();
        List<RegisteredHandler<?>> singleMatch = null;
        List<RegisteredHandler<?>> combined = null;

        for (Map.Entry<Class<? extends XEvent>, List<RegisteredHandler<?>>> entry : handlers.entrySet()) {
            if (entry.getKey().isAssignableFrom(eventType)) {
                List<RegisteredHandler<?>> list = entry.getValue();
                if (list.isEmpty()) continue;
                if (combined != null) {
                    combined.addAll(list);
                } else if (singleMatch == null) {
                    singleMatch = list;
                } else {
                    combined = new ArrayList<>(singleMatch.size() + list.size());
                    combined.addAll(singleMatch);
                    combined.addAll(list);
                    singleMatch = null;
                }
            }
        }

        List<RegisteredHandler<?>> target = combined != null ? combined : singleMatch;
        if (target == null || target.isEmpty()) {
            return event;
        }
        if (combined != null) {
            Collections.sort(combined, HANDLER_COMPARATOR);
        }

        for (RegisteredHandler<?> handler : target) {
            if (!handler.active) continue;
            if (event instanceof XCancellable && ((XCancellable) event).isCancelled() && !handler.ignoreCancelled) {
                continue;
            }
            try {
                ((RegisteredHandler<T>) handler).consumer.accept(event);
            } catch (Throwable t) {
                Plugin p = handler.plugin;
                Logger logger = p != null ? p.getLogger() : Bukkit.getLogger();
                logger.log(Level.SEVERE, "Could not pass internal event " + eventType.getSimpleName()
                        + " to " + (p != null ? p.getName() : "XEventBus"), t);
            }
        }
        return event;
    }

    /**
     * Asynchronously posts an event using {@link SchedulerUtil#runAsync(Plugin, Runnable)}.
     */
    public <T extends XEvent> void postAsync(Plugin plugin, T event) {
        postAsync(plugin, event, null);
    }

    /**
     * Asynchronously posts an event and executes a completion callback afterwards.
     */
    public <T extends XEvent> void postAsync(Plugin plugin, T event, Consumer<T> callback) {
        if (event == null) return;
        SchedulerUtil.runAsync(plugin, () -> {
            post(event);
            if (callback != null) {
                callback.accept(event);
            }
        });
    }

    // -------------------------------------------------------------------------
    // Cleanup
    // -------------------------------------------------------------------------

    /**
     * Unregisters all event listeners owned by the specified plugin.
     */
    public void unregister(Plugin plugin) {
        if (plugin == null) return;
        for (List<RegisteredHandler<?>> list : handlers.values()) {
            synchronized (list) {
                Iterator<RegisteredHandler<?>> it = list.iterator();
                while (it.hasNext()) {
                    RegisteredHandler<?> h = it.next();
                    if (plugin.equals(h.plugin)) {
                        h.active = false;
                        list.remove(h);
                    }
                }
            }
        }
    }

    public void clear() {
        for (List<RegisteredHandler<?>> list : handlers.values()) {
            synchronized (list) {
                for (RegisteredHandler<?> h : list) {
                    h.active = false;
                }
                list.clear();
            }
        }
        handlers.clear();
    }

    private void removeHandler(RegisteredHandler<?> handler) {
        List<RegisteredHandler<?>> list = handlers.get(handler.eventClass);
        if (list != null) {
            synchronized (list) {
                list.remove(handler);
            }
        }
    }

    private static void sortHandlers(List<RegisteredHandler<?>> list) {
        List<RegisteredHandler<?>> copy = new ArrayList<>(list);
        Collections.sort(copy, HANDLER_COMPARATOR);
        list.clear();
        list.addAll(copy);
    }

    private static final class RegisteredHandler<T extends XEvent> implements XSubscription {
        private final XEventBus bus;
        private final Plugin plugin;
        private final Class<T> eventClass;
        private final EventPriority priority;
        private final boolean ignoreCancelled;
        private final Consumer<T> consumer;
        private volatile boolean active = true;

        private RegisteredHandler(XEventBus bus,
                                  Plugin plugin,
                                  Class<T> eventClass,
                                  EventPriority priority,
                                  boolean ignoreCancelled,
                                  Consumer<T> consumer) {
            this.bus = bus;
            this.plugin = plugin;
            this.eventClass = eventClass;
            this.priority = priority;
            this.ignoreCancelled = ignoreCancelled;
            this.consumer = consumer;
        }

        @Override
        public void unsubscribe() {
            if (active) {
                active = false;
                bus.removeHandler(this);
            }
        }

        @Override
        public boolean isActive() {
            return active;
        }
    }
}
