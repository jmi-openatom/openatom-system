import * as THREE from 'three'
import { clubLab } from './jiangning'

// Coordinates match the GLB (metres, X east, Z south). Each elevation has its
// own local frame, with +Z outwards and +X to the viewer's right.
const stone = 0xd5d2cb,
  white = 0xebeae3,
  steel = 0x515e65,
  silver = 0xb8c4c9
const blue = 0x245786,
  glass = 0x6995af,
  darkGlass = 0x294859
const gym = 1508872219,
  library = 1508872221,
  post = 1508872227,
  weili = 1535120628
const matrix = new THREE.Matrix4()
const tint = new THREE.Color()

class Elevation {
  private boxes: number[] = []
  private colors: number[] = []
  private frame = new THREE.Matrix4()
  constructor(
    readonly id: number,
    readonly world: THREE.Group,
  ) {}
  face(x: number, z: number, angle = 0) {
    this.frame.makeRotationY(angle).setPosition(x, 0, z)
  }
  box(x: number, y: number, z: number, w: number, h: number, d: number, color: number, angle = 0) {
    matrix
      .makeRotationY(angle)
      .scale(new THREE.Vector3(w, h, d))
      .setPosition(x, y, z)
    matrix.premultiply(this.frame).toArray(this.boxes, this.boxes.length)
    tint.setHex(color).toArray(this.colors, this.colors.length)
  }
  add(mesh: THREE.Mesh) {
    mesh.userData.sourceId = this.id
    this.world.add(mesh)
  }
  finish(name = '实拍立面') {
    if (!this.boxes.length) return
    const mesh = new THREE.InstancedMesh(
      new THREE.BoxGeometry(),
      new THREE.MeshStandardMaterial(),
      this.boxes.length / 16,
    )
    mesh.instanceMatrix.array.set(this.boxes)
    mesh.instanceColor = new THREE.InstancedBufferAttribute(new Float32Array(this.colors), 3)
    mesh.name = name
    this.add(mesh)
  }
  sign(
    text: string,
    x: number,
    y: number,
    z: number,
    width: number,
    height: number,
    color = '#f6e4b2',
  ) {
    if (typeof document === 'undefined') return
    const canvas = document.createElement('canvas')
    canvas.width = 512
    canvas.height = Math.ceil((512 * height) / width)
    const ctx = canvas.getContext('2d')
    if (!ctx) return
    ctx.font = 'bold ' + Math.round(canvas.height * 0.86) + 'px "PingFang SC", sans-serif'
    ctx.fillStyle = color
    ctx.shadowColor = '#12202e'
    ctx.shadowOffsetY = 2
    ctx.shadowBlur = 3
    ctx.textBaseline = 'middle'
    ctx.textAlign = 'center'
    ctx.fillText(text, 256, canvas.height / 2, 504)
    const map = new THREE.CanvasTexture(canvas)
    map.colorSpace = THREE.SRGBColorSpace
    const sign = new THREE.Mesh(
      new THREE.PlaneGeometry(width, height),
      new THREE.MeshStandardMaterial({ map, transparent: true, depthWrite: false }),
    )
    sign.userData.sign = true
    sign.applyMatrix4(matrix.makeTranslation(x, y, z).premultiply(this.frame))
    this.add(sign)
  }
  panes(
    x: number,
    y: number,
    z: number,
    w: number,
    h: number,
    cols: number,
    rows: number,
    color = glass,
  ) {
    const dx = w / cols,
      dy = h / rows
    for (let i = 0; i < cols; i++) {
      const cx = x - w / 2 + dx * (i + 0.5)
      this.box(cx, y, z, dx - 0.035, h, 0.12, color)
      this.box(cx - dx / 2, y, z + 0.08, 0.07, h, 0.14, steel)
    }
    for (let i = 0; i <= rows; i++) this.box(x, y - h / 2 + dy * i, z + 0.08, w, 0.075, 0.14, steel)
  }
  stairs(width: number, top: number, z: number) {
    const count = Math.ceil(top / 0.165)
    for (let i = 0; i < count; i++) {
      const height = top * (1 - i / count)
      this.box(0, height / 2, z + 0.32 * i, width, height, 0.34, i % 2 ? 0xb1aba2 : 0xbbb7ad)
      for (const side of [-1, 1])
        this.box(
          (side * width) / 2,
          height / 2 + 0.27,
          z + 0.32 * i,
          0.36,
          height + 0.54,
          0.34,
          stone,
        )
    }
  }
  canopy(y: number, z: number, w: number, d: number) {
    this.box(0, y, z + d / 2, w, 0.13, d, 0x88acb4)
    for (let i = -5; i <= 5; i++)
      this.box((i * w) / 10, y - 0.11, z + d / 2, 0.11, 0.22, d + 0.1, steel)
    this.box(0, y, z + d, w + 0.22, 0.21, 0.12, steel)
  }
}

