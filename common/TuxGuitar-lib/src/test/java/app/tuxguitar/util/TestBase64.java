package app.tuxguitar.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Base64;
import java.util.Random;

import org.junit.jupiter.api.Test;

public class TestBase64 {

	@Test
	public void sameAsJava() {
		Random random = new Random(1);
		for (int size = 0; size < 200; size++) {
			byte[] data = new byte[size];
			random.nextBytes(data);
			String text = Base64.getEncoder().encodeToString(data);
			assertEquals(text, TGBase64.encode(data));
			assertArrayEquals(data, TGBase64.decode(text));
			assertArrayEquals(data, TGBase64.decode("\n " + Base64.getMimeEncoder().encodeToString(data) + "\r\n"));
		}
	}
}
