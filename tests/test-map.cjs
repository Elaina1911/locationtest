// Optional host-side map behavior test: npm install jsdom@26.1.0
const {JSDOM} = require('jsdom');
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const assets = path.join(__dirname, '../app/src/main/assets');
let count = 0;
function check(ok, name) { assert.ok(ok, name); count++; console.log('PASS ' + name); }
function matches(call, kind, lat, lon) { return call[0] === kind && Math.abs(call[1] - lat) < 1e-9 && Math.abs(call[2] - lon) < 1e-9; }
function setup(query, bridgeEnabled = true) {
  const dom = new JSDOM(fs.readFileSync(path.join(assets, 'map.html'), 'utf8'), {
    url: 'https://appassets.androidplatform.net/assets/map.html?' + query,
    runScripts: 'outside-only', pretendToBeVisual: true
  });
  const w = dom.window;
  w.ResizeObserver = class { observe() {} };
  Object.defineProperties(w.document.getElementById('map'), {
    clientWidth: {value: 393}, clientHeight: {value: 500}
  });
  const calls = [];
  if (bridgeEnabled) w.LocationPicker = {
    moved: (lat, lon) => calls.push(['moved', lat, lon]),
    select: (lat, lon) => calls.push(['select', lat, lon]),
    cancel: () => calls.push(['cancel'])
  };
  w.eval(fs.readFileSync(path.join(assets, 'leaflet/leaflet.js'), 'utf8'));
  const actualMap = w.L.map, actualMarker = w.L.marker, actualTiles = w.L.tileLayer;
  let map, marker, tiles;
  w.L.map = (...a) => (map = actualMap(...a));
  w.L.marker = (...a) => (marker = actualMarker(...a));
  w.L.tileLayer = (...a) => (tiles = actualTiles(...a));
  w.eval(fs.readFileSync(path.join(assets, 'map.js'), 'utf8'));
  return {dom, w, map, marker, get tiles() {return tiles;}, calls};
}
const s = setup('lat=22.543096&lon=114.057865');
check(s.w.document.getElementById('coordinates').textContent === '22.543096, 114.057865', 'initial coordinate precision');
check(s.calls.every(c => c[0] === 'moved'), 'initialization never confirms or enables replacement');
s.map.fire('click', {latlng: s.w.L.latLng(22.6, 114.1)});
check(matches(s.calls.at(-1), 'moved', 22.6, 114.1), 'map click returns WGS84 coordinate');
s.marker.setLatLng([22.7, 114.2]).fire('dragend');
check(matches(s.calls.at(-1), 'moved', 22.7, 114.2), 'dragging marker updates selection');
s.w.document.getElementById('confirm').click();
check(matches(s.calls.at(-1), 'select', 22.7, 114.2), 'confirmation emits chosen coordinate');
s.map.panTo([23, 115], {animate: false}); s.w.document.getElementById('center').click();
check(Math.abs(s.calls.at(-1)[1] - 23) < 0.00001 && Math.abs(s.calls.at(-1)[2] - 115) < 0.00001, 'screen center selection');
s.map.fire('click', {latlng: s.w.L.latLng(10, 190)});
check(s.calls.at(-1).join(',') === 'moved,10,-170', 'longitude wraps across date line');
s.tiles.fire('tileerror'); check(s.w.document.getElementById('network').className === 'error', 'network failure visible');
s.tiles.fire('loading'); s.tiles.fire('tileload');
check(s.w.document.getElementById('network').className === '', 'successful loading clears network error');
s.w.document.getElementById('back').click(); check(s.calls.at(-1)[0] === 'cancel', 'back cancels selection');
check(s.tiles._url.includes('tile.openstreetmap.de'), 'default free map source');
const beforeSwitch = s.calls.at(-2).slice();
s.w.document.getElementById('source').value = '1';
s.w.document.getElementById('source').dispatchEvent(new s.w.Event('change'));
check(s.tiles._url.includes('tile.openstreetmap.org'), 'manual fallback source');
check(s.w.document.getElementById('coordinates').textContent === '10.000000, -170.000000', 'map source switch preserves chosen coordinates');
const oldTiles = s.tiles;
s.w.document.getElementById('retry').click();
check(s.tiles !== oldTiles && s.tiles._url.includes('tile.openstreetmap.org'), 'retry recreates chosen layer without switching source');
s.dom.window.close();
const invalid = setup('lat=NaN&lon=999');
check(invalid.w.document.getElementById('coordinates').textContent === '22.543096, 114.057865', 'invalid input falls back to Shenzhen');
invalid.dom.window.close();
const preview = setup('lat=0&lon=0', false);
preview.w.document.getElementById('confirm').click();
check(preview.w.document.getElementById('network').textContent.includes('预览模式'), 'standalone preview handles missing native bridge');
preview.dom.window.close();
console.log(count + ' map checks passed (Leaflet + jsdom; no device WebView test).');
