package com.vettyou.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/** Shared line cleaning and the SHA-256 key used for embedding rows. */
public final class LineText {

	private static final Pattern BULLET = Pattern.compile("^\\s*(?:[-*+•●▪◦]|\\d+[.)])\\s+");

	private LineText() {
	}

	public static String normalize(String text) {
		if (text == null) {
			return "";
		}
		return BULLET.matcher(text).replaceFirst("").replaceAll("\\s+", " ").strip();
	}

	public static String sha256(String text) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
