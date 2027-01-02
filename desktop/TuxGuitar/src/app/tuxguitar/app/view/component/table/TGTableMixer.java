// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.app.view.component.table;

import java.util.ArrayList;
import java.util.List;

import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.impl.track.TGOpenEffectsDialogAction;
import app.tuxguitar.app.system.config.TGConfigKeys;
import app.tuxguitar.app.system.config.TGConfigManager;
import app.tuxguitar.app.util.TGContinousControlSelectionListener;
import app.tuxguitar.app.util.TGContinuousControl;
import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.editor.action.channel.TGUpdateChannelAction;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.player.effects.TGEffectPreset;
import app.tuxguitar.player.effects.TGEffectSettings;
import app.tuxguitar.song.managers.TGSongManager;
import app.tuxguitar.song.models.TGChannel;
import app.tuxguitar.song.models.TGSong;
import app.tuxguitar.ui.UIFactory;
import app.tuxguitar.ui.event.UISelectionEvent;
import app.tuxguitar.ui.event.UISelectionListener;
import app.tuxguitar.ui.layout.UITableLayout;
import app.tuxguitar.ui.widget.UIButton;
import app.tuxguitar.ui.widget.UIContainer;
import app.tuxguitar.ui.widget.UIControl;
import app.tuxguitar.ui.widget.UILabel;
import app.tuxguitar.ui.widget.UIPanel;
import app.tuxguitar.ui.widget.UIScale;
import app.tuxguitar.ui.widget.UIScrollBarPanel;
import app.tuxguitar.util.TGContext;

public class TGTableMixer {
	private TGContext context;
	private UIPanel panel;
	private UITableLayout layout;
	private UIFactory uiFactory;
	private List<VolumeControl> volumeControls;
	private PlayerVolumeControl masterControl;
	private PlayerVolumeControl metronomeControl;

	public TGTableMixer(UIScrollBarPanel parent, UIFactory uiFactory, TGContext context) {
		this.uiFactory = uiFactory;
		this.context = context;
		this.panel = this.uiFactory.createPanel(parent, true);
		this.layout = new UITableLayout();
		this.panel.setLayout(layout);
		this.volumeControls = new ArrayList<VolumeControl>();
	}

	public void update(TGSong song) {
		TGSongManager songManager = TuxGuitar.getInstance().getSongManager();

		// list of channels present in song
		List<TGChannel> newChannels = new ArrayList<TGChannel>();
		for(int nTrack = 0; nTrack < song.countTracks(); nTrack ++){
			int channelId = song.getTrack(nTrack).getChannelId();
			TGChannel channel = songManager.getChannel(song, channelId);
			if (!newChannels.contains(channel) && channel!=null) {
				newChannels.add(channel);
			}
		}

		// need to update list of volume controls?
		boolean listControlChanged = (newChannels.size() != this.volumeControls.size());
		if (!listControlChanged) {
			for (int i=0; i<this.volumeControls.size(); i++) {
				if (!newChannels.get(i).equals(this.volumeControls.get(i).getChannel())) {
					listControlChanged = true;
				}
			}
		}

		if (listControlChanged) {
			// recreate everything
			for (UIControl control : this.panel.getChildren()) {
				control.dispose();
			}
			this.volumeControls.clear();
			int nRow = 1;
			for(TGChannel channel : newChannels) {
				VolumeControl volumeControl = new VolumeControl(channel, context, this.uiFactory, this.panel);
				this.layout.set(volumeControl.getLabel(), nRow,1, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_CENTER, false, false, 1,1, null, null, null);
				this.layout.set(volumeControl.getScale(), UITableLayout.MAXIMUM_PACKED_WIDTH, 80f);
				this.layout.set(volumeControl.getScale(), nRow,2, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_CENTER, false, false, 1,1, null, null, null);
				this.layout.set(volumeControl.getEffectsButton(), nRow, 3, UITableLayout.ALIGN_CENTER, UITableLayout.ALIGN_CENTER, false, false, 1, 1, null, null, 0f);
				nRow++;
				this.volumeControls.add(volumeControl);
			}
			this.createPlayerControls();
			this.panel.layout();
		}
		else {
			// unchanged list of controls, just update volumes
			for (VolumeControl control : this.volumeControls) {
				control.updateVolume();
				control.updateEffects();
			}
		}
		if (this.masterControl != null) {
			this.masterControl.update();
			this.metronomeControl.update();
		}
	}

