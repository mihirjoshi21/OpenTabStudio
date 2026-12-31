package javax.xml.parsers;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

import org.w3c.dom.Attr;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** reads XML files in UTF-8, without name spaces. Document types are ignored, nothing is ever loaded from them */
public class DocumentBuilder {

	private String text;
	private int position;

	public Document newDocument() {
		return new TreeNode("#document", null);
	}

	/** nothing is resolved */
	public void setEntityResolver(EntityResolver resolver) {
	}

	public void setErrorHandler(ErrorHandler handler) {
	}

	public Document parse(InputSource source) throws IOException, SAXException {
		StringBuilder content = new StringBuilder();
		Reader reader = source.getCharacterStream();
		char[] buffer = new char[8192];
		int length;
		while ((length = reader.read(buffer)) > 0) {
			content.append(buffer, 0, length);
		}
		return this.parse(content.toString());
	}

	public Document parse(InputStream stream) throws IOException, SAXException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		int length;
		while ((length = stream.read(buffer)) > 0) {
			bytes.write(buffer, 0, length);
		}
		byte[] content = bytes.toByteArray();
		boolean wide = (content.length > 1 && (content[0] == (byte) 0xff && content[1] == (byte) 0xfe || content[0] == (byte) 0xfe && content[1] == (byte) 0xff));
		return this.parse(new String(content, wide ? "UTF-16" : "UTF-8"));
	}

	private Document parse(String content) throws IOException {
		this.text = content;
		this.position = this.text.startsWith("\uFEFF") ? 1 : 0;
		TreeNode document = new TreeNode("#document", null);
		this.parseChildren(document);
		if (document.children.isEmpty()) {
			throw new IOException("empty XML file");
		}
		return document;
	}

	private void parseChildren(TreeNode root) throws IOException {
		List<TreeNode> parents = new ArrayList<TreeNode>();
		TreeNode parent = root;
		while (this.position < this.text.length()) {
			if (this.text.charAt(this.position) != '<') {
				int end = this.text.indexOf('<', this.position);
				end = (end < 0 ? this.text.length() : end);
				if (parent != root) {
					parent.add(new TreeNode("#text", decode(this.text.substring(this.position, end))));
				}
				this.position = end;
			} else if (this.text.startsWith("<?", this.position)) {
				this.skipAfter("?>");
			} else if (this.text.startsWith("<!--", this.position)) {
				this.skipAfter("-->");
			} else if (this.text.startsWith("<![CDATA[", this.position)) {
				int start = this.position + 9;
				this.skipAfter("]]>");
				parent.add(new TreeNode("#cdata-section", this.text.substring(start, this.position - 3)));
			} else if (this.text.startsWith("<!", this.position)) {
				this.skipDocumentType();
			} else if (this.text.startsWith("</", this.position)) {
				int start = this.position + 2;
				this.skipAfter(">");
				if (parents.isEmpty() || !this.text.substring(start, this.position - 1).trim().equals(parent.name)) {
					throw new IOException("unexpected end of element");
				}
				parent = parents.remove(parents.size() - 1);
			} else {
				this.position ++;
				TreeNode element = new TreeNode(this.readName(), null);
				parent.add(element);
				if (this.readAttributes(element)) {
					parents.add(parent);
					parent = element;
				}
			}
		}
		if (parent != root) {
			throw new IOException("unexpected end of file");
		}
	}

	private void skipDocumentType() throws IOException {
		int declarations = this.text.indexOf('[', this.position);
		int end = this.text.indexOf('>', this.position);
		if (declarations >= 0 && declarations < end) {
			this.skipAfter("]");
		}
		this.skipAfter(">");
	}

	private void skipAfter(String end) throws IOException {
		int index = this.text.indexOf(end, this.position);
		if (index < 0) {
			throw new IOException("unexpected end of file");
		}
		this.position = index + end.length();
	}

	private char current() throws IOException {
		if (this.position >= this.text.length()) {
			throw new IOException("unexpected end of file");
		}
		return this.text.charAt(this.position);
	}

	private void skipSpaces() throws IOException {
		while (this.current() <= ' ') {
			this.position ++;
		}
	}

	private String readName() throws IOException {
		int start = this.position;
		while (this.current() > ' ' && "=/>".indexOf(this.current()) < 0) {
			this.position ++;
		}
		if (start == this.position) {
			throw new IOException("missing name");
		}
		return this.text.substring(start, this.position);
	}

	/** @return true if the element has a content */
	private boolean readAttributes(TreeNode element) throws IOException {
		while (true) {
			this.skipSpaces();
			if (this.current() == '>') {
				this.position ++;
				return true;
			}
			if (this.current() == '/') {
				this.skipAfter(">");
				return false;
			}
			String name = this.readName();
			this.skipSpaces();
			if (this.current() != '=') {
				throw new IOException("missing value of attribute");
			}
			this.position ++;
			this.skipSpaces();
			char quote = this.current();
			int start = ++ this.position;
			if (quote != '"' && quote != '\'') {
				throw new IOException("missing quote");
			}
			this.skipAfter(String.valueOf(quote));
			element.attributes.add(new TreeNode(name, decode(this.text.substring(start, this.position - 1))));
		}
	}

	private static String decode(String value) throws IOException {
		value = value.replace("\r\n", "\n");
		if (value.indexOf('&') < 0) {
			return value;
		}
		StringBuilder result = new StringBuilder();
		int position = 0;
		int start;
		while ((start = value.indexOf('&', position)) >= 0) {
			int end = value.indexOf(';', start);
			if (end < 0) {
				throw new IOException("invalid entity");
			}
			result.append(value, position, start);
			String name = value.substring(start + 1, end);
			if (name.startsWith("#x")) {
				result.appendCodePoint(Integer.parseInt(name.substring(2), 16));
			} else if (name.startsWith("#")) {
				result.appendCodePoint(Integer.parseInt(name.substring(1)));
			} else if (name.equals("amp")) {
				result.append('&');
			} else if (name.equals("lt")) {
				result.append('<');
			} else if (name.equals("gt")) {
				result.append('>');
			} else if (name.equals("quot")) {
				result.append('"');
			} else if (name.equals("apos")) {
				result.append('\'');
			} else {
				throw new IOException("unknown entity");
			}
			position = end + 1;
		}
		return result.append(value.substring(position)).toString();
	}

	private static class TreeNode implements Document, Element, Attr {

		private final String name;
		private String value;
		private final TreeList children = new TreeList();
		private final TreeList attributes = new TreeList();
		private TreeNode parent;
		private TreeNode next;

		private TreeNode(String name, String value) {
			this.name = name;
			this.value = value;
		}

		private void add(TreeNode child) {
			if (!this.children.isEmpty()) {
				this.children.get(this.children.size() - 1).next = child;
			}
			child.parent = this;
			this.children.add(child);
		}

		public String getNodeName() {
			return this.name;
		}

		public String getNodeValue() {
			return this.value;
		}

		public void setNodeValue(String value) {
			this.value = value;
		}

		public String getTextContent() {
			if (this.value != null) {
				return this.value;
			}
			StringBuilder content = new StringBuilder();
			for (TreeNode child : this.children) {
				content.append(child.getTextContent());
			}
			return content.toString();
		}

		public void setTextContent(String text) {
			this.children.clear();
			if (text != null && text.length() > 0) {
				this.add(new TreeNode("#text", text));
			}
		}

		public Node getParentNode() {
			return this.parent;
		}

		public Node getFirstChild() {
			return this.children.item(0);
		}

		public Node getLastChild() {
			return this.children.item(this.children.size() - 1);
		}

		public Node getNextSibling() {
			return this.next;
		}

		public Node appendChild(Node child) {
			this.add((TreeNode) child);
			return child;
		}

		public Node insertBefore(Node child, Node next) {
			int index = (next == null ? -1 : this.children.indexOf(next));
			if (index < 0) {
				return this.appendChild(child);
			}
			TreeNode node = (TreeNode) child;
			node.parent = this;
			node.next = (TreeNode) next;
			if (index > 0) {
				this.children.get(index - 1).next = node;
			}
			this.children.add(index, node);
			return child;
		}

		public Node removeChild(Node child) {
			int index = this.children.indexOf(child);
			if (index > 0) {
				this.children.get(index - 1).next = ((TreeNode) child).next;
			}
			this.children.remove(index);
			((TreeNode) child).parent = null;
			((TreeNode) child).next = null;
			return child;
		}

		public Document getOwnerDocument() {
			TreeNode root = this;
			while (root.parent != null) {
				root = root.parent;
			}
			return root;
		}

		public NodeList getChildNodes() {
			return this.children;
		}

		public NamedNodeMap getAttributes() {
			return this.attributes;
		}

		public boolean hasAttribute(String name) {
			return (this.attributes.getNamedItem(name) != null);
		}

		public String getAttribute(String name) {
			Node attribute = this.attributes.getNamedItem(name);
			return (attribute == null ? "" : attribute.getNodeValue());
		}

		public void setAttribute(String name, String value) {
			this.attributes.setNamedItem(new TreeNode(name, value));
		}

		public NodeList getElementsByTagName(String name) {
			TreeList list = new TreeList();
			this.findElements(name, list);
			return list;
		}

		private void findElements(String name, TreeList list) {
			for (TreeNode child : this.children) {
				if (child.name.equals(name)) {
					list.add(child);
				}
				child.findElements(name, list);
			}
		}

		public Element getDocumentElement() {
			return (Element) this.getFirstChild();
		}

		public Element createElement(String name) {
			return new TreeNode(name, null);
		}

		public Attr createAttribute(String name) {
			return new TreeNode(name, "");
		}

		public DOMImplementation getImplementation() {
			return new DOMImplementation() {
				public DocumentType createDocumentType(String name, String publicId, String systemId) {
					return new DocumentType() {
						public String getPublicId() {
							return publicId;
						}

						public String getSystemId() {
							return systemId;
						}
					};
				}
			};
		}
	}

	private static class TreeList extends ArrayList<TreeNode> implements NodeList, NamedNodeMap {

		private static final long serialVersionUID = 1L;

		public int getLength() {
			return this.size();
		}

		public Node item(int index) {
			return (index >= 0 && index < this.size() ? this.get(index) : null);
		}

		public Node getNamedItem(String name) {
			for (TreeNode node : this) {
				if (node.name.equals(name)) {
					return node;
				}
			}
			return null;
		}

		public Node setNamedItem(Node node) {
			Node previous = this.getNamedItem(node.getNodeName());
			if (previous != null) {
				this.remove(previous);
			}
			this.add((TreeNode) node);
			return previous;
		}
	}
}
