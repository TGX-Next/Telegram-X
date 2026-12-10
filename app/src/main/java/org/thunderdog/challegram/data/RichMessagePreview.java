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

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;

import java.util.ArrayList;

import me.vkryl.core.StringUtils;
import tgx.td.Td;

// region @MadeByLLM("gpt-6", id = "rich-message-reader")
final class RichMessagePreview {
  private static final int CHAT_PREVIEW_LIMIT = 160;

  private RichMessagePreview () { }

  static String chatList (TdApi.PageBlock[] blocks) {
    StringBuilder out = new StringBuilder();
    appendBlocks(out, blocks);
    return out.length() == 0 ? Lang.getString(R.string.Message) : out.toString();
  }

  private static void appendBlocks (StringBuilder out, TdApi.PageBlock[] blocks) {
    for (TdApi.PageBlock block : blocks) {
      if (out.length() >= CHAT_PREVIEW_LIMIT - 2) {
        break;
      }
      appendBlock(out, block);
    }
  }

  private static void appendBlock (StringBuilder out, TdApi.PageBlock block) {
    switch (block.getConstructor()) {
      case TdApi.PageBlockCover.CONSTRUCTOR:
        appendBlock(out, ((TdApi.PageBlockCover) block).cover);
        break;
      case TdApi.PageBlockBlockQuote.CONSTRUCTOR:
        appendBlocks(out, ((TdApi.PageBlockBlockQuote) block).blocks);
        break;
      case TdApi.PageBlockExpandableBlockQuote.CONSTRUCTOR:
        appendBlocks(out, ((TdApi.PageBlockExpandableBlockQuote) block).blocks);
        break;
      case TdApi.PageBlockEmbeddedPost.CONSTRUCTOR:
        appendBlocks(out, ((TdApi.PageBlockEmbeddedPost) block).blocks);
        break;
      case TdApi.PageBlockList.CONSTRUCTOR:
        for (TdApi.PageBlockListItem item : ((TdApi.PageBlockList) block).items) {
          if (out.length() >= CHAT_PREVIEW_LIMIT - 2) {
            break;
          }
          int start = out.length();
          String label = item.hasCheckbox ? (item.isChecked ? "☑" : "☐") : item.label;
          appendPart(out, label == null || label.isEmpty() ? "•" : label);
          int afterLabel = out.length();
          appendBlocks(out, item.blocks);
          if (out.length() == afterLabel && afterLabel < CHAT_PREVIEW_LIMIT) {
            out.setLength(start);
          }
        }
        break;
      case TdApi.PageBlockButtonRow.CONSTRUCTOR:
        for (TdApi.InlineButton button : ((TdApi.PageBlockButtonRow) block).buttons) {
          if (out.length() >= CHAT_PREVIEW_LIMIT - 2) {
            break;
          }
          appendPart(out, TD.getTextPreview(button.text));
        }
        break;
      case TdApi.PageBlockPhoto.CONSTRUCTOR:
        appendPart(out, Lang.getString(R.string.ChatContentPhoto));
        break;
      case TdApi.PageBlockVideo.CONSTRUCTOR:
        appendPart(out, Lang.getString(R.string.ChatContentVideo));
        break;
      case TdApi.PageBlockAudio.CONSTRUCTOR: {
        TdApi.Audio audio = ((TdApi.PageBlockAudio) block).audio;
        if (audio != null && TD.hasTitle(audio)) {
          appendPart(out, StringUtils.isEmpty(audio.performer) ? audio.title :
            Lang.getString(R.string.ChatContentSong, audio.performer, audio.title));
        } else {
          appendPart(out, audio != null && !StringUtils.isEmpty(audio.fileName) ? audio.fileName :
            Lang.getString(R.string.Audio));
        }
        break;
      }
      case TdApi.PageBlockMathematicalExpression.CONSTRUCTOR:
        appendPart(out, Lang.getString(R.string.RichPreviewFormula));
        break;
      case TdApi.PageBlockTable.CONSTRUCTOR: {
        String title = TD.getTextPreview(((TdApi.PageBlockTable) block).caption);
        appendPart(out, StringUtils.isEmptyOrInvisible(title) ? Lang.getString(R.string.RichPreviewTable) : title);
        break;
      }
      case TdApi.PageBlockCollage.CONSTRUCTOR:
        appendPart(out, Lang.getString(R.string.RichPreviewCollage));
        break;
      case TdApi.PageBlockSlideshow.CONSTRUCTOR:
        appendPart(out, Lang.getString(R.string.RichPreviewSlideshow));
        break;
      case TdApi.PageBlockDocument.CONSTRUCTOR: {
        TdApi.Document file = ((TdApi.PageBlockDocument) block).document;
        appendPart(out, file != null && !StringUtils.isEmpty(file.fileName) ? file.fileName :
          Lang.getString(R.string.ChatContentFile));
        break;
      }
      default:
        appendPart(out, first(block));
    }
  }

