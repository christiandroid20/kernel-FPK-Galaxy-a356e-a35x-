# FPK A35 — matriz de compilación

El workflow `.github/workflows/kernel-build.yml` permite seleccionar varias versiones Android y varios perfiles en una misma ejecución manual. Genera el producto cartesiano de las selecciones, elimina duplicados y crea un job independiente por combinación.

## Entradas de GitHub Actions

- `android_versions`: lista separada por comas: `15`, `16`, `17`; por ejemplo `15,16,17`.
- `profiles`: lista separada por comas: `fpk-stock`, `fpk-mglru`, `fpk-performance`.
- `susfs`: `0` o `1`. Si está activado, el preflight exige que cada manifest seleccionado esté `ready` y contenga parches. Los tres ports están actualmente `port_pending`, por lo que SUSFS=1 se rechaza antes de descargar fuentes o compilar.
- `root_engine`: `clean`, `kernelsu-next`, `apatch` o `magisk`. Por ahora solo `clean` pasa el preflight. Las otras opciones se muestran para la arquitectura prevista, pero se rechazan hasta que cada integración esté implementada y revisada contra RKP/KDP/DEFEX/PROCA/CFI/SELinux. No se desactivan protecciones Samsung para forzar builds.

## Matriz

Cada combinación Android × perfil genera un job:

| Android | Perfil | MGLRU | ZRAM LZ4 |
|---|---|---:|---:|
| cualquiera | fpk-stock | no | no |
| cualquiera | fpk-mglru | sí | no |
| cualquiera | fpk-performance | sí | sí |

Ejemplos:
- Android 15 + los tres perfiles = 3 kernels.
- Las tres versiones Android + Performance = 3 kernels.
- Las tres versiones + los tres perfiles = 9 kernels.

El workflow limita el paralelismo a 3 jobs. Cada artefacto incluye Android, perfil, SUSFS y motor solicitado en su nombre. Las fuentes Samsung se descargan desde el release `samsung-sources` y se verifican contra SHA-256 inmutables antes de extraerlas.

## Estado de las integraciones

- SUSFS tiene auditor, selector y manifests por fuente, pero A15/A16/A17 siguen `port_pending`; no se afirma que esté integrado.
- Clean es el único motor de superusuario construible actualmente (sin root).
- KernelSU-Next, APatch y Magisk requieren integración y revisión independientes. Su selección falla de forma explícita antes de consumir recursos de compilación.
- Los tres perfiles mantienen las asignaciones de configuración existentes en `build.sh`.
- El builder mantiene sus auditorías de Christy ISO, CPU, GPU, configuración, kernelrelease y empaquetado.

## Artefactos y límites

Cada job publica:
- checkpoint crudo con `Image`, `.config`, DTB/DTBO, módulos e informes;
- ZIP AnyKernel3 y SHA-256;
- paquete ZIP de verificación y diagnósticos si falla.

Una compilación exitosa no demuestra por sí sola que el kernel arranque en un SM-A356E físico. No se debe instalar hasta validar el firmware, el empaquetado, el arranque y las regresiones en el dispositivo.

## Validación pendiente

- [ ] Ejecutar GitHub Actions en esta rama con Android 15 + perfil fpk-stock + SUSFS=0 + Clean.
- [ ] Ejecutar una matriz 3×3 sin SUSFS para comprobar los nueve jobs.
- [ ] Portar y revisar SUSFS en cada fuente Samsung antes de habilitar SUSFS=1.
- [ ] Integrar y validar cada motor de superusuario antes de permitir su build.
- [ ] Comparar logs, configuración, DTB/DTBO, módulos y hashes de las tres fuentes.
- [ ] Validar el arranque y estabilidad en hardware real.