function gymnasium(f: Elevation) {
  // The eastern entrance is framed by two tiled piers beneath an open,
  // cantilevered elliptical rim. Keep the old footprint clear of the plaza.
  const x = -226.1,
    z = 378.1
  function drum(y: number, h: number, rx: number, rz: number, color: number) {
    const mesh = new THREE.Mesh(
      new THREE.CylinderGeometry(1, 1, h, 96),
      new THREE.MeshStandardMaterial({ color }),
    )
    mesh.scale.set(rx, 1, rz)
    mesh.position.set(x, y, z)
    f.add(mesh)
  }
  drum(1.35, 2.7, 45, 36, stone)
  drum(10, 15, 44.7, 35.7, 0x62859a)
  drum(17.65, 0.7, 48.2, 38.7, steel)
  drum(18.04, 0.24, 47.9, 38.4, 0xbfc6c8)
  for (let i = 0; i < 96; i++) {
    const a = (i * Math.PI) / 48
    const u = Math.cos(a),
      v = Math.sin(a)
    f.face(x, z)
    f.box(44.8 * u, 10, 35.8 * v, 0.18, 14.9, 0.2, silver)
    const b = a + Math.PI / 96
    for (const [rx, rz] of [
      [53.5, 43.5],
      [50.8, 41],
      [48.2, 38.7],
    ] as const) {
      const dx = rx * (Math.cos(a + Math.PI / 48) - u),
        dz = rz * (Math.sin(a + Math.PI / 48) - v)
      f.box(
        rx * Math.cos(b),
        18.18,
        rz * Math.sin(b),
        Math.hypot(dx, dz) + 0.06,
        rx === 53.5 ? 0.67 : 0.24,
        0.26,
        steel,
        -Math.atan2(dz, dx),
      )
    }
    if (i % 3 === 0) f.box(50.6 * u, 18, 41 * v, 6.3, 0.52, 0.54, steel, -a)
  }
  f.face(x + 44.8, z, Math.PI / 2)
  f.box(0, 9.9, -3, 36, 14.9, 6, stone)
  f.panes(0, 9.8, 0.12, 17, 14.7, 11, 10, 0x83a5b5)
  for (const side of [-1, 1]) {
    for (let j = 0; j < 10; j++)
      f.box(side * (8.6 + j * 0.95), 9.9, 0.35, 0.92, 14.9, 0.48, 0xd2cfca)
    for (let j = 0; j < 15; j++) f.box(side * 13, 2.65 + j, 0.61, 9.2, 0.026, 0.04, 0xa6a09a)
    f.panes(side * 17, 7.7, 0.68, 4.1, 10, 3, 6)
  }
  f.box(0, 1.22, -2, 37, 2.44, 6, stone)
  f.stairs(35, 2.48, 1.1)
  f.panes(0, 3.76, 0.34, 14, 2.6, 9, 1, darkGlass)
  f.sign('体  育  馆', 0, 10.8, 0.38, 10, 1.55)
  f.sign('GYMNASIUM', 0, 9.65, 0.38, 6, 0.59)
}

