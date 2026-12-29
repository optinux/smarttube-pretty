package com.liskovsoft.smartyoutubetv2.common.updater;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ScrollView;

/**
 * ScrollView that enforces a maximum height so surrounding dialog headers and action buttons
 * always remain visible on compact TV viewports.
 */
public class MaxHeightScrollView extends ScrollView {
    private int mMaxHeightPx = -1;

    public MaxHeightScrollView(Context context) {
        super(context);
    }

    public MaxHeightScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public MaxHeightScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setMaxHeightPx(int maxHeightPx) {
        if (mMaxHeightPx != maxHeightPx) {
            mMaxHeightPx = maxHeightPx;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (mMaxHeightPx > 0) {
            int mode = MeasureSpec.getMode(heightMeasureSpec);
            if (mode == MeasureSpec.UNSPECIFIED) {
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(mMaxHeightPx, MeasureSpec.AT_MOST);
            } else {
                int clampedSize = Math.min(MeasureSpec.getSize(heightMeasureSpec), mMaxHeightPx);
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(clampedSize, mode);
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
