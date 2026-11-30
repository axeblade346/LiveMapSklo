package com.wurmonline.client.renderer.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.gotti.wurmonline.clientmods.livehudmap.DeedData;
import org.gotti.wurmonline.clientmods.livehudmap.LiveMap;
import org.gotti.wurmonline.clientmods.livehudmap.MapLayer;
import org.gotti.wurmonline.clientmods.livehudmap.renderer.RenderType;

import com.wurmonline.client.game.World;
import com.wurmonline.client.options.Options;
import com.wurmonline.client.renderer.PickData;
import com.wurmonline.client.resources.textures.ResourceTexture;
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
	static final int MIN_SIDE = 128;
	/** window edges and title around the map and buttons, measured after the first layout */
	private int chromeW = 6, chromeH = 25;
	private boolean squaring = false;
	private float appliedScale = -1f;

	public LiveMapWindow(World world) {
		super("Livemap", true);   // the full name is too long for the small window's title bar
		setTitle("Livemap");
		mainPanel = new WurmBorderPanel("Livemap");

		this.liveMap = new LiveMap(world, 256);
		DeedData.setOnChange(this.liveMap::setDirty);
		resizable = true;   // the grip at the bottom right, like the chat window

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
		
		deedButton = createButton("Deed", "Show or hide deeds", 5, new ButtonListener() {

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

		playersButton = createButton("Ply", "Show or hide other players", 6, new ButtonListener() {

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

		fieldsButton = createButton("Fld", "Show or hide farm field borders (yellow ripe, orange needs tending, brown only weeds)", 7, new ButtonListener() {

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
			b.setSize(widest, b.height);
			b.sizeFlags = bf;
		}
	}

	private WButton createButton(String label, String tooltip, int textureIndex, ButtonListener listener) 
	{	
		final String themeName = Options.guiSkins.options[Options.guiSkins.value()].toLowerCase(Locale.ENGLISH).replace(" ", "");
		final ResourceTexture backgroundTexture = ResourceTextureLoader.getTexture("img.gui.button.mainmenu." + themeName);
		WButton b = new WTextureButton(label, tooltip, backgroundTexture, listener);
		allButtons.add(b);
		return b;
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
	
	/** Deed / Ply text: green = on, red = off (also after the console changes them) */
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
