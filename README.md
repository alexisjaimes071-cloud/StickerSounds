# StickerSound 🔊

Aplicación nativa para Android desarrollada en Java que permite crear paquetes de stickers personalizados con sonido (`.opus` / `.m4a`) 100 % offline y exportarlos directamente a WhatsApp.

## Características principales
- **Paquetes personalizados:** Crea y administra paquetes de 3 a 30 stickers almacenados localmente con SQLite.
- **Procesamiento automático de imágenes:** Convierte cualquier imagen de tu galería al formato `.webp` requerido por WhatsApp (`512 × 512 px`, `< 100 KB`) y genera el ícono de bandeja (`tray.png`).
- **Audio integrado de hasta 10 segundos:** Graba notas de voz nativas en `.opus` o importa cualquier archivo de audio de tu teléfono (`.mp3`, `.wav`, `.ogg`, `.aac`, `.m4a`).
- **Exportación directa y sin servidores:** Entrega los stickers y audios a WhatsApp de forma local mediante un `ContentProvider` propio.

## Descarga e instalación en Android
1. Entra a la sección **[Releases](../../releases)** en la columna derecha de este repositorio.
2. Descarga el archivo **`app-debug.apk`** de la versión marcada como **Latest** (`v1.0.2`).
3. Abre el archivo descargado en tu teléfono Android y permite la instalación desde esta fuente.
4. Requiere **Android 10 o superior** y **WhatsApp 2.26.48.10 o superior** para reproducir el audio de los stickers.

## Historial de cambios

### v1.0.2 (Actual)
- **Conversión automática de audios externos:** Cualquier archivo de audio seleccionado desde el celular (`.mp3`, `.wav`, `.ogg`, `.aac`, `.m4a`) se decodifica y convierte automáticamente a `.m4a` (AAC) válido de máximo 10 segundos y menor a 1 MB.
- **Corrección en la importación a WhatsApp:** Se implementó `openAssetFile` con el tamaño exacto en bytes (`AssetFileDescriptor`) en `StickerContentProvider` para superar la validación de archivos de WhatsApp sin errores.
- **Validación y protección contra audios vacíos:** Descarte automático de grabaciones dañadas o de 0 bytes cuando el micrófono está ocupado por otra aplicación o llamada, además de verificación previa antes de exportar.

### v1.0.1
- Lanzamiento inicial con gestión local de paquetes en SQLite, conversión de imágenes a `.webp` (`512 × 512 px`, `< 100 KB`) y grabación nativa en `.opus`.
