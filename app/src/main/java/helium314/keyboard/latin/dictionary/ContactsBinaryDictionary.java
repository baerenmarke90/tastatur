/*
 * Copyright (C) 2012 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 * Changed on 2026-12-29 for this app, see NOTICE.md: reads nothing but names, and leaves nothing behind.
 */

package helium314.keyboard.latin.dictionary;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.provider.ContactsContract.Contacts;

import androidx.annotation.NonNull;

import com.android.inputmethod.latin.BinaryDictionary;

import helium314.keyboard.latin.NgramContext;
import helium314.keyboard.latin.common.Constants;
import helium314.keyboard.latin.common.FileUtils;
import helium314.keyboard.latin.common.StringUtils;
import helium314.keyboard.latin.permissions.PermissionsUtil;
import helium314.keyboard.latin.utils.ExecutorUtils;
import helium314.keyboard.latin.utils.Log;

import java.io.File;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Names from the contacts for suggestions. Only used if the user enabled it and granted the permission. */
public class ContactsBinaryDictionary extends ExpandableBinaryDictionary {
    private static final String TAG = ContactsBinaryDictionary.class.getSimpleName();
    private static final String NAME = "contacts";
    private static final int MAX_NAMES = 1000;
    private static final int MAX_NAMES_TO_KNOW = 20000;
    private static final String NOT_IN_NAME = "[^\\p{L}\\p{M}'’-]+";
    private static final int FREQUENCY = 100;
    private static final int FREQUENCY_BIGRAM = 200;

    /** The only thing this app ever reads from the contacts. */
    public static final String[] PROJECTION = { Contacts.DISPLAY_NAME_PRIMARY };

    private static final int CHECK_DELAY_SECONDS = 10;

    private ContentObserver mObserver;
    private final AtomicBoolean mCheckPending = new AtomicBoolean(false);
    private volatile boolean mClosed = false;
    /** All parts of all names in lower case, also of those that are too many for the dictionary. Null until the contacts are read. */
    private volatile Set<String> mParts = null;
    private volatile int mNamesHash = 0;

