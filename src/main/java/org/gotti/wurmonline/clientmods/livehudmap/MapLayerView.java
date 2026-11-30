package org.gotti.wurmonline.clientmods.livehudmap;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import org.gotti.wurmonline.clientmods.livehudmap.renderer.MapRenderer;
import org.gotti.wurmonline.clientmods.livehudmap.renderer.RenderType;

import com.wurmonline.client.game.PlayerPosition;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.PickData;

public class MapLayerView {

	/** closest zoom: 4 x 4 tiles */
	public static final int MIN_VIEW = 4;

	private RenderType type;

	private MapRenderer renderer;

	/** index in levels(): 0 = most zoomed out */
	private int level;

	private World world;

	public MapLayerView(World world, RenderType renderType) {
		this.world = world;
		this.type = renderType;
		this.renderer = this.type.createMapRenderer(world);
		this.level = renderType == RenderType.CAVE ? 1 : 0;   // cave opens at 32 tiles; zoom out once for 64
		clampLevel();
	}

	/**
	 * Zoom levels in tiles across: the whole area the client has (256 surface, 128 with hiResMap=false,
	 * 64 in caves), halved each step, ending at 4 x 4.
	 * Surface 256, 128, 64, 32, 16, 8, 4 - cave 64, 32, 16, 8, 4.
	 */
	static List<Integer> levels(int max) {
		List<Integer> out = new ArrayList<>();
		int sz = Math.max(max, MIN_VIEW);
		while (sz > MIN_VIEW) {
			out.add(sz);
			if (sz / 2 < MIN_VIEW) break;
			sz /= 2;
		}
		out.add(MIN_VIEW);
		return out;
	}

	private List<Integer> levels() {
		return levels(type.getMapSize());
	}

	private void clampLevel() {
		level = Math.max(0, Math.min(level, levels().size() - 1));
	}

	public void zoomIn() {
		if (level < levels().size() - 1) level++;
	}

	public void zoomOut() {
		if (level > 0) level--;
	}

	/** map width in tiles at the current zoom */
	public int getViewSize() {
		return levels().get(level);
	}

	/** 1 = most zoomed out */
	public int getZoom() {
		return level + 1;
	}

	public RenderType getType() {
		return type;
	}

	/** top-down views, where screen position = tile position (not the tilted 3D view) */
	public boolean isTopDown() {
		return type != RenderType.ISOMETRIC;
	}

	public BufferedImage render(int px, int py) {
		int sz = getViewSize();
		return renderer.createMapDump(px - sz / 2, py - sz / 2, sz, sz, px, py);
	}

	public void setRenderer(RenderType renderType) {
		if (renderType != type) {
			int was = getViewSize();
			type = renderType;
			renderer = type.createMapRenderer(world);
			// keep the same area where the new view has it
			List<Integer> l = levels();
			level = l.size() - 1;
			for (int i = 0; i < l.size(); i++) {
				if (l.get(i) <= was) { level = i; break; }
			}
		}
	}

	public void pick(PickData pickData, float xMouse, float yMouse) {
		final int sz = getViewSize();
		final PlayerPosition pos = this.world.getPlayer().getPos();
		final int ox = Math.max(0, pos.getTileX() - sz / 2), oy = Math.max(0, pos.getTileY() - sz / 2);
		renderer.pick(pickData, xMouse, yMouse, sz, sz, ox + sz / 2, oy + sz / 2);
	}

}
