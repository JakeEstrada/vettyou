package com.vettyou.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class LimmyChatTest {

	@Mock
	private OpenAiClient models;

	@Mock
	private ElevenLabsSpeech speech;

	@Mock
	private LimmyBrief brief;

	@Mock
	private LimmyConversations conversations;

	@Test
	void aReplyIsSpokenAndDoesNotCarryAnotherPersonsWords() {
		when(speech.enabled()).thenReturn(true);
		when(speech.mpeg(anyString())).thenReturn(new byte[] { 1, 2, 3, 4 });
		UUID welderId = UUID.randomUUID();
		UUID nurseId = UUID.randomUUID();
		when(brief.forUser(welderId)).thenReturn("Approved work: stainless pipe.");
		when(brief.forUser(nurseId)).thenReturn("Approved work: med-surg.");
		ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> transcript = ArgumentCaptor.forClass(String.class);
		when(models.reply(system.capture(), transcript.capture(), eq("limmy_reply"), anyString()))
			.thenAnswer(invocation -> "Heard. " + invocation.getArgument(1, String.class));
		LimmyChat limmy = new LimmyChat(models, speech, brief, conversations, "gpt-6.1-terra");

		LimmyChat.LimmyReply welder = limmy.chat(welderId, "welder@example.com",
				new LimmyChatRequest("Hello.", List.of(), null));
		LimmyChat.LimmyReply nurse = limmy.chat(nurseId, "nurse@example.com",
				new LimmyChatRequest("Hello.", List.of(new LimmyChatRequest.Turn("you", "I am a nurse.")), null));

		assertThat(welder.reply()).contains("stainless pipe").doesNotContain("med-surg");
		assertThat(nurse.reply()).contains("med-surg").doesNotContain("stainless");
		assertThat(welder.audio()).isEqualTo("AQIDBA==");
		assertThat(welder.voice()).isEqualTo("hall");
		assertThat(system.getValue()).contains("Career Library").contains("Vettyou estimate").contains("saved record");
		assertThat(transcript.getAllValues().get(0)).doesNotContain("med-surg").doesNotContain("nurse@example.com");
	}

	@Test
	void speechFailureStillReturnsTheWords() {
		when(speech.enabled()).thenReturn(true);
		when(speech.mpeg(anyString())).thenThrow(new ElevenLabsSpeech.SpeechException("down"));
		when(brief.forUser(any())).thenReturn("Record: none.");
		when(models.reply(anyString(), anyString(), eq("limmy_reply"), anyString())).thenReturn("Hello from the hall.");
		LimmyChat limmy = new LimmyChat(models, speech, brief, conversations, "gpt-6.1-terra");

		LimmyChat.LimmyReply reply = limmy.chat(UUID.randomUUID(), "painter@example.com",
				new LimmyChatRequest("Hello", List.of(), null));

		assertThat(reply.reply()).isEqualTo("Hello from the hall.");
		assertThat(reply.audio()).isNull();
		assertThat(reply.voice()).isEqualTo("text");
	}

	@Test
	void aLongReplyIsCutAtASentenceAndABurstStops() {
		assertThat(LimmyChat.spoken("Hello there.")).isEqualTo("Hello there.");
		assertThat(LimmyChat.spoken("Start. " + "word ".repeat(200)).length()).isLessThanOrEqualTo(700);

		when(brief.forUser(any())).thenReturn("Record: none.");
		when(models.reply(anyString(), anyString(), eq("limmy_reply"), anyString())).thenReturn("Ok.");
		when(speech.enabled()).thenReturn(false);
		LimmyChat limmy = new LimmyChat(models, speech, brief, conversations, "gpt-6.1-terra");
		UUID cook = UUID.randomUUID();
		for (int i = 0; i < 20; i++) {
			limmy.chat(cook, "cook@example.com", new LimmyChatRequest("Hi", List.of(), null));
		}
		assertThatThrownBy(() -> limmy.chat(cook, "cook@example.com", new LimmyChatRequest("Hi", List.of(), null)))
			.isInstanceOf(ResponseStatusException.class)
			.hasMessageContaining("short break");
	}

}
