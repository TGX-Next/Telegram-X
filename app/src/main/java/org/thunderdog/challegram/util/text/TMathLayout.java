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
import android.graphics.Rect;
import android.graphics.Typeface;
import android.util.LruCache;

import androidx.annotation.Keep;
import androidx.annotation.Nullable;

import org.thunderdog.challegram.unsorted.AppContext;

// region @MadeByLLM("gpt-6", id = "tmath-renderer")
@Keep
final class TMathLayout {
  // TMathOpKind in tmath.h. math.cpp copies the operation data into these arrays once per layout.
  private static final int SET_COLOR = 0;
  private static final int SET_STROKE = 1;
  private static final int SET_STROKE_WIDTH = 2;
  private static final int SET_FONT = 3;
  private static final int TRANSLATE = 4;
  private static final int SCALE = 5;
  private static final int ROTATE = 6;
  private static final int ROTATE_AT = 7;
  private static final int RESET = 8;
  private static final int DRAW_CHAR = 9;
  private static final int DRAW_TEXT = 10;
  private static final int DRAW_LINE = 11;
  private static final int DRAW_RECT = 12;
  private static final int FILL_RECT = 13;
  private static final int DRAW_ROUND_RECT = 14;
  private static final int FILL_ROUND_RECT = 15;
  private static final int LAYOUT = 16;
  private static final int THEME_FOREGROUND = 0x01000000;

  private static final Paint.Cap[] strokeCaps = {
    Paint.Cap.BUTT, Paint.Cap.ROUND, Paint.Cap.SQUARE
  };
  private static final Paint.Join[] strokeJoins = {
    Paint.Join.BEVEL, Paint.Join.MITER, Paint.Join.ROUND
  };
  private static final LruCache<String, Typeface> assetFonts = new LruCache<>(32);
  private static final ThreadLocal<Scratch> scratch = ThreadLocal.withInitial(Scratch::new);

  static {
    System.loadLibrary("tmathjni");
  }

  final int width;
  final int height;
  final int cacheSize;
  private final int[] commands;
  private final float[] geometry;
  private final String[] text;
  private final Typeface[] fonts;

  private TMathLayout (
    int width,
    int height,
    int[] commands,
    float[] geometry,
    String[] text,
    String[] fontNames
  ) {
    this.width = width;
    this.height = height;
    this.commands = commands;
    this.geometry = geometry;
    this.text = text;
    fonts = new Typeface[fontNames.length];

    int bytes = 64 + 4 * (commands.length + geometry.length + text.length + fonts.length);
    for (int index = 0; index < fontNames.length; index++) {
      int codeIndex = index * 3;
      if (commands[codeIndex] == SET_FONT) {
        fonts[index] = assetFont(fontNames[index]);
      } else if (commands[codeIndex] == LAYOUT) {
        fonts[index] = systemFont(fontNames[index], commands[codeIndex + 1]);
      }
      if (text[index] != null) {
        bytes += 24 + 2 * text[index].length();
      }
    }
    cacheSize = bytes;
  }

  @Nullable
  static TMathLayout layout (String source, float textSize) {
    if (source.isEmpty() || source.length() > 4096 || !Float.isFinite(textSize) || textSize <= 0f) {
      return null;
    }
    return nativeLayout(source, textSize);
  }

  private static native TMathLayout nativeLayout (String source, float textSize);

  private static Typeface assetFont (String name) {
    Typeface font = assetFonts.get(name);
    if (font == null) {
      font = Typeface.createFromAsset(AppContext.get().getAssets(), "tmath/" + name);
      assetFonts.put(name, font);
    }
    return font;
  }

  private static Typeface systemFont (String family, int style) {
    if ("SansSerif".equalsIgnoreCase(family)) {
      family = "sans-serif";
    } else if ("Serif".equalsIgnoreCase(family)) {
      family = "serif";
    }
    return Typeface.create(family, style & Typeface.BOLD_ITALIC);
  }

  private static void measureText (String font, int style, int size, String text, float[] result) {
    Scratch state = scratch.get();
    Paint paint = state.measurePaint;
    paint.setTypeface(systemFont(font, style));
    paint.setTextSize(size);
    paint.getTextBounds(text, 0, text.length(), state.bounds);
    result[0] = state.bounds.left;
    result[1] = state.bounds.top;
    result[2] = state.bounds.width();
    result[3] = state.bounds.height();
  }