function libraryFront(f: Elevation) {
  // Recessed lobby screen, green curtain wall and the broad granite approach.
  f.face(106, 105)
  for (let j = 0; j < 72; j++) {
    const a = ((j + 0.5) * Math.PI) / 36
    for (let row = 0; row < 3; row++) {
      const r = 32.06 + row * 0.36
      const y = 15.575 + row * 4.45
      const angle = Math.PI / 2 - a
      f.box(
        r * Math.cos(a),
        y,
        r * Math.sin(a),
        2 * r * Math.tan(Math.PI / 72),
        4.31,
        0.095,
        [0x579399, 0x66a6a9, 0x77b8bb][row]!,
        angle,
      )
      f.box(
        (r + 0.08) * Math.cos(a),
        y + 0.4,
        (r + 0.08) * Math.sin(a),
        2 * r * Math.tan(Math.PI / 72),
        0.086,
        0.09,
        silver,
        angle,
      )
      f.box((r + 0.08) * Math.cos(a), y, (r + 0.08) * Math.sin(a), 0.068, 4.39, 0.1, silver, angle)
    }
  }
  f.box(0, 10.5, 30.48, 13.2, 5.1, 0.18, 0x171e21)
  f.box(0, 10.5, 30.6, 12.8, 4.7, 0.08, 0x232627)
  for (let j = -5; j <= 5; j++) f.box(j * 1.93, 13.32, 31, 0.22, 0.08, 0.24, white)
  for (let j = 0; j < 26; j++)
    f.box(0, (26 - j) * 0.168 + 0.02, 31 + j * 0.42, 20, 0.05, 0.07, 0x8f908c)
  for (let i = 0; i < 36; i++) {
    const a = (i * Math.PI) / 18
    f.box(10.8 * Math.cos(a), 28.8, 10.8 * Math.sin(a), 21.8, 0.2, 0.16, silver, -a)
  }
}

function teaching(f: Elevation) {
  if (f.id === weili) {
    f.face(230, 133.68)
    f.panes(-3, 2, 0.2, 46, 3.94, 23, 2, darkGlass)
    for (let j = 0; j < 4; j++) {
      const y = 6.18 + j * 4.05
      f.panes(-3, y, 0.14, 45, 3.14, 30, 2, 0x416887)
      for (let i = 0; i < 15; i++) {
        f.box(-24.75 + 3 * i, y, 0.36, 0.82, 3.2, 0.2, i % 3 ? 0x206ca9 : 0x225284)
        f.box(-25.26 + 3 * i, y, 0.47, 0.13, 3.28, 0.53, stone)
      }
      f.box(-3, y - 1.61, 0.38, 45, 0.12, 0.48, steel)
    }
    f.canopy(4.33, 0.3, 15, 3.4)
  } else if (f.id === -9) {
    f.face(169.6, 243, -Math.PI / 2)
    for (let j = -6; j <= 6; j++) {
      const a = j * 0.066
      const depth = 22 * Math.cos(a) - 19
      f.box(22 * Math.sin(a), 13, depth, 1.48, 16.9, 0.2, 0x7d9eb5, a)
      f.box(
        22 * Math.sin(a),
        13,
        depth + 0.13,
        j === 4 || j === -4 ? 0.35 : 0.06,
        17,
        0.2,
        Math.abs(j) === 4 ? white : steel,
        a,
      )
      for (let row = 0; row < 11; row++)
        f.box(22 * Math.sin(a), 4.8 + 1.62 * row, depth + 0.15, 1.5, 0.06, 0.11, steel, a)
      for (let n = 0; n < 3; n++)
        f.box(22 * Math.sin(a), 21.2 + n * 0.38, depth + 0.25, 1.5, 0.16, 0.54, steel, a)
    }
    f.box(0, 2.22, 0.5, 15, 4.44, 1.3, stone)
    f.panes(0, 2.2, 1.2, 9, 4.4, 6, 1, darkGlass)
    f.canopy(4.6, 1.2, 19, 4.2)
    f.sign('敏 德 楼', 0, 14, 3.3, 6.2, 1.36)
    f.sign('MINDE BUILDING', 0, 12.9, 3.3, 6, 0.57)
  } else {
    f.face(174.5, 184, -Math.PI / 2)
    f.box(0, 10.3, -2.8, 18, 20.6, 5.7, 0xa6a6a0)
    f.panes(-3.3, 11, 0.28, 7.9, 21, 5, 12, 0x7893a8)
    f.box(1, 11.6, 0.9, 0.42, 23.2, 3.4, 0x294666)
    for (let i = 0; i < 3; i++) f.sign('敬德楼'[i]!, 5.1, 18 - i * 1.47, 0.1, 1.5, 1.32, '#64583d')
  }
}

