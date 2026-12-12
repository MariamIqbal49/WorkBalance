package com.workbalance.app;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.View;

import java.util.*;

public final class StatusRing extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] palette = {
        R.color.green, R.color.amber, R.color.rose, R.color.blue, R.color.purple, R.color.wb_teal
    };
    private List<Row> segments = Collections.emptyList();
    private int total;

    public StatusRing(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void bind(List<Row> rows) {
        segments = rows;
        total = 0;
        for (Row r : rows) total += r.n("total");
        setContentDescription(total + " records");
        invalidate();
    }

    int color(int index) {
        return getContext().getColor(palette[index % palette.length]);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (total == 0) return;
        float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) * 0.8f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(r * 0.29f);
        float angle = -90;
        for (int i = 0; i < segments.size(); i++) {
            float sweep = 360f * segments.get(i).n("total") / total;
            paint.setColor(color(i));
            canvas.drawArc(x - r, y - r, x + r, y + r, angle, sweep, false, paint);
            angle += sweep;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(r * 0.54f);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(getContext().getColor(R.color.wb_navy));
        canvas.drawText(
                String.valueOf(total), x, y - (paint.ascent() + paint.descent()) / 2, paint);
    }
}
