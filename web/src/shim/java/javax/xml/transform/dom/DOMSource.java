package javax.xml.transform.dom;

import javax.xml.transform.Source;

import org.w3c.dom.Node;

public class DOMSource implements Source {

	private final Node node;

	public DOMSource(Node node) {
		this.node = node;
	}

	public Node getNode() {
		return this.node;
	}
}
