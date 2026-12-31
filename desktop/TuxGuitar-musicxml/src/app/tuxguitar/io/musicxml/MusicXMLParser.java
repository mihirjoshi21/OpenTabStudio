package app.tuxguitar.io.musicxml;

import static app.tuxguitar.io.musicxml.MusicXMLDocument.child;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.children;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.integer;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.number;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.text;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMarker;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGSong;

/** Builds a song from a MusicXML document. This class reads what is common to all tracks, see MusicXMLPartParser for the notes */
public class MusicXMLParser {

	public static final long QUARTER = TGDuration.WHOLE_PRECISE_DURATION / 4;

	private static final String[] TYPES = {"whole", "half", "quarter", "eighth", "16th", "32nd", "64th"};

	private final TGFactory factory;
	private final TGSongManager manager;
	private final Element root;
	private final TGSong song;
	/** measures of each part. With "timewise" documents, these elements are named "part", but have the same content */
	private final Map<String, List<Element>> parts = new LinkedHashMap<String, List<Element>>();

	public MusicXMLParser(TGFactory factory, Document document) {
		this.factory = factory;
		this.manager = new TGSongManager(factory);
		this.root = document.getDocumentElement();
		this.song = factory.newSong();
	}

	public TGSong parse() throws IOException {
		this.parseInformation();
		this.findMeasures();
		this.createHeaders();
		this.parseTempo();
		for (List<Element> measures : this.parts.values()) {
			this.parseStructure(measures);
		}
		Map<String, Element> descriptions = new LinkedHashMap<String, Element>();
		for (Element description : children(child(this.root, "part-list"), "score-part")) {
			descriptions.put(description.getAttribute("id"), description);
		}
		for (Map.Entry<String, List<Element>> part : this.parts.entrySet()) {
			new MusicXMLPartParser(this.factory, this.manager, this.song, descriptions.get(part.getKey()), part.getValue()).parse();
		}
		if (this.song.countTracks() == 0 || this.song.countMeasureHeaders() == 0) {
			throw new IOException("no music in this file");
		}
		return this.song;
	}

	private void parseInformation() {
		String title = text(this.root, "work", "work-title");
		String movement = text(this.root, "movement-title");
		this.song.setName(title != null && !title.isEmpty() ? title : movement != null ? movement : "");
		for (Element creator : children(child(this.root, "identification"), "creator")) {
			String type = creator.getAttribute("type");
			String name = creator.getTextContent().trim();
			if (type.equals("composer") || type.isEmpty()) {
				this.song.setAuthor(name);
			} else if (type.equals("artist") || type.equals("performer")) {
				this.song.setArtist(name);
			} else if (type.equals("transcriber") || type.equals("arranger")) {
				this.song.setTranscriber(name);
			}
		}
		String rights = text(this.root, "identification", "rights");
		if (rights != null) {
			this.song.setCopyright(rights);
		}
	}

	private void findMeasures() {
		boolean timewise = this.root.getNodeName().equals(MusicXMLDocument.TIMEWISE);
		for (Element outer : children(this.root, timewise ? "measure" : "part")) {
			for (Element inner : children(outer, timewise ? "part" : "measure")) {
				Element identified = (timewise ? inner : outer);
				if (timewise) {
					for (String name : new String[] {"number", "implicit"}) {
						if (outer.hasAttribute(name)) inner.setAttribute(name, outer.getAttribute(name));
					}
				}
				this.parts.computeIfAbsent(identified.getAttribute("id"), id -> new ArrayList<Element>()).add(inner);
			}
		}
	}

	private void createHeaders() {
		int count = 0;
		for (List<Element> measures : this.parts.values()) {
			count = Math.max(count, measures.size());
		}
		long[] lengths = this.getLengths(count);
		int numerator = 4;
		int denominator = 4;
		long start = TGDuration.getPreciseStartingPoint();
		for (int m = 0; m < count; m++) {
			for (List<Element> measures : this.parts.values()) {
				Element time = null;
				for (Element attributes : children(m < measures.size() ? measures.get(m) : null, "attributes")) {
					time = (child(attributes, "time") != null ? child(attributes, "time") : time);
				}
				if (time != null && text(time, "beats") != null) {
					int beats = 0;
					for (String value : text(time, "beats").split("\\+")) {
						beats += (int) number(value, 0);
					}
					int unit = integer(time, 4, "beat-type");
					if (beats > 0 && beats <= 64 && unit > 0 && unit <= TGDuration.SHORTEST && Integer.bitCount(unit) == 1) {
						numerator = beats;
						denominator = unit;
					}
					break;
				}
			}
			TGMeasureHeader header = this.factory.newHeader();
			header.setNumber(m + 1);
			header.getTimeSignature().setNumerator(numerator);
			header.getTimeSignature().getDenominator().setValue(denominator);
			this.extend(header, lengths[m]);
			header.setStart(TGDuration.toTime(start));
			header.setPreciseStart(start);
			this.song.addMeasureHeader(header);
			start += header.getPreciseLength();
		}
	}

