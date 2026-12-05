export const perches = [
  { x: 69, y: 12.5 },
  { x: 31, y: 37.5 },
  { x: 69, y: 62.5 },
  { x: 31, y: 87.5 },
]

function jumpPoint(chapter, flight) {
  const from = perches[chapter]
  const to = perches[chapter + 1]
  const stride = flight * flight * (3 - 2 * flight)
  return {
    x: from.x + (to.x - from.x) * stride,
    y: from.y + (to.y - from.y) * flight - 48 * flight * (1 - flight),
  }
}

export function catPose(position, lastChapter) {
  const chapter = Math.min(Math.floor(position), lastChapter)
  const phase = position - chapter
  const direction = chapter % 2 === 0 ? -1 : 1

  if (chapter === lastChapter || phase < .15) {
    return { ...perches[chapter], chapter, direction, sprite: 0, rotation: 0 }
  }
  if (phase < .25) {
    return { ...perches[chapter], chapter, direction, sprite: 1, rotation: 0 }
  }
  if (phase < .85) {
    const flight = (phase - .25) / .6
    return {
      ...jumpPoint(chapter, flight),
      chapter,
      direction,
      sprite: flight < .18 ? 2 : flight < .64 ? 3 : 4,
      rotation: direction * (flight * 14 - 7),
    }
  }
  return { ...perches[chapter + 1], chapter: chapter + 1, direction: phase < .94 ? direction : -direction, sprite: phase < .94 ? 5 : 0, rotation: 0 }
}
