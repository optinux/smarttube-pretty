package com.liskovsoft.smartyoutubetv2.common.app.models.data;

public class SettingsItem {
    public static final int ID_NONE = 0;
    public static final int ID_ACCOUNTS = 1;
    public static final int ID_LANGUAGE = 2;
    public static final int ID_APPEARANCE = 3;
    public static final int ID_BROWSE = 4;
    public static final int ID_SEARCH = 5;
    public static final int ID_VIDEO_AUDIO = 6;
    public static final int ID_PLAYER_CONTROLS = 7;
    public static final int ID_SUBTITLES = 8;
    public static final int ID_AFR = 9;
    public static final int ID_SPONSORBLOCK = 10;
    public static final int ID_DEARROW = 11;
    public static final int ID_CAST = 12;
    public static final int ID_REMOTE_KEYS = 13;
    public static final int ID_SYSTEM_PRIVACY = 14;
    public static final int ID_BACKUP = 15;
    public static final int ID_ABOUT = 16;

    public final int id;
    public final String title;
    public final Runnable onClick;
    public int imageResId;

    public SettingsItem(String title, Runnable onClick) {
        this(ID_NONE, title, onClick, -1);
    }

    public SettingsItem(String title, Runnable onClick, int imageResId) {
        this(ID_NONE, title, onClick, imageResId);
    }

    public SettingsItem(int id, String title, Runnable onClick, int imageResId) {
        this.id = id;
        this.title = title;
        this.onClick = onClick;
        this.imageResId = imageResId;
    }
}
