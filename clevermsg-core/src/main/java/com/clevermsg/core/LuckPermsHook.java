package com.clevermsg.core;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.luckperms.api.query.QueryOptions;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Optional, soft hook into the LuckPerms API (identical on Velocity and
 * Paper/Purpur). All references to LuckPerms types live inside this class, so
 * CleverMSG still loads fine when LuckPerms is absent -
 * {@link #createIfPresent} never touches a LuckPerms class unless the plugin
 * is installed.
 */
public final class LuckPermsHook {

    private final LuckPerms api;

    private LuckPermsHook(LuckPerms api) {
        this.api = api;
    }

    /**
     * @param pluginLoaded pass {@code true} if LuckPerms is installed on the platform
     */
    @Nullable
    public static LuckPermsHook createIfPresent(boolean pluginLoaded, CoreLogger logger) {
        if (!pluginLoaded) {
            logger.info("LuckPerms not found - rank prefixes will not be shown (this is fine).");
            return null;
        }
        try {
            return new LuckPermsHook(LuckPermsProvider.get());
        } catch (Throwable t) {
            logger.warn("LuckPerms is installed but its API could not be reached (" + t + "). "
                    + "Rank prefixes will not be shown.");
            return null;
        }
    }

    /** Returns the raw prefix metadata for {@code uuid}, or null if unavailable. */
    @Nullable
    public String prefix(UUID uuid) {
        try {
            User user = api.getUserManager().getUser(uuid);
            if (user == null) {
                return null;
            }
            return user.getCachedData().getMetaData(QueryOptions.defaultContextualOptions()).getPrefix();
        } catch (Throwable t) {
            return null;
        }
    }
}
