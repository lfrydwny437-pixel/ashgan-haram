# Algorithm starter assets

- `geo.js`: pure JavaScript geodesic distance, initial bearing, approximate Qibla bearing to Kaaba, nearest-point sort, and Persian search normalization.
- `algorithm-test-vectors.json`: simple sanity vectors for independent test implementations.

No location permission is requested by these functions. Qibla bearing is a true-north bearing; a phone compass requires sensor fusion/calibration and magnetic declination handling. Distances and bearings are approximations, not safety-critical navigation. Search normalization must never modify canonical Arabic religious text.
