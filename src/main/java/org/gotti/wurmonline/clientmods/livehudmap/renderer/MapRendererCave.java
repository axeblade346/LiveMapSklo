package org.gotti.wurmonline.clientmods.livehudmap.renderer;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Random;

import com.wurmonline.client.game.CaveDataBuffer;
import com.wurmonline.client.renderer.PickData;
import com.wurmonline.mesh.Tiles.Tile;

import org.gotti.wurmonline.clientmods.livehudmap.DeedData;
import org.gotti.wurmonline.clientmods.livehudmap.LiveHudMapMod;
import org.gotti.wurmonline.clientmods.livehudmap.Skills;
import com.wurmonline.mesh.Tiles;

public class MapRendererCave extends AbstractCaveRenderer {

	/** distance (in tiles, diagonal steps count 1) from each tile of the last drawn area to the nearest open cave tile */
	private int[] dist = new int[0];
	private int distX, distY, distW, distR;

	public MapRendererCave(CaveDataBuffer buffer) {
		super(buffer);
	}

	@Override
	public BufferedImage createMapDump(int xo, int yo, int lWidth, int lHeight, int px, int py) {
		if (yo < 0)
			yo = 0;
		if (xo < 0)
			xo = 0;

		final BufferedImage bi2 = new BufferedImage(lWidth, lWidth, BufferedImage.TYPE_INT_RGB);
		final float[] data = new float[lWidth * lWidth * 3];
		computeDistances(xo, yo, lWidth);

		for (int x = 0; x < lWidth; x++) {
			for (int y = lWidth - 1; y >= 0; y--) {

				final short height = getHeight(x + xo, y + yo);
				final int tx = x + xo;
				final int ty = y + yo;
				Tile tile = getEffectiveTileType(x + xo, y + yo);

				final Color color;
				if (tile != null) {
					color = CaveColors.getColorFor(tile);
				}
				else {
					color = CaveColors.getColorFor(Tile.TILE_CAVE);
				}
				int r = color.getRed();
				int g = color.getGreen();
				int b = color.getBlue();
				
				
				if ( ( height < 0 && tile == Tile.TILE_CAVE ) || (  height < 0 && tile == Tile.TILE_CAVE_FLOOR_REINFORCED ) ) {
					r = (int) (r * 0.2f + 0.4f * 0.4f * 256f);
					g = (int) (g * 0.2f + 0.5f * 0.4f * 256f);
					b = (int) (b * 0.2f + 1.0f * 0.4f * 256f);
				}
				
				if ( DeedData.mShowDeeds )
				{
					if ( DeedData.get(tx, ty) == (byte)1 )
					{
						if ( g <= 215 )
						{
							g = g + 40;
						}
						else
						{
							g = 255;
						}
					}
					else if ( DeedData.get(tx, ty) == (byte)2 )
					{
						if ( r <= 215 )
						{
							r = r + 40;
						}
						else
						{
							r = 255;
						}
						if ( r == 255 )
						{
							if ( b <= 225 )
							{
								b = b + 30;
							}
							else
							{
								b = 255;
							}
						}
					}
				}
				
				if (px == x + xo && py == y + yo) {
					r = Color.RED.getRed();
					g = 0;
					b = 0;
				}

				data[(x + y * lWidth) * 3 + 0] = r;
				data[(x + y * lWidth) * 3 + 1] = g;
				data[(x + y * lWidth) * 3 + 2] = b;
			}
		}

		bi2.getRaster().setPixels(0, 0, lWidth, lWidth, data);
		return bi2;
	}
	
	/** ores, sandstone, rock salt, marble and slate beyond the prospecting range of an open tile show as plain rock */
	private Tile getEffectiveTileType(int x, int y) {
		Tile tile = getTileType(x, y);
		if (isDetail(tile) && !inRange(x, y)) return Tile.TILE_CAVE_WALL;
		return tile;
	}

	/** the ores and special rock the map shows in an area (within prospecting range), as y << 32 | x */
	public java.util.List<Long> shownVeins(int xo, int yo, int w) {
		java.util.List<Long> out = new java.util.ArrayList<>();
		computeDistances(xo, yo, w);
		for (int y = Math.max(0, yo); y < yo + w; y++)
			for (int x = Math.max(0, xo); x < xo + w; x++)
				if (isDetail(getTileType(x, y)) && inRange(x, y)) out.add((long) y << 32 | x);
		return out;
	}

