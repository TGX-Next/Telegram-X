/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package org.thunderdog.challegram.util.text;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.LruCache;

import org.scilab.forge.jlatexmath.SymbolAtom;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ru.noties.jlatexmath.JLatexMathDrawable;
import ru.noties.jlatexmath.awt.Color;

// region @MadeByLLM("gpt-6", id = "rich-message-reader")
final class RichFormula {
  private static final LruCache<String, RichFormula> cache = new LruCache<>(64);
  private static final Pattern COMMAND = Pattern.compile("\\\\([a-zA-Z]+|.)");
  private static final Set<String> LAYOUT_COMMANDS = new HashSet<>(Arrays.asList((
    "frac dfrac tfrac binom dbinom tbinom sqrt left right middle big Big bigg Bigg " +
    "limits nolimits displaystyle textstyle scriptstyle scriptscriptstyle " +
    "mathrm mathbf mathit mathsf mathtt mathcal mathbb mathfrak operatorname " +
    "text textrm textit textbf overline underline underbrace overbrace " +
    "hat widehat bar vec dot ddot tilde widetilde acute grave breve check " +
    "sin cos tan cot sec csc arcsin arccos arctan sinh cosh tanh coth " +
    "log ln exp lim limsup liminf min max inf sup det gcd mod bmod pmod " +
    "overset underset stackrel quad qquad enspace hfill " +
    ", : ; ! | { } % _ # & $ \\"
  ).split(" ")));

  private static boolean supportedCommands (String source) {
    Matcher commands = COMMAND.matcher(source);
    int count = 0;
    while (commands.find()) {
      String name = commands.group(1);
      if (++count > 256 || (!LAYOUT_COMMANDS.contains(name) &&
          !SymbolAtom.symbols.containsKey(name))) {
        return false;
      }
    }
    return true;
  }

  private final String source;
  private final JLatexMathDrawable drawable;
  final int width, height;
  private int lastColor;

  private RichFormula (String source, Paint paint) {
    this.source = source;
    JLatexMathDrawable rendered = null;
    if (source.length() <= 4096 && boundedDepth(source) && supportedCommands(source)) {
      try {
        rendered = JLatexMathDrawable.builder(source).textSize(paint.getTextSize()).build();
      } catch (RuntimeException ignored) {
        // Keep the source readable when a TeX command is unavailable.
      }
    }
    drawable = rendered;
    width = Math.max(1, rendered != null ? rendered.getIntrinsicWidth() :
      (int) Math.ceil(paint.measureText(source)));
    height = Math.max(1, rendered != null ? rendered.getIntrinsicHeight() :
      (int) Math.ceil(paint.descent() - paint.ascent()));
  }

  private static boolean boundedDepth (String source) {
    int depth = 0;
    for (int i = 0; i < source.length(); i++) {
      char ch = source.charAt(i);
      if (ch == '{' && ++depth > 64) {
        return false;
      }
      if (ch == '}') {
        depth = Math.max(0, depth - 1);
      }
    }
    return true;
  }

  static synchronized RichFormula layout (String source, Paint paint) {
    String key = paint.getTextSize() + ":" + source;
    RichFormula formula = cache.get(key);
    if (formula == null) {
      formula = new RichFormula(source, paint);
      cache.put(key, formula);
    }
    return formula;
  }

  void draw (Canvas canvas, int x, int y, int w, int h, Paint paint) {
    int save = canvas.save();
    try {
      canvas.translate(x, y);
      if (drawable != null) {
        if (paint.getColor() != lastColor) {
          lastColor = paint.getColor();
          drawable.icon().setForeground(new Color(lastColor));
        }
        drawable.setBounds(0, 0, w, h);
        drawable.draw(canvas);
      } else {
        canvas.scale((float) w / width, (float) h / height);
        canvas.drawText(source, 0f, -paint.ascent(), paint);
      }
    } finally {
      canvas.restoreToCount(save);
    }
  }
}
// endregion
