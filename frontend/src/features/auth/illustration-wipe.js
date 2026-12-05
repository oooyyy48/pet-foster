const bands = 4
const edge = [0, .65, -.4, .85, -.75, .4, -.55, .8, 0]

export function paintWipe(canvas, image, progress, erasing) {
  const { width, height } = canvas
  const context = canvas.getContext('2d')
  const pass = Math.min(bands - 1, Math.floor(progress * bands))
  const fraction = progress * bands - pass
  const rowHeight = height / bands
  const direction = pass % 2 === 0 ? 1 : -1
  const x = direction === 1 ? fraction * width : (1 - fraction) * width
  const y = (pass + .5) * rowHeight

  context.clearRect(0, 0, width, height)
  context.save()
  context.beginPath()
  if (erasing) context.rect(0, 0, width, height)
  if (pass) context.rect(0, 0, width, pass * rowHeight)
  const start = direction === 1 ? 0 : width
  const roughness = rowHeight * .13 * Math.sin(Math.PI * fraction)
  context.moveTo(start, pass * rowHeight)
  for (const [index, offset] of edge.entries()) {
    const front = Math.max(0, Math.min(width, x + offset * roughness * direction))
    context.lineTo(front, (pass + index / (edge.length - 1)) * rowHeight)
  }
  context.lineTo(start, (pass + 1) * rowHeight)
  context.closePath()
  context.clip('evenodd')
  context.drawImage(image, 0, 0, width, height)
  context.restore()
  return { x, y, direction }
}
