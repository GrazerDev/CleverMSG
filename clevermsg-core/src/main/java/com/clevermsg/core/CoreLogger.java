package com.clevermsg.core;

/** Minimal logging facade so the core never depends on a platform's logger. */
public interface CoreLogger {
    void info(String message);
    void warn(String message);
    void error(String message);

    /** Errors with a throwable attached. */
    default void error(String message, Throwable throwable) {
        error(message + " (" + throwable + ")");
    }
}
