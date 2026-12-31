package app.opentabstudio.web;

import java.util.ArrayList;
import java.util.List;

/** writes objects for the page */
public class Json {

	private final StringBuilder text = new StringBuilder();
	private final List<Character> brackets = new ArrayList<Character>();
	private boolean first = true;

	private void next(String name) {
		if (!this.first) {
			this.text.append(',');
		}
		this.first = false;
		if (name != null) {
			this.quote(name);
			this.text.append(':');
		}
	}

	private Json open(String name, char opening, char closing) {
		this.next(name);
		this.text.append(opening);
		this.brackets.add(closing);
		this.first = true;
		return this;
	}

	/** @param name null inside of a list */
	public Json object(String name) {
		return this.open(name, '{', '}');
	}

	public Json list(String name) {
		return this.open(name, '[', ']');
	}

	public Json end() {
		this.text.append(this.brackets.remove(this.brackets.size() - 1).charValue());
		this.first = false;
		return this;
	}

	public Json add(String name, String value) {
		this.next(name);
		this.quote(value == null ? "" : value);
		return this;
	}

	public Json add(String name, double value) {
		this.next(name);
		if (value == Math.rint(value) && Math.abs(value) < 1e9) {
			this.text.append((int) value);
		} else {
			this.text.append(value);
		}
		return this;
	}

	public Json add(String name, boolean value) {
		this.next(name);
		this.text.append(value);
		return this;
	}

	private void quote(String value) {
		this.text.append('"');
		for (int i = 0; i < value.length(); i ++) {
			char c = value.charAt(i);
			if (c == '"' || c == '\\') {
				this.text.append('\\').append(c);
			} else if (c == '\n') {
				this.text.append("\\n");
			} else {
				this.text.append(c < ' ' ? ' ' : c);
			}
		}
		this.text.append('"');
	}

	public String toString() {
		return this.text.toString();
	}
}