function qinyuan(f: Elevation) {
  const first = f.id === -1
  if (first) f.face(166.8, -254.5, -Math.PI / 2)
  else f.face(0.12, -298.8, Math.PI / 2)
  f.box(0, 3.45, 0.49, 10.1, 6.9, 1.32, white)
  f.panes(0, 2.06, 1.2, 5.8, 3.1, 6, 1, darkGlass)
  f.panes(0, 5.32, 1.2, 5.8, 1.85, 5, 1, 0x608098)
  for (const side of [-1, 1]) {
    f.box(3.51 * side, 3.45, 1.19, 0.85, 5.95, 0.16, blue)
    for (let i = 0; i < (first ? 6 : 28); i++)
      f.box(
        3.51 * side,
        4.3 + i * (first ? 0.4 : 0.088),
        1.34,
        0.88,
        first ? 0.14 : 0.035,
        0.21,
        first ? white : 0x487497,
      )
    f.box(4.18 * side, 5.36, 1.34, 0.22, 2.7, 0.31, blue)
    for (let j = 0; j < 3; j++) f.box((0.5 + j * 0.91) * side, 1.18, 1.91, 0.16, 1.25, 0.84, silver)
  }
  if (first) f.box(0, 6.95, 1.51, 11, 0.46, 1.85, stone)
  else f.canopy(3.63, 1.18, 8.8, 2)
  f.sign('学生公寓  沁园' + (first ? '1' : '4') + '号', 0, 3.99, 1.36, 5.9, 0.63, '#253740')
  f.stairs(9, 0.57, 2.51)
}

function diningHall(f: Elevation) {
  f.face(68.5, -342.16)
  f.box(0, 7.08, 0.47, 22, 14.16, 1.45, 0xb1b3b5)
  f.panes(-4, 6, 1.3, 11, 7.1, 4, 2, 0x5e758a)
  f.panes(4, 11.2, 1.31, 1.6, 2, 2, 2)
  f.sign('念 稼', 4, 8.72, 1.35, 4, 1, '#463a28')
  f.sign('NIANJIA DINING HALL', 4, 7.85, 1.35, 6, 0.47, '#463a28')
  f.face(79.52, -361, Math.PI / 2)
  for (let i = 0; i < 4; i++) {
    f.box(0, 3.1 + i * 2.85, 0.61, 33, 0.29, 1, 0x4079a1)
    for (let j = 0; j < 5; j++) {
      f.box(j * 2.7 - 6, 3.81 + 2.85 * i, 0.67, 1, 0.98, 0.7, stone)
      f.box(j * 2.7 - 6, 3.81 + 2.85 * i, 1.03, 0.77, 0.7, 0.05, steel)
    }
  }
  f.box(0, 1.72, 0.53, 9, 3.44, 0.58, darkGlass)
  f.box(0, 2.85, 0.89, 9, 0.8, 0.16, 0x53772e)
  f.sign('念 稼 一 餐 厅', 0, 2.85, 1, 6, 0.64)
  f.face(20, -342)
  for (let i = 0; i < 23; i++) {
    f.box(0, 0.09 * (23 - i), 0.72 + i * 0.34, 5, 0.18 * (23 - i), 0.35, steel)
    for (const s of [-1, 1])
      f.box(s * 2.55, 0.18 * (23 - i) + 0.45, 0.72 + i * 0.34, 0.13, 0.92, 0.31, blue)
  }
  f.panes(0, 5.7, 0.45, 5.4, 3, 5, 2)
  f.box(0, 7.34, 0.91, 6, 0.32, 2, blue)
}

function pool(f: Elevation) {
  f.face(-248.38, 209.18, Math.PI)
  f.box(0, 3.46, 0.1, 14.1, 6.92, 1.2, stone)
  f.panes(0, 3.57, 0.76, 8.2, 3.24, 6, 2, darkGlass)
  for (const side of [-1, 1]) {
    for (let col = 0; col < 2; col++)
      for (let row = 0; row < 2; row++)
        f.box(side * (5 + col * 0.87), 4.17 + row * 0.9, 0.77, 0.51, 0.48, 0.18, steel)
    f.panes(side * 13.36, 3.24, 0.3, 12.5, 1.58, 6, 1, glass)
    f.box(side * 13.36, 2.08, 0.64, 12.5, 0.86, 0.65, side > 0 ? 0x9b2d2d : 0x262c2d)
  }
  f.stairs(8, 2.03, 1.1)
  f.sign('游  泳  馆', 0, 6.15, 0.86, 6, 0.94)
  f.sign('Swimming Pool', 0, 5.45, 0.86, 5, 0.53)
}

