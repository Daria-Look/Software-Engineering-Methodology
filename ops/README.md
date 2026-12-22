# Локальный запуск с Docker Compose

Команды выполняются из корня репозитория. Нужен Docker с поддержкой Linux-контейнеров и команда `docker compose` с опцией `up --wait`. При первом запуске сборщик скачивает базовые образы, зависимости Maven и npm. Java, Node.js и PostgreSQL на хосте для этого варианта не нужны.

## Первый запуск

В Windows с Docker Desktop в PowerShell выполните

```powershell
docker compose run --rm setup
docker compose up -d --build --wait --wait-timeout 240
docker compose ps
curl.exe --cacert .local/server.crt https://localhost:8443/actuator/health
```

В Linux создайте каталог от своего имени, чтобы читать файлы конфигурации без прав администратора.

```sh
mkdir -p -m 700 .local
docker compose run --rm --user "$(id -u):$(id -g)" setup
docker compose up -d --build --wait --wait-timeout 240
docker compose ps
curl --cacert .local/server.crt https://localhost:8443/actuator/health
```

У `db`, `app` и `backup` должен появиться статус `healthy`. Самоподписанный сертификат выпущен для `localhost` и `127.0.0.1`. Если браузер показывает предупреждение на [локальной странице](https://localhost:8443/), сверьте сертификат с `.local/server.crt`. Не отключайте проверку TLS для других сайтов.

При первом старте в пустой базе появляется пользователь `admin`. Его начальный пароль находится в `.local/admin.password`. Создайте детектива в разделе «Пользователи» или загрузите [примеры дел](#примеры-дел) до создания сотрудников вручную.

При изменениях в коде повторите `docker compose up -d --build --wait --wait-timeout 240`. Вывод `docker compose logs --tail 80 app db backup` помогает найти причину сбоя. Для остановки используйте `docker compose down`. Флаг `--volumes` уничтожает в том числе локальные резервные копии.

## Что запускается

| Компонент | Назначение | Хранение |
|---|---|---|
| `setup` | Разовая автономная генерация паролей, ключа подписи и PKCS#12 для локального HTTPS | `.local` на хосте |
| `db` | PostgreSQL, база и роль `casebook`. Порт не публикуется | Том `postgres` |
| `app` | Spring Boot, React и Flyway. Непривилегированный процесс, корневая файловая система доступна только для чтения | Тома `files` для вложений и отчётов, `logs` для журналов |
| `backup` | `pg_dump` и архив файлов из того же снимка БД | Том `backups`. К файлам приложения есть доступ только на чтение |
| `restore` | Запускается вручную для восстановления в пустую базу и пустое хранилище | Читает `backups` и заполняет `postgres` и `files` |

[Dockerfile](../Dockerfile) выполняет `npm ci`, Vitest, проверку типов, сборку Vite и `mvn verify`. Финальный образ содержит JRE 17, JAR, файлы клиента и утилиту проверки HTTPS. Интеграционные тесты с PostgreSQL запускаются [отдельно](../tests/README.md).

Каталог конфигурации должен принадлежать только владельцу установки. Файлы внутри монтируются отдельно как секреты Compose для процессов с разными UID. Защиту от других пользователей хоста обеспечивают права каталога или ACL. Не кладите туда посторонние файлы. Сохраните каталог в защищённом месте отдельно от данных. Повторный запуск `setup` не ротирует ключи. Замена пароля в файле не изменит пароль в уже созданной БД.

### Каталоги из SAD

Пути из [§ 7.2 SAD](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit?tab=t.zfexvsgr9ko9) указаны внутри контейнеров. Положение файлов на хосте зависит от настроек Docker.

| Каталог | Сервис и содержимое | Где хранятся данные |
|---|---|---|
| `/opt/dims/backend/` | `app`, исполняемый `casebook.jar` | Слой образа, только чтение |
| `/opt/dims/frontend/` | `app`, страница входа и ресурсы сборки Vite | Слой образа, только чтение |
| `/etc/dims/` | `app`, [профиль Spring](application-container.yml) | Слой образа. Файлы паролей и сертификата подключаются отдельно в `/run/secrets/` |
| `/var/dims/uploads/` | Снимки, протоколы и файлы результатов поручений и экспертиз | Том `files` |
| `/var/dims/reports/` | Утверждённые отчёты | Тот же том `files` |
| `/var/backups/dims/` | Архивы файлов, дампы PostgreSQL и контрольные суммы | Том `backups` |
| `/var/log/dims/` | `app`, текущий журнал и предыдущие периоды Logback | Том `logs` |
| `/var/lib/postgresql/data/` | Только `db` хранит здесь кластер PostgreSQL | Том `postgres` |

У `backup` том `files` доступен только для чтения. У `restore` в этом режиме подключён том `backups`. Эти два сервиса используют клиентские утилиты PostgreSQL. Чтобы их образы не оставляли пустые анонимные тома, неиспользуемый путь данных PostgreSQL в обоих случаях занимает временная файловая система.

### Параметры

| Переменная | По умолчанию | Когда менять |
|---|---|---|
| `DIMS_HTTPS_PORT` | `8443` | Если порт занят. Привязка остаётся на `127.0.0.1` |
| `DIMS_CONFIG_DIR` | `./.local` | Для раздельных конфигураций используйте абсолютный путь к отдельному каталогу |
| `POSTGRES_MAJOR` | `16` | Версия `14` проверяется на отдельном томе с тем же номером версии для утилит копирования |
| `COMPOSE_PROJECT_NAME` | `casebook` | Имя определяет изолированные сети, образы и тома |
| `DIMS_SUBSTANCES_URL` | Пусто | Необязательный HTTPS-справочник лаборатории |

Для отдельного экземпляра с PostgreSQL 14 откройте новый PowerShell и задайте переменные **перед** первым запуском. Не меняйте старшую версию PostgreSQL поверх заполненного тома. Сохраните эти же параметры для всех команд экземпляра.

```powershell
$env:COMPOSE_PROJECT_NAME = 'casebook14'
$env:DIMS_CONFIG_DIR = Join-Path $HOME '.casebook14'
$env:POSTGRES_MAJOR = '14'
$env:DIMS_HTTPS_PORT = '8444'
docker compose run --rm setup
docker compose up -d --build --wait --wait-timeout 240
```

### Примеры дел

Можно выполнить скрипт из [основной инструкции](../README.md#первый-вход-и-примеры-дел) на хосте с Node.js. Для стандартного проекта в PowerShell задайте адрес сервера и доверенный сертификат на время команды.

```powershell
$env:DIMS_API_URL = 'https://localhost:8443'
$env:NODE_EXTRA_CA_CERTS = (Resolve-Path .local/server.crt).Path
$env:DIMS_ADMIN_PASSWORD = (Get-Content -Raw .local/admin.password).Trim()
$env:DIMS_SAMPLE_PASSWORD = Read-Host 'Пароль демонстрационных сотрудников' -MaskInput
node frontend/scripts/sample.mjs
Remove-Item Env:DIMS_ADMIN_PASSWORD, Env:DIMS_SAMPLE_PASSWORD, Env:NODE_EXTRA_CA_CERTS, Env:DIMS_API_URL
```

### Справочник веществ

При пустом `DIMS_SUBSTANCES_URL` приложение не создаёт исходящих запросов к поставщику. Если настройка задана, при открытии формы заключения сервер получает справочник одним `GET`. Запрос не содержит токен пользователя, реквизиты дела или текст заключения. Переходы по перенаправлениям отключены.

Формат обмена выбран для адаптера, поскольку в SI-1.3 нет контракта поставщика. Ответ — `200 OK`, `application/json`, до 256 КиБ и 1000 записей. Максимальная длина названия 120 символов, описания 2000.

```json
[{"name":"Графит","description":"Серый минерал"}]
```

Тайм-ауты соединения и чтения по две секунды. При ошибке лаборант может повторить запрос или отправить заключение без справочника.

## Резервная копия

Первая копия создаётся при старте `backup`, затем каждый день в 02:15 UTC. Время в имени каталога указано в UTC. Для внеплановой копии и проверки в PowerShell выполните

```powershell
$snapshot = docker compose exec -T -u dims backup /usr/local/bin/backup
if ($LASTEXITCODE -ne 0 -or $snapshot -notmatch '^\d{8}T\d{6}Z$') { throw 'Копия не создана' }
docker compose exec -T -u dims -w "/var/backups/dims/$snapshot" backup sha256sum -c SHA256SUMS
docker compose exec -T -u dims backup ls -1 /var/backups/dims
```

Процесс экспортирует снимок PostgreSQL и по нему получает дамп и список файлов. В архив входят вложения улик, поручений и экспертиз, а также утверждённые отчёты. Хеши содержимого сверяются с БД до публикации каталога копии. Журналы аудита входят в дамп. Параметры доступа и системные логи хранятся отдельно.

При отсутствии завершённой копии за последние 24 часа проверка состояния `backup` перестанет проходить. Встроенного удаления старых копий нет. Следите за свободным местом. Том на том же диске не защищает от потери хоста.

## Проверка восстановления

Для стандартного проекта с именем `casebook` выполните команды ниже в том же PowerShell, где сохранили `$snapshot`. Проект-копия получает новые тома и свободный порт. Ему нужен тот же каталог конфигурации и та же версия PostgreSQL. [Дополнение к Compose](../tests/recovery/compose.yaml) использует существующие образы и подключает том исходных копий только на чтение.

```powershell
docker compose build restore
$env:DIMS_RECOVERY_SOURCE = 'casebook'
$env:DIMS_HTTPS_PORT = '8445'
$copy = 'casebook-copy-' + (New-Guid).ToString('N').Substring(0, 8)
$argsCopy = @('compose', '-p', $copy, '-f', 'compose.yaml', '-f', 'tests/recovery/compose.yaml')
docker @argsCopy up -d --wait db
if ($LASTEXITCODE) { throw 'Не удалось запустить пустую базу' }
docker @argsCopy run --rm --no-deps restore $snapshot
if ($LASTEXITCODE) { throw 'Восстановление прервано' }
docker @argsCopy up -d --no-build --wait --wait-timeout 240 app
curl.exe --cacert .local/server.crt https://localhost:8445/actuator/health
```

Откройте копию на [порту 8445](https://localhost:8445/). Проверьте дело, откройте вложения и скачайте утверждённый отчёт. В копии должны присутствовать данные на момент снимка. Повторный запуск `restore` на заполненной базе отклоняется. После проверки остановите копию командой `docker @argsCopy down`, затем выполните `Remove-Item Env:DIMS_RECOVERY_SOURCE, Env:DIMS_HTTPS_PORT`. Полная автоматизированная проверка в двух временных проектах описана в [тестах](../tests/README.md).

## Проверка на FreeBSD

Для пункта 5.1.11 Test Plan нужен запуск в самой FreeBSD. Контейнерные образы рассчитаны на Linux. На машине сборки выполните `mvn -f backend/pom.xml verify`, `npm --prefix frontend ci` и `npm --prefix frontend run build`. Для проверки потребуются только следующие файлы в закрытом каталоге тестового пользователя гостевой ОС.

| Путь в каталоге проверки | Источник |
| --- | --- |
| `casebook.jar` | `backend/target/dims-backend-1.0.0.jar` |
| `web/` | Содержимое `frontend/dist/` без дополнительного уровня `dist` |
| `config/` | Копия отдельно подготовленного для проверки каталога `.local`. Доступ разрешите только тестовому пользователю |

Используйте OpenJDK 17 и локальный экземпляр PostgreSQL. [Создайте роль и пустую БД](../README.md#1-база-данных) в этом экземпляре. Для роли `casebook` используйте пароль из `config/database.password`. Не передавайте его в аргументах командной строки. Нужен свежий каталог данных PostgreSQL для каждой старшей версии.

В каталоге проверки выполните через `sh` следующий блок. Для PostgreSQL 14 замените `16` на `14`, оставив путь к своим файлам и журналам для каждого запуска.

```sh
umask 077
major=16
export JAVA_HOME=/usr/local/openjdk17
export DIMS_DATABASE_URL=jdbc:postgresql://127.0.0.1:5432/casebook
export DIMS_DATABASE_USERNAME=casebook
export DIMS_DATABASE_PASSWORD="$(cat config/database.password)"
export DIMS_ADMIN_PASSWORD="$(cat config/admin.password)"
export DIMS_JWT_KEY="$(cat config/jwt.key)"
export DIMS_STORAGE_PATH="$PWD/files$major" DIMS_LOG_DIR="$PWD/logs$major"
export DIMS_SUBSTANCES_URL=''
export SERVER_PORT=8443 DIMS_TLS_ENABLED=true
export SERVER_SSL_KEY_STORE="file:$PWD/config/server.p12"
export SERVER_SSL_KEY_STORE_TYPE=PKCS12
export SERVER_SSL_KEY_STORE_PASSWORD="$(cat config/tls.password)"
export SPRING_WEB_RESOURCES_STATIC_LOCATIONS="file:$PWD/web/"
"$JAVA_HOME/bin/java" -jar casebook.jar
```

По умолчанию сервер слушает только `127.0.0.1`. Для запуска браузеров на хосте локальной виртуальной машины в прогоне использован изолированный сетевой адаптер с перенаправлением порта хоста **только с `127.0.0.1`** на порт 8443 гостя. В этом варианте перед командой `java` укажите `DIMS_BIND_ADDRESS` для адреса гостевого интерфейса. PostgreSQL остаётся на петлевом интерфейсе гостя. В [инструкции испытаний](../tests/README.md#браузер-и-права-доступа) укажите в `DIMS_SITE_URL` и `DIMS_API_URL` адрес `https://localhost` с выбранным портом хоста. Для `NODE_EXTRA_CA_CERTS` нужен соответствующий `server.crt`. Достаточно запустить `node --test tests/transport.mjs` и `test:interface` с разрешением на запись. Демонстрационные данные этому сценарию не нужны.

### Тесты сервера в FreeBSD

Для сборки из исходников в гостевой системе понадобятся каталог `backend`, `tests/database`, Maven и JDK 17. Создайте отдельную БД `casebook_test` с владельцем `casebook`. В чистом сеансе `sh` перейдите в корень копии проекта. Переменная `config` в примере указывает на каталог с тем же паролем роли, что и при запуске JAR.

```sh
(
  set -eu
  umask 077
  config="$HOME/app/config"
  export JAVA_HOME=/usr/local/openjdk17
  export PATH="$JAVA_HOME/bin:$PATH"
  export DIMS_DATABASE_USERNAME=casebook
  export DIMS_DATABASE_PASSWORD="$(cat "$config/database.password")"
  export DIMS_TEST_DATABASE_URL=jdbc:postgresql://127.0.0.1:5432/casebook_test
  export DIMS_DATABASE_URL="$DIMS_TEST_DATABASE_URL"
  export DIMS_SUBSTANCES_URL=''
  mvn -f backend/pom.xml verify
  PGPASSWORD="$DIMS_DATABASE_PASSWORD" psql -X -h 127.0.0.1 -p 5432 -U casebook -d casebook_test -f tests/database/integrity.sql
)
```

Повторите для обоих экземпляров PostgreSQL, каждый раз проверяя версию клиента и сервера. В сводке Maven для полного набора должны отсутствовать пропуски, в конце проверки схемы должна появиться строка `ROLLBACK verified`. Для офлайн-сборки с уже заполненным локальным репозиторием Maven добавьте к команде `mvn` опцию `-o`. В [протоколе](../docs/test-results.md#5111-конфигурации) описан вариант с переносом на гостевую систему заранее скомпилированных тестов.
