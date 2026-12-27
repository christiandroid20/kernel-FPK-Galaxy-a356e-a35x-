# Almacenamiento interno de fuentes Samsung

Los ZIP oficiales se colocan dentro de esta carpeta y se gestionan mediante **Git LFS**. No son Release assets ni deben agregarse como blobs binarios normales al historial Git.

## Archivos esperados

| Android | Ruta exacta | SHA-256 esperado |
|---|---|---|
| 15 | `sources/SM-A356E_15_Opensource.zip` | `15ea323edf870cee8f704767b41aefba7f0b30276b84ab49197c3003e0693f31` |
| 16 | `sources/SM-A356E_16_Opensource.zip` | `797b9a935634cd07ead5f22416ba3190d62d70450f42b5b234f2c3c3d6fb9751` |
| 17 | `sources/SM-A356E_17_Opensource.zip` | `cdc9f68317fa8a1814895449d8e305a74d822479a1383810dd3de48099cc188c` |

## Subir los paquetes

1. Instala Git LFS en el equipo donde tengas los ZIP.
2. Clona el repositorio y cambia a la rama de integración indicada por el proyecto.
3. Ejecuta `git lfs install`.
4. Copia los ZIP oficiales a `sources/` conservando exactamente los nombres de la tabla.
5. Comprueba cada archivo con `sha256sum sources/SM-A356E_*_Opensource.zip` (en Windows puedes usar `Get-FileHash -Algorithm SHA256`).
6. Haz `git add .gitattributes sources/`, commit y push de la rama; después integra los cambios siguiendo el flujo de revisión del repositorio.

Git LFS almacena el contenido binario fuera de los blobs Git normales. La cuota de almacenamiento y transferencia de LFS depende del plan de GitHub. El workflow usa una descarga LFS selectiva para traer solamente la versión solicitada.

## Seguridad e integridad

El builder compara el SHA-256 contra una lista fija y comprueba que el ZIP contenga `Kernel.tar.gz` en su raíz antes de instalar dependencias o extraer el código. Un hash incorrecto detiene la compilación. No uses paquetes modificados ni sustituyas los hashes para saltarte esa validación.
