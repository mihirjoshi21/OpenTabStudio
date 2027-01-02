package app.opentabstudio.web;

import java.io.IOException;

import app.tuxguitar.player.effects.TGEffectPreset;
import app.tuxguitar.player.effects.TGEffectSettings;
import app.tuxguitar.player.effects.TGImpulseResponse;

/** describes the settings of effects, so that the page can show them. Their format is in TGEffectSettings */
class Effects {

	/** @param text settings of a track, empty for no effects */
	static String describe(String text, double tempo) {
		TGEffectSettings settings = TGEffectSettings.parse(text);
		Json json = new Json().object(null);
		json.add("text", settings.toString()).add("on", settings.isOn()).add("preset", settings.getPreset()).add("file", settings.getCabinetFile())
			.add("needed", settings.getNeededFile() != null).add("captureFile", settings.getCaptureFile()).add("capture", settings.getNeededCapture() != null).add("tail", settings.getTail(tempo));
		json.list("blocks");
		addBlock(json, settings, "");
		for (String block : TGEffectSettings.BLOCKS) {
			addBlock(json, settings, block);
		}
		json.end().list("presets");
		for (TGEffectPreset preset : TGEffectPreset.PRESETS) {
			json.object(null).add("id", preset.getId()).add("name", preset.getName()).add("group", preset.getGroup()).add("text", preset.getSettings().toString()).end();
		}
		return json.end().end().toString();
	}

	private static void addBlock(Json json, TGEffectSettings settings, String block) {
		json.object(null).add("id", block).add("on", settings.isOn(block)).list("controls");
		for (TGEffectSettings.Control control : TGEffectSettings.CONTROLS) {
			if (control.getBlock().equals(block)) {
				json.object(null).add("id", control.getId()).add("unit", control.getUnit()).add("min", control.getMinimum()).add("max", control.getMaximum()).add("step", control.getStep());
				if (control.getOptions().length > 0) {
					json.add("option", settings.getOption(control.getId())).list("options");
					for (String option : control.getOptions()) {
						// captures are too slow for a browser: they are only shown if the song has one
						if (!control.getId().equals("drive.type") || !option.equals(TGEffectSettings.FILE) || settings.getOption(control.getId()).equals(option)) {
							json.add(null, option);
						}
					}
					json.end();
				} else {
					json.add("value", settings.get(control.getId()));
				}
				json.end();
			}
		}
		json.end().end();
	}

	/** @return message for the user if this WAV file can not be the response of a cabinet, empty if it can */
	static String checkCabinet(byte[] data) {
		try {
			TGImpulseResponse.read(data);
			return "";
		} catch (IOException e) {
			return e.getMessage();
		}
	}
}
