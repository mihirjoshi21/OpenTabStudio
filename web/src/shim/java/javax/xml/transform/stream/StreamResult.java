package javax.xml.transform.stream;

import java.io.OutputStream;

import javax.xml.transform.Result;

public class StreamResult implements Result {

	private final OutputStream stream;

	public StreamResult(OutputStream stream) {
		this.stream = stream;
	}

	public OutputStream getOutputStream() {
		return this.stream;
	}
}