  private static void appendPart (StringBuilder out, String text) {
    boolean started = false;
    boolean space = false;
    for (int index = 0; index < text.length();) {
      int ch = text.codePointAt(index);
      index += Character.charCount(ch);
      if (Character.isWhitespace(ch) || Character.isSpaceChar(ch)) {
        space = started;
        continue;
      }
      if ((!started && Character.getType(ch) == Character.FORMAT) || ch == 0x200b) {
        continue;
      }
      int gap = !started && out.length() > 0 ? 2 : space ? 1 : 0;
      if (out.length() + gap + Character.charCount(ch) > CHAT_PREVIEW_LIMIT) {
        return;
      }
      if (gap > 0) {
        out.append(gap == 2 ? "  " : " ");
      }
      out.appendCodePoint(ch);
      started = true;
      space = false;
    }
  }

  static String first (TdApi.PageBlock[] blocks) {
    for (TdApi.PageBlock block : blocks) {
      String text = first(block);
      if (!text.isBlank()) {
        return text;
      }
    }
    return "";
  }

  static TdApi.RichText quoteExcerpt (TdApi.PageBlock[] blocks) {
    ArrayList<TdApi.RichText> excerpt = new ArrayList<>(5);
    for (TdApi.PageBlock block : blocks) {
      TdApi.RichText line;
      if (block instanceof TdApi.PageBlockParagraph) {
        line = ((TdApi.PageBlockParagraph) block).text;
      } else if (block instanceof TdApi.PageBlockSectionHeading) {
        line = new TdApi.RichTextBold(((TdApi.PageBlockSectionHeading) block).text);
      } else if (block instanceof TdApi.PageBlockPreformatted) {
        line = new TdApi.RichTextFixed(((TdApi.PageBlockPreformatted) block).text);
      } else {
        break;
      }
      if (Td.isEmpty(line)) {
        continue;
      }
      if (!excerpt.isEmpty()) {
        excerpt.add(new TdApi.RichTextPlain("\n"));
      }
      excerpt.add(line);
      if (excerpt.size() == 5) {
        break;
      }
    }
    return excerpt.isEmpty() ? new TdApi.RichTextPlain(Lang.getString(R.string.TextFormatQuote)) :
      new TdApi.RichTexts(excerpt.toArray(new TdApi.RichText[0]));
  }

  private static String caption (TdApi.PageBlockCaption caption, int fallback) {
    if (caption == null) {
      return Lang.getString(fallback);
    }
    String text = TD.getTextPreview(caption.text);
    if (text.isBlank()) {
      text = TD.getTextPreview(caption.credit);
    }
    return text.isBlank() ? Lang.getString(fallback) : text;
  }

