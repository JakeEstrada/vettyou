package com.vettyou.ai;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.vettyou.worker.ProviderPermit;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * One structured-output call to OpenAI Chat Completions (ADR 0003). Returns the model's JSON; callers must validate
 * it before saving anything. Calls run one at a time: two overlapping HTTP/2 streams on the same connection were
 * dying together.
 */
@Component
public class OpenAiClient {

	private static final Logger log = LoggerFactory.getLogger(OpenAiClient.class);

	private final String apiKey;

	private final String model;

	private final String embeddingModel;

	private final int embeddingDimensions;

	private final RestClient http;

	private final JsonMapper json;

	private final ProviderPermit permits;

	private final Object gate = new Object();

	public OpenAiClient(@Value("${vettyou.ai.api-key:}") String apiKey, @Value("${vettyou.ai.model:}") String model,
			@Value("${vettyou.ai.embedding-model:text-embedding-3-small}") String embeddingModel,
			@Value("${vettyou.ai.embedding-dimensions:1536}") int embeddingDimensions,
			@Value("${vettyou.ai.base-url:https://api.openai.com/v1}") String baseUrl,
			@Value("${vettyou.ai.timeout-seconds:300}") int timeoutSeconds, JsonMapper json, ProviderPermit permits) {
		this.apiKey = apiKey == null ? "" : apiKey.strip();
		this.model = model == null ? "" : model.strip();
		this.embeddingModel = embeddingModel == null ? "" : embeddingModel.strip();
		this.embeddingDimensions = embeddingDimensions;
		this.json = json;
		this.permits = permits;
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(Duration.ofSeconds(10))
			.build());
		factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
		this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
	}

	public boolean enabled() {
		return !apiKey.isEmpty() && !model.isEmpty();
	}

	public String model() {
		return model;
	}

	public boolean embeddingsEnabled() {
		return !apiKey.isEmpty() && !embeddingModel.isEmpty() && embeddingDimensions > 0;
	}

	public int embeddingDimensions() {
		return embeddingDimensions;
	}

	public String embeddingModel() {
		return embeddingModel;
	}

	/** One embeddings call. The returned rows follow the input order. */
	public float[][] embed(java.util.List<String> inputs) {
		if (!embeddingsEnabled()) {
			throw new AiException("No AI key or embedding model is configured.");
		}
		if (inputs.isEmpty()) {
			return new float[0][];
		}
		ObjectNode body = json.createObjectNode();
		body.put("model", embeddingModel);
		ArrayNode input = body.putArray("input");
		for (String text : inputs) {
			input.add(text);
		}
		String response;
		synchronized (gate) {
			response = postWithinLimit("/embeddings", json.writeValueAsString(body));
		}
		try {
			JsonNode data = json.readTree(response).path("data");
			float[][] vectors = new float[inputs.size()][];
			int seen = 0;
			for (JsonNode row : data) {
				int index = row.path("index").asInt(-1);
				JsonNode values = row.path("embedding");
				if (index < 0 || index >= vectors.length || !values.isArray() || values.size() != embeddingDimensions) {
					throw new AiException("The embedding service returned a vector of the wrong size.");
				}
				float[] vector = new float[embeddingDimensions];
				for (int i = 0; i < embeddingDimensions; i++) {
					vector[i] = (float) values.get(i).asDouble();
				}
				vectors[index] = vector;
				seen++;
			}
			if (seen != inputs.size()) {
				throw new AiException("The embedding service returned the wrong number of vectors.");
			}
			return vectors;
		}
		catch (JacksonException ex) {
			throw new AiException("The embedding service returned something that is not valid JSON.");
		}
	}

	public JsonNode structured(String system, String user, String schemaName, JsonNode schema) {
		if (!enabled()) {
			throw new AiException("No AI key or model is configured.");
		}
		ObjectNode body = json.createObjectNode();
		body.put("model", model);
		ArrayNode messages = body.putArray("messages");
		messages.addObject().put("role", "system").put("content", system);
		messages.addObject().put("role", "user").put("content", user);
		ObjectNode format = body.putObject("response_format");
		format.put("type", "json_schema");
		ObjectNode jsonSchema = format.putObject("json_schema");
		jsonSchema.put("name", schemaName);
		jsonSchema.put("strict", true);
		jsonSchema.set("schema", schema);

		long started = System.nanoTime();
		String payload = json.writeValueAsString(body);
		String response;
		synchronized (gate) {
			response = postWithinLimit("/chat/completions", payload);
		}
		log.info("OpenAI call done model={} ms={}", model, (System.nanoTime() - started) / 1_000_000);

		try {
			JsonNode message = json.readTree(response).path("choices").path(0).path("message");
			if (message.path("refusal").isString() && !message.path("refusal").asString().isBlank()) {
				throw new AiException("The AI service declined to read this posting.");
			}
			JsonNode content = message.path("content");
			if (!content.isString() || content.asString().isBlank()) {
				throw new AiException("The AI service returned nothing.");
			}
			return json.readTree(content.asString());
		}
		catch (JacksonException ex) {
			throw new AiException("The AI service returned something that is not valid JSON.");
		}
	}

	private String postWithinLimit(String path, String payload) {
		UUID hold = permits.tryAcquire("openai");
		if (hold == null) {
			throw new AiException("The AI provider is at its concurrency limit. The job will be tried again.");
		}
		try {
			return post(path, payload, true);
		}
		finally {
			permits.release(hold);
		}
	}

	private String post(String path, String payload, boolean retry) {
		try {
			return http.post()
				.uri(path)
				.header("Authorization", "Bearer " + apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(payload)
				.retrieve()
				.body(String.class);
		}
		catch (RestClientResponseException ex) {
			log.warn("OpenAI call failed status={} model={}", ex.getStatusCode().value(), model);
			throw new AiException(ex.getStatusCode().value() == 429 ? "The AI service is busy or out of credit. Try again later."
					: "The AI service answered with an error (" + ex.getStatusCode().value() + ").");
		}
		catch (RestClientException ex) {
			log.warn("OpenAI call could not complete model={} retry={} error={}", model, retry, root(ex));
			if (retry) {
				return post(path, payload, false);
			}
			throw new AiException(reachError(ex));
		}
	}

	/** Timeout vs a dead connection. Both arrive as {@link RestClientException}. */
	static String reachError(Throwable error) {
		for (Throwable cause = error; cause != null; cause = cause.getCause()) {
			if (cause instanceof java.net.http.HttpTimeoutException
					|| cause instanceof java.net.SocketTimeoutException) {
				return "The AI took too long to answer. Try again.";
			}
			String text = cause.getMessage();
			if (text != null && text.toLowerCase(Locale.ROOT).contains("timed out")) {
				return "The AI took too long to answer. Try again.";
			}
		}
		return "The AI service could not be reached.";
	}

	private static String root(Throwable error) {
		Throwable last = error;
		for (Throwable cause = error; cause != null; cause = cause.getCause()) {
			last = cause;
		}
		return last.getClass().getSimpleName();
	}

	public static class AiException extends RuntimeException {

		public AiException(String message) {
			super(message);
		}

	}

}
