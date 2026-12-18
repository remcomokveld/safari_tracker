# Kruger satellite imagery comparison

Visual inspection in public provider viewers, following the MapLibre prototype evaluation. No app code, credentials, provider subscription or renderer decision changed.

## Samples and method

| Sample | Latitude | Longitude | MapTiler / Mapbox zoom |
| --- | --- | --- | --- |
| Skukuza camp | -24.995 | 31.592 | 16 |
| Lower Sabie camp / Sunset Dam | -25.119 | 31.916 | 16 |
| Kanniedood / Shingwedzi river corridor | -23.135 | 31.465 | 15 |

MapTiler Satellite Hybrid v4 and Mapbox Satellite Streets v11 were set to the same center and zoom using their public viewer URL controls. Esri World Imagery was centered by coordinate search, with one zoom-out from the search fit at the camps and two at the northern sample. Viewer chrome and viewport sizes differ; this is a qualitative visual check, not a pixel-aligned resolution benchmark. Screenshots were inspected in the chat. No imagery tiles were downloaded or bundled.

## Observations

- Skukuza: all three displayed recognizable camp buildings, internal roads, trees and solar arrays. MapTiler and Mapbox imagery looked very similar. Esri showed different-looking vegetation and roof detail; capture dates were not verified, so no recency claim follows.
- Lower Sabie: all displayed camp structures, the main road, river channels and Sunset Dam surroundings. Mapbox supplied noticeably richer default POI/road labels than the inspected MapTiler style. Esri displayed clear building and river-channel detail in its imagery-only view.
- Northern corridor: all displayed continuous imagery with visible tracks and river vegetation. There was a visible change in ground colour/texture in the MapTiler/Mapbox views; the images alone cannot distinguish natural landcover changes from mosaic joins. No missing tiles were observed after loading.
- No decisive imagery-quality reason to reject MapTiler emerged from these three samples. This is not a park-wide coverage audit or a native performance/offline satellite test. POI/road labels are a separate vector-style concern from satellite imagery quality.

## Recommendation and blockers

Trial MapTiler satellite online in the existing isolated MapLibre preview, retaining the vector map and current Mapbox baseline. Use our own MapTiler API key; do not copy provider demo keys into the app. A key/account is needed before that native trial can run. No account was created and no payment/terms were accepted.

Before adding satellite pack downloads, obtain explicit provider terms for end-user offline mobile packs. MapTiler Cloud allows temporary personal caching but requires a custom agreement for bulk downloading; an on-prem dataset license is not automatically a phone redistribution license. Esri offline basemaps follow separate package/licensing workflows and should not be fed into the prototype downloader without approval. Mapbox published imagery terms restrict use to Mapbox services/platforms; it remains a baseline rather than an assumed MapLibre source.

Open Sentinel-2 is a lower-detail alternative: its 10 m visible bands suit a landscape overview better than close camp/road inspection. Processing, cloud masking, tiling and hosting would be our responsibility.

## Reproducible viewers and references

- MapTiler Skukuza: https://www.maptiler.com/maps/#style=hybrid-v4&lang=auto&mode=2d&position=16/-24.995/31.592
- MapTiler Lower Sabie: https://www.maptiler.com/maps/#style=hybrid-v4&lang=auto&mode=2d&position=16/-25.119/31.916
- MapTiler northern corridor: https://www.maptiler.com/maps/#style=hybrid-v4&lang=auto&mode=2d&position=15/-23.135/31.465
- Mapbox official preview entry: https://www.mapbox.com/imagery (Preview style); set matching center/zoom in its hash.
- Esri viewer: https://www.arcgis.com/apps/mapviewer/index.html?webmap=2a060171c43e44888911e0d89145fd0c (live World_Imagery service; the containing third-party webmap description is old and was not treated as capture-date metadata).
- MapTiler terms: https://www.maptiler.com/terms/cloud/
- MapTiler imagery specification: https://docs.maptiler.com/schema-raster/satellite/
- Esri offline workflow: https://developers.arcgis.com/documentation/offline-mapping-apps/faq/
- Sentinel-2: https://dataspace.copernicus.eu/data-collections/copernicus-sentinel-missions/sentinel-2
