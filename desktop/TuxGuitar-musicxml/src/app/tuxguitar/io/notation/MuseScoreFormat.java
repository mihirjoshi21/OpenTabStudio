package app.tuxguitar.io.notation;

import static app.tuxguitar.io.musicxml.MusicXMLDocument.child;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.children;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.integer;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.number;
import static app.tuxguitar.io.musicxml.MusicXMLDocument.text;
import static app.tuxguitar.io.notation.ScoreConverter.escape;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.w3c.dom.Element;

import app.tuxguitar.io.musicxml.MusicXMLDocument;
import app.tuxguitar.io.notation.Score.Event;
import app.tuxguitar.io.notation.Score.Measure;
import app.tuxguitar.io.notation.Score.Part;
import app.tuxguitar.io.notation.Score.Pitch;

/** MuseScore 2, 3 and 4 files. They are written with the format of version 3, which is also read by version 4 */
public class MuseScoreFormat extends NotationFormat {

	private static final int MAX_SIZE = 64 * 1024 * 1024;
	private static final List<String> TYPES = Arrays.asList("whole", "half", "quarter", "eighth", "16th", "32nd", "64th");
	private static final String FIFTHS = "FCGDAEB";

	private final boolean compressed;

	public MuseScoreFormat(boolean compressed) {
		super(compressed ? "MuseScore" : "MuseScore uncompressed", "application/x-musescore", compressed ? "mscz" : "mscx");
		this.compressed = compressed;
	}

	// ---- reading

	@Override
	public Score read(byte[] content) throws Exception {
		byte[] document = (content.length > 2 && content[0] == 'P' && content[1] == 'K' ? uncompress(content) : content);
		Element root = MusicXMLDocument.read(new ByteArrayInputStream(document)).getDocumentElement();
		Element source = (child(root, "Score") != null ? child(root, "Score") : root);
		Score score = new Score();
		for (Element tag : children(source, "metaTag")) {
			if (tag.getAttribute("name").equals("workTitle")) {
				score.title = line(tag.getTextContent());
			} else if (tag.getAttribute("name").equals("composer")) {
				score.composer = line(tag.getTextContent());
			}
		}
		List<Part> parts = new ArrayList<Part>();
		for (Element part : children(source, "Part")) {
			Element instrument = child(part, "Instrument");
			String name = text(part, "trackName");
			name = (name == null || name.isEmpty() ? text(instrument, "longName") : name);
			List<Element> staves = children(part, "Staff");
			boolean pitched = staves.stream().anyMatch(staff -> !isTablature(staff));
			for (int s = 0; s < Math.max(1, staves.size()); s++) {
				if (pitched && s < staves.size() && isTablature(staves.get(s))) {
					parts.add(null);	// same notes as in the other staff
					continue;
				}
				Part added = new Part(name == null ? "" : line(name));
				for (Element channel : children(instrument, "Channel")) {
					if (child(channel, "program") != null) {
						added.program = (int) Math.min(127, Math.max(0, number(child(channel, "program").getAttribute("value"), added.program)));
						break;
					}
				}
				added.percussion = "1".equals(text(instrument, "useDrumset"));
				parts.add(added);
			}
		}
		int index = 0;
		for (Element staff : children(source, "Staff")) {
			if (score.title.isEmpty()) {
				for (Element text : children(child(staff, "VBox"), "Text")) {
					String style = text(text, "style");
					if ("Title".equalsIgnoreCase(style) && text(text, "text") != null) {
						score.title = line(text(text, "text"));
					}
				}
			}
			Part part = (index < parts.size() ? parts.get(index) : new Part(""));
			index ++;
			if (part == null) {
				continue;
			}
			this.readStaff(staff, part);
			if (!part.measures.isEmpty()) {
				score.parts.add(part);
			}
		}
		// repeats and time signatures are sometimes only written on the first staff
		for (Part part : score.parts) {
			for (int m = 0; m < part.measures.size() && m < score.parts.get(0).measures.size(); m++) {
				Measure first = score.parts.get(0).measures.get(m);
				Measure measure = part.measures.get(m);
				measure.repeatStart |= first.repeatStart;
				measure.repeatEnd = Math.max(measure.repeatEnd, first.repeatEnd);
				measure.ending |= first.ending;
			}
		}
		return score;
	}

