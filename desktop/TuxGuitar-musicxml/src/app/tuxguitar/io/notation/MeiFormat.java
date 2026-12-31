package app.tuxguitar.io.notation;

import static app.tuxguitar.io.musicxml.MusicXMLDocument.child;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.children;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.number;
import static app.tuxguitar.io.notation.ScoreConverter.escape;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import app.tuxguitar.io.musicxml.MusicXMLDocument;
import app.tuxguitar.io.notation.Score.Event;
import app.tuxguitar.io.notation.Score.Measure;
import app.tuxguitar.io.notation.Score.Part;
import app.tuxguitar.io.notation.Score.Pitch;

/** Music Encoding Initiative */
public class MeiFormat extends NotationFormat {

	private static final String XML_ID = "xml:id";

	public MeiFormat() {
		super("MEI", "application/mei+xml", "mei");
	}

	@Override
	public boolean isDetected(byte[] content) {
		String text = new String(content, 0, Math.min(content.length, 5000), java.nio.charset.StandardCharsets.ISO_8859_1);
		return text.contains("<mei") && text.contains("music-encoding.org/ns/mei");
	}

	// ---- reading

	/** state of one staff */
	private static class Staff {
		private Part part;
		private Integer key;
		private int[] time;
		private String clef;
		private int clefOctave;
		private int currentBeats = 4;
		private int currentBeatType = 4;
	}

	private Map<String, Staff> staves;
	private Map<String, Event> events;
	private Map<String, Pitch> pitches;
	private Score score;
	private double tempo;
	private boolean repeatStart;

	@Override
	public synchronized Score read(byte[] content) throws Exception {
		Element root = MusicXMLDocument.read(new ByteArrayInputStream(content)).getDocumentElement();
		this.score = new Score();
		this.staves = new LinkedHashMap<String, Staff>();
		this.events = new HashMap<String, Event>();
		this.pitches = new HashMap<String, Pitch>();
		this.tempo = 0;
		this.repeatStart = false;
		NodeList titles = root.getElementsByTagName("title");
		this.score.title = (titles.getLength() > 0 ? line(titles.item(0).getTextContent()) : "");
		NodeList composers = root.getElementsByTagName("composer");
		if (composers.getLength() > 0) {
			this.score.composer = line(composers.item(0).getTextContent());
		} else {
			NodeList names = root.getElementsByTagName("persName");
			for (int i = 0; i < names.getLength(); i++) {
				if ("composer".equals(((Element) names.item(i)).getAttribute("role"))) {
					this.score.composer = line(names.item(i).getTextContent());
				}
			}
		}
		NodeList scores = root.getElementsByTagName("score");
		if (scores.getLength() > 0) {
			this.readSection((Element) scores.item(0), 0);
		}
		return this.score;
	}

	private void readSection(Element section, int ending) {
		for (Element element : children(section, null)) {
			switch (element.getNodeName()) {
				case "scoreDef":
					this.readScoreDef(element);
					break;
				case "staffDef":
					this.readStaffDef(element);
					break;
				case "measure":
					this.readMeasure(element, ending);
					break;
				case "ending": {
					int bits = ScoreConverter.getEnding(element.getAttribute("n"));
					this.readSection(element, bits != 0 ? bits : 1);
					break;
				}
				case "section":
				case "lem":
				case "app":
				case "rdg":
					this.readSection(element, ending);
					break;
				default:
					break;
			}
		}
	}

	private Staff getStaff(String number) {
		return this.staves.computeIfAbsent(number, key -> {
			Staff staff = new Staff();
			staff.part = new Part("");
			this.score.parts.add(staff.part);
			// a staff may begin later
			for (int m = 1; m < this.score.parts.get(0).measures.size(); m++) {
				staff.part.addMeasure();
			}
			return staff;
		});
	}

