package android.content;

import java.util.HashMap;
import java.util.Map;

/** Partytime lab: in-memory SharedPreferences. */
final class MemoryPreferences implements SharedPreferences {
    private final Map<String, Object> values = new HashMap<>();

    @Override
    public synchronized boolean getBoolean(String key, boolean def) {
        Object v = values.get(key);
        return v instanceof Boolean ? (Boolean) v : def;
    }

    @Override
    public Editor edit() {
        Map<String, Object> pending = new HashMap<>();
        return new Editor() {
            @Override public Editor putBoolean(String key, boolean value) { pending.put(key, value); return this; }
            @Override public void apply() { synchronized (MemoryPreferences.this) { values.putAll(pending); } }
            @Override public boolean commit() { apply(); return true; }
        };
    }
}
