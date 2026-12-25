import assert from 'node:assert/strict'
import { createHash, randomUUID } from 'node:crypto'
import { readFile, readdir, unlink, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { By, Key, Select } from 'selenium-webdriver'
import { all, browser, checkWidth, click, downloads, driver, site, timeout, uploads, visible } from './browser.mjs'

const origin = new URL(process.env.DIMS_API_URL || site)
if (process.env.DIMS_ALLOW_TEST_WRITES !== 'true' || !['127.0.0.1', 'localhost', '[::1]'].includes(origin.hostname)
    || !['https:', 'http:'].includes(origin.protocol)) {
  throw new Error('Для записи в отдельную локальную тестовую базу установите DIMS_ALLOW_TEST_WRITES=true')
}
const password = process.env.DIMS_SAMPLE_PASSWORD

export async function api(path, token, body, method = body ? 'POST' : 'GET', expected) {
  const headers = token ? { Authorization: 'Bearer ' + token } : {}
  if (!(body instanceof FormData)) headers['Content-Type'] = 'application/json'
  const response = await fetch(new URL('/api' + path, origin), {
    method, redirect: 'error', headers, body: body == null || body instanceof FormData ? body : JSON.stringify(body),
    signal: AbortSignal.timeout(60000),
  })
  const action = method + ' ' + path + ' → ' + response.status
  if (expected !== undefined) assert.equal(response.status, expected, action)
  else assert.ok(response.ok, action)
  if (!response.ok || response.status === 204) {
    await response.body?.cancel()
    return
  }
  return response.headers.get('content-type')?.includes('application/json') ? response.json() :
    Buffer.from(await response.arrayBuffer())
}

export async function session(login) {
  return (await api('/auth/login', null, { login, password: login === 'admin' ? process.env.DIMS_ADMIN_PASSWORD : password })).token
}

export async function team(...roles) {
  const admin = await session('admin')
  const result = {}
  const code = randomUUID().slice(0, 8)
  const names = { DETECTIVE: 'Ирина Белова', INSPECTOR: 'Илья Смирнов', ASSISTANT: 'Анна Орлова',
    AGENT: 'Павел Морозов', LAB_ANALYST: 'Лев Тихонов' }
  for (const role of roles) {
    const input = { login: role.toLowerCase() + '-' + code, fullName: names[role] + ' ' + code, role, password, caseIds: [] }
    result[role] = (await api('/admin/users', admin, input)).user
  }
  await api('/auth/logout', admin, null, 'POST')
  return result
}

export async function viewport(width, height) {
  if (browser === 'firefox') {
    const [frameWidth, frameHeight] = await driver.executeScript('return [outerWidth - innerWidth, outerHeight - innerHeight]')
    await driver.manage().window().setRect({ width: width + frameWidth, height: height + frameHeight })
  } else {
    await driver.sendDevToolsCommand('Emulation.setDeviceMetricsOverride', {
      width, height, mobile: false, deviceScaleFactor: 1,
    })
  }
  await driver.wait(() => driver.executeScript('return innerWidth === arguments[0] && innerHeight === arguments[1]',
    width, height), timeout, 'Размер окна ' + width + '×' + height)
}

export async function textIn(selector, term) {
  await driver.wait(() => driver.executeScript((css, expected) =>
    Array.from(document.querySelectorAll(css)).some(element => element.innerText.includes(expected)), selector, term),
  timeout, selector + ' — ' + term)
}

export async function type(selector, value) {
  const element = await visible(selector)
  if (await element.getProperty('value')) await element.sendKeys(Key.chord(Key.CONTROL, 'a'))
  await element.sendKeys(value || Key.BACK_SPACE)
}

export async function setDate(selector, value) {
  const element = await visible(selector)
  await driver.executeScript((input, date) => {
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(input, date)
    input.dispatchEvent(new Event('input', { bubbles: true }))
    input.dispatchEvent(new Event('change', { bubbles: true }))
  }, element, value)
}

export async function choose(selector, value) {
  const element = await visible(selector)
  await new Select(element).selectByValue(String(value))
}

export async function submit() {
  const button = await visible('dialog .dialog-actions .primary')
  await driver.wait(() => button.isEnabled(), timeout, 'Кнопка сохранения')
  await button.click()
}

export async function dismiss() {
  await click('.dialog-heading button')
  await driver.wait(async () => !(await all('dialog[open]')).length, timeout, 'Окно должно закрыться после нажатия на крестик')
}

export async function openCase(title) {
  await click('nav.sections a[href="#/cases"]')
  await textIn('.subject a', title)
  await driver.findElement(By.linkText(title)).click()
  await textIn('.overview-title h1', title)
}

export async function fillCase(title, description, members = []) {
  await type('dialog input[maxlength="250"]', title)
  await type('dialog textarea', description)
  await choose('dialog select:not([required])', 'HIGH')
  await setDate('dialog input[type="date"]', '2026-03-01')
  await visible('dialog .membership summary')
  if (members.length) {
    await click('dialog summary')
    for (const member of members) {
      const selector = '//dialog//label[contains(., "' + member.fullName + '")]/input[@type="checkbox"]'
      await driver.findElement(By.xpath(selector)).click()
    }
    await click('dialog summary')
  }
}

export async function createCase(title, description, members) {
  await click('.register-head button.primary')
  await fillCase(title, description, members)
  await submit()
  await textIn('.overview-title h1', title)
  await visible('.case-meta .status.NEW')
  const number = await (await visible('.overview-title .caption')).getText()
  assert.match(number, /№ 2026-\d+/)
  return number
}

export const photo = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=', 'base64')

export async function attach(name, contents) {
  const file = join(uploads, name)
  await writeFile(file, contents)
  await driver.findElement(By.css('dialog input[type=file][multiple]')).sendKeys(file)
  await textIn('dialog', name)
}

export async function fillEvidence(title, file, contents = photo) {
  await type('dialog input[maxlength="250"]', title)
  await type('dialog textarea', 'Оттиск на внутренней стороне оконной рамы')
  await type('dialog input[maxlength="2000"]', 'Читальный зал')
  await setDate('dialog input[type="datetime-local"]', '2026-03-01T10:00')
  if (file) await attach(file, contents)
}

export async function fillTask(title, employee) {
  await type('dialog input[maxlength="250"]', title)
  await type('dialog textarea', 'Проверить окна читального зала')
  await choose('dialog select[required]', employee.id)
  await setDate('dialog input[type="datetime-local"]', '2035-10-10T12:00')
}

export async function downloaded(extension, sha) {
  return driver.wait(async () => {
    const names = await readdir(downloads)
    const candidates = names.filter(name => name.endsWith(extension))
    for (const name of candidates) {
      const path = join(downloads, name)
      try {
        const bytes = await readFile(path)
        if (createHash('sha256').update(bytes).digest('hex') !== sha) continue
        await unlink(path)
        return bytes
      } catch (reason) {
        // Firefox can still hold the completed file open while it finalizes the download.
        if (!['EBUSY', 'EPERM', 'ENOENT'].includes(reason.code)) throw reason
      }
    }
    return false
  }, timeout, 'Файл ' + extension + ' должен совпадать с исходным')
}

export async function verifyPhoto() {
  await click('dialog .attachments .file')
  await downloaded('.png', createHash('sha256').update(photo).digest('hex'))
}

export async function approve(terms) {
  await click('.tile[href$="/reports"]')
  await click('.report-controls fieldset .primary')
  for (const text of terms) await textIn('article.sheet', text)
  await checkWidth()
  await click('.report-controls fieldset .primary')
  return (await visible('.checksum code')).getText()
}

export async function downloadReport(sha, terms) {
  await click('.report-controls button.primary')
  const file = await downloaded('.html', sha)
  for (const text of terms) assert.ok(file.toString().includes(text), 'В отчёте нет строки ' + text)
}