	private void readScoreDef(Element element) {
		double bpm = number(element.getAttribute("midi.bpm"), 0);
		this.tempo = (bpm > 0 ? bpm : this.tempo);
		NodeList definitions = element.getElementsByTagName("staffDef");
		for (int i = 0; i < definitions.getLength(); i++) {
			this.getStaff(((Element) definitions.item(i)).getAttribute("n"));
		}
		for (Staff staff : this.staves.values()) {
			this.readSignatures(element, staff);
		}
		for (int i = 0; i < definitions.getLength(); i++) {
			this.readStaffDef((Element) definitions.item(i));
		}
	}

	private void readStaffDef(Element element) {
		Staff staff = this.getStaff(element.getAttribute("n"));
		this.readSignatures(element, staff);
		String label = element.getAttribute("label");
		if (label.isEmpty() && child(element, "label") != null) {
			label = line(child(element, "label").getTextContent());
		}
		if (label.isEmpty() && element.getParentNode() instanceof Element && element.getParentNode().getNodeName().equals("staffGrp") && child(element.getParentNode(), "label") != null) {
			label = line(child(element.getParentNode(), "label").getTextContent());
		}
		staff.part.name = (label.isEmpty() ? staff.part.name : label);
		Element instrument = child(element, "instrDef");
		if (instrument != null) {
			staff.part.program = (int) Math.min(127, Math.max(0, number(instrument.getAttribute("midi.instrnum"), staff.part.program)));
			staff.part.percussion |= instrument.getAttribute("midi.channel").equals("10");
		}
	}

	private void readSignatures(Element element, Staff staff) {
		Element key = child(element, "keySig");
		String signature = (key != null ? (key.hasAttribute("sig") ? key.getAttribute("sig") : key.getAttribute("sig.wit")) : element.hasAttribute("key.sig") ? element.getAttribute("key.sig") : element.getAttribute("keysig"));
		if (signature.matches("\\d+[sf]?")) {
			int count = Math.min(7, Integer.parseInt(signature.replaceAll("\\D", "")));
			staff.key = (signature.endsWith("f") ? -count : count);
		}
		Element meter = child(element, "meterSig");
		String count = (meter != null ? meter.getAttribute("count") : element.getAttribute("meter.count"));
		String unit = (meter != null ? meter.getAttribute("unit") : element.getAttribute("meter.unit"));
		if (!count.isEmpty() && !unit.isEmpty()) {
			int beats = 0;
			for (String term : count.split("\\+")) {
				beats += (int) number(term, 0);
			}
			if (beats > 0 && number(unit, 0) > 0) {
				staff.time = new int[] {beats, (int) number(unit, 4)};
			}
		}
		this.readClef(child(element, "clef") != null ? child(element, "clef") : element, child(element, "clef") != null ? "" : "clef.", staff);
	}

	private void readClef(Element element, String prefix, Staff staff) {
		String shape = element.getAttribute(prefix + "shape");
		if (shape.matches("[GFC]")) {
			staff.clef = shape + (int) number(element.getAttribute(prefix + "line"), shape.equals("G") ? 2 : shape.equals("F") ? 4 : 3);
			staff.clefOctave = (element.getAttribute(prefix + "dis").equals("8") ? (element.getAttribute(prefix + "dis.place").equals("above") ? 1 : -1) : 0);
		} else if (shape.equals("perc")) {
			staff.part.percussion = true;
		}
	}