	/** volumes which are not part of the song */
	private void createPlayerControls() {
		final MidiPlayer player = MidiPlayer.getInstance(this.context);
		this.masterControl = new PlayerVolumeControl(1, "mixer.master-volume", MidiPlayer.MAX_VOLUME, 100 / MidiPlayer.MAX_VOLUME, TGConfigKeys.PLAYER_VOLUME) {
			int get() {
				return player.getVolume();
			}
			void set(int value) {
				player.setVolume(value);
			}
		};
		this.metronomeControl = new PlayerVolumeControl(2, "mixer.metronome-volume", 100, 1, TGConfigKeys.PLAYER_METRONOME_VOLUME) {
			int get() {
				return player.getMetronomeVolume();
			}
			void set(int value) {
				player.setMetronomeVolume(value);
			}
		};
	}

	public void updateInstrumentsNames() {
		for (VolumeControl control : this.volumeControls) {
			control.instrumentLabel.setText(control.getChannel().getName());
			control.updateEffects();
		}
		if (this.masterControl != null) {
			this.masterControl.loadProperties();
			this.metronomeControl.loadProperties();
		}
	}

	private abstract class PlayerVolumeControl implements TGContinuousControl {
		private final UILabel label;
		private final UIScale scale;
		private final String textKey;
		private final int percentPerUnit;

		PlayerVolumeControl(int row, String textKey, int maximum, int percentPerUnit, final String configKey) {
			this.textKey = textKey;
			this.percentPerUnit = percentPerUnit;
			this.label = uiFactory.createLabel(panel);
			this.scale = uiFactory.createHorizontalScale(panel);
			this.scale.setMinimum(0);
			this.scale.setMaximum(maximum);
			this.update();
			this.loadProperties();
			final TGContinousControlSelectionListener listener = new TGContinousControlSelectionListener(this, 150);
			this.scale.addSelectionListener(new UISelectionListener() {
				@Override
				public void onSelect(UISelectionEvent event) {
					updateToolTip();
					TGConfigManager.getInstance(context).setValue(configKey, scale.getValue());
					listener.onSelect(event);
				}
			});
			layout.set(this.label, row, 4, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_CENTER, false, false, 1, 1, null, null, null);
			layout.set(this.scale, UITableLayout.MAXIMUM_PACKED_WIDTH, 80f);
			layout.set(this.scale, row, 5, UITableLayout.ALIGN_RIGHT, UITableLayout.ALIGN_CENTER, false, false, 1, 1, null, null, null);
		}

		abstract int get();

		abstract void set(int value);

		void update() {
			if (this.scale.getValue() != this.get()) {
				this.scale.setValue(this.get());
			}
			this.updateToolTip();
		}

		void loadProperties() {
			this.label.setText(TuxGuitar.getProperty(this.textKey));
		}

		private void updateToolTip() {
			this.scale.setToolTipText(this.scale.getValue() * this.percentPerUnit + "%");
		}

		@Override
		public void doActionWhenStable() {
			this.set(this.scale.getValue());
		}

		@Override
		public TGContext getContext() {
			return context;
		}
	}

	private class VolumeControl implements TGContinuousControl {
		private UIScale volumeScale;
		private UILabel instrumentLabel;
		private UIButton effectsButton;
		private TGChannel channel;
		private TGContext context;
		private TGContinousControlSelectionListener volumeListener;

