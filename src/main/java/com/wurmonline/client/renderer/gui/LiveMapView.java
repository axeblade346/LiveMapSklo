package com.wurmonline.client.renderer.gui;

import org.gotti.wurmonline.clientmods.livehudmap.LiveMap;

import com.wurmonline.client.renderer.backend.Queue;

public class LiveMapView extends FlexComponent {

	private final LiveMap liveMap;

	LiveMapView(String name, LiveMap liveMap, int width, int height) {
		super(name);
		this.liveMap = liveMap;   // before setInitialSize: that already calls componentResized
		setInitialSize(width, height, false);
	}

	/** the map is square: the shorter side of the space it gets */
	int side() {
		return Math.max(1, Math.min(width, height));
	}

	@Override
	void componentResized() {
		super.componentResized();
		if (liveMap != null) liveMap.setSize(side());
	}

	@Override
	protected void renderComponent(Queue queue, float alpha) {
		super.renderComponent(queue, alpha);
		liveMap.setSize(side());
		liveMap.update(x, y);
		liveMap.render(queue, 0.0F, 0.0F, 1.0F);
	}
}
