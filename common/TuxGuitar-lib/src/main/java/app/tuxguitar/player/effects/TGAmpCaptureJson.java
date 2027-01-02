package app.tuxguitar.player.effects;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** reads JSON: objects are Map, arrays List, numbers Double, and String, Boolean or null */
class TGAmpCaptureJson {

	private static final int MAXIMUM_DEPTH = 100;

	private final String text;
	private int position;

	private TGAmpCaptureJson(String text) {
		this.text = text;
	}

	static Object parse(String text) throws IOException {
		TGAmpCaptureJson json = new TGAmpCaptureJson(text);
		Object value = json.read(0);
		if (json.next() != 0) {
			throw wrong();
		}
		return value;
	}

	private static IOException wrong() {
		return new IOException("This is not an amp capture");
	}

	/** @return next character which is not a space, 0 at the end */
	private char next() {
		while (this.position < this.text.length() && (this.text.charAt(this.position) <= ' ' || this.text.charAt(this.position) == '\ufeff')) {
			this.position++;
		}
		return (this.position < this.text.length() ? this.text.charAt(this.position) : 0);
	}

	private boolean take(char c) {
		if (this.next() == c) {
			this.position++;
			return true;
		}
		return false;
	}

	private void need(char c) throws IOException {
		if (!this.take(c)) {
			throw wrong();
		}
	}

	private Object read(int depth) throws IOException {
		if (depth > MAXIMUM_DEPTH) {
			throw wrong();
		}
		if (this.take('{')) {
			Map<String, Object> map = new LinkedHashMap<String, Object>();
			while (!this.take('}')) {
				if (!map.isEmpty()) {
					this.need(',');
				}
				this.need('"');
				String key = this.readString();
				this.need(':');
				map.put(key, this.read(depth + 1));
			}
			return map;
		}
		if (this.take('[')) {
			List<Object> list = new ArrayList<Object>();
			while (!this.take(']')) {
				if (!list.isEmpty()) {
					this.need(',');
				}
				list.add(this.read(depth + 1));
			}
			return list;
		}
		if (this.take('"')) {
			return this.readString();
		}
		int start = this.position;
		while (this.position < this.text.length() && ",]} \t\r\n".indexOf(this.text.charAt(this.position)) < 0) {
			this.position++;
		}
		String word = this.text.substring(start, this.position);
		if (word.equals("null")) {
			return null;
		}
		if (word.equals("true") || word.equals("false")) {
			return Boolean.valueOf(word);
		}
		try {
			return Double.valueOf(word);
		} catch (NumberFormatException e) {
			throw wrong();
		}
	}

	private String readString() throws IOException {
		StringBuilder result = new StringBuilder();
		while (this.position < this.text.length()) {
			char c = this.text.charAt(this.position++);
			if (c == '"') {
				return result.toString();
			}
			if (c == '\\' && this.position < this.text.length()) {
				c = this.text.charAt(this.position++);
				if (c == 'u') {
					try {
						c = (char) Integer.parseInt(this.text.substring(this.position, Math.min(this.text.length(), this.position + 4)), 16);
					} catch (NumberFormatException e) {
						throw wrong();
					}
					this.position = Math.min(this.text.length(), this.position + 4);
				} else {
					int index = "nrtbf".indexOf(c);
					c = (index < 0 ? c : "\n\r\t\b\f".charAt(index));
				}
			}
			result.append(c);
		}
		throw wrong();
	}
}
