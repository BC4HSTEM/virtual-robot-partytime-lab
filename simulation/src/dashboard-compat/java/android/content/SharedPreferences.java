package android.content;

/** Partytime lab: same shape as Android's. Context hands out an in-memory one (settings last until the simulator closes). */
public interface SharedPreferences {
    boolean getBoolean(String key, boolean defValue);

    Editor edit();

    interface Editor {
        Editor putBoolean(String key, boolean value);

        void apply();

        boolean commit();
    }
}
