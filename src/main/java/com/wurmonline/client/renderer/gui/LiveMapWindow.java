package com.wurmonline.client.renderer.gui;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;
import org.gotti.wurmonline.clientmods.livehudmap.DeedData;
import org.gotti.wurmonline.clientmods.livehudmap.LiveMap;
import org.gotti.wurmonline.clientmods.livehudmap.MapLayer;
import org.gotti.wurmonline.clientmods.livehudmap.renderer.RenderType;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;

import com.wurmonline.client.WurmClientBase;

import com.wurmonline.client.game.World;
import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.PickData;
import com.wurmonline.client.resources.textures.IconLoader;
import com.wurmonline.client.resources.textures.ImageTextureLoader;
import com.wurmonline.client.resources.textures.ResourceTexture;
import com.wurmonline.client.resources.textures.Texture;
import com.wurmonline.client.resources.textures.ResourceTextureLoader;
import com.wurmonline.client.renderer.gui.text.LiveMapFonts;

public class LiveMapWindow extends WWindow {

	private WurmBorderPanel mainPanel;
	private LiveMap liveMap;
	private LiveMapView liveMapView;
	private WButton deedButton;
	private WButton playersButton;
	private WButton fieldsButton;
	private WurmArrayPanel<WButton> buttons;
	private final List<WButton> allButtons = new ArrayList<>();

	/** the map at its normal size, in pixels; the window can be made bigger or smaller with the grip at the bottom right */
	static final int BASE = 256;
	static final int BASE_BUTTONS = 32;
	/** nine picture buttons next to the map: a little lower than wide, so they all fit */
	static final int BUTTON_COUNT = 9;
	static final int BASE_ROW = BASE / BUTTON_COUNT;
	static final int MIN_SIDE = 128;
	/** window edges and title around the map and buttons, measured after the first layout */
	private int chromeW = 6, chromeH = 25;
	private boolean squaring = false;
	private float appliedScale = -1f;

	/** game icons on the on/off buttons: settlement token (village plan view), item icon 131 (masked head), item icon 481 (wheat) */
	static final String DEED_ICON = "img.villageview.token";
	static final short PLAYERS_ICON = 131;
	static final short FIELDS_ICON = 481;
	private BufferedImage iconImage;
	private Texture woodTile;