	private void readMeasure(Element element, int ending) {
		Map<String, Measure> measures = new HashMap<String, Measure>();
		String left = element.getAttribute("left");
		String right = element.getAttribute("right");
		for (Element child : children(element, "staff")) {
			this.getStaff(child.getAttribute("n"));
		}
		boolean open = (this.repeatStart || left.equals("rptstart") || left.equals("rptboth"));
		if (left.equals("rptboth") || left.equals("rptend")) {
			for (Part part : this.score.parts) {
				if (!part.measures.isEmpty()) {
					part.measures.get(part.measures.size() - 1).repeatEnd = 2;
				}
			}
		}
		for (Map.Entry<String, Staff> entry : this.staves.entrySet()) {
			Staff staff = entry.getValue();
			Measure measure = staff.part.addMeasure();
			boolean first = (staff.part.measures.size() == 1);
			measure.key = (first && staff.key == null ? Integer.valueOf(0) : staff.key);
			if (staff.time != null) {
				measure.beats = staff.currentBeats = staff.time[0];
				measure.beatType = staff.currentBeatType = staff.time[1];
			}
			measure.clef = staff.clef;
			measure.clefOctave = staff.clefOctave;
			measure.tempo = this.tempo;
			measure.pickup = (first && element.getAttribute("metcon").equals("false"));
			measure.repeatStart = open;
			measure.repeatEnd = (right.equals("rptend") || right.equals("rptboth") ? 2 : 0);
			measure.ending = ending;
			staff.key = null;
			staff.time = null;
			staff.clef = null;
			measures.put(entry.getKey(), measure);
		}
		this.tempo = 0;
		this.repeatStart = right.equals("rptboth") || right.equals("rptstart");

		for (Element staffElement : children(element, "staff")) {
			Staff staff = this.staves.get(staffElement.getAttribute("n"));
			int index = 0;
			for (Element layer : children(staffElement, "layer")) {
				List<Event> voice = new ArrayList<Event>();
				this.readEvents(layer, voice, staff, 1, 1, false);
				if (!voice.isEmpty()) {
					measures.get(staffElement.getAttribute("n")).voice(index++).addAll(voice);
				}
			}
		}
		for (Element tie : children(element, "tie")) {
			Pitch pitch = this.pitches.get(tie.getAttribute("startid").replaceFirst("^#", ""));
			if (pitch != null) {
				pitch.tieStart = true;
			}
		}
		for (Element item : children(element, "tempo")) {
			double bpm = number(item.getAttribute("midi.bpm"), 0);
			if (bpm == 0 && number(item.getAttribute("mm"), 0) > 0) {
				bpm = number(item.getAttribute("mm"), 0) * 4 / Math.max(1, number(item.getAttribute("mm.unit"), 4)) * (item.getAttribute("mm.dots").equals("1") ? 1.5 : 1);
			}
			if (bpm > 0) {
				for (Measure measure : measures.values()) {
					measure.tempo = bpm;
				}
			}
		}
		for (Element harmony : children(element, "harm")) {
			String name = line(harmony.getTextContent()).replace('\u266f', '#').replace('\u266d', 'b');
			Event event = this.events.get(harmony.getAttribute("startid").replaceFirst("^#", ""));
			String number = harmony.getAttribute("staff").split("\\s")[0];
			Measure measure = measures.get(number.isEmpty() ? this.staves.keySet().iterator().next() : number);
			if (event == null && harmony.hasAttribute("tstamp") && measure != null && !measure.voices.isEmpty()) {
				int beatType = this.staves.get(number.isEmpty() ? this.staves.keySet().iterator().next() : number).currentBeatType;
				long target = Math.round((number(harmony.getAttribute("tstamp"), 1) - 1) * Score.WHOLE / beatType);
				long position = 0;
				for (Event candidate : measure.voices.get(0)) {
					if (event == null && !candidate.grace && position >= target) {
						event = candidate;
					}
					position += candidate.getDuration();
				}
			}
			if (event != null) {
				event.chord = name;
			}
		}
	}

	private void readEvents(Element parent, List<Event> voice, Staff staff, int actual, int normal, boolean grace) {
		for (Element element : children(parent, null)) {
			switch (element.getNodeName()) {
				case "tuplet": {
					int count = Math.max(1, (int) number(element.getAttribute("num"), 3));
					int base = Math.max(1, (int) number(element.getAttribute("numbase"), Score.getNormal(count)));
					this.readEvents(element, voice, staff, actual * count, normal * base, grace);
					break;
				}
				case "graceGrp":
					this.readEvents(element, voice, staff, actual, normal, true);
					break;
				case "note":
				case "chord":
				case "rest":
				case "space":
				case "mRest":
				case "mSpace":
					this.readEvent(element, voice, staff, actual, normal, grace);
					break;
				case "clef":
					break;
				default:
					// beams, tremolos, editorial elements
					this.readEvents(element, voice, staff, actual, normal, grace);
					break;
			}
		}
	}

