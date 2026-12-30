// Offline demo only. Match the real label's QR Model 2 v2-L and Code 128-B payload.
// No identifier, address or public document URL is generated here.
const patterns = ('212222 222122 222221 121223 121322 131222 122213 122312 132212 221213 221312 231212 ' +
  '112232 122132 122231 113222 123122 123221 223211 221132 221231 213212 223112 312131 ' +
  '311222 321122 321221 312212 322112 322211 212123 212321 232121 111323 131123 131321 ' +
  '112313 132113 132311 211313 231113 231311 112133 112331 132131 113123 113321 133121 ' +
  '313121 211331 231131 213113 213311 213131 311123 311321 331121 312113 312311 332111 ' +
  '314111 221411 431111 111224 111422 121124 121421 141122 141221 112214 112412 122114 ' +
  '122411 142112 142211 241211 221114 413111 241112 134111 111242 121142 121241 114212 ' +
  '124112 124211 411212 421112 421211 212141 214121 412121 111143 111341 131141 114113 ' +
  '114311 411113 411311 113141 114131 311141 411131 211412 211214 211232 2331112').split(' ')

function multiply(a, b) {
  let v = 0
  while (b) {
    if (b & 1) v ^= a
    b >>>= 1
    a <<= 1
    if (a & 256) a ^= 0x11d
  }
  return v
}

function qr(payload) {
  const words = Array(44).fill(0)
  let bit = 0
  const put = (v, n) => {
    for (let i = n - 1; i >= 0; i--, bit++) words[bit >> 3] |= ((v >> i) & 1) << (7 - bit % 8)
  }
  put(4, 4)
  put(payload.length, 8)
  for (const c of payload) put(c.charCodeAt(0), 8)
  bit = Math.ceil((bit + Math.min(4, 272 - bit)) / 8)
  for (let i = bit; i < 34; i++) words[i] = (i - bit) % 2 ? 17 : 236
  const poly = Array(10).fill(0)
  poly[9] = 1
  for (let i = 0, root = 1; i < 10; i++, root = multiply(root, 2)) {
    for (let j = 0; j < 10; j++) poly[j] = multiply(poly[j], root) ^ (poly[j + 1] ?? 0)
  }
  for (let i = 0; i < 34; i++) {
    const factor = words[i] ^ words[34]
    for (let j = 0; j < 10; j++) words[34 + j] = (words[35 + j] ?? 0) ^ multiply(poly[j], factor)
  }
  const n = 25
  const grid = Array.from({ length: n }, () => Array(n).fill(null))
  const set = (x, y, v) => { if (x >= 0 && y >= 0 && x < n && y < n) grid[y][x] = !!v }
  for (let i = 0; i < n; i++) { set(i, 6, i % 2 === 0); set(6, i, i % 2 === 0) }
  for (const [cx, cy] of [[3,3],[21,3],[3,21]]) {
    for (let y = -4; y <= 4; y++) for (let x = -4; x <= 4; x++) {
      const d = Math.max(Math.abs(x), Math.abs(y))
      set(cx + x, cy + y, d !== 2 && d !== 4)
    }
  }
  for (let y = -2; y <= 2; y++) for (let x = -2; x <= 2; x++) {
    set(18 + x, 18 + y, Math.max(Math.abs(x), Math.abs(y)) !== 1)
  }
  const f = (i) => (0x77c4 >> i) & 1
  for (let i = 0; i < 6; i++) set(8, i, f(i))
  set(8, 7, f(6)); set(8, 8, f(7)); set(7, 8, f(8))
  for (let i = 9; i < 15; i++) set(14 - i, 8, f(i))
  for (let i = 0; i < 8; i++) set(24 - i, 8, f(i))
  for (let i = 8; i < 15; i++) set(8, 10 + i, f(i))
  set(8, 17, true)
  bit = 0
  for (let right = 24; right >= 1; right -= 2) {
    if (right === 6) right = 5
    for (let row = 0; row < n; row++) {
      const y = ((right + 1) & 2) === 0 ? 24 - row : row
      for (let x = right; x >= right - 1; x--) if (grid[y][x] === null) {
        const v = bit < 352 && ((words[bit >> 3] >> (7 - bit % 8)) & 1)
        set(x, y, !!v !== ((x + y) % 2 === 0))
        bit++
      }
    }
  }
  if (bit !== 359) throw new Error('Invalid QR layout')
  return grid
}

export function mockParcelLabel(tracking) {
  if (!/^LS\d{12}$/.test(tracking)) throw new Error('Invalid tracking number')
  const payload = tracking + '-1'
  let content = '0 g\n'
  const text = (size, x, y, value) => { content += `BT /F1 ${size} Tf ${x} ${y} Td (${value}) Tj ET\n` }
  const rect = (x, y, w, h) => { content += [x,y,w,h].map(v => v.toFixed(3)).join(' ') + ' re f\n' }
  text(16,22,265,'LogiFlow - Etiquette colis')
  text(12,22,238,'Suivi : ' + tracking)
  text(11,22,218,'Colis : ' + payload)
  qr(payload).forEach((row,y) => row.forEach((dark,x) => { if (dark) rect(130 + 4*x,95 + 4*(24-y),4,4) }))
  const symbols = [...payload].map(c => c.charCodeAt(0) - 32)
  const checksum = (104 + symbols.reduce((sum, v, i) => sum + (i + 1)*v, 0)) % 103
  const bars = [104,...symbols,checksum,106].map(v => patterns[v]).join('')
  const scale = 300 / (20 + [...bars].reduce((sum,v) => sum + Number(v),0))
  let x = 30 + 10*scale
  ;[...bars].forEach((v,i) => {
    const width = Number(v)*scale
    if (i % 2 === 0) rect(x,38,width,40)
    x += width
  })
  text(10,22,17,payload)
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 360 290] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>',
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',
    `<< /Length ${content.length} >>\nstream\n${content}endstream`,
  ]
  let pdf = '%PDF-1.4\n'
  const offsets = objects.map((obj,i) => {
    const offset = pdf.length
    pdf += `${i+1} 0 obj\n${obj}\nendobj\n`
    return offset
  })
  const xref = pdf.length
  pdf += 'xref\n0 6\n0000000000 65535 f \n' + offsets.map(v => String(v).padStart(10,'0') + ' 00000 n \n').join('')
  pdf += `trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF\n`
  return new Blob([pdf], { type: 'application/pdf' })
}
