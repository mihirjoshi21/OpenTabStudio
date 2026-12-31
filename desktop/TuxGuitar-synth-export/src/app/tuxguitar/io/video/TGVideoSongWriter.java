package app.tuxguitar.io.video;

import java.util.List;
import java.util.TreeMap;

import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.base.TGSongWriter;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.io.synth.TGSynthAudioSettings;
import app.tuxguitar.io.synth.TGSynthRenderer;
import app.tuxguitar.midi.synth.TGAudioLine;
import app.tuxguitar.song.models.TGBeat;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.util.TGContext;

/** Video of the score, with the sound of the song */
public class TGVideoSongWriter implements TGSongWriter {

	public static final TGFileFormat FILE_FORMAT = new TGFileFormat("MP4 Video", "video/mp4", new String[] {"mp4"});

	private static final int FRAMES_PER_SECOND = 30;
	private static final int KEY_FRAME_INTERVAL = 20 * FRAMES_PER_SECOND;

	private TGContext context;

	public TGVideoSongWriter(TGContext context) {
		this.context = context;
	}

	public TGFileFormat getFileFormat() {
		return FILE_FORMAT;
	}

	public void write(TGSongWriterHandle handle) throws TGFileFormatException {
		TGVideoRenderer renderer = null;
		try {
			TGVideoSettings settings = handle.getContext().getAttribute(TGVideoSettings.class.getName());
			if (settings == null) {
				settings = new TGVideoSettings();
				settings.load(handle.getContext());
			}
			TGSong song = handle.getSong();
			renderer = new TGVideoRenderer(song, settings);

			TGSynthAudioSettings audioSettings = new TGSynthAudioSettings();
			audioSettings.setMetronome(settings.isMetronome());
			audioSettings.setCountIn(settings.isCountIn());
			TGSynthRenderer sound = new TGSynthRenderer(this.context, song, audioSettings);
			sound.render();
			if (sound.getAudio() == null) {
				throw new TGFileFormatException("nothing to play in this song");
			}
			short[] samples = AACEncoder.toSamples(sound.getAudio(), TGAudioLine.AUDIO_FORMAT.isBigEndian());

			H264Encoder encoder = new H264Encoder(settings.getWidth(), settings.getHeight());
			MP4Writer file = new MP4Writer(encoder, FRAMES_PER_SECOND);
			file.setAudio(new AACEncoder().encode(samples), samples.length / 2);
			this.addPictures(file, encoder, renderer, getSteps(song, sound), sound.getTicks(), samples.length / 2);
			file.write(handle.getOutputStream());
			handle.getOutputStream().close();
		} catch (TGFileFormatException e) {
			throw e;
		} catch (Throwable throwable) {
			throw new TGFileFormatException(throwable);
		} finally {
			if (renderer != null) {
				renderer.dispose();
			}
		}
	}

	private void addPictures(MP4Writer file, H264Encoder encoder, TGVideoRenderer renderer, TreeMap<Long, long[]> steps, List<Long> ticks, int length) {
		int count = (int) Math.ceil((double) length * FRAMES_PER_SECOND / AACEncoder.SAMPLE_RATE);
		int keyFrame = 0;
		long[] displayed = null;
		for (int i = 0; i < count; i++) {
			int buffer = (int) Math.min(ticks.size() - 1, (long) i * AACEncoder.SAMPLE_RATE / FRAMES_PER_SECOND * ticks.size() / length);
			long[] step = (steps.floorEntry(ticks.get(buffer)) == null ? new long[] {-1, 0} : steps.floorEntry(ticks.get(buffer)).getValue());
			boolean isKeyFrame = (i == 0 || i - keyFrame >= KEY_FRAME_INTERVAL);
			boolean changed = (displayed == null || displayed[0] != step[0] || displayed[1] != step[1]);
			keyFrame = (isKeyFrame ? i : keyFrame);
			file.addPicture(encoder.encode(changed ? renderer.paint((int) step[0], step[1]) : null, isKeyFrame), isKeyFrame);
			displayed = step;
		}
	}

	/** @return index of measure and tick of the song, by tick of the sequence: all beats, with repeats */
	static TreeMap<Long, long[]> getSteps(TGSong song, TGSynthRenderer sound) {
		TreeMap<Long, long[]> steps = new TreeMap<Long, long[]>();
		for (long[] played : sound.getParser().getPlayedMeasures()) {
			int index = (int) played[0];
			long start = song.getMeasureHeader(index).getStart();
			steps.put(sound.getParser().getTick(played[1]), new long[] {index, start});
			for (int t = 0; t < song.countTracks(); t++) {
				for (TGBeat beat : song.getTrack(t).getMeasure(index).getBeats()) {
					steps.put(sound.getParser().getTick(beat.getStart() - start + played[1]), new long[] {index, beat.getStart()});
				}
			}
		}
		return steps;
	}
}
