# Многопоточный агрегатор данных из REST API

Курсовая работа по объектно-ориентированному программированию на Java.

| Этап | Ветка | Как работает |
| --- | --- | --- |
| 1. Консольное приложение | `master` | Один запуск опрашивает выбранные API по очереди, сохраняет результаты или читает существующий файл |
| 2. Параллельный опрос | `stage2` | Spring Boot принимает команды через REST и повторяет запросы к источникам по расписанию |

Для обоих этапов нужны **JDK 21** и **Maven**. Примеры рассчитаны на Bash в WSL. Команды выполняются из каталога проекта, в котором находится `pom.xml`. Для ручной проверки REST во втором этапе используется `curl`.

## Источники данных и query-параметры

| Имя в программе | Источник | Какие данные собираем |
| --- | --- | --- |
| `earthquake` | USGS Earthquake Catalog, `GET /fdsnws/event/1/query` | Землетрясения, магнитуда, время события и координаты |
| `spaceflight` | Spaceflight News API, `GET /v4/articles/` | Новости о космосе, заголовки, ссылки, даты публикации и авторы |
| `remotive` | Remotive Public API, `GET /api/remote-jobs` | Удалённые вакансии, компании, категории и теги |

Записи приводятся к общей модели `CommonModel`. В поле `source` хранится имя API, в `category` — тип записи, в `timestamp` — момент её получения в миллисекундах Unix, в `data` — поля конкретного источника. Например, магнитуда землетрясения лежит в `data.magnitude`, а время самого события — в `data.event_time`.

### USGS `earthquake`

| Параметр | Что задаёт | Пример |
| --- | --- | --- |
| `limit` | Максимальное число событий в ответе | `limit=5` |
| `minmagnitude`, `maxmagnitude` | Границы магнитуды | `minmagnitude=4.5` |
| `starttime`, `endtime` | Интервал поиска событий в ISO 8601 | `starttime=2024-04-01&endtime=2024-04-15` |
| `latitude`, `longitude`, `maxradiuskm` | Поиск в радиусе от точки. Эти три параметра задаются вместе | `latitude=37.77&longitude=-122.42&maxradiuskm=150` |
| `orderby` | Сортировку по времени или магнитуде | `orderby=magnitude` |
| `format` | Формат HTTP-ответа USGS. Адаптер ожидает GeoJSON | `format=geojson` |

