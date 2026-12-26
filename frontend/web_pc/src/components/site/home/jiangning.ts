import { boundary, places } from './jiangning.json'
import { CAMPUS_BUILDINGS, LIGHTHOUSE_ID } from './campusLabels'

// Local metres in the tour survey, positive east and south.
export const origin: [number, number] = [118.90200605, 31.92111555]
export const eastScale = 94573.95400384643
export const southScale = 110885.42988586391
export function lngLat(x: number, z: number): [number, number] {
  return [origin[0] + x / eastScale, origin[1] - z / southScale]
}
const project = (p: number[]) => lngLat(p[0]!, p[1]!)
export const perimeter: GeoJSON.Polygon = { type: 'Polygon', coordinates: [boundary.map(project)] }
export const extent: GeoJSON.Polygon = {
  type: 'Polygon',
  coordinates: [
    [
      [-750, -750],
      [750, -750],
      [750, 750],
      [-750, 750],
      [-750, -750],
    ].map(project),
  ],
}
export const catalog = new Map(places.map((p) => [p.id, p.catalog]))
export const targets = new Map<string | number, { center: [number, number]; height: number }>()
export const footprints: GeoJSON.FeatureCollection<GeoJSON.Polygon> = {
  type: 'FeatureCollection',
  features: places.map((p) => {
    const coords = p.pts.map(project)
    if (!targets.has(p.catalog ?? p.id)) {
      const xs = p.pts.map((pt) => pt[0]!),
        zs = p.pts.map((pt) => pt[1]!)
      targets.set(p.catalog ?? p.id, {
        center: lngLat(
          (Math.min(...xs) + Math.max(...xs)) / 2,
          (Math.min(...zs) + Math.max(...zs)) / 2,
        ),
        height: p.height,
      })
    }
    return {
      type: 'Feature',
      id: p.catalog ?? p.id,
      geometry: { type: 'Polygon', coordinates: [[...coords, coords[0]!]] },
      properties: { height: p.height, name: p.name },
    }
  }),
}
targets.set(LIGHTHOUSE_ID, { center: lngLat(-197.96, -40.63), height: 29.2 })
export const labels: GeoJSON.FeatureCollection<GeoJSON.Point> = {
  type: 'FeatureCollection',
  features: [
    ...CAMPUS_BUILDINGS.map(({ id, name }) => {
      const target = targets.get(id)!
      return {
        type: 'Feature' as const,
        id,
        properties: { name, height: target.height + 2 },
        geometry: { type: 'Point' as const, coordinates: target.center },
      }
    }),
    ...(
      [
        ['南京交院站', -205, 657],
        ['半霞湖', 15, 226],
        ['南门', 106, 432],
        ['田径场', 192, -94],
      ] as const
    ).map(([name, x, z]) => ({
      type: 'Feature' as const,
      properties: { name, height: 5 },
      geometry: { type: 'Point' as const, coordinates: lngLat(x, z) },
    })),
  ],
}

// Face the main entrance when opening an archive. Mapbox bearing is
// clockwise from north, so an east-facing door is viewed looking west.
export function entranceBearing(id: string | number) {
  switch (id) {
    case 1508872219:
    case 'reference-3':
      return -83
    case 'reference-swimming-center':
      return 175
    case 'reference-2':
    case 'reference-11':
    case 'reference-13':
      return 86
    case 'reference-4':
      return -38
    default:
      return -6
  }
}

// Second floor, first bay of the central classroom above the south entrance.
export const clubLab = {
  code: 'E207',
  buildingId: 'reference-15',
  x: 217.21,
  y: 6.24,
  z: 315.68,
  name: '社团实验室',
} as const
export const labLocation = lngLat(clubLab.x, clubLab.z)