	private long[] getLengths(int count) {
		long[] lengths = new long[count];
		for (List<Element> measures : this.parts.values()) {
			double divisions = getInitialDivisions(this.root);
			for (int m = 0; m < measures.size(); m++) {
				long[] position = {0};
				for (Element element : children(measures.get(m), null)) {
					divisions = move(element, divisions, position);
					if (element.getNodeName().equals("note")) {
						lengths[m] = Math.max(lengths[m], position[0]);
					}
				}
			}
		}
		return lengths;
	}

	/** some measures have no time signature, or do not respect it: only this one is modified, to keep all notes */
	private void extend(TGMeasureHeader header, long length) {
		if (length > header.getPreciseLength() + QUARTER / 128) {
			for (int denominator = header.getTimeSignature().getDenominator().getValue(); denominator <= TGDuration.SHORTEST; denominator *= 2) {
				long unit = 4 * QUARTER / denominator;
				if (length % unit == 0 || denominator == TGDuration.SHORTEST) {
					header.getTimeSignature().setNumerator((int) ((length + unit - 1) / unit));
					header.getTimeSignature().getDenominator().setValue(denominator);
					return;
				}
			}
		}
	}

	private void parseTempo() {
		TreeMap<Long, double[]> tempos = new TreeMap<Long, double[]>();	// value, base, dotted
		for (List<Element> measures : this.parts.values()) {
			double divisions = getInitialDivisions(this.root);
			for (int m = 0; m < measures.size(); m++) {
				long[] position = {0};
				for (Element element : children(measures.get(m), null)) {
					divisions = move(element, divisions, position);
					Element sound = (element.getNodeName().equals("sound") ? element : child(element, "sound"));
					Element metronome = null;
					for (Element type : children(element.getNodeName().equals("direction") ? element : null, "direction-type")) {
						metronome = (metronome == null ? child(type, "metronome") : metronome);
					}
					double[] tempo = null;
					int base = getTypeValue(text(metronome, "beat-unit"));
					double perMinute = number(text(metronome, "per-minute"), 0);
					if (base != 0 && perMinute > 0) {
						tempo = new double[] {perMinute, base, child(metronome, "beat-unit-dot") != null ? 1 : 0};
					} else if (sound != null && number(sound.getAttribute("tempo"), 0) > 0) {
						tempo = new double[] {number(sound.getAttribute("tempo"), 0), TGDuration.QUARTER, 0};
					}
					if (tempo != null) {
						TGMeasureHeader header = this.song.getMeasureHeader(m);
						tempos.putIfAbsent(header.getPreciseStart() + Math.min(position[0], header.getPreciseLength() - 1), tempo);
					}
				}
			}
			if (!tempos.isEmpty()) {
				break;
			}
		}
		double[] last = {120, TGDuration.QUARTER, 0};
		for (int m = 0; m < this.song.countMeasureHeaders(); m++) {
			TGMeasureHeader header = this.song.getMeasureHeader(m);
			double[] first = tempos.remove(header.getPreciseStart());
			last = (first == null ? last : first);
			header.getTempo().setValueBase(last[0], (int) last[1], last[2] != 0);
			while (!tempos.isEmpty() && tempos.firstKey() < header.getPreciseStart() + header.getPreciseLength()) {
				Map.Entry<Long, double[]> change = tempos.pollFirstEntry();
				last = change.getValue();
				double quarters = last[0] * TGDuration.QUARTER / last[1] * (last[2] != 0 ? 1.5 : 1);
				header.getAutomations().add(new TGAutomation(TGAutomationType.TEMPO, TGDuration.toTime(change.getKey() - header.getPreciseStart()), quarters, false));
			}
		}
	}

	/** a part should define it before its first note. If it does not, other parts give a better value than 1 */
	public static double getInitialDivisions(Element root) {
		NodeList list = root.getElementsByTagName("divisions");
		double value = (list.getLength() == 0 ? 0 : number(list.item(0).getTextContent(), 0));
		return (value > 0 ? value : 1);
	}

	/** follows position in measure. @return divisions of a quarter */
	public static double move(Element element, double divisions, long[] position) {
		String name = element.getNodeName();
		if (name.equals("attributes")) {
			double value = number(text(element, "divisions"), 0);
			return (value > 0 ? value : divisions);
		}
		long duration = getDuration(element, divisions);
		if (name.equals("backup")) {
			position[0] = Math.max(0, position[0] - duration);
		} else if (name.equals("forward") || (name.equals("note") && child(element, "chord") == null && child(element, "grace") == null)) {
			position[0] += duration;
		}
		return divisions;
	}

