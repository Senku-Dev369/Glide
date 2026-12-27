package app.glide;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** A visible mouse pointer. It never takes touches. */
final class Cursor extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final WindowManager windows;
    private final WindowManager.LayoutParams place;
    private final int size;
    private float x, y;
    private boolean pressed;
    private int moves;

    Cursor(Context c) {
        super(c);
        windows = c.getSystemService(WindowManager.class);
        size = Ui.dp(c, 56);
        place = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        place.gravity = Gravity.TOP | Gravity.LEFT;
        place.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        x = c.getResources().getDisplayMetrics().widthPixels / 2f;
        y = c.getResources().getDisplayMetrics().heightPixels / 2f;
        position();
        place.windowAnimations = 0;
        windows.addView(this, place);
    }

    /** The pointer tip sits in the middle of the window. */
    private void position() {
        place.x = (int) x - size / 2;
        place.y = (int) y - size / 2;
    }

    /** Time a hand would need: longer for longer distances. */
    long travelTime(float toX, float toY) {
        return (long) Math.min(900, 250 + Math.hypot(toX - x, toY - y) * 0.45);
    }

    /** Moves along a curve, frame by frame, so it works even with system animations off. */
    void moveTo(float toX, float toY, long ms) {
        float fromX = x, fromY = y;
        float bend = (float) (Math.random() - 0.5) * 0.45f;
        float midX = (fromX + toX) / 2 - (toY - fromY) * bend;
        float midY = (fromY + toY) / 2 + (toX - fromX) * bend;
        long start = SystemClock.uptimeMillis();
        int move = ++moves;
        post(new Runnable() {
            @Override
            public void run() {
                if (move != moves || !isAttachedToWindow()) return;
                float t = Math.min(1f, (SystemClock.uptimeMillis() - start) / (float) ms);
                // Fast in the middle, gentle at both ends.
                float f = t * t * t * (t * (t * 6 - 15) + 10);
                float g = 1 - f;
                x = g * g * fromX + 2 * g * f * midX + f * f * toX;
                y = g * g * fromY + 2 * g * f * midY + f * f * toY;
                position();
                windows.updateViewLayout(Cursor.this, place);
                if (t < 1) postDelayed(this, 16);
            }
        });
    }

    void press(boolean down) {
        pressed = down;
        invalidate();
    }

    void remove() {
        if (isAttachedToWindow()) windows.removeView(this);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float m = size / 2f, u = size / 56f;
        if (pressed) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x777C5CFF);
            canvas.drawCircle(m, m, 22 * u, paint);
        }
        Path p = new Path();
        p.moveTo(m, m);
        p.lineTo(m, m + 24 * u);
        p.lineTo(m + 6 * u, m + 18 * u);
        p.lineTo(m + 11 * u, m + 27 * u);
        p.lineTo(m + 16 * u, m + 24 * u);
        p.lineTo(m + 11 * u, m + 16 * u);
        p.lineTo(m + 19 * u, m + 16 * u);
        p.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        canvas.drawPath(p, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * u);
        paint.setColor(Ui.VIOLET);
        canvas.drawPath(p, paint);
    }
}