	public LiveMapWindow(World world) {
		super("Livemap", true);   // the full name is too long for the small window's title bar
		setTitle("Livemap");
		mainPanel = new WurmBorderPanel("Livemap");

		this.liveMap = new LiveMap(world, 256);
		DeedData.setOnChange(this.liveMap::setDirty);
		resizable = true;   // the grip at the bottom right, like the chat window

		if (DeedData.iconButtons) {
			iconImage = loadIconImage();
			if (iconImage != null) woodTile = slot(5);
		}

		buttons = new WurmArrayPanel<WButton>("Live map buttons", WurmArrayPanel.DIR_VERTICAL);
		buttons.setInitialSize(BASE_BUTTONS, BASE, false);
		buttons.addComponent(createButton("+", "Zoom in" , 0, new ButtonListener() {

			@Override
			public void buttonPressed(WButton p0) {
			}

			@Override
			public void buttonClicked(WButton p0) {
				liveMap.zoomIn();
			}
		}));

		buttons.addComponent(createButton("-", "Zoom out" , 1, new ButtonListener() {

			@Override
			public void buttonPressed(WButton p0) {
			}

			@Override
			public void buttonClicked(WButton p0) {
				liveMap.zoomOut();
			}
		}));

		buttons.addComponent(createButton("Flat", "Flat view" , 2, new ButtonListener() {

			@Override
			public void buttonPressed(WButton p0) {
			}

			@Override
			public void buttonClicked(WButton p0) {
				liveMap.setRenderer(MapLayer.SURFACE, RenderType.FLAT);
			}
		}));

		buttons.addComponent(createButton("3D", "Pseudo 3D view" , 3, new ButtonListener() {

			@Override
			public void buttonPressed(WButton p0) {
			}

			@Override
			public void buttonClicked(WButton p0) {
				liveMap.setRenderer(MapLayer.SURFACE, RenderType.ISOMETRIC);
			}
		}));

		buttons.addComponent(createButton("Topo", "Topographic view" , 4, new ButtonListener() {

			@Override
			public void buttonPressed(WButton p0) {
			}

			@Override
			public void buttonClicked(WButton p0) {
				liveMap.setRenderer(MapLayer.SURFACE, RenderType.TOPOGRAPHIC);
			}
		}));
		
		deedButton = createButton("Deed", "Show or hide deeds", 5, () -> DeedData.mShowDeeds, new ButtonListener() {

			@Override
			public void buttonPressed(WButton p0) {
			}

			@Override
			public void buttonClicked(WButton p0) {
				DeedData.mShowDeeds = !DeedData.mShowDeeds;
				liveMap.setDirty();
				updateButtonColors();
			}
		});
		buttons.addComponent(deedButton);

		playersButton = createButton("Ply", "Show or hide other players", 6, () -> LiveMap.showPlayers, new ButtonListener() {

			@Override
			public void buttonPressed(WButton p0) {
			}

			@Override
			public void buttonClicked(WButton p0) {
				LiveMap.showPlayers = !LiveMap.showPlayers;
				updateButtonColors();
			}
		});
		buttons.addComponent(playersButton);

		fieldsButton = createButton("Fld", "Show or hide farm field borders (yellow ripe, orange needs tending, brown only weeds)", 7, () -> LiveMap.showFields, new ButtonListener() {

			@Override
			public void buttonPressed(WButton p0) {
			}

			@Override
			public void buttonClicked(WButton p0) {
				LiveMap.showFields = !LiveMap.showFields;
				updateButtonColors();
			}
		});
		buttons.addComponent(fieldsButton);

		buttons.addComponent(createButton("Cave", "Refresh the cave: shows newly found veins without leaving the cave", 8, new ButtonListener() {

			@Override
			public void buttonPressed(WButton p0) {
			}

			@Override
			public void buttonClicked(WButton p0) {
				liveMap.refreshCaves();
			}
		}));
		updateButtonColors();

		liveMapView = new LiveMapView("Live map", liveMap, BASE, BASE);

		mainPanel.setComponent(liveMapView, WurmBorderPanel.CENTER);
		mainPanel.setComponent(buttons, WurmBorderPanel.EAST);

		setComponent(mainPanel);
		setInitialSize(BASE + chromeW + BASE_BUTTONS, BASE + chromeH, false);
		layout();
		measureChrome();
		setSize(width, height);
	}

	/** how much of the window is edges and title bar, around the map and the buttons */
	private void measureChrome() {
		if (liveMapView.width > 0 && liveMapView.height > 0) {
			chromeW = Math.max(0, width - liveMapView.width - buttons.width);
			chromeH = Math.max(0, height - liveMapView.height);
		}
	}

	private static int buttonWidth(int side) {
		return Math.round(BASE_BUTTONS * side / (float) BASE);
	}

	/** dragging the grip (or the game restoring the saved size): keep the map square, the buttons and text scaled with it */
	@Override
	void setSize(int w, int h) {
		if (liveMapView == null || buttons == null || allButtons == null) {   // still being built
			super.setSize(w, h);
			return;
		}
		int maxSide = 4096;
		if (SCREEN_WIDTH > 0 && SCREEN_HEIGHT > 0) {
			maxSide = Math.max(MIN_SIDE, Math.min(SCREEN_WIDTH - chromeW - BASE_BUTTONS * 4, SCREEN_HEIGHT - chromeH));
		}
		int byWidth = Math.round((w - chromeW) * BASE / (float) (BASE + BASE_BUTTONS));
		int side = Math.min(byWidth, h - chromeH);
		side = Math.max(MIN_SIDE, Math.min(maxSide, side));
		applyScale(side);
		squaring = true;
		try {
			super.setSize(chromeW + side + buttons.width, chromeH + side);
		} finally {
			squaring = false;
		}
	}

