import { expect, it } from 'vitest'
import { attachmentError } from './drafts'

const limit = 50 * 1024 * 1024

it('разрешает пять подходящих файлов размером до 50 МиБ каждый', () => {
  const files = ['Фото.JPG', 'план.jpeg', 'опись.docx', 'протокол.pdf', 'заметка.txt']
    .map(name => ({ name, size: limit }))
  expect(attachmentError(files)).toBeUndefined()
  expect(attachmentError([...files, { name: 'улика.png', size: 1 }])).toContain('до пяти файлов')
})

it.each([
  ['Фото.png', limit + 1, 'размер превышает 50 МБ'],
  ['запись.txt', 0, 'файл пуст'],
  ['архив.zip', 200, 'формат не поддерживается'],
] as const)('указывает причину отказа для %s и сохраняет исходный список', (name, size, cause) => {
  const accepted = { name: 'снимок.webp', size: 42 }
  const selection = [accepted, { name, size }]
  expect(attachmentError(selection)).toBe(name + ' — ' + cause)
  expect(selection[0]).toBe(accepted)
  expect(attachmentError([accepted])).toBeUndefined()
})
