import { describe, expect, it } from 'vitest'
import { GCJ02, ZOOM_RANGE, clampZoom, locationPoint, nextZoomLevel, pointOf } from '@/shared/maps/amap'
import { wheelPixels, wheelSteps } from '@/shared/maps/wheel-zoom'
import { easeOutCubic, zoomDuration } from '@/shared/maps/zoom-animation'
import { activeFilters, areaKeys, clearGeo, filterError, filtersFrom, mapBounds } from '@/features/catalog/stay-query'
import { locationForm, locationKey, locationPayload } from '@/features/institution/profile-form'

describe('map coordinate boundaries', () => {
  it('keeps existing URL filters but never treats unlabelled coordinates as GCJ02', () => {
    const filters = filtersFrom({ longitude: '121.47', latitude: '31.23', radiusKm: '3', sort: 'DISTANCE', keyword: '猫' })
    expect(filters).toMatchObject({ longitude: '', latitude: '', radiusKm: '', sort: 'RATING', keyword: '猫' })
  })

  it('removes the entire viewport as one filter', () => {
    const bounds = { west: '120', east: '122', south: '30', north: '32' }
    const filters = filtersFrom({ ...bounds, coordinateSystem: GCJ02, petSpecies: 'CAT' })
    expect(filterError(filters)).toBeFalsy()
    expect(mapBounds(filters)).toEqual(bounds)
    expect(activeFilters(filters).find((chip) => chip.key === 'west').keys).toEqual(areaKeys)
    clearGeo(filters, areaKeys)
    expect(filters).toMatchObject({ coordinateSystem: '', petSpecies: 'CAT' })
    expect(mapBounds(filters)).toBeNull()
  })

  it('accepts provider coordinates without mapping empty, invalid, or unverified points', () => {
    expect(pointOf('121.48,31.23')).toEqual([121.48, 31.23])
    expect(pointOf([0, 0])).toEqual([0, 0])
    expect(pointOf(['', 0])).toBeNull()
    expect(pointOf([181, 0])).toBeNull()
    expect(locationPoint({ longitude: 121.48, latitude: 31.23 })).toBeNull()
  })

  it('requires the address and coordinates actually being submitted to be confirmed', () => {
    const legacy = { cityCode: '310101', address: '原地址', longitude: 121.48, latitude: 31.23 }
    expect(locationForm(legacy)).toMatchObject({ longitude: '', latitude: '', locationConfirmation: '' })
    const form = locationForm({ ...legacy, coordinateSystem: GCJ02 })
    form.address = '新地址'
    expect(() => locationPayload(form)).toThrow(/确认机构位置/)
    form.locationConfirmation = locationKey(form)
    expect(locationPayload(form)).toMatchObject({ address: '新地址', coordinateSystem: GCJ02 })
  })

  it('keeps zoom steps inside the provider range', () => {
    expect(clampZoom(0)).toBe(ZOOM_RANGE[0])
    expect(clampZoom(21)).toBe(ZOOM_RANGE[1])
    expect(clampZoom('12.6')).toBe(13)
    expect(clampZoom('not-a-number')).toBe(ZOOM_RANGE[0])
    expect(nextZoomLevel(4, 1)).toBe(5)
    expect(nextZoomLevel(ZOOM_RANGE[1], 1)).toBe(ZOOM_RANGE[1])
    expect(nextZoomLevel(ZOOM_RANGE[0], -1)).toBe(ZOOM_RANGE[0])
    expect(nextZoomLevel(undefined, 1)).toBe(ZOOM_RANGE[0] + 1)
  })

  it('normalizes wheel deltas and caps one gesture at three zoom steps', () => {
    expect(wheelPixels(-120, 0)).toBe(-120)
    expect(wheelPixels(-3, 1)).toBe(-48)
    expect(wheelPixels(-1, 2)).toBe(-100)
    expect(wheelPixels('x')).toBe(0)
    expect(wheelSteps(0)).toBe(0)
    expect(wheelSteps(99)).toBe(0)
    expect(wheelSteps(120)).toBe(1)
    expect(wheelSteps(-250)).toBe(-2)
    expect(wheelSteps(900)).toBe(3)
    expect(wheelSteps(-900)).toBe(-3)
  })

  it('eases zoom over a bounded duration', () => {
    expect(zoomDuration(5, 5)).toBeGreaterThan(0)
    expect(zoomDuration(4, 6)).toBeGreaterThan(zoomDuration(4, 5))
    expect(zoomDuration(4, 40)).toBe(zoomDuration(4, 20))
    expect(easeOutCubic(0)).toBe(0)
    expect(easeOutCubic(1)).toBe(1)
    expect(easeOutCubic(0.5)).toBeCloseTo(0.875)
  })
})
