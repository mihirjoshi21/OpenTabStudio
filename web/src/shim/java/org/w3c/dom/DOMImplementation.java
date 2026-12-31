package org.w3c.dom;

public interface DOMImplementation {
	DocumentType createDocumentType(String name, String publicId, String systemId);
}
