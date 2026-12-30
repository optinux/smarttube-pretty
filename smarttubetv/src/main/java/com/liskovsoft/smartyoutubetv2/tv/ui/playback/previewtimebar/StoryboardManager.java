package com.liskovsoft.smartyoutubetv2.tv.ui.playback.previewtimebar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.os.Build.VERSION;
import android.util.SparseArray;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.collection.ArraySet;
import com.bumptech.glide.Glide;
import com.bumptech.glide.Priority;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.DecodeFormat;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.request.transition.Transition;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard.Size;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import io.reactivex.disposables.Disposable;

import java.io.File;
import java.util.Set;

public class StoryboardManager {
    private static final String TAG = StoryboardManager.class.getSimpleName();
    private static final int MAX_PRELOADED_IMAGES = 3;
    private static final int DIRECTION_RIGHT = 0;
    private static final int DIRECTION_LEFT = 1;
    private final MediaItemService mMediaItemService;
    private final Context mContext;
    private long mLengthMs;
    private boolean mCacheSheets;
    private MediaItemStoryboard mStoryboard;
    private Disposable mFormatAction;
    private long[] mSeekPositions;
    private int mCurrentImgNum = -1;
    private final Set<Integer> mCachedImageNums = new ArraySet<>();
    private final SparseArray<CustomTarget<Bitmap>> mActiveTargets = new SparseArray<>();
    private final SparseArray<CustomTarget<File>> mActiveSheetTargets = new SparseArray<>();
    private int mSeekDirection = DIRECTION_RIGHT;

    public interface Callback {
        void onBitmapLoaded(Bitmap bitmap);
    }

    public StoryboardManager(Context context) {
        mContext = context.getApplicationContext();
        ServiceManager service = YouTubeServiceManager.instance();
        mMediaItemService = service.getMediaItemService();
    }

    public void clearTargets() {
        RequestManager glide = Glide.with(mContext);
        // Snapshot before calling glide.clear() because onLoadCleared() synchronously mutates the SparseArrays.
        int sheetCount = mActiveSheetTargets.size();
        CustomTarget<File>[] sheetTargets = sheetCount > 0 ? new CustomTarget[sheetCount] : null;
        for (int i = 0; i < sheetCount; i++) {
            sheetTargets[i] = mActiveSheetTargets.valueAt(i);
        }
        mActiveSheetTargets.clear();
        if (sheetTargets != null) {
            for (CustomTarget<File> t : sheetTargets) {
                glide.clear(t);
            }
        }

        int targetCount = mActiveTargets.size();
        CustomTarget<Bitmap>[] targets = targetCount > 0 ? new CustomTarget[targetCount] : null;
        for (int i = 0; i < targetCount; i++) {
            targets[i] = mActiveTargets.valueAt(i);
        }
        mActiveTargets.clear();
        if (targets != null) {
            for (CustomTarget<Bitmap> t : targets) {
                glide.clear(t);
            }
        }
    }

    public void init(Video video, long lengthMs) {
        clearTargets();
        mLengthMs = lengthMs;
        mSeekPositions = null;
        mStoryboard = null;
        mCachedImageNums.clear();
        mCurrentImgNum = -1;

        RxHelper.disposeActions(mFormatAction);

        if (video == null || video.isUpcoming) {
            return;
        }

        // Like video cards, avoid disk caching on Android 5.0 and older. Live sheets can change.
        mCacheSheets = VERSION.SDK_INT > 21 && !video.isLive;
        Observable<MediaItemStoryboard> storyboardObserve;

        if (video.mediaItem != null) {
            storyboardObserve = mMediaItemService.getStoryboardObserve(video.mediaItem);
        } else {
            storyboardObserve = mMediaItemService.getStoryboardObserve(video.videoId);
        }

        mFormatAction = storyboardObserve
                .subscribe(
                        storyboard -> {
                            mStoryboard = storyboard;
                            initSeekPositions();
                        },
                        error -> Log.e(TAG, "Error obtaining format info: %s", error.getMessage())
                );
    }

    private void initSeekPositions() {
        if (mLengthMs <= 0 || mStoryboard == null) {
            return;
        }

        long frameDurationMS = getFrameDurationMsAlt();

        if (frameDurationMS <= 100) {
            return;
        }

        int size = (int) (mLengthMs / frameDurationMS);
        mSeekPositions = new long[size];
        for (int i = 0; i < mSeekPositions.length; i++) {
            mSeekPositions[i] = i * (mLengthMs / mSeekPositions.length);
        }
    }

    private long getFrameDurationMsAlt() {
        if (mStoryboard == null) {
            return -1;
        }

        Size groupSize = mStoryboard.getGroupSize();

        return mStoryboard.getGroupDurationMS() / ((long) groupSize.getRowCount() * groupSize.getColCount());
    }

    public long[] getSeekPositions() {
        if (mSeekPositions == null || mSeekPositions.length < 10) {
            // Preventing from video being skipped fully
            return null;
        }

        return mSeekPositions;
    }

    public void getBitmap(int index, Callback callback) {
        if (mStoryboard == null || mSeekPositions == null || index < 0 || index >= mSeekPositions.length) {
            return;
        }

        loadPreview(index, mSeekPositions[index], callback);
    }