Программа сама добавляет `format=geojson`. Локальный файл выбирается отдельно через `--format` на первом этапе и поле `format` в REST-запросе на втором. [Полный список параметров USGS](https://earthquake.usgs.gov/fdsnws/event/1/#parameters)

### Spaceflight News `spaceflight`

| Параметр | Что задаёт | Пример |
| --- | --- | --- |
| `limit` | Число статей на странице | `limit=3` |
| `offset` | Сколько статей пропустить | `offset=3` |
| `search` | Поисковую строку | `search=nasa` |
| `title_contains` | Фрагмент заголовка | `title_contains=NASA` |
| `news_site` | Название издания | `news_site=SpaceNews` |
| `ordering` | Поле и направление сортировки | `ordering=-published_at` |
| `published_at_lte` | Верхнюю границу даты публикации | `published_at_lte=2024-04-15` |

Один опрос обрабатывает одну страницу ответа. Чтобы запросить другую страницу, передай `offset`. [Документация Spaceflight News API](https://api.spaceflightnewsapi.net/v4/docs/), [примеры фильтров и пагинации](https://github.com/TheSpaceDevs/Tutorials/blob/main/faqs/faq_SNAPI.md#api), [описание источников новостей](https://thespacedevs.com/snapi)

### Remotive `remotive`

| Параметр | Что задаёт | Пример |
| --- | --- | --- |
| `limit` | Запрашиваемое ограничение числа вакансий | `limit=5` |
| `category` | Категорию вакансий | `category=software-dev` |
| `company_name` | Полное или частичное имя компании | `company_name=remotive` |
| `search` | Поиск по заголовкам и описаниям вакансий | `search=java` |

Частые запросы могут блокироваться. Для демонстрации с коротким интервалом выбирай USGS и Spaceflight News. [Документация и лимиты Remotive](https://github.com/remotive-com/remote-jobs-api), [список категорий](https://remotive.com/api/remote-jobs/categories)

## Этап 1. Консольное приложение

### Сборка

```bash
git switch master
mvn clean package
jar=target/multithreadedAgregator-1.0-SNAPSHOT.jar
```

### Аргументы командной строки

| Аргумент | Что делает |
| --- | --- |
| `--apis earthquake,spaceflight,remotive` | Выбирает источники через запятую. Для сбора нужен хотя бы один источник |
| `--format json\|csv` | Выбирает локальный формат. По умолчанию `json` |
| `--mode create\|append` | Заменяет файл результатом текущего запуска или добавляет записи. По умолчанию `create` |
| `--params "limit=3&search=nasa"` | Передаёт query-параметры внешним API. Кавычки позволяют Bash передать выражение с `&` одним аргументом |
| `--read` | Читает существующий файл выбранного формата |
| `--source spaceflight` | При чтении оставляет записи одного источника |

На первом этапе весь набор из `--params` попадает в запрос к **каждому** выбранному API и переопределяет совпадающие параметры по умолчанию. Например, `limit=2` подходит и для USGS, и для Spaceflight News. Для разных фильтров нужны отдельные запуски с `create` и последующим `append`.

Изначально программа запрашивает `limit=5` у каждого источника. Для USGS дополнительно задано `minmagnitude=2.5`, для Spaceflight News — `search=spacex`.

### Примеры запуска

**Собрать все три источника в JSON и прочитать результат.**

```bash
java -jar "$jar" --apis earthquake,spaceflight,remotive --format json --mode create
java -jar "$jar" --read --format json
```

**Записать в CSV до трёх землетрясений с магнитудой от 4,5.**

```bash
java -jar "$jar" --apis earthquake --format csv --mode create \
  --params "minmagnitude=4.5&limit=3&orderby=magnitude"
java -jar "$jar" --read --format csv --source earthquake
```

**Собрать статьи с NASA в заголовке и добавить в тот же JSON вакансии Java.**

```bash
java -jar "$jar" --apis spaceflight --format json --mode create \
  --params "search=nasa&title_contains=NASA&limit=3"
java -jar "$jar" --apis remotive --format json --mode append \
  --params "category=software-dev&search=java&limit=5"
java -jar "$jar" --read --format json --source remotive
```

**Применить общее ограничение к двум источникам.**

```bash
java -jar "$jar" --apis earthquake,spaceflight --format json --mode create --params "limit=2"
```

Файлы `results.json` и `results.csv` создаются в текущем каталоге. Если в режиме `create` все выбранные API завершились ошибкой, предыдущий файл сохраняется. Если запрос прошёл успешно и подходящих записей нет, результат будет пустым.

## Этап 2. Параллельный опрос через REST

### Сборка и запуск сервера

В первом терминале собери проект и запусти сервер.

```bash
git switch stage2
mvn clean verify
java -jar target/multithreadedAgregator-1.0-SNAPSHOT.jar
```

Дождись сообщения `Started Main`. Сервер слушает порт `8080` и ждёт команды запуска опроса. Во втором терминале в корне проекта задай адрес и проверь состояние.

```bash
base=http://localhost:8080
curl -sS "$base/polling/status"
```

Если порт занят, при запуске JAR можно передать `--server.port=8081` и использовать `base=http://localhost:8081`.

### Команды и настройки

| Метод и путь | Действие |
| --- | --- |
| `POST /polling/start` | Запускает опрос с настройками из YAML или тела запроса |
| `GET /polling/status` | Показывает состояние, активные API, `n`, `t`, формат и режим |
| `GET /data` | Читает сохранённые результаты. `?source=earthquake` оставляет записи USGS |
| `POST /polling/stop` | Отменяет ожидающие задачи и ждёт запись результатов уже начатых опросов |

Все поля тела `start` необязательны. Значения из `src/main/resources/application.yml` в ветке `stage2` применяются к пропущенным полям.

| Поле | Как работает | По умолчанию |
| --- | --- | --- |
| `n` | Максимум одновременно выполняемых задач | `3` |
| `t` | Пауза в секундах после завершения задачи перед её повтором | `120` |
| `format` | Формат файла `json` или `csv` | `json` |
| `mode` | `create` или `append` | `append` |
| `sources` | Список выбранных API | Все три |
| `params` | Карта вида «имя API → список наборов query-параметров» | По два набора на API из YAML |

Одна задача соответствует одному API и одному набору параметров. Если для API указан список в `params`, он целиком заменяет список этого API из YAML. Каждый набор отправляется только своему источнику. Значения query-параметров в JSON удобно передавать строками.

### Вариант 1. Запуск всех источников с настройками YAML

```bash
curl -sS -X POST "$base/polling/start"
curl -sS "$base/polling/status"
```

Ожидается `RUNNING`. Будет шесть задач, по две на каждый API, и до трёх одновременных запросов. Дождись записей `[END] … OK` в журнале. Затем прочитай данные и останови опрос.

```bash
curl -sS "$base/data?source=earthquake"
curl -sS -X POST "$base/polling/stop"
curl -sS "$base/data"
```

### Вариант 2. Короткий интервал и новый JSON

```bash
curl -sS -X POST "$base/polling/start" \
  -H 'Content-Type: application/json' \
  -d '{
    "n": 2,
    "t": 10,
    "format": "json",
    "mode": "create",
    "sources": ["earthquake", "spaceflight"]
  }'
```

В этом варианте четыре задачи используют два потока. Дождись второго запуска одной задачи и найди в `logs/polling.log` повтор одного сочетания «имя API + параметры». Между его `[END]` и следующим `[START]` должно пройти не меньше 10 секунд. Режим `create` заменяет прежний файл при первом успешном сохранении. Следующие результаты дописываются.

```bash
tail -n 20 logs/polling.log
curl -sS -X POST "$base/polling/stop"
```

### Вариант 3. Собственные фильтры и запись в CSV

```bash
curl -sS -X POST "$base/polling/start" \
  -H 'Content-Type: application/json' \
  -d '{
    "n": 1,
    "t": 30,
    "format": "csv",
    "mode": "append",
    "sources": ["earthquake", "spaceflight"],
    "params": {
      "earthquake": [{"limit": "2", "minmagnitude": "4.5"}],
      "spaceflight": [
        {"limit": "2", "search": "nasa"},
        {"limit": "2", "search": "spacex"}
      ]
    }
  }'
```

Три задачи выполняются по одной. USGS получает фильтр по магнитуде, Spaceflight News — два поисковых запроса. Дождись успешного `[END]` в журнале перед остановкой. После записи новые строки появятся в `output/results.csv`. После остановки `/data` читает этот файл и возвращает его записи как JSON.

```bash
curl -sS -X POST "$base/polling/stop"
head -n 5 output/results.csv
curl -sS "$base/data?source=spaceflight"
```

### Файлы и проверка

| Путь | Что в нём |
| --- | --- |
| `output/results.json` | Записи при выборе JSON |
| `output/results.csv` | Записи при выборе CSV |
| `logs/polling.log` | Пары `[START]` и `[END]` с временем, API, параметрами и исходом `OK`, `ERROR` или `TIMEOUT` |
| `target/site/jacoco/index.html` | Отчёт покрытия после сборки |

REST-контроллеры передают команды в `PollingService`. `PollingScheduler` планирует вызовы `AggregatorService.pollOnce()`. Адаптеры выполняют HTTP-запросы и приводят ответы к `CommonModel`. `ResultsService` защищает чтение и запись общей блокировкой и сохраняет каждый пакет через временный файл.

Полный прогон `mvn clean verify` запускает тесты и проверяет порог JaCoCo в 70% по строкам. Тесты подменяют внешний HTTP через Mockito и проверяют REST через MockMvc. Для ручной проверки ошибок отправь `start` ещё раз во время опроса и проверь код `409`. После `stop` отправь запрос с `n=0` и проверь код `400`.

```bash
# При активном опросе
curl -i -sS -X POST "$base/polling/start"
curl -sS -X POST "$base/polling/stop"

# После остановки
curl -i -sS -X POST "$base/polling/start" \
  -H 'Content-Type: application/json' \
  -d '{"n":0}'
```

Когда проверка закончена, останови сам сервер через **Ctrl+C** в первом терминале. Spring дождётся завершения активных задач.
