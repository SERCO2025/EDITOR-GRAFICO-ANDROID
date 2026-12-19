# Editor gráfico Android

Aplicación Android nativa para edición de imágenes por capas.

## Estado

Prototipo V0.1 en desarrollo. La base inicial permite abrir una imagen, visualizarla en el lienzo y consultar el panel plegable de capas. Las herramientas avanzadas definidas para el proyecto se incorporarán progresivamente.

## Requisitos de compilación

- JDK 17
- Android SDK 35
- Gradle 8.9
- Android Gradle Plugin 8.7.3

## Compilación local

```bash
gradle assembleDebug
```

El APK de depuración se genera en:

`app/build/outputs/apk/debug/app-debug.apk`

## Compilación automática

El workflow **Android APK** se ejecuta al enviar cambios a `main` o `desarrollo`, al abrir una solicitud de integración hacia `main`, o manualmente desde la pestaña Actions. El APK queda disponible como artefacto descargable de la ejecución.
