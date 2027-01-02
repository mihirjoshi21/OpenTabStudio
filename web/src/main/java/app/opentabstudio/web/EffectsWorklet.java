package app.opentabstudio.web;

import java.io.IOException;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;
import org.teavm.jso.typedarrays.Float32Array;

import app.tuxguitar.player.effects.TGEffectChain;
import app.tuxguitar.player.effects.TGEffectSettings;
import app.tuxguitar.player.effects.TGImpulseResponse;

/** amplifier and pedals of a track, for the thread of the browser which makes the sound (AudioWorklet). This is a file of its own: effects-engine.js */
public class EffectsWorklet {

	@JSFunctor
	public interface Create extends JSObject {
		/** @param rate samples in a second. @param inputVolume correction for a player which is not as loud as the application */
		JSObject create(double rate, double inputVolume);
	}

	@JSFunctor
	public interface Set extends JSObject {
		/** @param cabinet content of a WAV file, or null */
		void set(String settings, byte[] cabinet);
	}

	@JSFunctor
	public interface SetTempo extends JSObject {
		void set(double tempo);
	}

	@JSFunctor
	public interface Process extends JSObject {
		/** replaces the sound */
		void process(Float32Array left, Float32Array right, int length);
	}

	@JSFunctor
	public interface IsRinging extends JSObject {
		boolean get();
	}

	@JSBody(params = { "create" }, script = "globalThis.OpenTabStudioEffects = { create: create };")
	private static native void export(Create create);

	@JSBody(params = { "set", "setTempo", "process", "isRinging" }, script = "return { set: set, setTempo: setTempo, process: process, isRinging: isRinging };")
	private static native JSObject createObject(Set set, SetTempo setTempo, Process process, IsRinging isRinging);

	public static void main(String[] args) {
		export((rate, inputVolume) -> {
			TGEffectChain chain = new TGEffectChain(rate, inputVolume);
			return createObject((settings, cabinet) -> set(chain, settings, cabinet), chain::setTempo, (left, right, length) -> process(chain, left, right, length), chain::isRinging);
		});
	}

	private static void set(TGEffectChain chain, String settings, byte[] cabinet) {
		TGImpulseResponse response = null;
		try {
			response = (cabinet == null ? null : TGImpulseResponse.read(cabinet));
		} catch (IOException e) {
			// the usual cabinet is used
		}
		chain.set(TGEffectSettings.parse(settings), response);
	}

	private static void process(TGEffectChain chain, Float32Array left, Float32Array right, int length) {
		double[] first = chain.getLeft();
		double[] second = chain.getRight();
		for (int start = 0; start < length; start += first.length) {
			int count = Math.min(first.length, length - start);
			for (int i = 0; i < count; i ++) {
				first[i] = left.get(start + i);
				second[i] = right.get(start + i);
			}
			if (chain.processStep(count)) {
				for (int i = 0; i < count; i ++) {
					left.set(start + i, (float) first[i]);
					right.set(start + i, (float) second[i]);
				}
			}
		}
	}
}
