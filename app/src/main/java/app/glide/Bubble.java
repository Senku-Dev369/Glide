package app.glide;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/** The floating icon. Tap to speak, drag to move. */
final class Bubble extends View {
    static final int IDLE = 0, LISTENING = 1, WORKING = 2;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final WindowManager windows;
    private final WindowManager.LayoutParams place;
    private final Runnable tap;
    private int mode = IDLE;
    private float downX, downY;
    private int startX, startY;
    private boolean moved;

    Bubble(Context c, WindowManager windows, WindowManager.LayoutParams place, Runnable tap) {
        super(c);
        this.windows = windows;
        this.place = place;
        this.tap = tap;
        setContentDescription("Glide");
    }

    void mode(int m) {
        mode = m;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float s = getWidth(), mid = s / 2;
        int a = mode == LISTENING ? Ui.RED : Ui.VIOLET;
        int b = mode == WORKING ? Ui.VIOLET : Ui.CYAN;
        paint.setShader(null);
        paint.setColor((a & 0x00FFFFFF) | 0x55000000);
        if (mode != IDLE) {
            float pulse = (float) (Math.sin(System.currentTimeMillis() / 180.0) + 1) / 2;
            canvas.drawCircle(mid, mid, s * (0.42f + 0.08f * pulse), paint);
            postInvalidateDelayed(40);
        }
        paint.setShader(new LinearGradient(0, 0, s, s, a, b, Shader.TileMode.CLAMP));
        canvas.drawCircle(mid, mid, s * 0.4f, paint);
        paint.setShader(null);
        paint.setColor(Color.WHITE);
        Path plane = new Path();
        plane.moveTo(s * .33f, s * .32f);
        plane.lineTo(s * .74f, s * .5f);
        plane.lineTo(s * .33f, s * .68f);
        plane.lineTo(s * .40f, s * .53f);
        plane.lineTo(s * .57f, s * .5f);
        plane.lineTo(s * .40f, s * .47f);
        plane.close();
        canvas.drawPath(plane, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                startX = place.x;
                startY = place.y;
                moved = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                if (Math.abs(dx) + Math.abs(dy) > Ui.dp(getContext(), 8)) moved = true;
                if (moved) {
                    place.x = startX + (int) dx;
                    place.y = startY + (int) dy;
                    windows.updateViewLayout(this, place);
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved) tap.run();
                return true;
            default:
                return true;
        }
    }
}
