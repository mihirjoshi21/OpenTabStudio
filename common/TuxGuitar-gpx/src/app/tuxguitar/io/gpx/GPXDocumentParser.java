// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.io.gpx;

import app.tuxguitar.song.models.TGSpan;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGLyric;
import app.tuxguitar.song.models.TGDirection;
import app.tuxguitar.song.models.TGBeatMark;
import app.tuxguitar.song.models.TGAutomationType;
import app.tuxguitar.song.models.TGAutomation;
import app.tuxguitar.song.models.TGArticulation;
import java.util.Map;
import java.util.HashMap;
import java.util.TreeMap;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import app.tuxguitar.gm.GMChannelRoute;
import app.tuxguitar.io.gpx.score.GPXAutomation;
import app.tuxguitar.io.gpx.score.GPXBackingTrack;
import app.tuxguitar.io.gpx.score.GPXBar;
import app.tuxguitar.io.gpx.score.GPXBeat;
import app.tuxguitar.io.gpx.score.GPXChord;
import app.tuxguitar.io.gpx.score.GPXDocument;
import app.tuxguitar.io.gpx.score.GPXDrumkit;
import app.tuxguitar.io.gpx.score.GPXMasterBar;
import app.tuxguitar.io.gpx.score.GPXNote;
import app.tuxguitar.io.gpx.score.GPXRhythm;
import app.tuxguitar.io.gpx.score.GPXTrack;
import app.tuxguitar.io.gpx.score.GPXVoice;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGChannelParameter;
import app.tuxguitar.song.models.TGChord;
import app.tuxguitar.song.models.TGAudioTrack;
import app.tuxguitar.song.models.TGSyncPoint;
import app.tuxguitar.song.models.TGDivisionType;
import app.tuxguitar.song.models.TGDuration;
import app.tuxguitar.song.models.TGMarker;
import app.tuxguitar.song.models.TGMeasure;
import app.tuxguitar.song.models.TGMeasureHeader;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGPickStroke;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.TGString;
import app.tuxguitar.song.models.TGStroke;
import app.tuxguitar.song.models.TGText;
import app.tuxguitar.song.models.TGTrack;
import app.tuxguitar.song.models.TGVelocities;
import app.tuxguitar.song.models.TGVoice;
import app.tuxguitar.song.models.effects.TGEffectBend;
import app.tuxguitar.song.models.effects.TGEffectGrace;
import app.tuxguitar.song.models.effects.TGEffectHarmonic;
import app.tuxguitar.song.models.effects.TGEffectTremoloBar;
import app.tuxguitar.song.models.effects.TGEffectTremoloPicking;
import app.tuxguitar.song.models.effects.TGEffectTrill;

public class GPXDocumentParser {

	private static final float GP_BEND_POSITION = 100f;
	private static final float GP_BEND_SEMITONE = 25f;
	private static final float GP_WHAMMY_BAR_POSITION = 100f;
	private static final float GP_WHAMMY_BAR_SEMITONE = 50f;

	private TGFactory factory;
	private GPXDocument document;

	public GPXDocumentParser(TGFactory factory, GPXDocument document) {
		this.factory = factory;
		this.document = document;
	}

	public TGSong parse() {
		TGSong tgSong = this.factory.newSong();

		this.parseScore(tgSong);
		this.parseTracks(tgSong);
		this.parseMasterBars(tgSong);
		for (int t = 0; t < tgSong.countTracks(); t++) {
			this.parseTrackAutomations(tgSong, tgSong.getTrack(t), this.document.getTracks().get(t));
			this.parsePedal(tgSong.getTrack(t), this.document.getTracks().get(t));
			for (int v = 0; v < TGBeat.MAX_VOICES; v++) {
				this.parseSpans(tgSong.getTrack(t), v);
			}
		}

		this.parseBackingTrack(tgSong);
		return tgSong;
	}

	private void parseBackingTrack(TGSong tgSong) {
		GPXBackingTrack backingTrack = this.document.getBackingTrack();
		if (backingTrack == null || backingTrack.getData() == null) {
			return;
		}
		tgSong.setAudioTrack(new TGAudioTrack(backingTrack.getName(), backingTrack.getData(), backingTrack.isEnabled(), TGAudioTrack.MAX_VOLUME));
		for (GPXAutomation automation : this.document.getAutomations()) {
			if (automation.getBarOccurrence() != null && automation.getBarId() >= 0 && automation.getBarId() < tgSong.countMeasureHeaders()) {
				double time = (automation.getFrameOffset() - backingTrack.getFramePadding()) / GPXBackingTrack.FRAMES_PER_MILLISECOND;
				tgSong.getMeasureHeader(automation.getBarId()).getSyncPoints().add(new TGSyncPoint(automation.getBarOccurrence(), automation.getDecimalPosition(), time));
			}
		}
	}

	private void parseScore(TGSong tgSong) {
		tgSong.setName(this.document.getScore().getTitle());
		tgSong.setArtist(this.document.getScore().getArtist());
		tgSong.setAlbum(this.document.getScore().getAlbum());
		tgSong.setAuthor(this.document.getScore().getWordsAndMusic());
		tgSong.setCopyright(this.document.getScore().getCopyright());
		tgSong.setWriter(this.document.getScore().getTabber());
		tgSong.setComments(this.document.getScore().getNotices());
	}

