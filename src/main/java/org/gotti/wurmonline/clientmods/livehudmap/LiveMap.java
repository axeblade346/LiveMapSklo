package org.gotti.wurmonline.clientmods.livehudmap;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import org.gotti.wurmonline.clientmods.livehudmap.renderer.RenderType;
import org.gotti.wurmunlimited.modloader.ReflectionUtil;

import com.wurmonline.client.game.PlayerPosition;
import com.wurmonline.client.game.TerrainChangeListener;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.PickData;
import com.wurmonline.client.renderer.backend.Queue;
import com.wurmonline.client.renderer.cell.CreatureCellRenderable;
import com.wurmonline.client.renderer.cell.PlayerCellRenderable;
import com.wurmonline.client.renderer.cave.CaveBufferChangeListener;
import com.wurmonline.client.renderer.gui.Renderer;
import com.wurmonline.client.resources.textures.ImageTexture;
import com.wurmonline.client.resources.textures.ImageTextureLoader;
import com.wurmonline.client.resources.textures.PreProcessedTextureData;
import com.wurmonline.client.resources.textures.TextureLoader;

public class LiveMap implements TerrainChangeListener, CaveBufferChangeListener {
	
	private int size;
	private final World world;
	
	private MapLayerView surface;
	private MapLayerView cave;

	private boolean dirty = true;
	private BufferedImage image;
	private ImageTexture texture;

	private int x;
	private int y;
	/** part of the texture the map uses: below 1 when a view that is not a power of two is padded */
	private float uvScale = 1f;
	
	private int px = 0, py = 0;

	/** other players in local range: white dots with a black ring, name on hover */
	public static volatile boolean showPlayers = true;
	/** farm fields marked by a border: ripe (harvest), untended (tend now), only weeds (crop lost) */
	public static volatile boolean showFields = true;
	public static volatile float[] fieldRipeColor = { 1.0f, 0.85f, 0.0f };   // yellow
	public static volatile float[] fieldTendColor = { 1.0f, 0.45f, 0.0f };   // orange
	public static volatile float[] fieldWeedsColor = { 0.45f, 0.25f, 0.05f }; // brown
	/** field marks for the area on screen: {x, y, state} with state 1 ripe, 2 tend, 3 weeds; rebuilt at most once a second */
	private int[][] fieldMarks = new int[0][];
	private long fieldMarksTime = 0;
	private int fieldMarksOx = -1, fieldMarksOy = -1, fieldMarksSz = -1;
	/** black border: "always", "zoomedout" (the 2 most zoomed-out levels) or "never" */
	public static volatile String myBorder = "always";
	public static volatile String playerBorder = "zoomedout";
	/** border colour; null = the inverse (negative) of the dot's colour */
	public static volatile float[] myBorderColor = null;
	public static volatile float[] playerBorderColor = null;
	private ImageTexture dotTexture;
	private final Method preprocessImage;
	
	public LiveMap(World world, int size) {
		this.size = size;
		
		this.world = world;
		
		this.world.getNearTerrainBuffer().addListener(this);
		this.world.getCaveBuffer().addCaveBufferListener(this);
		
		this.surface = new MapLayerView(world, RenderType.FLAT);
		this.cave = new MapLayerView(world, RenderType.CAVE);
		
		try {
			this.preprocessImage = ReflectionUtil.getMethod(TextureLoader.class, "preprocessImage", new Class[] { BufferedImage.class, boolean.class });
		} catch (NoSuchMethodException e) {
			throw new RuntimeException(e);
		}
	}

