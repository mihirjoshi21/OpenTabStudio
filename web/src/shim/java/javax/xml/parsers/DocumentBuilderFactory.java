package javax.xml.parsers;

public class DocumentBuilderFactory {

	public static DocumentBuilderFactory newInstance() {
		return new DocumentBuilderFactory();
	}

	/** document types are never loaded */
	public void setFeature(String name, boolean value) {
	}

	public void setXIncludeAware(boolean value) {
	}

	public void setExpandEntityReferences(boolean value) {
	}

	public DocumentBuilder newDocumentBuilder() {
		return new DocumentBuilder();
	}
}
