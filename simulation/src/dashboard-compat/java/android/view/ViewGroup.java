package android.view;

/** Partytime lab: stand-in so Panels' code links. Never shown on the desktop. */
public class ViewGroup extends View {
    public ViewGroup() {}
    public ViewGroup(android.content.Context context) { super(context); }

    public static class LayoutParams {
        public static final int MATCH_PARENT = -1;
        public static final int WRAP_CONTENT = -2;
        public LayoutParams(int width, int height) {}
    }
}
