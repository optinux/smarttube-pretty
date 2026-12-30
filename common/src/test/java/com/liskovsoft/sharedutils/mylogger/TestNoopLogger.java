package com.liskovsoft.sharedutils.mylogger;

import java.lang.reflect.Field;

public final class TestNoopLogger {
    private static MyLogger sOriginal;

    private TestNoopLogger() {
    }

    public static void install() throws Exception {
        Field loggerField = Log.class.getDeclaredField("sLogger");
        loggerField.setAccessible(true);
        if (sOriginal == null) {
            sOriginal = (MyLogger) loggerField.get(null);
        }
        loggerField.set(null, new MyLogger() {
            @Override
            public String getLogType() {
                return "test_noop";
            }
        });
    }

    public static void restore() throws Exception {
        if (sOriginal != null) {
            Field loggerField = Log.class.getDeclaredField("sLogger");
            loggerField.setAccessible(true);
            loggerField.set(null, sOriginal);
            sOriginal = null;
        }
    }
}
