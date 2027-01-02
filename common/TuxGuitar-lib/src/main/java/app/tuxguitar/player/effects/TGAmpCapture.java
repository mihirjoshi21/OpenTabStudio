/*
 * The networks are ported from NeuralAmpModelerCore (https://github.com/sdatkinson/NeuralAmpModelerCore):
 *
 * MIT License
 *
 * Copyright (c) 2023 Steven Atkinson
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package app.tuxguitar.player.effects;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Recorded amplifier or pedal of the user: a file of Neural Amp Modeler (.nam), which has the numbers of a small neural network.
 * WaveNet and LSTM networks with one input are read. Of a file with several sizes the largest one is taken.
 * Only the application uses it: a browser is too slow for the usual size.
 */
public class TGAmpCapture {

	/** most samples of one call of {@link Network#process} */
	static final int BLOCK = 64;

	private static final int MAXIMUM_FILE = 50000000;
	private static final int MAXIMUM_WEIGHTS = 2000000;
	private static final int ROOM = 4096;	// samples until the last ones are moved to the start of their array
	private static final double DEFAULT_RATE = 48000;

	private final Map<?, ?> config;
	private final boolean recurrent;
	private final float[] weights;
	private final double rate;

	private TGAmpCapture(Map<?, ?> model) throws IOException {
		Object architecture = model.get("architecture");
		this.config = map(model.get("config"));
		this.recurrent = "LSTM".equals(architecture);
		if (!this.recurrent && !"WaveNet".equals(architecture)) {
			throw new IOException("This kind of capture is not supported: " + architecture);
		}
		List<?> list = list(model.get("weights"));
		if (list.size() > MAXIMUM_WEIGHTS) {
			throw new IOException("This capture is too large");
		}
		this.weights = new float[list.size()];
		for (int i = 0; i < this.weights.length; i++) {
			this.weights[i] = (float) number(list.get(i));
			if (Float.isNaN(this.weights[i]) || Float.isInfinite(this.weights[i])) {
				throw new IOException("This capture has wrong numbers");
			}
		}
		Object rate = model.get("sample_rate");
		this.rate = (rate == null ? DEFAULT_RATE : number(rate));
		if (this.rate < 8000 || this.rate > 200000) {
			throw new IOException("The sample rate of this capture is not supported");
		}
		this.createNetwork();	// shows if it is complete
	}

