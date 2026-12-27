package app.glide;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = 0xFF0B0E1A, CARD = 0xFF151A2E, FIELD = 0xFF1F2540;
    static final int VIOLET = 0xFF7C5CFF, CYAN = 0xFF00C2D1, RED = 0xFFFF5470, MUTED = 0xFF9AA3C0;

    static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable round(Context c, int radius, int... colors) {
        GradientDrawable d = colors.length > 1
                ? new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors)
                : new GradientDrawable();
        if (colors.length == 1) d.setColor(colors[0]);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    static TextView text(Context c, String s, int size, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    static Button button(Context c, String label, View.OnClickListener action, int... colors) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(16);
        b.setStateListAnimator(null);
        b.setBackground(round(c, 16, colors));
        b.setOnClickListener(action);
        return b;
    }

    static void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(parent.getContext(), top);
        parent.addView(child, p);
    }
}
