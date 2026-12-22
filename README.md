# Software Engineering Methodology at ITMO University (2025-2027)

## Casebook Holmes · второй семестр

Приложение для ведения расследований. В карточке дела собраны улики, материалы опросов, задачи, экспертизы, граф связей и итоговые отчёты. Администратор управляет учётными записями и доступом к делам.

### Весь проект в Docker

Из корня репозитория запустите Docker Compose с Linux-контейнерами. В PowerShell команды выглядят так.

```powershell
docker compose run --rm setup
docker compose up -d --build --wait --wait-timeout 240
docker compose ps
curl.exe --cacert .local/server.crt https://localhost:8443/actuator/health
```

Дождитесь `{"status":"UP"}` и откройте [Casebook Holmes](https://localhost:8443/). Для первого входа используйте `admin`. Пароль находится в файле `.local/admin.password`. Браузер может предупредить о локальном самоподписанном сертификате. Сверьте его с `.local/server.crt`. Для Linux порядок создания каталога отличается, см. [настройку Compose](ops/README.md).

Spring Boot раздаёт собранный клиент и API на одном порту с TLS 1.3. PostgreSQL 16 доступен только внутри проекта. Сервис `backup` сохраняет базу и вложения при запуске и ежедневно в 02:15 UTC. Команда `docker compose down` остановит проект с сохранением данных. Для следующего запуска достаточно `docker compose up -d --wait --wait-timeout 240`.

[Настройка портов, PostgreSQL 14, примеры дел и восстановление копии](ops/README.md) · [Проверки в контейнерах и по отдельности](tests/README.md) · [Требования и сценарии](docs/requirements.md) · [Результаты по пунктам Test Plan](docs/test-results.md)

### Раздельный запуск для разработки

Понадобятся PostgreSQL 14+ с `psql`, JDK 17, Maven 3.9 и Node.js 22 LTS с npm 10. Для клиента проверены Node.js 22.24.0 и npm 10.9.9. Совместимые версии Node.js перечислены в [package.json](frontend/package.json).

Запускайте компоненты по порядку. Команды ниже рассчитаны на PowerShell 7.1+ в корне репозитория. Для сервера и клиента откройте отдельные терминалы. Пароли вводятся в приглашении терминала. В этом режиме HTTP ограничен локальной машиной. Для проверки HTTPS используйте вариант с Compose.

| Компонент | Адрес по умолчанию | Как проверить |
|---|---|---|
| [PostgreSQL](backend/src/main/resources/db/migration) | `127.0.0.1:5432`, база `casebook` | Подключиться через `psql` под пользователем `casebook` |
| [Сервер](backend) | `http://127.0.0.1:8080` | [Состояние сервера](http://127.0.0.1:8080/actuator/health) возвращает `{"status":"UP"}` |
| [Клиент](frontend) | [http://127.0.0.1:5173](http://127.0.0.1:5173) | Открывается форма входа |

#### 1. База данных

Проверьте, запущена ли база.

```powershell
pg_isready -h 127.0.0.1 -p 5432
```

Если база отвечает `accepting connections`, переходите к созданию роли. Если служба PostgreSQL в Windows остановлена, найдите её имя в выводе `Get-Service -Name 'postgresql*'` и запустите в PowerShell от имени администратора, например `Start-Service -Name postgresql-x64-15` для PostgreSQL 15. Повторите проверку.

Один раз подключитесь под администратором СУБД.

```powershell
psql -h 127.0.0.1 -U postgres -d postgres
```

В консоли `psql` создайте роль и базу. Команда `\password` дважды запросит пароль роли `casebook`. Он понадобится серверу.

```sql
CREATE ROLE casebook LOGIN;
\password casebook
CREATE DATABASE casebook OWNER casebook;
\q
```

Проверьте подключение из PowerShell. Таблицы создаст Flyway при запуске сервера.

```powershell
psql -h 127.0.0.1 -U casebook -d casebook -c "SELECT current_user, current_database()"
```

#### 2. Сервер

В первом терминале задайте пароль роли PostgreSQL и отдельный пароль для первого входа в приложение. Пароль пользователя приложения должен содержать не менее 12 символов и занимать до 72 байт в UTF-8.

```powershell
Set-Location backend
$env:DIMS_DATABASE_PASSWORD = Read-Host 'Пароль роли casebook в PostgreSQL' -MaskInput
$env:DIMS_ADMIN_PASSWORD = Read-Host 'Новый пароль администратора приложения' -MaskInput
mvn spring-boot:run
```

В пустой базе сервер создаёт пользователя `admin`. При последующих запусках можно пропустить строку с `DIMS_ADMIN_PASSWORD`. Изменение этой переменной не сбрасывает сохранённый пароль.

#### 3. Клиент

Во втором терминале проверьте готовность API, установите зависимости из lock-файла и запустите Vite.

```powershell
Invoke-RestMethod http://127.0.0.1:8080/actuator/health
Set-Location frontend
npm ci
npm run dev
```

Откройте адрес из вывода Vite. При свободном порте это [127.0.0.1:5173](http://127.0.0.1:5173). Клиент отправляет запросы на `/api`, Vite перенаправляет их серверу. Для остановки нажмите `Ctrl+C` в каждом терминале. При следующем запуске `npm ci` нужен только после изменения зависимостей.

#### Первый вход и примеры дел

Для работы с пустой базой войдите под `admin` и создайте сотрудника с ролью «Детектив» в разделе «Пользователи». Под его логином можно создать первое дело и назначить участников.

Для демонстрации можно загрузить шесть готовых расследований. Запустите скрипт **до ручного создания сотрудников и дел**, когда в базе есть только `admin`. Оставьте сервер включённым и откройте отдельный терминал в корне проекта. Для демонстрационных сотрудников выберите отдельный пароль длиной от 12 символов до 72 байт в UTF-8.

```powershell
Set-Location frontend
$env:DIMS_ADMIN_PASSWORD = Read-Host 'Пароль admin' -MaskInput
$env:DIMS_SAMPLE_PASSWORD = Read-Host 'Общий пароль пяти демонстрационных сотрудников' -MaskInput
npm run sample
Remove-Item Env:DIMS_ADMIN_PASSWORD, Env:DIMS_SAMPLE_PASSWORD
```

| Логин | Роль | Что посмотреть |
|---|---|---|
| `holmes` | Детектив | Дело «Этюд в багровых тонах», улики и граф связей |
| `watson` | Ассистент | Задача «Сверить показания» |
| `lestrade` | Инспектор | Дела, за которые отвечает инспектор |
| `wiggins` | Агент | Задача «Найти кэбмена № 12457» и регистрация улик |
| `stafford` | Лаборант | Запрос на химический анализ табачного пепла |

#### Порты и данные

Задайте переменные в терминале соответствующего компонента до его запуска. При смене порта API укажите `SERVER_PORT` у сервера и `DIMS_API_URL` у клиента и скрипта примеров.

| Переменная | Значение по умолчанию |
|---|---|
| `DIMS_DATABASE_URL` | `jdbc:postgresql://127.0.0.1:5432/casebook` |
| `DIMS_DATABASE_USERNAME` | `casebook` |
| `SERVER_PORT` | `8080` |
| `DIMS_API_URL` | `http://127.0.0.1:8080` |
| `DIMS_STORAGE_PATH` | `storage` в рабочем каталоге сервера. Здесь хранятся вложения |
| `DIMS_LOG_DIR` | `logs` в рабочем каталоге сервера |
| `DIMS_JWT_KEY` | Случайный ключ на время работы процесса. Чтобы сохранить сеансы при перезапуске, задайте постоянный ключ в Base64 из минимум 32 случайных байт |

Для переноса данных нужны и база PostgreSQL, и каталог вложений. Не добавляйте пароли, ключи и локальные данные в Git.

#### Сборка и тесты

В каталоге `backend` команда `mvn verify` запускает тесты с H2 и собирает JAR. Для интеграционных тестов один раз создайте отдельную базу командой `CREATE DATABASE casebook_test OWNER casebook;` в `psql` под администратором. В том же каталоге укажите подключение к тестовой БД. Используются те же `DIMS_DATABASE_USERNAME` и `DIMS_DATABASE_PASSWORD`, что и для запуска сервера.

```powershell
$env:DIMS_TEST_DATABASE_URL = 'jdbc:postgresql://127.0.0.1:5432/casebook_test'
mvn verify
```

Без `DIMS_TEST_DATABASE_URL` интеграционные тесты PostgreSQL пропускаются. Тесты создают отдельную схему и удаляют её после прогона. Собранный сервер можно запустить командой `java -jar target/dims-backend-1.0.0.jar` с теми же переменными окружения.

В каталоге `frontend` после `npm ci` запустите тесты и сборку.

```powershell
npm test
npm run build
```

Сборка проверяет типы и записывает клиент в `frontend/dist`. Для локального просмотра сборки при работающем API используйте `npm run preview`.

Браузерные тесты Selenium проверяют шесть ролей на примерах из `npm run sample`. Нужны запущенные сервер и клиент и установленный Chrome или Firefox. В отдельном терминале в каталоге `frontend` укажите пароли, которые использовали для загрузки примеров.

```powershell
$env:DIMS_ADMIN_PASSWORD = Read-Host 'Пароль admin' -MaskInput
$env:DIMS_SAMPLE_PASSWORD = Read-Host 'Пароль демонстрационных сотрудников' -MaskInput
$env:DIMS_BROWSER = 'chrome'
npm run test:browser
Remove-Item Env:DIMS_ADMIN_PASSWORD, Env:DIMS_SAMPLE_PASSWORD
```

Значения `DIMS_BROWSER` для Firefox и Edge — `firefox` и `edge`. Если Vite выбрал другой порт, укажите его в `DIMS_SITE_URL`, например `http://127.0.0.1:5174/`. Команда `test:browser` не создаёт дел и не меняет материалы расследования. Входы и выходы записываются в журнал.

Для [остальных сценариев](tests/README.md) нужна отдельная тестовая база. Они создают пользователей, дела и файлы. Проверка восстановления использует два временных проекта Compose.

[Версии и лицензии основных зависимостей](THIRD_PARTY_LICENSES.md)

## Диаграммы SAD

Диаграммы выполнены в Enterprise Architect 15.

|Раздел|Материалы|
|-|-|
|4. Use Case View|[Варианты использования](Diagrams/UseCaseView/UseCaseDiagram/index.html), [классы](Diagrams/UseCaseView/ClassDiagram/index.html), [активность](Diagrams/UseCaseView/ActivityDiagram/index.html), [состояния](Diagrams/UseCaseView/StateMachineDiagram/index.html), [последовательность](Diagrams/UseCaseView/SequenceDiagram/index.html), [кооперация](Diagrams/UseCaseView/CooperativeDiagram/index.html), [PNG](Images/UseCaseView), [нативный проект EA](Models/Casebook-Holmes-UseCase-View.eapx)|
|5. Logical View|[Общий HTML-отчёт](Diagrams/LogicalView/index.html), [состав раздела и отдельные отчёты](Diagrams/LogicalView/README.md), [PNG](Images/LogicalView), [нативный проект EA](Models/Casebook-Holmes-Logical-View.eapx)|

HTML-отчёты используют JavaScript для дерева модели.



Для локального просмотра UseCaseView воспользуйтесь [инструкцией](Diagrams/UseCaseView/ЗАПУСК.md).



Для локального просмотра LogicalView запустите в корне репозитория:

```powershell
py -m http.server 8765 --bind 127.0.0.1
```

Откройте `http://127.0.0.1:8765/Diagrams/LogicalView/` в браузере. На GitHub HTML-файлы отображаются как исходный код; PNG доступны для просмотра прямо в репозитории.

## Диаграммы Use Cases

[IMG](Images/UseCasesAll), [XMI](Diagrams/UseCasesAll/XMI_Export), [нативный проект EA](Models/Casebook-Holmes-UseCase-All.eapx)

## Основа ПО

[Прототип ПО (1 семестр)](Prototype_%281_semester%29/methodology-soft-main), 
[Макет UI (2 семестр)](UI/Casebook-Holmes-UI.html)


## Документы

[Монодокумент](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit?usp=sharing)

Монодокумент включает в себя:
* Vision проекта DIMS “Casebook Holmes”.
* Software Requirements Specification проекта DIMS “Casebook Holmes”.
* Use Case Specification проекта DIMS “Casebook Holmes”.
* Software Development Plan проекта DIMS “Casebook Holmes”.
* Glossary проекта DIMS “Casebook Holmes”.
* Business Case проекта DIMS “Casebook Holmes”.
* Glossary проекта DIMS “Casebook Holmes”.
* Risk List проекта DIMS “Casebook Holmes”.
* Software Architecture Document проекта DIMS “Casebook Holmes”.
* Test plan
* Use Cases all
