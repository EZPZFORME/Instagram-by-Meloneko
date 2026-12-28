/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.instagram.patches.story;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

import app.morphe.extension.crimera.sharedPreference.SharedPref;
import app.morphe.extension.instagram.settings.Settings;
import app.morphe.extension.shared.Utils;

/**
 * Independent Story viewer UI refresh control (formerly IG gate 90996):
 * thicker progress bar.
 */
public final class StoryViewerUiRefresh {
    private static final float THICKER_PROGRESS_SCALE = 2.5f;
    private static final WeakHashMap<Activity, Watcher> watchers = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> progressBars = new WeakHashMap<>();
    private static final WeakHashMap<View, float[]> originalScales = new WeakHashMap<>();
    private static final WeakHashMap<ViewGroup, boolean[]> originalClips = new WeakHashMap<>();
    private static boolean registered;

    private StoryViewerUiRefresh() {
    }

    public static void register() {
        if (registered) return;
        try {
            Context ctx = Utils.getContext();
            if (ctx == null) return;
            Context appCtx = ctx.getApplicationContext();
            if (!(appCtx instanceof Application)) return;
            registered = true;
            ((Application) appCtx).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityStarted(Activity activity) {
                    if (activity.getClass().getName().startsWith("com.instagram.")) {
                        watch(activity);
                    }
                }

                @Override
                public void onActivityResumed(Activity activity) {
                    if (activity.getClass().getName().startsWith("com.instagram.")) {
                        watch(activity);
                    }
                }

                @Override public void onActivityCreated(Activity activity, android.os.Bundle savedInstanceState) {}
                @Override public void onActivityPaused(Activity activity) {}
                @Override public void onActivityStopped(Activity activity) {}
                @Override public void onActivitySaveInstanceState(Activity activity, android.os.Bundle outState) {}
                @Override public void onActivityDestroyed(Activity activity) {}
            });
        } catch (Throwable ignored) {
        }
    }

    private static void updateProgressBars() {
        boolean enabled = false;
        try {
            enabled = SharedPref.getBooleanPref(Settings.STORIES_THICKER_PROGRESS_BAR);
        } catch (Throwable ignored) {
        }
        if (enabled) {
            for (View view : new ArrayList<>(progressBars.keySet())) {
                if (view == null) continue;
                if (!originalScales.containsKey(view)) {
                    originalScales.put(view, new float[]{view.getScaleX(), view.getScaleY()});
                }
                unclipParents(view);
                if (view.getScaleX() != 1f) view.setScaleX(1f);
                if (view.getScaleY() != THICKER_PROGRESS_SCALE) view.setScaleY(THICKER_PROGRESS_SCALE);
            }
        } else {
            for (View view : new ArrayList<>(originalScales.keySet())) {
                if (view != null) {
                    float[] scales = originalScales.get(view);
                    if (scales != null) {
                        view.setScaleX(scales[0]);
                        view.setScaleY(scales[1]);
                    }
                }
            }
            originalScales.clear();
            for (ViewGroup group : new ArrayList<>(originalClips.keySet())) {
                if (group != null) {
                    boolean[] clips = originalClips.get(group);
                    if (clips != null) {
                        group.setClipChildren(clips[0]);
                        group.setClipToPadding(clips[1]);
                    }
                }
            }
            originalClips.clear();
        }
    }

    private static void unclipParents(View view) {
        for (ViewParent parent = view.getParent(); parent instanceof ViewGroup; parent = parent.getParent()) {
            ViewGroup group = (ViewGroup) parent;
            if (!originalClips.containsKey(group)) {
                originalClips.put(group, new boolean[]{group.getClipChildren(), group.getClipToPadding()});
            }
            if (group.getClipChildren()) group.setClipChildren(false);
            if (group.getClipToPadding()) group.setClipToPadding(false);
        }
    }

    public static void watch(Activity activity) {
        if (activity == null || activity.getWindow() == null) return;
        if (watchers.containsKey(activity)) return;
        View decor = activity.getWindow().getDecorView();
        Watcher watcher = new Watcher(activity, decor);
        watchers.put(activity, watcher);
        decor.getViewTreeObserver().addOnPreDrawListener(watcher);
    }

    private static final class Watcher implements ViewTreeObserver.OnPreDrawListener {
        private final WeakReference<Activity> activityRef;
        private final WeakReference<View> decorRef;
        private final int headerContainerId;

        Watcher(Activity activity, View decor) {
            activityRef = new WeakReference<>(activity);
            decorRef = new WeakReference<>(decor);
            Resources res = activity.getResources();
            String pkg = activity.getPackageName();
            headerContainerId = res.getIdentifier("reel_viewer_header_container", "id", pkg);
        }

        @Override
        public boolean onPreDraw() {
            Activity activity = activityRef.get();
            View decor = decorRef.get();
            if (activity == null || decor == null || activity.isDestroyed()) return true;
            try {
                if (SharedPref.getBooleanPref(Settings.STORIES_THICKER_PROGRESS_BAR)) {
                    findProgressBar(decor, 0);
                }
                updateProgressBars();
            } catch (Throwable ignored) {
            }
            return true;
        }

        private void findProgressBar(View view, int depth) {
            if (view == null || depth > 40 || view.getVisibility() != View.VISIBLE) return;
            if (view.getId() == headerContainerId && view instanceof ViewGroup) {
                ViewGroup header = (ViewGroup) view;
                for (int i = 0, n = header.getChildCount(); i < n; i++) {
                    View child = header.getChildAt(i);
                    if (child == null || !child.getClass().getName().contains("ComposeView")) continue;
                    int h = child.getHeight();
                    if (h > 0 && h <= 24 && child.getWidth() > 400) {
                        progressBars.put(child, Boolean.TRUE);
                    }
                }
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0, n = group.getChildCount(); i < n; i++) {
                    findProgressBar(group.getChildAt(i), depth + 1);
                }
            }
        }
    }
}