	/** the walls whose type depends on prospecting */
	private static boolean isDetail(Tile t) {
		return t != null && (t.isOreCave() || t == Tile.TILE_CAVE_WALL_SANDSTONE || t == Tile.TILE_CAVE_WALL_ROCKSALT
				|| t == Tile.TILE_CAVE_WALL_MARBLE || t == Tile.TILE_CAVE_WALL_SLATE);
	}

	/** a mined-out tile: floor, reinforced or prepared floor, paved floor, cave exit or mine door */
	private boolean isOpen(Tile t) {
		return isTunnel(t) || (t != null && Tiles.isMineDoor(t));
	}

	/** within the prospecting range of an open tile (the open tile itself is 0, diagonal steps count 1) */
	private boolean inRange(int x, int y) {
		int r = Skills.oreRange();
		if (r == distR && x >= distX && y >= distY && x < distX + distW && y < distY + distW) {
			return dist[(y - distY) * distW + (x - distX)] <= r;
		}
		for (int dy = -r; dy <= r; dy++)
			for (int dx = -r; dx <= r; dx++)
				if (isOpen(getTileType(x + dx, y + dy))) return true;
		return false;
	}

	/** distance to the nearest open tile for the drawn area plus a margin of the range (two passes, 8 neighbours) */
	private void computeDistances(int xo, int yo, int w) {
		int r = Skills.oreRange(), W = w + 2 * r, x0 = xo - r, y0 = yo - r, inf = Integer.MAX_VALUE / 2;
		int[] d = new int[W * W];
		for (int y = 0; y < W; y++)
			for (int x = 0; x < W; x++)
				d[y * W + x] = isOpen(getTileType(x0 + x, y0 + y)) ? 0 : inf;
		for (int y = 0; y < W; y++)
			for (int x = 0; x < W; x++) {
				int i = y * W + x, v = d[i];
				if (x > 0) v = Math.min(v, d[i - 1] + 1);
				if (y > 0) {
					v = Math.min(v, d[i - W] + 1);
					if (x > 0) v = Math.min(v, d[i - W - 1] + 1);
					if (x < W - 1) v = Math.min(v, d[i - W + 1] + 1);
				}
				d[i] = v;
			}
		for (int y = W - 1; y >= 0; y--)
			for (int x = W - 1; x >= 0; x--) {
				int i = y * W + x, v = d[i];
				if (x < W - 1) v = Math.min(v, d[i + 1] + 1);
				if (y < W - 1) {
					v = Math.min(v, d[i + W] + 1);
					if (x < W - 1) v = Math.min(v, d[i + W + 1] + 1);
					if (x > 0) v = Math.min(v, d[i + W - 1] + 1);
				}
				d[i] = v;
			}
		dist = d; distX = x0; distY = y0; distW = W; distR = r;
	}

	private boolean isTunnel(int x, int y) {
		Tile tileType = getTileType(x, y);
		return isTunnel(tileType);
	}

	private boolean isTunnel(Tile tileType) {
		if (tileType == null) {
			return false;
		}
		return tileType == Tile.TILE_CAVE || tileType == Tile.TILE_CAVE_EXIT || tileType.isReinforcedFloor() || tileType.isRoad();
	}

	private int getQl(int x ,int y ,int sz){
		Random r = new Random();
		r.setSeed((x + y * sz) * 789221L);
		return 20 + r.nextInt(80);
	}

	@Override
	public void pick(PickData pickData, float xMouse, float yMouse, int width, int height, int px, int py) {
		final int ox = px + (int)(xMouse * width) - width / 2;
		final int oy = py + (int)(yMouse * height) - height / 2;
		final Tile tile = getEffectiveTileType(ox, oy);
		if (!isTunnel(tile)) {
			// quality only within the prospecting range of an open tile, shown as prospecting allows
			boolean known = LiveHudMapMod.serverSize > 0 && inRange(ox, oy);
			pickData.addText(tile.getName().replace(" wall", "").replace(" vein", "") +
					(known ? Skills.qualityText(getQl(ox, oy, LiveHudMapMod.serverSize)) : ""));
		}
	}
}
