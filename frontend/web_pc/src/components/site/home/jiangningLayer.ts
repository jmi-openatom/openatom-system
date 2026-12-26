import { refineCampus } from './campusFacades'
import modelUrl from '@/assets/campus/jiangning.glb.gz?url'
import * as THREE from 'three'
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js'
import { MercatorCoordinate, type Map as MapboxMap } from 'mapbox-gl'
import type { campusLandmarkLayer } from './campusLandmark'
import { catalog, origin, eastScale, southScale } from './jiangning'
import { LIGHTHOUSE_ID } from './campusLabels'

export async function loadJiangning(): Promise<typeof campusLandmarkLayer> {
  const response = await fetch(modelUrl)
  if (!response.ok) throw new Error(`校园模型加载失败，HTTP ${response.status}（${modelUrl}）`)
  if (response.headers.get('content-type')?.includes('text/html'))
    throw new Error(`校园模型地址返回了 HTML，请检查静态资源配置（${modelUrl}）`)
  let data = await response.arrayBuffer()
  // Some CDNs already send Content-Encoding: gzip.
  const header = new Uint8Array(data)
  if (header[0] === 0x1f && header[1] === 0x8b)
    data = await new Response(
      new Blob([data]).stream().pipeThrough(new DecompressionStream('gzip')),
    ).arrayBuffer()
  if (data.byteLength < 12 || new DataView(data).getUint32(0, true) !== 0x46546c67)
    throw new Error(`校园模型缺少有效的 glTF 二进制文件头（${modelUrl}）`)
  const { scene: world } = await new GLTFLoader().parseAsync(data, '')
  const updateWindows = refineCampus(world)
  const materials = new Set<THREE.MeshStandardMaterial>()
  const geometries = new Set<THREE.BufferGeometry>()
  const meshes: THREE.Mesh[] = []
  const originals = new Map<THREE.Mesh, THREE.MeshStandardMaterial>()
  const selected = new Map<THREE.MeshStandardMaterial, THREE.MeshStandardMaterial>()
  const details: THREE.Mesh[] = []
  const frames: THREE.Mesh[] = []
  world.traverse((obj) => {
    if (!(obj instanceof THREE.Mesh)) return
    const mat = obj.material as THREE.MeshStandardMaterial
    const id =
      catalog.get(obj.userData.sourceId) ??
      (obj.name === '校园灯塔' || obj.userData.sourceId === 13952594575 ? LIGHTHOUSE_ID : null)
    obj.userData.buildingId = id
    materials.add(mat)
    geometries.add(obj.geometry)
    if (id != null) {
      originals.set(obj, mat)
      if (!selected.has(mat)) {
        const highlight = mat.clone()
        highlight.emissive.set('#bd8337')
        highlight.emissiveIntensity = 0.055
        selected.set(mat, highlight)
        materials.add(highlight)
      }
      if (!obj.userData.sign && !obj.name.startsWith('细节')) meshes.push(obj)
    }
    if (obj.userData.sign || obj.name.startsWith('细节')) details.push(obj)
    if (obj.name === '近景窗框') frames.push(obj)
    if (obj.userData.ground) {
      // Blend the outer edge of the survey into the underlying Mapbox tiles.
      mat.transparent = true
      mat.depthWrite = false
      mat.onBeforeCompile = (shader) => {
        shader.fragmentShader = shader.fragmentShader.replace(
          '#include <map_fragment>',
          `
          #include <map_fragment>
          vec2 edge = min(vMapUv, 1.0-vMapUv);
          diffuseColor.a *= smoothstep(0.0,0.055,min(edge.x,edge.y));
        `,
        )
      }
      obj.renderOrder = -1
    }
    obj.receiveShadow = true
    obj.castShadow =
      obj.name !== '近景窗框' &&
      !obj.userData.ground &&
      !obj.userData.sign &&
      !obj.name.startsWith('细节')
  })
  const anchor = MercatorCoordinate.fromLngLat(origin)
  const unit = anchor.meterInMercatorCoordinateUnits()
  const localToMap = new THREE.Matrix4()
    .makeTranslation(anchor.x, anchor.y, anchor.z + unit * 0.35)
    .scale(
      new THREE.Vector3(
        1 / (360 * eastScale),
        -1 / (360 * Math.cos((origin[1] * Math.PI) / 180) * southScale),
        unit,
      ),
    )
    .multiply(new THREE.Matrix4().makeRotationX(Math.PI / 2))
  return (theme) => {
    const scene = new THREE.Scene()
    const camera = new THREE.Camera()
    const dark = theme === 'dark'
    updateWindows(dark)
    const sun = new THREE.DirectionalLight(dark ? 0xbddaff : 0xfff4e3, dark ? 0.86 : 2.27)
    sun.position.set(540, 750, 415)
    sun.castShadow = true
    sun.shadow.mapSize.set(2048, 2048)
    Object.assign(sun.shadow.camera, {
      left: -760,
      right: 760,
      top: 750,
      bottom: -750,
      near: 10,
      far: 2200,
    })
    sun.shadow.camera.updateProjectionMatrix()
    sun.shadow.normalBias = 0.23
    sun.shadow.bias = -0.000085
    scene.add(
      world,
      new THREE.HemisphereLight(
        dark ? 0x9fc5ee : 0xf4fbff,
        dark ? 0x879ac8 : 0xd3dfec,
        dark ? 0.83 : 1.57,
      ),
      sun,
    )
    const ray = new THREE.Raycaster()
    let map: MapboxMap, renderer: THREE.WebGLRenderer
    let rendered = false
    return {
      id: 'oa-campus-landmark',
      type: 'custom',
      renderingMode: '3d',
      onAdd(next, gl) {
        map = next
        renderer = new THREE.WebGLRenderer({ canvas: map.getCanvas(), context: gl })
        renderer.autoClear = false
        renderer.shadowMap.enabled = true
        renderer.shadowMap.autoUpdate = false
        renderer.shadowMap.needsUpdate = true
      },
      setSelected(id) {
        for (const [mesh, material] of originals)
          mesh.material = mesh.userData.buildingId === id ? selected.get(material)! : material
        map?.triggerRepaint()
      },
      pick(point) {
        if (!rendered || map.getZoom() < 14) return
        const canvas = map.getCanvas()
        const x = (point.x / canvas.clientWidth) * 2 - 1,
          y = 1 - (point.y / canvas.clientHeight) * 2
        const inv = camera.projectionMatrixInverse
        const start = new THREE.Vector3(x, y, -1).applyMatrix4(inv)
        ray.set(start, new THREE.Vector3(x, y, 1).applyMatrix4(inv).sub(start).normalize())
        return ray.intersectObjects(
          meshes.filter((m) => m.visible),
          false,
        )[0]?.object.userData.buildingId
      },
      render(_gl, matrix) {
        if (map.getZoom() < 14) return
        for (const frame of frames) frame.visible = map.getZoom() >= 16.8
        for (const detail of details) detail.visible = map.getZoom() >= 15
        camera.projectionMatrix.fromArray(matrix as number[]).multiply(localToMap)
        camera.projectionMatrixInverse.copy(camera.projectionMatrix).invert()
        renderer.resetState()
        renderer.render(scene, camera)
        rendered = true
      },
      onRemove() {
        world.traverse((o) => {
          if (o instanceof THREE.InstancedMesh) o.dispose()
        })
        for (const geometry of geometries) geometry.dispose()
        for (const mat of materials) {
          mat.map?.dispose()
          mat.dispose()
        }
        sun.shadow.dispose()
        renderer.dispose()
      },
    }
  }
}
