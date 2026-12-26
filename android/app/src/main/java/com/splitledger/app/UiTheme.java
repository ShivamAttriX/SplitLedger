package com.splitledger.app;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.view.View;

final class UiTheme {
    static String choice(Context c){return c.getSharedPreferences("splitledger-appearance",Context.MODE_PRIVATE).getString("theme","system");}
    static ThemeColors colors(Context c){String mode=choice(c);boolean night=mode.equals("dark")||(mode.equals("system")&&(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);return night?ThemeColors.dark():ThemeColors.light();}
    static void apply(Activity a){a.setTheme(colors(a).dark?R.style.AppThemeDark:R.style.AppThemeLight);}
    static void bars(Activity a){
        ThemeColors c=colors(a);
        a.getWindow().setStatusBarColor(c.dark?0xFF0B1020:0xFFEDF2FA);
        a.getWindow().setNavigationBarColor(Build.VERSION.SDK_INT>=26?(c.dark?0xFF090D1A:0xFFE8EEF8):(c.dark?c.background:0xFF141C33));
        int flags=a.getWindow().getDecorView().getSystemUiVisibility();
        if(c.dark)flags&=~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;else flags|=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if(Build.VERSION.SDK_INT>=26){if(c.dark)flags&=~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;else flags|=View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;}
        a.getWindow().getDecorView().setSystemUiVisibility(flags);
    }
    static void save(Activity a,String choice){a.getSharedPreferences("splitledger-appearance",Context.MODE_PRIVATE).edit().putString("theme",choice).apply();a.recreate();}
}
