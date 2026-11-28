package org.gotti.wurmonline.clientmods.livehudmap;

import java.awt.image.BufferedImage;

import org.gotti.wurmonline.clientmods.livehudmap.renderer.MapRenderer;
import org.gotti.wurmonline.clientmods.livehudmap.renderer.RenderType;

import com.wurmonline.client.game.PlayerPosition;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.PickData;
import com.wurmonline.math.FastMath;

public class MapLayerView {
	
	private RenderType type;
	
	private MapRenderer renderer;
	
	private int zoom;

	private World world;

	public MapLayerView(World world, RenderType renderType) {
		this.world = world;
		this.type = renderType;
		this.zoom = renderType == RenderType.CAVE ? 2 : 1;   // cave opens at 32 tiles; zoom out once for 64
		this.renderer = this.type.createMapRenderer(world);
	}
	
	public void zoomIn() {
		if (type.getMapSize() / zoom > 4) {
			zoom *= 2;
		}
	}
	
	public void zoomOut() {
		if (zoom > 1) {
			zoom /= 2;
		}
	}

	/** map width in tiles at the current zoom */
	public int getViewSize() {
		return type.getMapSize() / zoom;
	}

	/** 1 = most zoomed out */
	public int getZoom() {
		return zoom;
	}

	public RenderType getType() {
		return type;
	}

	/** top-down views, where screen position = tile position (not the tilted 3D view) */
	public boolean isTopDown() {
		return type != RenderType.ISOMETRIC;
	}

	public BufferedImage render(int px, int py) {
		int sz = type.getMapSize() / zoom;
		return renderer.createMapDump(px - sz / 2, py - sz / 2, sz, sz, px, py);
	}

	public void setRenderer(RenderType renderType) {
		if (renderType != type) {
			type = renderType;
			renderer = type.createMapRenderer(world);
			if (type.getMapSize() / zoom < 4) {
				zoom = FastMath.nearestPowerOfTwo(type.getMapSize() / 4);
			}
			if (zoom == 0) {
				zoom = 1;
			}
		}
	}
	
	public void pick(PickData pickData, float xMouse, float yMouse) {
		final int sz = this.type.getMapSize() / this.zoom;
		final PlayerPosition pos = this.world.getPlayer().getPos();
		final int ox = Math.max(0, pos.getTileX() - sz / 2), oy = Math.max(0, pos.getTileY() - sz / 2);
		renderer.pick(pickData, xMouse, yMouse, sz, sz, ox + sz / 2, oy + sz / 2);
	}
	
}
