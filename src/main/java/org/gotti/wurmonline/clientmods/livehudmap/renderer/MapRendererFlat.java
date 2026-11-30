package org.gotti.wurmonline.clientmods.livehudmap.renderer;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.logging.Logger;

import org.gotti.wurmonline.clientmods.livehudmap.DeedData;

import com.wurmonline.client.game.NearTerrainDataBuffer;
import com.wurmonline.client.renderer.PickData;
import com.wurmonline.mesh.FieldData;
import com.wurmonline.mesh.FoliageAge;
import com.wurmonline.mesh.TreeData;
import com.wurmonline.mesh.Tiles.Tile;
import org.gotti.wurmonline.clientmods.livehudmap.Skills;

public class MapRendererFlat extends AbstractSurfaceRenderer {
	final Logger logger = Logger.getLogger( MapRendererFlat.class.getName() );
	NearTerrainDataBuffer mBuffer;
	
	public MapRendererFlat(NearTerrainDataBuffer buffer) {
		super(buffer);
		mBuffer = buffer;
	}
	
	@Override
	public BufferedImage createMapDump(int xo, int yo, int lWidth, int lHeight, int px, int py) {
		if (yo < 0)
			yo = 0;
		if (xo < 0)
			xo = 0;

		final BufferedImage bi2 = new BufferedImage(lWidth, lWidth, BufferedImage.TYPE_INT_RGB);
		final float[] data = new float[lWidth * lWidth * 3];

		for (int x = 0; x < lWidth; x++) {
			for (int y = lWidth - 1; y >= 0; y--) {
				final short height = getSurfaceHeight(x + xo, y + yo);
				
				final int tx = x + xo;
				final int ty = y + yo;
				
				final Tile tile = getTileType(tx, ty);

				final Color color;
				if (tile != null) {
					color = Skills.shown(tile, tx, ty, px, py).getColor();   // beyond forestry range: a plain tree or bush
				}
				else {
					color = Tile.TILE_DIRT.getColor();
				}
				int r = color.getRed();
				int g = color.getGreen();
				int b = color.getBlue();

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
					}
				}
					
				if (height < 0) {
					r = (int) (r * 0.2f + 0.4f * 0.4f * 256f);
					g = (int) (g * 0.2f + 0.5f * 0.4f * 256f);
					b = (int) (b * 0.2f + 1.0f * 0.4f * 256f);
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
	
	private Tile getEffectiveTileType( int x, int y ) 
	{
		Tile tile = getTileType( x, y );
		return tile;
	}

	private boolean isTreeorBush(Tile tileType) 
	{
		if ( tileType.isBush() || tileType.isTree() ) 
		{
			return true;
		}
		return false;
	}

	private boolean isField(Tile tileType) 
	{
		if ( ( tileType == Tile.TILE_FIELD ) || ( tileType == Tile.TILE_FIELD2 ) ) 
		{
			return true;
		}
		return false;
	}

	@Override
	public void pick( PickData pickData, float xMouse, float yMouse, int width, int height, int px, int py ) 
	{
		final int ox = px + (int)( xMouse * width ) - width / 2;
		final int oy = py + (int)( yMouse * height ) - height / 2;
		final Tile tile = getEffectiveTileType( ox, oy );
		if ( tile == null ) return;
		
		byte lData = mBuffer.getData( ox, oy );
		String lSuffix = " ";
		
		if ( Skills.treeHidden( tile, ox, oy, px, py ) )
		{
			// beyond your forestry range: no type, age, sprouting or harvest
			pickData.addText( tile.isBush() ? "Bush" : "Tree" );
		}
		else if ( isTreeorBush( tile ) ) 
		{
			FoliageAge lFoliAge = FoliageAge.getFoliageAge( lData );
			lSuffix += ", " + lFoliAge.getAgeName();
			// the server sets the fruit bit only when the tree or bush has something to harvest now
			if ( tile.canBearFruit() && TreeData.hasFruit( lData ) && tile.usesNewData() )
			{
				lSuffix += ", harvestable";
			}
			pickData.addText( tile.getName() + lSuffix.substring( 1 ) );
		}
		else if ( isField( tile ) && Skills.fieldHidden( ox, oy, px, py ) )
		{
			// beyond your farming range: no crop, growth or tending
			pickData.addText( "Field" );
		}
		else if ( isField( tile ) )
		{
			lSuffix += ", " + FieldData.getTypeName( tile, lData ) + ", " + FieldData.getAgeName( lData );
			if ( !FieldData.isTended( lData) )
			{
				lSuffix += ", untended";
			}
			pickData.addText( tile.getName() + lSuffix.substring( 1 ) );
		}
		else if ( tile != null )
		{
			pickData.addText( tile.getName() );
		}
	}
}
