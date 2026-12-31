package org.w3c.dom;

public interface Document extends Node {
	Element getDocumentElement();
	Element createElement(String name);
	Attr createAttribute(String name);
	NodeList getElementsByTagName(String name);
	DOMImplementation getImplementation();
}