	/** @throws IOException if it is not a capture, or not one which can be played */
	public static TGAmpCapture read(InputStream stream) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		byte[] buffer = new byte[65536];
		for (int count = stream.read(buffer); count >= 0; count = stream.read(buffer)) {
			bytes.write(buffer, 0, count);
			if (bytes.size() > MAXIMUM_FILE) {
				throw new IOException("This file is too large");
			}
		}
		try {
			Map<?, ?> model = map(TGAmpCaptureJson.parse(new String(bytes.toByteArray(), StandardCharsets.UTF_8)));
			if ("SlimmableContainer".equals(model.get("architecture"))) {
				List<?> models = list(map(model.get("config")).get("submodels"));
				Map<?, ?> largest = null;
				for (Object entry : models) {
					if (largest == null || number(map(entry).get("max_value")) > number(largest.get("max_value"))) {
						largest = map(entry);
					}
				}
				model = map(largest == null ? null : largest.get("model"));
			}
			return new TGAmpCapture(model);
		} catch (IndexOutOfBoundsException | NegativeArraySizeException e) {
			throw new IOException("This capture is not complete");
		}
	}

	public double getRate() {
		return this.rate;
	}

	/** with its own memory, as it is after a long silence */
	Network createNetwork() throws IOException {
		Weights weights = new Weights(this.weights);
		Network network = (this.recurrent ? new Lstm(this.config, weights, this.rate) : new WaveNet(this.config, weights));
		if (weights.position != this.weights.length) {
			throw new IOException("This capture is not complete");
		}
		network.prepare();
		return network;
	}

	private static Map<?, ?> map(Object value) throws IOException {
		if (value instanceof Map) {
			return (Map<?, ?>) value;
		}
		throw new IOException("This is not an amp capture");
	}

	private static List<?> list(Object value) throws IOException {
		if (value instanceof List) {
			return (List<?>) value;
		}
		throw new IOException("This is not an amp capture");
	}

	private static double number(Object value) throws IOException {
		if (value instanceof Double) {
			return (Double) value;
		}
		throw new IOException("This is not an amp capture");
	}

	private static int size(Map<?, ?> config, String key) throws IOException {
		double value = number(config.get(key));
		if (value < 1 || value > 65536 || value != Math.rint(value)) {
			throw new IOException("This capture is not supported: " + key);
		}
		return (int) value;
	}

	/** these parts exist in the format, but the usual captures do not have them */
	private static void refuse(boolean unsupported, String part) throws IOException {
		if (unsupported) {
			throw new IOException("This capture is not supported: " + part);
		}
	}

	private static class Weights {
		private final float[] values;
		private int position;

		private Weights(float[] values) {
			this.values = values;
		}

		private float next() {
			return this.values[this.position++];
		}

		private void check(long count) throws IOException {
			if (count > this.values.length - this.position) {
				throw new IOException("This capture is not complete");
			}
		}
	}

	/** a sound goes through a network, at the sample rate of the capture */
	abstract static class Network {

		private float rest;	// what comes out during a silence

		abstract void process(float[] in, float[] out, int length);

		/** samples of silence until it does not change any more */
		abstract int getSilence();

		abstract void keep();

		/** as it was when {@link #keep} was called */
		abstract void reset();

		float getRest() {
			return this.rest;
		}

		private void prepare() {
			float[] in = new float[BLOCK];
			float[] out = new float[BLOCK];
			for (int i = 0; i <= this.getSilence(); i += BLOCK) {
				this.process(in, out, BLOCK);
			}
			this.rest = out[BLOCK - 1];
			this.keep();
		}
	}

	/** out += in * weights, for channels of samples. 4 channels at a time: Java can calculate several samples at once */
	private static void addProducts(float[][] in, int start, float[] weights, int first, float[] out, int length) {
		int channels = in.length;
		int c = 0;
		for (; c + 4 <= channels; c += 4) {
			addProducts(in[c], in[c + 1], in[c + 2], in[c + 3], start, weights[first + c], weights[first + c + 1], weights[first + c + 2], weights[first + c + 3], out, length);
		}
		for (; c < channels; c++) {
			addProduct(in[c], start, weights[first + c], out, length);
		}
	}

	private static void addProducts(float[] a, float[] b, float[] c, float[] d, int start, float wa, float wb, float wc, float wd, float[] out, int length) {
		for (int i = 0; i < length; i++) {
			out[i] += wa * a[start + i] + wb * b[start + i] + wc * c[start + i] + wd * d[start + i];
		}
	}

	private static void addProduct(float[] a, int start, float weight, float[] out, int length) {
		for (int i = 0; i < length; i++) {
			out[i] += weight * a[start + i];
		}
	}

	/** each output is a sum of the last samples of all inputs: "kernel" samples with a distance of "dilation" */
	private static class Convolution {
		private final int kernel;
		private final int dilation;
		private final int history;
		private final float[][][] weights;	// for each time and output
		private final float[] bias;
		private final float[][] memory;
		private final float[][] kept;
		private int position;

		private Convolution(int in, int out, int kernel, int dilation, boolean bias, Weights weights) throws IOException {
			weights.check((long) in * out * kernel + (bias ? out : 0));
			this.kernel = kernel;
			this.dilation = dilation;
			this.history = (kernel - 1) * dilation;
			if ((long) this.history * in > 20000000) {
				throw new IOException("This capture is too large");
			}
			this.weights = new float[kernel][out][in];
			for (int o = 0; o < out; o++) {
				for (int i = 0; i < in; i++) {
					for (int k = 0; k < kernel; k++) {
						this.weights[k][o][i] = weights.next();
					}
				}
			}
			this.bias = new float[out];
			for (int o = 0; bias && o < out; o++) {
				this.bias[o] = weights.next();
			}
			this.memory = new float[in][this.history == 0 ? 0 : this.history + ROOM];
			this.kept = new float[in][this.history];
			this.position = this.history;
		}

		/** @param out is replaced */
		private void process(float[][] in, float[][] out, int length) {
			float[][] source = in;
			int start = 0;
			if (this.history > 0) {
				source = this.memory;
				if (this.position + length > this.history + ROOM) {
					for (float[] line : this.memory) {
						System.arraycopy(line, this.position - this.history, line, 0, this.history);
					}
					this.position = this.history;
				}
				start = this.position;
				for (int c = 0; c < this.memory.length; c++) {
					System.arraycopy(in[c], 0, this.memory[c], start, length);
				}
				this.position += length;
			}
			for (int o = 0; o < this.bias.length; o++) {
				Arrays.fill(out[o], 0, length, this.bias[o]);
				for (int k = 0; k < this.kernel; k++) {
					addProducts(source, start - (this.kernel - 1 - k) * this.dilation, this.weights[k][o], 0, out[o], length);
				}
			}
		}

		private void keep() {
			for (int c = 0; c < this.memory.length && this.history > 0; c++) {
				System.arraycopy(this.memory[c], this.position - this.history, this.kept[c], 0, this.history);
			}
		}

		private void reset() {
			for (int c = 0; c < this.memory.length && this.history > 0; c++) {
				System.arraycopy(this.kept[c], 0, this.memory[c], 0, this.history);
			}
			this.position = this.history;
		}
	}

	private enum Curve { TANH, FAST_TANH, HARD_TANH, RELU, LEAKY_RELU, SIGMOID }

	private static class Activation {
		private final Curve curve;
		private final float slope;

		private Activation(Object value) throws IOException {
			Object name = (value instanceof Map ? map(value).get("type") : value);
			Object slope = (value instanceof Map ? map(value).get("negative_slope") : null);
			this.slope = (slope == null ? 0.01f : (float) number(slope));
			this.curve = ("Tanh".equals(name) ? Curve.TANH : "Fasttanh".equals(name) ? Curve.FAST_TANH : "Hardtanh".equals(name) ? Curve.HARD_TANH
				: "ReLU".equals(name) ? Curve.RELU : "LeakyReLU".equals(name) ? Curve.LEAKY_RELU : "Sigmoid".equals(name) ? Curve.SIGMOID : null);
			refuse(this.curve == null, String.valueOf(name));
		}

		private void apply(float[] x, int length) {
			switch (this.curve) {
			case TANH:
				for (int i = 0; i < length; i++) {
					x[i] = tanh(x[i]);
				}
				break;
			case FAST_TANH:
				for (int i = 0; i < length; i++) {
					x[i] = fastTanh(x[i]);
				}
				break;
			case HARD_TANH:
				for (int i = 0; i < length; i++) {
					x[i] = Math.max(-1, Math.min(1, x[i]));
				}
				break;
			case RELU:
				for (int i = 0; i < length; i++) {
					x[i] = Math.max(0, x[i]);
				}
				break;
			case LEAKY_RELU:
				for (int i = 0; i < length; i++) {
					x[i] = Math.max(0, x[i]) + this.slope * Math.min(0, x[i]);
				}
				break;
			case SIGMOID:
				for (int i = 0; i < length; i++) {
					x[i] = sigmoid(x[i]);
				}
				break;
			}
		}
	}

	/** a fraction which is much faster than Math.tanh: the difference is less than 0.000013 */
	static float tanh(float value) {
		float x = Math.max(-6f, Math.min(6f, value));
		float y = x * x;
		return x * (34459425f + y * (4729725f + y * (135135f + y * (990f + y)))) / (34459425f + y * (16216200f + y * (945945f + y * (13860f + y * 45f))));
	}

	private static float sigmoid(float x) {
		return 0.5f + 0.5f * tanh(0.5f * x);
	}

	/** captures which were made with this curve need the same one */
	private static float fastTanh(float x) {
		float a = Math.abs(x);
		float y = x * x;
		return x * (2.45550750702956f + 2.45550750702956f * a + (0.893229853513558f + 0.821226666969744f * a) * y)
			/ (2.44506634652299f + (2.44506634652299f + y) * Math.abs(x + 0.814642734961073f * x * a));
	}

	private static class Layer {
		private final Convolution convolution;
		private final Convolution input;	// the sound itself goes into each layer
		private final Convolution output;
		private final Activation activation;
		private final boolean gated;

		private Layer(int channels, int bottleneck, int kernel, int dilation, Activation activation, boolean gated, Weights weights) throws IOException {
			int size = (gated ? 2 * bottleneck : bottleneck);
			this.convolution = new Convolution(channels, size, kernel, dilation, true, weights);
			this.input = new Convolution(1, size, 1, 1, false, weights);
			this.output = new Convolution(bottleneck, channels, 1, 1, true, weights);
			this.activation = activation;
			this.gated = gated;
		}
	}

	/** layers of the same size */
	private static class LayerArray {
		private final Convolution first;
		private final List<Layer> layers = new ArrayList<Layer>();
		private final Convolution head;
		private final int channels;
		private final int bottleneck;
		private final int headSize;
		private final float[][] sound;
		private final float[][] z;
		private final float[][] active;	// first half of z
		private final float[][] rest;

		private LayerArray(Map<?, ?> config, int inputSize, Weights weights) throws IOException {
			this.channels = size(config, "channels");
			this.bottleneck = (config.get("bottleneck") == null ? this.channels : size(config, "bottleneck"));
			refuse(size(config, "input_size") != inputSize || size(config, "condition_size") != 1, "input_size");
			for (Map.Entry<?, ?> entry : config.entrySet()) {
				String key = String.valueOf(entry.getKey());
				boolean active = (entry.getValue() instanceof Map && Boolean.TRUE.equals(map(entry.getValue()).get("active")));
				refuse(active && !key.equals("layer1x1"), key);
				refuse(key.equals("layer1x1") && (!active || number(map(entry.getValue()).get("groups")) != 1), key);
				refuse(key.startsWith("groups") && number(entry.getValue()) != 1, key);
				refuse(key.equals("slimmable") && entry.getValue() != null, key);
			}
			List<?> dilations = list(config.get("dilations"));
			this.first = new Convolution(inputSize, this.channels, 1, 1, false, weights);
			boolean anyGate = false;
			for (int i = 0; i < dilations.size(); i++) {
				Object kernel = (config.get("kernel_sizes") == null ? config.get("kernel_size") : list(config.get("kernel_sizes")).get(i));
				double dilation = number(dilations.get(i));
				refuse(number(kernel) < 1 || number(kernel) > 1024 || dilation < 1 || dilation > 65536, "dilations");
				Object activation = config.get("activation");
				Object mode = config.get("gating_mode");
				mode = (mode instanceof List ? ((List<?>) mode).get(i) : mode);
				refuse(mode != null && !"none".equals(mode) && !"gated".equals(mode), "gating_mode");
				boolean gated = (mode == null ? Boolean.TRUE.equals(config.get("gated")) : "gated".equals(mode));
				Object second = config.get("secondary_activation");
				second = (second instanceof List ? ((List<?>) second).get(i) : second);
				refuse(gated && second != null && new Activation(second).curve != Curve.SIGMOID, "secondary_activation");
				this.layers.add(new Layer(this.channels, this.bottleneck, (int) number(kernel), (int) dilation,
					new Activation(activation instanceof List ? ((List<?>) activation).get(i) : activation), gated, weights));
				anyGate |= gated;
			}
			if (config.get("head") != null) {
				Map<?, ?> head = map(config.get("head"));
				this.headSize = size(head, "out_channels");
				this.head = new Convolution(this.bottleneck, this.headSize, size(head, "kernel_size"), head.get("head_dilation") == null ? 1 : size(head, "head_dilation"), Boolean.TRUE.equals(head.get("bias")), weights);
			} else {
				this.headSize = size(config, "head_size");
				this.head = new Convolution(this.bottleneck, this.headSize, 1, 1, Boolean.TRUE.equals(config.get("head_bias")), weights);
			}
			this.sound = new float[this.channels][BLOCK];
			this.rest = new float[this.channels][BLOCK];
			this.z = new float[anyGate ? 2 * this.bottleneck : this.bottleneck][BLOCK];
			this.active = Arrays.copyOf(this.z, this.bottleneck);
		}

		/** @param sum results of the layers are added */
		private void process(float[][] in, float[][] condition, float[][] sum, float[][] headOut, int length) {
			this.first.process(in, this.sound, length);
			for (Layer layer : this.layers) {
				layer.convolution.process(this.sound, this.z, length);
				for (int c = 0; c < layer.convolution.bias.length; c++) {
					addProduct(condition[0], 0, layer.input.weights[0][c][0], this.z[c], length);
				}
				for (int c = 0; c < this.bottleneck; c++) {
					float[] z = this.z[c];
					layer.activation.apply(z, length);
					if (layer.gated) {
						float[] gate = this.z[this.bottleneck + c];
						for (int i = 0; i < length; i++) {
							z[i] *= sigmoid(gate[i]);
						}
					}
					addProduct(z, 0, 1, sum[c], length);
				}
				layer.output.process(this.active, this.rest, length);
				for (int c = 0; c < this.channels; c++) {
					addProduct(this.rest[c], 0, 1, this.sound[c], length);
				}
			}
			this.head.process(sum, headOut, length);
		}
	}

	private static class WaveNet extends Network {
		private final List<LayerArray> arrays = new ArrayList<LayerArray>();
		private final float[][] condition = new float[1][];
		private final List<float[][]> sums = new ArrayList<float[][]>();
		private final float scale;

		private WaveNet(Map<?, ?> config, Weights weights) throws IOException {
			refuse(config.get("head") != null, "head");
			refuse(config.get("condition_dsp") != null, "condition_dsp");
			refuse(config.get("in_channels") != null && number(config.get("in_channels")) != 1, "in_channels");
			int size = 1;
			int headSize = 0;
			for (Object entry : list(config.get("layers"))) {
				LayerArray array = new LayerArray(map(entry), size, weights);
				refuse(headSize > 0 && headSize != array.bottleneck, "head_size");
				this.sums.add(new float[array.bottleneck][BLOCK]);
				this.arrays.add(array);
				size = array.channels;
				headSize = array.headSize;
			}
			refuse(headSize != 1, "head_size");
			this.sums.add(new float[1][BLOCK]);
			weights.check(1);
			this.scale = weights.next();
		}

		void process(float[] in, float[] out, int length) {
			this.condition[0] = in;
			for (float[] line : this.sums.get(0)) {
				Arrays.fill(line, 0);
			}
			float[][] sound = this.condition;
			for (int i = 0; i < this.arrays.size(); i++) {
				this.arrays.get(i).process(sound, this.condition, this.sums.get(i), this.sums.get(i + 1), length);
				sound = this.arrays.get(i).sound;
			}
			float[] result = this.sums.get(this.arrays.size())[0];
			for (int i = 0; i < length; i++) {
				out[i] = result[i] * this.scale;
			}
		}

		private List<Convolution> getConvolutions() {
			List<Convolution> list = new ArrayList<Convolution>();
			for (LayerArray array : this.arrays) {
				for (Layer layer : array.layers) {
					list.add(layer.convolution);
				}
				list.add(array.head);
			}
			return list;
		}

		int getSilence() {
			int count = 1;
			for (Convolution convolution : this.getConvolutions()) {
				count += convolution.history;
			}
			return count;
		}

		void keep() {
			for (Convolution convolution : this.getConvolutions()) {
				convolution.keep();
			}
		}

		void reset() {
			for (LayerArray array : this.arrays) {
				for (Layer layer : array.layers) {
					layer.convolution.reset();
				}
				array.head.reset();
			}
		}
	}

	private static class Cell {
		private final int inputSize;
		private final int size;
		private final float[][] weights;	// for each number which goes in
		private final float[] bias;
		private final float[] hidden;
		private final float[] cell;
		private final float[] keptHidden;
		private final float[] keptCell;
		private final float[] sum;

		private Cell(int inputSize, int size, Weights weights) throws IOException {
			weights.check(4L * size * (inputSize + size) + 6L * size);
			this.inputSize = inputSize;
			this.size = size;
			this.weights = new float[inputSize + size][4 * size];
			for (int o = 0; o < 4 * size; o++) {
				for (int i = 0; i < inputSize + size; i++) {
					this.weights[i][o] = weights.next();
				}
			}
			this.bias = new float[4 * size];
			this.hidden = new float[size];
			this.cell = new float[size];
			this.keptHidden = new float[size];
			this.keptCell = new float[size];
			this.sum = new float[4 * size];
			for (float[] values : new float[][] { this.bias, this.hidden, this.cell }) {
				for (int i = 0; i < values.length; i++) {
					values[i] = weights.next();
				}
			}
		}

		private void process(float[] in) {
			int count = 4 * this.size;
			System.arraycopy(this.bias, 0, this.sum, 0, count);
			for (int i = 0; i < this.inputSize; i++) {
				addProduct(this.weights[i], 0, in[i], this.sum, count);
			}
			for (int i = 0; i < this.size; i++) {
				addProduct(this.weights[this.inputSize + i], 0, this.hidden[i], this.sum, count);
			}
			for (int i = 0; i < this.size; i++) {
				this.cell[i] = sigmoid(this.sum[this.size + i]) * this.cell[i] + sigmoid(this.sum[i]) * tanh(this.sum[2 * this.size + i]);
				this.hidden[i] = sigmoid(this.sum[3 * this.size + i]) * tanh(this.cell[i]);
			}
		}
	}

	private static class Lstm extends Network {
		private final Cell[] cells;
		private final float[] head;
		private final float bias;
		private final float[] input = new float[1];
		private final int silence;

		private Lstm(Map<?, ?> config, Weights weights, double rate) throws IOException {
			refuse(size(config, "input_size") != 1, "input_size");
			int size = size(config, "hidden_size");
			this.cells = new Cell[Math.min(1000, size(config, "num_layers"))];
			for (int i = 0; i < this.cells.length; i++) {
				this.cells[i] = new Cell(i == 0 ? 1 : size, size, weights);
			}
			weights.check(size + 1);
			this.head = new float[size];
			for (int i = 0; i < size; i++) {
				this.head[i] = weights.next();
			}
			this.bias = weights.next();
			this.silence = (int) (rate / 2);
		}

		void process(float[] in, float[] out, int length) {
			for (int i = 0; i < length; i++) {
				this.input[0] = in[i];
				float[] values = this.input;
				for (Cell cell : this.cells) {
					cell.process(values);
					values = cell.hidden;
				}
				float sum = this.bias;
				for (int h = 0; h < this.head.length; h++) {
					sum += this.head[h] * values[h];
				}
				out[i] = sum;
			}
		}

		int getSilence() {
			return this.silence;
		}

		void keep() {
			for (Cell cell : this.cells) {
				System.arraycopy(cell.hidden, 0, cell.keptHidden, 0, cell.size);
				System.arraycopy(cell.cell, 0, cell.keptCell, 0, cell.size);
			}
		}

		void reset() {
			for (Cell cell : this.cells) {
				System.arraycopy(cell.keptHidden, 0, cell.hidden, 0, cell.size);
				System.arraycopy(cell.keptCell, 0, cell.cell, 0, cell.size);
			}
		}
	}
}
