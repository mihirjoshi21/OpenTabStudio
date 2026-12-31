package app.tuxguitar.io.video;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** MP4 file with a video track (H.264) and an audio track (AAC) */
class MP4Writer {

	private static final int TIME_SCALE = 1000;
	private static final int[] MATRIX = {0x10000, 0, 0, 0, 0x10000, 0, 0, 0, 0x40000000};

	private final H264Encoder encoder;
	private final int framesPerSecond;
	private final List<byte[]> pictures = new ArrayList<byte[]>();
	private final List<Integer> keyFrames = new ArrayList<Integer>();	// from 1
	private List<byte[]> sounds = new ArrayList<byte[]>();
	private long audioLength;	// samples

	MP4Writer(H264Encoder encoder, int framesPerSecond) {
		this.encoder = encoder;
		this.framesPerSecond = framesPerSecond;
	}

	void addPicture(byte[] unit, boolean keyFrame) {
		this.pictures.add(unit);
		if (keyFrame) {
			this.keyFrames.add(this.pictures.size());
		}
	}

	void setAudio(List<byte[]> frames, long length) {
		this.sounds = frames;
		this.audioLength = length;
	}

	private interface Content {
		void write(DataOutputStream out) throws IOException;
	}

	private static void box(DataOutputStream out, String type, Content content) throws IOException {
		ByteArrayOutputStream buffer = new ByteArrayOutputStream();
		content.write(new DataOutputStream(buffer));
		out.writeInt(8 + buffer.size());
		out.write(type.getBytes(StandardCharsets.US_ASCII));
		buffer.writeTo(out);
	}

	/** with version and flags */
	private static void fullBox(DataOutputStream out, String type, int flags, Content content) throws IOException {
		box(out, type, data -> {
			data.writeInt(flags);
			content.write(data);
		});
	}

	/** about 1 second of video, then 1 second of audio... */
	private static class Chunk {
		private final int first;
		private final int count;
		private long offset;

		private Chunk(int first, int count) {
			this.first = first;
			this.count = count;
		}
	}

	private static List<Chunk> getChunks(int samples, int size) {
		List<Chunk> chunks = new ArrayList<Chunk>();
		for (int i = 0; i < samples; i += size) {
			chunks.add(new Chunk(i, Math.min(size, samples - i)));
		}
		return chunks;
	}

	void write(OutputStream stream) throws IOException {
		List<Chunk> video = getChunks(this.pictures.size(), this.framesPerSecond);
		List<Chunk> audio = getChunks(this.sounds.size(), AACEncoder.SAMPLE_RATE / AACEncoder.FRAME);
		// size of the header does not depend on offsets: it is written first, then a second time with the right ones
		long offset = this.getHeader(video, audio).length + 8;
		long start = offset;
		for (int i = 0; i < Math.max(video.size(), audio.size()); i++) {
			if (i < video.size()) {
				video.get(i).offset = offset;
				for (int p = video.get(i).first; p < video.get(i).first + video.get(i).count; p++) {
					offset += 4 + this.pictures.get(p).length;
				}
			}
			if (i < audio.size()) {
				audio.get(i).offset = offset;
				for (int p = audio.get(i).first; p < audio.get(i).first + audio.get(i).count; p++) {
					offset += this.sounds.get(p).length;
				}
			}
		}
		if (offset > Integer.MAX_VALUE) {
			throw new IOException("video is too long");
		}
		DataOutputStream out = new DataOutputStream(stream);
		out.write(this.getHeader(video, audio));
		out.writeInt((int) (offset - start) + 8);
		out.writeBytes("mdat");
		for (int i = 0; i < Math.max(video.size(), audio.size()); i++) {
			for (int p = 0; i < video.size() && p < video.get(i).count; p++) {
				byte[] picture = this.pictures.get(video.get(i).first + p);
				out.writeInt(picture.length);
				out.write(picture);
			}
			for (int p = 0; i < audio.size() && p < audio.get(i).count; p++) {
				out.write(this.sounds.get(audio.get(i).first + p));
			}
		}
		out.flush();
	}

