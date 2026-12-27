package app.glide;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;

/** A visible mouse pointer. It never takes touches. */
final class Cursor extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final WindowManager windows;
    private final WindowManager.LayoutParams place;
    private final int size;
    private float x, y;
    private boolean pressed;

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
        windows.addView(this, place);
    }

    /** The pointer tip sits in the middle of the window. */
    private void position() {
        place.x = (int) x - size / 2;
        place.y = (int) y - size / 2;
    }

    void moveTo(float toX, float toY, long ms) {
        float fromX = x, fromY = y;
        // A slight curve, like a hand moving a mouse.
        float bend = (float) (Math.random() - 0.5) * 0.35f;
        float midX = (fromX + toX) / 2 - (toY - fromY) * bend;
        float midY = (fromY + toY) / 2 + (toX - fromX) * bend;
        ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(ms);
        a.setInterpolator(new AccelerateDecelerateInterpolator());
        a.addUpdateListener(v -> {
            if (!isAttachedToWindow()) return;
            float f = (float) v.getAnimatedValue();
            float g = 1 - f;
            x = g * g * fromX + 2 * g * f * midX + f * f * toX;
            y = g * g * fromY + 2 * g * f * midY + f * f * toY;
            position();
            windows.updateViewLayout(this, place);
        });
        a.start();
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
