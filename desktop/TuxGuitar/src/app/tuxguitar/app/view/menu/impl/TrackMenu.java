// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.app.view.menu.impl;

import app.tuxguitar.app.view.dialog.form.TGFormDialogs;
import app.tuxguitar.editor.action.track.TGToggleTrackDisplayAction;
import app.tuxguitar.app.action.impl.tools.TGOpenAudioTrackDialogAction;
import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.view.menu.TGMenuItem;
import app.tuxguitar.app.action.impl.track.TGGoFirstTrackAction;
import app.tuxguitar.app.action.impl.track.TGGoPreviousTrackAction;
import app.tuxguitar.app.action.impl.track.TGGoNextTrackAction;
import app.tuxguitar.app.action.impl.track.TGGoLastTrackAction;
import app.tuxguitar.editor.action.track.TGAddNewTrackAction;
import app.tuxguitar.editor.action.track.TGCloneTrackAction;
import app.tuxguitar.editor.action.track.TGRemoveTrackAction;
import app.tuxguitar.editor.action.track.TGMoveTrackUpAction;
import app.tuxguitar.editor.action.track.TGMoveTrackDownAction;
import app.tuxguitar.editor.action.track.TGChangeTrackSoloAction;
import app.tuxguitar.editor.action.track.TGChangeTrackMuteAction;
import app.tuxguitar.app.action.impl.track.TGToggleLyricEditorAction;
import app.tuxguitar.app.system.icons.TGIconManager;
import app.tuxguitar.app.action.impl.track.TGOpenEffectsDialogAction;
import app.tuxguitar.app.action.impl.track.TGOpenTrackPropertiesDialogAction;
import app.tuxguitar.graphics.control.TGTrackImpl;
import app.tuxguitar.ui.menu.UIMenu;
import app.tuxguitar.ui.menu.UIMenuActionItem;
import app.tuxguitar.ui.menu.UIMenuCheckableItem;

public class TrackMenu extends TGMenuItem {

	private UIMenu menu;
	private UIMenuActionItem first;
	private UIMenuActionItem previous;
	private UIMenuActionItem next;
	private UIMenuActionItem last;
	private UIMenuActionItem addTrack;
	private UIMenuActionItem addInstrumentTrack;
	private UIMenuActionItem cloneTrack;
	private UIMenuActionItem removeTrack;
	private UIMenuActionItem moveUp;
	private UIMenuActionItem moveDown;
	private UIMenuCheckableItem changeSolo;
	private UIMenuCheckableItem changeMute;
	private UIMenuCheckableItem showScore;
	private UIMenuCheckableItem showTablature;
	private UIMenuActionItem audioTrack;
	private UIMenuActionItem effects;
	private UIMenuActionItem lyrics;
	private UIMenuActionItem properties;

	public TrackMenu(UIMenu menu) {
		this.menu = menu;
	}

	public UIMenu getMenu() {
		return this.menu;
	}

	public void showItems(){
		if(!isDisposed()){
			//--FIRST--
			this.first = this.menu.createActionItem();
			this.first.addSelectionListener(this.createActionProcessor(TGGoFirstTrackAction.NAME));

			//--PREVIOUS--
			this.previous = this.menu.createActionItem();
			this.previous.addSelectionListener(this.createActionProcessor(TGGoPreviousTrackAction.NAME));

			//--NEXT--
			this.next = this.menu.createActionItem();
			this.next.addSelectionListener(this.createActionProcessor(TGGoNextTrackAction.NAME));

			//--LAST--
			this.last = this.menu.createActionItem();
			this.last.addSelectionListener(this.createActionProcessor(TGGoLastTrackAction.NAME));

			//--SEPARATOR--
			this.menu.createSeparator();

			//--ADD TRACK--
			this.addTrack = this.menu.createActionItem();
			this.addTrack.addSelectionListener(this.createActionProcessor(TGAddNewTrackAction.NAME));

			this.addInstrumentTrack = this.menu.createActionItem();
			this.addInstrumentTrack.addSelectionListener(this.createActionProcessor(TGFormDialogs.ADD_INSTRUMENT_TRACK.getActionName()));

			//--CLONE TRACK--
			this.cloneTrack = this.menu.createActionItem();
			this.cloneTrack.addSelectionListener(this.createActionProcessor(TGCloneTrackAction.NAME));

			//--REMOVE TRACK--
			this.removeTrack = this.menu.createActionItem();
			this.removeTrack.addSelectionListener(this.createActionProcessor(TGRemoveTrackAction.NAME));

			//--SEPARATOR--
			this.menu.createSeparator();

			//--MOVE UP--
			this.moveUp = this.menu.createActionItem();
			this.moveUp.addSelectionListener(this.createActionProcessor(TGMoveTrackUpAction.NAME));

			//--MOVE DOWN--
			this.moveDown = this.menu.createActionItem();
			this.moveDown.addSelectionListener(this.createActionProcessor(TGMoveTrackDownAction.NAME));

			//--SEPARATOR--
			this.menu.createSeparator();

			//--SOLO--
			this.changeSolo = this.menu.createCheckItem();
			this.changeSolo.addSelectionListener(this.createActionProcessor(TGChangeTrackSoloAction.NAME));

			//--MUTE--
			this.changeMute = this.menu.createCheckItem();
			this.changeMute.addSelectionListener(this.createActionProcessor(TGChangeTrackMuteAction.NAME));

			//--SCORE AND TABLATURE--
			this.showScore = this.menu.createCheckItem();
			this.showScore.addSelectionListener(this.createActionProcessor(TGToggleTrackDisplayAction.NAME_SCORE));
			this.showTablature = this.menu.createCheckItem();
			this.showTablature.addSelectionListener(this.createActionProcessor(TGToggleTrackDisplayAction.NAME_TABLATURE));

			//--SEPARATOR--
			this.menu.createSeparator();

			//--AUDIO TRACK--
			this.audioTrack = this.menu.createActionItem();
			this.audioTrack.addSelectionListener(this.createActionProcessor(TGOpenAudioTrackDialogAction.NAME));

			//--EFFECTS--
			this.effects = this.menu.createActionItem();
			this.effects.addSelectionListener(this.createActionProcessor(TGOpenEffectsDialogAction.NAME));

			//--LYRICS--
			this.lyrics = this.menu.createActionItem();
			this.lyrics.addSelectionListener(this.createActionProcessor(TGToggleLyricEditorAction.NAME));

			//--PROPERTIES--
			this.properties = this.menu.createActionItem();
			this.properties.addSelectionListener(this.createActionProcessor(TGOpenTrackPropertiesDialogAction.NAME));

			this.loadIcons();
			this.loadProperties();
		}
	}

