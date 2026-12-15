package com.vettyou.ai;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Speaks one line with the configured ElevenLabs voice. The key stays on the server. The hall effect is added later, in the browser. */
@Component
public class ElevenLabsSpeech {

	private static final Logger log = LoggerFactory.getLogger(ElevenLabsSpeech.class);

	private static final Pattern VOICE = Pattern.compile("[A-Za-z0-9]{10,40}");

	private final String apiKey;

	private final String voiceId;

	private final String model;

	private final RestClient http;

	private final JsonMapper json;

	public ElevenLabsSpeech(@Value("${vettyou.speech.api-key:}") String apiKey,
			@Value("${vettyou.speech.voice-id:}") String voiceId, @Value("${vettyou.speech.model:eleven_turbo_v2_5}") String model,
			JsonMapper json) {
		this.apiKey = apiKey == null ? "" : apiKey.strip();
		this.voiceId = voiceId == null ? "" : voiceId.strip();
		this.model = model == null || model.isBlank() ? "eleven_turbo_v2_5" : model.strip();
		this.json = json;
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
			.followRedirects(HttpClient.Redirect.NEVER)
			.connectTimeout(Duration.ofSeconds(10))
			.build());
		factory.setReadTimeout(Duration.ofSeconds(30));
		this.http = RestClient.builder().baseUrl("https://api.elevenlabs.io").requestFactory(factory).build();
	}

	public boolean enabled() {
		return ready(apiKey, voiceId);
	}

	static boolean ready(String apiKey, String voiceId) {
		return apiKey != null && !apiKey.isBlank() && voiceId != null && VOICE.matcher(voiceId.strip()).matches();
	}

	public byte[] mpeg(String text) {
		if (!enabled()) {
			throw new SpeechException("Limmy's voice is not set up.");
		}
		ObjectNode body = json.createObjectNode();
		body.put("text", text);
		body.put("model_id", model);
		ObjectNode settings = body.putObject("voice_settings");
		settings.put("stability", 0.4);
		settings.put("similarity_boost", 0.8);
		settings.put("style", 0.15);
		settings.put("use_speaker_boost", true);
		try {
			byte[] audio = http.post()
				.uri("/v1/text-to-speech/{voice}?output_format=mp3_44100_128", voiceId)
				.header("xi-api-key", apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.parseMediaType("audio/mpeg"))
				.body(json.writeValueAsString(body))
				.retrieve()
				.body(byte[].class);
			if (audio == null || audio.length < 100) {
				throw new SpeechException("Limmy's voice came back empty.");
			}
			return audio;
		}
		catch (RestClientResponseException ex) {
			log.warn("ElevenLabs speech failed status={}", ex.getStatusCode().value());
			throw new SpeechException("Limmy's voice could not be made.");
		}
		catch (RestClientException ex) {
			log.warn("ElevenLabs speech could not complete error={}", ex.getClass().getSimpleName());
			throw new SpeechException("Limmy's voice could not be reached.");
		}
	}

	public static class SpeechException extends RuntimeException {

		public SpeechException(String message) {
			super(message);
		}

	}

}
