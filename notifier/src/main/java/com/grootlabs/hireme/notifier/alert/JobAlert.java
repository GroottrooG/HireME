package com.grootlabs.hireme.notifier.alert;

import com.grootlabs.hireme.schemas.JobMatched;
import java.time.Instant;

/**
 * What to tell the user. Each channel writes it in its own way: Telegram's HTML, an email and so on.
 *
 * @param companyName the name to show, or the company's id when we do not know the name
 * @param link where Apply leads
 * @param now the time of sending, for "Posted 5 min ago"
 */
record JobAlert(JobMatched match, String companyName, String link, Instant now) {}
