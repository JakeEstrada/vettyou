package com.vettyou.auth;

import java.util.Iterator;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;

@Component
public class MappedClientRegistrationRepository implements ClientRegistrationRepository, Iterable<ClientRegistration> {

	private final Map<String, ClientRegistration> byId;

	public MappedClientRegistrationRepository(SocialClients clients) {
		this.byId = clients.registrations().stream()
			.collect(Collectors.toMap(ClientRegistration::getRegistrationId, Function.identity()));
	}

	@Override
	public ClientRegistration findByRegistrationId(String registrationId) {
		return byId.get(registrationId);
	}

	@Override
	public Iterator<ClientRegistration> iterator() {
		return byId.values().iterator();
	}

}
