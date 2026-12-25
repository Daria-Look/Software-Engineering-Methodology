# Как проверить Casebook Holmes

[Матрица требований](../docs/requirements.md) · [Протокол испытаний](../docs/test-results.md) · [Сборка и копии](../ops/README.md)

Примеры рассчитаны на PowerShell 7 в корне репозитория. Для проверок с записью используйте отдельную локальную БД. Браузерные и нагрузочные сценарии создают собственные записи и файлы.

## Быстрый запуск в контейнерах

Нужны Node.js 22 и локальный Docker Compose с Linux-контейнерами. На хосте устанавливать Maven, JDK и PostgreSQL не требуется. Скрипты проверки, восстановления и нагрузки [проверяют](local-docker.mjs) сокет активного контекста Docker и `DOCKER_HOST`. Поддерживаются локальные сокеты Unix и именованные каналы Windows. Запустите нужную команду или обе по очереди.

```powershell
node tests/verify.mjs 14
node tests/verify.mjs 16
```

[Проверка](verify.mjs) использует [отдельный проект Compose](compose.yaml). Первый аргумент задаёт основную версию PostgreSQL, по умолчанию 16. Для каждой версии выполняется один и тот же набор.

1. Собирается клиент из стадии `web` корневого Dockerfile. Vitest запускается повторно, даже если Docker взял стадию из кеша.
2. Создаётся пустая база `casebook_test` в памяти. Случайные пароли действуют только для этого прогона. Порты на хосте не открываются.
3. Под ролью `casebook` без прав администратора БД выполняются миграции, [проверки целостности](database/integrity.sql) и откат.
4. Maven выполняет `verify`, включая тесты с PostgreSQL. После завершения проверяется отсутствие временных схем.

Команда возвращает ненулевой код при ошибке. Проверки браузера, HTTPS, восстановления и нагрузки запускаются отдельно. Проект не обращается к основной БД. Скрипт удаляет созданные им контейнеры, сети и образ клиента при выходе. После принудительного завершения процесса для проверки оставшихся ресурсов используйте случайное имя проекта из первой строки вывода.

При первом запуске Docker загружает отсутствующие базовые образы, сборка клиента — пакеты npm. Для сервера Maven загружает зависимости в одноразовый контейнер. Если уже есть полный локальный репозиторий Maven, можно указать его каталог в `DIMS_TEST_MAVEN_CACHE`. Тогда Maven использует `--offline`, каталог доступен только для чтения.

## Сервер, H2 и PostgreSQL

Понадобятся JDK 17, Maven 3.9 и клиент `psql`. В чистом терминале выполните

```powershell
mvn -f backend/pom.xml verify
```

Так запускаются изолированные тесты сервисов и H2 для репозитория сеансов. Пропущенные тесты с PostgreSQL отмечаются в сводке Maven. Для отдельной проверки только сервисов без БД выполните

```powershell
mvn -f backend/pom.xml '-Dtest=*ServiceTest,CaseAccessRulesTest' test
```

