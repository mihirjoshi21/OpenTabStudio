package app.tuxguitar.player.effects;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** sounds to start with. Names are in the translations of the application, or the ones below */
public class TGEffectPreset {

	public static final List<TGEffectPreset> PRESETS = Collections.unmodifiableList(create());

	private final String id;
	private final String name;
	private final boolean clean;
	private final String settings;

	private TGEffectPreset(String id, String name, boolean clean, String settings) {
		this.id = id;
		this.name = name;
		this.clean = clean;
		this.settings = settings;
	}

	private static List<TGEffectPreset> create() {
		List<TGEffectPreset> list = new ArrayList<TGEffectPreset>();
		list.add(new TGEffectPreset("clean", "Clean", true, "level=0.5;comp.on=1;comp.amount=25;amp.on=1;amp.bass=5;amp.middle=4.5;amp.treble=6;amp.presence=6;cab.on=1;cab.type=small;reverb.on=1;reverb.size=35;reverb.mix=14"));
		list.add(new TGEffectPreset("warm-clean", "Warm clean", true, "level=0.5;comp.on=1;comp.amount=35;comp.attack=15;amp.on=1;amp.bass=6;amp.middle=6;amp.treble=4;amp.presence=4;cab.on=1;cab.type=medium;reverb.on=1;reverb.size=45;reverb.mix=16"));
		list.add(new TGEffectPreset("funk", "Funk", true, "level=1;comp.on=1;comp.amount=60;comp.attack=18;amp.on=1;amp.bass=3.5;amp.middle=4;amp.treble=7;amp.presence=7;cab.on=1;cab.type=small;reverb.on=1;reverb.size=15;reverb.mix=10"));
		list.add(new TGEffectPreset("blues", "Blues crunch", false, "level=-1.5;drive.on=1;drive.type=soft;drive.gain=45;drive.tone=45;amp.on=1;amp.bass=5;amp.middle=6.5;amp.treble=5;amp.presence=5;cab.on=1;cab.type=small;reverb.on=1;reverb.size=35;reverb.mix=14"));
		list.add(new TGEffectPreset("rock", "Rock", false, "level=-1.5;gate.on=1;gate.threshold=-62;drive.on=1;drive.type=crunch;drive.gain=55;drive.tone=60;amp.on=1;amp.bass=5;amp.middle=6;amp.treble=5.5;amp.presence=5.5;cab.on=1;cab.type=medium;reverb.on=1;reverb.size=25;reverb.mix=9"));
		list.add(new TGEffectPreset("lead", "Lead", false, "level=-2.5;gate.on=1;gate.threshold=-65;drive.on=1;drive.type=high;drive.gain=45;drive.tone=55;amp.on=1;amp.bass=5;amp.middle=7;amp.treble=5;amp.presence=5;cab.on=1;cab.type=medium;delay.on=1;delay.sync=8d;delay.feedback=28;delay.mix=20;reverb.on=1;reverb.size=45;reverb.mix=14"));
		list.add(new TGEffectPreset("metal", "Metal rhythm", false, "level=-1;gate.on=1;gate.threshold=-52;drive.on=1;drive.type=high;drive.gain=60;drive.tone=65;amp.on=1;amp.bass=6.5;amp.middle=3.5;amp.treble=6;amp.presence=6.5;cab.on=1;cab.type=large"));
		list.add(new TGEffectPreset("ambient", "Ambient", true, "level=-0.5;comp.on=1;comp.amount=40;amp.on=1;amp.bass=4.5;amp.middle=5;amp.treble=5.5;amp.presence=5.5;cab.on=1;cab.type=small;chorus.on=1;chorus.rate=0.5;chorus.depth=45;chorus.mix=45;delay.on=1;delay.sync=8d;delay.feedback=45;delay.mix=35;reverb.on=1;reverb.size=85;reverb.mix=38"));
		list.add(new TGEffectPreset("chorus", "Chorus clean", true, "level=1.5;comp.on=1;comp.amount=35;amp.on=1;amp.bass=4.5;amp.middle=4.5;amp.treble=6;amp.presence=6;cab.on=1;cab.type=small;chorus.on=1;chorus.rate=0.9;chorus.depth=50;chorus.mix=80;reverb.on=1;reverb.size=40;reverb.mix=16"));
		list.add(new TGEffectPreset("vintage", "Tremolo", true, "level=0.5;drive.on=1;drive.type=soft;drive.gain=20;drive.tone=45;amp.on=1;amp.bass=5.5;amp.middle=5;amp.treble=5;amp.presence=4.5;cab.on=1;cab.type=small;tremolo.on=1;tremolo.rate=5;tremolo.depth=55;reverb.on=1;reverb.size=50;reverb.mix=24"));
		return list;
	}

	public String getId() {
		return this.id;
	}

	/** name in English */
	public String getName() {
		return this.name;
	}

	/** @return false if it has distortion: it is made for a clean guitar, recorded distorted guitars already have some */
	public boolean isClean() {
		return this.clean;
	}

	public TGEffectSettings getSettings() {
		return TGEffectSettings.parse(TGEffectSettings.VERSION + ";preset=" + this.id + ";on=1;" + this.settings);
	}

	/** @return null if it is not known */
	public static TGEffectPreset find(String id) {
		for (TGEffectPreset preset : PRESETS) {
			if (preset.id.equals(id)) {
				return preset;
			}
		}
		return null;
	}
}
