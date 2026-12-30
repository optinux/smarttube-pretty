package com.liskovsoft.smartyoutubetv2.tv.adapter.vineyard;

import android.content.Context;

import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.Presenter;
import androidx.leanback.widget.PresenterSelector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public abstract class PaginationAdapter extends ArrayObjectAdapter {
    public static final String KEY_TAG = "tag";
    public static final String KEY_ANCHOR = "anchor";
    public static final String KEY_NEXT_PAGE = "next_page";

    private Integer mNextPage;
    private Presenter mPresenter;

    private String mRowTag;
    private String mAnchor;


    public PaginationAdapter(Context context, Presenter presenter, String tag) {
        mPresenter = presenter;
        mNextPage = 1;
        mRowTag = tag;
        setPresenterSelector();
    }

    public void setTag(String tag) {
        mRowTag = tag;
    }

    public void setPresenterSelector() {
        setPresenterSelector(new PresenterSelector() {
            @Override
            public Presenter getPresenter(Object item) {
                return mPresenter;
            }
        });
    }

    public List<Object> getItems() {
        return unmodifiableList();
    }

    public void addPosts(List<?> posts) {
        if (posts == null) {
            return;
        }

        if (posts.size() > 0) {
            addAll(size(), posts);
        } else {
            mNextPage = 0;
        }
    }

    public Map<String, String> getAdapterOptions() {
        Map<String, String> map = new HashMap<>();
        map.put(KEY_TAG, mRowTag);
        map.put(KEY_ANCHOR, mAnchor);
        map.put(KEY_NEXT_PAGE, mNextPage.toString());
        return map;
    }

    public abstract void addAllItems(List<?> items);

    public abstract List<?> getAllItems();


}
