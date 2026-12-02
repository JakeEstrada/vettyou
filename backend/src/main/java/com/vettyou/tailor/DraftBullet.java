package com.vettyou.tailor;

import java.util.List;

/** One bullet of a draft. Employers, titles, dates, and numbers come from {@code sourceIds}. */
public record DraftBullet(String id, String employer, String title, String dates, String text, List<String> sourceIds) {
}
