package com.splitledger.app;

import android.content.Context;
import android.util.Log;
import java.lang.reflect.Method;

/**
 * Optional reflection-safe Firebase App Check initializer.
 * Activates Play Integrity (release) or Debug provider (debug) automatically
 * when built with -PenableAppCheck=true (see firebase/SETUP.md).
 * Keeps offline and unconfigured open-source forks compiling and running cleanly.
 */
final class AppCheckInit {
    private static final String TAG = "SplitLedgerAppCheck";
    private static volatile boolean initialized;

    private AppCheckInit() {}

    static void installIfAvailable(Context context) {
        if (initialized || !BuildConfig.APP_CHECK_ENABLED) return;
        synchronized (AppCheckInit.class) {
            if (initialized) return;
            try {
                Class<?> firebaseAppClass = Class.forName("com.google.firebase.FirebaseApp");
                Method initApp = firebaseAppClass.getMethod("initializeApp", Context.class);
                initApp.invoke(null, context.getApplicationContext());

                Class<?> appCheckClass = Class.forName("com.google.firebase.appcheck.FirebaseAppCheck");
                Object appCheck = appCheckClass.getMethod("getInstance").invoke(null);

                String factoryClassName = BuildConfig.DEBUG
                        ? "com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory"
                        : "com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory";
                Class<?> factoryClass = Class.forName(factoryClassName);
                Object factory = factoryClass.getMethod("getInstance").invoke(null);

                Class<?> providerInterface = Class.forName("com.google.firebase.appcheck.AppCheckProviderFactory");
                Method install = appCheckClass.getMethod("installAppCheckProviderFactory", providerInterface);
                install.invoke(appCheck, factory);
                initialized = true;
                Log.i(TAG, "Firebase App Check installed (" + (BuildConfig.DEBUG ? "debug" : "play-integrity") + ").");
            } catch (Exception ex) {
                Log.w(TAG, "Firebase App Check skipped: " + ex.getClass().getSimpleName());
            }
        }
    }

    static boolean isActive() {
        return initialized;
    }
}