	private void parseTracks(TGSong tgSong) {
		TGSongManager tgSongManager = new TGSongManager(this.factory);

		List<GPXTrack> tracks = this.document.getTracks();
		for (int i = 0; i < tracks.size(); i++) {
			GPXTrack gpTrack = this.document.getTracks().get(i);

			TGChannel tgChannel = this.factory.newChannel();
			tgChannel.setBank(gpTrack.getGmChannel1() == GPXDocument.DEFAULT_PERCUSSION_CHANNNEL
					? TGChannel.DEFAULT_PERCUSSION_BANK
					: TGChannel.DEFAULT_BANK);
			tgChannel.setProgram(tgChannel.isPercussionChannel() ? (short) 0 : (short) gpTrack.getGmProgram());

			TGChannelParameter gmChannel1Param = this.factory.newChannelParameter();
			gmChannel1Param.setKey(GMChannelRoute.PARAMETER_GM_CHANNEL_1);
			gmChannel1Param.setValue(Integer.toString(gpTrack.getGmChannel1()));

			TGChannelParameter gmChannel2Param = this.factory.newChannelParameter();
			gmChannel2Param.setKey(GMChannelRoute.PARAMETER_GM_CHANNEL_2);
			gmChannel2Param.setValue(Integer.toString(
					gpTrack.getGmChannel1() != GPXDocument.DEFAULT_PERCUSSION_CHANNNEL ? gpTrack.getGmChannel2()
							: gpTrack.getGmChannel1()));

			for (int c = 0; c < tgSong.countChannels(); c++) {
				TGChannel tgChannelAux = tgSong.getChannel(c);
				for (int n = 0; n < tgChannelAux.countParameters(); n++) {
					TGChannelParameter channelParameter = tgChannelAux.getParameter(n);
					if (channelParameter.getKey().equals(GMChannelRoute.PARAMETER_GM_CHANNEL_1)) {
						if (Integer.toString(gpTrack.getGmChannel1()).equals(channelParameter.getValue())) {
							tgChannel.setChannelId(tgChannelAux.getChannelId());
						}
					}
				}
			}
			if (tgChannel.getChannelId() <= 0) {
				tgChannel.setChannelId(tgSong.countChannels() + 1);
				tgChannel.setName(tgSongManager.createChannelNameFromProgram(tgSong, tgChannel));
				tgChannel.addParameter(gmChannel1Param);
				tgChannel.addParameter(gmChannel2Param);
				tgSong.addChannel(tgChannel);
			}

			TGTrack tgTrack = this.factory.newTrack();
			tgTrack.setNumber(i + 1);
			tgTrack.setName(gpTrack.getName());
			tgTrack.setChannelId(tgChannel.getChannelId());

			if (gpTrack.getTuningPitches() != null) {
				for (int s = 1; s <= gpTrack.getTuningPitches().length; s++) {
					TGString tgString = this.factory.newString();
					tgString.setNumber(s);
					tgString.setValue(tgChannel.isPercussionChannel() ? 0 : gpTrack.getTuningPitches()[gpTrack.getTuningPitches().length - s]);
					tgTrack.getStrings().add(tgString);
				}
				tgTrack.setCapo(Math.min(Math.max(gpTrack.getCapo(), 0), TGTrack.MAX_CAPO));
			} else if (tgChannel.isPercussionChannel()) {
				for (int s = 1; s <= 6; s++) {
					tgTrack.getStrings().add(TGSongManager.newString(this.factory, s, 0));
				}
			} else {
				tgTrack.getStrings().add(TGSongManager.newString(this.factory, 1, 64));
				tgTrack.getStrings().add(TGSongManager.newString(this.factory, 2, 59));
				tgTrack.getStrings().add(TGSongManager.newString(this.factory, 3, 55));
				tgTrack.getStrings().add(TGSongManager.newString(this.factory, 4, 50));
				tgTrack.getStrings().add(TGSongManager.newString(this.factory, 5, 45));
				tgTrack.getStrings().add(TGSongManager.newString(this.factory, 6, 40));
			}
			if (gpTrack.getColor() != null && gpTrack.getColor().length == 3) {
				tgTrack.getColor().setR(gpTrack.getColor()[0]);
				tgTrack.getColor().setG(gpTrack.getColor()[1]);
				tgTrack.getColor().setB(gpTrack.getColor()[2]);
			}
			tgSong.addTrack(tgTrack);
		}
	}

	private void parseMasterBars(TGSong tgSong) {
		long tgStart = TGDuration.QUARTER_TIME;

		List<GPXMasterBar> masterBars = this.document.getMasterBars();
		for (int i = 0; i < masterBars.size(); i++) {
			GPXMasterBar mbar = masterBars.get(i);

			TGMeasureHeader tgMeasureHeader = this.factory.newHeader();
			tgMeasureHeader.setStart(tgStart);
			tgMeasureHeader.setNumber(i + 1);
			tgMeasureHeader.setRepeatOpen(mbar.isRepeatStart());
			tgMeasureHeader.setRepeatClose(mbar.getRepeatCount());

			int alternateEndings[] = mbar.getAlternateEndings();
			if (alternateEndings != null) {
				int repeatAlternative = 0;
				for (int ae : alternateEndings) {
					ae -= 1;
					repeatAlternative |= 1 << ae;
				}

				tgMeasureHeader.setRepeatAlternative(repeatAlternative);
			}

			tgMeasureHeader.setTripletFeel(parseTripletFeel(mbar));
			if (mbar.getTime() != null && mbar.getTime().length == 2) {
				tgMeasureHeader.getTimeSignature().setNumerator(mbar.getTime()[0]);
				tgMeasureHeader.getTimeSignature().getDenominator().setValue(mbar.getTime()[1]);
			}
			this.parseTempo(tgMeasureHeader, i);
			for (String gpDirection : mbar.getDirections()) {
				TGDirection tgDirection = GPXSymbols.getDirection(gpDirection);
				if (tgDirection != null) {
					tgMeasureHeader.setDirection(tgDirection, true);
				}
			}

			String markerText = mbar.getMarkerText();
			if ((markerText != null) && !("".equals(markerText))) {
				markerText = markerText.replace("\n", "");
				TGMarker marker = this.factory.newMarker();
				marker.setMeasure(tgMeasureHeader.getNumber());
				marker.setTitle(markerText);
				tgMeasureHeader.setMarker(marker);
			}

			tgSong.addMeasureHeader(tgMeasureHeader);

			for (int t = 0; t < tgSong.countTracks(); t++) {
				TGTrack tgTrack = tgSong.getTrack(t);
				TGMeasure tgMeasure = this.factory.newMeasure(tgMeasureHeader);

				int accidental = mbar.getAccidentalCount();
				if (accidental < 0) {
					accidental = 7 - accidental; // translate -1 to 8, etc.
				}
				if (accidental >= 0 && accidental <= 14) {
					tgMeasure.setKeySignature(accidental);
				}

				tgTrack.addMeasure(tgMeasure);

				int gpMasterBarIndex = i;
				GPXBar gpBar = (t < mbar.getBarIds().length ? this.document.getBar(mbar.getBarIds()[t]) : null);
				while (gpBar != null && gpBar.getSimileMark() != null) {
					String gpMark = gpBar.getSimileMark();
					if (gpMark.equals("Simple")) {
						gpMasterBarIndex = (gpMasterBarIndex - 1);
					} else if ((gpMark.equals("FirstOfDouble") || gpMark.equals("SecondOfDouble"))) {
						gpMasterBarIndex = (gpMasterBarIndex - 2);
					}
					if (gpMasterBarIndex >= 0) {
						GPXMasterBar gpMasterBarCopy = masterBars.get(gpMasterBarIndex);
						gpBar = (t < gpMasterBarCopy.getBarIds().length
								? this.document.getBar(gpMasterBarCopy.getBarIds()[t])
								: null);
					} else {
						gpBar = null;
					}
				}

				if (gpBar != null) {
					this.parseBar(gpBar, tgMeasure);
				}
			}

			this.parseFermatas(tgSong, tgMeasureHeader, mbar);
			tgStart += tgMeasureHeader.getLength();
		}
	}

