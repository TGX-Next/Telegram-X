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
 *
 * File created on 27/08/2017
 */
// region @MadeByLLM("gpt-6", id = "android13-arm64")
package org.thunderdog.challegram.component.chat;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import androidx.annotation.IntRange;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import org.thunderdog.challegram.data.PageBlock;
import org.thunderdog.challegram.data.TGMessageRich;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.SettingsAdapter;
import java.util.List;

import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.loader.gif.GifReceiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.widget.AttachDelegate;
import org.thunderdog.challegram.widget.CircleFrameLayout;

import me.vkryl.android.ViewUtils;
import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.lambda.Destroyable;


public class MessageViewGroup extends ViewGroup implements Destroyable, AttachDelegate, MessagesManager.MessageProvider {
  private static class MessageBackground extends Drawable {
    private final MessageView context;

    public MessageBackground (MessageView context) {
      this.context = context;
    }

    @Override
    public void draw (@NonNull Canvas c) {
      TGMessage msg = context.getMessage();
      if (msg != null) {
        msg.drawBackground(context, c);
      }
    }

    @Override
    public void setAlpha (@IntRange(from = 0, to = 255) int alpha) {

    }

    @Override
    public void setColorFilter (@Nullable ColorFilter colorFilter) {

    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity () {
      return PixelFormat.UNKNOWN;
    }
  }

  private MessageView messageView;
  private MessagesManager manager;
  private VideoPlayerView videoPlayerView;
  private MessageOverlayView overlayView;

