# Morse Chat

App Android con interfaz de chat (burbujas estilo WhatsApp). Lo que escribes se
envía como destellos de la linterna en clave Morse.

## Obtener el APK sin instalar nada
1. Sube este proyecto a un repositorio de GitHub (rama `main`).
2. Ve a la pestaña **Actions** → workflow **Build APK** → último run.
3. Descarga el artefacto **morse-chat-apk** (es un .zip con `app-debug.apk`).
4. Pasa el APK al teléfono e instálalo (habilita "instalar apps desconocidas").

## Compilar localmente
Abre la carpeta en Android Studio, o con Gradle 8.7 + JDK 17: `gradle assembleDebug`.

## Ajustes
- Velocidad: parámetro `unidadMs` en `MorseTorch` (200 ms por defecto).
- Requiere un teléfono con flash; el emulador no tiene linterna.
