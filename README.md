# Orion — голосовой помощник для Android

Полностековый проект: веб-панель и REST API на Next.js/PostgreSQL плюс нативное Android-приложение на Kotlin/Jetpack Compose. Автономный Android-режим хранит команды и память в SQLite на телефоне; внешний сервер для него не обязателен.

## Android v2.5

В исходниках находится нативное приложение `android/`:

- пакет: `app.orion.assistant`;
- приложение отображается как **Орион**;
- Android 8.0+ (API 26), JDK 17, SDK Platform 35;
- Compose UI, SQLite, локальный REST API `127.0.0.1:8765`;
- голосовое выполнение действий: открыть приложение, звонок, SMS composer, будильник/таймер, фонарик, громкость, поиск;
- в **Команды → Изменить** можно назначить конкретное установленное приложение для команды;
- в **Настройки → Избранные приложения** можно настроить фразы-алиасы, например «Открой карты» → выбранный навигатор, «Включи музыку» → Spotify или Яндекс Музыка;
- «Выполнять без кнопки» — выполняет распознанную фразу после заданной паузы;
- «Фоновое пробуждение» — foreground microphone service: «Эй, Орион», затем команда; в уведомлении всегда есть действие остановки.

### Важное про wake word

Фоновое прослушивание включается пользователем из открытых Настроек, требует микрофон и уведомления и оставляет постоянный системный индикатор. Сервис удерживает CPU wake lock, поэтому расходует заряд. Он запускается заново после перезагрузки вручную; Force stop и OEM-энергосбережение также могут его остановить. Для распознавания используется Android `SpeechRecognizer` короткими сессиями с предпочтением offline; фактическая поддержка offline и обработка речи зависят от установленного на телефоне speech provider. Это не DSP hotword-чип. Android может ограничить открытие чужого UI из фонового процесса; прямые звонки выполняются через Telecom, а системные/сторонние экраны могут быть ограничены ОС.

### Сборка и подпись Android APK

```bash
cd android
./gradlew :app:assembleRelease
```

Результат сборки без подписи: `android/app/build/outputs/apk/release/app-release-unsigned.apk`.
Для подписи собственного release APK задайте переменные окружения и выполните:

```bash
export ORION_KEYSTORE=/secure/path/orion-release.jks
export ORION_KEY_ALIAS=orion
export ORION_KEYSTORE_PASSWORD='(из менеджера секретов)'
export ORION_KEY_PASSWORD='(из менеджера секретов)'
./sign-release.sh
```

Готовые APK/ZIP v2.5.0 лежат в `downloads/`; веб-страница скачивания забирает бинарные чанки через `/api/v1/pkg`.

> Keystore, `.env`, пароли и другие секреты не включать в Git. `.gitignore` исключает `.private/`, keystore-файлы, локальные настройки и Gradle build output.

## Веб-приложение

### Страницы

| Маршрут | Назначение |
| --- | --- |
| `/` | Лендинг Orion |
| `/auth` | Регистрация и вход |
| `/dashboard` | Обзор данных и APK |
| `/commands` | CRUD команд, поиск и включение |
| `/commands/new` | Создание команды |
| `/commands/[id]/edit` | Редактирование команды |
| `/memory` | CRUD памяти |
| `/playground` | Голосовая консоль |
| `/android` | Android APK, исходники и инструкция |
| `/api` | REST API и API-key management |

### Стек

- Next.js App Router, TypeScript, React, Tailwind CSS
- PostgreSQL и Drizzle ORM
- bcryptjs для паролей, httpOnly-cookie для веб-сессий

### REST API

Внешний API использует `Authorization: Bearer orion_…`:

- `POST /api/v1/respond` — обработать фразу;
- `GET /api/v1/commands` — команды (`?all=1` для всех);
- `POST /api/v1/commands` — создать команду;
- `PATCH` / `DELETE /api/v1/commands/{id}`;
- `GET` / `POST` / `DELETE /api/v1/memory`;
- `PATCH` / `DELETE /api/v1/memory/{id}`;
- `GET /api/v1/health`.

Android-приложение также предоставляет локальный API на `127.0.0.1:8765` и Intent `app.orion.assistant.ACTION_RESPOND` для других приложений на том же устройстве.

### Локальная разработка веб-части

```bash
cp .env.example .env
npx drizzle-kit push
npm run dev
```

Для запуска нужен локальный PostgreSQL и настроенный `DATABASE_URL`. Не добавляйте `.env` в Git.
