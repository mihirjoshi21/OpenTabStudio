package javax.xml.transform;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/** writes a document in UTF-8 */
public class Transformer {

	private final Map<String, String> properties = new HashMap<String, String>();

	public void setOutputProperty(String name, String value) {
		this.properties.put(name, value);
	}

	public void transform(Source source, Result result) throws TransformerException {
		boolean indent = "yes".equals(this.properties.get(OutputKeys.INDENT));
		Node root = ((DOMSource) source).getNode().getFirstChild();
		StringBuilder text = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>");
		if (indent) {
			text.append('\n');
		}
		if (this.properties.containsKey(OutputKeys.DOCTYPE_SYSTEM)) {
			text.append("<!DOCTYPE ").append(root.getNodeName()).append(" PUBLIC \"").append(this.properties.get(OutputKeys.DOCTYPE_PUBLIC))
				.append("\" \"").append(this.properties.get(OutputKeys.DOCTYPE_SYSTEM)).append("\">\n");
		}
		this.write(root, text, indent, 0);
		try {
			((StreamResult) result).getOutputStream().write(text.toString().getBytes("UTF-8"));
		} catch (IOException e) {
			throw new TransformerException(e);
		}
	}

	private void write(Node node, StringBuilder text, boolean indent, int level) {
		if (node.getNodeValue() != null) {
			encode(node.getNodeValue(), text, false);
			return;
		}
		text.append('<').append(node.getNodeName());
		NamedNodeMap attributes = node.getAttributes();
		for (int i = 0; i < attributes.getLength(); i ++) {
			text.append(' ').append(attributes.item(i).getNodeName()).append("=\"");
			encode(attributes.item(i).getNodeValue(), text, true);
			text.append('"');
		}
		Node child = node.getFirstChild();
		if (child == null) {
			text.append("/>");
		} else {
			boolean lines = indent && child.getNodeValue() == null;
			text.append('>');
			for (; child != null; child = child.getNextSibling()) {
				if (lines) {
					newLine(text, level + 1);
				}
				this.write(child, text, indent, level + 1);
			}
			if (lines) {
				newLine(text, level);
			}
			text.append("</").append(node.getNodeName()).append('>');
		}
		if (indent && level == 0) {
			text.append('\n');
		}
	}

	private static void newLine(StringBuilder text, int level) {
		text.append('\n');
		for (int i = 0; i < level; i ++) {
			text.append("    ");
		}
	}

	private static void encode(String value, StringBuilder text, boolean attribute) {
		for (int i = 0; i < value.length(); i ++) {
			char c = value.charAt(i);
			if (c == '&') {
				text.append("&amp;");
			} else if (c == '<') {
				text.append("&lt;");
			} else if (c == '>') {
				text.append("&gt;");
			} else if (c == '"' && attribute) {
				text.append("&quot;");
			} else if (c == '\r' || (attribute && (c == '\n' || c == '\t'))) {
				text.append("&#").append((int) c).append(';');
			} else if (c >= ' ' || c == '\n' || c == '\t') {	// other ones are not allowed in XML
				text.append(c);
			}
		}
	}
}