    private ContactsBinaryDictionary(final Context context, final Locale locale, final File dictFile, final String name) {
        super(context, getDictName(name, locale, dictFile), locale, Dictionary.TYPE_CONTACTS, dictFile);
        if (isAllowed(context)) {
            mObserver = new ContentObserver(null) {
                @Override
                public void onChange(final boolean self) {
                    // Android also reports calls and synchronization, often many times in a row. So wait a bit and look whether a name changed.
                    if (!mCheckPending.compareAndSet(false, true)) return;
                    ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).schedule(() -> {
                        mCheckPending.set(false);
                        if (!mClosed && readNames(mContext).hashCode() != mNamesHash) setNeedsToRecreate();
                    }, CHECK_DELAY_SECONDS, TimeUnit.SECONDS);
                }
            };
            context.getContentResolver().registerContentObserver(Contacts.CONTENT_URI, true, mObserver);
        }
        setNeedsToRecreate(); // never use names from an earlier run, they may be deleted by now
        reloadDictionaryIfRequired();
    }

    public static ContactsBinaryDictionary getDictionary(final Context context, @NonNull final Locale locale,
            final File dictFile, final String dictNamePrefix) {
        return new ContactsBinaryDictionary(context, locale, dictFile, dictNamePrefix + NAME);
    }

    public static boolean isAllowed(final Context context) {
        return PermissionsUtil.checkAllPermissionsGranted(context, Manifest.permission.READ_CONTACTS);
    }

    /** For leftovers, in case the app was stopped before {@link #close()}. */
    public static void deleteFiles(final Context context) {
        final File[] files = context.getFilesDir().listFiles((dir, name) -> name.startsWith(NAME + ".") || name.startsWith("spellcheck_" + NAME + "."));
        if (files == null) return;
        for (final File file : files) FileUtils.deleteRecursively(file);
    }

    /** The names are only on disk while they are used. */
    @Override
    public synchronized void close() {
        mClosed = true;
        if (mObserver != null) mContext.getContentResolver().unregisterContentObserver(mObserver);
        mObserver = null;
        removeBinaryDictionary();
    }

    @Override
    public void loadInitialContentsLocked() {
        if (mClosed) return; // a late reload must not write names again
        final Set<String> names = readNames(mContext);
        mParts = partsOf(names);
        mNamesHash = names.hashCode();
        int count = 0;
        for (final String name : names) {
            if (++count > MAX_NAMES) break;
            addNameLocked(name);
        }
    }

    /** Whether the word is (part of) a name, also with the s of a genitive. While we don't know yet, everything may be one. Never waits. */
    public boolean mayBeName(@NonNull final String word) {
        final Set<String> parts = mParts;
        return parts == null || isPartOfName(word, parts);
    }

    /** The same name may be written with another apostrophe, in capitals ("MÜSSIG"), with a hyphen between both names, or as in "Anna's". */
    private static String simplify(final String text) {
        return text.toLowerCase(Locale.ROOT).replace('’', '\'').replace("ß", "ss");
    }

    public static Set<String> partsOf(final Collection<String> names) {
        final Set<String> parts = new HashSet<>();
        for (final String name : names) {
            for (final String word : simplify(name).split(NOT_IN_NAME)) {
                parts.add(word);
                for (final String part : word.split("[-']")) {
                    if (part.length() > 1) parts.add(part);
                }
            }
        }
        parts.remove("");
        return parts;
    }

    public static boolean isPartOfName(final String text, final Set<String> parts) {
        for (final String word : simplify(text).split(NOT_IN_NAME)) {
            if (isPart(word, parts)) return true;
            for (final String part : word.split("[-']")) {
                if (part.length() > 1 && isPart(part, parts)) return true;
            }
        }
        return false;
    }

    private static boolean isPart(final String word, final Set<String> parts) {
        return parts.contains(word) || word.endsWith("s") && parts.contains(word.substring(0, word.length() - 1));
    }

    private static Set<String> readNames(final Context context) {
        final Set<String> names = new LinkedHashSet<>();
        if (!isAllowed(context)) return names;
        final ContentResolver resolver = context.getContentResolver();
        try (Cursor cursor = resolver.query(Contacts.CONTENT_URI, PROJECTION, null, null, Contacts.STARRED + " DESC")) {
            while (cursor != null && names.size() < MAX_NAMES_TO_KNOW && cursor.moveToNext()) {
                final String name = cursor.getString(0);
                // contacts without a name show the mail address or number instead
                if (name != null && name.indexOf(Constants.CODE_COMMERCIAL_AT) == -1) names.add(name);
            }
        } catch (final RuntimeException e) {
            Log.e(TAG, "can't read contacts", e);
        }
        return names;
    }

    /** Adds the words of a name, and that they follow each other. */
    private void addNameLocked(final String name) {
        NgramContext ngramContext = NgramContext.getEmptyPrevWordsContext(BinaryDictionary.MAX_PREV_WORD_COUNT_FOR_N_GRAM);
        for (final String word : name.split(NOT_IN_NAME)) {
            final int length = StringUtils.codePointCount(word);
            // single letters confuse the capitalization of "I"
            if (length < 2 || length > MAX_WORD_LENGTH || !Character.isLetter(word.codePointAt(0))) continue;
            runGCIfRequiredLocked(true /* mindsBlockByGC */);
            addUnigramLocked(word, FREQUENCY, null /* shortcut */, 0 /* shortcutFreq */, false /* isNotAWord */,
                    false /* isPossiblyOffensive */, BinaryDictionary.NOT_A_VALID_TIMESTAMP);
            if (ngramContext.isValid()) {
                runGCIfRequiredLocked(true /* mindsBlockByGC */);
                addNgramEntryLocked(ngramContext, word, FREQUENCY_BIGRAM, BinaryDictionary.NOT_A_VALID_TIMESTAMP);
            }
            ngramContext = ngramContext.getNextNgramContext(new NgramContext.WordInfo(word));
        }
    }
}