	private double lastTempo = 120;

	private void parseTempo(TGMeasureHeader header, int barIndex) {
		header.getTempo().setQuarterValue(this.lastTempo);
		for (GPXAutomation automation : this.document.getAutomations()) {
			if ("Tempo".equals(automation.getType()) && automation.getBarId() == barIndex && automation.getDecimalValue() > 0) {
				int unit = (automation.getValue() != null && automation.getValue().length == 2 ? automation.getValue()[1] : 2);
				double[] quarters = {0, 0.5, 1, 1.5, 2, 3};
				double tempo = automation.getDecimalValue() * (unit > 0 && unit < quarters.length ? quarters[unit] : 1);
				long position = Math.round(automation.getDecimalPosition() * header.getLength());
				if (position <= 0) {
					header.getTempo().setQuarterValue(tempo);
				}
				if (position < header.getLength()) {
					if (position > 0 || automation.isLinear()) {
						header.getAutomations().add(new TGAutomation(TGAutomationType.TEMPO, position, tempo, automation.isLinear()));
					}
					this.lastTempo = tempo;
				}
			}
		}
	}

	private void parseFermatas(TGSong tgSong, TGMeasureHeader header, GPXMasterBar gpMasterBar) {
		for (String[] fermata : gpMasterBar.getFermatas()) {
			TGBeatMark mark = ("Short".equals(fermata[0]) ? TGBeatMark.FERMATA_SHORT : "Long".equals(fermata[0]) ? TGBeatMark.FERMATA_LONG : TGBeatMark.FERMATA);
			String[] offset = (fermata[1] == null ? "0/1" : fermata[1].trim()).split("/");
			if (offset.length == 2 && offset[0].matches("\\d{1,6}") && offset[1].matches("[1-9]\\d{0,5}")) {
				long start = header.getStart() + Long.parseLong(offset[0]) * TGDuration.QUARTER_TIME / Long.parseLong(offset[1]);
				for (int t = 0; t < tgSong.countTracks(); t++) {
					for (TGBeat beat : tgSong.getTrack(t).getMeasure(header.getNumber() - 1).getBeats()) {
						if (beat.getStart() == start) {
							beat.setMark(mark, true);
						}
					}
				}
			}
		}
	}

	/** a volume or pan which never changes is ignored: it is a setting of the mixer */
	private void parseTrackAutomations(TGSong tgSong, TGTrack tgTrack, GPXTrack gpTrack) {
		if (gpTrack.getLyrics() != null && gpTrack.getLyrics().trim().length() > 0) {
			TGLyric lyric = this.factory.newLyric();
			lyric.setFrom(gpTrack.getLyricsOffset() + 1);
			lyric.setLyrics(gpTrack.getLyrics());
			tgTrack.setLyrics(lyric);
		}
		for (TGAutomationType type : new TGAutomationType[] {TGAutomationType.VOLUME, TGAutomationType.PAN}) {
			List<GPXAutomation> automations = new ArrayList<GPXAutomation>();
			for (GPXAutomation automation : gpTrack.getAutomations()) {
				if (GPXSymbols.getAutomationName(type).equals(automation.getType()) && automation.getBarId() >= 0 && automation.getBarId() < tgTrack.countMeasures()) {
					automations.add(automation);
				}
			}
			for (int i = 0; automations.size() > 1 && i < automations.size(); i++) {
				GPXAutomation automation = automations.get(i);
				TGMeasure measure = tgTrack.getMeasure(automation.getBarId());
				long position = Math.min(Math.round(automation.getDecimalPosition() * measure.getLength()), measure.getLength() - 1);
				measure.getAutomations().add(new TGAutomation(type, position, Math.round(automation.getDecimalValue() * 127), automation.isLinear()));
			}
		}
	}

	private void parsePedal(TGTrack tgTrack, GPXTrack gpTrack) {
		TreeMap<Long, List<Integer>> events = new TreeMap<Long, List<Integer>>();
		for (GPXAutomation automation : gpTrack.getAutomations()) {
			if (GPXSymbols.PEDAL.equals(automation.getType()) && automation.getValue() != null && automation.getValue().length == 2
					&& automation.getBarId() >= 0 && automation.getBarId() < tgTrack.countMeasures()) {
				TGMeasure measure = tgTrack.getMeasure(automation.getBarId());
				long tick = measure.getStart() + Math.round(automation.getDecimalPosition() * measure.getLength());
				events.computeIfAbsent(tick, key -> new ArrayList<Integer>()).add(automation.getValue()[1]);
			}
		}
		boolean pressed = false;
		boolean start = false;
		for (int m = 0; !events.isEmpty() && m < tgTrack.countMeasures(); m++) {
			for (TGBeat beat : tgTrack.getMeasure(m).getBeats()) {
				while (!events.isEmpty() && events.firstKey() <= beat.getStart()) {
					for (int value : events.pollFirstEntry().getValue()) {
						if (value == GPXSymbols.PEDAL_DOWN || value == GPXSymbols.PEDAL_UP) {
							pressed = start = (value == GPXSymbols.PEDAL_DOWN);
						}
					}
				}
				if (pressed) {
					beat.addSpan(TGSpan.SUSTAIN_PEDAL, start);
					start = false;
				}
			}
		}
	}

	private final Map<TGBeat, GPXBeat[]> parsedBeats = new HashMap<TGBeat, GPXBeat[]>();

