// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.io.synth;

import java.io.ByteArrayInputStream;
import java.io.OutputStream;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

import app.tuxguitar.io.base.TGFileFormat;
import app.tuxguitar.io.base.TGFileFormatException;
import app.tuxguitar.io.base.TGSongWriter;
import app.tuxguitar.io.base.TGSongWriterHandle;
import app.tuxguitar.midi.synth.TGAudioBuffer;
import app.tuxguitar.midi.synth.TGAudioLine;
import app.tuxguitar.util.TGContext;

public class TGSynthSongWriter implements TGSongWriter {

	public static final TGFileFormat FILE_FORMAT = new TGSynthAudioFormat();

	private TGContext context;

	public TGSynthSongWriter(TGContext context) {
		this.context = context;
	}

	public TGFileFormat getFileFormat() {
		return FILE_FORMAT;
	}

	public void write(TGSongWriterHandle handle) throws TGFileFormatException {
		try{
			TGSynthAudioSettings settings = handle.getContext().getAttribute(TGSynthAudioSettings.class.getName());
			if( settings == null ) {
				settings = new TGSynthAudioSettings();
			}

			TGSynthRenderer renderer = new TGSynthRenderer(this.context, handle.getSong(), settings);
			renderer.render();
			if (renderer.getAudio() != null) {
				OutputStream out = handle.getOutputStream();
				ByteArrayInputStream byteBuffer = new ByteArrayInputStream(renderer.getAudio());
				AudioInputStream sourceStream = new AudioInputStream(byteBuffer, TGAudioLine.AUDIO_FORMAT, renderer.getAudio().length / TGAudioBuffer.CHANNELS);
				AudioInputStream targetStream = AudioSystem.getAudioInputStream(settings.getFormat(), sourceStream);
				AudioSystem.write(targetStream, settings.getType(), out);
			}
		} catch(Throwable throwable) {
			throw new TGFileFormatException(throwable);
		}
	}
}
