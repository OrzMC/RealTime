# RealTime Branding Assets

## Project icon

- `icon.svg`: 512 × 512 original geometric vector artwork; the canonical, editable source.
- `icon.png`: 512 × 512 transparent PNG export of the same artwork, suitable for raster-only project listings.
- Visual concept: a pixel-stepped amber clock with an integrated redstone signal output on a charcoal tile, representing time-to-redstone conversion. The flat palette and bold silhouette remain readable at thumbnail sizes.

Export the SVG at other sizes as needed; do not redesign the mark in the raster export:
```sh
inkscape icon.svg --export-type=png --export-filename=icon.png --export-width=512 --export-height=512
```