	/** in GPX format, hairpin, octave and legato are defined for each beat */
	private void parseSpans(TGTrack tgTrack, int voice) {
		Map<TGSpan, Boolean> active = new HashMap<TGSpan, Boolean>();
		for (int m = 0; m < tgTrack.countMeasures(); m++) {
			for (TGBeat tgBeat : tgTrack.getMeasure(m).getBeats()) {
				GPXBeat[] gpBeats = this.parsedBeats.get(tgBeat);
				GPXBeat gpBeat = (gpBeats == null ? null : gpBeats[voice]);
				if (gpBeat == null) {
					continue;
				}
				Map<TGSpan, Boolean> current = new HashMap<TGSpan, Boolean>();
				if ("Crescendo".equals(gpBeat.getHairpin())) current.put(TGSpan.CRESCENDO, true);
				if ("Decrescendo".equals(gpBeat.getHairpin())) current.put(TGSpan.DECRESCENDO, true);
				if (gpBeat.getOttavia() != null && TGSpan.fromCode(gpBeat.getOttavia()) != null) current.put(TGSpan.fromCode(gpBeat.getOttavia()), true);
				if (gpBeat.isLegatoOrigin() || gpBeat.isLegatoDestination()) current.put(TGSpan.SLUR, true);
				for (TGSpan span : current.keySet()) {
					boolean start = !active.containsKey(span) || (span == TGSpan.SLUR && !gpBeat.isLegatoDestination());
					tgBeat.addSpan(span, start);
				}
				active = current;
			}
		}
	}

	private void parseMarks(GPXBeat gpBeat, TGBeat tgBeat, int voice) {
		if (!this.parsedBeats.containsKey(tgBeat)) {
			this.parsedBeats.put(tgBeat, new GPXBeat[TGBeat.MAX_VOICES]);
		}
		this.parsedBeats.get(tgBeat)[voice] = gpBeat;
		if ("Open".equals(gpBeat.getWah())) tgBeat.setMark(TGBeatMark.WAH_OPEN, true);
		if ("Closed".equals(gpBeat.getWah())) tgBeat.setMark(TGBeatMark.WAH_CLOSED, true);
		if ("Finger".equals(gpBeat.getGolpe())) tgBeat.setMark(TGBeatMark.GOLPE_FINGER, true);
		if ("Thumb".equals(gpBeat.getGolpe())) tgBeat.setMark(TGBeatMark.GOLPE_THUMB, true);
		if (gpBeat.isDeadSlapped()) tgBeat.setMark(TGBeatMark.DEAD_SLAP, true);
		if (gpBeat.isSlashed()) tgBeat.setMark(TGBeatMark.SLASH, true);
		if (gpBeat.getRasgueado() != null) tgBeat.setMark(TGBeatMark.RASGUEADO, true);
	}

	private void parseArticulations(GPXNote gpNote, GPXBeat gpBeat, TGNote tgNote) {
		TGNoteEffect effect = tgNote.getEffect();
		if (gpNote.isLeftHandTapped()) effect.setArticulation(TGArticulation.LEFT_HAND_TAPPING, true);
		if ("FadeOut".equals(gpBeat.getFadding())) effect.setArticulation(TGArticulation.FADE_OUT, true);
		if ("VolumeSwell".equals(gpBeat.getFadding())) effect.setArticulation(TGArticulation.VOLUME_SWELL, true);
		TGArticulation ornament = GPXSymbols.getOrnament(gpNote.getOrnament());
		if (ornament != null) effect.setArticulation(ornament, true);
		if (gpNote.isSlide()) {
			effect.setSlide((gpNote.getSlideFlags() & GPXSymbols.SLIDE_TO_NEXT_FLAGS) != 0);
			for (TGArticulation articulation : TGArticulation.values()) {
				if ((gpNote.getSlideFlags() & GPXSymbols.getSlideFlag(articulation)) != 0) {
					effect.setArticulation(articulation, true);
				}
			}
		}
		if ((gpNote.getAccent() & GPXSymbols.ACCENT_TENUTO) != 0) effect.setArticulation(TGArticulation.TENUTO, true);
		if (gpNote.isWideVibrato()) {
			effect.setVibrato(false);
			effect.setArticulation(TGArticulation.WIDE_VIBRATO, true);
		}
		tgNote.setFinger(true, GPXSymbols.getFinger(true, gpNote.getLeftFingering()));
		tgNote.setFinger(false, GPXSymbols.getFinger(false, gpNote.getRightFingering()));
	}

	private void parseBar(GPXBar bar, TGMeasure tgMeasure) {
		if (bar.getClef() != null) {
			String clef = bar.getClef();
			if (clef.equals("F4")) {
				tgMeasure.setClef(TGMeasure.CLEF_BASS);
			} else if (clef.equals("C3")) {
				tgMeasure.setClef(TGMeasure.CLEF_ALTO);
			} else if (clef.equals("C4")) {
				tgMeasure.setClef(TGMeasure.CLEF_TENOR);
			}
		}

		int[] voiceIds = bar.getVoiceIds();
		for (int v = 0; v < TGBeat.MAX_VOICES; v++) {
			if (voiceIds.length > v) {
				if (voiceIds[v] >= 0) {
					GPXVoice voice = this.document.getVoice(voiceIds[v]);
					if (voice != null) {
						long tgStart = tgMeasure.getStart();

						GPXBeat previousBeat = null;
						List<GPXNote> previousBeatGraceNotes = null;
						TGDuration previousBeatDuration = this.factory.newDuration();
						for (int b = 0; b < voice.getBeatIds().length; b++) {
							GPXBeat beat = this.document.getBeat(voice.getBeatIds()[b]);
							GPXRhythm gpRhythm = this.document.getRhythm(beat.getRhythmId());

							// Grace notes in GPX are on a separate beat.
							// For us, grace notes are on the same beat as the next note.
							// So we need to read the grace GPXNotes here, but need to use them on the next
							// beat
							if (beat.getGraceNotes() != null) {
								// We need to ensure we only skip grace notes if the previous beat was not grace
								// notes
								// GPX supports multiple back-to-back beats being grace notes, while we do not.
								// In this case, we only want to keep the last beat of grace notes.
								if (previousBeatGraceNotes == null) {
									previousBeatGraceNotes = new ArrayList<>();
								} else {
									previousBeatGraceNotes.clear();
								}

								int nbNoteIds = (beat.getNoteIds() == null ? 0 : beat.getNoteIds().length);
								for (int n = 0; n < nbNoteIds; n++) {
									GPXNote gpNote = this.document.getNote(beat.getNoteIds()[n]);

									if (gpNote == null) {
										continue;
									}

									previousBeatGraceNotes.add(gpNote);
								}

								previousBeat = beat;
								// this was the duration of the previous beat, which shall not be modified
								previousBeatDuration = this.factory.newDuration();
								this.parseRhythm(gpRhythm, previousBeatDuration);
								continue;
							}

							TGBeat tgBeat = getBeat(tgMeasure, tgStart);
							TGVoice tgVoice = tgBeat.getVoice(v % tgBeat.countVoices());
							tgVoice.setEmpty(false);
							this.parseMarks(beat, tgBeat, v);
							tgBeat.getStroke().setDirection(this.parseStroke(beat));
							tgBeat.getPickStroke().setDirection(this.parsePickStroke(beat));

							if (beat.getText().length() > 0) {
								TGText text = this.factory.newText();
								text.setValue(beat.getText().trim());
								text.setBeat(tgBeat);
								tgBeat.setText(text);
							}
							if (beat.getChordId() != null) {
								GPXChord gpChord = document.getTracks().get(tgMeasure.getTrack().getNumber() - 1).getChord(beat.getChordId());
								if (gpChord != null) {
									TGChord chord = this.factory.newChord(gpChord.getStringCount());
									if (gpChord.getName() != null) {
										chord.setName(gpChord.getName());
									}
									if (gpChord.getBaseFret() != null) {
										chord.setFirstFret(gpChord.getBaseFret());
									}
									for (int s = 0; s < gpChord.getStringCount(); s++) {
										Integer value = gpChord.getFrets()[s];
										if (value != null) {
											chord.addFretValue(gpChord.getStringCount() - s - 1, value + gpChord.getBaseFret());
										}
									}
									tgBeat.setChord(chord);
								}
							}

							this.parseRhythm(gpRhythm, tgVoice.getDuration());
							if (beat.getNoteIds() != null) {
								int tgVelocity = this.parseDynamic(beat);

								for (int n = 0; n < beat.getNoteIds().length; n++) {
									GPXNote gpNote = this.document.getNote(beat.getNoteIds()[n]);
									if (gpNote != null) {
										this.parseNote(gpNote, tgVoice, tgVelocity, beat, previousBeat,
												previousBeatGraceNotes, previousBeatDuration);
									}
								}
							}

							tgStart += tgVoice.getDuration().getTime();
							previousBeat = beat;
							previousBeatGraceNotes = null;
							previousBeatDuration = tgVoice.getDuration();
						}
					}
				}
			}
		}

		if (tgMeasure.getNumber() == 1) {
			this.fixFirstMeasureStartPositions(tgMeasure);
		}
	}

