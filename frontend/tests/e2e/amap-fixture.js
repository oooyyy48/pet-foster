export const amapScript = 'https://webapi.amap.com/maps?**'

// Runs in the page as the intercepted provider script; no provider request is sent.
function installAmap(options) {
  class Events {
    events = new Map()
    on(event, listener) {
      if (!this.events.has(event)) this.events.set(event, new Set())
      this.events.get(event).add(listener)
    }
    off(event, listener) { this.events.get(event)?.delete(listener) }
    emit(event, value) { this.events.get(event)?.forEach((listener) => listener(value)) }
  }
  class LngLat {
    constructor(lng, lat) { this.lng = lng; this.lat = lat }
    getLng() { return this.lng }
    getLat() { return this.lat }
  }
  class Bounds {
    constructor(sw, ne) { this.sw = sw; this.ne = ne }
    getSouthWest() { return this.sw }
    getNorthEast() { return this.ne }
  }
  class Marker extends Events {
    constructor({ content, position, title, draggable }) {
      super()
      this.element = content || document.createElement('span')
      if (title) this.element.textContent = title
      this.position = position
      this.draggable = draggable
    }
    setPosition(point) { this.position = point }
    getPosition() { return this.position }
    setTop() {}
  }
  const defaultBounds = new Bounds(new LngLat(121.43, 31.20), new LngLat(121.54, 31.27))
  const state = window.__amapTest = { moves: [], maps: [] }
  class TestMap extends Events {
    constructor(host, options = {}) {
      super()
      this.host = host
      this.zoom = Number.isFinite(options.zoom) ? options.zoom : 4
      this.bounds = defaultBounds
      this.markers = []
      this.canvas = document.createElement('div')
      this.canvas.dataset.amapStub = 'true'
      this.canvas.style.cssText = 'padding: 1rem; display: flex; gap: .5rem; flex-wrap: wrap; align-content: start; height: 100%; background: #dde7d6'
      host.append(this.canvas)
      state.maps.push(this)
      setTimeout(() => this.emit('complete'), 1)
    }
    add(items) {
      for (const marker of [items].flat()) {
        this.markers.push(marker)
        this.canvas.append(marker.element)
      }
    }
    remove(items) {
      for (const marker of [items].flat()) marker.element.remove()
      this.markers = this.markers.filter((marker) => ![items].flat().includes(marker))
    }
    destroy() { this.canvas.remove() }
    getBounds() { return this.bounds }
    getZoom() { return this.zoom }
    setZoom(zoom) { this.zoom = zoom; this.emit('zoomchange') }
    setBounds(bounds) { this.bounds = bounds; state.moves.push('bounds') }
    setZoomAndCenter(zoom, point) { this.zoom = zoom; state.moves.push([zoom, point]); this.bounds = defaultBounds }
    setFitView() { state.moves.push('fit') }
  }
  window.AMap = {
    Map: TestMap, Marker, LngLat, Bounds, Pixel: class {},
    AutoComplete: class {
      search(keyword, done) {
        done('complete', { tips: [{ name: keyword, district: '上海市黄浦区', adcode: '310101',
          location: new LngLat(121.48, 31.23) }] })
      }
    },
    Geocoder: class {
      getAddress(point, done) {
        if (options.geocoderFails) return done('error')
        done('complete', { regeocode: { formattedAddress: point[0] === 121.49 ? '上海市黄浦区临江路 12 号' : '上海市黄浦区人民路 8 号',
          addressComponent: { adcode: '310101' } } })
      }
    },
    convertFrom(point, type, done) {
      state.gps = { point, type }
      done('complete', { info: 'ok', locations: [new LngLat(121.480001, 31.230002)] })
    },
  }
  const callback = new URL(document.currentScript.src).searchParams.get('callback')
  window[callback]?.()
}

export function stubAmap(page, options = {}) {
  return page.route(amapScript, (route) => options.unavailable
    ? route.abort()
    : route.fulfill({ contentType: 'application/javascript', body: `(${installAmap})(${JSON.stringify(options)})` }))
}