	public void update(int windowX, int windowY) {
		x = windowX;
		y = windowY;

		DeedData.checkServer(world.getServerName());
		String notice = DeedData.takeNotice();
		if (notice != null && world.getHud() != null) {
			world.getHud().textMessage(":Event", 0.6f, 0.85f, 1.0f, Msg.text(notice));
		}

		PlayerPosition pos = world.getPlayer().getPos();
		if (dirty || px != pos.getTileX() || py != pos.getTileY()) {
			px = pos.getTileX();
			py = pos.getTileY();
			
			image = pad(getLayer().render(px, py));
			if (texture == null) {
				texture = ImageTextureLoader.loadNowrapNearestTexture(image, false);
			} else {
				try {
					PreProcessedTextureData data = ReflectionUtil.callPrivateMethod(TextureLoader.class, preprocessImage, image, true);
					texture.deferInit(data, TextureLoader.Filter.NEAREST, false, false, false);
				} catch (InvocationTargetException | IllegalAccessException | IllegalArgumentException e) {
					throw new RuntimeException(e);
				}
			}
			
			dirty = false;
		}
	}
	
	/** textures work best at power-of-two sizes: pad other sizes and use only the map part */
	private BufferedImage pad(BufferedImage img) {
		int w = img.getWidth();
		int pot = 1;
		while (pot < w) pot <<= 1;
		if (pot == w && img.getHeight() == w) {
			uvScale = 1f;
			return img;
		}
		BufferedImage out = new BufferedImage(pot, pot, BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D g = out.createGraphics();
		g.drawImage(img, 0, 0, null);
		g.dispose();
		uvScale = w / (float) pot;
		return out;
	}

	/** the map's size on screen in pixels (the window can be resized); it covers the same area at any size */
	public void setSize(int size) {
		this.size = Math.max(1, size);
	}

	private MapLayerView getLayer() {
		if (isSurface()) {
			return surface;
		} else {
			return cave;
		}
	}
	
	private MapLayerView getLayer(MapLayer layer) {
		switch (layer) {
		case SURFACE:
			return surface;
		case CAVE:
			return cave;
		}
		throw new IllegalArgumentException(layer.name());
	}
	
	public void setRenderer(MapLayer layer, RenderType renderType) {
		getLayer(layer).setRenderer(renderType);
		dirty = true;
	}
	
	/** deeds were (re)loaded or switched on/off: draw the map again */
	public void setDirty() {
		dirty = true;
	}

	/** the Cave refresh button: ask for the cave again and say so in the Event tab */
	public void refreshCaves() {
		String line = CaveRefresh.start(world);
		if (world.getHud() != null) world.getHud().textMessage(":Event", 0.6f, 0.85f, 1.0f, Msg.text(line));
	}

	public void zoomIn() {
		getLayer().zoomIn();
		dirty = true;
	}

	public void zoomOut() {
		getLayer().zoomOut();
		dirty = true;
	}

	private boolean isSurface() {
		return world.getPlayerLayer() >= 0;
	}
	
	public void render(Queue queue, float textureX, float textureY, float textureScale) {
		float resultX = textureX / this.size;
		float resultY = textureY / this.size;

		if (texture != null) {
			Renderer.texturedQuadAlphaBlend(queue, texture, 1.0f, 1.0f, 1.0f, 1.0f, (float) this.x,
					(float) this.y, (float) this.size, (float) this.size, resultX, resultY, textureScale * uvScale,
					textureScale * uvScale);
			renderPlayers(queue);
		}
	}

	/** a player the game knows about (local range) on the layer you are on */
	private static final class Seen {
		final String name; final float tx, ty; final float[] color;
		Seen(String name, float tx, float ty, float[] color) { this.name = name; this.tx = tx; this.ty = ty; this.color = color; }
	}

	private List<Seen> players() {
		List<Seen> out = new ArrayList<>();
		try {
			Map<Long, CreatureCellRenderable> creatures = world.getServerConnection().getServerConnectionListener().getCreatures();
			String me = world.getPlayer().getPlayerName();
			boolean surface = isSurface();
			for (CreatureCellRenderable c : new ArrayList<>(creatures.values())) {
				if (!(c instanceof PlayerCellRenderable)) continue;
				if ((c.getLayer() >= 0) != surface) continue;
				String name = c.getHoverName();
				if (name == null) name = "?";
				String first = name.trim().split("\\s+")[0];
				if (me != null && first.equalsIgnoreCase(me)) continue;   // you: always the red dot
				out.add(new Seen(name, c.getXPos() / 4f, c.getYPos() / 4f, PlayerColors.get(c, first)));
			}
		} catch (Exception e) {
			// creature list changing while we read it: just skip this frame
		}
		return out;
	}

	private void renderPlayers(Queue queue) {
		MapLayerView layer = getLayer();
		if (!layer.isTopDown()) return;
		if (dotTexture == null) {
			BufferedImage img = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
			img.setRGB(0, 0, 0xFFFFFFFF);
			dotTexture = ImageTextureLoader.loadNowrapNearestTexture(img, false);
		}
		final int sz = layer.getViewSize();
		final int ox = Math.max(0, px - sz / 2), oy = Math.max(0, py - sz / 2);
		final float tile = (float) this.size / sz;                 // one tile = the size of your red dot
		final boolean zoomedOut = layer.getZoom() <= 2;             // the 2 most zoomed-out levels
		if (showFields && isSurface()) renderFields(queue, ox, oy, sz, tile, (zoomedOut ? 1f : 2f) * line());   // as thin as the player border when zoomed out
		if (showPlayers) {
			boolean border = border(playerBorder, zoomedOut);
			for (Seen p : players()) {
				dot(queue, (int) Math.floor(p.tx) - ox, (int) Math.floor(p.ty) - oy, tile, p.color, border, playerBorderColor);
			}
		}
		// you, on top of everyone else (the map picture already has you as a red tile)
		dot(queue, px - ox, py - oy, tile, PlayerColors.myColor, border(myBorder, zoomedOut), myBorderColor);
	}

	/** a field's state from its tile data: 1 ripe, 2 can be tended now, 3 only weeds, 0 nothing to do */
	private static int fieldState(byte data) {
		int age = com.wurmonline.mesh.FieldData.getAge(data);
		if (age == 7) return 3;
		if (age >= 5) return 1;
		return com.wurmonline.mesh.FieldData.isTended(data) ? 0 : 2;
	}

	private void renderFields(Queue queue, int ox, int oy, int sz, float tile, float width) {
		long now = System.currentTimeMillis();
		if (now - fieldMarksTime > 1000 || ox != fieldMarksOx || oy != fieldMarksOy || sz != fieldMarksSz) {
			List<int[]> marks = new ArrayList<>();
			try {
				com.wurmonline.client.game.NearTerrainDataBuffer b = world.getNearTerrainBuffer();
				for (int y = oy; y < oy + sz; y++)
					for (int x = ox; x < ox + sz; x++) {
						com.wurmonline.mesh.Tiles.Tile t = com.wurmonline.mesh.Tiles.getTile(b.getRawType(x, y));
						if (t != com.wurmonline.mesh.Tiles.Tile.TILE_FIELD && t != com.wurmonline.mesh.Tiles.Tile.TILE_FIELD2) continue;
						int st = fieldState(b.getData(x, y));
						if (st != 0) marks.add(new int[] { x, y, st });
					}
			} catch (Exception e) {
				// terrain not ready: no marks this second
			}
			fieldMarks = marks.toArray(new int[0][]);
			fieldMarksTime = now; fieldMarksOx = ox; fieldMarksOy = oy; fieldMarksSz = sz;
		}
		for (int[] m : fieldMarks) {
			if (Skills.fieldHidden(m[0], m[1], px, py)) continue;   // beyond your farming range
			float[] c = m[2] == 1 ? fieldRipeColor : m[2] == 2 ? fieldTendColor : fieldWeedsColor;
			outline(queue, m[0] - ox, m[1] - oy, tile, c, width);
		}
	}

	/** a border only, inside one tile, w pixels thick (players get 1) */
	private void outline(Queue queue, int tx, int ty, float tile, float[] c, float w) {
		float sx = tx * tile, sy = ty * tile;
		if (sx < 0 || sy < 0 || sx + tile > this.size + 0.5f || sy + tile > this.size + 0.5f) return;
		w = Math.min(w, tile / 2f);
		float x0 = this.x + sx, y0 = this.y + sy;
		Renderer.texturedQuadAlphaBlend(queue, dotTexture, c[0], c[1], c[2], 1f, x0, y0, tile, w, 0f, 0f, 1f, 1f);
		Renderer.texturedQuadAlphaBlend(queue, dotTexture, c[0], c[1], c[2], 1f, x0, y0 + tile - w, tile, w, 0f, 0f, 1f, 1f);
		Renderer.texturedQuadAlphaBlend(queue, dotTexture, c[0], c[1], c[2], 1f, x0, y0 + w, w, tile - 2 * w, 0f, 0f, 1f, 1f);
		Renderer.texturedQuadAlphaBlend(queue, dotTexture, c[0], c[1], c[2], 1f, x0 + tile - w, y0 + w, w, tile - 2 * w, 0f, 0f, 1f, 1f);
	}

	/** border thickness: 1 pixel at the normal 256-pixel map, thicker on a bigger map */
	private float line() {
		return Math.max(1f, Math.round(this.size / 256f));
	}

	private static boolean border(String setting, boolean zoomedOut) {
		if ("always".equalsIgnoreCase(setting)) return true;
		if ("never".equalsIgnoreCase(setting)) return false;
		return zoomedOut;
	}

	/** one tile at tile position (tx, ty) from the map origin */
	private void dot(Queue queue, int tx, int ty, float tile, float[] color, boolean border, float[] borderColor) {
		float sx = tx * tile, sy = ty * tile;
		if (sx < 0 || sy < 0 || sx + tile > this.size + 0.5f || sy + tile > this.size + 0.5f) return;
		if (border) {
			float[] b = borderColor != null ? borderColor : new float[] { 1f - color[0], 1f - color[1], 1f - color[2] };
			Renderer.texturedQuadAlphaBlend(queue, dotTexture, b[0], b[1], b[2], 1f,
					this.x + sx - line(), this.y + sy - line(), tile + 2 * line(), tile + 2 * line(), 0f, 0f, 1f, 1f);
		}
		Renderer.texturedQuadAlphaBlend(queue, dotTexture, color[0], color[1], color[2], 1f,
				this.x + sx, this.y + sy, tile, tile, 0f, 0f, 1f, 1f);
	}

	@Override
	public void caveChanged(int paramInt1, int paramInt2, int paramInt3, int paramInt4, boolean paramBoolean) {
		CaveRefresh.dataReceived();
		dirty = true;
	}

	@Override
	public void terrainUpdated(int paramInt1, int paramInt2, int paramInt3, int paramInt4, boolean paramBoolean1, boolean paramBoolean2) {
		dirty = true;
	}

	public void pick(final PickData pickData, final float xMouse, final float yMouse) {
		MapLayerView layer = this.getLayer();
		layer.pick(pickData, xMouse, yMouse);
		if (!layer.isTopDown()) return;
		final int sz = layer.getViewSize();
		final int ox = Math.max(0, px - sz / 2), oy = Math.max(0, py - sz / 2);
		final float mx = ox + xMouse * sz, my = oy + yMouse * sz;   // mouse in tiles
		if (DeedData.mShowDeeds) {
			String deed = DeedData.describe((int) mx, (int) my);
			if (deed != null) pickData.addText("Deed: " + deed);
		}
		if (showPlayers) {
			final int mtx = (int) Math.floor(mx), mty = (int) Math.floor(my);
			final int reach = sz >= 64 ? 1 : 0;   // tiles of 4 px or less: the tiles next to the mouse count too
			for (Seen p : players()) {
				int tx = (int) Math.floor(p.tx), ty = (int) Math.floor(p.ty);
				if (Math.abs(tx - mtx) <= reach && Math.abs(ty - mty) <= reach) pickData.addText(p.name);
			}
		}
	}
}