	private void parseNote(GPXNote gpNote, TGVoice tgVoice, int tgVelocity, GPXBeat gpBeat, GPXBeat gpPreviousBeat,
			List<GPXNote> gpPreviousBeatGraceNotes, TGDuration previousBeatDuration) {
		int tgValue = -1;
		int tgString = -1;

		TGTrack tgTrack = tgVoice.getBeat().getMeasure().getTrack();
		List<Integer> percussionKeys = this.document.getTracks().get(tgTrack.getNumber() - 1).getPercussionKeys();
		if (gpNote.getInstrumentArticulation() >= 0 && !percussionKeys.isEmpty() && gpNote.getFret() >= 0) {
			// string is only a hint: it can be missing on staff, or used by another note
			int index = gpNote.getInstrumentArticulation();
			int key = (index < percussionKeys.size() && percussionKeys.get(index) > 0 ? percussionKeys.get(index) : gpNote.getFret());
			TGString string = getFreeString(tgVoice.getBeat(), tgTrack.stringCount() - gpNote.getString());
			if (string != null && key >= string.getValue()) {
				tgString = string.getNumber();
				tgValue = key - string.getValue();
			}
		} else if (gpNote.getString() >= 0 && gpNote.getFret() >= 0) {
			tgValue = gpNote.getFret();
			tgString = (tgVoice.getBeat().getMeasure().getTrack().stringCount() - gpNote.getString());
		} else {
			int gmValue = -1;
			if (gpNote.getMidiNumber() >= 0) {
				gmValue = gpNote.getMidiNumber();
			} else if (gpNote.getTone() >= 0 && gpNote.getOctave() >= 0) {
				gmValue = (gpNote.getTone() + ((12 * gpNote.getOctave()) - 12));
			} else if (gpNote.getElement() >= 0) {
				for (int i = 0; i < GPXDrumkit.DRUMKITS.length; i++) {
					if (GPXDrumkit.DRUMKITS[i].getElement() == gpNote.getElement()
							&& GPXDrumkit.DRUMKITS[i].getVariation() == gpNote.getVariation()) {
						gmValue = GPXDrumkit.DRUMKITS[i].getMidiValue();
					}
				}
			}

			if (gmValue >= 0) {
				TGString tgStringAlternative = getStringFor(tgVoice.getBeat(), gmValue);
				if (tgStringAlternative != null) {
					tgValue = (gmValue - tgStringAlternative.getValue());
					tgString = tgStringAlternative.getNumber();
				}
			}
		}

		if (tgValue >= 0 && tgString > 0) {
			TGNote tgNote = this.factory.newNote();
			tgNote.setValue(tgValue);
			tgNote.setString(tgString);
			tgNote.setTiedNote(gpNote.isTieDestination());
			tgNote.setVelocity(tgVelocity);
			tgNote.getEffect().setFadeIn(parseFadeIn(gpBeat));
			tgNote.getEffect().setVibrato(gpNote.isVibrato());
			tgNote.getEffect().setLetRing(gpNote.isLetRing());
			tgNote.getEffect().setSlide(gpNote.isSlide());
			tgNote.getEffect().setDeadNote(gpNote.isMutedEnabled());
			tgNote.getEffect().setPalmMute(gpNote.isPalmMutedEnabled());
			tgNote.getEffect().setTapping(gpNote.isTapped());
			tgNote.getEffect().setHammer(gpNote.isHammer());
			tgNote.getEffect().setGhostNote(gpNote.isGhost());
			tgNote.getEffect().setSlapping(gpBeat.isSlapped());
			tgNote.getEffect().setPopping(gpBeat.isPopped());
			tgNote.getEffect().setStaccato((gpNote.getAccent() & GPXSymbols.ACCENT_STACCATO) != 0);
			tgNote.getEffect().setHeavyAccentuatedNote((gpNote.getAccent() & GPXSymbols.ACCENT_HEAVY) != 0);
			tgNote.getEffect().setAccentuatedNote((gpNote.getAccent() & GPXSymbols.ACCENT_NORMAL) != 0);
			tgNote.getEffect().setTrill(parseTrill(gpNote, tgValue));
			tgNote.getEffect().setTremoloPicking(parseTremoloPicking(gpBeat, gpNote));
			tgNote.getEffect().setHarmonic(parseHarmonic(gpNote));
			tgNote.getEffect().setBend(parseBend(gpNote));
			tgNote.getEffect().setTremoloBar(parseTremoloBar(gpBeat));
			tgNote.getEffect()
					.setGrace(parseGraceNotes(gpPreviousBeat, gpPreviousBeatGraceNotes, previousBeatDuration, gpNote));

			this.parseArticulations(gpNote, gpBeat, tgNote);

			tgVoice.addNote(tgNote);
		}
	}

