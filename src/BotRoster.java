package dev.erd.pulse;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

// No compile-time dependency on a fork. Read only the public Leaves BotManager API.
final class BotRoster<T> {
    // A reconnect can reuse a UUID. Retiring an old entity must not remove the new one.
    record Ref<T>(T player) {
        @Override public int hashCode() { return System.identityHashCode(player); }
        @Override public boolean equals(Object other) {
            return other instanceof Ref<?> ref && ref.player == player;
        }
    }
    private final Object server;
    private final Class<T> playerType;
    private final Method manager;
    private final Method bots;
    BotRoster(Class<?> serverApi, Object server, Class<T> playerType) throws NoSuchMethodException {
        this.server = server;
        this.playerType = playerType;
        manager = serverApi.getMethod("getBotManager");
        bots = manager.getReturnType().getMethod("getBots");
    }
    Set<Ref<T>> snapshot() throws ReflectiveOperationException {
        var current = (Collection<?>) bots.invoke(manager.invoke(server));
        var result = new HashSet<Ref<T>>();
        for (Object player : current) {
            if (player != null) result.add(new Ref<>(playerType.cast(player)));
        }
        return result;
    }
}
