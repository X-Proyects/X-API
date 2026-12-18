package com.fabian.xapi.event;

/**
 * Handle representing an active event subscription on an {@link XEventBus}.
 */
public interface XSubscription {

    /**
     * Unsubscribes the handler from future event dispatches.
     */
    void unsubscribe();

    /**
     * Whether this subscription is currently registered and listening.
     */
    boolean isActive();
}