function parcelStation(f: Elevation) {
  f.face(-490, 171.76)
  f.box(0, 3.14, 0, 25, 1.92, 0.88, 0x313b47)
  f.panes(0, 1.2, 0.03, 24.7, 2.4, 14, 1, 0x2d4352)
  f.box(0, 2.46, 0.67, 25, 0.19, 1.56, steel)
  for (let i = -60; i <= 60; i++) f.box(i * 0.205, 3.23, 0.46, 0.038, 1.76, 0.078, steel)
  f.face(-474.27, 161, Math.PI / 2)
  f.box(0, 1.2, 0, 16, 2.4, 0.64, 0x9ba3a6)
  f.box(0, 3.26, 0, 16, 1.73, 0.64, 0x313b47)
  for (let i = 0; i < 4; i++) f.box(0, 0.52 + i * 0.59, 0.33, 16, 0.035, 0.04, steel)
  f.sign('菜鸟驿站', 0, 1.51, 0.44, 6.2, 1.1, '#ffffff')
  f.sign('CAINIAOYIZHAN', 0, 0.75, 0.44, 5, 0.43)
}

function haihan(f: Elevation) {
  f.face(-147, 183.84)
  f.box(0, 1.98, 0, 27, 3.96, 1.7, steel)
  f.panes(0, 2.28, 0.94, 24, 3.5, 14, 2, 0x396379)
  f.canopy(4.23, 1, 26, 3.25)
  f.stairs(24, 0.48, 1.5)
  f.face(-132, 162.7)
  f.panes(0, 40.73, 0.04, 52, 3.86, 26, 2, 0x6295b9)
  for (let i = -4; i <= 4; i++) f.box(i * 6, 40.77, 0.23, 0.48, 4.22, 0.6, white)
  f.face(-146, 161.4)
  for (let i = 0; i < 6; i++) {
    f.box(0, 20.1 + 3.36 * i, 0.8, 7.4, 0.28, 1.64, steel)
    f.box(0, 20.66 + 3.36 * i, 1.53, 7.35, 1, 0.1, 0x89979a)
  }
}

function lighthouse(f: Elevation) {
  f.face(-197.96, -40.63)
  for (let row = 0; row < 16; row++) {
    const radius = 3.42 - row * 0.063
    f.box(0, 3.98 + row, radius, 1.25, 0.985, 0.14, 0x2871a4)
    for (const side of [-1, 1]) f.box(0.67 * side, 3.98 + row, radius, 0.092, 1, 0.29, steel)
    f.box(0, 3.98 + row, radius + 0.09, 0.046, 1, 0.05, steel)
  }
  for (let i = 0; i < 24; i++) {
    const a = (i * Math.PI) / 12
    f.box(Math.cos(a) * 2.69, 23.6, Math.sin(a) * 2.69, 1.02, 0.18, 0.14, steel, -a)
  }
}