	private byte[] getHeader(List<Chunk> video, List<Chunk> audio) throws IOException {
		ByteArrayOutputStream buffer = new ByteArrayOutputStream();
		DataOutputStream header = new DataOutputStream(buffer);
		int videoDuration = (int) ((long) this.pictures.size() * TIME_SCALE / this.framesPerSecond);
		int audioDuration = (int) (this.audioLength * TIME_SCALE / AACEncoder.SAMPLE_RATE);
		box(header, "ftyp", out -> {
			out.writeBytes("isom");
			out.writeInt(0x200);
			out.writeBytes("isomiso2avc1mp41");
		});
		box(header, "moov", moov -> {
			fullBox(moov, "mvhd", 0, out -> {
				out.writeLong(0);
				out.writeInt(TIME_SCALE);
				out.writeInt(Math.max(videoDuration, audioDuration));
				out.writeInt(0x10000);
				out.writeShort(0x100);
				out.write(new byte[10]);
				for (int value : MATRIX) {
					out.writeInt(value);
				}
				out.write(new byte[24]);
				out.writeInt(3);
			});
			box(moov, "trak", trak -> {
				writeTrackHeader(trak, 1, videoDuration, 0, this.encoder.getWidth(), this.encoder.getHeight());
				box(trak, "mdia", mdia -> {
					writeMediaHeader(mdia, this.framesPerSecond, this.pictures.size(), "vide", "Video");
					box(mdia, "minf", minf -> {
						fullBox(minf, "vmhd", 1, out -> out.write(new byte[8]));
						writeDataReference(minf);
						box(minf, "stbl", stbl -> {
							this.writeVideoDescription(stbl);
							writeTable(stbl, video, this.pictures, 4, 1);
							fullBox(stbl, "stss", 0, out -> {
								out.writeInt(this.keyFrames.size());
								for (int number : this.keyFrames) {
									out.writeInt(number);
								}
							});
						});
					});
				});
			});
			if (!this.sounds.isEmpty()) {
				box(moov, "trak", trak -> {
					writeTrackHeader(trak, 2, audioDuration, 0x100, 0, 0);
					// decoder gives silence before the first sample
					box(trak, "edts", edts -> fullBox(edts, "elst", 0, out -> {
						out.writeInt(1);
						out.writeInt(audioDuration);
						out.writeInt(AACEncoder.DELAY);
						out.writeInt(0x10000);
					}));
					box(trak, "mdia", mdia -> {
						writeMediaHeader(mdia, AACEncoder.SAMPLE_RATE, this.sounds.size() * AACEncoder.FRAME, "soun", "Audio");
						box(mdia, "minf", minf -> {
							fullBox(minf, "smhd", 0, out -> out.writeInt(0));
							writeDataReference(minf);
							box(minf, "stbl", stbl -> {
								this.writeAudioDescription(stbl);
								writeTable(stbl, audio, this.sounds, 0, AACEncoder.FRAME);
								// a frame needs the previous one: players know that the delay is already written in the edit list
								fullBox(stbl, "sgpd", 1 << 24, out -> {
									out.writeBytes("roll");
									out.writeInt(2);
									out.writeInt(1);
									out.writeShort(-1);
								});
								fullBox(stbl, "sbgp", 0, out -> {
									out.writeBytes("roll");
									out.writeInt(1);
									out.writeInt(this.sounds.size());
									out.writeInt(1);
								});
							});
						});
					});
				});
			}
		});
		return buffer.toByteArray();
	}

	private static void writeTrackHeader(DataOutputStream trak, int id, int duration, int volume, int width, int height) throws IOException {
		fullBox(trak, "tkhd", 3, out -> {
			out.writeLong(0);
			out.writeInt(id);
			out.writeInt(0);
			out.writeInt(duration);
			out.writeLong(0);
			out.writeInt(0);
			out.writeShort(volume);
			out.writeShort(0);
			for (int value : MATRIX) {
				out.writeInt(value);
			}
			out.writeInt(width << 16);
			out.writeInt(height << 16);
		});
	}

	private static void writeMediaHeader(DataOutputStream mdia, int timeScale, int duration, String type, String name) throws IOException {
		fullBox(mdia, "mdhd", 0, out -> {
			out.writeLong(0);
			out.writeInt(timeScale);
			out.writeInt(duration);
			out.writeShort(0x55C4);		// no language
			out.writeShort(0);
		});
		fullBox(mdia, "hdlr", 0, out -> {
			out.writeInt(0);
			out.writeBytes(type);
			out.write(new byte[12]);
			out.writeBytes(name);
			out.writeByte(0);
		});
	}

