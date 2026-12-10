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

// region @MadeByLLM("gpt-6", id = "tmath-renderer")
final class RichFormula {
  private static final LruCache<String, RichFormula> cache = new LruCache<>(2 * 1024 * 1024) {
    @Override
    protected int sizeOf (String key, RichFormula formula) {
      return 64 + key.length() * 2 + (formula.layout != null ? formula.layout.cacheSize : 0);
    }
  };

  private final String source;
  private final TMathLayout layout;
  final int width;
  final int height;

  private RichFormula (String source, Paint paint) {
    this.source = source;
    layout = TMathLayout.layout(source, paint.getTextSize());
    width = Math.max(1, layout != null ? layout.width : (int) Math.ceil(paint.measureText(source)));
    height = Math.max(1, layout != null ? layout.height : (int) Math.ceil(paint.descent() -
      paint.ascent()));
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

  void draw (Canvas canvas, int x, int y, int width, int height, Paint paint) {
    int save = canvas.save();
    try {
      canvas.translate(x, y);
      canvas.scale((float) width / this.width, (float) height / this.height);
      if (layout != null) {
        layout.draw(canvas, paint.getColor());
      } else {
        canvas.drawText(source, 0f, -paint.ascent(), paint);
      }
    } finally {
      canvas.restoreToCount(save);
    }
  }
}
// endregion
