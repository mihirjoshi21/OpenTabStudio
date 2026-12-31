package org.w3c.dom;

/** part of the standard interface: what readers and writers of files use. TeaVM does not provide it */
public interface Node {
	String getNodeName();
	String getNodeValue();
	void setNodeValue(String value);
	String getTextContent();
	void setTextContent(String text);
	Node getParentNode();
	Node getFirstChild();
	Node getLastChild();
	Node getNextSibling();
	Node appendChild(Node child);
	Node insertBefore(Node child, Node next);
	Node removeChild(Node child);
	Document getOwnerDocument();
	NodeList getChildNodes();
	NamedNodeMap getAttributes();
}