	private static void writeDataReference(DataOutputStream minf) throws IOException {
		box(minf, "dinf", dinf -> fullBox(dinf, "dref", 0, dref -> {
			dref.writeInt(1);
			fullBox(dref, "url ", 1, out -> { });
		}));
	}

	private void writeVideoDescription(DataOutputStream stbl) throws IOException {
		byte[] sequence = this.encoder.getSequenceParameters();
		byte[] picture = this.encoder.getPictureParameters();
		fullBox(stbl, "stsd", 0, stsd -> {
			stsd.writeInt(1);
			box(stsd, "avc1", out -> {
				out.write(new byte[6]);
				out.writeShort(1);
				out.write(new byte[16]);
				out.writeShort(this.encoder.getWidth());
				out.writeShort(this.encoder.getHeight());
				out.writeInt(72 << 16);
				out.writeInt(72 << 16);
				out.writeInt(0);
				out.writeShort(1);
				out.write(new byte[32]);
				out.writeShort(24);
				out.writeShort(-1);
				box(out, "avcC", avcc -> {
					avcc.writeByte(1);
					avcc.write(sequence, 1, 3);
					avcc.writeByte(0xFF);		// length of units has 4 bytes
					avcc.writeByte(0xE1);
					avcc.writeShort(sequence.length);
					avcc.write(sequence);
					avcc.writeByte(1);
					avcc.writeShort(picture.length);
					avcc.write(picture);
				});
			});
		});
	}

	private void writeAudioDescription(DataOutputStream stbl) throws IOException {
		long total = 0;
		int highest = 0;
		for (byte[] frame : this.sounds) {
			total += frame.length;
			highest = Math.max(highest, frame.length);
		}
		int average = (int) (total * 8 * AACEncoder.SAMPLE_RATE / ((long) this.sounds.size() * AACEncoder.FRAME));
		int maximum = (int) ((long) highest * 8 * AACEncoder.SAMPLE_RATE / AACEncoder.FRAME);
		int buffer = highest;
		fullBox(stbl, "stsd", 0, stsd -> {
			stsd.writeInt(1);
			box(stsd, "mp4a", out -> {
				out.write(new byte[6]);
				out.writeShort(1);
				out.writeLong(0);
				out.writeShort(2);
				out.writeShort(16);
				out.writeInt(0);
				out.writeInt(AACEncoder.SAMPLE_RATE << 16);
				fullBox(out, "esds", 0, esds -> {
					byte[] configuration = AACEncoder.getConfiguration();
					esds.writeByte(3);
					esds.writeByte(3 + 2 + 13 + 2 + configuration.length + 3);
					esds.writeShort(0);
					esds.writeByte(0);
					esds.writeByte(4);
					esds.writeByte(13 + 2 + configuration.length);
					esds.writeByte(0x40);
					esds.writeByte(0x15);
					esds.writeByte(buffer >> 16);
					esds.writeShort(buffer);
					esds.writeInt(maximum);
					esds.writeInt(average);
					esds.writeByte(5);
					esds.writeByte(configuration.length);
					esds.write(configuration);
					esds.writeByte(6);
					esds.writeByte(1);
					esds.writeByte(2);
				});
			});
		});
	}

	/** durations, sizes and positions */
	private static void writeTable(DataOutputStream stbl, List<Chunk> chunks, List<byte[]> samples, int prefix, int duration) throws IOException {
		fullBox(stbl, "stts", 0, out -> {
			out.writeInt(1);
			out.writeInt(samples.size());
			out.writeInt(duration);
		});
		fullBox(stbl, "stsc", 0, out -> {
			int last = chunks.size() - 1;
			boolean different = (last > 0 && chunks.get(last).count != chunks.get(0).count);
			out.writeInt(different ? 2 : 1);
			out.writeInt(1);
			out.writeInt(chunks.get(0).count);
			out.writeInt(1);
			if (different) {
				out.writeInt(last + 1);
				out.writeInt(chunks.get(last).count);
				out.writeInt(1);
			}
		});
		fullBox(stbl, "stsz", 0, out -> {
			out.writeInt(0);
			out.writeInt(samples.size());
			for (byte[] sample : samples) {
				out.writeInt(prefix + sample.length);
			}
		});
		fullBox(stbl, "stco", 0, out -> {
			out.writeInt(chunks.size());
			for (Chunk chunk : chunks) {
				out.writeInt((int) chunk.offset);
			}
		});
	}
}