	public void loadProperties(){
		if(!isDisposed()){
			setMenuItemTextAndAccelerator(this.first, "track.first", TGGoFirstTrackAction.NAME);
			setMenuItemTextAndAccelerator(this.previous, "track.previous", TGGoPreviousTrackAction.NAME);
			setMenuItemTextAndAccelerator(this.next, "track.next", TGGoNextTrackAction.NAME);
			setMenuItemTextAndAccelerator(this.last, "track.last", TGGoLastTrackAction.NAME);
			setMenuItemTextAndAccelerator(this.addTrack, "track.add", TGAddNewTrackAction.NAME);
			setMenuItemTextAndAccelerator(this.addInstrumentTrack, TGFormDialogs.ADD_INSTRUMENT_TRACK.getKey(), TGFormDialogs.ADD_INSTRUMENT_TRACK.getActionName());
			setMenuItemTextAndAccelerator(this.cloneTrack, "track.clone", TGCloneTrackAction.NAME);
			setMenuItemTextAndAccelerator(this.removeTrack, "track.remove", TGRemoveTrackAction.NAME);
			setMenuItemTextAndAccelerator(this.moveUp, "track.move-up", TGMoveTrackUpAction.NAME);
			setMenuItemTextAndAccelerator(this.moveDown, "track.move-down", TGMoveTrackDownAction.NAME);
			setMenuItemTextAndAccelerator(this.changeSolo, "track.solo", TGChangeTrackSoloAction.NAME);
			setMenuItemTextAndAccelerator(this.changeMute, "track.mute", TGChangeTrackMuteAction.NAME);
			setMenuItemTextAndAccelerator(this.showScore, TGToggleTrackDisplayAction.NAME_SCORE, TGToggleTrackDisplayAction.NAME_SCORE);
			setMenuItemTextAndAccelerator(this.showTablature, TGToggleTrackDisplayAction.NAME_TABLATURE, TGToggleTrackDisplayAction.NAME_TABLATURE);
			setMenuItemTextAndAccelerator(this.audioTrack, "audio-track", TGOpenAudioTrackDialogAction.NAME);
			setMenuItemTextAndAccelerator(this.effects, "amp-effects.menu", TGOpenEffectsDialogAction.NAME);
			setMenuItemTextAndAccelerator(this.lyrics, "track.lyrics", TGToggleLyricEditorAction.NAME);
			setMenuItemTextAndAccelerator(this.properties, "track.properties", TGOpenTrackPropertiesDialogAction.NAME);
		}
	}

	public void update(){
		if(!isDisposed()){
			TGTrackImpl track = TuxGuitar.getInstance().getTablatureEditor().getTablature().getCaret().getTrack();
			int tracks = track.getSong().countTracks();
			boolean isFirst = (track.getNumber() == 1);
			boolean isLast = (track.getNumber() == tracks);
			boolean running = TuxGuitar.getInstance().getPlayer().isRunning();
			this.first.setEnabled(!isFirst);
			this.previous.setEnabled(!isFirst);
			this.next.setEnabled(!isLast);
			this.last.setEnabled(!isLast);
			this.addTrack.setEnabled(!running);
			this.addInstrumentTrack.setEnabled(!running);
			this.cloneTrack.setEnabled(!running);
			this.removeTrack.setEnabled(!running);
			this.moveUp.setEnabled(!running && tracks > 1);
			this.moveDown.setEnabled(!running && tracks > 1);
			this.changeSolo.setChecked(track.isSolo());
			this.changeMute.setChecked(track.isMute());
			this.showScore.setChecked(track.isScoreVisible());
			this.showScore.setEnabled(!running);
			this.showTablature.setChecked(track.isTablatureVisible());
			this.showTablature.setEnabled(!running);
			this.properties.setEnabled(!running);
		}
	}

	public void loadIcons(){
		this.first.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.TRACK_FIRST));
		this.previous.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.TRACK_PREVIOUS));
		this.next.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.TRACK_NEXT));
		this.last.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.TRACK_LAST));
		this.addTrack.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.TRACK_ADD));
		this.cloneTrack.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.TRACK_CLONE));
		this.removeTrack.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.TRACK_REMOVE));
		this.moveUp.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.ARROW_UP));
		this.moveDown.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.ARROW_DOWN));
		this.changeSolo.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.TRACK_SOLO));
		this.changeMute.setImage(TuxGuitar.getInstance().getIconManager().getImageByName(TGIconManager.TRACK_MUTE));
	}

	public boolean isDisposed(){
		return (this.menu == null || this.menu.isDisposed());
	}

	public void dispose(){
		if(!isDisposed()){
			this.menu.dispose();
		}
	}
}
