# VoiceCaptions

Клиентский мод для Minecraft, который добавляет русские субтитры к голосовому чату и обновляет интерфейс Simple Voice Chat.

## Требования

- Minecraft Java Edition **26.2** и Java **25**.
- Fabric Loader **0.19.3+**.
- Fabric API **0.157.0+** для Minecraft 26.2.
- Fabric Language Kotlin **1.13.6+**.

На клиенте `VoiceCaptions` устанавливается вместо Simple Voice Chat. Для голосового чата на сервере нужен Simple Voice Chat. При первом включении субтитров мод скачает модель распознавания, после чего обработка речи работает локально.

## Сборка

Запусти `./gradlew build` (в Windows `./gradlew.bat build`). Gradle скачает Simple Voice Chat Fabric **2.6.22+26.2**. Готовый JAR появится в `build/libs/`.

## Лицензия

Оригинальный код VoiceCaptions доступен по [MIT](LICENSE). Simple Voice Chat, шрифты и другие сторонние компоненты распространяются на условиях своих лицензий. [Лицензия Simple Voice Chat](https://github.com/henkelmax/simple-voice-chat/blob/26.2/license)

SF Pro Text Regular и SF Pro Display Bold принадлежат Apple. [Условия лицензии SF Pro](https://developer.apple.com/fonts/)
