import assert from 'node:assert/strict'
import { afterEach, beforeEach, test } from 'node:test'
import { Builder, By, Key, error, until } from 'selenium-webdriver'
import chrome from 'selenium-webdriver/chrome.js'
import firefox from 'selenium-webdriver/firefox.js'

const site = new URL(process.env.DIMS_SITE_URL || 'http://127.0.0.1:5173/')
const browser = process.env.DIMS_BROWSER || 'chrome'
if (!['localhost', '127.0.0.1', '[::1]'].includes(site.hostname)) {
  throw new Error('Для браузерных тестов нужен локальный сервер')
}
if (!process.env.DIMS_SAMPLE_PASSWORD || !process.env.DIMS_ADMIN_PASSWORD) {
  throw new Error('Укажите DIMS_SAMPLE_PASSWORD и DIMS_ADMIN_PASSWORD для базы с примерами дел')
}

let driver
beforeEach(async () => {
  const builder = new Builder().forBrowser(browser)
  if (browser === 'chrome') {
    const options = new chrome.Options().addArguments('--headless', '--lang=ru')
    if (process.env.CHROME_BIN) options.setChromeBinaryPath(process.env.CHROME_BIN)
    builder.setChromeOptions(options)
  } else if (browser === 'firefox') {
    const options = new firefox.Options().addArguments('-headless').setPreference('intl.accept_languages', 'ru')
    if (process.env.FIREFOX_BIN) options.setBinary(process.env.FIREFOX_BIN)
    builder.setFirefoxOptions(options)
  } else {
    throw new Error('Допустимые значения DIMS_BROWSER — chrome и firefox')
  }
  driver = await builder.build()
  await driver.manage().window().setRect({ width: 1366, height: 900 })
  await driver.get(site.href)
})

afterEach(async () => {
  await driver?.quit()
  driver = undefined
})

const timeout = 10000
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
  if (browser === 'chrome') {
    await driver.sendDevToolsCommand('Emulation.setDeviceMetricsOverride', {
      width: 360, height: 800, mobile: true, deviceScaleFactor: 1,
    })
  } else {
    // У настольного Firefox есть минимальная ширина окна.
    const frame = await driver.executeScript(() => {
      const frame = document.createElement('iframe')
      frame.style.border = '0'
      frame.width = '360'
      frame.height = '800'
      frame.src = location.href
      document.body.replaceChildren(frame)
      return frame
    })
    await driver.switchTo().frame(frame)
  }
  await driver.wait(() => driver.executeScript('return innerWidth === 360'), timeout, 'Ширина страницы 360 px')
  await visible('main')
}

async function checkWidth() {
  const overflows = await driver.executeScript('return document.documentElement.scrollWidth > innerWidth')
  assert.equal(overflows, false, 'Страница выходит за границы экрана')
}

const firstCase = 'Этюд в багровых тонах'

test('детектив находит дело и открывает улику на графе с телефона', async () => {
  await phone()
  await login('holmes')
  await visible('.subject a')
  await (await visible('.registry-tools input[type=search]')).sendKeys('Этюд')
  await driver.wait(async () => (await all('.subject a')).length === 1, timeout)
  const link = await visible('.subject a')
  assert.equal(await link.getText(), firstCase)
  assert.equal(await link.getCssValue('text-decoration-line'), 'underline')
  await link.click()
  await visible('.case-summary')
  await checkWidth()
  const actions = await all('.case-summary .actions a')
  assert.equal(actions.length, 4)
  const sizes = await Promise.all(actions.map(button => button.getRect()))
  assert.ok(sizes.every(rect => rect.height >= 44 && rect.height === sizes[0].height))
  assert.ok(sizes.every(rect => Math.abs(rect.width - sizes[0].width) <= 1))
  assert.equal(sizes[0].y, sizes[1].y)
  assert.equal(sizes[2].y, sizes[3].y)
  assert.ok(sizes[2].y > sizes[0].y)
  await click('.tile[href$="/graph"]')
  await visible('.node.PERSON')
  await checkWidth()
  const before = await (await visible('.board-controls span')).getText()
  await click('[aria-label="Приблизить"]')
  await driver.wait(async () => (await (await visible('.board-controls span')).getText()) !== before, timeout)
  await click('[aria-label="Показать весь граф"]')
  await click('.node.EVIDENCE')
  await click('.node-detail a[href*="/evidence/"]')
  await visible('dialog .dialog-content')
  await checkWidth()
  await click('.dialog-heading button')
  await logout()
})

test('черновик дела переживает перезагрузку и сбрасывается по команде', async () => {
  await login('holmes')
  await click('.register-head button')
  const title = 'dialog input[maxlength="250"]'
  const name = 'Пропавший архив'
  await (await visible(title)).sendKeys(name)
  assert.equal(await (await visible('summary')).getCssValue('text-decoration-line'), 'underline')
  await click('summary')
  await click('.membership input[type=checkbox]')
  await driver.actions().sendKeys(Key.ESCAPE).perform()
  await driver.wait(async () => !(await all('dialog[open]')).length, timeout)
  await driver.navigate().refresh()
  await click('.register-head button')
  assert.equal(await (await visible(title)).getAttribute('value'), name)
  await click('summary')
  assert.equal(await (await visible('.membership input[type=checkbox]')).isSelected(), true)
  await click('dialog .notice button.link')
  assert.equal(await (await visible(title)).getAttribute('value'), '')
  assert.equal(await (await visible('.membership input[type=checkbox]')).isSelected(), false)
  await click('.dialog-heading button')
  await logout()
})

test('агент видит свои задания, лаборант — запросы на экспертизу', async () => {
  await phone()
  await login('wiggins')
  assert.match(await (await visible('.records tbody')).getText(), /Найти кэбмена/)
  assert.equal((await all('nav a[href="#/cases"]')).length, 0)
  await click('.records tbody a')
  await visible('dialog .work-title')
  await checkWidth()
  await click('.dialog-heading button')
  await logout()
  await login('stafford')
  assert.match(await (await visible('.records tbody')).getText(), /Химический анализ/)
  await click('.records tbody a')
  assert.match(await (await visible('dialog .dialog-content')).getText(), /сорт табака/)
  await checkWidth()
  await click('.dialog-heading button')
  await logout()
})

test('ассистент и инспектор видят разные действия в открытом деле', async () => {
  for (const username of ['watson', 'lestrade']) {
    await login(username)
    await (await driver.wait(until.elementLocated(By.linkText(firstCase)), timeout)).click()
    await visible('.case-summary')
    assert.equal((await all('.overview-title .actions')).length, username === 'lestrade' ? 1 : 0)
    assert.equal((await all('a[href$="/evidence/new"]')).length, username === 'watson' ? 1 : 0)
    assert.equal((await all('.tile[href$="/graph"]')).length, 0)
    await logout()
  }
})

test('администратор открывает событие в журнале и карточку сотрудника', async () => {
  await login('admin')
  await visible('.records tbody')
  await click('nav a[href="#/audit"]')
  await click('.records tbody button')
  await click('dialog a[href^="#/users/"]')
  await visible('dialog .work-title .status')
  await click('.dialog-heading button')
  await logout()
})
