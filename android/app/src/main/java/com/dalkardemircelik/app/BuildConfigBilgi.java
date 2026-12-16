package com.dalkardemircelik.app;

import android.content.Context;

final class BuildConfigBilgi {
    private BuildConfigBilgi() {}
    static String surum(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (Exception e) { return "?"; }
    }
}
