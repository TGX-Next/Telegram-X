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
import android.view.View;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import org.thunderdog.challegram.component.chat.MessageView;
import org.thunderdog.challegram.component.chat.MessageViewGroup;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextPart;
import org.thunderdog.challegram.util.text.TextWrapper;
import org.thunderdog.challegram.tool.Paints;
import tgx.td.Td;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.chat.MessagesManager;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.BotWebAppController;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.SettingHolder;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

// region @MadeByLLM("gpt-6", id = "rich-message-reader")
public class TGMessageRich extends TGMessage implements Text.ClickCallback {
  private TdApi.RichMessage content;
  private List<ListItem> rows;
  private int width, height;
  private int[] rowTops = new int[0];
  private boolean fetching;
  private String pendingAnchor;
  private WeakReference<MessageViewGroup> anchorView;
  private boolean pending;
  private Runnable stopAction;

  @Override
  public TdApi.LinkPreview findLinkPreview (String link) {
    return super.findLinkPreview(link);
  }

  @Override
  public boolean isFakeMessage () {
    return pending || super.isFakeMessage();
  }

  @Override
  public boolean allowCopyText () {
    return canBeSaved();
  }

  public void updateDraft (TdApi.RichMessage content, TdApi.FormattedText draft, Runnable stopAction) {
    this.pending = true;
    this.stopAction = stopAction;
    if (this.content != content) {
      setContent(content);
    } else {
      rows = new ArrayList<>(rows);
      if (!rows.isEmpty()) {
        int last = rows.size() - 1;
        int id = rows.get(last).getId();
        if (id == R.id.btn_showMore || id == R.id.btn_stopRichDraft) {
          rows.remove(last);
        }
      }
    }
    if (draft != null && draft.entities != null && draft.entities.length > 0) {
      for (ListItem row : rows) {
        if (row.getData() instanceof PageBlockRichText) {
          ((PageBlockRichText) row.getData()).setDraftEntities(draft, openParameters());
        }
      }
    }
    if (stopAction != null) {
      rows.add(new ListItem(ListItem.TYPE_BUTTON, R.id.btn_stopRichDraft, 0, R.string.PlayStop));
    }
    refresh();
  }

  public TGMessageRich (MessagesManager manager, TdApi.Message message, TdApi.RichMessage content) {
    super(manager, message);
    setContent(content);
  }

  private void setContent (TdApi.RichMessage content) {
    this.content = content;
    fetching = false;
    pendingAnchor = null;
    anchorView = null;
    rows = itemsFor(content.blocks, null);
    bindMedia();
    if (!pending && !content.isFull) {
      rows.add(new ListItem(ListItem.TYPE_BUTTON, R.id.btn_showMore, 0, R.string.RichMessageShowMore));
    }
  }

  private List<ListItem> itemsFor (TdApi.PageBlock[] blocks, PageBlock details) {
    List<PageBlock> parsed = PageBlock.parseMessage(this, blocks, content.isRtl, details);
    List<ListItem> items = new ArrayList<>(parsed.size());
    for (PageBlock block : parsed) {
      items.add(new ListItem(block.getRelatedViewType()).setData(block));
    }
    return items;
  }

  private void bindMedia () {
    ArrayList<PageBlockMedia> gallery = new ArrayList<>();
    for (ListItem row : rows) {
      if (row.getData() instanceof PageBlockMedia) {
        PageBlockMedia media = (PageBlockMedia) row.getData();
        if (media.bindToList(null, gallery)) {
          gallery.add(media);
        }
      }
    }
  }

  public List<ListItem> rows () {
    return rows;
  }

  public boolean isRtlContent () {
    return content.isRtl;
  }

  public void clickRow (View view) {
    ListItem row = (ListItem) view.getTag();
    if (row.getId() == R.id.btn_stopRichDraft) {
      if (stopAction != null) {
        stopAction.run();
      }
      return;
    }
    if (row.getId() == R.id.btn_showMore) {
      loadFull();
      return;
    }
    PageBlock block = (PageBlock) row.getData();
    if (block == null || block.onClick(view, false) ||
        !(block.getOriginalBlock() instanceof TdApi.PageBlockDetails)) {
      return;
    }
    int index = rows.indexOf(row);
    if (index < 0) {
      return;
    }
    List<ListItem> updated = new ArrayList<>(rows);
    if (((PageBlockRichText) block).toggleDetailsOpened()) {
      updated.addAll(index + 1, detailsChildren(block));
    } else {
      int end = index + 1;
      while (end < rows.size() && rows.get(end).getData() instanceof PageBlock &&
          ((PageBlock) rows.get(end).getData()).isChildOf(block)) {
        end++;
      }
      updated.subList(index + 1, end).clear();
    }
    rows = updated;
    bindMedia();
    refresh();
  }

