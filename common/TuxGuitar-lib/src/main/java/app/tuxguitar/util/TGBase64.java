package app.tuxguitar.util;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/** java.util.Base64 does not exist before Android 8 */
public class TGBase64 {

	private static final String DIGITS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

	private TGBase64() {
		super();
	}

	public static String encode(byte[] data) {
		StringBuilder text = new StringBuilder((data.length + 2) / 3 * 4);
		for (int i = 0; i < data.length; i += 3) {
			int count = Math.min(3, data.length - i);
			int value = 0;
			for (int j = 0; j < 3; j++) {
				value = (value << 8) | (j < count ? data[i + j] & 0xFF : 0);
			}
			for (int j = 0; j < 4; j++) {
				text.append(j <= count ? DIGITS.charAt((value >> (18 - 6 * j)) & 0x3F) : '=');
			}
		}
		return text.toString();
	}

	/** other characters, such as line breaks, are ignored */
	public static byte[] decode(String text) {
		int[] values = new int[128];
		Arrays.fill(values, -1);
		for (int i = 0; i < DIGITS.length(); i++) {
			values[DIGITS.charAt(i)] = i;
		}
		ByteArrayOutputStream data = new ByteArrayOutputStream(text.length() / 4 * 3);
		int bits = 0;
		int value = 0;
		for (int i = 0; i < text.length() && text.charAt(i) != '='; i++) {
			char c = text.charAt(i);
			if (c < values.length && values[c] >= 0) {
				value = (value << 6) | values[c];
				bits += 6;
				if (bits >= 8) {
					bits -= 8;
					data.write(value >> bits);
					value &= (1 << bits) - 1;
				}
			}
		}
		return data.toByteArray();
	}
}