    private void loadPreview(int index, long currentPosition, Callback callback) {
        MediaItemStoryboard storyboard = mStoryboard;
        if (storyboard == null || storyboard.getGroupDurationMS() == 0) {
            return;
        }

        int groupNum = (int) currentPosition / storyboard.getGroupDurationMS();
        long realPosMS = currentPosition % storyboard.getGroupDurationMS();
        Size size = storyboard.getGroupSize();
        GlideThumbnailTransformation transformation =
                new GlideThumbnailTransformation(realPosMS, size.getWidth(), size.getHeight(), size.getRowCount(), size.getColCount(), size.getDurationEachMS());

        //Log.d(TAG, "Loading preview. Position: %s, groupNum: %s, groupDurationMS: %s, groupSize", currentPosition, groupNum, storyboard.getGroupDurationMS(), size);

        String url = storyboard.getGroupUrl(groupNum);
        RequestManager glide = Glide.with(mContext);

        CustomTarget<File> existingSheetTarget = mActiveSheetTargets.get(index);
        if (existingSheetTarget != null) {
            glide.clear(existingSheetTarget);
            mActiveSheetTargets.remove(index);
        }
        CustomTarget<Bitmap> existingTarget = mActiveTargets.get(index);
        if (existingTarget != null) {
            glide.clear(existingTarget);
            mActiveTargets.remove(index);
        }

        RequestBuilder<Bitmap> crop = glide
                .asBitmap()
                .load(url)
                .format(DecodeFormat.PREFER_RGB_565)
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .skipMemoryCache(true)
                .override(Target.SIZE_ORIGINAL, Target.SIZE_ORIGINAL)
                .transform(transformation);
        CustomTarget<Bitmap> target = new CustomTarget<Bitmap>() {
            @Override
            public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
                if (mActiveTargets.get(index) == this) {
                    mActiveTargets.remove(index);
                }
                if (storyboard == mStoryboard) {
                    callback.onBitmapLoaded(resource);
                }
            }

            @Override
            public void onLoadFailed(@Nullable Drawable errorDrawable) {
                if (mActiveTargets.get(index) == this) {
                    mActiveTargets.remove(index);
                }
            }

            @Override
            public void onLoadCleared(@Nullable Drawable placeholder) {
                if (mActiveTargets.get(index) == this) {
                    mActiveTargets.remove(index);
                }
            }
        };
        mActiveTargets.put(index, target);

        if (!mCacheSheets) {
            crop.into(target);
            return;
        }

        // Request the sheet without a crop so Glide can share one download across the whole row.
        CustomTarget<File> sheetTarget = new CustomTarget<File>() {
            @Override
            public void onResourceReady(@NonNull File sheet, @Nullable Transition<? super File> transition) {
                if (mActiveSheetTargets.get(index) == this) {
                    mActiveSheetTargets.remove(index);
                }
                // Decode on Glide's disk executor even while neighboring downloads occupy every source worker.
                if (storyboard == mStoryboard && mActiveTargets.get(index) == target && target.getRequest() == null) {
                    crop.clone().diskCacheStrategy(DiskCacheStrategy.DATA).onlyRetrieveFromCache(true)
                            .error(crop).into(target);
                }
            }

            @Override
            public void onLoadFailed(@Nullable Drawable errorDrawable) {
                if (mActiveSheetTargets.get(index) == this) {
                    mActiveSheetTargets.remove(index);
                }
                // Stop Glide retrying a failed sheet after resume. Clearing inside its callback is not allowed.
                Utils.post(() -> glide.clear(this));
                if (storyboard == mStoryboard && mActiveTargets.get(index) == target && target.getRequest() == null) {
                    crop.into(target);
                }
            }

            @Override
            public void onLoadCleared(@Nullable Drawable placeholder) {
                if (mActiveSheetTargets.get(index) == this) {
                    mActiveSheetTargets.remove(index);
                }
            }
        };
        mActiveSheetTargets.put(index, sheetTarget);
        glide.downloadOnly().load(url).priority(Priority.HIGH).into(sheetTarget);

        if (mCurrentImgNum != groupNum) {
            mSeekDirection = mCurrentImgNum < groupNum ? DIRECTION_RIGHT : DIRECTION_LEFT;
            mCachedImageNums.add(groupNum);
            mCurrentImgNum = groupNum;

            preloadNextImage();
        }
    }

    private void preloadNextImage() {
        if (mStoryboard == null) {
            return;
        }

        for (int i = 1; i <= MAX_PRELOADED_IMAGES; i++) {
            int imgNum = mSeekDirection == DIRECTION_RIGHT ? mCurrentImgNum + i : mCurrentImgNum - i; // get next image
            preloadImage(imgNum);
        }
    }

    private void preloadImage(int imgNum) {
        if (imgNum < 0 || (long) imgNum * mStoryboard.getGroupDurationMS() >= mLengthMs || mCachedImageNums.contains(imgNum)) {
            return;
        }

        Log.d(TAG, "Preloading storyboard image #%s", imgNum);

        mCachedImageNums.add(imgNum);

        String link = mStoryboard.getGroupUrl(imgNum);

        Glide.with(mContext)
                .downloadOnly()
                .load(link)
                .preload();
    }
}