  @Override
  public boolean onCommandClick (
    View view, Text text, TextPart part, String command, boolean longPress
  ) {
    return clickCallback().onCommandClick(view, text, part, command, longPress);
  }

  @Override
  public boolean onAnchorClick (View view, String anchor) {
    if (anchor == null) {
      return false;
    }
    ViewParent parent = view.getParent();
    while (parent instanceof View && !(parent instanceof MessageViewGroup)) {
      parent = parent.getParent();
    }
    if (!(parent instanceof MessageViewGroup)) {
      return false;
    }
    MessageViewGroup group = (MessageViewGroup) parent;
    if (scrollToAnchor(group, anchor)) {
      pendingAnchor = null;
      anchorView = null;
      return true;
    }
    if (!pending && !content.isFull) {
      pendingAnchor = anchor;
      anchorView = new WeakReference<>(group);
      loadFull();
      return true;
    }
    return false;
  }

  private List<ListItem> detailsChildren (PageBlock parent) {
    return itemsFor(((TdApi.PageBlockDetails) parent.getOriginalBlock()).blocks, parent);
  }

  private boolean revealAnchor (List<ListItem> items, String anchor) {
    for (int i = 0; i < items.size(); i++) {
      if (!(items.get(i).getData() instanceof PageBlock)) {
        continue;
      }
      PageBlock block = (PageBlock) items.get(i).getData();
      if (block.getMessageAnchorTop(anchor, 0) >= 0 || block.hasChildAnchor(anchor)) {
        return true;
      }
      if (block.getOriginalBlock() instanceof TdApi.PageBlockDetails &&
          !((PageBlockRichText) block).isDetailsOpen()) {
        List<ListItem> children = detailsChildren(block);
        if (revealAnchor(children, anchor)) {
          ((PageBlockRichText) block).toggleDetailsOpened();
          items.addAll(i + 1, children);
          return true;
        }
      }
    }
    return false;
  }

  private boolean scrollToAnchor (MessageViewGroup group, String anchor) {
    if (anchor.isEmpty()) {
      group.requestRectangleOnScreen(new Rect(0, 0, group.getWidth(), 1));
      return true;
    }
    List<ListItem> updated = new ArrayList<>(rows);
    if (!revealAnchor(updated, anchor)) {
      return false;
    }
    if (updated.size() != rows.size()) {
      rows = updated;
      bindMedia();
      refresh();
    }
    group.post(() -> {
      if (group.getMessage() != this) {
        return;
      }
      int y = getChildrenTop();
      for (ListItem row : rows) {
        if (row.getData() instanceof PageBlock) {
          PageBlock block = (PageBlock) row.getData();
          int blockWidth = width - listIndent(block, width);
          int h = block.getHeight(null, blockWidth);
          int blockAnchorTop = block.getMessageAnchorTop(anchor, h);
          if (blockAnchorTop >= 0 || block.hasChildAnchor(anchor)) {
            int offset = blockAnchorTop >= 0 ? blockAnchorTop :
              block.getChildAnchorTop(anchor, blockWidth);
            int top = y + offset;
            int bottom = Math.min(group.getHeight(), top + group.getRootView().getHeight() / 2);
            group.requestRectangleOnScreen(new Rect(0, top, width, Math.max(top + 1, bottom)));
            break;
          }
          y += h;
        }
      }
    });
    return true;
  }

  @Override
  public boolean onReferenceClick (
    View view, String url, String name, @NonNull TdlibUi.UrlOpenParameters parameters
  ) {
    if (parameters.tooltip != null && name != null) {
      for (TdApi.PageBlock block : content.blocks) {
        TdApi.RichText reference = Td.findReference(block, name);
        if (reference != null) {
          TextWrapper text = TextWrapper.parseRichText(controller(), this, reference,
            Paints.robotoStyleProvider(14f), parameters.tooltip.colorProvider(), parameters, null);
          parameters.tooltip.controller(controller()).show(text);
          return true;
        }
      }
    }
    return false;
  }

