import assert from 'node:assert/strict'
import { mkdtemp, readdir, rmdir, unlink } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { afterEach, beforeEach } from 'node:test'
import { Browser, Builder, By, Key, error } from 'selenium-webdriver'
import browsingContext from 'selenium-webdriver/bidi/browsingContext.js'
import chrome from 'selenium-webdriver/chrome.js'
import edge from 'selenium-webdriver/edge.js'
import firefox from 'selenium-webdriver/firefox.js'

const site = new URL(process.env.DIMS_SITE_URL || 'http://127.0.0.1:5173/')
const browser = process.env.DIMS_BROWSER || 'chrome'
if (!['localhost', '127.0.0.1', '[::1]'].includes(site.hostname) || !['https:', 'http:'].includes(site.protocol)) {
  throw new Error('Для браузерных тестов нужен локальный сервер')
}
if (!process.env.DIMS_SAMPLE_PASSWORD || !process.env.DIMS_ADMIN_PASSWORD) {
  throw new Error('Укажите DIMS_SAMPLE_PASSWORD и DIMS_ADMIN_PASSWORD для тестовой базы')
}

let driver
let downloads
let uploads
let profiler

export function profileWith(recorder) {
  profiler = recorder
}

function configure() {
  const builder = new Builder().disableEnvironmentOverrides().forBrowser(browser === 'edge' ? Browser.EDGE : browser)
  const localCert = site.protocol === 'https:' && process.env.DIMS_LOCAL_TLS === 'true'
  if (browser === 'firefox') {
    const options = new firefox.Options().enableBidi().addArguments('-headless').setAcceptInsecureCerts(localCert)
      .setPreference('intl.accept_languages', 'ru').setPreference('browser.download.folderList', 2)
      .setPreference('browser.download.dir', downloads).setPreference('browser.download.useDownloadDir', true)
      .setPreference('browser.helperApps.neverAsk.saveToDisk', 'application/octet-stream,text/plain,text/html,image/png')
    if (process.env.FIREFOX_BIN) options.setBinary(process.env.FIREFOX_BIN)
    if (process.env.GECKODRIVER_BIN) builder.setFirefoxService(new firefox.ServiceBuilder(process.env.GECKODRIVER_BIN))
    return builder.setFirefoxOptions(options)
  }
  if (!['chrome', 'edge'].includes(browser)) throw new Error('DIMS_BROWSER — chrome, firefox или edge')
  const options = browser === 'chrome' ? new chrome.Options() : new edge.Options()
  options.addArguments('--headless', '--lang=ru', '--disable-background-networking', '--disable-component-update')
    .setAcceptInsecureCerts(localCert)
    .setUserPreferences({ 'download.default_directory': downloads, 'download.prompt_for_download': false })
  if (browser === 'edge') {
    if (process.env.EDGE_BIN) options.setBinaryPath(process.env.EDGE_BIN)
    if (process.env.EDGEDRIVER_BIN) builder.setEdgeService(new edge.ServiceBuilder(process.env.EDGEDRIVER_BIN))
    return builder.setEdgeOptions(options)
  }
  if (process.env.CHROME_BIN) options.setChromeBinaryPath(process.env.CHROME_BIN)
  if (process.env.CHROMEDRIVER_BIN) builder.setChromeService(new chrome.ServiceBuilder(process.env.CHROMEDRIVER_BIN))
  return builder.setChromeOptions(options)
}

beforeEach(async () => {
  downloads = await mkdtemp(join(tmpdir(), 'casebook-browser-'))
  uploads = await mkdtemp(join(tmpdir(), 'casebook-uploads-'))
  driver = await configure().build()
  await driver.manage().window().setRect({ width: 1366, height: 900 })
  await profiler?.start(driver)
  await driver.get(site.href)
})

afterEach(async () => {
  try {
    if (driver) await profiler?.record(driver)
  } finally {
    await driver?.quit()
    driver = undefined
    for (const folder of [downloads, uploads]) {
      if (!folder) continue
      for (const name of await readdir(folder)) await unlink(join(folder, name))
      await rmdir(folder)
    }
    downloads = uploads = undefined
  }
})

const timeout = Number(process.env.DIMS_BROWSER_TIMEOUT_MS || 20000)
const all = selector => driver.findElements(By.css(selector))

async function visible(selector) {
  return driver.wait(async () => {
    const [element] = await all(selector)
    if (!element) return false
    try {
      return await element.isDisplayed() && element
    } catch (reason) {
      if (reason instanceof error.StaleElementReferenceError) return false
      throw reason
    }
  }, timeout, selector)
}

async function click(selector) {
  await (await visible(selector)).click()
}

async function login(username) {
  const password = username === 'admin' ? process.env.DIMS_ADMIN_PASSWORD : process.env.DIMS_SAMPLE_PASSWORD
  await (await visible('[name=login]')).sendKeys(username)
  await (await visible('[name=password]')).sendKeys(password, Key.ENTER)
  await visible('nav.sections')
}

async function logout() {
  await click('.tools .profile')
  await click('dialog .dialog-actions .link')
  await visible('[name=login]')
}

async function phone() {
  if (browser !== 'firefox') {
    await driver.sendDevToolsCommand('Emulation.setDeviceMetricsOverride', {
      width: 360, height: 800, mobile: true, deviceScaleFactor: 1,
    })
  } else {
    const context = await browsingContext(driver, { browsingContextId: await driver.getWindowHandle() })
    await context.setViewport(360, 800, 1)
  }
  await driver.wait(() => driver.executeScript('return innerWidth === 360'), timeout, 'Ширина страницы 360 px')
  await visible('main')
}

async function checkWidth() {
  const overflows = await driver.executeScript('return document.documentElement.scrollWidth > innerWidth')
  assert.equal(overflows, false, 'Страница выходит за границы экрана')
}

export async function checkTargets() {
  await checkWidth()
  const small = await driver.executeScript(() => {
    const scope = document.querySelector('dialog[open]') || document.body
    const problems = []
    const controls = 'button,a[href],input,select,textarea,summary'
    for (const el of scope.querySelectorAll(controls)) {
      if (!el.checkVisibility() || el.matches('.skip, :disabled')) continue
      if (el.closest('details:not([open])') && !el.matches('summary')) continue
      let target = el
      if (el.matches('input[type=checkbox],input[type=radio]')) target = el.closest('label') || el
      if (el.closest('tr')) {
        const after = getComputedStyle(el, '::after')
        if (after.position === 'absolute' && after.inset === '0px') target = el.closest('tr')
      }
      const rect = target.getBoundingClientRect()
      if (rect.height < 44 || rect.width < 44) {
        problems.push([el.getAttribute('aria-label') || el.textContent.trim() || el.type, rect.width, rect.height])
      }
    }
    return problems
  })
  assert.deepEqual(small, [], 'Область нажатия меньше 44×44')
}

export { all, browser, checkWidth, click, downloads, driver, login, logout, phone, site, timeout, uploads, visible }
