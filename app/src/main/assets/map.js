'use strict';
(function () {
  const params = new URLSearchParams(location.search);
  function valid(lat, lon) { return Number.isFinite(lat) && Number.isFinite(lon) && Math.abs(lat) <= 90 && Math.abs(lon) <= 180; }
  let lat = params.has('lat') ? Number(params.get('lat')) : NaN;
  let lon = params.has('lon') ? Number(params.get('lon')) : NaN;
  if (!valid(lat, lon)) { lat = 22.543096; lon = 114.057865; }
  const bridge = window.LocationPicker;
  const message = document.getElementById('network');
  const map = L.map('map', {worldCopyJump: true, minZoom: 2, maxZoom: 19}).setView([lat, lon], 16);
  const sources = [
    {name: 'OSM 德国节点', url: 'https://tile.openstreetmap.de/{z}/{x}/{y}.png', zoom: 18,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors · <a href="https://openstreetmap.de/">OSM DE</a>'},
    {name: 'OSM 标准节点', url: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png', zoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'}
  ];
  let tiles, generation = 0;
  const marker = L.marker([lat, lon], {draggable: true, icon: L.divIcon({
    className: 'pin', html: '<div class="pin-dot"></div>', iconSize: [26, 26], iconAnchor: [13, 13]
  })}).addTo(map);
  function choose(point) {
    const wrapped = L.latLng(point).wrap();
    if (!valid(wrapped.lat, wrapped.lng)) return;
    lat = wrapped.lat; lon = wrapped.lng;
    marker.setLatLng([lat, lon]);
    document.getElementById('coordinates').textContent = lat.toFixed(6) + ', ' + lon.toFixed(6);
    if (bridge) bridge.moved(lat, lon);
  }
  choose([lat, lon]);
  map.on('click', event => choose(event.latlng));
  marker.on('dragend', () => choose(marker.getLatLng()));
  document.getElementById('center').onclick = () => choose(map.getCenter());
  document.getElementById('confirm').onclick = () => {
    if (bridge) bridge.select(lat, lon);
    else { message.textContent = '预览模式：已选坐标 ' + lat.toFixed(6) + ', ' + lon.toFixed(6); }
  };
  document.getElementById('back').onclick = () => { if (bridge) bridge.cancel(); };
  function useSource(index) {
    const source = sources[index] || sources[0];
    const current = ++generation;
    if (tiles) { tiles.off(); map.removeLayer(tiles); }
    let received = false, failed = false;
    message.textContent = source.name + ' · 正在加载…'; message.className = '';
    tiles = L.tileLayer(source.url, {maxZoom: source.zoom, updateWhenIdle: true, keepBuffer: 1, attribution: source.attribution});
    tiles.on('tileload', () => {
      if (current !== generation) return;
      received = true;
      if (!failed) { message.textContent = source.name + ' · 地图已加载'; message.className = ''; }
    });
    tiles.on('loading', () => { if (current === generation) failed = false; });
    tiles.on('tileerror', () => {
      if (current !== generation) return;
      failed = true; message.textContent = source.name + '加载失败，可切换上方底图；详细错误见页面底部。'; message.className = 'error';
    });
    tiles.addTo(map);
    setTimeout(() => {
      if (current === generation && !received) { message.textContent = source.name + '仍未加载，可切换底图或返回手动输入。'; message.className = 'error'; }
    }, 12000);
  }
  document.getElementById('source').onchange = event => useSource(Number(event.target.value));
  document.getElementById('retry').onclick = () => useSource(Number(document.getElementById('source').value));
  useSource(0);
  new ResizeObserver(() => map.invalidateSize()).observe(document.getElementById('map'));
})();
