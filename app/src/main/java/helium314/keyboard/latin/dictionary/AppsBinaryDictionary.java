// SPDX-License-Identifier: GPL-3.0-only
// Changed on 2026-12-30 for this app, see NOTICE.md: only while it is switched on, and leaves nothing behind.

package helium314.keyboard.latin.dictionary;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.android.inputmethod.latin.BinaryDictionary;

import helium314.keyboard.latin.NgramContext;
import helium314.keyboard.latin.common.FileUtils;
import helium314.keyboard.latin.common.StringUtils;

import java.io.File;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Names of the installed apps for suggestions. Only used if the user switched it on. */
public class AppsBinaryDictionary extends ExpandableBinaryDictionary {
    private static final String NAME = "apps";
    private static final int FREQUENCY = 100;
    private static final int FREQUENCY_BIGRAM = 200;
    /** After "The" or "Mein" an app name would be suggested all the time, after "Google" or "Deutsche" it helps. */
    private static final int MIN_LENGTH_BEFORE_NEXT_WORD = 5;

    private BroadcastReceiver mReceiver;
    private volatile boolean mClosed = false;

    private AppsBinaryDictionary(final Context context, final Locale locale, final File dictFile, final String name) {
        super(context, getDictName(name, locale, dictFile), locale, Dictionary.TYPE_APPS, dictFile);
        mReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(final Context c, final Intent intent) {
                if (!mClosed && !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) setNeedsToRecreate();
            }
        };
        final IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addDataScheme("package");
        ContextCompat.registerReceiver(context, mReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        setNeedsToRecreate(); // never use names from an earlier run, the apps may be gone by now
        reloadDictionaryIfRequired();
    }

    public static AppsBinaryDictionary getDictionary(final Context context, @NonNull final Locale locale,
            final File dictFile, final String dictNamePrefix) {
        return new AppsBinaryDictionary(context, locale, dictFile, dictNamePrefix + NAME);
    }

    /** For leftovers, in case the app was stopped before {@link #close()}. */
    public static void deleteFiles(final Context context) {
        final File[] files = context.getFilesDir().listFiles((dir, name) -> name.startsWith(NAME + "."));
        if (files == null) return;
        for (final File file : files) FileUtils.deleteRecursively(file);
    }

    /** The names are only on disk while they are used. */
    @Override
    public synchronized void close() {
        mClosed = true;
        if (mReceiver != null) mContext.unregisterReceiver(mReceiver);
        mReceiver = null;
        removeBinaryDictionary();
    }

    @Override
    public void loadInitialContentsLocked() {
        if (mClosed) return; // a late reload must not write names again
        for (final String name : readNames(mContext)) addNameLocked(name);
    }

    /** The names of the apps that can be started from the home screen, nothing else about them. */
    public static Collection<String> readNames(final Context context) {
        final PackageManager manager = context.getPackageManager();
        final Set<String> names = new LinkedHashSet<>();
        for (final ResolveInfo app : manager.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            names.add(app.loadLabel(manager).toString());
        }
        return names;
    }

    /** Adds the words of a name, and that they follow each other. */
    private void addNameLocked(final String name) {
        NgramContext ngramContext = NgramContext.getEmptyPrevWordsContext(BinaryDictionary.MAX_PREV_WORD_COUNT_FOR_N_GRAM);
        boolean suggestNext = false;
        for (final String word : name.split("[^\\p{L}\\p{M}\\p{N}'’&-]+")) {
            final int length = StringUtils.codePointCount(word);
            // single letters confuse the capitalization of "I"
            if (length < 2 || length > MAX_WORD_LENGTH || !Character.isLetter(word.codePointAt(0))) continue;
            runGCIfRequiredLocked(true /* mindsBlockByGC */);
            addUnigramLocked(word, FREQUENCY, null /* shortcut */, 0 /* shortcutFreq */, false /* isNotAWord */,
                    false /* isPossiblyOffensive */, BinaryDictionary.NOT_A_VALID_TIMESTAMP);
            if (suggestNext) {
                runGCIfRequiredLocked(true /* mindsBlockByGC */);
                addNgramEntryLocked(ngramContext, word, FREQUENCY_BIGRAM, BinaryDictionary.NOT_A_VALID_TIMESTAMP);
            }
            suggestNext = length >= MIN_LENGTH_BEFORE_NEXT_WORD;
            ngramContext = ngramContext.getNextNgramContext(new NgramContext.WordInfo(word));
        }
    }
}
