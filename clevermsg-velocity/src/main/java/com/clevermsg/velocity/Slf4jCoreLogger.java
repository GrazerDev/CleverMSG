package com.clevermsg.velocity;

import com.clevermsg.core.CoreLogger;
import org.slf4j.Logger;

/** Adapts Velocity's slf4j logger to the core logger facade. */
final class Slf4jCoreLogger implements CoreLogger {

    private final Logger delegate;

    Slf4jCoreLogger(Logger delegate) {
        this.delegate = delegate;
    }

    @Override
    public void info(String message) {
        delegate.info(message);
    }

    @Override
    public void warn(String message) {
        delegate.warn(message);
    }

    @Override
    public void error(String message) {
        delegate.error(message);
    }
}
