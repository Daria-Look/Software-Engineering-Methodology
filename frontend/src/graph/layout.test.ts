import { describe, expect, it } from 'vitest'
import { clipLine, fit, layout, nodeHeight, nodeWidth, wire, zoom } from './layout'

describe('Граф дела', () => {
  it('карточки не перекрываются при любом допустимом количестве узлов', () => {
    for (let count = 1; count <= 200; count++) {
      const points = layout(count)
      expect(points.length).toBe(count)
      const collision = points.some((a, i) => points.some((b, j) =>
        i < j && Math.abs(a.x - b.x) < nodeWidth && Math.abs(a.y - b.y) < nodeHeight))
      expect(collision, String(count)).toBe(false)
    }
  })

  it('вписывает все узлы в видимую область', () => {
    const points = layout(200)
    const { x, y, scale } = fit(points, 1000, 480)
    for (const point of points) {
      expect(Math.abs(x + point.x * scale) + nodeWidth * scale / 2).toBeLessThan(500)
      expect(Math.abs(y + point.y * scale) + nodeHeight * scale / 2).toBeLessThan(240)
    }
  })

  it.each([320, 360, 375, 414])('на экране %d px вписывает дело с семью объектами и сохраняет размер кнопок', width => {
    const points = layout(7, true)
    const boardWidth = width - 40
    const { x, y, scale } = fit(points, boardWidth, 360)
    if (width >= 360) expect(scale * nodeHeight).toBeGreaterThanOrEqual(44)
    for (const point of points) {
      expect(Math.abs(x + point.x * scale) + nodeWidth * scale / 2).toBeLessThan(boardWidth / 2)
      expect(Math.abs(y + point.y * scale) + nodeHeight * scale / 2).toBeLessThan(180)
    }
  })

  it('оставляет внутри рамки линии, обходящие узлы по краям', () => {
    const points = layout(7, true)
    const { x, y, scale } = fit(points, 335, 430)
    for (const from of points) {
      for (const to of points) {
        if (from === to) continue
        const route = wire(from, to, points).slice(1).split('L')
        for (const point of route) {
          const [px, py] = point.split(' ').map(Number)
          expect(Math.abs(x + px * scale)).toBeLessThan(335 / 2 - 3)
          expect(Math.abs(y + py * scale)).toBeLessThan(430 / 2 - 3)
        }
      }
    }
  })

  it('раскладывает объекты в узкой области без пересечений', () => {
    for (let count = 1; count <= 15; count++) {
      const points = layout(count, true)
      expect(points.length).toBe(count)
      for (const [i, a] of points.entries()) {
        for (const b of points.slice(i + 1)) {
          expect(Math.abs(a.x - b.x) >= nodeWidth || Math.abs(a.y - b.y) >= nodeHeight).toBe(true)
        }
      }
    }
  })

  it('при масштабировании удерживает точку под курсором', () => {
    const view = { x: 40, y: -10, scale: 0.5 }
    const pointer = { x: 70, y: 100 }
    const next = zoom(view, 1.5, pointer)
    expect((pointer.x - next.x) / next.scale).toBe((pointer.x - view.x) / view.scale)
    expect((pointer.y - next.y) / next.scale).toBe((pointer.y - view.y) / view.scale)
  })

  it('проводит связь в обход промежуточного узла', () => {
    const points = [{ x: -250, y: 0 }, { x: 0, y: 0 }, { x: 250, y: 0 }]
    expect(wire(points[0], points[2], points)).toBe('M-250 -41L-250 -53L250 -53L250 -41')
  })

  it('ограничивает стрелку краями узлов, в том числе при совпадении позиций', () => {
    const p = { x: 0, y: 0 }
    expect(clipLine(p, { x: 300, y: 0 }).x2).toBe(300 - nodeWidth / 2 - 5)
    expect(clipLine(p, p)).toEqual({ x1: 0, x2: 0, y1: 0, y2: 0 })
  })
})
