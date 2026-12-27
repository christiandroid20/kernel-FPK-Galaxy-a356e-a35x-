# FPK Kernel — Samsung Galaxy A35 5G (SM-A356E)

> **Estado: desarrollo experimental. No instalar ni flashear.**
>
> Este repositorio reúne el trabajo FPK para el Galaxy A35. A fecha de 2026-12-27 no existe evidencia de una compilación integral del kernel, un paquete flasheable validado ni pruebas de arranque en un dispositivo físico. Los artefactos parciales no demuestran que el kernel sea funcional.

## Objetivo

Mantener una base Samsung específica del SM-A356E y desarrollar, de forma opcional y desactivada por defecto, una capa FPK para perfiles de CPU. La seguridad de Samsung (RKP, KDP, CFI, SELinux, DEFEX/PROCA y demás opciones originales) no debe desactivarse para forzar compatibilidad.

## Bases auditadas

| Android | Kernel reportado | SHA-256 del ZIP Samsung |
|---|---:|---|
| 15 | 5.15.153 | `15ea323edf870cee8f704767b41aefba7f0b30276b84ab49197c3003e0693f31` |
| 16 | 5.15.180 | `797b9a935634cd07ead5f22416ba3190d62d70450f42b5b234f2c3c3d6fb9751` |
| 17 | 5.15.197 | `cdc9f68317fa8a1814895449d8e305a74d822479a1383810dd3de48099cc188c` |

Las fuentes completas de Samsung no se versionan aquí: cada ZIP supera el límite individual de 100 MB de GitHub y debe obtenerse desde Samsung. El flujo de compilación valida el SHA-256 antes de extraerlo.

## Estado verificado en el material de trabajo

- Existe código experimental de CPU basado en `freq_qos`; no está validado en el teléfono.
- Las auditorías de GPU, pantalla, térmica y compatibilidad son análisis; no equivalen a implementaciones.
- Se compilaron subconjuntos con Ubuntu Clang 14.0.6, pero no se enlazó un Image completo.
- KernelSU-Next presenta riesgos de interacción con RKP/KDP. No se considera una configuración segura o lista para flashear.
- El Manager 0.2 es un prototipo Android Java. Los perfiles y los ajustes de pantalla siguen sin validación en hardware.
- One UI, AOSP, LineageOS y GSI son objetivos de compatibilidad, no compatibilidades demostradas.

## Reglas del proyecto

1. No publicar claves privadas, keystores de prueba ni credenciales.
2. No apagar protecciones de Samsung para conseguir que compile KernelSU.
3. No activar overclock, modificar voltajes ni elevar límites térmicos.
4. No publicar un ZIP como instalador hasta verificar boot/vendor_boot, DTB/DTBO, AVB, módulos y recuperación.
5. No etiquetar una build como estable sin pruebas de arranque y regresión en el SM-A356E.
6. Los perfiles empiezan desactivados o en modo sin restricciones; sus valores requieren mediciones reales.

## Próximos hitos

- [ ] Reproducir una compilación stock completa en Actions para cada fuente.
- [ ] Comparar módulos, símbolos, CRC y DTB/DTBO con el firmware objetivo.
- [ ] Integrar FPK CPU detrás de una opción Kconfig apagada por defecto.
- [ ] Revisar concurrencia y ciclo de vida de políticas cpufreq.
- [ ] Completar pruebas del Manager y separar detección, lectura y escritura privilegiada.
- [ ] Diseñar la interfaz con tema neutral predeterminado y tema opcional.
- [ ] Validar instalación/recuperación antes de crear un paquete flasheable.

Consulta `docs/STATUS_AND_AUDIT.md` para el alcance y los hallazgos de la auditoría inicial.
