package app.tuxguitar.player.effects;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** sounds to start with. Names are in the translations of the application, or the ones below */
public class TGEffectPreset {

	private static final String CLEAN = "clean";
	private static final String DRIVE = "drive";
	private static final String SPECIAL = "special";

	public static final String[] GROUPS = { CLEAN, DRIVE, SPECIAL };
	public static final List<TGEffectPreset> PRESETS = Collections.unmodifiableList(create());

	private final String id;
	private final String group;
	private final String name;
	private final String settings;

	private TGEffectPreset(String id, String group, String name, String settings) {
		this.id = id;
		this.group = group;
		this.name = name;
		this.settings = settings;
	}

	private static List<TGEffectPreset> create() {
		List<TGEffectPreset> list = new ArrayList<TGEffectPreset>();
		list.add(new TGEffectPreset("clean", CLEAN, "Bright clean", "level=-3;amp.on=1;amp.bass=4.5;amp.middle=4;amp.treble=6.5;amp.presence=6.5;cab.on=1;cab.type=small;reverb.on=1;reverb.size=15;reverb.mix=8"));
		list.add(new TGEffectPreset("warm-clean", CLEAN, "Warm clean", "level=-0.5;comp.on=1;comp.amount=30;amp.on=1;amp.bass=6;amp.middle=7;amp.treble=3.5;amp.presence=3;cab.on=1;cab.type=medium;reverb.on=1;reverb.size=50;reverb.mix=24"));
		list.add(new TGEffectPreset("jazz", CLEAN, "Jazz", "level=-1;amp.on=1;amp.bass=6;amp.middle=6;amp.treble=1.5;amp.presence=1;cab.on=1;cab.type=bass"));
		list.add(new TGEffectPreset("funk", CLEAN, "Funk", "level=-4;comp.on=1;comp.amount=30;comp.attack=50;amp.on=1;amp.bass=1;amp.middle=9.5;amp.treble=4;amp.presence=6;cab.on=1;cab.type=small"));
		list.add(new TGEffectPreset("chorus", CLEAN, "Chorus clean", "level=-1.5;amp.on=1;amp.bass=5.5;amp.middle=4;amp.treble=5.5;amp.presence=6;cab.on=1;cab.type=small;chorus.on=1;chorus.rate=0.9;chorus.depth=65;chorus.mix=100;reverb.on=1;reverb.size=35;reverb.mix=12"));
		list.add(new TGEffectPreset("ambient", CLEAN, "Ambient", "level=-3;comp.on=1;comp.amount=30;amp.on=1;amp.bass=5;amp.middle=5;amp.treble=5;amp.presence=5;cab.on=1;cab.type=medium;chorus.on=1;chorus.rate=0.4;chorus.depth=40;chorus.mix=50;delay.on=1;delay.sync=8d;delay.feedback=60;delay.mix=50;reverb.on=1;reverb.size=95;reverb.mix=75"));
		list.add(new TGEffectPreset("surf", CLEAN, "Surf", "level=-3.5;amp.on=1;amp.bass=6.5;amp.middle=4.5;amp.treble=5;amp.presence=6;cab.on=1;cab.type=small;tremolo.on=1;tremolo.rate=8;tremolo.depth=85;reverb.on=1;reverb.type=spring;reverb.size=70;reverb.mix=80"));
		list.add(new TGEffectPreset("blues", DRIVE, "Blues", "level=-5;drive.on=1;drive.type=soft;drive.gain=22;drive.tone=45;amp.on=1;amp.bass=3.5;amp.middle=10;amp.treble=5;amp.presence=4;cab.on=1;cab.type=small;reverb.on=1;reverb.size=35;reverb.mix=14"));
		list.add(new TGEffectPreset("punk", DRIVE, "Punk", "level=-6;drive.on=1;drive.type=crunch;drive.gain=90;drive.tone=85;amp.on=1;amp.bass=7.5;amp.middle=7;amp.treble=5;amp.presence=7;cab.on=1;cab.type=small"));
		list.add(new TGEffectPreset("rock", DRIVE, "Rock", "level=-3;gate.on=1;gate.threshold=-62;drive.on=1;drive.type=crunch;drive.gain=80;drive.tone=45;amp.on=1;amp.bass=6;amp.middle=10;amp.treble=5.5;amp.presence=4.5;cab.on=1;cab.type=large"));
		list.add(new TGEffectPreset("lead", DRIVE, "Lead", "level=-5.5;gate.on=1;gate.threshold=-65;comp.on=1;comp.amount=60;drive.on=1;drive.type=high;drive.gain=50;drive.tone=40;amp.on=1;amp.bass=4;amp.middle=9;amp.treble=4;amp.presence=4;cab.on=1;cab.type=medium;delay.on=1;delay.sync=8d;delay.feedback=35;delay.mix=35;reverb.on=1;reverb.size=45;reverb.mix=16"));
		list.add(new TGEffectPreset("eighties", DRIVE, "80s lead", "level=-3;gate.on=1;gate.threshold=-65;drive.on=1;drive.type=high;drive.gain=45;drive.tone=65;amp.on=1;amp.bass=6;amp.middle=4;amp.treble=6;amp.presence=6;cab.on=1;cab.type=medium;chorus.on=1;chorus.rate=0.6;chorus.depth=55;chorus.mix=90;delay.on=1;delay.sync=4;delay.feedback=35;delay.mix=32;reverb.on=1;reverb.size=60;reverb.mix=20"));
		list.add(new TGEffectPreset("metal", DRIVE, "Metal rhythm", "level=-1.5;gate.on=1;gate.threshold=-48;drive.on=1;drive.type=high;drive.gain=85;drive.tone=70;amp.on=1;amp.bass=8;amp.middle=0;amp.treble=6.5;amp.presence=7.5;cab.on=1;cab.type=large"));
		list.add(new TGEffectPreset("doom", DRIVE, "Doom", "level=-5.5;gate.on=1;gate.threshold=-62;drive.on=1;drive.type=fuzz;drive.gain=70;drive.tone=25;amp.on=1;amp.bass=8;amp.middle=7.5;amp.treble=3;amp.presence=3;cab.on=1;cab.type=bass;reverb.on=1;reverb.size=50;reverb.mix=14"));
		list.add(new TGEffectPreset("fuzz", SPECIAL, "Fuzz", "level=-6.5;gate.on=1;gate.threshold=-62;drive.on=1;drive.type=fuzz;drive.gain=90;drive.tone=65;amp.on=1;amp.bass=8;amp.middle=7.5;amp.treble=6.5;amp.presence=6"));
		list.add(new TGEffectPreset("vintage", SPECIAL, "Tremolo", "level=4;drive.on=1;drive.type=soft;drive.gain=15;drive.tone=45;amp.on=1;amp.bass=7;amp.middle=4;amp.treble=4;amp.presence=4.5;cab.on=1;cab.type=medium;tremolo.on=1;tremolo.rate=4.5;tremolo.depth=95;reverb.on=1;reverb.type=spring;reverb.size=40;reverb.mix=18"));
		list.add(new TGEffectPreset("phaser", SPECIAL, "Phaser", "level=-0.5;drive.on=1;drive.type=soft;drive.gain=25;drive.tone=60;amp.on=1;amp.bass=5;amp.middle=7;amp.treble=6;amp.presence=5;cab.on=1;cab.type=medium;phaser.on=1;phaser.rate=0.5;phaser.depth=100;phaser.feedback=75"));
		list.add(new TGEffectPreset("radio", SPECIAL, "Radio", "level=-4;drive.on=1;drive.type=crunch;drive.gain=35;drive.tone=60;cab.on=1;cab.type=radio"));
		return list;
	}

	public String getId() {
		return this.id;
	}

	/** name in English */
	public String getName() {
		return this.name;
	}

	/** one of {@link #GROUPS}. Presets of a group follow each other */
	public String getGroup() {
		return this.group;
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
