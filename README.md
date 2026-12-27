# FPK Kernel — Samsung Galaxy A35 5G (SM-A356E)

> **Estado: desarrollo experimental. No instalar ni flashear.**
>
> A fecha de 2026-12-27 no existe evidencia de una compilación integral del kernel, un paquete flasheable validado ni pruebas de arranque en un dispositivo físico. Los artefactos parciales no demuestran que el kernel sea funcional.

## Objetivo

Mantener una base Samsung específica del SM-A356E y desarrollar, de forma opcional y desactivada por defecto, una capa FPK para perfiles de CPU. La seguridad de Samsung (RKP, KDP, CFI, SELinux, DEFEX/PROCA y demás opciones originales) no debe desactivarse para forzar compatibilidad.

## Bases auditadas

| Android | Kernel reportado | SHA-256 del ZIP Samsung |
|---|---:|---|
| 15 | 5.15.153 | `15ea323edf870cee8f704767b41aefba7f0b30276b84ab49197c3003e0693f31` |
| 16 | 5.15.180 | `797b9a935634cd07ead5f22416ba3190d62d70450f42b5b234f2c3c3d6fb9751` |
| 17 | 5.15.197 | `cdc9f68317fa8a1814895449d8e305a74d822479a1383810dd3de48099cc188c` |

Los paquetes oficiales se guardan como archivos internos bajo `sources/` y se versionan con **Git LFS**. No se publican como Releases ni se guardan como blobs normales en el historial Git. El workflow descarga desde LFS únicamente el ZIP de la versión seleccionada y verifica su SHA-256 antes de extraerlo. Consulta [docs/SOURCE_RELEASES.md](docs/SOURCE_STORAGE.md).

## Compilación desde GitHub Actions

En Actions → **FPK A35 kernel builder** → Run workflow:

- **Android 15, 16 o 17:** compila únicamente esa base.
- **All:** ejecuta las tres compilaciones en secuencia.
- **Variant stock:** compila la base Samsung sin FPK.
- **Variant fpk:** integra la capa experimental FPK CPU, conservando las protecciones originales.

Los resultados y logs se publican como artifacts de cada ejecución. KernelSU permanece desactivado (`KSU=0`). El workflow no genera un instalador flasheable.

## Estado verificado

- El ZIP Android 15 recibido en esta conversación pasó la verificación SHA-256, integridad ZIP y estructura esperada.
- Existe código experimental de CPU basado en `freq_qos`; no está validado en el teléfono.
- No existe aún evidencia de un Image integral enlazado ni de un arranque probado.
- KernelSU permanece deshabilitado.
- One UI, AOSP, LineageOS y GSI son objetivos de compatibilidad, no compatibilidades demostradas.

## Reglas

1. No publicar claves privadas, keystores ni credenciales.
2. No desactivar protecciones de Samsung para forzar compatibilidad.
3. No activar overclock, modificar voltajes ni elevar límites térmicos.
4. No publicar un ZIP como instalador hasta verificar boot/vendor_boot, DTB/DTBO, AVB, módulos y recuperación.
5. No etiquetar una build como estable sin pruebas de arranque y regresión en el SM-A356E.

Consulta `docs/STATUS_AND_AUDIT.md` para los hallazgos de la auditoría.