		VolumeControl(TGChannel channel, TGContext context, UIFactory uiFactory, UIContainer parent) {
			this.channel=channel;
			this.context = context;

			this.instrumentLabel = uiFactory.createLabel(parent);
			this.instrumentLabel.setText(channel.getName());

			this.volumeScale = uiFactory.createHorizontalScale(parent);
			this.volumeScale.setMinimum(TGChannel.MIN_VOLUME);
			this.volumeScale.setMaximum(TGChannel.MAX_VOLUME);
			this.volumeScale.setValue(channel.getVolume());
			updateToolTipText();

			this.volumeScale.addSelectionListener(new UISelectionListener() {
				@Override
				public void onSelect(UISelectionEvent event) {
					VolumeControl.this.updateToolTipText();
					volumeListener.onSelect(null);
				}
			});
			volumeListener = new TGContinousControlSelectionListener(this, 250);

			this.effectsButton = uiFactory.createButton(parent);
			this.effectsButton.addSelectionListener(new UISelectionListener() {
				@Override
				public void onSelect(UISelectionEvent event) {
					TGActionProcessor tgActionProcessor = new TGActionProcessor(VolumeControl.this.context, TGOpenEffectsDialogAction.NAME);
					tgActionProcessor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_CHANNEL, VolumeControl.this.channel);
					tgActionProcessor.process();
				}
			});
			this.updateEffects();
		}

		private void updateToolTipText() {
			int percent = 100*(VolumeControl.this.volumeScale.getValue() - TGChannel.MIN_VOLUME) / (TGChannel.MAX_VOLUME - TGChannel.MIN_VOLUME);
			this.volumeScale.setToolTipText(String.valueOf(percent) + "%");
		}

		TGChannel getChannel() {
			return this.channel;
		}

		UIControl getEffectsButton() {
			return this.effectsButton;
		}

		/** a mark shows that the channel has effects */
		void updateEffects() {
			TGEffectSettings settings = TGEffectSettings.get(this.channel);
			String text = TuxGuitar.getProperty("amp-effects.short") + (settings.isOn() ? " \u2022" : "");
			if (!text.equals(this.effectsButton.getText())) {
				this.effectsButton.setText(text);
			}
			boolean preset = (settings.isOn() && TGEffectPreset.find(settings.getPreset()) != null);
			this.effectsButton.setToolTipText(TuxGuitar.getProperty("amp-effects") + (preset ? ": " + TuxGuitar.getProperty("amp-effects.preset." + settings.getPreset()) : ""));
		}

		UIControl getScale() {
			return this.volumeScale;
		}

		UIControl getLabel() {
			return this.instrumentLabel;
		}

		void updateVolume() {
			this.volumeScale.setValue(this.channel.getVolume());
		}

		@Override
		public void doActionWhenStable() {
			if (channel!=null) {
				short newVolume = (short) (volumeScale.getValue());
				TGActionProcessor tgActionProcessor = new TGActionProcessor(this.context, TGUpdateChannelAction.NAME);
				tgActionProcessor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_SONG, TuxGuitar.getInstance().getDocumentManager().getSong());
				tgActionProcessor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_CHANNEL, channel);
				tgActionProcessor.setAttribute(TGUpdateChannelAction.ATTRIBUTE_BANK, channel.getBank());
				tgActionProcessor.setAttribute(TGUpdateChannelAction.ATTRIBUTE_PROGRAM, channel.getProgram());
				tgActionProcessor.setAttribute(TGUpdateChannelAction.ATTRIBUTE_VOLUME, newVolume);
				tgActionProcessor.setAttribute(TGUpdateChannelAction.ATTRIBUTE_BALANCE, channel.getBalance());
				tgActionProcessor.setAttribute(TGUpdateChannelAction.ATTRIBUTE_CHORUS, channel.getChorus());
				tgActionProcessor.setAttribute(TGUpdateChannelAction.ATTRIBUTE_REVERB, channel.getReverb());
				tgActionProcessor.setAttribute(TGUpdateChannelAction.ATTRIBUTE_PHASER, channel.getPhaser());
				tgActionProcessor.setAttribute(TGUpdateChannelAction.ATTRIBUTE_TREMOLO, channel.getTremolo());
				tgActionProcessor.setAttribute(TGUpdateChannelAction.ATTRIBUTE_NAME, channel.getName());
				tgActionProcessor.process();
			}
		}

		@Override
		public TGContext getContext() {
			return this.context;
		}
	}

}