	private void readEvent(Element element, List<Event> voice, Staff staff, int actual, int normal, boolean grace) {
		String name = element.getNodeName();
		Event event = new Event();
		event.actual = actual;
		event.normal = normal;
		event.grace = (grace || element.hasAttribute("grace"));
		event.hidden = name.endsWith("pace");
		if (element.hasAttribute(XML_ID)) {
			this.events.put(element.getAttribute(XML_ID), event);
		}
		if (name.equals("note")) {
			this.readPitch(element, event, element);
		} else if (name.equals("chord")) {
			for (Element note : children(element, "note")) {
				this.readPitch(note, event, element);
			}
		}
		if (name.startsWith("m")) {
			Score.add(voice, event, Score.WHOLE * staff.currentBeats / staff.currentBeatType);
			return;
		}
		String value = element.getAttribute("dur");
		if (value.isEmpty() && name.equals("chord") && !children(element, "note").isEmpty()) {
			value = children(element, "note").get(0).getAttribute("dur");
		}
		long duration = (value.equals("breve") ? 2 * Score.WHOLE : value.equals("long") ? 4 * Score.WHOLE : Score.WHOLE / Math.max(1, (int) number(value, 4)));
		int dots = Math.max((int) number(element.getAttribute("dots"), 0), children(element, "dot").size());
		duration = (2 * duration - (duration >> dots)) * normal / actual;
		event.type = 8;
		Score.add(voice, event, duration);
	}

	private void readPitch(Element note, Event event, Element parent) {
		String name = note.getAttribute("pname").toUpperCase();
		if (!name.matches("[A-G]")) {
			return;
		}
		Pitch pitch = new Pitch(name.charAt(0), 0, (int) number(note.getAttribute("oct"), 4));
		Element accidental = child(note, "accid");
		String[] values = {note.getAttribute("accid"), accidental == null ? "" : accidental.getAttribute("accid"), note.getAttribute("accid.ges"), accidental == null ? "" : accidental.getAttribute("accid.ges")};
		for (String value : values) {
			if (!value.isEmpty()) {
				pitch.alter = (value.equals("s") ? 1 : value.equals("f") ? -1 : value.equals("x") || value.equals("ss") ? 2 : value.equals("ff") ? -2 : 0);
				break;
			}
		}
		String tie = (note.hasAttribute("tie") ? note.getAttribute("tie") : parent.getAttribute("tie"));
		pitch.tieStart = tie.matches(".*[im].*");
		event.pitches.add(pitch);
		if (note.hasAttribute(XML_ID)) {
			this.pitches.put(note.getAttribute(XML_ID), pitch);
			this.events.putIfAbsent(note.getAttribute(XML_ID), event);
		}
		Element syllable = child(child(note, "verse") != null ? note : parent, "verse", "syl");
		if (syllable != null) {
			event.lyric = line(syllable.getTextContent());
			event.lyricContinues = (syllable.getAttribute("wordpos").matches("[im]") || syllable.getAttribute("con").equals("d"));
		}
	}

	// ---- writing