	private static boolean isTablature(Element staff) {
		return (child(staff, "StaffType") != null && child(staff, "StaffType").getAttribute("group").equals("tablature"));
	}

	private static byte[] uncompress(byte[] archive) throws IOException {
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				// excerpts have their own files in other directories
				if (entry.getName().endsWith(".mscx") && !entry.getName().contains("/")) {
					ByteArrayOutputStream content = new ByteArrayOutputStream();
					byte[] buffer = new byte[8192];
					for (int count = zip.read(buffer); count >= 0; count = zip.read(buffer)) {
						content.write(buffer, 0, count);
						if (content.size() > MAX_SIZE) {
							throw new IOException("file is too large");
						}
					}
					return content.toByteArray();
				}
			}
		}
		throw new IOException("no score in this file");
	}

	private void readStaff(Element staff, Part part) {
		int[] time = {4, 4};
		List<int[]> endings = new ArrayList<int[]>();	// first measure, number of measures, bits
		for (Element element : children(staff, "Measure")) {
			Measure measure = part.addMeasure();
			boolean first = (part.measures.size() == 1);
			measure.key = (first ? Integer.valueOf(0) : null);
			measure.repeatStart = (child(element, "startRepeat") != null);
			measure.repeatEnd = (child(element, "endRepeat") != null ? Math.max(2, integer(element, 2, "endRepeat")) : 0);
			List<Element> voices = children(element, "voice");
			Map<Integer, List<Element>> contents = new HashMap<Integer, List<Element>>();
			if (voices.isEmpty()) {
				// version 2: voice is defined by each element
				for (Element item : children(element, null)) {
					contents.computeIfAbsent(integer(item, 0, "voice"), key -> new ArrayList<Element>()).add(item);
				}
			} else {
				for (int v = 0; v < voices.size(); v++) {
					contents.put(v, children(voices.get(v), null));
				}
			}
			for (int v = 0; v < 4; v++) {
				if (contents.containsKey(v)) {
					this.readVoice(contents.get(v), measure, v, time, endings, part.measures.size() - 1);
				}
			}
			String length = element.getAttribute("len");
			if (first && length.matches("\\d+/\\d+")) {
				long duration = Score.WHOLE * Integer.parseInt(length.split("/")[0]) / Integer.parseInt(length.split("/")[1]);
				measure.pickup = (duration < Score.WHOLE * time[0] / time[1]);
			}
			measure.voices.removeIf(List::isEmpty);
		}
		for (int[] ending : endings) {
			for (int m = ending[0]; m < ending[0] + ending[1] && m < part.measures.size(); m++) {
				part.measures.get(m).ending |= ending[2];
			}
		}
	}

	private void readVoice(List<Element> elements, Measure measure, int voice, int[] time, List<int[]> endings, int index) {
		int actual = 1;
		int normal = 1;
		String chord = null;
		Map<String, int[]> tuplets = new HashMap<String, int[]>();	// version 2
		List<Event> events = measure.voice(voice);
		for (Element element : elements) {
			switch (element.getNodeName()) {
				case "KeySig":
					measure.key = Math.max(-7, Math.min(7, integer(element, integer(element, 0, "accidental"), "concertKey")));
					break;
				case "TimeSig":
					measure.beats = time[0] = Math.max(1, integer(element, 4, "sigN"));
					measure.beatType = time[1] = Math.max(1, integer(element, 4, "sigD"));
					break;
				case "Clef": {
					String type = text(element, "concertClefType");
					if (type != null && type.matches("[GFC].*") && events.isEmpty()) {
						measure.clef = type.charAt(0) + (type.matches("C\\d.*") ? type.substring(1, 2) : type.startsWith("G") ? "2" : type.startsWith("F") ? "4" : "3");
						measure.clefOctave = (type.contains("8vb") || type.equals("G3") ? -1 : type.contains("8va") ? 1 : 0);
					}
					break;
				}
				case "Tempo":
					measure.tempo = Math.round(number(text(element, "tempo"), 0) * 60 * 100) / 100.0;
					break;
				case "Harmony": {
					int root = integer(element, integer(element, 0, "harmonyInfo", "root"), "root");
					String name = (text(element, "name") != null ? text(element, "name") : text(element, "harmonyInfo", "name"));
					if (root >= 6 && root <= 26) {
						chord = getNoteName(root) + (name == null ? "" : name);
					}
					break;
				}
				case "Spanner":
					if (element.getAttribute("type").equals("Volta") && child(element, "Volta") != null) {
						// at the end of the staff, the last measure is written as a fraction
						int count = Math.max(1, integer(element, 0, "next", "location", "measures") + (text(element, "next", "location", "fractions") != null ? 1 : 0));
						endings.add(new int[] {index, count, ScoreConverter.getEnding(String.valueOf(text(element, "Volta", "endings")))});
					}
					break;
				case "Tuplet": {
					int[] ratio = {Math.max(1, integer(element, 3, "actualNotes")), Math.max(1, integer(element, 2, "normalNotes"))};
					if (element.hasAttribute("id")) {
						tuplets.put(element.getAttribute("id"), ratio);
					} else {
						actual *= ratio[0];
						normal *= ratio[1];
					}
					break;
				}
				case "endTuplet":
					actual = 1;
					normal = 1;
					break;
				case "location": {
					// position of a voice which does not begin with the measure
					String[] fraction = String.valueOf(text(element, "fractions")).split("/");
					if (fraction.length == 2 && number(fraction[0], 0) > 0) {
						Event rest = new Event();
						rest.hidden = true;
						Score.add(events, rest, (long) (Score.WHOLE * number(fraction[0], 0) / Math.max(1, number(fraction[1], 1))));
					}
					break;
				}
				case "Chord":
				case "Rest": {
					Event event = new Event();
					int[] ratio = tuplets.getOrDefault(String.valueOf(text(element, "Tuplet")), new int[] {actual, normal});
					event.actual = ratio[0];
					event.normal = ratio[1];
					event.grace = children(element, null).stream().anyMatch(item -> item.getNodeName().matches("grace.*|acciaccatura|appoggiatura"));
					event.hidden = "0".equals(text(element, "visible"));
					this.readNotes(element, event);
					String type = text(element, "durationType");
					long duration;
					if ("measure".equals(type)) {
						String[] fraction = String.valueOf(text(element, "duration")).split("/");
						duration = (fraction.length == 2 ? (long) (Score.WHOLE * number(fraction[0], 4) / Math.max(1, number(fraction[1], 4))) : Score.WHOLE * time[0] / time[1]);
					} else {
						duration = ("breve".equals(type) ? 2 * Score.WHOLE : "long".equals(type) ? 4 * Score.WHOLE : Score.WHOLE >> Math.max(0, "128th".equals(type) ? 7 : TYPES.indexOf(type)));
						duration = (2 * duration - (duration >> integer(element, 0, "dots"))) * event.normal / event.actual;
					}
					if (event.grace) {
						event.type = 8;
						event.actual = event.normal = 1;
					} else {
						event.chord = chord;
						chord = null;
					}
					Score.add(events, event, duration);
					break;
				}
				default:
					break;
			}
		}
	}

	private void readNotes(Element chord, Event event) {
		for (Element note : children(chord, "Note")) {
			int midi = integer(note, 60, "pitch");
			int tpc = integer(note, -100, "tpc");
			Pitch pitch;
			if (tpc >= -1 && tpc <= 33) {
				int alter = Math.floorDiv(tpc + 1, 7) - 2;
				pitch = new Pitch(FIFTHS.charAt(Math.floorMod(tpc + 1, 7)), alter, 0);
				pitch.octave = Math.floorDiv(midi - pitch.getMidi(), 12);
			} else {
				pitch = Score.getPitch(midi, 0);
			}
			pitch.tieStart = (child(note, "Tie") != null);
			for (Element spanner : children(note, "Spanner")) {
				pitch.tieStart |= (spanner.getAttribute("type").equals("Tie") && child(spanner, "next") != null);
			}
			event.pitches.add(pitch);
		}
		Element lyrics = child(chord, "Lyrics");
		if (lyrics != null && text(lyrics, "text") != null) {
			event.lyric = line(text(lyrics, "text"));
			event.lyricContinues = ("begin".equals(text(lyrics, "syllabic")) || "middle".equals(text(lyrics, "syllabic")));
		}
	}

	/** 14: C, 15: G, 13: F... */
	private static String getNoteName(int tpc) {
		int alter = Math.floorDiv(tpc + 1, 7) - 2;
		return FIFTHS.charAt(Math.floorMod(tpc + 1, 7)) + (alter > 0 ? "#" : alter < 0 ? "b" : "");
	}

	private static int getTpc(char step, int alter) {
		return FIFTHS.indexOf(step) + 13 + 7 * alter;
	}

	// ---- writing

	@Override
	public byte[] write(Score score) throws IOException {
		StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<museScore version=\"3.02\">\n<Score>\n<LayerTag id=\"0\" tag=\"default\"></LayerTag>\n<currentLayer>0</currentLayer>\n<Division>480</Division>\n<Style>\n</Style>\n<showInvisible>1</showInvisible>\n<showUnprintable>1</showUnprintable>\n<showFrames>1</showFrames>\n<showMargins>0</showMargins>\n");
		xml.append("<metaTag name=\"composer\">" + escape(score.composer) + "</metaTag>\n<metaTag name=\"workTitle\">" + escape(score.title) + "</metaTag>\n");
		List<Part> parts = score.getPitchedParts();
		for (int p = 0; p < parts.size(); p++) {
			Part part = parts.get(p);
			xml.append("<Part>\n<Staff id=\"" + (p + 1) + "\">\n<StaffType group=\"pitched\">\n<name>stdNormal</name>\n</StaffType>\n" + (part.measures.get(0).clef != null ? "<defaultClef>" + getClef(part.measures.get(0)) + "</defaultClef>\n" : "") + "</Staff>\n");
			xml.append("<trackName>" + escape(part.name) + "</trackName>\n<Instrument>\n<longName>" + escape(part.name) + "</longName>\n<trackName>" + escape(part.name) + "</trackName>\n<Channel>\n<program value=\"" + part.program + "\"/>\n</Channel>\n</Instrument>\n</Part>\n");
		}
		for (int p = 0; p < parts.size(); p++) {
			xml.append("<Staff id=\"" + (p + 1) + "\">\n");
			if (p == 0) {
				xml.append("<VBox>\n<height>10</height>\n<Text>\n<style>Title</style>\n<text>" + escape(score.title) + "</text>\n</Text>\n" + (score.composer.isEmpty() ? "" : "<Text>\n<style>Composer</style>\n<text>" + escape(score.composer) + "</text>\n</Text>\n") + "</VBox>\n");
			}
			this.writeStaff(xml, parts.get(p), p == 0);
			xml.append("</Staff>\n");
		}
		xml.append("</Score>\n</museScore>\n");
		if (!this.compressed) {
			return toBytes(xml);
		}
		ByteArrayOutputStream content = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(content)) {
			zip.putNextEntry(new ZipEntry("META-INF/container.xml"));
			zip.write(toBytes("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<container>\n<rootfiles>\n<rootfile full-path=\"score.mscx\"></rootfile>\n</rootfiles>\n</container>\n"));
			zip.closeEntry();
			zip.putNextEntry(new ZipEntry("score.mscx"));
			zip.write(toBytes(xml));
			zip.closeEntry();
		}
		return content.toByteArray();
	}

	private static String getClef(Measure measure) {
		String clef = measure.clef;
		return (clef.startsWith("C") ? clef : clef.substring(0, 1) + (measure.clefOctave < 0 ? "8vb" : measure.clefOctave > 0 ? "8va" : ""));
	}

	private void writeStaff(StringBuilder xml, Part part, boolean first) {
		int beats = 4;
		int beatType = 4;
		for (int m = 0; m < part.measures.size(); m++) {
			Measure measure = part.measures.get(m);
			if (measure.beats > 0) {
				beats = measure.beats;
				beatType = measure.beatType;
			}
			xml.append("<Measure>\n" + (measure.repeatStart ? "<startRepeat/>\n" : "") + (measure.repeatEnd > 0 ? "<endRepeat>" + measure.repeatEnd + "</endRepeat>\n" : ""));
			for (int v = 0; v < Math.max(1, measure.voices.size()); v++) {
				xml.append("<voice>\n");
				if (v == 0) {
					if (first) {
						this.writeEnding(xml, part, m, beats, beatType);
					}
					xml.append(measure.clef != null ? "<Clef>\n<concertClefType>" + getClef(measure) + "</concertClefType>\n<transposingClefType>" + getClef(measure) + "</transposingClefType>\n</Clef>\n" : "");
					xml.append(measure.key != null ? "<KeySig>\n<accidental>" + measure.key + "</accidental>\n</KeySig>\n" : "");
					xml.append(measure.beats > 0 ? "<TimeSig>\n<sigN>" + beats + "</sigN>\n<sigD>" + beatType + "</sigD>\n</TimeSig>\n" : "");
					xml.append(first && measure.tempo > 0 ? "<Tempo>\n<tempo>" + measure.tempo / 60 + "</tempo>\n<followText>1</followText>\n<text><sym>metNoteQuarterUp</sym> = " + Math.round(measure.tempo) + "</text>\n</Tempo>\n" : "");
				}
				if (v < measure.voices.size()) {
					this.writeEvents(xml, measure.voices.get(v), m > 0 && v < part.measures.get(m - 1).voices.size() ? part.measures.get(m - 1).voices.get(v) : new ArrayList<Event>());
				} else {
					xml.append("<Rest>\n<durationType>measure</durationType>\n<duration>" + beats + "/" + beatType + "</duration>\n</Rest>\n");
				}
				if (v == 0 && first && measure.ending != 0 && m == part.measures.size() - 1) {
					xml.append("<Spanner type=\"Volta\">\n<prev>\n" + getEndingLocation(getEndingStart(part, m), m, "-", beats, beatType) + "</prev>\n</Spanner>\n");
				}
				xml.append("</voice>\n");
			}
			xml.append("</Measure>\n");
		}
	}

	/** @return first measure of the ending */
	private static int getEndingStart(Part part, int m) {
		int start = m;
		while (start > 0 && part.measures.get(start - 1).ending == part.measures.get(m).ending && part.measures.get(start - 1).repeatEnd == 0) {
			start --;
		}
		return start;
	}

	/** when the ending is at the end of the staff */
	private static String getEndingLocation(int first, int last, String sign, int beats, int beatType) {
		return "<location>\n" + (last > first ? "<measures>" + sign + (last - first) + "</measures>\n" : "") + "<fractions>" + sign + beats + "/" + beatType + "</fractions>\n</location>\n";
	}

	private void writeEnding(StringBuilder xml, Part part, int m, int beats, int beatType) {
		Measure measure = part.measures.get(m);
		Measure previous = (m > 0 ? part.measures.get(m - 1) : null);
		boolean begins = (measure.ending != 0 && (previous == null || previous.ending != measure.ending || previous.repeatEnd > 0));
		if (previous != null && previous.ending != 0 && (begins || measure.ending == 0)) {
			int count = m - getEndingStart(part, m - 1);
			xml.append("<Spanner type=\"Volta\">\n<prev>\n<location>\n<measures>-" + count + "</measures>\n</location>\n</prev>\n</Spanner>\n");
		}
		if (begins) {
			int count = 1;
			while (m + count < part.measures.size() && part.measures.get(m + count).ending == measure.ending && part.measures.get(m + count - 1).repeatEnd == 0) {
				count ++;
			}
			int lastBeats = beats;
			int lastBeatType = beatType;
			for (Measure each : part.measures.subList(m, m + count)) {
				lastBeats = (each.beats > 0 ? each.beats : lastBeats);
				lastBeatType = (each.beats > 0 ? each.beatType : lastBeatType);
			}
			String numbers = ScoreConverter.getEndingNumbers(measure.ending);
			xml.append("<Spanner type=\"Volta\">\n<Volta>\n" + (measure.repeatEnd > 0 || part.measures.get(m + count - 1).repeatEnd > 0 ? "<endHookType>1</endHookType>\n" : "") + "<beginText>" + numbers + ".</beginText>\n<endings>" + numbers + "</endings>\n</Volta>\n<next>\n" + (m + count == part.measures.size() ? getEndingLocation(m, m + count - 1, "", lastBeats, lastBeatType) : "<location>\n<measures>" + count + "</measures>\n</location>\n") + "</next>\n</Spanner>\n");
		}
	}

	private void writeEvents(StringBuilder xml, List<Event> events, List<Event> previousMeasure) {
		int tuplet = 0;
		for (int i = 0; i < events.size(); i++) {
			Event event = events.get(i);
			if (!event.grace && tuplet == 0 && event.actual != event.normal) {
				tuplet = Score.getTupletSize(events, i);
				long base = Score.getDuration(events.subList(i, i + tuplet)) / event.normal;
				Event note = new Event();
				String baseType = (note.setDuration(base) && note.dots == 0 ? getType(note) : getType(event));
				xml.append("<Tuplet>\n<normalNotes>" + event.normal + "</normalNotes>\n<actualNotes>" + event.actual + "</actualNotes>\n<baseNote>" + baseType + "</baseNote>\n<Number>\n<style>Tuplet</style>\n<text>" + event.actual + "</text>\n</Number>\n</Tuplet>\n");
			}
			if (event.chord != null && event.chord.matches("(?s)[A-G].*")) {
				int alter = (event.chord.matches("(?s).#.*") ? 1 : event.chord.matches("(?s).b.*") ? -1 : 0);
				String name = event.chord.substring(alter == 0 ? 1 : 2);
				xml.append("<Harmony>\n<root>" + getTpc(event.chord.charAt(0), alter) + "</root>\n" + (name.isEmpty() ? "" : "<name>" + escape(name) + "</name>\n") + "</Harmony>\n");
			}
			String duration = (event.dots > 0 ? "<dots>" + event.dots + "</dots>\n" : "") + "<durationType>" + getType(event) + "</durationType>\n";
			if (event.isRest()) {
				xml.append("<Rest>\n" + (event.hidden ? "<visible>0</visible>\n" : "") + duration + "</Rest>\n");
			} else {
				xml.append("<Chord>\n" + duration + (event.grace ? "<acciaccatura/>\n" : ""));
				if (event.lyric != null) {
					xml.append("<Lyrics>\n" + (event.lyricContinues ? "<syllabic>begin</syllabic>\n" : "") + "<text>" + escape(event.lyric) + "</text>\n</Lyrics>\n");
				}
				for (Pitch pitch : event.pitches) {
					xml.append("<Note>\n" + (pitch.tieStop ? "<Spanner type=\"Tie\">\n<prev>\n" + getLocation(events, i, false, previousMeasure) + "</prev>\n</Spanner>\n" : "") + (pitch.tieStart ? "<Spanner type=\"Tie\">\n<Tie>\n</Tie>\n<next>\n" + getLocation(events, i, true, previousMeasure) + "</next>\n</Spanner>\n" : ""));
					xml.append("<pitch>" + pitch.getMidi() + "</pitch>\n<tpc>" + getTpc(pitch.step, pitch.alter) + "</tpc>\n</Note>\n");
				}
				xml.append("</Chord>\n");
			}
			if (!event.grace && tuplet > 0 && --tuplet == 0) {
				xml.append("<endTuplet/>\n");
			}
		}
	}

	/** where is the other note of the tie */
	private static String getLocation(List<Event> events, int index, boolean next, List<Event> previousMeasure) {
		boolean otherMeasure = true;
		for (int i = (next ? index + 1 : 0); i < (next ? events.size() : index); i++) {
			otherMeasure &= events.get(i).grace;
		}
		long duration;
		if (next) {
			duration = events.get(index).getDuration();
		} else {
			Event previous = null;
			for (int i = 0; i < index; i++) {
				previous = (events.get(i).grace ? previous : events.get(i));
			}
			duration = (previous == null ? 0 : -previous.getDuration());
		}
		if (otherMeasure && !next) {
			long start = Score.getDuration(previousMeasure);
			for (int i = previousMeasure.size() - 1; i >= 0 && start == Score.getDuration(previousMeasure); i--) {
				start -= previousMeasure.get(i).getDuration();
			}
			return "<location>\n<measures>-1</measures>\n" + (start > 0 ? "<fractions>" + getFraction(start) + "</fractions>\n" : "") + "</location>\n";
		}
		if (otherMeasure) {
			long position = Score.getDuration(events.subList(0, index));
			return "<location>\n<measures>1</measures>\n" + (position > 0 ? "<fractions>-" + getFraction(position) + "</fractions>\n" : "") + "</location>\n";
		}
		return "<location>\n<fractions>" + (duration < 0 ? "-" : "") + getFraction(Math.abs(duration)) + "</fractions>\n</location>\n";
	}

	private static String getFraction(long duration) {
		long a = duration;
		long b = Score.WHOLE;
		while (b != 0) {
			long rest = a % b;
			a = b;
			b = rest;
		}
		return duration / a + "/" + Score.WHOLE / a;
	}

	private static String getType(Event event) {
		return TYPES.get(Math.min(TYPES.size() - 1, Integer.numberOfTrailingZeros(event.type)));
	}
}
