package org.w3c.dom;

public interface Element extends Node {
	boolean hasAttribute(String name);
	String getAttribute(String name);
	void setAttribute(String name, String value);
	NodeList getElementsByTagName(String name);
}
