# Зависимости Casebook Holmes

Версии сервера задаёт [родительский POM Spring Boot](backend/pom.xml). Для клиента прямые зависимости указаны в [package.json](frontend/package.json), полное дерево зафиксировано в [package-lock.json](frontend/package-lock.json). В таблицах приведены лицензии из метаданных пакетов.

## Сервер

| Компонент | Версия | Лицензия |
|---|---|---|
| Spring Boot, Actuator | 3.5.16 | Apache-2.0 |
| Spring Framework | 6.2.19 | Apache-2.0 |
| Spring Security, OAuth2 Resource Server | 6.5.11 | Apache-2.0 |
| Nimbus JOSE + JWT | 9.37.4 | Apache-2.0 |
| Spring Data JPA | 3.5.13 | Apache-2.0 |
| Jakarta Persistence API | 3.1.0 | EPL-2.0 / EDL-1.0 |
| Hibernate ORM | 6.6.53.Final | LGPL-2.1-or-later |
| Hibernate Validator | 8.0.3.Final | Apache-2.0 |
| HikariCP | 6.3.3 | Apache-2.0 |
| PostgreSQL JDBC Driver | 42.7.11 | BSD-2-Clause |
| Flyway Core, Flyway PostgreSQL | 11.7.2 | Apache-2.0 |
| Jackson Databind | 2.21.4 | Apache-2.0 |
| Apache Tomcat Embedded | 10.1.55 | Apache-2.0 |
| Micrometer | 1.15.12 | Apache-2.0 |
| SLF4J | 2.0.18 | MIT |
| Logback | 1.5.34 | EPL-2.0 / LGPL-2.1-only |

## Клиент

| Компонент | Версия | Лицензия |
|---|---|---|
| React, React DOM | 19.3.1 | MIT |
| @use-gesture/react | 10.3.1 | MIT |
| @use-gesture/core | 10.3.1 | MIT |
| scheduler | 0.28.0 | MIT |

## Сборка и тестирование

| Компонент | Версия | Лицензия |
|---|---|---|
| Spring Boot Test | 3.5.16 | Apache-2.0 |
| JUnit Jupiter | 5.12.2 | EPL-2.0 |
| AssertJ Core | 3.27.7 | Apache-2.0 |
| Mockito | 5.17.0 | MIT |
| H2 | 2.3.232 | MPL-2.0 / EPL-1.0 |
| Vite | 8.4.5 | MIT |
| @vitejs/plugin-react | 6.4.0 | MIT |
| Lightning CSS | 1.33.0 | MPL-2.0 |
| TypeScript | 7.1.2 | Apache-2.0 |
| @types/node | 26.6.12 | MIT |
| @types/react | 19.3.4 | MIT |
| @types/react-dom | 19.3.0 | MIT |
| Vitest | 5.1.2 | MIT |
| Selenium WebDriver | 4.55.0 | Apache-2.0 |
| source-map-js | 1.3.0 | BSD-3-Clause |
| JaCoCo | 0.8.14 | EPL-2.0 |
| Apache JMeter | 5.6.3 | Apache-2.0 |
| Newman | 6.2.3 | Apache-2.0 |

## Проверка при обновлении

В каталоге `backend` выполните `mvn dependency:tree`, в `frontend` после установки пакетов выполните `npm ls --all`. Для проверки состава клиента без инструментов разработки используйте `npm ls --omit=dev`.

Перечень DC-5.3 и LC-5 в [SRS](https://docs.google.com/document/d/1RRH4OU3H435SYjQ9ndi-mw25HqT4zTX6WE0rlcO9q7g/edit) ограничен лицензиями Apache-2.0, MIT, BSD и PostgreSQL. В дереве Spring Boot есть компоненты с другими лицензиями, в том числе Hibernate ORM, Jakarta API и Logback. Отдельной проверки требуют также инструменты сборки и тестирования, в том числе JUnit, H2 и Lightning CSS. Перед распространением нужно согласовать эти расхождения с владельцем требований.
