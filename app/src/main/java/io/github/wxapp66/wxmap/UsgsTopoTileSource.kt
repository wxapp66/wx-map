package io.github.wxapp66.wxmap

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex

/**
 * USGS National Map "USGSTopo" basemap: public-domain US government tiles, no API key needed.
 * Note the ArcGIS tile order is z/y/x.
 */
class UsgsTopoTileSource : OnlineTileSourceBase(
    "USGSTopo", 0, 16, 256, "",
    arrayOf("https://basemap.nationalmap.gov/arcgis/rest/services/USGSTopo/MapServer/tile/"),
    "Map: USGS The National Map",
) {
    override fun getTileURLString(index: Long): String =
        baseUrl + MapTileIndex.getZoom(index) + "/" + MapTileIndex.getY(index) + "/" + MapTileIndex.getX(index)
}
