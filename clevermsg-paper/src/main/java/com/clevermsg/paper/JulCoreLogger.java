package com.clevermsg.paper;

import com.clevermsg.core.CoreLogger;

import java.util.logging.Logger;

/** Adapts java.util.logging (Bukkit's logger) to the core logger facade. */
final class JulCoreLogger implements CoreLogger {

    private final Logger delegate;

    JulCoreLogger(Logger delegate) {
        this.delegate = delegate;
    }

    @Override
    public void info(String message) {
        delegate.info(message);
    }

    @Override
    public void warn(String message) {
        delegate.warning(message);
    }

    @Override
    public void error(String message) {
        delegate.severe(message);
    }
}
