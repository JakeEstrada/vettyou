package com.vettyou.jobs;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.vettyou.common.InvalidFieldsException;

/** Refuses a fetch that would touch a private, loopback, or link-local address. */
@Component
public class JobUrlPolicy {

	private final NameResolver names;

	public JobUrlPolicy(NameResolver names) {
		this.names = names;
	}

	void requirePublic(URI uri) {
		String host = uri.getHost();
		if (host == null || blockedName(host) || privateLiteral(host)) {
			throw new InvalidFieldsException("url", "That address cannot be retrieved.");
		}
		List<InetAddress> answers;
		try {
			answers = names.resolve(host);
		}
		catch (UnknownHostException ex) {
			throw new InvalidFieldsException("url", "That address could not be opened. Paste the job description.");
		}
		if (answers.isEmpty() || answers.stream().anyMatch(JobUrlPolicy::privateAddress)) {
			throw new InvalidFieldsException("url", "That address cannot be retrieved.");
		}
	}

	static boolean blockedName(String host) {
		String name = host.toLowerCase(Locale.ROOT).replaceAll("\\.$", "");
		return name.equals("localhost") || name.equals("localhost.localdomain") || name.equals("metadata.google.internal")
				|| name.equals("metadata.goog") || name.endsWith(".localhost") || name.endsWith(".local")
				|| name.endsWith(".internal");
	}

	static boolean privateLiteral(String host) {
		String name = host.toLowerCase(Locale.ROOT);
		if (name.chars().allMatch(Character::isDigit)) {
			return true;
		}
		boolean dotted = name.chars().allMatch(ch -> Character.isDigit(ch) || ch == '.');
		boolean ipv6 = name.indexOf(':') >= 0;
		if (!dotted && !ipv6) {
			return false;
		}
		try {
			return privateAddress(InetAddress.getByName(name));
		}
		catch (UnknownHostException ex) {
			return true;
		}
	}

	static boolean privateAddress(InetAddress address) {
		if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
				|| address.isSiteLocalAddress() || address.isMulticastAddress()) {
			return true;
		}
		byte[] raw = address.getAddress();
		if (raw.length == 4) {
			int first = raw[0] & 0xff;
			int second = raw[1] & 0xff;
			if (first == 0 || first == 100 && second >= 64 && second <= 127) {
				return true;
			}
			if (first == 192 && second == 0 && (raw[2] & 0xff) == 0) {
				return true;
			}
			if (first == 192 && second == 0 && (raw[2] & 0xff) == 2) {
				return true;
			}
			if (first == 198 && second == 51 && (raw[2] & 0xff) == 100) {
				return true;
			}
			if (first == 203 && second == 0 && (raw[2] & 0xff) == 113) {
				return true;
			}
			if (first == 255 && second == 255 && (raw[2] & 0xff) == 255 && (raw[3] & 0xff) == 255) {
				return true;
			}
		}
		if (raw.length == 16) {
			int first = raw[0] & 0xff;
			if ((first & 0xfe) == 0xfc) {
				return true;
			}
			boolean mapped = true;
			for (int i = 0; i < 10; i++) {
				if (raw[i] != 0) {
					mapped = false;
				}
			}
			if (mapped && (raw[10] & 0xff) == 0xff && (raw[11] & 0xff) == 0xff) {
				try {
					return privateAddress(InetAddress.getByAddress(new byte[] { raw[12], raw[13], raw[14], raw[15] }));
				}
				catch (UnknownHostException ex) {
					return true;
				}
			}
		}
		return false;
	}

	/** Resolves a host. Tests substitute a fixed answer so a fetch does not depend on the network. */
	public interface NameResolver {

		List<InetAddress> resolve(String host) throws UnknownHostException;

	}

	@Component
	static class InetNameResolver implements NameResolver {

		@Override
		public List<InetAddress> resolve(String host) throws UnknownHostException {
			return List.of(InetAddress.getAllByName(host));
		}

	}

}
