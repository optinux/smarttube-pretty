package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.styled;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.widget.ProgressBar;
import androidx.annotation.RequiresApi;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

/**
 * M3 pill-rounded watched-progress bar for video cards (2dp pill caps on a 4dp bar)
 * with theme-aware {@code m3Primary} active indicator and subtle translucent track.
 */
public class CardProgressBar extends ProgressBar {
    private static final float CAP_RADIUS_DP = 2f;
    private static final int TRACK_ALPHA = 56;

    private final Paint mTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mProgressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mTrackRect = new RectF();
    private final RectF mProgressRect = new RectF();
    private float mCapRadiusPx;

    public CardProgressBar(Context context) {
        super(context, null, R.attr.cardProgressStyle);
        init(context);
    }

    public CardProgressBar(Context context, AttributeSet attrs) {
        super(context, attrs, R.attr.cardProgressStyle);
        init(context);
    }

    public CardProgressBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, R.attr.cardProgressStyle);
        init(context);
    }

    @RequiresApi(api = 21)
    public CardProgressBar(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, R.attr.cardProgressStyle, defStyleRes);
        init(context);
    }

    private void init(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        mCapRadiusPx = CAP_RADIUS_DP * density;

        int primaryColor = ViewUtil.getThemeColor(context, R.attr.m3Primary, R.color.m3_grey_primary);
        int onSurfaceColor = ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.m3_on_surface);

        mTrackPaint.setStyle(Paint.Style.FILL);
        mTrackPaint.setColor(ColorUtils.setAlphaComponent(onSurfaceColor, TRACK_ALPHA));

        mProgressPaint.setStyle(Paint.Style.FILL);
        mProgressPaint.setColor(primaryColor);
    }

    @Override
    protected synchronized void onDraw(Canvas canvas) {
        if (isIndeterminate()) {
            super.onDraw(canvas);
            return;
        }
        int left = getPaddingLeft();
        int top = getPaddingTop();
        int right = getWidth() - getPaddingRight();
        int bottom = getHeight() - getPaddingBottom();
        int width = right - left;
        int height = bottom - top;
        if (width <= 0 || height <= 0) {
            return;
        }

        float radius = Math.min(mCapRadiusPx, height * 0.5f);
        mTrackRect.set(left, top, right, bottom);
        canvas.drawRoundRect(mTrackRect, radius, radius, mTrackPaint);

        int max = getMax();
        int progress = getProgress();
        if (max > 0 && progress > 0) {
            float fraction = Math.min(1f, (float) progress / (float) max);
            float fillWidth = Math.min(width, Math.max(width * fraction, radius * 2f));
            boolean isRtl = ViewCompat.getLayoutDirection(this) == ViewCompat.LAYOUT_DIRECTION_RTL;
            if (isRtl) {
                mProgressRect.set(right - fillWidth, top, right, bottom);
            } else {
                mProgressRect.set(left, top, left + fillWidth, bottom);
            }
            canvas.drawRoundRect(mProgressRect, radius, radius, mProgressPaint);
        }
    }
}