	/** the saved window size is put back without setSize: square it afterwards */
	@Override
	void componentResized() {
		super.componentResized();
		if (squaring || liveMapView == null || buttons == null || allButtons == null) return;
		if (liveMapView.width != liveMapView.height) {
			setSize(width, height);
		}
	}

	/** button labels and the button column follow the map size (1 = the normal 256 pixels) */
	private void applyScale(int side) {
		if (buttons == null || allButtons == null) return;
		float scale = side / (float) BASE;
		if (Math.abs(scale - appliedScale) < 0.001f) return;
		appliedScale = scale;
		int widest = buttonWidth(side);
		for (WButton b : allButtons) {
			if (b instanceof LiveMapButton) continue;   // picture buttons: no text, sized below
			b.text = LiveMapFonts.scaled(scale);
			int bf = b.sizeFlags;
			b.sizeFlags = 0;                      // a button keeps its size otherwise: let it fit the new text
			b.setLabel(b.getLabel(), true);
			b.sizeFlags = bf;
			widest = Math.max(widest, b.width);
		}
		int flags = buttons.sizeFlags;
		buttons.sizeFlags = 0;
		buttons.setSize(widest, side);
		buttons.sizeFlags = flags;
		for (WButton b : allButtons) {            // every button as wide as the column
			int bf = b.sizeFlags;
			b.sizeFlags = 0;
			b.setSize(widest, b instanceof LiveMapButton ? Math.min(widest, side / BUTTON_COUNT) : b.height);
			b.sizeFlags = bf;
		}
	}

	private WButton createButton(String label, String tooltip, int textureIndex, ButtonListener listener) {
		return createButton(label, tooltip, textureIndex, null, listener);
	}

	/** a picture button when the icon sheet loaded (iconButtons=true), otherwise Snidor's text button */
	private WButton createButton(String label, String tooltip, int textureIndex, BooleanSupplier state, ButtonListener listener) {
		if (iconImage != null) {
			try {
				WButton b = null;
				if (textureIndex < 5) {
					b = new LiveMapButton("", tooltip, BASE_BUTTONS, BASE_ROW, slot(textureIndex), listener);
				} else {
					Texture icon = gameIcon(textureIndex);
					if (icon != null && woodTile != null)
						b = new LiveMapButton("", tooltip, BASE_BUTTONS, BASE_ROW, woodTile, icon, state, listener);
				}
				if (b != null) {
					allButtons.add(b);
					return b;
				}
			} catch (Throwable t) {
				Logger.getLogger(LiveMapWindow.class.getName()).log(Level.WARNING, "Livemap: picture button " + label + " failed, using the text button", t);
			}
		}
		final String themeName = Options.guiSkins.options[Options.guiSkins.value()].toLowerCase(Locale.ENGLISH).replace(" ", "");
		final ResourceTexture backgroundTexture = ResourceTextureLoader.getTexture("img.gui.button.mainmenu." + themeName);
		WButton b = new WTextureButton(label, tooltip, backgroundTexture, listener);
		allButtons.add(b);
		return b;
	}

	/** 32 x 32 picture number index from the top row of livemapicons.png */
	private Texture slot(int index) {
		return ImageTextureLoader.loadNowrapNearestTexture(iconImage.getSubimage(index * 32, 0, 32, 32), false);
	}