  public MessageViewGroup (Context context) {
    super(context);
    setLayoutParams(new RecyclerView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
  }

  public MessageOverlayView getOverlayView () {
    return overlayView;
  }

  public void initWithView (MessageView messageView, MessagesManager manager, @Nullable ViewController<?> themeProvider) {
    this.messageView = messageView;
    messageView.setCustomMeasureDisabled(true);
    messageView.setParentMessageViewGroup(this);
    messageView.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    addView(messageView);

    this.manager = manager;

    ViewUtils.setBackground(this, new MessageBackground(messageView));

    videoPlayerView = new VideoPlayerView(getContext());
    ViewSupport.setHigherElevation(videoPlayerView, messageView, true);
    addView(videoPlayerView);

    overlayView = new MessageOverlayView(getContext()).setBoundView(messageView);
    overlayView.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    ViewSupport.setHigherElevation(overlayView, videoPlayerView, true);
    addView(overlayView);

    if (themeProvider != null) {
      themeProvider.addThemeInvalidateListener(overlayView);
    }
  }

  private RecyclerView richView;
  private SettingsAdapter richAdapter;
  private List<ListItem> richRows;

  private void bindRichContent (TGMessage message) {
    if (!(message instanceof TGMessageRich)) {
      if (richView != null && richRows != null) {
        richView.setVisibility(GONE);
        richAdapter.setItems(new ListItem[0], false);
        richRows = null;
      }
      return;
    }
    TGMessageRich rich = (TGMessageRich) message;
    if (richView == null) {
      richView = new RecyclerView(getContext()) {
        @Override
        public boolean dispatchTouchEvent (MotionEvent event) {
          if (event.getActionMasked() == MotionEvent.ACTION_DOWN &&
              manager.controller().inSelectMode()) {
            return false;
          }
          return super.dispatchTouchEvent(event);
        }

        @Override
        public boolean onTouchEvent (MotionEvent event) {
          // The conversation owns scrolling and MessageView handles taps outside interactive blocks.
          return false;
        }
      };
      richView.setLayoutParams(new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
      richView.setLayoutManager(new RichLayoutManager());
      richView.addItemDecoration(new RecyclerView.ItemDecoration() {
        @Override
        public void onDraw (@NonNull Canvas canvas, @NonNull RecyclerView parent,
                            @NonNull RecyclerView.State state) {
          TGMessage message = getMessage();
          boolean rtl = parent.getLayoutDirection() == LAYOUT_DIRECTION_RTL;
          for (int index = 0; index < parent.getChildCount(); index++) {
            View child = parent.getChildAt(index);
            PageBlock block = getRichBlock(child);
            if (block != null) {
              int edge = rtl ? child.getRight() : child.getLeft();
              block.drawListMarkers(canvas, edge, child.getTop(), rtl,
                message.getTextColorSet(), child.getAlpha());
            }
          }
        }
      });
      richView.setNestedScrollingEnabled(false);
      richView.setItemAnimator(null);
      richView.setOverScrollMode(OVER_SCROLL_NEVER);
      richAdapter = new SettingsAdapter(rich, view -> {
        if (getMessage() instanceof TGMessageRich) {
          ((TGMessageRich) getMessage()).clickRow(view);
        }
      }, rich.controller());
      richView.setAdapter(richAdapter);
      addView(richView, indexOfChild(overlayView));
    }
    richView.setVisibility(VISIBLE);
    richView.setLayoutDirection(rich.isRtlContent() ? LAYOUT_DIRECTION_RTL : LAYOUT_DIRECTION_LTR);
    if (richRows != rich.rows()) {
      richRows = rich.rows();
      richAdapter.setItems(richRows, false);
    }
  }

  @Nullable
  private static PageBlock getRichBlock (View child) {
    Object tag = child.getTag();
    Object data = tag instanceof ListItem ? ((ListItem) tag).getData() : null;
    return data instanceof PageBlock ? (PageBlock) data : null;
  }

  // The outer conversation scrolls the entire bubble. Only attach article rows near its viewport.
  private final class RichLayoutManager extends RecyclerView.LayoutManager
      implements ViewTreeObserver.OnPreDrawListener {
    private final Rect visible = new Rect();
    private int windowTop, windowBottom;

    @Override
    public RecyclerView.LayoutParams generateDefaultLayoutParams () {
      return new RecyclerView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    }

    @Override
    public void onAttachedToWindow (RecyclerView view) {
      super.onAttachedToWindow(view);
      view.getViewTreeObserver().addOnPreDrawListener(this);
    }

    @Override
    public void onDetachedFromWindow (RecyclerView view, RecyclerView.Recycler recycler) {
      view.getViewTreeObserver().removeOnPreDrawListener(this);
      super.onDetachedFromWindow(view, recycler);
    }

    @Override
    public boolean onPreDraw () {
      if (richView.getVisibility() == VISIBLE && richView.getLocalVisibleRect(visible) &&
          (visible.top < windowTop || visible.bottom > windowBottom)) {
        requestLayout();
        return false;
      }
      return true;
    }

    @Override
    public void onLayoutChildren (RecyclerView.Recycler recycler, RecyclerView.State state) {
      detachAndScrapAttachedViews(recycler);
      if (state.getItemCount() == 0 || !(getMessage() instanceof TGMessageRich)) {
        windowTop = 0;
        windowBottom = getHeight();
        return;
      }
      TGMessageRich rich = (TGMessageRich) getMessage();
      if (!richView.getLocalVisibleRect(visible)) {
        visible.set(0, 0, getWidth(), Math.min(getHeight(), Screen.getDisplayHeight()));
      }
      int margin = Math.max(1, visible.height() / 2);
      windowTop = Math.max(0, visible.top - margin);
      windowBottom = Math.min(getHeight(), visible.bottom + margin);
      int first = rich.rowAt(windowTop);
      for (int i = first; i < state.getItemCount() && rich.rowTop(i) < windowBottom; i++) {
        View child = recycler.getViewForPosition(i);
        addView(child);
        int top = rich.rowTop(i), bottom = rich.rowTop(i + 1);
        PageBlock block = getRichBlock(child);
        int indent = block != null ? TGMessageRich.listIndent(block, getWidth()) : 0;
        int left = rich.isRtlContent() ? 0 : indent;
        int right = rich.isRtlContent() ? getWidth() - indent : getWidth();
        child.measure(MeasureSpec.makeMeasureSpec(right - left, MeasureSpec.EXACTLY),
          MeasureSpec.makeMeasureSpec(bottom - top, MeasureSpec.EXACTLY));
        layoutDecorated(child, left, top, right, bottom);
      }
    }
  }

  private float swipeTranslation;

  public void setSwipeTranslation (float dx) {
    if (this.swipeTranslation != dx) {
      this.swipeTranslation = dx;
      updateTranslation();
    }
  }

  private float selectableTranslation;

  public final void setSelectableTranslation (float dx) {
    if (this.selectableTranslation != dx && manager.useBubbles()) {
      this.selectableTranslation = dx;
      updateTranslation();
    }
  }

  private void updateTranslation () {
    float dx = swipeTranslation + selectableTranslation;
    videoPlayerView.setTranslationX(dx);
    if (richView != null) {
      richView.setTranslationX(dx);
    }
    TGMessage msg = messageView.getMessage();
    if (msg != null && !(msg instanceof TGMessageRich)) {
      UI.getContext(getContext()).getRoundVideoController().onMessageTranslate(msg.getChatId(), msg.getId());
    }
  }

  public ViewGroup getVideoPlayerView () {
    return videoPlayerView;
  }

  @Override
  public TGMessage getMessage () {
    return messageView.getMessage();
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    int width = MeasureSpec.getSize(widthMeasureSpec);
    if (width == 0) {
      measureChildren(widthMeasureSpec, heightMeasureSpec);
      return;
    }

    final TGMessage msg = messageView.getMessage();
    if (msg != null) {
      msg.buildLayout(width);
      bindRichContent(msg);
    }
    heightMeasureSpec = MeasureSpec.makeMeasureSpec(messageView.getCurrentHeight(), MeasureSpec.EXACTLY);
    setMeasuredDimension(widthMeasureSpec, heightMeasureSpec);

    final int childCount = getChildCount();
    for (int i = 0; i < childCount; i++) {
      View view = getChildAt(i);
      if (view == null || view.getVisibility() == GONE) {
        continue;
      }
      LayoutParams params = view.getLayoutParams();
      final int futureWidth, futureHeight;
      switch (params.width) {
        case LayoutParams.MATCH_PARENT:
          futureWidth = getMeasuredWidth();
          break;
        case LayoutParams.WRAP_CONTENT:
          futureWidth = msg != null ? msg.getChildrenWidth() : 0;
          break;
        default:
          futureWidth = params.width;
          break;
      }
      switch (params.height) {
        case LayoutParams.MATCH_PARENT:
          futureHeight = getMeasuredHeight();
          break;
        case LayoutParams.WRAP_CONTENT:
          futureHeight = msg != null ? msg.getChildrenHeight() : 0;
          break;
        default:
          futureHeight = params.height;
          break;
      }
      final int viewWidth = view.getMeasuredWidth();
      final int viewHeight = view.getMeasuredHeight();
      view.measure(MeasureSpec.makeMeasureSpec(futureWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(futureHeight, MeasureSpec.EXACTLY));
      /*if (true || viewWidth != futureWidth || viewHeight != futureHeight || (futureWidth == 0 && futureHeight == 0)) {
      }*/
    }
  }

  private final Rect childrenBounds = new Rect();

  @Override
  protected void onLayout (boolean changed, int l, int t, int r, int b) {
    final int childCount = getChildCount();
    final TGMessage msg = messageView.getMessage();
    final int childrenLeft, childrenTop, childrenWidth, childrenHeight;

    if (msg != null) {
      childrenLeft = msg.getChildrenLeft();
      childrenTop = msg.getChildrenTop();
      childrenWidth = msg.getChildrenWidth();
      childrenHeight = msg.getChildrenHeight();
    } else {
      childrenLeft = childrenTop = childrenWidth = childrenHeight = 0;
    }

    for (int i = 0; i < childCount; i++) {
      View view = getChildAt(i);
      if (view == null || view.getVisibility() == GONE) {
        continue;
      }
      LayoutParams params = view.getLayoutParams();
      int left = 0, top = 0;
      if (params.width == LayoutParams.WRAP_CONTENT) {
        left = childrenLeft;
      }
      if (params.height == LayoutParams.WRAP_CONTENT) {
        top = childrenTop;
      }

      final int viewWidth = view.getMeasuredWidth();
      int right = left + viewWidth;
      int bottom = top + view.getMeasuredHeight();

      view.layout(left, top, right, bottom);
      /*if (true || left != view.getLeft() || view.getTop() != top || view.getRight() != right || view.getBottom() != bottom) {
      }*/
    }

    if (childrenBounds.left != childrenLeft || childrenBounds.top != childrenTop || childrenBounds.right != childrenWidth || childrenBounds.bottom != childrenHeight) {
      childrenBounds.set(childrenLeft, childrenTop, childrenWidth, childrenHeight);
    }
  }

  public MessageView getMessageView () {
    return messageView;
  }

  @Override
  public void performDestroy () {
    if (richView != null) {
      richView.setAdapter(null);
      richRows = null;
    }
    messageView.performDestroy();
    videoPlayerView.performDestroy();
  }

  @Override
  public void attach () {
    messageView.onAttachedToRecyclerView();
    videoPlayerView.attach();
  }

  @Override
  public void detach () {
    messageView.onDetachedFromRecyclerView();
    videoPlayerView.detach();
  }

  public void setMessage (TGMessage message) {
    messageView.setMessage(message);
    overlayView.setMessage(message);
    videoPlayerView.setVisibility(message instanceof TGMessageRich || TD.isSelfDestructTypeImmediately(message.getMessage()) ? GONE:  VISIBLE);
    bindRichContent(message);
    requestVideo(message);

    if (getMeasuredHeight() != messageView.getCurrentHeight()) {
      requestLayout();
    }
  }

  private void requestVideo (TGMessage message) {
    videoPlayerView.requestFiles(message);
  }

  public void invalidateContent (TGMessage message) {
    requestVideo(message);
  }
}

// Video

class VideoPlayerView extends CircleFrameLayout implements Destroyable, AttachDelegate {
  private final MutedVideoView mutedVideoView;

  public VideoPlayerView (@NonNull Context context) {
    super(context);

    this.mutedVideoView = new MutedVideoView(context);
    this.mutedVideoView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    addView(mutedVideoView);

    setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
  }

  public MutedVideoView getMutedVideoView () {
    return mutedVideoView;
  }

  public void requestFiles (@Nullable TGMessage message) {
    if (message == null) {
      mutedVideoView.getReceiver().requestFile(null);
    } else {
      message.requestGif(mutedVideoView.getReceiver());
    }
  }

  @Override
  public void attach () {
    mutedVideoView.attach();
  }

  @Override
  public void detach () {
    mutedVideoView.detach();
  }

  @Override
  public void performDestroy () {
    mutedVideoView.performDestroy();
  }
}
class MutedVideoView extends View implements AttachDelegate, Destroyable {
  private final GifReceiver receiver;

  public MutedVideoView (Context context) {
    super(context);
    this.receiver = new GifReceiver(this);
  }

  public GifReceiver getReceiver () {
    return receiver;
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    receiver.setBounds(0, 0, getMeasuredWidth(), getMeasuredHeight());
  }

  @Override
  protected void onDraw (Canvas c) {
    receiver.draw(c);
  }

  @Override
  public void attach () {
    receiver.attach();
  }

  @Override
  public void detach () {
    receiver.detach();
  }

  @Override
  public void performDestroy () {
    receiver.destroy();
  }
}
// endregion