	public static long getDuration(Element element, double divisions) {
		return Math.max(0, Math.round(number(text(element, "duration"), 0) * QUARTER / divisions));
	}

	/** 0 if there is no equivalent */
	public static int getTypeValue(String type) {
		for (int i = 0; i < TYPES.length; i++) {
			if (TYPES[i].equals(type)) return (1 << i);
		}
		return 0;
	}

	/** repeats, markers, directions */
	private void parseStructure(List<Element> measures) {
		int ending = 0;
		for (int m = 0; m < measures.size(); m++) {
			TGMeasureHeader header = this.song.getMeasureHeader(m);
			boolean endOfEnding = false;
			for (Element element : children(measures.get(m), null)) {
				if (element.getNodeName().equals("barline")) {
					Element repeat = child(element, "repeat");
					if (repeat != null && repeat.getAttribute("direction").equals("forward")) {
						header.setRepeatOpen(true);
					} else if (repeat != null) {
						header.setRepeatClose((int) Math.max(1, number(repeat.getAttribute("times"), 2) - 1));
					}
					Element endingElement = child(element, "ending");
					if (endingElement != null && endingElement.getAttribute("type").equals("start")) {
						ending = 0;
						for (String number : endingElement.getAttribute("number").split("[^0-9]+")) {
							int value = (int) number(number, 0);
							if (value >= 1 && value <= 8) ending |= (1 << (value - 1));
						}
					} else if (endingElement != null) {
						endOfEnding = true;
					}
				} else if (element.getNodeName().equals("direction")) {
					this.parseDirection(element, header);
				}
			}
			if (ending != 0) {
				header.setRepeatAlternative(ending);
			}
			if (endOfEnding) {
				ending = 0;
			}
		}
	}

	private void parseDirection(Element element, TGMeasureHeader header) {
		boolean found = false;
		for (Element type : children(element, "direction-type")) {
			String marker = text(type, "rehearsal");
			if (marker != null && !marker.isEmpty() && !header.hasMarker()) {
				TGMarker tgMarker = this.factory.newMarker();
				tgMarker.setMeasure(header.getNumber());
				tgMarker.setTitle(marker);
				header.setMarker(tgMarker);
			}
			if (child(type, "segno") != null) header.setDirection(TGDirection.SEGNO, true);
			if (child(type, "coda") != null) header.setDirection(TGDirection.CODA, true);
			for (Element words : children(type, "words")) {
				TGDirection direction = getDirection(words.getTextContent());
				if (direction != null) {
					header.setDirection(direction, true);
					found = true;
				}
			}
		}
		Element sound = child(element, "sound");
		if (!found && sound != null) {
			if (sound.getAttribute("dacapo").equals("yes")) header.setDirection(TGDirection.DA_CAPO, true);
			if (sound.hasAttribute("dalsegno")) header.setDirection(TGDirection.DAL_SEGNO, true);
			if (sound.hasAttribute("fine")) header.setDirection(TGDirection.FINE, true);
			if (sound.hasAttribute("tocoda")) header.setDirection(TGDirection.TO_CODA, true);
		}
	}

	/** null if text is not a direction */
	public static TGDirection getDirection(String text) {
		String words = text.toLowerCase(Locale.ROOT).replace(".", "").replaceAll("\\s+", " ").trim();
		words = words.replace("da capo", "dc").replace("d c", "dc").replace("dal segno", "ds").replace("d s", "ds").replace("dal double segno", "dss");
		switch (words) {
			case "fine": return TGDirection.FINE;
			case "to coda": return TGDirection.TO_CODA;
			case "to double coda": return TGDirection.TO_DOUBLE_CODA;
			case "dc": return TGDirection.DA_CAPO;
			case "dc al fine": return TGDirection.DA_CAPO_AL_FINE;
			case "dc al coda": return TGDirection.DA_CAPO_AL_CODA;
			case "dc al double coda": return TGDirection.DA_CAPO_AL_DOUBLE_CODA;
			case "ds": return TGDirection.DAL_SEGNO;
			case "ds al fine": return TGDirection.DAL_SEGNO_AL_FINE;
			case "ds al coda": return TGDirection.DAL_SEGNO_AL_CODA;
			case "ds al double coda": return TGDirection.DAL_SEGNO_AL_DOUBLE_CODA;
			case "dss": return TGDirection.DAL_SEGNO_SEGNO;
			case "dss al fine": return TGDirection.DAL_SEGNO_SEGNO_AL_FINE;
			case "dss al coda": return TGDirection.DAL_SEGNO_SEGNO_AL_CODA;
			case "dss al double coda": return TGDirection.DAL_SEGNO_SEGNO_AL_DOUBLE_CODA;
			default: return null;
		}
	}
}
