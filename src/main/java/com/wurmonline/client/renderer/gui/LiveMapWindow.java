package com.wurmonline.client.renderer.gui;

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

public class LiveMapWindow extends WWindow {

	private WurmBorderPanel mainPanel;
	private LiveMap liveMap;
	private LiveMapView liveMapView;
	private WButton deedButton;
	private WButton playersButton;
	private WButton fieldsButton;

	public LiveMapWindow(World world) {
		super("Livemap", true);   // the full name is too long for the small window's title bar
		setTitle("Livemap");
		mainPanel = new WurmBorderPanel("Livemap");

		this.liveMap = new LiveMap(world, 256);
		DeedData.setOnChange(this.liveMap::setDirty);
		resizable = false;

		WurmArrayPanel<WButton> buttons = new WurmArrayPanel<WButton>("Live map buttons", WurmArrayPanel.DIR_VERTICAL);
		buttons.setInitialSize(32, 256, false);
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

		liveMapView = new LiveMapView("Live map", liveMap, 256, 256);

		mainPanel.setComponent(liveMapView, WurmBorderPanel.WEST);
		mainPanel.setComponent(buttons, WurmBorderPanel.EAST);

		setComponent(mainPanel);
		setInitialSize(256 + 6 + 32, 256 + 25, false);
		layout();
		sizeFlags = FlexComponent.FIXED_WIDTH | FlexComponent.FIXED_HEIGHT;
	}

	private WButton createButton(String label, String tooltip, int textureIndex, ButtonListener listener) 
	{	
		final String themeName = Options.guiSkins.options[Options.guiSkins.value()].toLowerCase(Locale.ENGLISH).replace(" ", "");
		final ResourceTexture backgroundTexture = ResourceTextureLoader.getTexture("img.gui.button.mainmenu." + themeName);
		return new WTextureButton(label, tooltip, backgroundTexture, listener);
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
			this.liveMap.pick(pickData, 1.0f * (xMouse - this.liveMapView.x) / this.liveMapView.width, 1.0f * (yMouse - this.liveMapView.y) / this.liveMapView.width);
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