	private TGEffectTrill parseTrill(GPXNote gpNote, int initialFret) {
		TGEffectTrill tr = null;
		if (gpNote.getTrill() > 0) {
			// A trill from string E frets 3 to 4 returns : <Trill>68</Trill> and
			// <XProperties><XProperty
			// id="688062467"><Int>30</Int></XProperty></XProperties>
			// <XProperty id="688062467"> is the duration in divisions.
			// gpNote.getTrill() returns the MIDI note to trill this note with.
			tr = this.factory.newEffectTrill();

			int diffInTrillMidi = gpNote.getTrill() - gpNote.getMidiNumber();
			tr.setFret(initialFret + diffInTrillMidi);

			// Multiply trill duration by 2, as GP uses a value of 480 for quarter notes.
			// While we use a value of 960. TGDuration.QUARTER_TIME.
			TGDuration duration = TGDuration.fromTime(this.factory, gpNote.getTrillDuration() * 2);
			tr.setDuration(duration);
		}
		return tr;
	}

	private TGEffectTremoloPicking parseTremoloPicking(GPXBeat gpBeat, GPXNote gpNote) {
		TGEffectTremoloPicking tp = null;
		if (gpBeat.getTremolo() != null && gpBeat.getTremolo().length == 2) {
			tp = this.factory.newEffectTremoloPicking();
			tp.getDuration().setValue((TGDuration.QUARTER * gpBeat.getTremolo()[1]));
		}
		return tp;
	}

	private TGEffectHarmonic parseHarmonic(GPXNote note) {
		TGEffectHarmonic harmonic = null;
		if (note.getHarmonicType() != null && note.getHarmonicType().length() > 0) {
			harmonic = this.factory.newEffectHarmonic();

			String type = note.getHarmonicType();
			if (type.equalsIgnoreCase("Artificial")) {
				harmonic.setType(TGEffectHarmonic.TYPE_ARTIFICIAL);
			} else if (type.equalsIgnoreCase("Natural")) {
				harmonic.setType(TGEffectHarmonic.TYPE_NATURAL);
			} else if (type.equalsIgnoreCase("Pinch")) {
				harmonic.setType(TGEffectHarmonic.TYPE_PINCH);
			} else if (type.equalsIgnoreCase("Tap")) {
				harmonic.setType(TGEffectHarmonic.TYPE_TAPPED);
			} else if (type.equalsIgnoreCase("Semi")) {
				harmonic.setType(TGEffectHarmonic.TYPE_SEMI);
			} else {
				// Default type.
				harmonic.setType(TGEffectHarmonic.TYPE_NATURAL);
			}

			int hFret = note.getHarmonicFret();

			// midi export does this, but not for natural harmonics
			// key = (orig +
			// TGEffectHarmonic.NATURAL_FREQUENCIES[note.getEffect().getHarmonic().getData()][1]);
			if (hFret >= 0) {
				for (int i = 0; i < TGEffectHarmonic.NATURAL_FREQUENCIES.length; i++) {
					if (hFret == (TGEffectHarmonic.NATURAL_FREQUENCIES[i][0])) {
						harmonic.setData(i);
						break;
					}
				}
			}
		}
		return harmonic;
	}

	private TGEffectBend parseBend(GPXNote note) {
		TGEffectBend bend = null;
		if (note.isBendEnabled() && note.getBendOriginValue() != null && note.getBendDestinationValue() != null) {
			bend = this.factory.newEffectBend();

			// Add the first point
			bend.addPoint(0, parseBendValue(note.getBendOriginValue()));

			if (note.getBendOriginOffset() != null) {
				bend.addPoint(parseBendPosition(note.getBendOriginOffset()), parseBendValue(note.getBendOriginValue()));
			}
			if (note.getBendMiddleValue() != null) {
				Integer defaultMiddleOffset = Integer.valueOf(Math.round(GP_BEND_POSITION / 2));
				if (note.getBendMiddleOffset1() == null || note.getBendMiddleOffset1().intValue() != 12) {
					Integer offset = (note.getBendMiddleOffset1() != null ? note.getBendMiddleOffset1()
							: defaultMiddleOffset);
					bend.addPoint(parseBendPosition(offset), parseBendValue(note.getBendMiddleValue()));
				}
				if (note.getBendMiddleOffset2() == null || note.getBendMiddleOffset2().intValue() != 12) {
					Integer offset = (note.getBendMiddleOffset2() != null ? note.getBendMiddleOffset2()
							: defaultMiddleOffset);
					bend.addPoint(parseBendPosition(offset), parseBendValue(note.getBendMiddleValue()));
				}
			}
			if (note.getBendDestinationOffset() != null
					&& note.getBendDestinationOffset().intValue() < GP_BEND_POSITION) {
				bend.addPoint(parseBendPosition(note.getBendDestinationOffset()),
						parseBendValue(note.getBendDestinationValue()));
			}

			// Add last point
			bend.addPoint(TGEffectBend.MAX_POSITION_LENGTH, parseBendValue(note.getBendDestinationValue()));
		}
		return bend;
	}

	private int parseBendValue(Integer gpValue) {
		return Math.round(gpValue.intValue() * (TGEffectBend.SEMITONE_LENGTH / GP_BEND_SEMITONE));
	}

	private int parseBendPosition(Integer gpOffset) {
		return Math.round(gpOffset.intValue() * (TGEffectBend.MAX_POSITION_LENGTH / GP_BEND_POSITION));
	}

