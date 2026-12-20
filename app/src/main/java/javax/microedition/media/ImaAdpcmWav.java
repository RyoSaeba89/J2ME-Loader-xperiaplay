/*
 * Copyright 2026 J2ME Loader contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package javax.microedition.media;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * Converts IMA ADPCM WAV files (format 0x11) to 16-bit PCM WAV:
 * Android 2.3's media framework can't play them (upstream uses ffmpeg-kit, which needs API 24).
 */
final class ImaAdpcmWav {
	private static final int[] INDEX_TABLE = {-1, -1, -1, -1, 2, 4, 6, 8};
	private static final int[] STEP_TABLE = {
			7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
			50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230,
			253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963,
			1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327,
			3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487,
			12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
	};

	private ImaAdpcmWav() {
	}

	/** @return the converted file, or null if src is not an IMA ADPCM WAV */
	static File convert(File src) throws IOException {
		byte[] wav;
		try (InputStream in = new FileInputStream(src)) {
			ByteArrayOutputStream bos = new ByteArrayOutputStream((int) src.length());
			byte[] buf = new byte[8192];
			int n;
			while ((n = in.read(buf)) != -1) {
				bos.write(buf, 0, n);
			}
			wav = bos.toByteArray();
		}
		byte[] pcm = decode(wav);
		if (pcm == null) {
			return null;
		}
		File dst = new File(src.getPath() + "_pcm.wav");
		try (FileOutputStream out = new FileOutputStream(dst)) {
			out.write(pcm);
		}
		return dst;
	}

	/** @return a PCM 16-bit WAV, or null if wav is not IMA ADPCM */
	static byte[] decode(byte[] wav) {
		if (wav.length < 12 || !tag(wav, 0, "RIFF") || !tag(wav, 8, "WAVE")) {
			return null;
		}
		int channels = 0, rate = 0, blockAlign = 0, dataOff = -1, dataLen = 0;
		boolean ima = false;
		for (int pos = 12; pos + 8 <= wav.length; ) {
			int size = le32(wav, pos + 4);
			if (size < 0) {
				return null;
			}
			int body = pos + 8;
			if (tag(wav, pos, "fmt ") && body + 16 <= wav.length) {
				ima = le16(wav, body) == 0x11 && le16(wav, body + 14) == 4;
				channels = le16(wav, body + 2);
				rate = le32(wav, body + 4);
				blockAlign = le16(wav, body + 12);
			} else if (tag(wav, pos, "data")) {
				dataOff = body;
				dataLen = Math.min(size, wav.length - body);
				break;
			}
			pos = body + size + (size & 1);
		}
		if (!ima || dataOff < 0 || channels < 1 || channels > 2 || blockAlign < 4 * channels) {
			return null;
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream(dataLen * 4 + 44);
		writeHeader(out, channels, rate, 0);
		int[] predictor = new int[channels];
		int[] index = new int[channels];
		short[][] samples = new short[channels][];
		for (int block = dataOff; block + 4 * channels <= dataOff + dataLen; block += blockAlign) {
			int end = Math.min(block + blockAlign, dataOff + dataLen);
			int perChannel = 1 + (end - block - 4 * channels) / channels * 2;
			for (int c = 0; c < channels; c++) {
				int h = block + 4 * c;
				predictor[c] = (short) le16(wav, h);
				index[c] = Math.min(Math.max(wav[h + 2] & 0xFF, 0), 88);
				samples[c] = new short[perChannel];
				samples[c][0] = (short) predictor[c];
			}
			// data: groups of 4 bytes (8 samples) per channel, interleaved
			int p = block + 4 * channels;
			int[] filled = new int[channels];
			Arrays.fill(filled, 1);
			while (p + 4 * channels <= end) {
				for (int c = 0; c < channels; c++) {
					for (int i = 0; i < 4; i++) {
						int b = wav[p++] & 0xFF;
						for (int nib = 0; nib < 2; nib++) {
							int code = nib == 0 ? b & 0x0F : b >> 4;
							int step = STEP_TABLE[index[c]];
							int diff = step >> 3;
							if ((code & 4) != 0) diff += step;
							if ((code & 2) != 0) diff += step >> 1;
							if ((code & 1) != 0) diff += step >> 2;
							predictor[c] += (code & 8) != 0 ? -diff : diff;
							predictor[c] = Math.max(-32768, Math.min(32767, predictor[c]));
							index[c] = Math.max(0, Math.min(88, index[c] + INDEX_TABLE[code & 7]));
							samples[c][filled[c]++] = (short) predictor[c];
						}
					}
				}
			}
			for (int s = 0; s < filled[0]; s++) {
				for (int c = 0; c < channels; c++) {
					short v = samples[c][s];
					out.write(v & 0xFF);
					out.write((v >> 8) & 0xFF);
				}
			}
		}
		byte[] result = out.toByteArray();
		int pcmLen = result.length - 44;
		putLe32(result, 4, 36 + pcmLen);
		putLe32(result, 40, pcmLen);
		return result;
	}

	private static void writeHeader(ByteArrayOutputStream out, int channels, int rate, int dataLen) {
		byte[] h = new byte[44];
		System.arraycopy("RIFF".getBytes(), 0, h, 0, 4);
		putLe32(h, 4, 36 + dataLen);
		System.arraycopy("WAVEfmt ".getBytes(), 0, h, 8, 8);
		putLe32(h, 16, 16);
		h[20] = 1; // PCM
		h[22] = (byte) channels;
		putLe32(h, 24, rate);
		putLe32(h, 28, rate * channels * 2);
		h[32] = (byte) (channels * 2);
		h[34] = 16;
		System.arraycopy("data".getBytes(), 0, h, 36, 4);
		putLe32(h, 40, dataLen);
		out.write(h, 0, 44);
	}

	private static boolean tag(byte[] b, int off, String tag) {
		return off + 4 <= b.length && b[off] == tag.charAt(0) && b[off + 1] == tag.charAt(1)
				&& b[off + 2] == tag.charAt(2) && b[off + 3] == tag.charAt(3);
	}

	private static int le16(byte[] b, int off) {
		return (b[off] & 0xFF) | (b[off + 1] & 0xFF) << 8;
	}

	private static int le32(byte[] b, int off) {
		return le16(b, off) | le16(b, off + 2) << 16;
	}

	private static void putLe32(byte[] b, int off, int v) {
		b[off] = (byte) v;
		b[off + 1] = (byte) (v >> 8);
		b[off + 2] = (byte) (v >> 16);
		b[off + 3] = (byte) (v >> 24);
	}
}