	/** the Cave refresh picture: a light round arrow with a dark edge, see-through around it */
	static BufferedImage refreshPicture() {
		BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = img.createGraphics();
		g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
		java.awt.geom.Arc2D arc = new java.awt.geom.Arc2D.Float(13, 13, 38, 38, 60, 285, java.awt.geom.Arc2D.OPEN);
		java.awt.Polygon head = new java.awt.Polygon(new int[] { 37, 60, 42 }, new int[] { 3, 13, 29 }, 3);
		for (int pass = 0; pass < 2; pass++) {
			g.setColor(pass == 0 ? new java.awt.Color(50, 25, 5) : new java.awt.Color(255, 240, 200));
			g.setStroke(new java.awt.BasicStroke(pass == 0 ? 14 : 7, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
			g.draw(arc);
			g.fill(head);
			if (pass == 0) {
				g.setStroke(new java.awt.BasicStroke(7, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
				g.draw(head);
			}
		}
		g.dispose();
		return img;
	}

	/** the game's own icons for Deed (5), Ply (6), Fld (7) and our own for Cave (8); null when the game does not have it */
	private static Texture gameIcon(int index) {
		switch (index) {
		case 5:
			if (WurmClientBase.getResourceManager().getResource(DEED_ICON) == null) return null;
			return ResourceTextureLoader.getNowrapLinearTexture(DEED_ICON);
		case 6:
			return IconLoader.getIcon(PLAYERS_ICON);
		case 7:
			return IconLoader.getIcon(FIELDS_ICON);
		case 8:
			return ImageTextureLoader.loadNowrapNearestTexture(refreshPicture(), false);
		default:
			return null;
		}
	}

	/** livemapicons.png from this mod's jar (Ago's loader: the mod class loader may not see it directly) */
	private BufferedImage loadIconImage() {
		try {
			URL url = this.getClass().getClassLoader().getResource("livemapicons.png");
			if (url == null && this.getClass().getClassLoader() == HookManager.getInstance().getLoader()) {
				url = HookManager.getInstance().getClassPool().find(LiveMapWindow.class.getName());
				if (url != null) {
					String path = url.toString();
					int pos = path.lastIndexOf('!');
					if (pos != -1) {
						path = path.substring(0, pos) + "!/livemapicons.png";
					}
					url = new URL(path);
				}
			}
			return url != null ? ImageIO.read(url) : null;
		} catch (IOException e) {
			Logger.getLogger(LiveMapWindow.class.getName()).log(Level.WARNING, "Livemap: no icon sheet, using text buttons: " + e.getMessage(), e);
			return null;
		}
	}

	public void closePressed()
	{
		hud.toggleComponent(this);
	}

	public void toggle() {
		hud.toggleComponent(this);
	}
	
	public void pick(final PickData pickData, final int xMouse, final int yMouse) {
		if (this.liveMapView.contains(xMouse, yMouse)) {
			int side = this.liveMapView.side();
			if (xMouse - this.liveMapView.x >= side || yMouse - this.liveMapView.y >= side) return;
			LiveMapTooltip.over(appliedScale > 0f && Math.abs(appliedScale - 1f) > 0.01f ? LiveMapFonts.scaled(appliedScale) : null);
			this.liveMap.pick(pickData, 1.0f * (xMouse - this.liveMapView.x) / side, 1.0f * (yMouse - this.liveMapView.y) / side);
		}
	}

	public HeadsUpDisplay getHud() {
		return hud;
	}
	
	/** Deed / Ply / Fld: green = on, red = off (text colour on text buttons; picture buttons draw their own frame) */
	public void updateButtonColors() {
		if (deedButton != null) setOnOff(deedButton, DeedData.mShowDeeds);
		if (playersButton != null) setOnOff(playersButton, LiveMap.showPlayers);
		if (fieldsButton != null) setOnOff(fieldsButton, LiveMap.showFields);
	}

	private static void setOnOff(WButton b, boolean on) {
		if (on) b.setTextColor(0.3f, 1.0f, 0.3f);
		else b.setTextColor(1.0f, 0.3f, 0.3f);
	}

	public LiveMap getLiveMap() {
		return liveMap;
	}
}
