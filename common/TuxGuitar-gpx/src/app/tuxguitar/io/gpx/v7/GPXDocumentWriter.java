package app.tuxguitar.io.gpx.v7;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

import app.tuxguitar.gm.GMChannelRoute;
import app.tuxguitar.io.gpx.GPXSymbols;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGAudioTrack;
import app.tuxguitar.song.models.TGSyncPoint;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.player.base.MidiAudioSync;
import app.tuxguitar.io.gpx.score.GPXBackingTrack;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGChannelParameter;
import app.tuxguitar.song.models.TGChord;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGPickStroke;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGStroke;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVelocities;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.song.models.effects.TGEffectBend;
import app.tuxguitar.song.models.effects.TGEffectGrace;
import app.tuxguitar.song.models.effects.TGEffectHarmonic;
import app.tuxguitar.song.models.effects.TGEffectTremoloBar;

/**
 * GPIF document of a Guitar Pro 7 file.
 * Bars, voices, beats, notes and rhythms are stored in separate lists, and refer to each other with their index.
 */
public class GPXDocumentWriter {

	private static final int VOICES = 4;
	private static final String[] STEPS = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};
	private static final String[] DYNAMICS = {"PPP", "PP", "P", "MP", "MF", "F", "FF", "FFF"};
	private static final int BEND_UNIT = 25;
	private static final int WHAMMY_UNIT = 50;

	private final TGFactory factory;
	private final TGSong song;

	private final StringBuilder bars = new StringBuilder();
	private final StringBuilder voices = new StringBuilder();
	private final StringBuilder beats = new StringBuilder();
	private final StringBuilder notes = new StringBuilder();
	private final Map<String, Integer> rhythms = new LinkedHashMap<String, Integer>();
	private final List<Map<String, Integer>> chords = new ArrayList<Map<String, Integer>>();	// for each track: xml, id
	private final Map<Integer, List<Integer>> percussionKeys = new TreeMap<Integer, List<Integer>>();	// for each track number
	private int barCount;
	private int voiceCount;
	private int beatCount;
	private int noteCount;

	public GPXDocumentWriter(TGFactory factory, TGSong song) {
		this.factory = factory;
		this.song = song;
	}

	public String write() {
		for (int t = 0; t < this.song.countTracks(); t++) {
			this.chords.add(new LinkedHashMap<String, Integer>());
		}
		StringBuilder masterBars = new StringBuilder();
		for (int m = 0; m < this.song.countMeasureHeaders(); m++) {
			this.writeMasterBar(masterBars, m);
		}
		StringBuilder out = new StringBuilder();
		out.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<GPIF>\n");
		out.append("<GPVersion>7</GPVersion>\n<GPRevision>12020</GPRevision>\n");
		out.append("<Encoding><EncodingDescription>GP7</EncodingDescription></Encoding>\n");
		this.writeScore(out);
		this.writeMasterTrack(out);
		this.writeBackingTrack(out);
		out.append("<Tracks>\n");
		for (int t = 0; t < this.song.countTracks(); t++) {
			this.writeTrack(out, this.song.getTrack(t), t);
		}
		out.append("</Tracks>\n");
		out.append("<MasterBars>\n").append(masterBars).append("</MasterBars>\n");
		out.append("<Bars>\n").append(this.bars).append("</Bars>\n");
		out.append("<Voices>\n").append(this.voices).append("</Voices>\n");
		out.append("<Beats>\n").append(this.beats).append("</Beats>\n");
		out.append("<Notes>\n").append(this.notes).append("</Notes>\n");
		out.append("<Rhythms>\n");
		for (Map.Entry<String, Integer> rhythm : this.rhythms.entrySet()) {
			out.append("<Rhythm id=\"" + rhythm.getValue() + "\">" + rhythm.getKey() + "</Rhythm>\n");
		}
		out.append("</Rhythms>\n");
		if (this.song.getAudioTrack() != null) {
			out.append("<Assets>\n<Asset id=\"0\"><OriginalFilePath>" + cdata(this.song.getAudioTrack().getName()) + "</OriginalFilePath><EmbeddedFilePath>" + cdata(getAudioPath(this.song.getAudioTrack())) + "</EmbeddedFilePath></Asset>\n</Assets>\n");
		}
		out.append("</GPIF>\n");
		return out.toString();
	}

	private void writeScore(StringBuilder out) {
		out.append("<Score>\n");
		text(out, "Title", this.song.getName());
		text(out, "SubTitle", "");
		text(out, "Artist", this.song.getArtist());
		text(out, "Album", this.song.getAlbum());
		text(out, "Words", "");
		text(out, "Music", "");
		text(out, "WordsAndMusic", this.song.getAuthor());
		text(out, "Copyright", this.song.getCopyright());
		text(out, "Tabber", this.song.getWriter());
		text(out, "Instructions", "");
		text(out, "Notices", this.song.getComments());
		for (String name : new String[] {"FirstPageHeader", "FirstPageFooter", "PageHeader", "PageFooter"}) {
			text(out, name, "");
		}
		out.append("<ScoreSystemsDefaultLayout>4</ScoreSystemsDefaultLayout>\n<ScoreSystemsLayout>4</ScoreSystemsLayout>\n");
		out.append("<ScoreZoomPolicy>Value</ScoreZoomPolicy>\n<ScoreZoom>1</ScoreZoom>\n<MultiVoice>0</MultiVoice>\n</Score>\n");
	}

	private void writeMasterTrack(StringBuilder out) {
		out.append("<MasterTrack>\n<Tracks>");
		for (int t = 0; t < this.song.countTracks(); t++) {
			out.append(t == 0 ? "" : " ").append(t);
		}
		out.append("</Tracks>\n<Automations>\n");
		double last = -1;
		for (int m = 0; m < this.song.countMeasureHeaders(); m++) {
			TGMeasureHeader header = this.song.getMeasureHeader(m);
			TGAutomation start = header.getAutomations().get(TGAutomationType.TEMPO, 0);
			double value = header.getTempo().getPreciseQuarterValue();
			if (start != null || Math.abs(value - last) > 0.001) {
				int unit = getTempoUnit(header);
				automation(out, "Tempo", start != null && start.isGradual(), m, 0, true, (unit > 0 ? number(header.getTempo().getPreciseRawValue()) + " " + unit : number(value) + " 2"));
				last = value;
			}
			for (TGAutomation item : header.getAutomations().getItems()) {
				if (item.getType() == TGAutomationType.TEMPO && item.getPosition() > 0 && item.getPosition() < header.getLength()) {
					automation(out, "Tempo", item.isGradual(), m, (double) item.getPosition() / header.getLength(), true, number(item.getValue()) + " 2");
					last = item.getValue();
				}
			}
		}
		this.writeSyncPoints(out);
		out.append("</Automations>\n</MasterTrack>\n");
	}

	/** path in the archive */
	static String getAudioPath(TGAudioTrack audio) {
		java.util.regex.Matcher extension = java.util.regex.Pattern.compile("\\.[A-Za-z0-9]{1,5}$").matcher(audio.getName());
		return "Content/Assets/audio-track" + (extension.find() ? extension.group().toLowerCase(Locale.ROOT) : "");
	}

	/** Guitar Pro requires the first point to be at the beginning: it is added if there is none */
	private void writeSyncPoints(StringBuilder out) {
		if (this.song.getAudioTrack() == null) {
			return;
		}
		MidiAudioSync sync = new MidiAudioSync(this.song, new TGSongManager(this.factory));
		double written = this.song.getMeasureHeader(0).getTempo().getPreciseQuarterValue();
		double padding = this.getAudioPadding(sync);
		for (int m = 0; m < this.song.countMeasureHeaders(); m++) {
			TGMeasureHeader header = this.song.getMeasureHeader(m);
			List<TGSyncPoint> points = new ArrayList<TGSyncPoint>(header.getSyncPoints());
			boolean first = false;
			for (TGSyncPoint point : points) {
				first |= (point.getOccurrence() == 0 && point.getPosition() == 0);
			}
			if (m == 0 && !first) {
				points.add(0, new TGSyncPoint(0, 0, sync.getTime(0, 0, 0)));
			}
			for (TGSyncPoint point : points) {
				double tempo = sync.getTempo(m, point.getOccurrence(), Math.round(point.getPosition() * header.getLength()), header.getTempo().getPreciseQuarterValue());
				automation(out, "SyncPoint", false, m, point.getPosition(), true, "<BarIndex>" + m + "</BarIndex><BarOccurrence>" + point.getOccurrence() + "</BarOccurrence><ModifiedTempo>" + number(tempo)
						+ "</ModifiedTempo><OriginalTempo>" + number(written) + "</OriginalTempo><FrameOffset>" + Math.round(point.getTime() * GPXBackingTrack.FRAMES_PER_MILLISECOND + padding) + "</FrameOffset>");
			}
		}
	}

	private long getAudioPadding(MidiAudioSync sync) {
		return -Math.round(sync.getTime(0, 0, 0) * GPXBackingTrack.FRAMES_PER_MILLISECOND);
	}

	private void writeBackingTrack(StringBuilder out) {
		TGAudioTrack audio = this.song.getAudioTrack();
		if (audio != null) {
			out.append("<BackingTrack><IconId>21</IconId><Color>0 0 0</Color><Name>" + cdata("Audio Track") + "</Name><ShortName>" + cdata("a.track") + "</ShortName><PlaybackState>Default</PlaybackState>");
			out.append("<ChannelStrip><Parameters>0.5 0.5 0.5 0.5 0.5 0.5 0.5 0.5 0.5 0 0.5 0.5 0.8 0.5 0.5 0.5</Parameters></ChannelStrip><Enabled>" + audio.isEnabled() + "</Enabled><Source>Local</Source><AssetId>0</AssetId>");
			out.append("<YouTubeVideoUrl></YouTubeVideoUrl><Filter>6</Filter><FramesPerPixel>400</FramesPerPixel><FramePadding>" + this.getAudioPadding(new MidiAudioSync(this.song, new TGSongManager(this.factory))) + "</FramePadding><Semitones>0</Semitones><Cents>0</Cents></BackingTrack>\n");
		}
	}

	/** eighth: 1, quarter: 2, dotted quarter: 3, half: 4, dotted half: 5. Other ones do not exist in this format */
	private static int getTempoUnit(TGMeasureHeader header) {
		boolean dotted = header.getTempo().isDotted();
		switch (header.getTempo().getBase()) {
			case TGDuration.EIGHTH: return (dotted ? 0 : 1);
			case TGDuration.QUARTER: return (dotted ? 3 : 2);
			case TGDuration.HALF: return (dotted ? 5 : 4);
			default: return 0;
		}
	}

	private void writeTrack(StringBuilder out, TGTrack track, int index) {
		TGChannel channel = null;
		for (int c = 0; c < this.song.countChannels(); c++) {
			if (this.song.getChannel(c).getChannelId() == track.getChannelId()) channel = this.song.getChannel(c);
		}
		boolean percussion = track.isPercussion();
		int program = (channel == null || percussion ? 0 : channel.getProgram());
		boolean bass = (program >= 32 && program <= 39);
		boolean electric = (program >= 26 && program <= 31);
		String instrument = (percussion ? "Drums" : bass ? "Electric Bass" : electric ? "Electric Guitar" : "Steel Guitar");
		String type = (percussion ? "drumKit" : bass ? "electricBass" : electric ? "electricGuitar" : "steelGuitar");
		String path = (percussion ? "Drums/Drums/Drumkit" : bass ? "Stringed/Basses/Electric Bass" : electric ? "Stringed/Electric Guitars/Clean Guitar" : "Stringed/Acoustic Guitars/Steel Guitar");

		out.append("<Track id=\"" + index + "\">\n");
		text(out, "Name", track.getName());
		text(out, "ShortName", "");
		out.append("<Color>" + track.getColor().getR() + " " + track.getColor().getG() + " " + track.getColor().getB() + "</Color>\n");
		out.append("<SystemsDefautLayout>4</SystemsDefautLayout>\n<SystemsLayout>4</SystemsLayout>\n<PalmMute>0</PalmMute>\n<PlayingStyle>Default</PlayingStyle>\n<UseOneChannelPerString/>\n<IconId>" + (percussion ? 18 : bass ? 5 : electric ? 4 : 1) + "</IconId>\n");
		out.append("<InstrumentSet><Name>" + instrument + "</Name><Type>" + type + "</Type><LineCount>5</LineCount><Elements>");
		if (percussion) {
			for (int midi : this.getPercussionKeys(track)) {
				articulation(out, "Percussion " + midi, "percussion" + midi, 3, String.valueOf(midi), midi);
			}
		} else {
			articulation(out, "Pitched", "pitched", 0, "", 0);
		}
		out.append("</Elements></InstrumentSet>\n");
		out.append("<Transpose><Chromatic>0</Chromatic><Octave>" + (percussion ? 0 : -1) + "</Octave></Transpose>\n");
		out.append("<RSE><ChannelStrip version=\"E56\"><Parameters>0.5 0.5 0.5 0.5 0.5 0.5 0.5 0.5 0.5 0 0.5 0.5 0.795 0.5 0.5 0.5</Parameters><Automations>\n");
		this.writeTrackAutomations(out, track, TGAutomationType.PAN, channel == null ? TGChannel.DEFAULT_BALANCE : channel.getBalance());
		this.writeTrackAutomations(out, track, TGAutomationType.VOLUME, channel == null ? TGChannel.DEFAULT_VOLUME : channel.getVolume());
		out.append("</Automations></ChannelStrip></RSE>\n<ForcedSound>-1</ForcedSound>\n");
		out.append("<Sounds><Sound>");
		text(out, "Name", instrument);
		text(out, "Label", instrument);
		out.append("<Path>" + path + "</Path><Role>User</Role><MIDI><LSB>0</LSB><MSB>0</MSB><Program>" + program + "</Program></MIDI></Sound></Sounds>\n");
		int channel1 = getGmChannel(channel, GMChannelRoute.PARAMETER_GM_CHANNEL_1, percussion ? 9 : defaultGmChannel(index, 0));
		int channel2 = getGmChannel(channel, GMChannelRoute.PARAMETER_GM_CHANNEL_2, percussion ? 9 : defaultGmChannel(index, 1));
		out.append("<MidiConnection><Port>0</Port><PrimaryChannel>" + channel1 + "</PrimaryChannel><SecondaryChannel>" + channel2 + "</SecondaryChannel><ForeOneChannelPerString>false</ForeOneChannelPerString></MidiConnection>\n");
		out.append("<PlaybackState>" + (track.isSolo() ? "Solo" : track.isMute() ? "Mute" : "Default") + "</PlaybackState>\n<AudioEngineState>MIDI</AudioEngineState>\n");
		out.append("<Lyrics dispatched=\"true\">");
		for (int line = 0; line < 5; line++) {
			boolean used = (line == 0 && track.getLyrics() != null && !track.getLyrics().isEmpty());
			out.append("<Line>");
			text(out, "Text", used ? track.getLyrics().getLyrics() : "");
			out.append("<Offset>" + (used ? Math.max(0, track.getLyrics().getFrom() - 1) : 0) + "</Offset></Line>");
		}
		out.append("</Lyrics>\n<Staves><Staff><Properties>\n");
		out.append("<Property name=\"CapoFret\"><Fret>" + track.getCapo() + "</Fret></Property>\n");
		out.append("<Property name=\"FretCount\"><Number>" + (percussion ? 24 : track.getMaxFret()) + "</Number></Property>\n");
		out.append("<Property name=\"PartialCapoFret\"><Fret>0</Fret></Property>\n");
		StringBuilder pitches = new StringBuilder();
		StringBuilder flags = new StringBuilder();
		for (int s = track.stringCount(); s >= 1; s--) {
			// tuning also includes offset, which does not exist in this format
			pitches.append(pitches.length() == 0 ? "" : " ").append(percussion ? 0 : track.getString(s).getValue() + track.getOffset());
			flags.append("0");
		}
		out.append("<Property name=\"PartialCapoStringFlags\"><Bitset>" + flags + "</Bitset></Property>\n");
		out.append("<Property name=\"Tuning\"><Pitches>" + pitches + "</Pitches><Instrument>" + (percussion ? "Undefined" : bass ? "Bass" : "Guitar") + "</Instrument><Label><![CDATA[]]></Label><LabelVisible>true</LabelVisible></Property>\n");
		for (String name : new String[] {"ChordCollection", "ChordWorkingSet", "DiagramCollection", "DiagramWorkingSet"}) {
			out.append("<Property name=\"" + name + "\"><Items>");
			if (name.startsWith("Diagram")) {
				for (Map.Entry<String, Integer> chord : this.chords.get(index).entrySet()) {
					out.append("<Item id=\"" + chord.getValue() + "\" " + chord.getKey() + "</Item>\n");
				}
			}
			out.append("</Items></Property>\n");
		}
		out.append("</Properties></Staff></Staves>\n<Automations>\n");
		automation(out, "Sound", false, 0, 0, true, cdata(path + ";" + instrument + ";User"));
		writePedal(out, track);
		out.append("</Automations>\n</Track>\n");
	}

	private void writeTrackAutomations(StringBuilder out, TGTrack track, TGAutomationType type, int defaultValue) {
		String name = GPXSymbols.getAutomationName(type);
		if (track.getMeasure(0).getAutomations().get(type, 0) == null) {
			automation(out, name, false, 0, 0, false, number(defaultValue / 127.0));
		}
		for (int m = 0; m < track.countMeasures(); m++) {
			TGMeasure measure = track.getMeasure(m);
			for (TGAutomation item : measure.getAutomations().getItems()) {
				if (item.getType() == type && item.getPosition() < measure.getLength()) {
					automation(out, name, item.isGradual(), m, (double) item.getPosition() / measure.getLength(), false, number(item.getValue() / 127));
				}
			}
		}
	}

	private static void writePedal(StringBuilder out, TGTrack track) {
		boolean pressed = false;
		for (int m = 0; m < track.countMeasures(); m++) {
			TGMeasure measure = track.getMeasure(m);
			for (TGBeat beat : measure.getBeats()) {
				double position = (double) (beat.getStart() - measure.getStart()) / measure.getLength();
				boolean press = beat.isInSpan(TGSpan.SUSTAIN_PEDAL);
				if (pressed && (!press || beat.isSpanStart(TGSpan.SUSTAIN_PEDAL))) {
					automation(out, GPXSymbols.PEDAL, false, m, position, true, "0 " + GPXSymbols.PEDAL_UP);
					pressed = false;
				}
				if (press && !pressed) {
					automation(out, GPXSymbols.PEDAL, false, m, position, true, "0 " + GPXSymbols.PEDAL_DOWN);
					pressed = true;
				}
			}
		}
		if (pressed) {
			automation(out, GPXSymbols.PEDAL, false, track.countMeasures() - 1, 1, true, "0 " + GPXSymbols.PEDAL_UP);
		}
	}

	private static int defaultGmChannel(int track, int offset) {
		int channel = (2 * track + offset) % 15;
		return (channel >= 9 ? channel + 1 : channel);
	}

	private static int getGmChannel(TGChannel channel, String key, int defaultValue) {
		for (int i = 0; channel != null && i < channel.countParameters(); i++) {
			TGChannelParameter parameter = channel.getParameter(i);
			if (key.equals(parameter.getKey()) && parameter.getValue() != null && parameter.getValue().matches("\\d{1,2}")) {
				return Integer.parseInt(parameter.getValue());
			}
		}
		return defaultValue;
	}

	private List<Integer> getPercussionKeys(TGTrack track) {
		return this.percussionKeys.computeIfAbsent(track.getNumber(), number -> findPercussionKeys(track));
	}

	private static List<Integer> findPercussionKeys(TGTrack track) {
		Set<Integer> keys = new TreeSet<Integer>();
		for (int m = 0; m < track.countMeasures(); m++) {
			for (TGBeat beat : track.getMeasure(m).getBeats()) {
				for (int v = 0; v < beat.countVoices(); v++) {
					for (TGNote note : beat.getVoice(v).getNotes()) {
						keys.add(getMidi(note, note.getValue()));
					}
				}
			}
		}
		if (keys.isEmpty()) keys.add(38);
		return new ArrayList<Integer>(keys);
	}

	private void writeMasterBar(StringBuilder out, int index) {
		TGMeasureHeader header = this.song.getMeasureHeader(index);
		int key = 0;	// only one for all tracks
		for (int t = 0; t < this.song.countTracks() && key == 0; t++) {
			key = this.song.getTrack(t).getMeasure(index).getKeySignature();
		}
		int accidentals = (key > 7 ? 7 - key : key);
		out.append("<MasterBar>\n<Key><AccidentalCount>" + accidentals + "</AccidentalCount><Mode>Major</Mode><TransposeAs>" + (accidentals < 0 ? "Flats" : "Sharps") + "</TransposeAs></Key>\n");
		out.append("<Time>" + header.getTimeSignature().getNumerator() + "/" + header.getTimeSignature().getDenominator().getValue() + "</Time>\n");
		if (header.isRepeatOpen() || header.getRepeatClose() > 0) {
			out.append("<Repeat start=\"" + header.isRepeatOpen() + "\" end=\"" + (header.getRepeatClose() > 0) + "\" count=\"" + (header.getRepeatClose() > 0 ? header.getRepeatClose() + 1 : 0) + "\"/>\n");
		}
		if (header.getRepeatAlternative() != 0) {
			StringBuilder endings = new StringBuilder();
			for (int i = 0; i < 8; i++) {
				if ((header.getRepeatAlternative() & (1 << i)) != 0) {
					endings.append(endings.length() == 0 ? "" : " ").append(i + 1);
				}
			}
			out.append("<AlternateEndings>" + endings + "</AlternateEndings>\n");
		}
		if (header.getTripletFeel() != TGMeasureHeader.TRIPLET_FEEL_NONE) {
			out.append("<TripletFeel>" + (header.getTripletFeel() == TGMeasureHeader.TRIPLET_FEEL_EIGHTH ? "Triplet8th" : "Triplet16th") + "</TripletFeel>\n");
		}
		if (header.hasMarker()) {
			out.append("<Section><Letter><![CDATA[]]></Letter>");
			text(out, "Text", header.getMarker().getTitle());
			out.append("</Section>\n");
		}
		if (!header.getDirections().isEmpty()) {
			out.append("<Directions>");
			for (boolean target : new boolean[] {true, false}) {
				for (TGDirection direction : header.getDirections()) {
					if (GPXSymbols.isTarget(direction) == target) {
						String tag = (target ? "Target" : "Jump");
						out.append("<" + tag + ">" + GPXSymbols.getName(direction) + "</" + tag + ">");
					}
				}
			}
			out.append("</Directions>\n");
		}
		this.writeFermatas(out, header);
		out.append("<Bars>");
		for (int t = 0; t < this.song.countTracks(); t++) {
			out.append(t == 0 ? "" : " ").append(this.writeBar(this.song.getTrack(t).getMeasure(index), t));
		}
		out.append("</Bars>\n</MasterBar>\n");
	}

	private void writeFermatas(StringBuilder out, TGMeasureHeader header) {
		TreeMap<Long, String> fermatas = new TreeMap<Long, String>();
		for (int t = 0; t < this.song.countTracks(); t++) {
			for (TGBeat beat : this.song.getTrack(t).getMeasure(header.getNumber() - 1).getBeats()) {
				String type = (beat.hasMark(TGBeatMark.FERMATA_SHORT) ? "Short" : beat.hasMark(TGBeatMark.FERMATA) ? "Medium" : beat.hasMark(TGBeatMark.FERMATA_LONG) ? "Long" : null);
				if (type != null) {
					fermatas.put(beat.getStart() - header.getStart(), type);
				}
			}
		}
		if (!fermatas.isEmpty()) {
			out.append("<Fermatas>");
			for (Map.Entry<Long, String> fermata : fermatas.entrySet()) {
				long numerator = fermata.getKey();
				long denominator = TGDuration.QUARTER_TIME;
				long divisor = Math.max(1, gcd(numerator, denominator));
				out.append("<Fermata><Type>" + fermata.getValue() + "</Type><Offset>" + (numerator / divisor) + "/" + (denominator / divisor) + "</Offset><Length>0.5</Length></Fermata>");
			}
			out.append("</Fermatas>\n");
		}
	}

	private static long gcd(long a, long b) {
		return (b == 0 ? a : gcd(b, a % b));
	}

	private int writeBar(TGMeasure measure, int trackIndex) {
		int[] voiceIds = new int[VOICES];
		for (int v = 0; v < VOICES; v++) {
			voiceIds[v] = (v < TGBeat.MAX_VOICES ? this.writeVoice(measure, trackIndex, v) : -1);
		}
		String clef = (measure.getTrack().isPercussion() ? "Neutral" : measure.getClef() == TGMeasure.CLEF_BASS ? "F4" : measure.getClef() == TGMeasure.CLEF_ALTO ? "C3" : measure.getClef() == TGMeasure.CLEF_TENOR ? "C4" : "G2");
		this.bars.append("<Bar id=\"" + this.barCount + "\"><Clef>" + clef + "</Clef><Voices>" + voiceIds[0] + " " + voiceIds[1] + " " + voiceIds[2] + " " + voiceIds[3] + "</Voices></Bar>\n");
		return this.barCount++;
	}

	private int writeVoice(TGMeasure measure, int trackIndex, int v) {
		List<Integer> ids = new ArrayList<Integer>();
		List<TGBeat> used = new ArrayList<TGBeat>();
		for (TGBeat beat : measure.getBeats()) {
			if (!beat.getVoice(v).isEmpty()) {
				used.add(beat);
			}
		}
		if (used.isEmpty()) {
			if (v > 0) {
				return -1;
			}
			this.writeRests(ids, measure.getPreciseLength());
		}
		long position = measure.getPreciseStart();
		for (TGBeat beat : used) {
			// beats have no position in this format: gaps have to be filled
			this.writeRests(ids, beat.getPreciseStart() - position);
			this.writeGrace(ids, beat.getVoice(v));
			ids.add(this.writeBeat(beat, v, trackIndex));
			position = beat.getPreciseStart() + beat.getVoice(v).getDuration().getPreciseTime();
		}
		this.voices.append("<Voice id=\"" + this.voiceCount + "\"><Beats>");
		for (int i = 0; i < ids.size(); i++) {
			this.voices.append(i == 0 ? "" : " ").append(ids.get(i));
		}
		this.voices.append("</Beats></Voice>\n");
		return this.voiceCount++;
	}

	private void writeRests(List<Integer> ids, long preciseTime) {
		if (preciseTime <= 0) {
			return;
		}
		List<TGDuration> durations = TGDuration.splitPreciseDuration(preciseTime, preciseTime, this.factory);
		if (durations != null) {
			for (TGDuration duration : durations) {
				this.beats.append("<Beat id=\"" + this.beatCount + "\"><Dynamic>F</Dynamic><Rhythm ref=\"" + this.getRhythm(duration) + "\"/></Beat>\n");
				ids.add(this.beatCount++);
			}
		}
	}

	private int getRhythm(TGDuration duration) {
		String[] names = {"Whole", "Half", "Quarter", "Eighth", "16th", "32nd", "64th"};
		StringBuilder xml = new StringBuilder("<NoteValue>" + names[Integer.numberOfTrailingZeros(duration.getValue())] + "</NoteValue>");
		if (duration.isDotted() || duration.isDoubleDotted()) {
			xml.append("<AugmentationDot count=\"" + (duration.isDoubleDotted() ? 2 : 1) + "\"/>");
		}
		if (duration.getDivision().getEnters() != duration.getDivision().getTimes()) {
			xml.append("<PrimaryTuplet num=\"" + duration.getDivision().getEnters() + "\" den=\"" + duration.getDivision().getTimes() + "\"/>");
		}
		if (duration.isNested()) {
			xml.append("<SecondaryTuplet num=\"" + duration.getNestedDivision().getEnters() + "\" den=\"" + duration.getNestedDivision().getTimes() + "\"/>");
		}
		Integer id = this.rhythms.get(xml.toString());
		if (id == null) {
			id = this.rhythms.size();
			this.rhythms.put(xml.toString(), id);
		}
		return id;
	}

	/** grace notes are written in their own beat, before the main one */
	private void writeGrace(List<Integer> ids, TGVoice voice) {
		List<Integer> noteIds = new ArrayList<Integer>();
		TGEffectGrace first = null;
		for (TGNote note : voice.getNotes()) {
			TGEffectGrace grace = note.getEffect().getGrace();
			if (grace != null) {
				first = (first == null ? grace : first);
				StringBuilder properties = new StringBuilder();
				if (grace.getTransition() == TGEffectGrace.TRANSITION_HAMMER) enable(properties, "HopoOrigin");
				if (grace.getTransition() == TGEffectGrace.TRANSITION_SLIDE) properties.append("<Property name=\"Slide\"><Flags>1</Flags></Property>");
				if (grace.getTransition() == TGEffectGrace.TRANSITION_BEND) {
					int bend = (note.getValue() - grace.getFret()) * 2 * BEND_UNIT;
					this.writeCurve(properties, new int[][] {{0, 0}, {TGEffectBend.MAX_POSITION_LENGTH, bend}}, TGEffectBend.MAX_POSITION_LENGTH);
				}
				if (grace.isDead()) enable(properties, "Muted");
				noteIds.add(this.writeNote(note, grace.getFret(), "", properties.toString(), ""));
			}
		}
		if (first != null) {
			TGDuration duration = this.factory.newDuration();
			duration.setValue(first.getDuration() == TGEffectGrace.DURATION_SIXTEENTH ? TGDuration.SIXTEENTH : first.getDuration() == TGEffectGrace.DURATION_THIRTY_SECOND ? TGDuration.THIRTY_SECOND : TGDuration.SIXTY_FOURTH);
			this.beats.append("<Beat id=\"" + this.beatCount + "\"><GraceNotes>" + (first.isOnBeat() ? "OnBeat" : "BeforeBeat") + "</GraceNotes><Dynamic>" + getDynamic(first.getDynamic()) + "</Dynamic><Rhythm ref=\"" + this.getRhythm(duration) + "\"/><Notes>" + join(noteIds) + "</Notes></Beat>\n");
			ids.add(this.beatCount++);
		}
	}

	private static String join(List<Integer> ids) {
		StringBuilder out = new StringBuilder();
		for (Integer id : ids) {
			out.append(out.length() == 0 ? "" : " ").append(id);
		}
		return out.toString();
	}

	private static String getDynamic(int velocity) {
		int index = Math.round((velocity - TGVelocities.MIN_VELOCITY) / (float) TGVelocities.VELOCITY_INCREMENT);
		return DYNAMICS[Math.min(Math.max(index, 0), DYNAMICS.length - 1)];
	}

	private static TGNote find(TGVoice voice, Predicate<TGNote> condition) {
		for (TGNote note : voice.getNotes()) {
			if (condition.test(note)) return note;
		}
		return null;
	}

	private int writeBeat(TGBeat beat, int v, int trackIndex) {
		TGVoice voice = beat.getVoice(v);
		List<Integer> noteIds = new ArrayList<Integer>();
		int velocity = -1;
		for (TGNote note : voice.getNotes()) {
			noteIds.add(this.writeNote(note));
			velocity = Math.max(velocity, note.getVelocity());
		}
		StringBuilder out = new StringBuilder();
		TGNote tremolo = find(voice, n -> n.getEffect().isTremoloPicking());
		if (tremolo != null) {
			out.append("<Tremolo>1/" + (tremolo.getEffect().getTremoloPicking().getDuration().getValue() / TGDuration.QUARTER) + "</Tremolo>");
		}
		out.append("<Dynamic>" + getDynamic(velocity < 0 ? TGVelocities.DEFAULT : velocity) + "</Dynamic>");
		out.append("<Rhythm ref=\"" + this.getRhythm(voice.getDuration()) + "\"/>");
		if (find(voice, n -> n.getEffect().isFadeIn()) != null) out.append("<Fadding>FadeIn</Fadding>");
		else if (find(voice, n -> n.getEffect().hasArticulation(TGArticulation.FADE_OUT)) != null) out.append("<Fadding>FadeOut</Fadding>");
		else if (find(voice, n -> n.getEffect().hasArticulation(TGArticulation.VOLUME_SWELL)) != null) out.append("<Fadding>VolumeSwell</Fadding>");
		if (beat.isInSpan(TGSpan.CRESCENDO)) out.append("<Hairpin>Crescendo</Hairpin>");
		if (beat.isInSpan(TGSpan.DECRESCENDO)) out.append("<Hairpin>Decrescendo</Hairpin>");
		for (TGSpan span : beat.getSpans()) {
			if (span.getOctaves() != 0) out.append("<Ottavia>" + span.getCode() + "</Ottavia>");
		}
		if (beat.isInSpan(TGSpan.SLUR)) {
			TGBeat next = getNextBeat(beat);
			boolean origin = (next != null && next.isInSpan(TGSpan.SLUR) && !next.isSpanStart(TGSpan.SLUR));
			out.append("<Legato origin=\"" + origin + "\" destination=\"" + !beat.isSpanStart(TGSpan.SLUR) + "\"/>");
		}
		if (beat.hasMark(TGBeatMark.WAH_OPEN)) out.append("<Wah>Open</Wah>");
		if (beat.hasMark(TGBeatMark.WAH_CLOSED)) out.append("<Wah>Closed</Wah>");
		if (beat.hasMark(TGBeatMark.GOLPE_FINGER)) out.append("<Golpe>Finger</Golpe>");
		if (beat.hasMark(TGBeatMark.GOLPE_THUMB)) out.append("<Golpe>Thumb</Golpe>");
		if (beat.hasMark(TGBeatMark.DEAD_SLAP)) out.append("<DeadSlapped/>");
		if (beat.hasMark(TGBeatMark.SLASH)) out.append("<Slashed/>");
		TGNote whammy = find(voice, n -> n.getEffect().isTremoloBar());
		if (whammy != null) {
			List<TGEffectTremoloBar.TremoloBarPoint> points = whammy.getEffect().getTremoloBar().getPoints();
			int[][] curve = new int[points.size()][];
			for (int i = 0; i < curve.length; i++) {
				curve[i] = new int[] {points.get(i).getPosition(), points.get(i).getValue() * WHAMMY_UNIT};
			}
			double[] values = simplify(curve, TGEffectTremoloBar.MAX_POSITION_LENGTH);
			String[] names = {"originValue", "middleValue", "destinationValue", "originOffset", "middleOffset1", "middleOffset2", "destinationOffset"};
			out.append("<Whammy");
			for (int i = 0; i < names.length; i++) {
				out.append(" " + names[i] + "=\"" + number(values[i]) + "\"");
			}
			out.append("/>");
		}
		if (beat.getText() != null && !beat.getText().getValue().isEmpty()) {
			text(out, "FreeText", beat.getText().getValue());
		}
		if (beat.isChordBeat()) {
			out.append("<Chord><![CDATA[" + this.getChord(beat.getChord(), trackIndex) + "]]></Chord>");
		}
		if (!noteIds.isEmpty()) {
			out.append("<Notes>" + join(noteIds) + "</Notes>");
		}
		StringBuilder properties = new StringBuilder();
		if (beat.getStroke().getDirection() != TGStroke.STROKE_NONE) {
			properties.append("<Property name=\"Brush\"><Direction>" + (beat.getStroke().getDirection() == TGStroke.STROKE_UP ? "Up" : "Down") + "</Direction></Property>");
		}
		if (beat.getPickStroke().getDirection() != TGPickStroke.PICK_STROKE_NONE) {
			properties.append("<Property name=\"PickStroke\"><Direction>" + (beat.getPickStroke().getDirection() == TGPickStroke.PICK_STROKE_UP ? "Up" : "Down") + "</Direction></Property>");
		}
		if (find(voice, n -> n.getEffect().isSlapping()) != null) enable(properties, "Slapped");
		if (find(voice, n -> n.getEffect().isPopping()) != null) enable(properties, "Popped");
		if (beat.hasMark(TGBeatMark.RASGUEADO)) properties.append("<Property name=\"Rasgueado\"><Rasgueado>ii_1</Rasgueado></Property>");
		if (properties.length() > 0) {
			out.append("<Properties>" + properties + "</Properties>");
		}
		this.beats.append("<Beat id=\"" + this.beatCount + "\">" + out + "</Beat>\n");
		return this.beatCount++;
	}

	private static TGBeat getNextBeat(TGBeat beat) {
		TGMeasure measure = beat.getMeasure();
		int index = measure.getBeats().indexOf(beat) + 1;
		while (measure != null && index >= measure.countBeats()) {
			measure = measure.getTrack().getMeasure(measure.getNumber());
			index = 0;
		}
		return (measure == null ? null : measure.getBeat(index));
	}

	private int getChord(TGChord chord, int trackIndex) {
		int count = chord.countStrings();
		int baseFret = (chord.getFirstFret() <= 1 ? 0 : chord.getFirstFret());
		for (int s = 0; s < count; s++) {
			if (chord.getFretValue(s) > 0) baseFret = Math.min(baseFret, chord.getFretValue(s) - 1);
		}
		StringBuilder xml = new StringBuilder("name=\"" + escape(chord.getName() == null ? "" : chord.getName()) + "\"><Diagram stringCount=\"" + count + "\" fretCount=\"5\" baseFret=\"" + baseFret + "\" barsStates=\"1 1 1 1 1\">");
		StringBuilder fingering = new StringBuilder();
		for (int s = count - 1; s >= 0; s--) {
			int fret = chord.getFretValue(s);
			if (fret >= 0) {
				int relative = (fret == 0 ? 0 : fret - baseFret);
				xml.append("<Fret string=\"" + (count - 1 - s) + "\" fret=\"" + relative + "\"/>");
				fingering.append("<Position finger=\"" + (fret == 0 ? "None" : "Index") + "\" fret=\"" + relative + "\" string=\"" + (count - 1 - s) + "\"/>");
			}
		}
		xml.append("<Fingering>" + fingering + "</Fingering>");
		xml.append("<Property name=\"ShowName\" type=\"bool\" value=\"true\"/><Property name=\"ShowDiagram\" type=\"bool\" value=\"true\"/><Property name=\"ShowFingering\" type=\"bool\" value=\"false\"/></Diagram>");
		Map<String, Integer> trackChords = this.chords.get(trackIndex);
		if (!trackChords.containsKey(xml.toString())) {
			trackChords.put(xml.toString(), trackChords.size());
		}
		return trackChords.get(xml.toString());
	}

	private int writeNote(TGNote note) {
		TGTrack track = note.getVoice().getBeat().getMeasure().getTrack();
		TGNote next = getAdjacentNote(note, 1);
		TGNote previous = getAdjacentNote(note, -1);
		int midi = getMidi(note, note.getValue());

		// order of these nodes is the one of Guitar Pro
		StringBuilder head = new StringBuilder();
		if (note.getEffect().isTrill()) {
			head.append("<Trill>" + (midi + note.getEffect().getTrill().getFret() - note.getValue()) + "</Trill>");
		}
		if (note.getEffect().isLetRing()) head.append("<LetRing/>");
		if (note.getEffect().hasArticulation(TGArticulation.WIDE_VIBRATO)) head.append("<Vibrato>Wide</Vibrato>");
		else if (note.getEffect().isVibrato()) head.append("<Vibrato>Slight</Vibrato>");
		boolean tieOrigin = (next != null && next.isTiedNote());
		if (tieOrigin || note.isTiedNote()) {
			head.append("<Tie origin=\"" + tieOrigin + "\" destination=\"" + note.isTiedNote() + "\"/>");
		}
		int accent = (note.getEffect().isStaccato() ? GPXSymbols.ACCENT_STACCATO : 0)
				+ (note.getEffect().isHeavyAccentuatedNote() ? GPXSymbols.ACCENT_HEAVY : 0)
				+ (note.getEffect().isAccentuatedNote() ? GPXSymbols.ACCENT_NORMAL : 0)
				+ (note.getEffect().hasArticulation(TGArticulation.TENUTO) ? GPXSymbols.ACCENT_TENUTO : 0);
		if (accent != 0) head.append("<Accent>" + accent + "</Accent>");
		if (note.getEffect().isGhostNote()) head.append("<AntiAccent>Normal</AntiAccent>");
		for (TGArticulation articulation : note.getEffect().getArticulations()) {
			if (GPXSymbols.getOrnamentName(articulation) != null) head.append("<Ornament>" + GPXSymbols.getOrnamentName(articulation) + "</Ornament>");
		}
		if (note.getFinger(true) != null) head.append("<LeftFingering>" + GPXSymbols.getName(note.getFinger(true)) + "</LeftFingering>");
		if (note.getFinger(false) != null) head.append("<RightFingering>" + GPXSymbols.getName(note.getFinger(false)) + "</RightFingering>");

		StringBuilder properties = new StringBuilder();
		if (note.getEffect().isBend()) {
			List<TGEffectBend.BendPoint> points = note.getEffect().getBend().getPoints();
			int[][] curve = new int[points.size()][];
			for (int i = 0; i < curve.length; i++) {
				curve[i] = new int[] {points.get(i).getPosition(), points.get(i).getValue() * BEND_UNIT};
			}
			this.writeCurve(properties, curve, TGEffectBend.MAX_POSITION_LENGTH);
		}
		if (note.getEffect().isHarmonic()) {
			TGEffectHarmonic harmonic = note.getEffect().getHarmonic();
			String type = (harmonic.isArtificial() ? "Artificial" : harmonic.isTapped() ? "Tap" : harmonic.isPinch() ? "Pinch" : harmonic.isSemi() ? "Semi" : "Natural");
			int data = Math.min(Math.max(harmonic.getData(), 0), TGEffectHarmonic.NATURAL_FREQUENCIES.length - 1);
			enable(properties, "Harmonic");
			properties.append("<Property name=\"HarmonicFret\"><HFret>" + TGEffectHarmonic.NATURAL_FREQUENCIES[data][0] + "</HFret></Property>");
			properties.append("<Property name=\"HarmonicType\"><HType>" + type + "</HType></Property>");
		}
		if (note.getEffect().isHammer()) enable(properties, "HopoOrigin");
		if (previous != null && previous.getEffect().isHammer()) enable(properties, "HopoDestination");
		if (note.getEffect().hasArticulation(TGArticulation.LEFT_HAND_TAPPING)) enable(properties, "LeftHandTapped");
		if (note.getEffect().isDeadNote()) enable(properties, "Muted");
		if (note.getEffect().isPalmMute()) enable(properties, "PalmMuted");
		int slide = (note.getEffect().isSlide() && !note.getEffect().hasArticulation(TGArticulation.LEGATO_SLIDE) ? GPXSymbols.SLIDE_SHIFT : 0);
		for (TGArticulation articulation : note.getEffect().getArticulations()) {
			slide |= GPXSymbols.getSlideFlag(articulation);
		}
		if (slide != 0) properties.append("<Property name=\"Slide\"><Flags>" + slide + "</Flags></Property>");
		if (note.getEffect().isTapping()) enable(properties, "Tapped");

		String tail = "";
		if (note.getEffect().isTrill()) {
			// 480 per quarter
			tail = "<XProperties><XProperty id=\"688062467\"><Int>" + (note.getEffect().getTrill().getDuration().getTime() / 2) + "</Int></XProperty></XProperties>";
		}
		if (track.isPercussion()) {
			head.append("<InstrumentArticulation>" + this.getPercussionKeys(track).indexOf(midi) + "</InstrumentArticulation>");
		} else {
			head.append("<InstrumentArticulation>0</InstrumentArticulation>");
		}
		return this.writeNote(note, note.getValue(), head.toString(), properties.toString(), tail);
	}

	private static int getMidi(TGNote note, int fret) {
		TGTrack track = note.getVoice().getBeat().getMeasure().getTrack();
		return track.getString(note.getString()).getValue() + (track.isPercussion() ? 0 : track.getOffset()) + fret;
	}

	private int writeNote(TGNote note, int fret, String head, String properties, String tail) {
		TGTrack track = note.getVoice().getBeat().getMeasure().getTrack();
		int midi = getMidi(note, fret);
		this.notes.append("<Note id=\"" + this.noteCount + "\">" + head + "<Properties>");
		pitch(this.notes, "ConcertPitch", midi, 0);
		this.notes.append("<Property name=\"Fret\"><Fret>" + (track.isPercussion() ? midi : fret) + "</Fret></Property>");
		this.notes.append("<Property name=\"Midi\"><Number>" + midi + "</Number></Property>");
		this.notes.append("<Property name=\"String\"><String>" + (track.stringCount() - note.getString()) + "</String></Property>");
		pitch(this.notes, "TransposedPitch", midi, track.isPercussion() ? 0 : 1);
		this.notes.append(properties + "</Properties>" + tail + "</Note>\n");
		return this.noteCount++;
	}

	private static void pitch(StringBuilder out, String name, int midi, int octave) {
		String step = STEPS[midi % 12];
		out.append("<Property name=\"" + name + "\"><Pitch><Step>" + step.charAt(0) + "</Step><Accidental>" + step.substring(1) + "</Accidental><Octave>" + (midi / 12 + octave) + "</Octave></Pitch></Property>");
	}

	/** next or previous note on same string and in same voice, only if beats are consecutive */
	private static TGNote getAdjacentNote(TGNote note, int offset) {
		TGBeat beat = note.getVoice().getBeat();
		TGMeasure measure = beat.getMeasure();
		int voice = note.getVoice().getIndex();
		int index = measure.getBeats().indexOf(beat) + offset;
		while (measure != null) {
			for (; index >= 0 && index < measure.countBeats(); index += offset) {
				TGVoice other = measure.getBeat(index).getVoice(voice);
				if (!other.isEmpty()) {
					return find(other, n -> n.getString() == note.getString());
				}
			}
			measure = measure.getTrack().getMeasure(measure.getNumber() - 1 + offset);
			index = (measure == null || offset > 0 ? 0 : measure.countBeats() - 1);
		}
		return null;
	}

	/**
	 * This format only has 3 values and 4 positions: beginning, a level in the middle, and end
	 * @return origin, middle and destination values, then offsets: origin, middle (2), destination (0 to 100)
	 */
	private static double[] simplify(int[][] points, int length) {
		if (points.length == 0) {
			return new double[] {0, 0, 0, 0, 50, 50, 100};
		}
		int last = points.length - 1;
		int first = 0;
		while (first < last && points[first + 1][1] == points[0][1]) first++;
		int end = last;
		while (end > first && points[end - 1][1] == points[last][1]) end--;
		double scale = 100.0 / length;
		double origin = points[0][1];
		double destination = points[last][1];
		double originOffset = (first == last ? 0 : points[first][0] * scale);
		double destinationOffset = (first == last ? 100 : points[end][0] * scale);
		if (end - first < 2) {
			double middle = (originOffset + destinationOffset) / 2;
			return new double[] {origin, (origin + destination) / 2, destination, originOffset, middle, middle, destinationOffset};
		}
		// most distant level between origin and destination
		int extreme = first + 1;
		for (int i = first + 1; i < end; i++) {
			if (Math.abs(points[i][1] - (origin + destination) / 2) > Math.abs(points[extreme][1] - (origin + destination) / 2)) extreme = i;
		}
		int until = extreme;
		while (until + 1 < end && points[until + 1][1] == points[extreme][1]) until++;
		return new double[] {origin, points[extreme][1], destination, originOffset, points[extreme][0] * scale, points[until][0] * scale, destinationOffset};
	}

	private void writeCurve(StringBuilder out, int[][] points, int length) {
		double[] values = simplify(points, length);
		enable(out, "Bended");
		String[] names = {"BendOriginValue", "BendMiddleValue", "BendDestinationValue", "BendOriginOffset", "BendMiddleOffset1", "BendMiddleOffset2", "BendDestinationOffset"};
		for (int i = 0; i < names.length; i++) {
			out.append("<Property name=\"" + names[i] + "\"><Float>" + number(values[i]) + "</Float></Property>");
		}
	}

	private static void enable(StringBuilder out, String name) {
		out.append("<Property name=\"" + name + "\"><Enable/></Property>");
	}

	private static void articulation(StringBuilder out, String name, String type, int line, String input, int output) {
		out.append("<Element><Name>" + name + "</Name><Type>" + type + "</Type><SoundbankName></SoundbankName><Articulations><Articulation><Name>" + name + "</Name><StaffLine>" + line + "</StaffLine><Noteheads>noteheadBlack noteheadHalf noteheadWhole</Noteheads><TechniquePlacement>outside</TechniquePlacement><TechniqueSymbol></TechniqueSymbol><InputMidiNumbers>" + input + "</InputMidiNumbers><OutputRSESound></OutputRSESound><OutputMidiNumber>" + output + "</OutputMidiNumber></Articulation></Articulations></Element>");
	}

	private static void automation(StringBuilder out, String type, boolean linear, int bar, double position, boolean visible, String value) {
		out.append("<Automation><Type>" + type + "</Type><Linear>" + linear + "</Linear><Bar>" + bar + "</Bar><Position>" + number(position) + "</Position><Visible>" + visible + "</Visible><Value>" + value + "</Value></Automation>\n");
	}

	private static String number(double value) {
		return (value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.6f", value));
	}

	private static void text(StringBuilder out, String tag, String value) {
		out.append("<" + tag + ">" + cdata(value == null ? "" : value) + "</" + tag + ">\n");
	}

	private static String cdata(String value) {
		return "<![CDATA[" + valid(value).replace("]]>", "]]]]><![CDATA[>") + "]]>";
	}

	private static String escape(String value) {
		return valid(value).replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;");
	}

	/** control characters are not allowed in xml */
	private static String valid(String value) {
		return value.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\uFFFE\\uFFFF]", "");
	}
}
