package com.hsbcpulse.cashbook.pro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** 横向条形图（纯 Canvas）：左侧标签 + 条形 + 右侧数值。用于「最佳回赠场景」展示。 */
public class HBarChartView extends View {

    private String[] labels = new String[0];
    private double[] values = new double[0];
    private String[] valueTexts = new String[0];
    private int barColor = 0xFFDB0011;
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Paint.FontMetrics fm = new Paint.FontMetrics();

    public HBarChartView(Context context) {
        super(context);
        labelPaint.setColor(0xFF333333);
        valuePaint.setColor(0xFF333333);
        valuePaint.setFakeBoldText(true);
        barPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(0xFFF0F0F0);
    }

    public void setData(String[] labels, double[] values, String[] valueTexts, int color) {
        this.labels = labels == null ? new String[0] : labels;
        this.values = values == null ? new double[0] : values;
        this.valueTexts = valueTexts == null ? new String[0] : valueTexts;
        this.barColor = color;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int rowH = dp(34);
        int h = Math.max(1, labels.length) * rowH + dp(4);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int rowH = dp(34);
        float textSize = dp(11);
        labelPaint.setTextSize(textSize);
        valuePaint.setTextSize(textSize);
        float leftLabelW = w * 0.50f;
        float valueW = dp(52);
        float barLeft = leftLabelW + dp(4);
        float barRight = w - valueW - dp(4);
        double max = 0;
        for (double v : values) if (v > max) max = v;
        if (max <= 0) max = 1;

        for (int i = 0; i < labels.length; i++) {
            float top = i * rowH;
            float cy = top + rowH / 2f;
            labelPaint.getFontMetrics(fm);
            float baseY = cy - (fm.ascent + fm.descent) / 2f;

            String label = labels[i] == null ? "" : labels[i];
            // 超长标签截断
            float maxLabelW = leftLabelW - dp(4);
            if (labelPaint.measureText(label) > maxLabelW) {
                while (label.length() > 1 && labelPaint.measureText(label + "…") > maxLabelW) {
                    label = label.substring(0, label.length() - 1);
                }
                label = label + "…";
            }
            canvas.drawText(label, 0, baseY, labelPaint);

            float barH = dp(12);
            float barTop = cy - barH / 2f;
            rect.set(barLeft, barTop, barRight, barTop + barH);
            canvas.drawRoundRect(rect, dp(6), dp(6), bgPaint);
            double ratio = max > 0 ? values[i] / max : 0;
            if (ratio > 0) {
                float fillW = Math.max(dp(4), (float) ((barRight - barLeft) * ratio));
                rect.set(barLeft, barTop, barLeft + fillW, barTop + barH);
                barPaint.setColor(barColor);
                canvas.drawRoundRect(rect, dp(6), dp(6), barPaint);
            }
            String vt = i < valueTexts.length ? valueTexts[i] : "";
            canvas.drawText(vt, barRight + dp(4), baseY, valuePaint);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
