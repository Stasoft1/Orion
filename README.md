# Орион — голосовой помощник для Android с открытым API

Полностековое приложение: веб-панель управления голосовым помощником, база памяти,
голосовая консоль, публичный REST API и нативное Android-приложение на Kotlin +
Jetpack Compose.

## Android-приложение (3.3.0 «Орион»)

- Страница загрузки: `/android`; APK `orion-android-3.0.0.apk`, исходники и ZIP рядом.
- Пакет `app.orion.mobile`, название «Орион», Android 8.0+ (API 26). 47 unit-теста.
- Ставится **отдельным** приложением: прежние сборки «Голос»/«Голос Авто» не обновляются,
  их данные остаются в них, автоматического переноса нет.
- Автономный режим: SQLite и выполнение команд на телефоне, сервер не нужен.
- Фоновый отклик «эй, Орион»: foreground-служба `WakeWordService` (тип `microphone`) +
  `WakeWordDetector`; команда выполняется без нажатий. Включается переключателем;
  голосовые подтверждения выключены по умолчанию, чтобы не создавать звуковых циклов.
  Анти-эхо, pacing перезапусков и предохранитель — `WakeWordPacing`; служба уступает
  микрофон экрану приложения.
- Привязка приложений: вкладка «Приложения» задаёт, каким приложением выполнять
  частые команды (музыка, карты, заметки, напоминания/календарь, погода, браузер,
  сообщения), а кнопка «Привязать приложение» в списке команд переопределяет
  поведение конкретной команды — «открой карты» запускает выбранный навигатор.
  Привязки хранятся локально; команды с привязкой имеют приоритет над слотами.
- Кнопочный режим «Выполнять после паузы» (1 / 1,5 / 2 / 3 с, отсчёт, «Отмена») сохранён.
- Активация — сопоставление текста системного распознавателя, а не on-device hotword:
  нужен интернет, возможны ошибки; микрофон службы активен постоянно, Android показывает
  индикатор; на Android 14+ микрофон может приостанавливаться, когда приложение убрано.
- 24 unit-теста (детектор активации и логика паузы): `./gradlew :app:testDebugUnitTest`.
- Подпись релиза — переменные окружения `ORION_KEYSTORE_*` (или прежние `GOLOS_*`);
  упаковка: `python3 scripts/package-android.py`.

## Структура репозитория

```
android/                 Нативное приложение (Kotlin + Jetpack Compose), Gradle wrapper
src/                     Веб-панель: Next.js App Router, Drizzle, Tailwind
src/db/schema.ts         Таблицы PostgreSQL: users, sessions, api_keys, commands, memories
scripts/package-android.py  Упаковка APK, ZIP и JSON-частей загрузки
scripts/publish-to-github.sh  Публикация репозитория в GitHub по токену
downloads/, public/pkg/  Сгенерированные артефакты (в git не входят)
private/                 Ключи подписи (в git не входят)
```

## Сборка и запуск

Веб-панель:

```bash
npm install
cp .env.example .env      # укажите свой DATABASE_URL
npx drizzle-kit push      # создать таблицы
npm run build && npm start
```

Android:

```bash
cd android
./gradlew :app:testDebugUnitTest     # 32 unit-теста
./gradlew :app:assembleRelease       # APK в app/build/outputs/apk/release/
python3 scripts/package-android.py   # APK + ZIP + JSON-части в downloads/ и public/pkg/
```

Для подписи release задайте `ORION_KEYSTORE_FILE`, `ORION_KEYSTORE_PASSWORD`,
`ORION_KEY_ALIAS`, `ORION_KEY_PASSWORD` (поддерживаются прежние имена `GOLOS_*`).
Ключи не храните в репозитории: `private/`, `*.jks` и `.env` уже в `.gitignore`.

## Секреты

В репозитории нет ключей подписи и паролей. `.env` с `DATABASE_URL` исключён,
вместо него добавлен `.env.example`. Проверить индекс перед коммитом:

```bash
git grep -nE 'postgres://[^ ]*:[^ ]*@|KEYSTORE_PASSWORD=|PRIVATE KEY' -- .
```

## Лицензия

MIT — см. [LICENSE](LICENSE).

Мобильный вход `POST /api/v1/android/session` принимает `mode`, `name` (для регистрации),
`email` и `password`, а после проверки возвращает пользователя и его API-ключ.

## Стек

- **Next.js 16** (App Router, Turbopack, server actions)
- **PostgreSQL + Drizzle ORM**
- **Tailwind CSS 4**
- **bcryptjs** для хеширования паролей, httpOnly-cookie для сессий

## Страницы

| Маршрут | Назначение |
| --- | --- |
| `/` | Лендинг продукта |
| `/auth` | Вход и регистрация |
| `/dashboard` | Обзор: статистика, последние команды, API-ключ |
| `/commands` | Список команд с поиском и фильтрами |
| `/commands/new` | Создание команды |
| `/commands/[id]/edit` | Редактирование команды |
| `/memory` | CRUD записей памяти ассистента |
| `/playground` | Голосовая консоль (микрофон + озвучивание) |
| `/api` | Документация API и управление ключами |

## Открытый API

Все методы, кроме `/health`, требуют заголовка `Authorization: Bearer golos_…`.
CORS открыт для браузерных приложений.

| Метод | Путь | Описание |
| --- | --- | --- |
| `POST` | `/api/v1/respond` | Распознать фразу и получить ответ помощника |
| `GET` | `/api/v1/commands` | Активные команды (`?all=1` — все) |
| `GET` | `/api/v1/memory` | Прочитать базу памяти |
| `POST` | `/api/v1/memory` | Сохранить запись (`{"key","value","note"}`) |
| `DELETE` | `/api/v1/memory?id=…` | Удалить запись памяти |
| `GET` | `/api/v1/health` | Статус сервиса |

Пример запроса:

```bash
curl -X POST https://ваш-домен/api/v1/respond \
  -H "Authorization: Bearer golos_..." \
  -H "Content-Type: application/json" \
  -d '{"text": "какая погода"}'
```

Ответ:

```json
{
  "ok": true,
  "response": "Сейчас +18°, лёгкая облачность…",
  "matchedCommand": { "name": "Погода", "confidence": 96 },
  "memory": null,
  "suggestions": ["напомни", "погода"]
}
```

Kotlin / OkHttp:

```kotlin
val body = RequestBody.create(
    "application/json; charset=utf-8",
    """{"text": "какая погода"}"""
)
val request = Request.Builder()
    .url("$BASE_URL/api/v1/respond")
    .header("Authorization", "Bearer golos_...")
    .post(body)
    .build()
```

## Локальный запуск

```bash
cp .env.example .env   # DATABASE_URL=postgresql://postgres:postgres@127.0.0.1:5432/app_db
npx drizzle-kit push   # применить схему
npm run dev            # http://localhost:3000
```

При регистрации аккаунта автоматически создаются команды, записи памяти и API-ключ.