	@Override
	public byte[] write(Score source) {
		StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<mei xmlns=\"http://www.music-encoding.org/ns/mei\" meiversion=\"4.0.0\">\n");
		xml.append("<meiHead><fileDesc><titleStmt><title>" + escape(source.title) + "</title>" + (source.composer.isEmpty() ? "" : "<composer>" + escape(source.composer) + "</composer>") + "</titleStmt><pubStmt/></fileDesc></meiHead>\n");
		xml.append("<music><body><mdiv><score>\n<scoreDef");
		List<Part> parts = source.getPitchedParts();
		Measure first = (parts.isEmpty() ? new Measure() : parts.get(0).measures.get(0));
		xml.append(" meter.count=\"" + Math.max(1, first.beats) + "\" meter.unit=\"" + Math.max(1, first.beatType) + "\"" + (first.tempo > 0 ? " midi.bpm=\"" + first.tempo + "\"" : "") + "><staffGrp>");
		for (int p = 0; p < parts.size(); p++) {
			Measure measure = parts.get(p).measures.get(0);
			xml.append("\n<staffDef n=\"" + (p + 1) + "\" lines=\"5\"" + getClef(measure) + " key.sig=\"" + getKey(measure.key == null ? 0 : measure.key) + "\"><label>" + escape(parts.get(p).name) + "</label><instrDef xml:id=\"i" + (p + 1) + "\" midi.instrnum=\"" + parts.get(p).program + "\"/></staffDef>");
		}
		xml.append("</staffGrp></scoreDef>\n<section>\n");
		int count = (parts.isEmpty() ? 0 : parts.get(0).measures.size());
		int[] keys = new int[parts.size()];
		for (int m = 0; m < count; m++) {
			Measure reference = parts.get(0).measures.get(m);
			Measure previous = (m > 0 ? parts.get(0).measures.get(m - 1) : null);
			if (m > 0) {
				this.writeChanges(xml, parts, m);
			}
			boolean newEnding = (reference.ending != 0 && (previous == null || previous.ending != reference.ending || previous.repeatEnd > 0));
			xml.append(newEnding ? "<ending n=\"" + ScoreConverter.getEndingNumbers(reference.ending) + "\">\n" : "");
			xml.append("<measure n=\"" + (m + 1) + "\"" + (reference.repeatStart ? " left=\"rptstart\"" : "") + (reference.repeatEnd > 0 ? " right=\"rptend\"" : m == count - 1 ? " right=\"end\"" : "") + ">");
			StringBuilder harmonies = new StringBuilder();
			for (int p = 0; p < parts.size(); p++) {
				Measure measure = parts.get(p).measures.get(m);
				keys[p] = (measure.key != null ? measure.key : keys[p]);
				xml.append("\n<staff n=\"" + (p + 1) + "\">");
				for (int v = 0; v < Math.max(1, measure.voices.size()); v++) {
					xml.append("<layer n=\"" + (v + 1) + "\">");
					if (v < measure.voices.size()) {
						writeEvents(xml, measure.voices.get(v), keys[p]);
					} else {
						xml.append("<mRest/>");
					}
					xml.append("</layer>");
				}
				xml.append("</staff>");
				if (!measure.voices.isEmpty()) {
					long position = 0;
					int beatType = getBeatType(parts.get(0), m);
					for (Event event : measure.voices.get(0)) {
						if (event.chord != null) {
							harmonies.append("\n<harm staff=\"" + (p + 1) + "\" tstamp=\"" + (1 + (double) position * beatType / Score.WHOLE) + "\">" + escape(event.chord) + "</harm>");
						}
						position += event.getDuration();
					}
				}
			}
			xml.append(harmonies);
			if (m > 0 && reference.tempo > 0) {
				xml.append("\n<tempo staff=\"1\" tstamp=\"1\" midi.bpm=\"" + reference.tempo + "\"/>");
			}
			xml.append("</measure>\n");
			Measure next = (m + 1 < count ? parts.get(0).measures.get(m + 1) : null);
			xml.append(reference.ending != 0 && (next == null || next.ending != reference.ending || reference.repeatEnd > 0) ? "</ending>\n" : "");
		}
		xml.append("</section>\n</score></mdiv></body></music>\n</mei>\n");
		return toBytes(xml);
	}

	private static int getBeatType(Part part, int measure) {
		int beatType = 4;
		for (int m = 0; m <= measure; m++) {
			beatType = (part.measures.get(m).beats > 0 ? part.measures.get(m).beatType : beatType);
		}
		return beatType;
	}

	private void writeChanges(StringBuilder xml, List<Part> parts, int m) {
		StringBuilder staves = new StringBuilder();
		for (int p = 0; p < parts.size(); p++) {
			Measure measure = parts.get(p).measures.get(m);
			if (measure.key != null || measure.clef != null) {
				staves.append("<staffDef n=\"" + (p + 1) + "\"" + (measure.clef != null ? getClef(measure) : "") + (measure.key != null ? " key.sig=\"" + getKey(measure.key) + "\"" : "") + "/>");
			}
		}
		Measure first = parts.get(0).measures.get(m);
		if (first.beats > 0 || staves.length() > 0) {
			xml.append("<scoreDef" + (first.beats > 0 ? " meter.count=\"" + first.beats + "\" meter.unit=\"" + first.beatType + "\"" : "") + ">" + (staves.length() > 0 ? "<staffGrp>" + staves + "</staffGrp>" : "") + "</scoreDef>\n");
		}
	}

	private static String getClef(Measure measure) {
		String clef = (measure.clef == null ? "G2" : measure.clef);
		return " clef.shape=\"" + clef.charAt(0) + "\" clef.line=\"" + clef.charAt(1) + "\"" + (measure.clefOctave != 0 ? " clef.dis=\"8\" clef.dis.place=\"" + (measure.clefOctave < 0 ? "below" : "above") + "\"" : "");
	}

	private static String getKey(int key) {
		return (key == 0 ? "0" : Math.abs(key) + (key > 0 ? "s" : "f"));
	}

	private static void writeEvents(StringBuilder xml, List<Event> events, int key) {
		Map<Integer, Integer> accidentals = new HashMap<Integer, Integer>();
		int tuplet = 0;
		for (int i = 0; i < events.size(); i++) {
			Event event = events.get(i);
			if (!event.grace && tuplet == 0 && event.actual != event.normal) {
				tuplet = Score.getTupletSize(events, i);
				xml.append("<tuplet num=\"" + event.actual + "\" numbase=\"" + event.normal + "\">");
			}
			String duration = " dur=\"" + event.type + "\"" + (event.dots > 0 ? " dots=\"" + event.dots + "\"" : "") + (event.grace ? " grace=\"unacc\"" : "");
			if (event.isRest()) {
				xml.append((event.hidden ? "<space" : "<rest") + duration + "/>");
			} else {
				boolean chord = (event.pitches.size() > 1);
				xml.append(chord ? "<chord" + duration + ">" : "");
				for (int n = 0; n < event.pitches.size(); n++) {
					Pitch pitch = event.pitches.get(n);
					xml.append("<note" + (chord ? "" : duration) + " pname=\"" + Character.toLowerCase(pitch.step) + "\" oct=\"" + pitch.octave + "\"");
					String alter = (pitch.alter == 0 ? "n" : pitch.alter > 1 ? "x" : pitch.alter > 0 ? "s" : pitch.alter < -1 ? "ff" : "f");
					if (accidentals.getOrDefault(pitch.getPosition(), Score.getKeyAlter(key, pitch.step)) != pitch.alter) {
						xml.append(" accid=\"" + alter + "\"");
						accidentals.put(pitch.getPosition(), pitch.alter);
					} else if (pitch.alter != 0) {
						xml.append(" accid.ges=\"" + alter + "\"");
					}
					xml.append(pitch.tieStart || pitch.tieStop ? " tie=\"" + (pitch.tieStart && pitch.tieStop ? "m" : pitch.tieStart ? "i" : "t") + "\"" : "");
					if (n == 0 && event.lyric != null) {
						xml.append("><verse n=\"1\"><syl" + (event.lyricContinues ? " wordpos=\"i\" con=\"d\"" : "") + ">" + escape(event.lyric) + "</syl></verse></note>");
					} else {
						xml.append("/>");
					}
				}
				xml.append(chord ? "</chord>" : "");
			}
			if (!event.grace && tuplet > 0 && --tuplet == 0) {
				xml.append("</tuplet>");
			}
		}
		if (tuplet > 0) {
			xml.append("</tuplet>");
		}
	}
}
