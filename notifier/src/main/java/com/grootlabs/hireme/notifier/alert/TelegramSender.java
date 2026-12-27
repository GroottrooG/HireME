package com.grootlabs.hireme.notifier.alert;

import com.grootlabs.hireme.notifier.telegram.TelegramClient;
import com.grootlabs.hireme.notifier.user.Channel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Delivers alerts as Telegram messages with an Apply button. The address is the chat id. */
@Component
@RequiredArgsConstructor
class TelegramSender implements ChannelSender {

    private final TelegramClient telegram;

    @Override
    public String type() {
        return Channel.TELEGRAM;
    }

    @Override
    public void send(String address, JobAlert alert) {
        long chatId = Long.parseLong(address);
        String html = AlertMessage.html(alert.match(), alert.companyName(), alert.now());
        telegram.sendWithButton(chatId, html, "Apply", alert.link());
    }
}
