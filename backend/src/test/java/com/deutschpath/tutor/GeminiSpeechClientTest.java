package com.deutschpath.tutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.deutschpath.ai.WavAudio;
import com.deutschpath.common.config.AiProperties;
import com.deutschpath.common.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class GeminiSpeechClientTest {
  final ObjectMapper json = new ObjectMapper();

  GeminiSpeechClient client(String model, String voice) {
    var gemini = new AiProperties.Gemini("key", "https://example.test/v1beta/", "", "m", "l", "", Duration.ofSeconds(5), 0);
    var voiceCfg = new AppProperties.Voice("gemini", "", voice, model, 20000, 600);
    return new GeminiSpeechClient(gemini, voiceCfg, json);
  }

  @Test
  void requestReadsTheTranscriptVerbatimWithoutGermanMarkersAndWithTheConfiguredVoice() {
    JsonNode body = json.valueToTree(client("", "").body("مرحبا! نقولو ⟦Guten Morgen⟧ في الصباح."));
    assertThat(body.at("/model").asText()).isEqualTo(GeminiSpeechClient.DEFAULT_MODEL);
    assertThat(body.at("/input/0/type").asText()).isEqualTo("user_input");
    assertThat(body.at("/input/0/content/0/text").asText()).isEqualTo("مرحبا! نقولو Guten Morgen في الصباح.");
    assertThat(body.at("/input/0/content/0/annotations/0/type").asText()).isEqualTo("speech_metadata");
    assertThat(body.at("/input/0/content/0/annotations/0/style").asText()).contains("Tunisian").contains("German");
    assertThat(body.at("/response_format/type").asText()).isEqualTo("audio");
    assertThat(body.at("/generation_config/speech_config/0/voice").asText()).isEqualTo(GeminiSpeechClient.DEFAULT_VOICE);
    assertThat(body.at("/store").asBoolean(true)).isFalse();

    JsonNode custom = json.valueToTree(client("gemini-3.8-flash-tts", "Kore").body("Bonjour"));
    assertThat(custom.at("/model").asText()).isEqualTo("gemini-3.8-flash-tts");
    assertThat(custom.at("/generation_config/speech_config/0/voice").asText()).isEqualTo("Kore");
  }

  @Test
  void wavFromTheModelOutputIsReturnedAsIs() throws Exception {
    byte[] wav = GeminiSpeechClient.wav(new byte[4800], 24000);
    JsonNode res = json.readTree("""
        {"steps":[{"type":"user_input"},{"type":"model_output","content":[{"type":"audio","data":"%s"}]}]}
        """.formatted(Base64.getEncoder().encodeToString(wav)));
    assertThat(GeminiSpeechClient.audio(res)).isEqualTo(wav);
  }

  @Test
  void rawPcmIsWrappedIntoAPlayableWav() throws Exception {
    byte[] pcm = new byte[48000]; // one second of 24 kHz mono 16-bit
    JsonNode res = json.readTree("""
        {"output_audio":{"data":"%s"}}
        """.formatted(Base64.getEncoder().encodeToString(pcm)));
    WavAudio wav = WavAudio.parse(GeminiSpeechClient.audio(res));
    assertThat(wav.sampleRate()).isEqualTo(24000);
    assertThat(wav.channels()).isEqualTo(1);
    assertThat(wav.seconds()).isEqualTo(1.0);
  }

  @Test
  void aResponseWithoutAudioIsAProviderError() throws Exception {
    assertThatThrownBy(() -> GeminiSpeechClient.audio(json.readTree("{\"steps\":[{\"type\":\"model_output\",\"content\":[]}]}")))
        .isInstanceOf(SpeechClient.SpeechException.class);
  }
}
