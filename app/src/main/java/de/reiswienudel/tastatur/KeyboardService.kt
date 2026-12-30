// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.tastatur

import helium314.keyboard.latin.LatinIME

/**
 * Der Tastaturdienst unter eigenem Namen, die Arbeit macht [LatinIME] aus der Vorlage. Android merkt sich den Namen dieser Klasse als gewählte
 * Tastatur, er bleibt darum für immer gleich, auch wenn sich dahinter alles ändert.
 */
class KeyboardService : LatinIME()