  void draw (Canvas canvas, int foreground) {
    Scratch state = scratch.get();
    Paint paint = state.drawPaint;
    paint.setColor(foreground);
    paint.setTypeface(Typeface.SANS_SERIF);
    paint.setTextSize(20f);
    paint.setStrokeWidth(1f);
    paint.setStrokeCap(Paint.Cap.ROUND);
    paint.setStrokeJoin(Paint.Join.ROUND);
    paint.setStrokeMiter(0f);

    int save = canvas.save();
    try {
      for (int index = 0; index < text.length; index++) {
        int codeIndex = index * 3;
        int kind = commands[codeIndex];
        int first = commands[codeIndex + 1];
        int second = commands[codeIndex + 2];
        int position = index * 6;
        float x = geometry[position];
        float y = geometry[position + 1];
        float third = geometry[position + 2];
        float fourth = geometry[position + 3];
        switch (kind) {
          case SET_COLOR:
            paint.setColor(resolveColor(first, foreground));
            break;
          case SET_STROKE:
            paint.setStrokeWidth(Math.max(0f, x));
            paint.setStrokeMiter(Math.max(0f, y));
            paint.setStrokeCap(enumValue(strokeCaps, first, Paint.Cap.ROUND));
            paint.setStrokeJoin(enumValue(strokeJoins, second, Paint.Join.ROUND));
            break;
          case SET_STROKE_WIDTH:
            paint.setStrokeWidth(Math.max(0f, x));
            break;
          case SET_FONT:
            paint.setTypeface(fonts[index]);
            paint.setTextSize(1f);
            break;
          case TRANSLATE:
            canvas.translate(x, y);
            break;
          case SCALE:
            canvas.scale(x, y);
            break;
          case ROTATE:
            canvas.rotate((float) Math.toDegrees(x));
            break;
          case ROTATE_AT:
            canvas.rotate((float) Math.toDegrees(x), y, third);
            break;
          case RESET:
            canvas.restoreToCount(save);
            save = canvas.save();
            break;
          case DRAW_CHAR:
            state.character[0] = (char) first;
            paint.setStyle(Paint.Style.FILL);
            canvas.drawText(state.character, 0, 1, x, y, paint);
            break;
          case DRAW_TEXT:
            paint.setStyle(Paint.Style.FILL);
            canvas.drawText(text[index], x, y, paint);
            break;
          case DRAW_LINE:
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawLine(x, y, third, fourth, paint);
            break;
          case DRAW_RECT:
          case FILL_RECT:
            paint.setStyle(kind == FILL_RECT ? Paint.Style.FILL : Paint.Style.STROKE);
            canvas.drawRect(x, y, x + third, y + fourth, paint);
            break;
          case DRAW_ROUND_RECT:
          case FILL_ROUND_RECT:
            paint.setStyle(kind == FILL_ROUND_RECT ? Paint.Style.FILL : Paint.Style.STROKE);
            canvas.drawRoundRect(x, y, x + third, y + fourth,
              geometry[position + 4], geometry[position + 5], paint);
            break;
          case LAYOUT:
            Typeface previousFont = paint.getTypeface();
            float previousSize = paint.getTextSize();
            paint.setTypeface(fonts[index]);
            paint.setTextSize(second);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawText(text[index], x, y, paint);
            paint.setTypeface(previousFont);
            paint.setTextSize(previousSize);
            break;
        }
      }
    } finally {
      canvas.restoreToCount(save);
    }
  }

  private static int resolveColor (int color, int foreground) {
    if (color == THEME_FOREGROUND) {
      return foreground;
    }
    int alpha = ((color >>> 24) * (foreground >>> 24) + 127) / 255;
    return (color & 0x00ffffff) | (alpha << 24);
  }

  private static <T> T enumValue (T[] values, int index, T fallback) {
    return index >= 0 && index < values.length ? values[index] : fallback;
  }

  private static final class Scratch {
    final Paint measurePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    final Paint drawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG |
      Paint.LINEAR_TEXT_FLAG);
    final Rect bounds = new Rect();
    final char[] character = new char[1];
  }
}
// endregion
