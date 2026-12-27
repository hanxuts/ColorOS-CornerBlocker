package com.y700.cornerblock;

import android.graphics.Canvas;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

public final class CornerBlockModule extends XposedModule {
    private static final String TAG = "ColorOS-CornerBlock";
    private static final int BUILD = 4;
    private static final String SYSTEMUI_PACKAGE = "com.android.systemui";
    private static final String MANAGER_CLASS =
            "com.android.wm.shell.windowdecor.FullscreenTaskIndicatorManager";
    private static final String GUIDE_CLASS =
            "com.android.wm.shell.windowdecor.FullScreenCornerGuideTipManager";
    private static final String GUIDE_INFO_CLASS =
            "com.android.wm.shell.windowdecor.FullScreenCornerGuideTipManager$CornerTaskInfo";
    private static final String INDICATOR_VIEW_CLASS =
            "com.android.wm.shell.windowdecor.FullscreenTaskImageView";

    private final AtomicBoolean blockLogged = new AtomicBoolean(false);
    private final AtomicBoolean guideLogged = new AtomicBoolean(false);
    private final AtomicBoolean drawLogged = new AtomicBoolean(false);
    private boolean attempted = false;

    private interface Installer {
        void install() throws Throwable;
    }

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        log(Log.INFO, TAG, "loaded build=" + BUILD
                + " process=" + param.getProcessName()
                + " api=" + getApiVersion()
                + " framework=" + getFrameworkName() + " " + getFrameworkVersion());
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!SYSTEMUI_PACKAGE.equals(param.getPackageName()) || attempted) {
            return;
        }
        attempted = true;

        final ClassLoader cl = param.getClassLoader();
        try {
            install("indicator_manager", () -> hookIndicatorManager(cl));
            install("corner_guide", () -> hookCornerGuide(cl));
            install("indicator_view", () -> hookIndicatorView(cl));
            log(Log.INFO, TAG, "hooks installed build=" + BUILD);
            Log.i(TAG, "hooks installed build=" + BUILD);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "unexpected install failure", t);
            Log.e(TAG, "unexpected install failure", t);
        }
    }

    private void install(String name, Installer installer) {
        try {
            installer.install();
            log(Log.INFO, TAG, "hooked " + name);
            Log.i(TAG, "hooked " + name);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook failed " + name, t);
            Log.e(TAG, "hook failed " + name, t);
        }
    }

    private void hookIndicatorManager(ClassLoader cl) throws Throwable {
        Class<?> manager = Class.forName(MANAGER_CLASS, false, cl);
        Class<?> guide = Class.forName(GUIDE_CLASS, false, cl);
        Method guideGetInstance = guide.getDeclaredMethod("getsInstance");
        Method guidePostHideTips = guide.getDeclaredMethod("postHideTips", String.class);

        Method onTouch = manager.getDeclaredMethod(
                "onTouch", View.class, MotionEvent.class);
        hook(onTouch)
                .setId("corner_on_touch")
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    if (blockLogged.compareAndSet(false, true)) {
                        log(Log.INFO, TAG, "blocked FullscreenTaskIndicatorManager.onTouch");
                        Log.i(TAG, "blocked FullscreenTaskIndicatorManager.onTouch");
                    }
                    try {
                        Object view = chain.getArg(0);
                        if (view instanceof View) {
                            ((View) view).setAlpha(0f);
                        }
                        Object event = chain.getArg(1);
                        if (event instanceof MotionEvent
                                && ((MotionEvent) event).getActionMasked() == MotionEvent.ACTION_DOWN) {
                            Object guideInstance = guideGetInstance.invoke(null);
                            if (guideInstance != null) {
                                guidePostHideTips.invoke(guideInstance, "corner_gesture_blocked");
                            }
                        }
                    } catch (Throwable ignored) {
                        // Best-effort hiding only.
                    }
                    return false;
                });

        Method handleMotionEvent = manager.getDeclaredMethod(
                "handleMotionEvent", View.class, MotionEvent.class);
        hook(handleMotionEvent)
                .setId("corner_handle_motion")
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> false);
    }

    private void hookCornerGuide(ClassLoader cl) throws Throwable {
        Class<?> guide = Class.forName(GUIDE_CLASS, false, cl);
        Class<?> cornerInfo = Class.forName(GUIDE_INFO_CLASS, false, cl);

        Method showGuide = null;
        for (Method candidate : guide.getDeclaredMethods()) {
            if ("showGuideIfNeeded".equals(candidate.getName())
                    && candidate.getParameterCount() == 6) {
                showGuide = candidate;
                break;
            }
        }
        if (showGuide == null) {
            throw new NoSuchMethodException(GUIDE_CLASS + ".showGuideIfNeeded");
        }
        hook(showGuide)
                .setId("suppress_corner_guide")
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    if (guideLogged.compareAndSet(false, true)) {
                        log(Log.INFO, TAG, "suppressed showGuideIfNeeded");
                        Log.i(TAG, "suppressed showGuideIfNeeded");
                    }
                    return null;
                });

        // The real COUIToolTips bubble is posted from postShowTips -> showTipsInner.
        // Block both, not just showGuideIfNeeded, so no other entry point can show it.
        Method postShowTips = guide.getDeclaredMethod("postShowTips", cornerInfo);
        hook(postShowTips)
                .setId("suppress_post_show_tips")
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> null);

        Method showTipsInner = guide.getDeclaredMethod("showTipsInner", cornerInfo);
        hook(showTipsInner)
                .setId("suppress_show_tips_inner")
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> null);
    }

    private void hookIndicatorView(ClassLoader cl) throws Throwable {
        Class<?> indicatorView = Class.forName(INDICATOR_VIEW_CLASS, false, cl);

        Method onDraw = indicatorView.getDeclaredMethod("onDraw", Canvas.class);
        hook(onDraw)
                .setId("suppress_indicator_draw")
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    if (drawLogged.compareAndSet(false, true)) {
                        log(Log.INFO, TAG, "suppressed FullscreenTaskImageView.onDraw");
                        Log.i(TAG, "suppressed FullscreenTaskImageView.onDraw");
                    }
                    return null;
                });

        Method handleTouchEvent = indicatorView.getDeclaredMethod(
                "handleTouchEvent", MotionEvent.class);
        hook(handleTouchEvent)
                .setId("suppress_indicator_touch")
                .setPriority(XposedInterface.PRIORITY_HIGHEST)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> false);
    }
}