	private TGEffectTremoloBar parseTremoloBar(GPXBeat beat) {
		TGEffectTremoloBar tremoloBar = null;
		if (beat.isWhammyBarEnabled() && beat.getWhammyBarOriginValue() != null
				&& beat.getWhammyBarDestinationValue() != null) {
			tremoloBar = this.factory.newEffectTremoloBar();

			// Add the first point
			tremoloBar.addPoint(0, parseTremoloBarValue(beat.getWhammyBarOriginValue()));

			if (beat.getWhammyBarOriginOffset() != null) {
				tremoloBar.addPoint(parseTremoloBarPosition(beat.getWhammyBarOriginOffset()),
						parseTremoloBarValue(beat.getWhammyBarOriginValue()));
			}
			if (beat.getWhammyBarMiddleValue() != null) {
				boolean hiddenPoint = false;
				if (beat.getWhammyBarDestinationValue().intValue() != 0) {
					if (beat.getWhammyBarMiddleValue().intValue() == Math
							.round(beat.getWhammyBarDestinationValue().intValue() / 2f)) {
						hiddenPoint = false;
					}
				}
				if (!hiddenPoint) {
					Integer defaultMiddleOffset = Integer.valueOf(Math.round(GP_WHAMMY_BAR_POSITION / 2));
					Integer offset1 = (beat.getWhammyBarMiddleOffset1() != null ? beat.getWhammyBarMiddleOffset1()
							: defaultMiddleOffset);
					if (beat.getWhammyBarOriginOffset() == null
							|| offset1.intValue() >= beat.getWhammyBarOriginOffset().intValue()) {
						tremoloBar.addPoint(parseTremoloBarPosition(offset1),
								parseTremoloBarValue(beat.getWhammyBarMiddleValue()));
					}

					Integer offset2 = (beat.getWhammyBarMiddleOffset2() != null ? beat.getWhammyBarMiddleOffset2()
							: defaultMiddleOffset);
					if (beat.getWhammyBarOriginOffset() == null
							|| offset1.intValue() >= beat.getWhammyBarOriginOffset().intValue()
									&& offset2.intValue() > offset1.intValue()) {
						tremoloBar.addPoint(parseTremoloBarPosition(offset2),
								parseTremoloBarValue(beat.getWhammyBarMiddleValue()));
					}
				}
			}
			if (beat.getWhammyBarDestinationOffset() != null
					&& beat.getWhammyBarDestinationOffset().intValue() < GP_WHAMMY_BAR_POSITION) {
				tremoloBar.addPoint(parseTremoloBarPosition(beat.getWhammyBarDestinationOffset()),
						parseTremoloBarValue(beat.getWhammyBarDestinationValue()));
			}

			// Add last point
			tremoloBar.addPoint(TGEffectTremoloBar.MAX_POSITION_LENGTH,
					parseTremoloBarValue(beat.getWhammyBarDestinationValue()));
		}
		return tremoloBar;
	}

	private TGEffectGrace parseGraceNotes(GPXBeat previousBeat, List<GPXNote> previousBeatGraceNotes,
			TGDuration previousBeatDuration, GPXNote currentBeatNote) {
		TGEffectGrace graceEffect = null;

		if (previousBeat == null || previousBeatDuration == null) {
			return graceEffect;
		}

		String graceNoteType = previousBeat.getGraceNotes();
		if (graceNoteType != null) {
			GPXNote previousBeatGraceNote = null;
			for (int i = 0; i < previousBeatGraceNotes.size(); i++) {
				if (previousBeatGraceNotes.get(i).getString() == currentBeatNote.getString()) {
					previousBeatGraceNote = previousBeatGraceNotes.get(i);
					break;
				}
			}

			if (previousBeatGraceNote == null) {
				return graceEffect;
			}

			graceEffect = this.factory.newEffectGrace();

			if (graceNoteType.equals("OnBeat")) {
				graceEffect.setOnBeat(true);
			} else if (graceNoteType.equals("BeforeBeat")) {
				graceEffect.setOnBeat(false);
			}

			switch (previousBeatDuration.getValue()) {
			case TGDuration.SIXTEENTH:
				graceEffect.setDuration(TGEffectGrace.DURATION_SIXTEENTH);
				break;
			case TGDuration.THIRTY_SECOND:
				graceEffect.setDuration(TGEffectGrace.DURATION_THIRTY_SECOND);
				break;
			case TGDuration.SIXTY_FOURTH:
			default:
				graceEffect.setDuration(TGEffectGrace.DURATION_SIXTY_FOURTH);
				break;
			}

			int graceTransition = TGEffectGrace.TRANSITION_NONE;
			if (previousBeatGraceNote.isBendEnabled()) {
				graceTransition = TGEffectGrace.TRANSITION_BEND;
			} else if (previousBeatGraceNote.isSlide()) {
				graceTransition = TGEffectGrace.TRANSITION_SLIDE;
			} else if (previousBeatGraceNote.isHammer()) {
				graceTransition = TGEffectGrace.TRANSITION_HAMMER;
			}
			graceEffect.setTransition(graceTransition);

			graceEffect.setDead(previousBeatGraceNote.isMutedEnabled());
			graceEffect.setDynamic(parseDynamic(previousBeat));
			graceEffect.setFret(previousBeatGraceNote.getFret());
		}

		return graceEffect;
	}

	private int parseTremoloBarValue(Integer gpValue) {
		int value = Math.round(gpValue.intValue() * (1f / GP_WHAMMY_BAR_SEMITONE));
		if (value > TGEffectTremoloBar.MAX_VALUE_LENGTH) {
			value = TGEffectTremoloBar.MAX_VALUE_LENGTH;
		}
		if (value < (TGEffectTremoloBar.MAX_VALUE_LENGTH * -1)) {
			value = (TGEffectTremoloBar.MAX_VALUE_LENGTH * -1);
		}
		return value;
	}

	private int parseTremoloBarPosition(Integer gpOffset) {
		return Math.round(gpOffset.intValue() * (TGEffectTremoloBar.MAX_POSITION_LENGTH / GP_WHAMMY_BAR_POSITION));
	}

	private boolean parseFadeIn(GPXBeat beat) {
		if (beat.getFadding() != null) {
			if (beat.getFadding().equals("FadeIn")) {
				return true;
			}
		}
		return false;
	}

