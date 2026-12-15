package com.vettyou.mail;

import java.util.List;

/**
 * The mail on one application's card. {@code confirmed} are messages the person accepted for it; {@code waiting} are
 * pending messages proposed for it that have not changed anything yet. Both newest first.
 */
public record ApplicationMailResponse(List<MailMessageResponse> confirmed, List<MailMessageResponse> waiting) {
}
