package app.tuxguitar.player.base;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.tuxguitar.SongBuilder;
import app.tuxguitar.player.impl.sequencer.MidiEvent;
import app.tuxguitar.song.models.TGArticulation;
import app.tuxguitar.song.models.TGColor;
import app.tuxguitar.song.models.TGNote;
import app.tuxguitar.song.models.TGNoteEffect;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.song.models.effects.TGEffectGrace;

public class TestNoteEffects {

	/** length of the first played note */
	private static long length(SongBuilder builder) {
		long start = -1;
		int key = 0;
		for (MidiEvent event : builder.play()) {
			if (event.getType() == MidiEvent.MIDI_EVENT_NOTEON && start < 0) {
				start = event.getTick();
				key = event.getData()[1];
			}
		}
		for (MidiEvent event : builder.play()) {
			if (event.getType() == MidiEvent.MIDI_EVENT_NOTEOFF && event.getData()[1] == key) {
				return event.getTick() - start;
			}
		}
		return -1;
	}

	@Test
	public void palmMuteLevels() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 0, 1, 2, 3);
		TGNoteEffect effect = builder.note(1, 1).getEffect();
		long normal = length(builder);
		effect.setPalmMute(true);
		long hard = length(builder);
		effect.setArticulation(TGArticulation.PALM_MUTE_MEDIUM, true);
		long medium = length(builder);
		effect.setArticulation(TGArticulation.PALM_MUTE_LIGHT, true);
		long light = length(builder);
		assertTrue(hard < medium && medium < light && light < normal, hard + " " + medium + " " + light + " " + normal);
		assertFalse(effect.hasArticulation(TGArticulation.PALM_MUTE_MEDIUM));
		effect.setPalmMute(false);
		assertTrue(effect.getArticulations().isEmpty());
		effect.setArticulation(TGArticulation.PALM_MUTE_LIGHT, true);
		assertTrue(effect.isPalmMute());
	}

	@Test
	public void palmMuteAndStaccato() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 0, 1, 2, 3);
		TGNoteEffect effect = builder.note(1, 1).getEffect();
		builder.getSong().getMeasureHeader(0).getTempo().setQuarterValue(240);	// at this speed, staccato is shorter
		effect.setArticulation(TGArticulation.PALM_MUTE_LIGHT, true);
		long muted = length(builder);
		effect.setStaccato(true);
		assertTrue(effect.isPalmMute() && effect.isStaccato());
		assertTrue(length(builder) < muted);
		effect.setLetRing(true);
		assertFalse(effect.isPalmMute() || effect.isStaccato());
	}

	@Test
	public void legatoSlideIsNotPlayedAgain() {
		SongBuilder builder = new SongBuilder(2).quarters(1, 0, 1, 2, 5).quarters(2, 7, 9, 2, 3);
		builder.note(1, 4).getEffect().setSlide(true);
		assertEquals(Arrays.asList(64, 65, 66, 69, 71, 73, 66, 67), builder.playedPitches());
		// across the bar line, two in a row
		builder.note(1, 4).getEffect().setArticulation(TGArticulation.LEGATO_SLIDE, true);
		builder.note(2, 1).getEffect().setArticulation(TGArticulation.LEGATO_SLIDE, true);
		assertEquals(Arrays.asList(64, 65, 66, 69, 66, 67), builder.playedPitches());
		long end = 0;
		int highest = 0;
		int last = 0;
		for (MidiEvent event : builder.play()) {
			if (event.getType() == MidiEvent.MIDI_EVENT_NOTEOFF && event.getData()[1] == 69) end = event.getTick();
			if (event.getType() == MidiEvent.MIDI_EVENT_PITCH_BEND) {
				highest = Math.max(highest, event.getData()[1]);
				last = event.getData()[1];
			}
		}
		assertTrue(end >= SongBuilder.tick(2, 3) - 1 && end <= SongBuilder.tick(2, 3), "end " + end);
		assertEquals(64 + Math.round(4 * 5.5f), highest);
		assertEquals(64, last);
		// second note is too far to be reached with a bend: played again. Third one is close enough to the second one
		builder.note(2, 1).setValue(19);
		assertEquals(Arrays.asList(64, 65, 66, 69, 83, 66, 67), builder.playedPitches());
		builder.note(1, 4).getEffect().setSlide(false);
		assertTrue(builder.note(1, 4).getEffect().getArticulations().isEmpty());
	}

	@Test
	public void fadeLength() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 0, 1, 2, 3);
		TGNoteEffect effect = builder.note(1, 2).getEffect();
		effect.setFadeIn(true);
		effect.setFadeLength(50);
		int flags = MidiSequenceParser.DEFAULT_PLAY_FLAGS;
		List<String> events = builder.controlChanges(MidiControllers.EXPRESSION, flags);
		assertEquals((SongBuilder.tick(1, 2) + SongBuilder.QUARTER / 2) + ":127", events.get(events.size() - 1));
		effect.setFadeIn(false);
		effect.setArticulation(TGArticulation.FADE_OUT, true);
		effect.setFadeLength(25);
		long first = Long.MAX_VALUE;
		for (String event : builder.controlChanges(MidiControllers.EXPRESSION, flags)) {
			String[] parts = event.split(":");
			if (Integer.parseInt(parts[1]) < 127) first = Math.min(first, Long.parseLong(parts[0]));
		}
		assertTrue(first >= SongBuilder.tick(1, 2) + SongBuilder.QUARTER * 3 / 4, "fade starts at " + first);
	}

	@Test
	public void graceNoteOnOtherString() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 0, 1, 2, 3);
		TGEffectGrace grace = builder.getManager().getFactory().newEffectGrace();
		grace.setFret(3);
		builder.note(1, 2).getEffect().setGrace(grace);
		assertEquals(Arrays.asList(64, 67, 65, 66, 67), builder.playedPitches());
		grace.setString(2);	// B3
		assertEquals(Arrays.asList(64, 62, 65, 66, 67), builder.playedPitches());
	}

	@Test
	public void savedInFile() {
		SongBuilder builder = new SongBuilder(1).quarters(1, 0, 1, 2, 3);
		TGNote note = builder.note(1, 2);
		TGEffectGrace grace = builder.getManager().getFactory().newEffectGrace();
		grace.setString(3);
		note.getEffect().setGrace(grace);
		note.getEffect().setFadeIn(true);
		note.getEffect().setFadeLength(25);
		note.getEffect().setPalmMute(true);
		note.getEffect().setStaccato(true);
		note.setColor(TGColor.newColor(1, 2, 3));
		builder.beat(1, 2).setBackgroundColor(TGColor.newColor(4, 5, 6));
		builder.note(1, 3).getEffect().setArticulation(TGArticulation.LEGATO_SLIDE, true);
		builder.note(1, 4).getEffect().setArticulation(TGArticulation.PALM_MUTE_LIGHT, true);
		TGSong song = SongBuilder.saveAndLoad(builder.getSong().clone(builder.getManager().getFactory()));
		TGNote read = song.getTrack(0).getMeasure(0).getBeat(1).getVoice(0).getNote(0);
		assertEquals(3, read.getEffect().getGrace().getString());
		assertEquals(25, read.getEffect().getFadeLength());
		assertTrue(read.getEffect().isPalmMute() && read.getEffect().isStaccato());
		assertTrue(read.getColor().isEqual(TGColor.newColor(1, 2, 3)));
		assertTrue(read.getVoice().getBeat().getBackgroundColor().isEqual(TGColor.newColor(4, 5, 6)));
		TGNote slide = song.getTrack(0).getMeasure(0).getBeat(2).getVoice(0).getNote(0);
		assertTrue(slide.getEffect().isSlide() && slide.getEffect().hasArticulation(TGArticulation.LEGATO_SLIDE));
		assertNull(slide.getColor());
		assertNull(slide.getVoice().getBeat().getBackgroundColor());
		TGNote light = song.getTrack(0).getMeasure(0).getBeat(3).getVoice(0).getNote(0);
		assertTrue(light.getEffect().isPalmMute() && light.getEffect().hasArticulation(TGArticulation.PALM_MUTE_LIGHT));
	}
}
