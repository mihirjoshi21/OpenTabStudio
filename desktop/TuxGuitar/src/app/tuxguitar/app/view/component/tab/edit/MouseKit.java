// Modified for OpenTabStudio on 2026-12-31. The original file is part of TuxGuitar.
package app.tuxguitar.app.view.component.tab.edit;

import app.tuxguitar.document.TGDocumentContextAttributes;
import app.tuxguitar.editor.action.measure.TGSetMeasureWidthAction;
import app.tuxguitar.graphics.control.TGMeasureImpl;
import app.tuxguitar.app.TuxGuitar;
import app.tuxguitar.app.action.impl.edit.tablature.TGMouseClickAction;
import app.tuxguitar.app.action.impl.edit.tablature.TGMouseExitAction;
import app.tuxguitar.app.action.impl.edit.tablature.TGMouseMoveAction;
import app.tuxguitar.app.action.impl.layout.TGSetLayoutScaleDecrementAction;
import app.tuxguitar.app.action.impl.layout.TGSetLayoutScaleIncrementAction;
import app.tuxguitar.app.action.impl.selector.TGStartDragSelectionAction;
import app.tuxguitar.app.action.impl.selector.TGUpdateDragSelectionAction;
import app.tuxguitar.app.action.listener.gui.TGActionProcessingListener;
import app.tuxguitar.editor.TGEditorManager;
import app.tuxguitar.editor.action.TGActionProcessor;
import app.tuxguitar.player.base.MidiPlayer;
import app.tuxguitar.ui.event.*;
import app.tuxguitar.ui.resource.UIPosition;
import app.tuxguitar.util.TGContext;

public class MouseKit implements UIMouseDownListener, UIMouseUpListener, UIMouseDragListener, UIMouseMoveListener, UIMouseExitListener, UIMenuShowListener, UIMenuHideListener, UIZoomListener {

	private EditorKit kit;
	private UIPosition position;
	private UIPosition startPosition;
	private boolean menuOpen;
	private TGMeasureImpl resizedMeasure;
	private AutoScroll autoScroll;

	public MouseKit(EditorKit kit){
		this.kit = kit;
		this.position = new UIPosition(0,0);
		this.menuOpen = false;
		this.autoScroll = new AutoScroll(kit.getTablature().getContext());
	}

	public AutoScroll getAutoScroll() {
		return this.autoScroll;
	}

	public Float getStartPositionX() {
		return this.startPosition == null ? null : this.startPosition.getX();
	}
	
	public boolean isBusy() {
		TGContext context = this.kit.getTablature().getContext();
		return (TGEditorManager.getInstance(context).isLocked() || MidiPlayer.getInstance(context).isRunning());
	}

	public void executeAction(String actionId, UIPosition position, UIEvent event, boolean byPassProcessing) {
		TGActionProcessor tgActionProcessor = new TGActionProcessor(this.kit.getTablature().getContext(), actionId);
		tgActionProcessor.setAttribute(EditorKit.ATTRIBUTE_X, position.getX());
		tgActionProcessor.setAttribute(EditorKit.ATTRIBUTE_Y, position.getY());
		tgActionProcessor.setAttribute(TGActionProcessingListener.ATTRIBUTE_BY_PASS, byPassProcessing);
		tgActionProcessor.process();
	}

	public void onMouseDown(UIMouseEvent event) {
		if (event.getButton() == 2) {
			this.autoScroll.press(event.getPosition());
		} else if (this.autoScroll.isActive()) {
			// this click only stops scrolling
			this.autoScroll.stop();
		} else if (event.getButton() == 1) {
			this.position.set(event.getPosition());
			this.startPosition = this.position.clone();
			this.resizedMeasure = (this.kit.isDesignMode() && !this.isBusy() ? this.kit.findMeasureByEnd(this.position.getX(), this.position.getY()) : null);
			if (this.resizedMeasure != null) {
				return;
			}
			if (event.isShiftDown()) {
				this.executeAction(TGUpdateDragSelectionAction.NAME, this.position.clone(), event, false);
			} else {
				this.executeAction(TGStartDragSelectionAction.NAME, this.position.clone(), event, false);
			}
		}
	}

	public void onMouseUp(UIMouseEvent event) {
		if (event.getButton() == 2) {
			this.autoScroll.release();
		} else if (event.getButton() == 1 && this.startPosition == null) {
			return;
		} else if (event.getButton() == 1 && this.resizedMeasure != null) {
			this.resizeMeasure();
			this.startPosition = null;
			this.resizedMeasure = null;
		} else if (event.getButton() == 1) {
			this.startPosition = null;
			this.executeAction(TGMouseClickAction.NAME, this.position.clone(), event, false);
		}
	}

	private void resizeMeasure() {
		float move = this.position.getX() - this.startPosition.getX();
		if (move != 0) {
			TGActionProcessor tgActionProcessor = new TGActionProcessor(this.kit.getTablature().getContext(), TGSetMeasureWidthAction.NAME);
			tgActionProcessor.setAttribute(TGDocumentContextAttributes.ATTRIBUTE_HEADER, this.resizedMeasure.getHeader());
			tgActionProcessor.setAttribute(TGSetMeasureWidthAction.ATTRIBUTE_PERCENT, this.resizedMeasure.getWidthPercentAfterMove(this.kit.getTablature().getViewLayout(), move));
			tgActionProcessor.process();
		}
	}

	public void onMouseDrag(UIMouseEvent event) {
		this.autoScroll.drag(event.getPosition());
		if (this.startPosition != null) {
			this.position.set(this.startPosition);
			this.position.add(event.getPosition());
			if (this.resizedMeasure != null) {
				return;
			}
			this.executeAction(TGUpdateDragSelectionAction.NAME, this.position.clone(), event, false);
		}
	}

	public void onMouseMove(UIMouseEvent event) {
		if (this.autoScroll.isActive()) {
			this.autoScroll.move(event.getPosition());
			return;
		}
		if(!this.menuOpen && this.kit.isMouseEditionAvailable() && !this.isBusy()){
			this.executeAction(TGMouseMoveAction.NAME, event.getPosition().clone(), event, true);
		}
	}

	public void onMouseExit(UIMouseEvent event) {
		if(!this.menuOpen && this.kit.isMouseEditionAvailable()) {
			this.executeAction(TGMouseExitAction.NAME, event.getPosition().clone(), event, true);
		}
	}

	public void onMenuShow(UIMenuEvent event) {
		this.menuOpen = true;
	}

	public void onMenuHide(UIMenuEvent event) {
		this.menuOpen = false;
		TuxGuitar.getInstance().updateCache(true);
	}

	public void onZoom(UIZoomEvent event) {
		if( event.getValue() > 0 ) {
			new TGActionProcessor(this.kit.getTablature().getContext(), TGSetLayoutScaleIncrementAction.NAME).process();
		} else {
			new TGActionProcessor(this.kit.getTablature().getContext(), TGSetLayoutScaleDecrementAction.NAME).process();
		}
	}
}