  @Override
  public boolean onButtonClick (
    View view, TdApi.InlineButton button, @NonNull TdlibUi.UrlOpenParameters parameters
  ) {
    if (button == null || button.type instanceof TdApi.InlineKeyboardButtonTypeDisabled) {
      return true;
    }
    if (button.type instanceof TdApi.InlineKeyboardButtonTypeCopyText) {
      if (canBeSaved()) {
        UI.copyText(((TdApi.InlineKeyboardButtonTypeCopyText) button.type).text, R.string.CopiedText);
      }
    } else if (button.type instanceof TdApi.InlineKeyboardButtonTypeWebApp) {
      BotWebAppController.open(this, ((TdApi.InlineKeyboardButtonTypeWebApp) button.type).url);
    } else {
      TGInlineKeyboard.performRichButton(this, button, view);
    }
    return true;
  }

  private void loadFull () {
    if (fetching || content.isFull) {
      return;
    }
    fetching = true;
    setExpandLabel(R.string.LoadingMessageSeen);
    TdApi.RichMessage original = content;
    tdlib().send(new TdApi.GetFullRichMessage(getChatId(), getId()), (full, error) ->
      UI.post(() -> onFullMessage(original, full, error)));
  }

  private void onFullMessage (TdApi.RichMessage original, TdApi.RichMessage full, TdApi.Error error) {
    if (isDestroyed() || original != content) {
      return;
    }
    fetching = false;
    if (error != null || full == null || !full.isFull) {
      setExpandLabel(R.string.FirebaseErrorResolveTryAgain);
      if (error != null) {
        UI.showError(error);
      }
    } else {
      String anchor = pendingAnchor;
      MessageViewGroup group = anchorView != null ? anchorView.get() : null;
      setContent(full);
      refresh();
      if (anchor != null && group != null && group.getMessage() == this) {
        scrollToAnchor(group, anchor);
      }
    }
  }

  private void setExpandLabel (int label) {
    rows = new ArrayList<>(rows);
    rows.set(rows.size() - 1, new ListItem(ListItem.TYPE_BUTTON, R.id.btn_showMore, 0, label));
    refresh();
  }

  private void refresh () {
    rebuildContent();
    requestLayout();
    invalidate();
  }

  @Override
  protected boolean onMessageContentChanged (
    TdApi.Message message, TdApi.MessageContent oldContent, TdApi.MessageContent newContent,
    boolean isBottomMessage
  ) {
    return updateMessageContent(message, newContent, isBottomMessage);
  }

  @Override
  protected boolean updateMessageContent (
    TdApi.Message message, TdApi.MessageContent newContent, boolean isBottomMessage
  ) {
    if (!(newContent instanceof TdApi.MessageRichMessage)) {
      return false;
    }
    message.content = newContent;
    setContent(((TdApi.MessageRichMessage) newContent).message);
    refresh();
    return true;
  }

  @Override
  protected void buildContent (int maxWidth) {
    width = maxWidth;
    height = 0;
    if (rowTops.length != rows.size() + 1) {
      rowTops = new int[rows.size() + 1];
    }
    int index = 0;
    for (ListItem item : rows) {
      rowTops[index++] = height;
      PageBlock block = (PageBlock) item.getData();
      height += block == null ? SettingHolder.measureHeightForType(item.getViewType()) :
        block.getHeight(null, width - listIndent(block, width));
    }
    rowTops[index] = height;
  }

  public int rowTop (int index) {
    return rowTops[index];
  }

  // Very deep lists still need room to lay out their body in narrow chat bubbles.
  public static int listIndent (PageBlock block, int width) {
    return Math.min(block.getListIndent(), width / 2);
  }

  public int rowAt (int y) {
    int low = 0, high = rowTops.length - 1;
    while (low < high) {
      int mid = (low + high) >>> 1;
      if (rowTops[mid + 1] <= y) {
        low = mid + 1;
      } else {
        high = mid;
      }
    }
    return low;
  }

  @Override
  protected int getContentWidth () {
    return width;
  }

  @Override
  protected int getContentHeight () {
    return height;
  }

  @Override
  protected void drawContent (MessageView view, Canvas canvas, int x, int y, int maxWidth) {
    // MessageViewGroup draws the block views over the bubble.
  }

  @Override
  public boolean needViewGroup () {
    return true;
  }
}
// endregion
