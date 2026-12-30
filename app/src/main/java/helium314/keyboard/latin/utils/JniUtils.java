/*
 * Copyright (C) 2012 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 * Changed on 2026-12-29 for this app, see NOTICE.md.
 */

package helium314.keyboard.latin.utils;

public final class JniUtils {
    private static final String TAG = JniUtils.class.getSimpleName();
    public static final String JNI_LIB_NAME = "jni_latinime";

    /**
     * Swipe typing does not need the closed source library of Google here, the words are recognized by Glide.kt.
     * Only the library built from the sources in this repository is ever loaded as gesture decoder in native code.
     */
    public static final boolean sHaveGestureLib = true;

    static {
        try {
            System.loadLibrary(JNI_LIB_NAME);
        } catch (UnsatisfiedLinkError ul) {
            Log.w(TAG, "Could not load native library " + JNI_LIB_NAME, ul);
        }
    }

    private JniUtils() {
        // This utility class is not publicly instantiable.
    }

    public static void loadNativeLibrary() {
        // Ensures the static initializer is called
    }
}
