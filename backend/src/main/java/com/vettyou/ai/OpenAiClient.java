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

	private final AiRunRecorder runs;

	private final Object gate = new Object();

	public OpenAiClient(@Value("${vettyou.ai.api-key:}") String apiKey, @Value("${vettyou.ai.model:}") String model,
			@Value("${vettyou.ai.embedding-model:text-embedding-3-small}") String embeddingModel,
			@Value("${vettyou.ai.embedding-dimensions:1536}") int embeddingDimensions,
			@Value("${vettyou.ai.base-url:https://api.openai.com/v1}") String baseUrl,
			@Value("${vettyou.ai.timeout-seconds:300}") int timeoutSeconds, JsonMapper json, ProviderPermit permits,
			AiRunRecorder runs) {
		this.apiKey = apiKey == null ? "" : apiKey.strip();
		this.model = model == null ? "" : model.strip();
		this.embeddingModel = embeddingModel == null ? "" : embeddingModel.strip();
		this.embeddingDimensions = embeddingDimensions;
		this.json = json;
		this.permits = permits;
		this.runs = runs;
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
		long started = System.nanoTime();
		Exchange exchange;
		synchronized (gate) {
			exchange = postWithinLimit("/embeddings", json.writeValueAsString(body), "embedding", embeddingModel, started);
		}
		try {
			JsonNode root = json.readTree(exchange.body());
			JsonNode data = root.path("data");
			float[][] vectors = new float[inputs.size()][];
			int seen = 0;
			for (JsonNode row : data) {
				int index = row.path("index").asInt(-1);
				JsonNode values = row.path("embedding");
				if (index < 0 || index >= vectors.length || !values.isArray() || values.size() != embeddingDimensions) {
					remember("embedding", "embedding", embeddingModel, started, exchange.retries(), "failed", null, 1, "wrong_shape");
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
				remember("embedding", "embedding", embeddingModel, started, exchange.retries(), "failed", null, 1, "wrong_shape");
				throw new AiException("The embedding service returned the wrong number of vectors.");
			}
			remember("embedding", "embedding", embeddingModel, started, exchange.retries(), "ok", root.path("usage"), 0, "");
			return vectors;
		}
		catch (JacksonException ex) {
			remember("embedding", "embedding", embeddingModel, started, exchange.retries(), "failed", null, 1, "invalid_json");
			throw new AiException("The embedding service returned something that is not valid JSON.");
		}
		catch (AiException ex) {
			throw ex;
		}
	}

	public JsonNode structured(String system, String user, String schemaName, JsonNode schema) {
		return complete(system, user, schemaName, schema, model, false);
	}

	public String reply(String system, String user, String schemaName, String calledModel) {
		ObjectNode schema = json.createObjectNode();
		schema.put("type", "object");
		schema.putObject("properties").putObject("reply").put("type", "string");
		schema.putArray("required").add("reply");
		schema.put("additionalProperties", false);
		String reply = complete(system, user, schemaName, schema, calledModel, true).path("reply").asString("").strip();
		if (reply.isBlank()) {
			throw new AiException("The AI service returned nothing.");
		}
		return reply;
	}

	private JsonNode complete(String system, String user, String schemaName, JsonNode schema, String calledModel,
			boolean quick) {
		if (apiKey.isEmpty() || calledModel == null || calledModel.isBlank()) {
			throw new AiException("No AI key or model is configured.");
		}
		ObjectNode body = json.createObjectNode();
		String chosen = calledModel.strip();
		body.put("model", chosen);
		if (quick) {
			body.put("reasoning_effort", "none");
			body.put("max_completion_tokens", 300);
		}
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
		Exchange exchange;
		synchronized (gate) {
			exchange = postWithinLimit("/chat/completions", payload, schemaName, chosen, started);
		}
		log.info("OpenAI call done model={} ms={}", chosen, (System.nanoTime() - started) / 1_000_000);

		try {
			JsonNode root = json.readTree(exchange.body());
			JsonNode message = root.path("choices").path(0).path("message");
			if (message.path("refusal").isString() && !message.path("refusal").asString().isBlank()) {
				remember("chat", schemaName, chosen, started, exchange.retries(), "failed", root.path("usage"), 1, "refusal");
				throw new AiException("The AI service declined to read this posting.");
			}
			JsonNode content = message.path("content");
			if (!content.isString() || content.asString().isBlank()) {
				remember("chat", schemaName, chosen, started, exchange.retries(), "failed", root.path("usage"), 1, "empty");
				throw new AiException("The AI service returned nothing.");
			}
			JsonNode parsed = json.readTree(content.asString());
			remember("chat", schemaName, chosen, started, exchange.retries(), "ok", root.path("usage"), 0, "");
			return parsed;
		}
		catch (JacksonException ex) {
			remember("chat", schemaName, chosen, started, exchange.retries(), "failed", null, 1, "invalid_json");
			throw new AiException("The AI service returned something that is not valid JSON.");
		}
		catch (AiException ex) {
			throw ex;
		}
	}

	private Exchange postWithinLimit(String path, String payload, String promptVersion, String calledModel, long started) {
		UUID hold = permits.tryAcquire("openai");
		if (hold == null) {
			remember(path.contains("embedding") ? "embedding" : "chat", promptVersion, calledModel, started, 0, "failed", null, 0,
					"busy");
			throw new AiException("The AI provider is at its concurrency limit. The job will be tried again.");
		}
		try {
			return post(path, payload, 0, promptVersion, calledModel, started);
		}
		finally {
			permits.release(hold);
		}
	}

	private Exchange post(String path, String payload, int retries, String promptVersion, String calledModel, long started) {
		try {
			String body = http.post()
				.uri(path)
				.header("Authorization", "Bearer " + apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(payload)
				.retrieve()
				.body(String.class);
			return new Exchange(body, retries);
		}
		catch (RestClientResponseException ex) {
			int status = ex.getStatusCode().value();
			log.warn("OpenAI call failed status={} model={}", status, calledModel);
			remember(path.contains("embedding") ? "embedding" : "chat", promptVersion, calledModel, started, retries, "failed",
					null, 0, "http_" + status);
			throw new AiException(status == 429 ? "The AI service is busy or out of credit. Try again later."
					: providerMessage(ex, status));
		}
		catch (RestClientException ex) {
			log.warn("OpenAI call could not complete model={} retry={} error={}", calledModel, retries, root(ex));
			if (retries == 0) {
				return post(path, payload, 1, promptVersion, calledModel, started);
			}
			remember(path.contains("embedding") ? "embedding" : "chat", promptVersion, calledModel, started, retries, "failed",
					null, 0, reachError(ex).contains("too long") ? "timeout" : "unreachable");
			throw new AiException(reachError(ex));
		}
	}

	private void remember(String kind, String promptVersion, String calledModel, long started, int retries, String status,
			JsonNode usage, int validationFailures, String errorCode) {
		Integer promptTokens = number(usage, "prompt_tokens");
		Integer completionTokens = number(usage, "completion_tokens");
		runs.record(new AiObservation(calledModel, promptVersion, kind, status, promptTokens, completionTokens,
				(int) ((System.nanoTime() - started) / 1_000_000), retries, validationFailures, errorCode));
	}

	private String providerMessage(RestClientResponseException ex, int status) {
		try {
			String message = json.readTree(ex.getResponseBodyAsString()).path("error").path("message").asString("").strip();
			if (!message.isBlank() && message.length() <= 180 && !message.toLowerCase(Locale.ROOT).contains("sk-")) {
				return message;
			}
		}
		catch (RuntimeException ignored) {
			// The body was not the usual error JSON.
		}
		return "The AI service answered with an error (" + status + ").";
	}

	private static Integer number(JsonNode usage, String field) {
		if (usage == null || !usage.path(field).isNumber()) {
			return null;
		}
		return usage.path(field).asInt();
	}

	private record Exchange(String body, int retries) {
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
