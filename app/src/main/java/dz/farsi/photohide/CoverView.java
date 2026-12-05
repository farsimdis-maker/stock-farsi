package dz.farsi.photohide;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** A see-through layer over the whole screen that paints a grey person icon on each picture. */
public class CoverView extends View {

    private final List<Rect> covers = new ArrayList<>();
    private final List<Rect> bars = new ArrayList<>();
    private final Paint grey = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] myPos = new int[2];
    private final RectF tmp = new RectF();

    public CoverView(Context c) {
        super(c);
        grey.setColor(0xFFB0BEC5);
        white.setColor(0xFFECEFF1);
    }

    public void setCovers(List<Rect> list, List<Rect> barList) {
        if (list.equals(covers) && barList.equals(bars)) return;
        covers.clear();
        covers.addAll(list);
        bars.clear();
        bars.addAll(barList);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (covers.isEmpty() && bars.isEmpty()) return;
        getLocationOnScreen(myPos);
        for (Rect b : bars) {
            tmp.set(b.left - myPos[0], b.top - myPos[1], b.right - myPos[0], b.bottom - myPos[1]);
            canvas.drawRect(tmp, grey);
        }
        for (Rect r : covers) {
            float l = r.left - myPos[0], t = r.top - myPos[1];
            float w = r.width(), h = r.height();
            float cx = l + w / 2f, cy = t + h / 2f;
            float pad = 2f;
            boolean round = Math.abs(w - h) < 0.2f * Math.max(w, h);
            float s; // size of the person icon
            if (round) {
                float rad = Math.min(w, h) / 2f + pad;
                canvas.drawCircle(cx, cy, rad, grey);
                s = rad * 2f;
            } else {
                tmp.set(l - pad, t - pad, l + w + pad, t + h + pad);
                canvas.drawRect(tmp, grey);
                s = Math.min(w, h) * 0.8f;
            }
            // Simple person shape: head + shoulders.
            canvas.drawCircle(cx, cy - s * 0.12f, s * 0.17f, white);
            tmp.set(cx - s * 0.3f, cy + s * 0.1f, cx + s * 0.3f, cy + s * 0.55f);
            canvas.save();
            canvas.clipRect(l - pad, t - pad, l + w + pad, round ? cy + s * 0.36f : t + h + pad);
            canvas.drawOval(tmp, white);
            canvas.restore();
        }
    }
}