// The survey GLB stores glazing as two triangles with a shared flat colour.
// Derive each bay from those vertices so the trim also follows slanted wings.
const panes = new Set([
  3561068, 3957369, 5338760, 7246500, 3826814, 3891832, 1795441, 2054243, 2390152, 4426646, 2975864,
])
const walls = new Set([
  12767445, 15132641, 16184555, 15461606, 15064780, 15392719, 15460055, 12702422,
])
function finishWindows(
  mesh: THREE.Mesh,
  id: number,
  night: Array<() => void>,
  day: Array<() => void>,
  trim: Elevation,
) {
  const geometry = mesh.geometry,
    colors = geometry.getAttribute('color'),
    pos = geometry.getAttribute('position')
  if (!colors || geometry.index) return
  const dorm =
    (id >= -5 && id < 0) ||
    [1530886392, 1530886393, 1530886401, 1530948739, 1530948740, 1530948742, 1530948743].includes(
      id,
    )
  const service = id === -6 || id === post
  const wall = new THREE.Color(dorm ? 0xe4e4e1 : service ? 0xb2b6ba : 0xdeddd7)
  const lights: number[] = []
  for (let i = 0; i < pos.count; ) {
    const color = tint.fromBufferAttribute(colors, i).getHex()
    if (walls.has(color)) colors.setXYZ(i, wall.r, wall.g, wall.b)
    if (!panes.has(color) || i + 5 >= pos.count) {
      i++
      continue
    }
    const h = pos.getY(i) - pos.getY(i + 2)
    if (h <= 0 || pos.getY(i + 5) !== pos.getY(i + 2)) {
      i++
      continue
    }
    const seed = Math.abs(Math.sin(pos.getX(i) * 73.1 + pos.getZ(i) * 4.18 + pos.getY(i) * 29.3))
    const c = tint
      .setHex(dorm ? 0x547896 : service ? 0x698799 : 0x49779a)
      .multiplyScalar(0.62 + seed * 0.62)
    for (let j = 0; j < 6; j++) {
      const shade = pos.getY(i + j) === pos.getY(i) ? 1.33 : 0.58
      colors.setXYZ(i + j, c.r * shade, c.g * shade, c.b * shade)
    }
    const dx = pos.getX(i + 1) - pos.getX(i),
      dz = pos.getZ(i + 1) - pos.getZ(i)
    const width = Math.hypot(dx, dz)
    if (width > 1.15 && h > 1.2) {
      const y = pos.getY(i) - h / 2
      trim.face(pos.getX(i) + dx / 2, pos.getZ(i) + dz / 2, -Math.atan2(dz, dx))
      const frame = dorm ? blue : steel
      // Both windings occur around the courtyards. Thin sections extend
      // through the pane to keep the frame visible from either side.
      for (const side of [-1, 1]) trim.box((side * (width - 0.07)) / 2, y, 0, 0.078, h, 0.18, frame)
      trim.box(0, y + h * 0.25, 0, width, 0.064, 0.17, frame)
      if (dorm) trim.box(0, y - 0.13, 0, width, 0.06, 0.19, frame)
      if ((dorm || id === 1508872223) && y > 4 && seed < 0.22) {
        trim.box(width * 0.27, y - h * 0.5 - 0.28, 0, 0.75, 0.53, 0.78, white)
        for (let j = 0; j < 3; j++)
          trim.box(width * 0.27, y - h * 0.5 - 0.39 + j * 0.11, 0, 0.58, 0.055, 0.81, steel)
      }
    }
    if (seed < (dorm ? 0.52 : 0.28)) lights.push(i)
    i += 6
  }
  if (!lights.length) return
  const normal = colors.array.slice()
  const lamp = new THREE.Color(0xffce87)
  night.push(() => {
    for (const index of lights)
      for (let j = index; j < index + 6; j++)
        colors.setXYZ(j, lamp.r * 1.8, lamp.g * 1.8, lamp.b * 1.8)
    colors.needsUpdate = true
  })
  day.push(() => {
    colors.array.set(normal)
    colors.needsUpdate = true
  })
}

export function refineCampus(world: THREE.Group) {
  const night: Array<() => void> = [],
    day: Array<() => void> = []
  const trim = new Elevation(0, world)
  for (const obj of [...world.children]) {
    if (!(obj instanceof THREE.Mesh)) continue
    const id = obj.userData.sourceId
    if (id === gym || (obj.userData.sign && [-1, -4, -9, -10].includes(id))) {
      world.remove(obj)
      continue
    }
    if (id === library && obj.userData.sign && obj.position.z < 136) world.remove(obj)
    if (id != null && !(obj instanceof THREE.InstancedMesh))
      finishWindows(obj, id, night, day, trim)
  }
  trim.finish('近景窗框')
  for (const id of [gym, library, 1508872223, weili, -8, -9, -1, -4, -6, -27, post]) {
    const f = new Elevation(id, world)
    if (id === gym) gymnasium(f)
    else if (id === library) libraryFront(f)
    else if (id === 1508872223) haihan(f)
    else if (id === -1 || id === -4) qinyuan(f)
    else if (id === -6) diningHall(f)
    else if (id === -27) pool(f)
    else if (id === post) parcelStation(f)
    else teaching(f)
    f.finish()
  }
  const lab = new Elevation(-10, world)
  lab.face(clubLab.x, clubLab.z)
  lab.box(0, 7.92, 0, 6.25, 0.94, 0.2, 0x075779)
  lab.box(0, 7.49, 0.11, 6.25, 0.065, 0.07, 0x61d4cc)
  lab.sign(clubLab.code, 0, 7.94, 0.12, 3, 0.76, '#ffffff')
  lab.sign('至德楼', 218.91 - clubLab.x, 4.7, 316.52 - clubLab.z, 7.4, 1.38, '#25374a')
  lab.finish()
  const tower = new Elevation(13952594575, world)
  lighthouse(tower)
  tower.finish()
  return (dark: boolean) => {
    for (const update of dark ? night : day) update()
  }
}