	private void parseRhythm(GPXRhythm gpRhythm, TGDuration tgDuration) {
		tgDuration.setDotted(gpRhythm.getAugmentationDotCount() == 1);
		tgDuration.setDoubleDotted(gpRhythm.getAugmentationDotCount() == 2);
		tgDuration.getDivision().setTimes(gpRhythm.getPrimaryTupletDen());
		tgDuration.getDivision().setEnters(gpRhythm.getPrimaryTupletNum());
		tgDuration.getNestedDivision().copyFrom(TGDivisionType.NORMAL);
		tgDuration.setNestedDivision(gpRhythm.getSecondaryTupletNum(), gpRhythm.getSecondaryTupletDen());
		if (gpRhythm.getNoteValue().equals("Whole")) {
			tgDuration.setValue(TGDuration.WHOLE);
		} else if (gpRhythm.getNoteValue().equals("Half")) {
			tgDuration.setValue(TGDuration.HALF);
		} else if (gpRhythm.getNoteValue().equals("Quarter")) {
			tgDuration.setValue(TGDuration.QUARTER);
		} else if (gpRhythm.getNoteValue().equals("Eighth")) {
			tgDuration.setValue(TGDuration.EIGHTH);
		} else if (gpRhythm.getNoteValue().equals("16th")) {
			tgDuration.setValue(TGDuration.SIXTEENTH);
		} else if (gpRhythm.getNoteValue().equals("32nd")) {
			tgDuration.setValue(TGDuration.THIRTY_SECOND);
		} else if (gpRhythm.getNoteValue().equals("64th")) {
			tgDuration.setValue(TGDuration.SIXTY_FOURTH);
		}
	}

	private int parseStroke(GPXBeat beat) {
		int tgStroke = TGStroke.STROKE_NONE;
		String stroke = beat.getBrush();
		if (stroke.equals("Down")) {
			tgStroke = TGStroke.STROKE_DOWN;
		} else if (stroke.equals("Up")) {
			tgStroke = TGStroke.STROKE_UP;
		}
		return tgStroke;
	}

	private int parsePickStroke(GPXBeat beat) {
		int tgPickStroke = TGPickStroke.PICK_STROKE_NONE;
		String pickStroke = beat.getPickStroke();
		if (pickStroke.equals("Down")) {
			tgPickStroke = TGPickStroke.PICK_STROKE_DOWN;
		} else if (pickStroke.equals("Up")) {
			tgPickStroke = TGPickStroke.PICK_STROKE_UP;
		}
		return tgPickStroke;
	}

	private int parseDynamic(GPXBeat beat) {
		int tgVelocity = TGVelocities.DEFAULT;
		if (beat.getDynamic() != null) {
			if (beat.getDynamic().equals("PPP")) {
				tgVelocity = TGVelocities.PIANO_PIANISSIMO;
			} else if (beat.getDynamic().equals("PP")) {
				tgVelocity = TGVelocities.PIANISSIMO;
			} else if (beat.getDynamic().equals("P")) {
				tgVelocity = TGVelocities.PIANO;
			} else if (beat.getDynamic().equals("MP")) {
				tgVelocity = TGVelocities.MEZZO_PIANO;
			} else if (beat.getDynamic().equals("MF")) {
				tgVelocity = TGVelocities.MEZZO_FORTE;
			} else if (beat.getDynamic().equals("F")) {
				tgVelocity = TGVelocities.FORTE;
			} else if (beat.getDynamic().equals("FF")) {
				tgVelocity = TGVelocities.FORTISSIMO;
			} else if (beat.getDynamic().equals("FFF")) {
				tgVelocity = TGVelocities.FORTE_FORTISSIMO;
			}
		}
		return tgVelocity;
	}

	private int parseTripletFeel(GPXMasterBar gpMasterBar) {
		if (gpMasterBar.getTripletFeel() != null) {
			if (gpMasterBar.getTripletFeel().equals("Triplet8th")) {
				return TGMeasureHeader.TRIPLET_FEEL_EIGHTH;
			}
			if (gpMasterBar.getTripletFeel().equals("Triplet16th")) {
				return TGMeasureHeader.TRIPLET_FEEL_SIXTEENTH;
			}
		}
		return TGMeasureHeader.TRIPLET_FEEL_NONE;
	}

	private TGBeat getBeat(TGMeasure measure, long start) {
		int count = measure.countBeats();
		for (int i = 0; i < count; i++) {
			TGBeat beat = measure.getBeat(i);
			if (beat.getStart() == start) {
				return beat;
			}
		}
		TGBeat beat = this.factory.newBeat();
		beat.setStart(start);
		measure.addBeat(beat);
		return beat;
	}

	private TGString getFreeString(TGBeat tgBeat, int preferredString) {
		TGString free = null;
		for (TGString string : tgBeat.getMeasure().getTrack().getStrings()) {
			boolean used = false;
			for (int v = 0; v < tgBeat.countVoices(); v++) {
				for (TGNote note : tgBeat.getVoice(v).getNotes()) {
					used |= (note.getString() == string.getNumber());
				}
			}
			if (!used && (free == null || string.getNumber() == preferredString)) {
				free = string;
			}
		}
		return free;
	}

	private TGString getStringFor(TGBeat tgBeat, int value) {
		List<TGString> strings = tgBeat.getMeasure().getTrack().getStrings();
		for (int i = 0; i < strings.size(); i++) {
			TGString string = strings.get(i);
			if (value >= string.getValue()) {
				boolean emptyString = true;

				for (int v = 0; v < tgBeat.countVoices(); v++) {
					TGVoice voice = tgBeat.getVoice(v);
					Iterator<TGNote> it = voice.getNotes().iterator();
					while (it.hasNext()) {
						TGNote note = it.next();
						if (note.getString() == string.getNumber()) {
							emptyString = false;
							break;
						}
					}
				}
				if (emptyString) {
					return string;
				}
			}
		}
		return null;
	}

	private void fixFirstMeasureStartPositions(TGMeasure tgMeasure) {
		if (tgMeasure.getNumber() == 1) {
			long measureEnd = (tgMeasure.getStart() + tgMeasure.getLength());
			long maximumNoteEnd = 0;
			for (int b = 0; b < tgMeasure.countBeats(); b++) {
				TGBeat tgBeat = tgMeasure.getBeat(b);
				for (int v = 0; v < tgBeat.countVoices(); v++) {
					TGVoice tgVoice = tgBeat.getVoice(v);
					if (!tgVoice.isEmpty()) {
						maximumNoteEnd = Math.max(maximumNoteEnd,
								(tgBeat.getStart() + tgVoice.getDuration().getTime()));
					}
				}
			}
			if (maximumNoteEnd < measureEnd) {
				long movement = (measureEnd - maximumNoteEnd);
				for (int b = 0; b < tgMeasure.countBeats(); b++) {
					TGBeat tgBeat = tgMeasure.getBeat(b);
					tgBeat.setStart(tgBeat.getStart() + movement);
				}
			}
		}
	}
}
