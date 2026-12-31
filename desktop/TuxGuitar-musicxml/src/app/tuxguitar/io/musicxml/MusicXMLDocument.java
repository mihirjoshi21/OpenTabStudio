package app.tuxguitar.io.musicxml;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Access to MusicXML documents */
public class MusicXMLDocument {

	public static final String PARTWISE = "score-partwise";
	public static final String TIMEWISE = "score-timewise";

	private static final String CONTAINER = "META-INF/container.xml";
	private static final int MAX_SIZE = 256 * 1024 * 1024;

	private MusicXMLDocument() {
		super();
	}

	public static Document read(InputStream stream) throws Exception {
		byte[] content = readAll(stream);
		if (content.length > 4 && content[0] == 'P' && content[1] == 'K') {
			content = uncompress(content);
		}
		return parse(content);
	}

	private static byte[] readAll(InputStream stream) throws IOException {
		ByteArrayOutputStream content = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		for (int count = stream.read(buffer); count >= 0; count = stream.read(buffer)) {
			content.write(buffer, 0, count);
			if (content.size() > MAX_SIZE) {
				throw new IOException("file is too large");
			}
		}
		return content.toByteArray();
	}

	/** container file tells which file of the archive is the score */
	private static byte[] uncompress(byte[] archive) throws Exception {
		Map<String, byte[]> files = new LinkedHashMap<String, byte[]>();
		ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive));
		for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
			if (entry.getName().endsWith(".xml") || entry.getName().endsWith(".musicxml")) {
				files.put(entry.getName(), readAll(zip));
			}
		}
		if (files.containsKey(CONTAINER)) {
			Element rootFiles = child(parse(files.get(CONTAINER)).getDocumentElement(), "rootfiles");
			for (Element rootFile : children(rootFiles, "rootfile")) {
				if (files.containsKey(rootFile.getAttribute("full-path"))) {
					return files.get(rootFile.getAttribute("full-path"));
				}
			}
		}
		for (Map.Entry<String, byte[]> file : files.entrySet()) {
			if (!file.getKey().startsWith("META-INF/")) {
				return file.getValue();
			}
		}
		throw new IOException("no score in archive");
	}

	private static Document parse(byte[] content) throws Exception {
		DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
		factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
		factory.setExpandEntityReferences(false);
		DocumentBuilder builder = factory.newDocumentBuilder();
		// these files refer to a DTD: never load anything from network or disk
		builder.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
		builder.setErrorHandler(null);
		try {
			return builder.parse(new ByteArrayInputStream(content));
		} catch (SAXException e) {
			// some files are not encoded as they pretend to be
			return builder.parse(new InputSource(new StringReader(new String(content, StandardCharsets.UTF_8).replaceFirst("^\uFEFF", ""))));
		}
	}

	public static List<Element> children(Node parent, String name) {
		List<Element> list = new ArrayList<Element>();
		for (Node node = (parent == null ? null : parent.getFirstChild()); node != null; node = node.getNextSibling()) {
			if (node instanceof Element && (name == null || node.getNodeName().equals(name))) {
				list.add((Element) node);
			}
		}
		return list;
	}

	/** null if it does not exist */
	public static Element child(Node parent, String... path) {
		Node node = parent;
		for (String name : path) {
			List<Element> list = children(node, name);
			if (list.isEmpty()) {
				return null;
			}
			node = list.get(0);
		}
		return (Element) node;
	}

	public static String text(Node parent, String... path) {
		Element element = child(parent, path);
		return (element == null ? null : element.getTextContent().trim());
	}

	public static double number(String text, double defaultValue) {
		try {
			return Double.parseDouble(text.trim());
		} catch (RuntimeException e) {
			return defaultValue;
		}
	}

	public static int integer(Node parent, int defaultValue, String... path) {
		return (int) Math.round(number(text(parent, path), defaultValue));
	}
}
