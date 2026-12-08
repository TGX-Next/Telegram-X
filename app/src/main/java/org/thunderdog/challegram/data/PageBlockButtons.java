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
package org.thunderdog.challegram.data;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.util.DrawableProvider;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextColorSet;
import org.thunderdog.challegram.util.text.TextColorSets;
import org.thunderdog.challegram.util.text.TextWrapper;

import me.vkryl.core.ColorUtils;

// region @MadeByLLM("gpt-6", id = "rich-message-reader")
final class PageBlockButtons extends PageBlock {
  private final TdApi.PageBlockButtonRow row;
  private final TextWrapper[] labels;
  private final Rect[] bounds;
  private final TdlibUi.UrlOpenParameters parameters;
  private TGMessageRich message;
  private int pressed = -1;

  PageBlockButtons (ViewController<?> parent, TdApi.PageBlockButtonRow row, int level,
                    @Nullable TdlibUi.UrlOpenParameters parameters) {
    super(parent, row, level);
    this.row = row;
    this.parameters = parameters;
    labels = new TextWrapper[row.buttons.length];
    bounds = new Rect[labels.length];
    for (int i = 0; i < labels.length; i++) {
      bounds[i] = new Rect();
      labels[i] = TextWrapper.parseRichText(parent, null, row.buttons[i].text,
        Paints.robotoStyleProvider(15f), colors(row.buttons[i]), parameters,
        (wrapper, text, media) -> currentViews.invalidateContent(this));
      labels[i].setViewProvider(currentViews);
    }
  }

  private static TextColorSet colors (TdApi.InlineButton button) {
    if (button.style instanceof TdApi.ButtonStyleDanger) {
      return TextColorSets.Regular.NEGATIVE;
    }
    if (button.style instanceof TdApi.ButtonStyleSuccess) {
      return TextColorSets.Regular.SECURE;
    }
    return TextColorSets.Regular.LINK;
  }

  @Override
  protected void bindMessage (TGMessageRich source, boolean rtl) {
    message = source;
  }

  @Override
  public int getRelatedViewType () {
    return ListItem.TYPE_PAGE_BLOCK;
  }

  @Override
  protected int computeHeight (View view, int width) {
    int margin = Screen.dp(4);
    int available = Math.max(1, width - 2 * margin);
    int x = 0, y = 0, first = 0, lineHeight = 0;
    for (int i = 0; i < labels.length; i++) {
      labels[i].prepare(Math.max(1, available - Screen.dp(20)));
      int w = Math.min(available, Math.max(Screen.dp(48), labels[i].getWidth() + Screen.dp(20)));
      int h = Math.max(Screen.dp(48), labels[i].getHeight() + Screen.dp(12));
      if (x > 0 && x + w > available) {
        align(first, i, available, margin);
        y += lineHeight;
        x = 0;
        lineHeight = 0;
        first = i;
      }
      bounds[i].set(x, y, x + w, y + h);
      x += w + margin;
      lineHeight = Math.max(lineHeight, h);
    }
    align(first, labels.length, available, margin);
    return y + lineHeight;
  }

  private void align (int first, int end, int width, int margin) {
    if (end == first) {
      return;
    }
    int space = width - bounds[end - 1].right;
    int dx = row.align instanceof TdApi.PageBlockHorizontalAlignmentRight ? space :
      row.align instanceof TdApi.PageBlockHorizontalAlignmentCenter ? space / 2 : 0;
    for (int i = first; i < end; i++) {
      if (row.align == null) {
        int count = end - first;
        int offset = space / count * (i - first) + Math.min(i - first, space % count);
        bounds[i].offset(margin + offset, 0);
        bounds[i].right += space / count + (i - first < space % count ? 1 : 0);
      } else {
        bounds[i].offset(margin + dx, 0);
      }
    }
  }

  @Override
  public void requestIcons (ComplexReceiver receiver) {
    int count = 0;
    for (TextWrapper label : labels) {
      Text text = label.getCurrent();
      if (text != null) {
        int n = text.getMediaCount();
        if (n > 0) {
          text.requestMedia(receiver, count, n);
          count += n;
        }
      }
    }
    receiver.clearReceiversWithHigherKey(count);
  }

  @Override
  protected <T extends View & DrawableProvider> void drawInternal (T view, Canvas canvas,
      Receiver preview, Receiver receiver, @Nullable ComplexReceiver icons) {
    for (int i = 0; i < labels.length; i++) {
      Rect rect = bounds[i];
      TdApi.InlineButton button = row.buttons[i];
      float alpha = button.type instanceof TdApi.InlineKeyboardButtonTypeDisabled ? .5f : 1f;
      if (!(button.style instanceof TdApi.ButtonStyleLink)) {
        int tint = colors(button).defaultTextColor();
        canvas.drawRoundRect(rect.left, rect.top + Screen.dp(4), rect.right,
          rect.bottom - Screen.dp(4), Screen.dp(8), Screen.dp(8),
          Paints.fillingPaint(ColorUtils.alphaColor(i == pressed ? .24f : .12f, tint)));
      }
      int left = rect.centerX() - labels[i].getWidth() / 2;
      labels[i].draw(canvas, left, rect.centerY() - labels[i].getHeight() / 2, null, alpha, icons);
    }
  }

  @Override
  protected boolean handleTouchEvent (View view, MotionEvent event) {
    int hit = -1;
    for (int i = 0; i < bounds.length; i++) {
      if (bounds[i].contains((int) event.getX(), (int) event.getY())) {
        hit = i;
        break;
      }
    }
    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
      pressed = hit;
      view.invalidate();
      return pressed >= 0;
    }
    if (pressed < 0) {
      return false;
    }
    if (event.getActionMasked() == MotionEvent.ACTION_UP && pressed == hit && message != null) {
      message.onButtonClick(view, row.buttons[hit], parameters);
    }
    if (hit != pressed || event.getActionMasked() != MotionEvent.ACTION_MOVE) {
      pressed = -1;
      view.invalidate();
    }
    return true;
  }

  @Override protected int getContentTop () { return 0; }
  @Override protected int getContentHeight () { return getComputedHeight(); }
}
// endregion
