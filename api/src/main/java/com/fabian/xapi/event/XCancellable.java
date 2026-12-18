package com.fabian.xapi.event;

/**
 * Interface implemented by {@link XEvent} instances that can be cancelled.
 */
public interface XCancellable {

    boolean isCancelled();

    void setCancelled(boolean cancelled);
}
