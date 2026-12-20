package javax.microedition.media;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.ByteArrayOutputStream;

public class ImaAdpcmWavTest {
	private static byte[] imaWav(byte[] block) {
		ByteArrayOutputStream o = new ByteArrayOutputStream();
		o.write("RIFF".getBytes(), 0, 4);
		le32(o, 4 + 8 + 20 + 8 + block.length);
		o.write("WAVEfmt ".getBytes(), 0, 8);
		le32(o, 20);
		le16(o, 0x11); le16(o, 1); le32(o, 8000); le32(o, 4055); le16(o, block.length); le16(o, 4);
		le16(o, 2); le16(o, 1017); // cbSize + samplesPerBlock
		o.write("data".getBytes(), 0, 4);
		le32(o, block.length);
		o.write(block, 0, block.length);
		return o.toByteArray();
	}

	private static void le16(ByteArrayOutputStream o, int v) { o.write(v); o.write(v >> 8); }
	private static void le32(ByteArrayOutputStream o, int v) { le16(o, v); le16(o, v >> 16); }

	@Test
	public void decodesKnownSamples() {
		// header: predictor 0, index 0; then nibbles 7,7,0,0,0,0,0,0 (low nibble first)
		byte[] block = {0, 0, 0, 0, 0x77, 0, 0, 0};
		byte[] pcm = ImaAdpcmWav.decode(imaWav(block));
		assertEquals(44 + 9 * 2, pcm.length);
		short[] expected = {0, 11, 41};
		for (int i = 0; i < expected.length; i++) {
			assertEquals(expected[i], (short) ((pcm[44 + 2 * i] & 0xFF) | pcm[45 + 2 * i] << 8));
		}
		assertArrayEquals("RIFF".getBytes(), java.util.Arrays.copyOf(pcm, 4));
	}

	@Test
	public void ignoresPcmWav() {
		byte[] wav = imaWav(new byte[]{0, 0, 0, 0, 0, 0, 0, 0});
		wav[20] = 1; // format PCM
		assertNull(ImaAdpcmWav.decode(wav));
	}
}
