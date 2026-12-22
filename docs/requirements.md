# Соответствие требованиям Casebook Holmes

Проверка по редакции Monodocument от 22 декабря 2026 года. Номера взяты из [SRS](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit?tab=t.jmmdl138j7xq), [сценариев второго семестра](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit?tab=t.fxt2m5tq5smk), [SAD](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit?tab=t.zfexvsgr9ko9) и [Test Plan](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit?tab=t.qo198zlxpynu). В SRS 127 формулировок с 126 идентификаторами. Два разных пункта имеют номер UR-5.2. Здесь они записаны отдельно. Вкладки «Acc Test» и «Bug-List» не содержат согласованных дополнительных проверок или записей о приёмке.

Для каждого пункта указаны способ проверки и ограничения. Числа и результаты прогонов приведены [в протоколе](test-results.md). [Команды запуска](../tests/README.md) рассчитаны на отдельные локальные данные. Классы тестов находятся в [тестах сервера](../backend/src/test/java/ru/casebook/dims), файлы `.mjs` в [тестах клиента](../frontend/tests). Пункты, для которых нужны наблюдения на рабочей системе, пользовательское исследование или решение владельца продукта, выделены отдельно.

| Номера | Пунктов SRS | Реализация и проверка | Где смотреть результат |
|---|---:|---|---|
| AS, CO | 9 | [Условия и ограничения](#условия-и-ограничения-srs) | [Окружение](test-results.md#оборудование-и-инструменты), [запуск и порты](../ops/README.md#что-запускается) |
| FR | 32 | [Функциональные требования](#функциональные-требования) | [Расследование](test-results.md#513-расследование-от-создания-дела-до-получения-отчёта), [разграничение прав](test-results.md#519-права-доступа) |
| UR, UI, HI | 22 | [Удобство и устройства](#удобство-и-работа-с-устройствами) | [Формы, граф и телефон](test-results.md#514-интерфейс) |
| RR | 14 | [Надёжность](#надёжность) | [Целостность данных](test-results.md#511-целостность-бд), [восстановление](test-results.md#5110-сбой-и-восстановление) |
| PR | 11 | [Производительность](#производительность) | [Отклик](test-results.md#515-время-отклика), [нагрузка](test-results.md#516-нагрузка), [стресс](test-results.md#517-стресс-и-возврат-к-штатной-нагрузке), [рост БД](test-results.md#518-объём-данных) |
| DC | 18 | [Реализация и среда](#реализация-и-среда) | [Версии программ и ОС](test-results.md#5111-конфигурации), [методы сервисов](test-results.md#512-методы-сервисов) |
| SI, CI, CR | 13 | [Обмен данными и клиент](#обмен-данными-и-клиент) | [HTTPS](../tests/transport.mjs), [браузерные проверки](test-results.md#состав-клиентских-тестов), [справочник](../ops/README.md#справочник-веществ) |
| LC | 8 | [Условия распространения](#условия-распространения) | [Состав зависимостей](../THIRD_PARTY_LICENSES.md) |

Связанные разделы — [18 вариантов использования](#варианты-использования), [Vision](#возможности-из-vision), [решения по расхождениям](#решения-по-расхождениям), [архитектура SAD](#карта-архитектуры) и [границы проверки](#границы-проверки).

## Варианты использования

| Сценарий | Что проверяем до и после действия | Где воспроизвести |
|---|---|---|
| UC-01 | Детектив или инспектор создаёт дело. Система назначает уникальный номер, статус «Новое» и допуск автору и ответственному. Пустая карточка не попадает в реестр. | [`CaseAccessTest`](../backend/src/test/java/ru/casebook/dims/CaseAccessTest.java), [`CaseServiceTest`](../backend/src/test/java/ru/casebook/dims/cases/CaseServiceTest.java), [`interface.mjs`](../frontend/tests/interface.mjs) |
| UC-02 | Для открытого дела улика получает инвентарный номер, первую версию и вложения. Агент регистрирует свои материалы при наличии поручения. После ошибки ввода можно повторить сохранение. | [`EvidenceTest`](../backend/src/test/java/ru/casebook/dims/EvidenceTest.java), [`EvidenceServiceTest`](../backend/src/test/java/ru/casebook/dims/evidence/EvidenceServiceTest.java), [`mobile.mjs`](../frontend/tests/mobile.mjs) |
| UC-03 | Детектив или ассистент видит обстоятельства дела и описание выбранной улики в форме запроса. После отправки появляется одно поручение, улика помечена «На экспертизе». При повторе доступна ссылка на действующий запрос, включая случай одновременной отправки. | [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java), [`workflow.mjs`](../frontend/tests/workflow.mjs), [`materials.mjs`](../frontend/tests/materials.mjs) |
| UC-04 | В одной транзакции детектив сохраняет связи, гипотезу и версию графа. Ошибка одной связи отменяет всю правку. При конфликте интерфейс сохраняет введённый текст и предлагает сверить изменения. | [`GraphTest`](../backend/src/test/java/ru/casebook/dims/GraphTest.java), [`RelationshipGraphServiceTest`](../backend/src/test/java/ru/casebook/dims/graph/RelationshipGraphServiceTest.java), [`revisions.mjs`](../frontend/tests/revisions.mjs) |
| UC-05 | Для отчёта нужны допуск, заполненное дело и актуальный предпросмотр. Незаконченные исследования требуют подтверждения. Проверяются номер, автор, дата, содержимое и контрольная сумма утверждённого файла. | [`ReportBuilderTest`](../backend/src/test/java/ru/casebook/dims/report/ReportBuilderTest.java), [`ReportTest`](../backend/src/test/java/ru/casebook/dims/ReportTest.java), [`ReportServiceTest`](../backend/src/test/java/ru/casebook/dims/report/ReportServiceTest.java), [`workflow.mjs`](../frontend/tests/workflow.mjs) |
| UC-06 | Детектив или ассистент назначает задачу допущенному исполнителю. Проверяются срок, уведомление, переназначение, продление и отмена. Закрытое дело недоступно для правок. | [`TaskWorkflowTest`](../backend/src/test/java/ru/casebook/dims/TaskWorkflowTest.java), [`TaskServiceTest`](../backend/src/test/java/ru/casebook/dims/task/TaskServiceTest.java), [`workflow.mjs`](../frontend/tests/workflow.mjs) |
| UC-07 | Назначенный лаборант принимает запрос, передаёт заключение и файлы. Экспертиза и поручение завершаются, статус улики изменяется, инициатор получает уведомление. Второе заключение отклоняется. | [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java), [`LabRequestServiceTest`](../backend/src/test/java/ru/casebook/dims/lab/LabRequestServiceTest.java), [`workflow.mjs`](../frontend/tests/workflow.mjs) |
| UC-08 | Исполнитель начинает поручение и прикрепляет результат. Проверяются просрочка, невыполнение, доработка и приёмка детективом. Чужой результат отправить нельзя. | [`TaskWorkflowTest`](../backend/src/test/java/ru/casebook/dims/TaskWorkflowTest.java), [`mobile.mjs`](../frontend/tests/mobile.mjs), [`workflow.mjs`](../frontend/tests/workflow.mjs) |
| UC-09 | Детектив создаёт черновик гипотезы, указывает факты за и против, меняет статус. Инспектор получает доступ при закрытии дела и теряет при возобновлении, включая ранее утверждённые отчёты с гипотезами. | [`GraphTest`](../backend/src/test/java/ru/casebook/dims/GraphTest.java), [`ReportTest`](../backend/src/test/java/ru/casebook/dims/ReportTest.java), [`revisions.mjs`](../frontend/tests/revisions.mjs) |
| UC-10 | На графе доступны сведения об объекте, добавление лица и улики, ручная связь, масштаб и перемещение. С 201-го узла сначала требуется выбрать фильтр. | [`GraphPage.tsx`](../frontend/src/graph/GraphPage.tsx), [`GraphTest`](../backend/src/test/java/ru/casebook/dims/GraphTest.java), [`performance.mjs`](../frontend/tests/performance.mjs), [`revisions.mjs`](../frontend/tests/revisions.mjs) |
| UC-11 | Детектив или инспектор подтверждает закрытие с незаконченной работой. Фиксируются автор и дата. После возобновления доступны прежние материалы и новые правки. | [`TaskWorkflowTest`](../backend/src/test/java/ru/casebook/dims/TaskWorkflowTest.java), [`revisions.mjs`](../frontend/tests/revisions.mjs) |
| UC-12 | Вход проверяет пароль и активность записи. Сервер выдаёт JWT только после успешного входа. Для заблокированной записи или неверного пароля сеанс не открывается. Вход фиксируется в аудите. | [`AuthServiceTest`](../backend/src/test/java/ru/casebook/dims/auth/AuthServiceTest.java), [`AuthenticationTest`](../backend/src/test/java/ru/casebook/dims/AuthenticationTest.java), [`permissions.mjs`](../frontend/tests/permissions.mjs) |
| UC-13 | При выходе можно оставить черновик. Клиент закрывает соединение уведомлений, сервер отзывает сеанс и пишет в аудит. Другой сотрудник черновика не видит. Оставшееся время сеанса ограничивает срок действия потока. | [`AuthenticationTest`](../backend/src/test/java/ru/casebook/dims/AuthenticationTest.java), [`revisions.mjs`](../frontend/tests/revisions.mjs), [`NotificationStream`](../backend/src/main/java/ru/casebook/dims/notification/NotificationStream.java), [`NotificationStreamTest`](../backend/src/test/java/ru/casebook/dims/notification/NotificationStreamTest.java) |
| UC-14 | Пользователь редактирует свой профиль. Проверяются ФИО, служебные данные, версия и запись об изменении. Роль через профиль не назначается. | [`AuthenticationTest`](../backend/src/test/java/ru/casebook/dims/AuthenticationTest.java), [`permissions.mjs`](../frontend/tests/permissions.mjs) |
| UC-15 | Администратор создаёт активную запись с уникальным логином, ролью и начальными допусками. Пароль хранится как хеш. | [`UserServiceTest`](../backend/src/test/java/ru/casebook/dims/auth/UserServiceTest.java), [`AuthServiceTest`](../backend/src/test/java/ru/casebook/dims/auth/AuthServiceTest.java), [`permissions.mjs`](../frontend/tests/permissions.mjs) |
| UC-16 | Администратор просматривает страницы реестра, задаёт поисковую строку, фильтрует сотрудников и открывает карточку. Другие роли не читают реестр. | [`CaseAccessTest`](../backend/src/test/java/ru/casebook/dims/CaseAccessTest.java), [`permissions.mjs`](../frontend/tests/permissions.mjs) |
| UC-17 | Удаление блокирует учётную запись и отзывает сеансы. История и ссылки на сотрудника остаются. Повторный вход запрещён. Принятая экспертиза возвращается в общую очередь, у готового заключения сохраняется прежний автор. | [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java), [`CaseAccessTest`](../backend/src/test/java/ru/casebook/dims/CaseAccessTest.java), [`permissions.mjs`](../frontend/tests/permissions.mjs) |
| UC-18 | Администратор меняет роль и допуски. Пользователь получает уведомление, аудит хранит изменение. Старый токен после смены роли и устаревшая версия записи отклоняются. При отзыве допуска у лаборанта освобождаются только незавершённые поручения по затронутым делам. | [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java), [`UserServiceTest`](../backend/src/test/java/ru/casebook/dims/auth/UserServiceTest.java), [`CaseAccessTest`](../backend/src/test/java/ru/casebook/dims/CaseAccessTest.java), [`permissions.mjs`](../frontend/tests/permissions.mjs) |

## Возможности из Vision

[Vision](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit?tab=t.0) описывает продукт шире спецификации второго семестра. Поведение при расхождениях сверено с SRS, SAD и вкладкой «2/ UseCases».

| Пункт | Как проверить | Граница |
| --- | --- | --- |
| 5.1. Единое дело | В [`workflow.mjs`](../frontend/tests/workflow.mjs) пять сотрудников работают над одним делом. Номер дела, исполнители и материалы совпадают в карточках и отчёте. | Материалы другого дела исключаются до подсчёта результатов. |
| 5.2. Связи | [`GraphTest`](../backend/src/test/java/ru/casebook/dims/GraphTest.java), [`materials.mjs`](../frontend/tests/materials.mjs) и [`revisions.mjs`](../frontend/tests/revisions.mjs) проверяют узлы, связи, обновление графа из второго сеанса и ручное подтверждение совпавшего места. | Детектив видит до пяти предложений для выбранной улики в своём деле. Если обе записи содержат координаты, они должны совпасть. В остальных случаях сравниваются адреса без учёта регистра и повторных пробелов. Тип связи и уверенность проверяет детектив. До сохранения предложение не попадает в отчёт. |
| 5.3. Сквозной поиск | «Найти в делах» ищет по карточкам, сотрудникам, персонам, адресам, опросам, уликам, заданиям, экспертизам, гипотезам и реквизитам утверждённых отчётов. Поиск по типу связи показывает оба её конца. Проверки в [`InvestigationSearchTest`](../backend/src/test/java/ru/casebook/dims/InvestigationSearchTest.java), [`GraphTest`](../backend/src/test/java/ru/casebook/dims/GraphTest.java), [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java) и [`materials.mjs`](../frontend/tests/materials.mjs). | Прямые совпадения идут первыми. Следом идут связанные с ними записи на расстоянии одной связи, без повторов. Результат ведёт к материалу, делу сотрудника или списку отчётов. Вложенные двоичные файлы не индексируются. Доступ к гипотезам и связям соответствует UC-09. |
| 5.4. Поручения | [`TaskWorkflowTest`](../backend/src/test/java/ru/casebook/dims/TaskWorkflowTest.java), [`workflow.mjs`](../frontend/tests/workflow.mjs) и [`mobile.mjs`](../frontend/tests/mobile.mjs) проходят создание, сдачу, проверку, возврат, приёмку и чтение результата на графе. | На граф попадает принятый результат. Указанные исполнителем координаты относятся к сдаче работы. Фоновое отслеживание сотрудников не предусмотрено. |
| 5.5. Гипотезы | [`GraphTest`](../backend/src/test/java/ru/casebook/dims/GraphTest.java) и [`workflow.mjs`](../frontend/tests/workflow.mjs) проверяют сохранение черновика, смену статуса, аргументы за и против. | Редактирует детектив. Инспектор читает гипотезы закрытого дела. |
| 5.6. Отчёт | [`ReportTest`](../backend/src/test/java/ru/casebook/dims/ReportTest.java), [`materials.mjs`](../frontend/tests/materials.mjs) и [`workflow.mjs`](../frontend/tests/workflow.mjs) проверяют оба формата, наличие ожидаемых строк и контрольную сумму. | Вложение отчёта сохраняется при утверждении. Прежняя версия остаётся доступна по правилам допуска. |
| 6, 9. Стек и окружение | Java 17, React, TypeScript, PostgreSQL, JSON и UTF-8. [`transport.mjs`](../tests/transport.mjs) проверяет TLS 1.3. Для проверки печатного вида доступен HTML. | В § 5.1.11 протокола перечислены точные версии и отличия от целевого оборудования. |
| 7.1, 9.3. Быстродействие | Измерения приведены в §§ 5.1.5–5.1.8. Пороги приёмки заданы SRS § 3.4. В Vision приведены также ориентиры 2 с на операции с делом, 5 с на граф, 10 с на вложение и 8 ГБ на сервер. | Память JVM в показаниях Actuator составляет часть потребления всего сервера. |
| 7.2–7.5. Качество | Версии, журнал операций, ролевые ограничения, TLS, сохранение черновиков, отказ справочника и восстановление проверены в §§ 5.1.3–5.1.4 и 5.1.9–5.1.11. | Для защиты носителей с БД и копиями требуются настройки хоста. Не измерялись доступность за месяц и точность GPS на физическом устройстве. |
| 8. Приоритеты | Полевой режим сохраняет форму при обрыве связи, предлагает повтор и защищает регистрацию от дублирования. Лаборант может работать без внешнего справочника веществ. | Файлы хранятся в памяти открытой вкладки. Автономный запуск без сети, архивариус, электронная переписка с ведомствами и отдельный редактор справочников не описаны в 18 сценариях второго семестра и в поставку не входят. |

### Решения по расхождениям

- В [раннем описании UC-02](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit?tab=t.hi4o1to7lwya) указан лимит 20 МБ. Для CO-3, FR-3.5, второго UC-02 и теста § 5.1.5 применены 50 МиБ на файл. После отказа сохранение блокируется до удаления или замены файла. Расширение о совпадающих местах реализовано как предложение детективу.
- В § 2.1 Test Plan упомянут `X-User-Id`. В UC-12 предусмотрен JWT. Для защищённого запроса сервер проверяет токен и действующий сеанс. Номера пользователя в заголовке недостаточно.
- В FR-7.3 и UC-07 разное авторство заключения. У лаборатории и детектива отдельные поля с автором и временем. Изменение вывода детектива сохраняет исходный протокол эксперта.
- В § 5.1.3 инспектор скачивает отчёт с гипотезой. Между утверждением и скачиванием дело закрывается согласно UC-09. Оба состояния проверены. Для незавершённых экспертиз можно прервать формирование либо после предупреждения продолжить с пометкой «Данные ожидаются».
- Первичный показ более 200 узлов остановлен до задания фильтра согласно уточнению в [проверочном листе UC-04 и UC-10](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit?tab=t.fef0o66re0sx). Норматив восстановления из RR-2.1 и теста § 5.1.10 составляет четыре часа. Он строже восьми часов в SAD.

## Условия и ограничения SRS

| Пункт | Результат и границы проверки |
|---|---|
| AS-1 | Испытания используют локальный Docker и отдельную виртуальную машину. Доступность выделенной инфраструктуры этим не подтверждается. |
| AS-2 | **Допущение.** В тестах браузером управляет Selenium. Уровень навыков реальных пользователей не измеряли. |
| AS-3 | При потере связи остаются текст и уже выбранные в открытой вкладке файлы. Отправка требует восстановления связи. |
| AS-4 | Проверяются целостность ссылок и версия графа. Достоверность сведений следственной группы оценивают участники расследования. |
| AS-5 | Без поставщика справочник выключен. Для отказов внешнего API есть отдельные тесты с подменой ответа. |
| CO-1 | Клиент и API в Compose используют HTTPS. Локальный режим Vite для разработки по умолчанию использует HTTP на loopback. У PostgreSQL отдельная внутренняя сеть и собственный протокол. |
| CO-2 | 50 активных пользователей, [§ 5.1.6](test-results.md#516-нагрузка). |
| CO-3 | Лимит на один файл равен 52 428 800 байтам. Браузер и сервер проверяют границу, [`performance.mjs`](../frontend/tests/performance.mjs) проверяет также превышение на один байт. |
| CO-4 | В Chrome, Firefox и Edge сценарии открываются обычной страницей. Плагины пользователю не нужны. |

## Функциональные требования

| Пункт | Реализация и проверка |
|---|---|
| FR-1.1 | Логин приводится к нижнему регистру и уникален в БД. BCrypt, проверка пароля, отзыв сеанса и повторный вход проверены в [`AuthServiceTest`](../backend/src/test/java/ru/casebook/dims/auth/AuthServiceTest.java) и [`AuthenticationTest`](../backend/src/test/java/ru/casebook/dims/AuthenticationTest.java). |
| FR-1.2 | У записи одна роль. К пяти ролям SRS добавлен администратор для UC-15–18. Проверки в [`permissions.mjs`](../frontend/tests/permissions.mjs) включают отсутствие токена. |
| FR-1.3 | Агент получает краткую карточку допущенного дела и собственные поручения. Он не меняет дело или допуски. Свои улики при назначении разрешены по UC-02 и UI-1.1. См. [`FieldCase.tsx`](../frontend/src/cases/FieldCase.tsx), [`CaseAccessTest`](../backend/src/test/java/ru/casebook/dims/CaseAccessTest.java), [`mobile.mjs`](../frontend/tests/mobile.mjs). |
| FR-2.1 | Старт от детектива и от инспектора. Номер формируется из года открытия и идентификатора. Повтор названия не приводит к совпадению номеров, [`CaseAccessTest`](../backend/src/test/java/ru/casebook/dims/CaseAccessTest.java). |
| FR-2.2 | Обязательны название, дата, приоритет, описание и ответственный. Начальный статус назначает сервер. [`CaseRequest`](../backend/src/main/java/ru/casebook/dims/cases/CaseRequest.java) и [`CaseAccessTest`](../backend/src/test/java/ru/casebook/dims/CaseAccessTest.java). |
| FR-2.3 | Новое дело можно взять в работу, закрыть и возобновить. Повтор перехода и возврат к «Новому» запрещены. [`CaseFile`](../backend/src/main/java/ru/casebook/dims/cases/CaseFile.java), [`TaskWorkflowTest`](../backend/src/test/java/ru/casebook/dims/TaskWorkflowTest.java), [`revisions.mjs`](../frontend/tests/revisions.mjs). |
| FR-2.4 | Для каждого пропущенного обязательного поля проверен HTTP 400 и пустой реестр после отказа. Попытка установить статус в обход создания также отклоняется. [`CaseAccessTest`](../backend/src/test/java/ru/casebook/dims/CaseAccessTest.java) и [`interface.mjs`](../frontend/tests/interface.mjs). |
| FR-2.5 | Права, допуск, версия и открытое состояние проверяются при записи. Перезагрузка сохраняет правку, отмена сохраняет прежний текст. [`CaseServiceTest`](../backend/src/test/java/ru/casebook/dims/cases/CaseServiceTest.java), [`interface.mjs`](../frontend/tests/interface.mjs). |
| FR-3.1 | В деле хранятся описание и привязанные файлы. Скачанное фото проверено по SHA-256, текстовые вложения пережили восстановление. [`EvidenceTest`](../backend/src/test/java/ru/casebook/dims/EvidenceTest.java), [`workflow.mjs`](../frontend/tests/workflow.mjs), [`recovery.mjs`](../frontend/tests/recovery.mjs). |
| FR-3.2 | [`Evidence`](../backend/src/main/java/ru/casebook/dims/evidence/Evidence.java) хранит тип, время и автора. В справочнике есть биологическая и химическая улики, показание, предмет, документ и цифровой материал. [`EvidenceServiceTest`](../backend/src/test/java/ru/casebook/dims/evidence/EvidenceServiceTest.java), [`EvidenceTest`](../backend/src/test/java/ru/casebook/dims/EvidenceTest.java). |
| FR-3.3 | Первая версия создаётся с уликой. При правке описания появляется следующая, изменение других полей её не дублирует. [`EvidenceServiceTest`](../backend/src/test/java/ru/casebook/dims/evidence/EvidenceServiceTest.java), [`mobile.mjs`](../frontend/tests/mobile.mjs). |
| FR-3.4 | Пара широты и долготы вводится вручную или через геолокацию. Проверены сохранение и чтение, [`mobile.mjs`](../frontend/tests/mobile.mjs). |
| FR-3.5 | Ограничение для каждого файла задают [`FilePicker`](../frontend/src/ui/fields.tsx), [`FileStorageService`](../backend/src/main/java/ru/casebook/dims/files/FileStorageService.java) и `spring.servlet.multipart.max-file-size`. Максимум проверен тремя загрузками. |
| FR-3.6 | После отклонения слишком большого файла с HTTP 413 число улик не увеличилось, [`performance.mjs`](../frontend/tests/performance.mjs). |
| FR-4.1 | Детектив и ассистент могут назначить поручение агенту либо ассистенту с доступом к делу. Посторонний исполнитель отклоняется, [`TaskWorkflowTest`](../backend/src/test/java/ru/casebook/dims/TaskWorkflowTest.java). |
| FR-4.2 | Заданы название, описание, приоритет, исполнитель и срок. Для каждого поля есть отрицательная проверка и отдельный случай прошедшего срока, [`TaskWorkflowTest`](../backend/src/test/java/ru/casebook/dims/TaskWorkflowTest.java). |
| FR-4.3 | При отсутствии исполнителя ответ 400. Проверяется, что в списке агента не появилось задач. Общая очередь предусмотрена только для лаборатории в UC-03. |
| FR-4.4 | Назначение, начало, сдача, проверка, приёмка, возврат, просрочка, невыполнение и отмена проверяются по переходам в [`TaskWorkflowTest`](../backend/src/test/java/ru/casebook/dims/TaskWorkflowTest.java) и [`TaskServiceTest`](../backend/src/test/java/ru/casebook/dims/task/TaskServiceTest.java). |
| FR-4.5 | При назначении создаётся адресное уведомление. Проверены доставка, список, отметка о прочтении и видимость после отзыва допуска. [`TaskServiceTest`](../backend/src/test/java/ru/casebook/dims/task/TaskServiceTest.java), [`CaseAccessTest`](../backend/src/test/java/ru/casebook/dims/CaseAccessTest.java), [`revisions.mjs`](../frontend/tests/revisions.mjs). |
| FR-4.6 | Запрос привязан к конкретной улике того же дела. Активный дубликат возвращает номер существующего запроса, [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java). |
| FR-4.7 | Заключение, автор, время и файлы сохраняются вместе с изменениями статуса. [`LabRequestServiceTest`](../backend/src/test/java/ru/casebook/dims/lab/LabRequestServiceTest.java) и [`workflow.mjs`](../frontend/tests/workflow.mjs). |
| FR-5.1 | Представление [`graph_nodes`](../backend/src/main/resources/db/migration/V6__investigation_results.sql) объединяет дело, улики, людей, места, опросы, гипотезы, принятые поручения и завершённые исследования. После записи поток SSE передаёт участникам с ролью детектива номер изменившегося дела. Открытый граф обновляется после завершения редактирования. [`GraphTest`](../backend/src/test/java/ru/casebook/dims/GraphTest.java), [`TaskWorkflowTest`](../backend/src/test/java/ru/casebook/dims/TaskWorkflowTest.java), [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java), [`revisions.mjs`](../frontend/tests/revisions.mjs). |
| FR-5.2 | Новую связь можно добавить самостоятельно или как аргумент гипотезы. Связь по совпавшему адресу или координатам предлагается для проверки. Неверный объект и конфликт версий отменяют запись. [`GraphTest`](../backend/src/test/java/ru/casebook/dims/GraphTest.java), [`RelationshipGraphServiceTest`](../backend/src/test/java/ru/casebook/dims/graph/RelationshipGraphServiceTest.java), [`materials.mjs`](../frontend/tests/materials.mjs). |
| FR-5.3 | Выбор узла открывает сведения и связи. [`interface.mjs`](../frontend/tests/interface.mjs) проверяет также управление масштабом. |
| FR-5.4 | Для 200 узлов строится полный граф. При 201 без фильтра показывается предупреждение. Фильтры по типу и тексту ограничивают выборку. [`GraphTest`](../backend/src/test/java/ru/casebook/dims/GraphTest.java) и [`performance.mjs`](../frontend/tests/performance.mjs). |
| FR-6.1 | Форматы HTML и TXT. Варианты представления по разделам и в хронологическом порядке. HTML можно распечатать из браузера. Серверный генератор PDF не требуется при выборе текстового формата. [`ReportTest`](../backend/src/test/java/ru/casebook/dims/ReportTest.java). |
| FR-6.2 | В предварительном и скачанном отчёте сопоставлены реквизиты дела, участники, улики, экспертиза, принятый результат и гипотеза, [`workflow.mjs`](../frontend/tests/workflow.mjs). Изменённый файл отклоняется, [`ReportTest`](../backend/src/test/java/ru/casebook/dims/ReportTest.java). |
| FR-6.3 | До чтения материалов проверяются шесть обязательных реквизитов. В каждом из шести случаев [`ReportBuilderTest`](../backend/src/test/java/ru/casebook/dims/report/ReportBuilderTest.java) подтверждает отказ до сборки документа. |
| FR-7.1 | Запрос без улики этого дела не создаётся. Два одновременных обращения не создают две экспертизы. [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java), [`LabRequestServiceTest`](../backend/src/test/java/ru/casebook/dims/lab/LabRequestServiceTest.java). |
| FR-7.2 | «Создан», «В работе» и «Завершён» синхронизированы с поручением и состоянием улики. Для общей очереди проверен одновременный приём двумя лаборантами. После смены роли или блокировки сотрудника другой допущенный лаборант может принять незавершённую экспертизу с прежним сроком. В закрытом деле состав исполнителей сохраняется до возобновления. [`LabQueueTest`](../backend/src/test/java/ru/casebook/dims/lab/LabQueueTest.java), [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java). |
| FR-7.3 | **Уточнение ролей.** UC-07 отмечает расхождение с SRS. Заключение лаборатории вводит назначенный лаборант. После этого детектив может записать собственное заключение по результатам экспертизы. Лимит каждого текста 100 000 знаков. Проверены запись 10 000 знаков детективом, 100 000 лаборантом, отказ на 100 001, отдельное авторство в отчёте, конфликт изменений и неизменность результата лаборатории. [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java), [`LabRequestServiceTest`](../backend/src/test/java/ru/casebook/dims/lab/LabRequestServiceTest.java), [`workflow.mjs`](../frontend/tests/workflow.mjs). |
| FR-7.4 | Инициатор с действующим допуском узнаёт о приёме и завершении исследования. [`LabRequestServiceTest`](../backend/src/test/java/ru/casebook/dims/lab/LabRequestServiceTest.java) и [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java) проверяют уведомления. |

## Удобство и работа с устройствами

| Пункт | Реализация и проверка |
|---|---|
| UR-1.1 | **Частично.** Добавление улики доступно из карточки без инструкции. Сценарий пройден в браузере. Для оценки понятности нужен самостоятельный тест с новым пользователем. |
| UR-2.1 | Из дела до улики или персоны два действия. Между их карточками три действия через прямую ссылку на дело, нужный раздел и запись. У подтверждённых связей на графе есть ссылки на оба объекта. [`materials.mjs`](../frontend/tests/materials.mjs), [`interface.mjs`](../frontend/tests/interface.mjs). |
| UR-2.2 | Основные операции шести ролей выполняются в браузере. Сценарии [`workflow.mjs`](../frontend/tests/workflow.mjs) и [`permissions.mjs`](../frontend/tests/permissions.mjs) проверяют расследование и управление записями. |
| UR-3.1 | Обязательные поля формы и нативные ошибки проверяются до отправки, [`interface.mjs`](../frontend/tests/interface.mjs). На сервере те же условия проверяют DTO. |
| UR-3.2 | Пустой ввод даёт сообщение браузера, ошибки сервера выводит [`Issue`](../frontend/src/ui/common.tsx) рядом с формой. Проверены также конфликт версий и потеря связи. |
| UR-3.3 | [`useAction`](../frontend/src/hooks.ts) блокирует повторный вызов до завершения операции. [`interface.mjs`](../frontend/tests/interface.mjs) нажимает кнопку дважды и проверяет один запрос и одну карточку в реестре. |
| UR-4.1 | [`Loading`](../frontend/src/ui/common.tsx), состояние занятости кнопки и индикатор загрузки файлов. Проверены появление `progress` в DOM и операции дольше двух секунд. |
| UR-4.2 | После сохранения меняются карточка и статус, для команд показывается подтверждение. После отказа БД ложного успеха нет, [`recovery.mjs`](../frontend/tests/recovery.mjs). |
| UR-5.1 | На экранах мобильного сценария проверены области нажатия не менее 44×44 CSS-пикселей. В карточках дела и улики проверены одинаковая высота и ширина парных кнопок. Для флажков учитывается подпись, для кликабельных строк вся строка. [`mobile.mjs`](../frontend/tests/mobile.mjs), [`casebook.test.mjs`](../frontend/tests/casebook.test.mjs). |
| UR-5.2, ширина | При 360×800 проверяются границы страницы, формы, таблицы и переход в граф, [`casebook.test.mjs`](../frontend/tests/casebook.test.mjs), [`mobile.mjs`](../frontend/tests/mobile.mjs). |
| UR-5.2, режимы | Настольный и мобильный режимы используют общие данные и CSS. Для настольного варианта проверяются 1280×720, 1366×768 и 1920×1080. |
| UR-6.1 | Светлая и тёмная темы переключаются в шапке. [`mobile.mjs`](../frontend/tests/mobile.mjs) проверяет смену темы. |
| UR-7.1 | Из реестра дело создаётся в диалоге. Из открытого дела «Добавить улику» и «Назначить задачу» ведут сразу в нужную форму. До отправки каждого сценария достаточно трёх экранов, [`workflow.mjs`](../frontend/tests/workflow.mjs). |
| UI-1.1 | На ширине 360 px агент создаёт и меняет улику, прикладывает фотографию, получает координаты, начинает и сдаёт поручение. Сверка через API в [`mobile.mjs`](../frontend/tests/mobile.mjs). |
| UI-1.2 | Мобильный переключатель темы доступен без перехода в настройки. |
| UI-1.3 | Мобильный браузерный сценарий начинает с 360 CSS-пикселей и проверяет отсутствие горизонтальной прокрутки страницы. |
| UI-1.4 | При временном разрыве связи сохраняются текст и выбор файла. После восстановления запрос повторяется и в базе появляется одна запись. После полной перезагрузки вкладки файл нужно выбрать заново. |
| UI-2.1 | Реестр дел, таблица улик и граф связаны ссылками. [`interface.mjs`](../frontend/tests/interface.mjs) проходит все три представления. |
| UI-2.2 | На графе проверены масштаб, возврат к полному виду, сведения об узле и перетаскивание, [`interface.mjs`](../frontend/tests/interface.mjs), [`revisions.mjs`](../frontend/tests/revisions.mjs). |
| UI-2.3 | Общие переменные цветов и переключатель в шапке работают с настольным макетом. |
| HI-1.1 | Проверены мышь, клавиатура, ввод и перемещение узлов, [`revisions.mjs`](../frontend/tests/revisions.mjs). |
| HI-1.2 | **Эмуляция.** Используется API геолокации браузера. Chrome передал контрольные координаты 51,51 и −0,12. Реальный спутниковый приёмник и точность позиционирования не измерялись. |

## Надёжность

| Пункт | Результат и границы проверки |
|---|---|
| RR-1.1 | **Нужен месяц наблюдений.** Проверены Actuator, контроль готовности контейнеров и восстановление процесса. Уровень доступности 99% за месяц не измерен. |
| RR-1.2 | **Организационное условие.** Время плановых работ определяет владелец рабочего окружения. Копирование в 02:15 UTC не останавливает приложение. |
| RR-2.1 | Проверено полное восстановление на отдельной локальной БД в пределах четырёх часов. Это более строгая граница SRS по сравнению с восемью часами в SAD. Размер испытательной копии и время указаны в § 5.1.10. |
| RR-2.2 | Снимок PostgreSQL, `pg_dump`, файлы улик, поручений и экспертиз, отчёты и их хеши. Проверены чтение после `pg_restore` и запрет записи поверх заполненной базы. |
| RR-2.3 | Стартовая копия, ежедневный cron и проверка давности по метке готовности. Временный контейнер с тем же заданием и минутным интервалом создал вторую копию без перезапуска. Штатное расписание проверено в [`recovery.mjs`](../frontend/tests/recovery.mjs). |
| RR-3.1 | Проверены сохранность после перезапуска и сверка количества принятых записей с PostgreSQL. Отказавшие операции не дают подтверждения. [`integrity.sql`](../tests/database/integrity.sql), [`recovery.mjs`](../frontend/tests/recovery.mjs), [`run.mjs`](../tests/load/run.mjs). |
| RR-3.2 | Проверка версии и блокировки. Два параллельных редактора одной улики получают один успех и один HTTP 409. Проверены также гонки за экспертизу и устаревшие правки графа. |
| RR-3.3 | При конфликте версий графа или заключения детектива интерфейс сохраняет введённый текст и предлагает сверить его с обновлённой записью. [`revisions.mjs`](../frontend/tests/revisions.mjs), [`workflow.mjs`](../frontend/tests/workflow.mjs). |
| RR-4.1 | При обрыве связи появляется действие для повтора. Восстановление соединения и повтор записи проверены в [`mobile.mjs`](../frontend/tests/mobile.mjs) и [`recovery.mjs`](../frontend/tests/recovery.mjs). |
| RR-4.2 | Отказ, тайм-аут, некорректный формат и слишком большой ответ справочника изолированы от отправки заключения. [`SubstanceCatalogTest`](../backend/src/test/java/ru/casebook/dims/lab/SubstanceCatalogTest.java), [`api.test.ts`](../frontend/src/api.test.ts). Поставщик имитируется. |
| RR-4.3 | Через пять секунд после обрыва проверяется текст «Нестабильность сети, проверьте подключение к интернету» и фактически прошедшее время. [`mobile.mjs`](../frontend/tests/mobile.mjs). |
| RR-5.1 | Аудит входа, выхода, выдачи прав, блокировки сотрудника и смены статуса дела. Физическое удаление исторических записей в UI не предусмотрено. [`AuditServiceTest`](../backend/src/test/java/ru/casebook/dims/audit/AuditServiceTest.java), [`CaseServiceTest`](../backend/src/test/java/ru/casebook/dims/cases/CaseServiceTest.java), [`permissions.mjs`](../frontend/tests/permissions.mjs). |
| RR-5.2 | **Проверена настройка.** У Logback хранение 180 дневных периодов, деление файлов по 20 МБ и отдельный том. Аудит хранится в PostgreSQL. Фактический срок 180 дней требует наблюдения за хранилищем. |
| RR-5.3 | Чтение аудита приложения доступно только администратору. Файлы системного журнала не раздаются как статические ресурсы. Доступ к тому на хосте контролирует оператор Docker. |

## Производительность

Результаты в [протоколе](test-results.md) относятся к локальному окружению. Для времени интерфейса учитывается появление результата на экране. Для JMeter учитывается полный HTTP-запрос.

| Пункт | Что измерено |
|---|---|
| PR-1.1 | Для карточки со 100 уликами взято 20 замеров. Сравнение 95-го процентиля с 10 с, § 5.1.5. |
| PR-1.2 | По десять сохранений дел, улик и задач. Максимум каждой группы сравнивается с 5 с. Дополнительно проверяется каждая регистрация улики при нагрузке. |
| PR-1.3 | Поиск дел в браузере и поиск улик через API. При трёх объёмах БД дополнительно проверен сквозной поиск по всем доступным делам со сверкой числа результатов. Норматив 7 с. [`InvestigationSearchTest`](../backend/src/test/java/ru/casebook/dims/InvestigationSearchTest.java), [`GraphTest`](../backend/src/test/java/ru/casebook/dims/GraphTest.java), [`materials.mjs`](../frontend/tests/materials.mjs), [`tests/load/run.mjs`](../tests/load/run.mjs). |
| PR-2.1 | Десять открытий 200 узлов с 199 связями. Взята граница 200 из SRS и Test Plan, которая выше указанной в SAD § 9. После добавления ещё одного объекта проверен фильтр. |
| PR-2.2 | Во время отправки отображается прогресс и блокируется повтор. После отрисовки большого графа проверен масштаб. Отдельного порога задержки обработки ввода SRS не задаёт. |
| PR-3.1 | 50 активных пользователей минимум десять минут. Проверяются ответы, длительность, пул подключений и сохранение данных. § 5.1.6. |
| PR-3.2 | Одновременная отправка двух версий, проверка конфликтующего ответа и единственного изменения версии в БД. [`run.mjs`](../tests/load/run.mjs), [`LabWorkflowTest`](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java). |
| PR-4.1 | Три передачи по 50 МиБ. Для каждого файла проверяется длительность до 30 с, размер и SHA-256 по данным API. |
| PR-4.2 | Появление элемента `progress` регистрирует наблюдатель DOM, [`interface.mjs`](../frontend/tests/interface.mjs). Изменения передаются через `XMLHttpRequest.upload`. |
| PR-5.1 | При 50–150 пользователях опрашивались CPU процесса, занятая память JVM и пул HikariCP. Влияние нагрузки на задержку и ответы приведено в § 5.1.6–7. |
| PR-5.2 | Браузер завершил серию повторных открытий большой карточки и графа, смену масштаба, фильтрацию и загрузки, [`performance.mjs`](../frontend/tests/performance.mjs). |

## Реализация и среда

| Пункт | Проверка |
|---|---|
| DC-1.1 | Java 17 в [`pom.xml`](../backend/pom.xml). Сборка Maven на JDK 17. В конечном контейнере достаточно JRE 17. |
| DC-1.2 | Spring Boot 3.5.16. Запуск приложения и проверка `actuator/health`. |
| DC-1.3 | PostgreSQL 14 и 16. С чистой схемой выполняются восемь миграций, затем JPA проверяет структуру. |
| DC-2.1 | Spring MVC и сервисы с транзакциями. Доменные объекты, Spring Data JPA и инфраструктура разделены внутри предметных пакетов. См. карту SAD ниже. |
| DC-2.2 | Изменения данных идут через JPA. Параметризованные SQL-запросы репозиториев применены для полнотекстового поиска с GIN, сводных счётчиков и чтения объединённого представления графа. Миграции и тестовые наборы выполняются отдельно. |
| DC-3.1 | Веб-клиент использует HTML, CSS, React, TypeScript, Vite. Компиляция с проверкой типов и запуск в браузерах. |
| DC-3.2 | Зависимости Java определяет Maven. В прикладных каталогах нет архивов JAR в Git. |
| DC-3.3 | Код приложения, миграции, сборка и проверки находятся в Git в ветке `sem-2`. Локальные ключи и результаты сборки исключены. |
| DC-4.1 | **Частично.** Локальная гостевая ОС FreeBSD 14.4-RELEASE amd64 отличается от целевой 14.4-STABLE. Образы Compose предназначены для Linux. Отдельно проверяется нативный запуск JAR, см. § 5.1.11. |
| DC-4.2 | **Не подтверждено на целевом CPU.** Код Java не требует принудительного включения расширений процессора. Виртуальный процессор отличается от Xeon E5-2643. |
| DC-4.3 | **Частично.** Параллельная работа и пул подключений испытаны локально. Профиль общей машины с 16 виртуальными ядрами не воспроизведён. |
| DC-4.4 | **Частично.** В отчёте приведена занятая память JVM в тестах. Это не измерение общей памяти и одновременного потребления процессов на сервере со 127,9 ГБ. |
| DC-4.5 | **Частично.** Приложение не резервирует всю доступную память. Квота пользователя и соседние процессы на целевом сервере не проверялись. |
| DC-5.1 | **Требуется проверка условий распространения.** Версии и обозначения лицензий приведены в [перечне компонентов](../THIRD_PARTY_LICENSES.md). |
| DC-5.2 | **Требуется проверка.** Вид лицензии и способ включения компонента в поставку влияют на применимые условия. Утверждение о юридической совместимости не делается. |
| DC-5.3 | **Расхождение.** Строгий перечень Apache-2.0, MIT, BSD и PostgreSQL не охватывает все транзитивные зависимости предписанного стека. Например, у Hibernate ORM указана LGPL. |
| DC-5.4 | Maven и родительский BOM управляют версиями сервера. Для клиента зафиксированы версии в [`package.json`](../frontend/package.json) и полном [`package-lock.json`](../frontend/package-lock.json). Внешние инструменты испытаний перечислены отдельно. |
| DC-5.5 | Отдельный [THIRD_PARTY_LICENSES.md](../THIRD_PARTY_LICENSES.md) содержит список ключевых библиотек, версии и способ проверки дерева. |

## Обмен данными и клиент

| Пункт | Результат и границы проверки |
|---|---|
| SI-1.1 | Контроллеры в `backend` публикуют REST API под `/api`. Тесты обращаются к нему через MockMvc, браузер и самостоятельный HTTP-клиент. |
| SI-1.2 | Основной формат запросов и ответов JSON. В запросах с вложениями JSON передаётся как часть `multipart/form-data`. При скачивании клиент получает байты файла. |
| SI-1.3 | **Адаптер.** Для лаборатории реализовано чтение внешнего справочника веществ по HTTPS. [Контракт](../ops/README.md#справочник-веществ) выбран локально. Поставщик не указан в SRS. В проверках подменён ответ транспорта, обращений к поставщику не было. |
| CI-1.1 | Локальный TLS-клиент подтвердил доверие к выпущенному сертификату, протокол TLS 1.3 и ответ `UP` от Spring Boot. См. [инструкцию](../ops/README.md). |
| CI-1.2 | Эмуляция отключения сети на клиенте, ручной повтор, повторное подключение и сохранение вложения. [`mobile.mjs`](../frontend/tests/mobile.mjs). |
| CR-1.1 | Клиент загружается из браузера, сборка размещается как набор статических файлов. `frontend/dist` создаётся при сборке. |
| CR-1.2 | Проверены две установленные версии Chrome и две версии Firefox, зафиксированные в § 5.1.11. Также проверен Edge из Test Plan. |
| CR-1.3 | [`api.ts`](../frontend/src/api.ts) обслуживает запросы JSON, отправку вложений и получение файлов. Уведомления дополнительно используют поток SSE. |
| CR-1.4 | Потеря связи, просроченный сеанс, HTTP-ошибки и ошибки поставщика обрабатываются раздельно. [`api.test.ts`](../frontend/src/api.test.ts), [`mobile.mjs`](../frontend/tests/mobile.mjs), [`recovery.mjs`](../frontend/tests/recovery.mjs). |
| CR-1.5 | В браузере проверены нижние границы 1280 и 360 CSS-пикселей. [`interface.mjs`](../frontend/tests/interface.mjs), [`casebook.test.mjs`](../frontend/tests/casebook.test.mjs), [`mobile.mjs`](../frontend/tests/mobile.mjs). |
| CR-1.6 | Пять загрузок с очисткой кеша Chrome. Время измеряется от начала навигации до отрисовки формы входа. Сравнение с 3 с приведено в § 5.1.5. |
| CR-1.7 | [`drafts.ts`](../frontend/src/drafts.ts) разделяет черновики по пользователям и формам. Текст переживает перезагрузку вкладки, при выходе есть выбор. Файлы в памяти вкладки нужно выбрать повторно после её перезагрузки. |
| CR-1.8 | Проверены состояния занятости, ошибки, изменение статуса, индикатор передачи, сообщения и уведомления. Проверки относятся к перечисленным пользовательским потокам. |

## Условия распространения

Сведения ниже отделяют проверяемую конфигурацию проекта от решений правообладателя. Условия распространения и права на исходные материалы в рамках разработки не менялись.

| Пункт | Состояние |
|---|---|
| LC-1 | **Решение владельца.** Проприетарная модель задана SRS. Условия лицензии на поставку должны быть утверждены отдельно. |
| LC-2 | **Решение владельца.** Принадлежность исключительных прав не устанавливается тестами или историей коммитов. |
| LC-3 | **Частично.** Образ приложения собирается с JAR и статической сборкой. Пользователю браузера доступен исполняемый JavaScript. Право использования регулируется условиями поставки. |
| LC-4 | **Решение владельца.** В рамках проверки не выдавались разрешения на копирование, изменение или распространение. |
| LC-5 | **Расхождение.** Строгий перечень SRS не охватывает все компоненты. См. DC-5.3 и [список зависимостей](../THIRD_PARTY_LICENSES.md). |
| LC-6 | **Требуется проверка.** Условия о раскрытии кода зависят от состава поставки и лицензий конкретных артефактов. |
| LC-7 | **Требуется проверка.** Совместимость комплекта с проприетарной моделью распространения не подтверждена. |
| LC-8 | Прикладные зависимости описаны в Maven и npm. Версии инструментов прогонов зафиксированы в протоколе. |

## Карта архитектуры

| Пункт SAD | Где реализован и как проверен |
|---|---|
| §§ 3–4. Ограничения, роли и сценарии | Доступ определяется ролью, допуском к делу, исполнителем и состоянием предметной записи. См. UC-01–18 и матрицу [`permissions.mjs`](../frontend/tests/permissions.mjs). |
| §§ 4.1–4.6. Типы диаграмм | Документ описывает регистрацию улики, состояния поручения, назначение экспертизы и связи гипотезы. В [сквозном сценарии](../frontend/tests/workflow.mjs) эти действия проверяются на одном деле с передачей результата между ролями. |
| §§ 5.1–5.3. Слои и интерфейсы | Пример регистрации улики проходит через [форму](../frontend/src/evidence/Editor.tsx), [контроллер](../backend/src/main/java/ru/casebook/dims/evidence/EvidenceController.java) и [сервис](../backend/src/main/java/ru/casebook/dims/evidence/EvidenceService.java). [Модель](../backend/src/main/java/ru/casebook/dims/evidence/Evidence.java) сохраняется через [JPA](../backend/src/main/java/ru/casebook/dims/evidence/EvidenceRepository.java). Копирование и проверка файлов находятся в [FileStorageService](../backend/src/main/java/ru/casebook/dims/files/FileStorageService.java). |
| §§ 5.4–5.5. Пакеты и классы | [Пакеты по предметным областям](../backend/src/main/java/ru/casebook/dims) содержат контроллеры, сервисы, модели и репозитории. Общие операции вынесены в `api`, `domain`, `files`, `audit` и `notification`. |
| §§ 5.6–5.9. Согласованность операций | Создание улики, поручения, экспертизы, связей и гипотезы проходит в транзакциях. Документы расходятся по задаче лаборатории. Применены § 6.3 и UC-03, UC-07. Создаётся одно связанное поручение, которое не попадает в очередь обычных задач. В § 5.8 указано обратное. |
| §§ 6.1–6.2. Сроки | [`TaskService.checkDeadlines`](../backend/src/main/java/ru/casebook/dims/task/TaskService.java) выполняется по расписанию. Проверяются просрочка, уведомления, сдача после срока и необходимость объяснить невыполнение, [`TaskServiceTest`](../backend/src/test/java/ru/casebook/dims/task/TaskServiceTest.java), [`TaskWorkflowTest`](../backend/src/test/java/ru/casebook/dims/TaskWorkflowTest.java). |
| §§ 6.3–6.4. Экспертиза и уведомления | Запись уведомления участвует в транзакции. Поток SSE сигнализирует о новых данных после фиксации. Проверяются задания, очередь лаборатории, готовность заключения, утверждение отчёта, отзыв допуска и завершение сеанса. |
| § 6.5. Копирование | [Скрипты](../ops/backup) используют снимок БД и архив связанных файлов без остановки записи. См. § 5.1.10. |
| §§ 6.6–6.7. Контроль срока экспертизы | [LabWorkflowTest](../backend/src/test/java/ru/casebook/dims/LabWorkflowTest.java) проверяет уведомление очереди, принятие запроса и вывод после срока. Проверены назначение одному лаборанту при конкуренции, статусы улики, экспертизы и поручения, уведомление автора. |
| §§ 7.1, 7.5. Узлы | [Compose](../compose.yaml) объединяет клиент и API на HTTPS, выделяет отдельную сеть PostgreSQL и тома. Нативный JAR и та же статика проверены на локальной FreeBSD. Удалённые узлы не использовались. |
| § 7.2. Каталоги | [Расположение файлов](../ops/README.md#каталоги-из-sad) сверено внутри контейнеров. Исполняемый JAR, клиент и конфигурация доступны для чтения. Тома загрузок, отчётов и журналов допускают запись процессом приложения. |
| §§ 7.3–7.4. Обмен данными | [Проверка HTTPS](../tests/transport.mjs), подключение к внутреннему адресу `db:5432`, чтение файлов и восстановление копии. Наружу открыт только порт HTTPS на петлевом интерфейсе. |
| §§ 8.1–8.3. Модули сервера | `auth`, `cases`, `evidence`, `task`, `lab`, `graph`, `report`, `files` соответствуют восьми модулям. `materials` хранит участников, места и опросы. Жизненный цикл проверяют модульные и интеграционные тесты. |
| § 8.4. Клиент | [Разделы React](../frontend/src) соответствуют делам, уликам, заданиям, лаборатории, графу, отчётам и учётной записи. Управление сотрудниками и аудит вынесены в `admin`. |
| §§ 8.5–8.11. Хранение и операции | [Миграции](../backend/src/main/resources/db/migration) создают основные и вспомогательные таблицы. Персона расследования отделена от сотрудника, история описания от версии блокировки и от аудита. Файлы хранятся вне БД, в ней записаны путь и метаданные. Проверки в [`integrity.sql`](../tests/database/integrity.sql), [`EvidenceTest`](../backend/src/test/java/ru/casebook/dims/EvidenceTest.java), [`recovery.mjs`](../frontend/tests/recovery.mjs). |
| § 9. Размер и производительность | Проверены DTO-проекции, полнотекстовый поиск, время записи и загрузки файлов. Для графа взят предел 200 узлов из PR-2.1 и § 5.1.5 Test Plan. В § 9 SAD указан меньший граф из 100 узлов. [Измерения](test-results.md#515-время-отклика) и [нагрузка](test-results.md#516-нагрузка). |
| § 10. Качество | Транзакции, [версия записи](../backend/src/main/java/ru/casebook/dims/domain/Versioned.java), BCrypt, Spring Security, Actuator, ротация журналов и ежедневные копии. Проверены конфликты правок, работа на ширине от 360 px и восстановление по RR-2.1. Сроки наблюдения приведены в RR-1.1 и RR-5.2. |

## Границы проверки

В [Risk List](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit?tab=t.9dnzknlm0s0n) план выделяет пять рисков, которые можно воспроизвести на испытательном окружении. Для R-10 проверен общий сценарий расследования, для R-12 транзакции и восстановление, для R-13 обмен данными в браузере и через REST, для R-14 покрытие методов и шагов плана, для R-16 отказ внешней зависимости. Пользовательская приёмка, доступность за месяц и лицензионное решение остаются самостоятельными проверками.

Раздел SDP о конфигурации запуска покрыт [инструкцией по Docker](../ops/README.md) и [раздельным запуском](../README.md#раздельный-запуск-для-разработки). Презентационные материалы, бюджет, персональные назначения исполнителей и публикация на сервере в объём реализации ПО не включены.
