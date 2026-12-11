package android.widget;

import android.view.View;
import android.view.ViewGroup;

/** Partytime lab: stand-in so Panels' code links. Never shown on the desktop. */
public class LinearLayout extends ViewGroup {
    public LinearLayout(android.content.Context context) { super(context); }
    public void addView(View child, int index) {}
    public void removeView(View view) {}
    public int getChildCount() { return 0; }
    public View getChildAt(int index) { return null; }

    public static class LayoutParams extends ViewGroup.LayoutParams {
        public LayoutParams(int width, int height) { super(width, height); }
        public void setMargins(int left, int top, int right, int bottom) {}
    }
}
