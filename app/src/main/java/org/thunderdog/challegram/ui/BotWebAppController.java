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
package org.thunderdog.challegram.ui;

import android.content.Context;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.navigation.DoubleHeaderView;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import tgx.td.ChatId;
import tgx.td.Td;

// region @MadeByLLM("gpt-6", id = "rich-message-reader")
public final class BotWebAppController extends WebkitController<TdApi.WebAppInfo> {
  private final String botName;

  private BotWebAppController (Context context, Tdlib tdlib, String botName, TdApi.WebAppInfo info) {
    super(context, tdlib);
    this.botName = botName;
    setArguments(info);
  }

  public static void open (TGMessage source, String url) {
    TdApi.Message message = source.getMessage();
    long botId = getBotId(message);
    if (botId == 0 || ChatId.isSecret(message.chatId)) {
      UI.showToast(R.string.BotWebAppUnavailable, Toast.LENGTH_SHORT);
      return;
    }
    Tdlib tdlib = source.tdlib();
    MessagesController chat = source.messagesController();
    tdlib.send(new TdApi.GetUser(botId), (bot, error) -> UI.post(() -> {
      if (source.isDestroyed() || !chat.isFocused()) {
        return;
      }
      if (error != null) {
        UI.showError(error);
        return;
      }
      if (!(bot.type instanceof TdApi.UserTypeBot)) {
        UI.showToast(R.string.BotWebAppUnavailable, Toast.LENGTH_SHORT);
        return;
      }
      if (bot.restrictionInfo != null) {
        UI.showToast(Lang.getRestrictionText(bot.restrictionInfo), Toast.LENGTH_LONG);
        return;
      }
      String name = tdlib.cache().userName(bot.id);
      if (tdlib.isTrustedMiniAppBot(bot.id) || tdlib.settings().hasWebAppConsent(bot.id)) {
        launch(source, url, bot.id, name);
      } else {
        chat.showConfirm(Lang.getString(R.string.BotWebAppConsent, name), Lang.getString(R.string.Open), () -> {
          tdlib.settings().rememberWebAppConsent(bot.id);
          launch(source, url, bot.id, name);
        });
      }
    }));
  }

  private static long getBotId (TdApi.Message message) {
    if (message.viaBotUserId != 0) {
      return message.viaBotUserId;
    }
    if (message.senderBusinessBotUserId != 0) {
      return message.senderBusinessBotUserId;
    }
    if (message.forwardInfo != null) {
      return message.forwardInfo.origin instanceof TdApi.MessageOriginUser ?
        ((TdApi.MessageOriginUser) message.forwardInfo.origin).senderUserId : 0;
    }
    return Td.getSenderUserId(message);
  }

  private static void launch (TGMessage source, String url, long botId, String botName) {
    if (source.isDestroyed()) {
      return;
    }
    TdApi.Message message = source.getMessage();
    Tdlib tdlib = source.tdlib();
    MessagesController chat = source.messagesController();
    MessagesController.ReplyInfo reply = chat.getCurrentReplyId();
    TdApi.OpenWebApp request = new TdApi.OpenWebApp(message.chatId, botId, url, message.topicId,
      reply != null ? reply.toInputMessageReply() : null, new TdApi.WebAppOpenParameters(null, "android", null));
    tdlib.send(request, (info, error) -> UI.post(() -> {
      if (error != null) {
        if (!source.isDestroyed() && chat.isFocused()) {
          UI.showError(error);
        }
        return;
      }
      if (source.isDestroyed() || !chat.isFocused() ||
          !chat.navigateTo(new BotWebAppController(chat.context(), tdlib, botName, info))) {
        tdlib.send(new TdApi.CloseWebApp(info.launchId), tdlib.typedOkHandler());
      }
    }));
  }

  @Override
  protected void onCreateWebView (DoubleHeaderView header, WebView webView) {
    header.setTitle(botName);
    webView.getSettings().setAllowFileAccess(false);
    webView.getSettings().setAllowContentAccess(false);
    webView.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    loadUrl(getArgumentsStrict().url.url);
  }

  @Override
  public void destroy () {
    if (!isDestroyed()) {
      tdlib.send(new TdApi.CloseWebApp(getArgumentsStrict().launchId), tdlib.typedOkHandler());
      super.destroy();
    }
  }
}
// endregion
