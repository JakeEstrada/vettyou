package com.vettyou.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ElevenLabsSpeechTest {

	@Test
	void aVoiceNeedsAKeyAndAPlainVoiceId() {
		assertThat(ElevenLabsSpeech.ready("secret", "hShVQToVrilb4erEJjSI")).isTrue();
		assertThat(ElevenLabsSpeech.ready("", "hShVQToVrilb4erEJjSI")).isFalse();
		assertThat(ElevenLabsSpeech.ready("secret", "")).isFalse();
		assertThat(ElevenLabsSpeech.ready("secret", "../other")).isFalse();
	}

}