Для PostgreSQL 14 и 16 следуйте [инструкции создания роли](../README.md#1-база-данных). В каждом экземпляре создайте пустую базу `CREATE DATABASE casebook_test OWNER casebook`. Укажите её порт. Пароль запрашивает терминал. Повторите обе команды проверки на каждом экземпляре.

```powershell
$port = 5432
$env:DIMS_DATABASE_USERNAME = 'casebook'
$env:DIMS_DATABASE_PASSWORD = Read-Host 'Пароль casebook' -MaskInput
$env:DIMS_TEST_DATABASE_URL = "jdbc:postgresql://127.0.0.1:$port/casebook_test"
mvn -f backend/pom.xml verify
psql -X -h 127.0.0.1 -p $port -U casebook -d casebook_test -f tests/database/integrity.sql
```

Тесты MockMvc применяют миграции в случайной схеме и удаляют её при закрытии контекста. [Проверка ограничений](database/integrity.sql) работает в отдельной транзакции только в БД с суффиксом `_test`. Права на создание схем нужны в обоих случаях. Итог SQL-скрипта содержит число проверок каждого типа и проверку отката.

Для измерения покрытия строк сервера в том же терминале запустите

```powershell
$jacoco = 'org.jacoco:jacoco-maven-plugin:0.8.14'
mvn -f backend/pom.xml clean "${jacoco}:prepare-agent" verify "${jacoco}:report"
Remove-Item Env:DIMS_TEST_DATABASE_URL, Env:DIMS_DATABASE_PASSWORD, Env:DIMS_DATABASE_USERNAME
```

Откройте `backend/target/site/jacoco/index.html`. При сравнении прогонов не объединяйте данные из разных версий приложения. Отчёт и результаты Surefire в Git не входят.

## Клиент

Установите Node.js из диапазона [package.json](../frontend/package.json) и выполните

```powershell
npm --prefix frontend ci
npm --prefix frontend test
npm --prefix frontend run build
```

Vitest проверяет код без браузера. Сборка запускает проверку типов и Vite. Для Selenium нужны Chrome, Firefox или Microsoft Edge и соответствующий WebDriver. Можно задать абсолютные пути в парах `CHROME_BIN` и `CHROMEDRIVER_BIN`, `FIREFOX_BIN` и `GECKODRIVER_BIN`, `EDGE_BIN` и `EDGEDRIVER_BIN`. При заранее подготовленных драйверах задайте `SE_OFFLINE=true`.

## Браузер и права доступа

Для штатной конфигурации используйте отдельное имя проекта, свободный порт и новый каталог секретов. Убедитесь, что Docker работает локально. Значения переменных ниже относятся только к текущему терминалу. Браузерные проверки используют локальный драйвер и игнорируют `SELENIUM_REMOTE_URL`.

```powershell
$env:COMPOSE_PROJECT_NAME = 'casebook-ui-' + (New-Guid).ToString('N').Substring(0, 8)
$env:DIMS_CONFIG_DIR = Join-Path ([IO.Path]::GetTempPath()) $env:COMPOSE_PROJECT_NAME
$env:POSTGRES_MAJOR = '16'
$env:DIMS_HTTPS_PORT = '18443'
$env:DIMS_SUBSTANCES_URL = ''
docker compose run --rm setup
docker compose up -d --wait --build --wait-timeout 240
$env:DIMS_SITE_URL = 'https://localhost:18443/'
$env:DIMS_API_URL = 'https://localhost:18443'
$env:DIMS_LOCAL_TLS = 'true'
$env:NODE_EXTRA_CA_CERTS = Join-Path $env:DIMS_CONFIG_DIR 'server.crt'
$env:DIMS_ADMIN_PASSWORD = (Get-Content -Raw (Join-Path $env:DIMS_CONFIG_DIR 'admin.password')).Trim()
$env:DIMS_SAMPLE_PASSWORD = Read-Host 'Отдельный пароль для тестов, 12–72 байта ASCII' -MaskInput
$env:DIMS_BROWSER = 'chrome'
node --test tests/transport.mjs
npm --prefix frontend run sample
npm --prefix frontend run test:browser
```

`sample` требует пустую базу с одним администратором. `test:browser` читает эти примеры. Следующие команды создают собственных сотрудников и данные. Для них требуется явное разрешение на запись.

```powershell
$env:DIMS_ALLOW_TEST_WRITES = 'true'
npm --prefix frontend run test:interface
npm --prefix frontend run test:workflow
npm --prefix frontend run test:materials
npm --prefix frontend run test:revisions
npm --prefix frontend run test:permissions
npm --prefix frontend run test:mobile
npm --prefix frontend run test:performance
```

| Команда | Что проверяется |
|---|---|
| `node --test tests/transport.mjs` | Доверие к локальному сертификату, TLS 1.3, заголовки, выдача JS, CSS и SVG, доступ к служебным ресурсам |
| `test:browser` | Шесть сценариев на демонстрационных данных, в том числе переходы и размеры элементов при ширине 360 px |
| `test:interface` | Три размера окна, проверка обязательных полей, двойное нажатие, отмена, вложение, граф, поиск, отчёт |
| `test:workflow` | Передача расследования от детектива до инспектора, конфликт двух правок, оба заключения и обоснование гипотезы в скачанном отчёте |
| `test:materials` | Лица, места, опросы, поиск по делам и связям, подбор места осмотра, экспертиза, хронологический отчёт, сроки и перенос поручения |
| `test:revisions` | Обновление графа в двух сеансах, изоляция событий, конфликт правок, уведомление, закрытие, возобновление и выход с черновиком или без него |
| `test:permissions` | 19 запросов от шести ролей и без входа, административные операции, журнал |
| `test:mobile` | В Chrome или Edge с эмуляцией 360×800, GPS и разрыва сети |
| `test:performance` | В Chrome, на свободном стенде. Создаёт две большие карточки, загружает три файла по 50 МиБ и проверяет превышение лимита |

Для измерения покрытия клиента в Chrome выполните `npm --prefix frontend run test:coverage`. Команда запускает семь наборов от `test:browser` до `test:mobile` за один проход. Нужны данные `sample`, разрешение на запись и сервер с той же производственной сборкой клиента. Замеры времени и восстановление запускайте отдельно.

[Сценарий измерения](../frontend/tests/coverage.mjs) собирает JS и карты исходников в памяти, сверяет код каждого JS-файла с ответом сервера и читает счётчики V8 через Chrome DevTools Protocol. В знаменателе строки TS и TSX из `frontend/src`, для которых карта указывает хотя бы один фрагмент JS. Строка засчитывается, если выполнился хотя бы один такой фрагмент. Результаты по файлам выводятся в терминал. Стили, типы без исполняемого кода и сторонние библиотеки в эту метрику не входят.

Для контрольного сценария § 5.1.11 повторите `test:interface` с `DIMS_BROWSER` равным `chrome`, `firefox` и `edge` на каждой версии БД. Для [нативной проверки на FreeBSD](../ops/README.md#проверка-на-freebsd) используйте те же собранные файлы. При медленной эмуляции параметр `DIMS_BROWSER_TIMEOUT_MS` увеличивает ожидание Selenium. Он не меняет нормативы производительности.

Дополнительно можно выполнить [коллекцию Postman](access/agent.postman_collection.json) из `test:permissions`. Newman устанавливается как отдельный инструмент вне приложения. Тест передаёт токен агента и два идентификатора через память процесса. Окружение Postman с паролями сохранять не нужно.

```powershell
$tools = Join-Path ([IO.Path]::GetTempPath()) 'casebook-postman-tools'
npm install --prefix $tools --ignore-scripts --no-audit --no-fund newman@6.2.3
$env:NODE_PATH = Join-Path $tools 'node_modules'
$env:DIMS_POSTMAN = 'true'
npm --prefix frontend run test:permissions
Remove-Item Env:NODE_PATH, Env:DIMS_POSTMAN
```

Закройте браузерный стенд командой `docker compose down`. Для удаления данных одноразового прогона проверьте имя проекта через `docker compose ps` и используйте `down --volumes` только для созданного вами тестового проекта. Пароли и локальные файлы ключей удаляйте после завершения всех проверок с ними.

## Сбой БД и восстановление

Оставьте каталог секретов и переменные тестовых пользователей из предыдущего раздела. Задайте два свободных соседних порта. В примере это 18500 и 18501. Не запускайте на этих портах уже существующее приложение.

```powershell
$env:DIMS_SITE_URL = 'https://localhost:18500/'
$env:DIMS_API_URL = 'https://localhost:18500'
$env:DIMS_BROWSER = 'chrome'
npm --prefix frontend run test:recovery
```

[Сценарий](../frontend/tests/recovery.mjs) сам собирает контейнеры, создаёт два проекта со случайными именами и отдельными томами, останавливает их БД или процесс Java и в конце удаляет испытательные проекты. Второй проект читает только копию первого. В логе есть время перезапуска и время восстановления с проверкой файлов. Подготовка образов в эти времена не входит.

## JMeter и объём данных

Запустите отдельный терминал с JDK 17, Node.js и распакованным Apache JMeter 5.6.3. Перейдите в корень репозитория. В каждом режиме нужен новый пустой проект. Укажите в `JMETER_HOME` каталог, содержащий `bin/ApacheJMeter.jar`. Достаточно запустить команды один раз для каждого режима, меняя `$mode` и имя проекта.

```powershell
$mode = 'volume'
$env:JMETER_HOME = Read-Host 'Путь к Apache JMeter'
$env:COMPOSE_PROJECT_NAME = 'casebook-' + $mode + '-' + (New-Guid).ToString('N').Substring(0, 8)
$env:COMPOSE_FILE = 'compose.yaml;tests/load/compose.yaml'
$env:DIMS_CONFIG_DIR = Join-Path ([IO.Path]::GetTempPath()) $env:COMPOSE_PROJECT_NAME
$env:DIMS_HTTPS_PORT = '18447'
$env:DIMS_SUBSTANCES_URL = ''
docker compose run --rm setup
docker compose up -d --build --wait --wait-timeout 240 db app
$env:NODE_EXTRA_CA_CERTS = Join-Path $env:DIMS_CONFIG_DIR 'server.crt'
$env:DIMS_ADMIN_PASSWORD = (Get-Content -Raw (Join-Path $env:DIMS_CONFIG_DIR 'admin.password')).Trim()
$env:DIMS_SAMPLE_PASSWORD = Read-Host 'Пароль тестовых пользователей' -MaskInput
node tests/load/run.mjs $mode
```

В Linux разделитель файлов в `COMPOSE_FILE` — двоеточие. Рабочая БД называется `casebook_load_test`. Дополнение [Compose](load/compose.yaml) открывает метрики Actuator только администратору. [Скрипт подготовки](load/dataset.sql) проверяет базу и число строк. [Шаблон JMeter](load/Investigation.jmx) обращается только к `127.0.0.1`.

| Режим | Нагрузка |
|---|---|
| `check` | Короткий пробный цикл и конфликт двух сеансов |
| `volume` | От 100 до 10 000 дел. На каждом из трёх объёмов по десять открытий дела, поисков улики, регистраций и поисков по всем доступным материалам |
| `load` | 10 пользователей, добавление по 10 раз в минуту до 50, затем минимум 10 минут на 50 |
| `stress` | Ступени 50, 75, 100, 125, 150 и восстановление на 50. Свыше пяти минут на ступень с учётом времени разгона |

В первой строке вывода указан временный каталог с JMX, измерениями JTL и выборками метрик. Чтобы выбрать другой каталог вне репозитория, заранее задайте `DIMS_RESULTS`. Успех требует кода возврата 0 и совпадения числа подтверждённых регистраций с числом записей в PostgreSQL.

Перед следующим режимом выполните `docker compose down` в том же терминале. Проверьте имя предыдущего тестового проекта перед удалением его томов. Закрытие терминала сбросит тестовые переменные окружения.
