package org.apache.commons.compress.utils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public class IOUtils {

	public static int copy(InputStream input, OutputStream output) throws IOException {
		byte[] buffer = new byte[8192];
		int total = 0;
		int length;
		while ((length = input.read(buffer)) > 0) {
			output.write(buffer, 0, length);
			total += length;
		}
		return total;
	}

	public static byte[] toByteArray(InputStream input) throws IOException {
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		copy(input, output);
		return output.toByteArray();
	}
}
