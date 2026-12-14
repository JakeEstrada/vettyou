package com.vettyou.jobs;

/** Turns a fragment of job HTML into text. Drops scripts and tags. Does not keep the page chrome around them. */
final class HtmlText {

	private HtmlText() {
	}

	static String strip(String html) {
		if (html == null || html.isBlank()) {
			return "";
		}
		String withoutScripts = html.replaceAll("(?is)<script\\b[^>]*>.*?</script>", " ")
			.replaceAll("(?is)<style\\b[^>]*>.*?</style>", " ");
		String broken = withoutScripts.replaceAll("(?i)<br\\s*/?>", "\n")
			.replaceAll("(?i)</p>", "\n")
			.replaceAll("(?i)</li>", "\n")
			.replaceAll("(?i)</h[1-6]>", "\n")
			.replaceAll("(?i)<li[^>]*>", "- ");
		String plain = broken.replaceAll("<[^>]+>", " ");
		return decode(plain).replace('\u00a0', ' ').replaceAll("[ \\t]+", " ").replaceAll(" *\\n *", "\n")
			.replaceAll("\\n{3,}", "\n\n").strip();
	}

	private static String decode(String value) {
		StringBuilder out = new StringBuilder(value.length());
		for (int i = 0; i < value.length(); i++) {
			if (value.charAt(i) != '&') {
				out.append(value.charAt(i));
				continue;
			}
			int end = value.indexOf(';', i + 1);
			if (end < 0 || end - i > 8) {
				out.append('&');
				continue;
			}
			String token = value.substring(i + 1, end);
			String decoded = switch (token) {
				case "amp" -> "&";
				case "lt" -> "<";
				case "gt" -> ">";
				case "quot" -> "\"";
				case "apos", "#39" -> "'";
				case "nbsp" -> " ";
				default -> null;
			};
			if (decoded == null && token.startsWith("#")) {
				try {
					int code = token.startsWith("#x") || token.startsWith("#X")
							? Integer.parseInt(token.substring(2), 16)
							: Integer.parseInt(token.substring(1));
					if (code >= 32 && code != 127) {
						decoded = Character.toString(code);
					}
				}
				catch (NumberFormatException ex) {
					decoded = null;
				}
			}
			if (decoded == null) {
				out.append('&');
			}
			else {
				out.append(decoded);
				i = end;
			}
		}
		return out.toString();
	}

}
