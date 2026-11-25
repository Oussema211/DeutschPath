package com.deutschpath.ai;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Minimal, strict WAV (RIFF / PCM 16-bit) inspection: validates the header and computes the exact
 * duration, so limits are enforced on real audio length rather than on what the client claims.
 */
public record WavAudio(int sampleRate, int channels, int bitsPerSample, int dataBytes, double seconds) {

  public static WavAudio parse(byte[] b) {
    if (b == null || b.length < 44) throw new IllegalArgumentException("not a WAV file");
    ByteBuffer buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
    if (!tag(b, 0, "RIFF") || !tag(b, 8, "WAVE")) throw new IllegalArgumentException("not a WAV file");
    int pos = 12;
    Integer rate = null;
    int channels = 0;
    int bits = 0;
    while (pos + 8 <= b.length) {
      String id = new String(b, pos, 4, java.nio.charset.StandardCharsets.US_ASCII);
      long size = Integer.toUnsignedLong(buf.getInt(pos + 4));
      int body = pos + 8;
      if ("fmt ".equals(id)) {
        if (size < 16 || body + 16 > b.length) throw new IllegalArgumentException("bad fmt chunk");
        int format = Short.toUnsignedInt(buf.getShort(body));
        channels = Short.toUnsignedInt(buf.getShort(body + 2));
        rate = buf.getInt(body + 4);
        bits = Short.toUnsignedInt(buf.getShort(body + 14));
        if (format != 1) throw new IllegalArgumentException("only PCM WAV is accepted");
        if (channels < 1 || channels > 2) throw new IllegalArgumentException("mono or stereo only");
        if (rate < 8000 || rate > 48000) throw new IllegalArgumentException("unsupported sample rate");
        if (bits != 16) throw new IllegalArgumentException("16-bit PCM only");
      } else if ("data".equals(id)) {
        if (rate == null) throw new IllegalArgumentException("fmt chunk missing");
        int dataBytes = (int) Math.min(size, b.length - body);
        double seconds = dataBytes / (double) (rate * channels * (bits / 8));
        return new WavAudio(rate, channels, bits, dataBytes, seconds);
      }
      pos = body + (int) Math.min(size + (size & 1), Integer.MAX_VALUE - body);
    }
    throw new IllegalArgumentException("no audio data");
  }

  private static boolean tag(byte[] b, int at, String t) {
    for (int i = 0; i < 4; i++) if (b[at + i] != t.charAt(i)) return false;
    return true;
  }
}
