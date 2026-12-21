package com.grootlabs.hireme.notifier.alert;

import com.grootlabs.hireme.schemas.JobMatched;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

/** Writes the text of an alert, in Telegram's HTML. Pure code. */
final class AlertMessage {

    private AlertMessage() {}

    /**
     * Company in bold, title, locations and how old the job is. The link is not in the text: it is the Apply button.
     *
     * @see <a href="https://core.telegram.org/bots/api#html-style">Telegram's HTML</a>
     */
    static String html(JobMatched match, String companyName, Instant now) {
        StringBuilder sb = new StringBuilder();

        // 1. Company in bold & title
        sb.append("<b>").append(escapeHtml(companyName)).append("</b>\n");
        sb.append(escapeHtml(match.getTitle())).append("\n");

        // 2. Locations line (omit completely if null or empty)
        List<String> locations = match.getLocations();
        if (locations != null && !locations.isEmpty()) {
            String joinedLocations =
                    locations.stream().map(AlertMessage::escapeHtml).collect(Collectors.joining(", "));
            sb.append(joinedLocations).append("\n");
        }

        // 3. Posted / Found age line
        if (match.getPostedAt() != null) {
            sb.append("Posted ").append(formatAge(match.getPostedAt(), now));
        } else {
            sb.append("Found ").append(formatAge(match.getFirstSeenAt(), now));
        }

        return sb.toString();
    }

    private static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        // '&' MUST be replaced first so '&lt;' and '&gt;' don't get double-escaped into '&amp;lt;'
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** In the largest unit that fits. Below zero, when the board's clock is ahead of ours, is also "just now". */
    private static String formatAge(Instant timestamp, Instant now) {
        long seconds = Duration.between(timestamp, now).getSeconds();
        if (seconds < 60) {
            return "just now";
        }
        long minutes = seconds / 60;
        if (minutes < 60) {
            return minutes + " min ago";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return hours + " h ago";
        }
        long days = hours / 24;
        return days + " d ago";
    }
}