  private static String first (TdApi.PageBlock block) {
    switch (block.getConstructor()) {
      case TdApi.PageBlockTitle.CONSTRUCTOR: {
        TdApi.PageBlockTitle value = (TdApi.PageBlockTitle) block;
        return TD.getTextPreview(value.title);
      }
      case TdApi.PageBlockSubtitle.CONSTRUCTOR: {
        TdApi.PageBlockSubtitle value = (TdApi.PageBlockSubtitle) block;
        return TD.getTextPreview(value.subtitle);
      }
      case TdApi.PageBlockAuthorDate.CONSTRUCTOR: {
        TdApi.PageBlockAuthorDate value = (TdApi.PageBlockAuthorDate) block;
        return TD.getTextPreview(value.author);
      }
      case TdApi.PageBlockHeader.CONSTRUCTOR: {
        TdApi.PageBlockHeader value = (TdApi.PageBlockHeader) block;
        return TD.getTextPreview(value.header);
      }
      case TdApi.PageBlockSubheader.CONSTRUCTOR: {
        TdApi.PageBlockSubheader value = (TdApi.PageBlockSubheader) block;
        return TD.getTextPreview(value.subheader);
      }
      case TdApi.PageBlockSectionHeading.CONSTRUCTOR: {
        TdApi.PageBlockSectionHeading value = (TdApi.PageBlockSectionHeading) block;
        return TD.getTextPreview(value.text);
      }
      case TdApi.PageBlockKicker.CONSTRUCTOR: {
        TdApi.PageBlockKicker value = (TdApi.PageBlockKicker) block;
        return TD.getTextPreview(value.kicker);
      }
      case TdApi.PageBlockParagraph.CONSTRUCTOR: {
        TdApi.PageBlockParagraph value = (TdApi.PageBlockParagraph) block;
        return TD.getTextPreview(value.text);
      }
      case TdApi.PageBlockPreformatted.CONSTRUCTOR: {
        TdApi.PageBlockPreformatted value = (TdApi.PageBlockPreformatted) block;
        return TD.getTextPreview(value.text);
      }
      case TdApi.PageBlockFooter.CONSTRUCTOR: {
        TdApi.PageBlockFooter value = (TdApi.PageBlockFooter) block;
        return TD.getTextPreview(value.footer);
      }
      case TdApi.PageBlockThinking.CONSTRUCTOR: {
        TdApi.PageBlockThinking value = (TdApi.PageBlockThinking) block;
        return TD.getTextPreview(value.text);
      }
      case TdApi.PageBlockMathematicalExpression.CONSTRUCTOR: {
        TdApi.PageBlockMathematicalExpression value = (TdApi.PageBlockMathematicalExpression) block;
        return TD.getTextPreview(new TdApi.RichTextPlain(value.expression));
      }
      case TdApi.PageBlockList.CONSTRUCTOR: {
        TdApi.PageBlockList value = (TdApi.PageBlockList) block;
        for (TdApi.PageBlockListItem item : value.items) {
          String text = first(item.blocks);
          if (!text.isBlank()) {
            return text;
          }
        }
        return "";
      }
      case TdApi.PageBlockBlockQuote.CONSTRUCTOR: {
        TdApi.PageBlockBlockQuote value = (TdApi.PageBlockBlockQuote) block;
        return first(value.blocks);
      }
      case TdApi.PageBlockExpandableBlockQuote.CONSTRUCTOR: {
        TdApi.PageBlockExpandableBlockQuote value = (TdApi.PageBlockExpandableBlockQuote) block;
        return first(value.blocks);
      }
      case TdApi.PageBlockPullQuote.CONSTRUCTOR: {
        TdApi.PageBlockPullQuote value = (TdApi.PageBlockPullQuote) block;
        return TD.getTextPreview(value.text);
      }
      case TdApi.PageBlockAnimation.CONSTRUCTOR: {
        TdApi.PageBlockAnimation value = (TdApi.PageBlockAnimation) block;
        return caption(value.caption, R.string.ChatContentAnimation);
      }
      case TdApi.PageBlockAudio.CONSTRUCTOR: {
        TdApi.PageBlockAudio value = (TdApi.PageBlockAudio) block;
        return caption(value.caption, R.string.Audio);
      }
      case TdApi.PageBlockDocument.CONSTRUCTOR: {
        TdApi.PageBlockDocument value = (TdApi.PageBlockDocument) block;
        return caption(value.caption, R.string.ChatContentFile);
      }
      case TdApi.PageBlockPhoto.CONSTRUCTOR: {
        TdApi.PageBlockPhoto value = (TdApi.PageBlockPhoto) block;
        return caption(value.caption, R.string.ChatContentPhoto);
      }
      case TdApi.PageBlockVideo.CONSTRUCTOR: {
        TdApi.PageBlockVideo value = (TdApi.PageBlockVideo) block;
        return caption(value.caption, R.string.ChatContentVideo);
      }
      case TdApi.PageBlockVoiceNote.CONSTRUCTOR: {
        TdApi.PageBlockVoiceNote value = (TdApi.PageBlockVoiceNote) block;
        return caption(value.caption, R.string.ChatContentVoice);
      }
      case TdApi.PageBlockCover.CONSTRUCTOR: {
        TdApi.PageBlockCover value = (TdApi.PageBlockCover) block;
        return first(value.cover);
      }
      case TdApi.PageBlockEmbedded.CONSTRUCTOR: {
        TdApi.PageBlockEmbedded value = (TdApi.PageBlockEmbedded) block;
        return caption(value.caption, R.string.Message);
      }
      case TdApi.PageBlockEmbeddedPost.CONSTRUCTOR: {
        TdApi.PageBlockEmbeddedPost value = (TdApi.PageBlockEmbeddedPost) block;
        return first(value.blocks);
      }
      case TdApi.PageBlockCollage.CONSTRUCTOR: {
        TdApi.PageBlockCollage value = (TdApi.PageBlockCollage) block;
        return caption(value.caption, R.string.Message);
      }
      case TdApi.PageBlockSlideshow.CONSTRUCTOR: {
        TdApi.PageBlockSlideshow value = (TdApi.PageBlockSlideshow) block;
        return caption(value.caption, R.string.Message);
      }
      case TdApi.PageBlockChatLink.CONSTRUCTOR: {
        TdApi.PageBlockChatLink value = (TdApi.PageBlockChatLink) block;
        return value.title;
      }
      case TdApi.PageBlockTable.CONSTRUCTOR: {
        TdApi.PageBlockTable value = (TdApi.PageBlockTable) block;
        String title = TD.getTextPreview(value.caption);
        if (!title.isBlank()) {
          return title;
        }
        for (TdApi.PageBlockTableCell[] row : value.cells) {
          for (TdApi.PageBlockTableCell cell : row) {
            String text = TD.getTextPreview(cell.text);
            if (!text.isBlank()) {
              return text;
            }
          }
        }
        return "";
      }
      case TdApi.PageBlockDetails.CONSTRUCTOR: {
        TdApi.PageBlockDetails value = (TdApi.PageBlockDetails) block;
        return TD.getTextPreview(value.header);
      }
      case TdApi.PageBlockRelatedArticles.CONSTRUCTOR: {
        TdApi.PageBlockRelatedArticles value = (TdApi.PageBlockRelatedArticles) block;
        return TD.getTextPreview(value.header);
      }
      case TdApi.PageBlockMap.CONSTRUCTOR: {
        TdApi.PageBlockMap value = (TdApi.PageBlockMap) block;
        return caption(value.caption, R.string.Location);
      }
      case TdApi.PageBlockButtonRow.CONSTRUCTOR: {
        TdApi.PageBlockButtonRow value = (TdApi.PageBlockButtonRow) block;
        return value.buttons.length == 0 ? "" : TD.getTextPreview(value.buttons[0].text);
      }
      default:
        return "";
    }
  }
}
// endregion
