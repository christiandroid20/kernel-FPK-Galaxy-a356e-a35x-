# ChristyKernel / FPK — Samsung Galaxy A35 5G (SM-A356E)

> **Estado: desarrollo experimental. No instalar ni flashear.**
>
> FPK v1 Stock necesita su primera compilación integral y pruebas de arranque/regresión en un SM-A356E físico. Una compilación parcial previa no constituye validación del kernel.

## Objetivo de FPK v1 Stock

FPK Stock significa **sin root, pero con las implementaciones FPK habilitadas**. La variante v1 integra perfiles de CPU, conserva la identidad ChristyKernel y mantiene la seguridad y los controladores Samsung. KernelSU y Magisk no forman parte de esta versión.

Base de trabajo: Samsung Android 15 para SM-A356E, Linux 5.15.153, SoC Exynos 1380. El ZIP de fuente se descarga como asset del release `samsung-sources` y el build verifica su SHA-256 antes de extraerlo.

## Perfiles oficiales

| Perfil | Comportamiento en v1 |
|---|---|
| Galaxy S Mode | Permite el OPP superior existente de cada política CPU; sin OC ni anulación térmica. |
| Gaming Mode | CPU hasta el OPP superior; Game Booster Samsung conserva la gestión de juego/GPU. |
| Balanced Mode | Perfil neutral predeterminado; conserva schedutil/EMS y límites Samsung. |
| Interactive Mode | Delega el impulso táctil al input booster Samsung; no impone un piso artificial de frecuencia. |
| PowerSave Mode | Usa el OPP válido inmediatamente inferior al máximo cuando existe. |
| Undervolt Mode | No compatible hasta validar una interfaz de voltaje segura. Rechaza la selección. |

Los perfiles no crean frecuencias ni voltajes nuevos. Las tablas cpufreq, el governor, el planificador y las restricciones térmicas/vendor siguen siendo autoridad.

## Compatibilidad y funciones preservadas

- **Game Booster / Game Mode:** se conserva el original de Samsung. FPK no instala un Game Assist paralelo.
- **GPU:** controlador Samsung Mali Valhall/kbase sin sustitución en v1. Cualquier alternativa Vulkan/OpenGL se investiga para v2 y solo se integra después de pruebas de compatibilidad.
- **Touch:** conservar TCLM e input booster Samsung cuando estén presentes en la fuente.
- **Audio:** conservar Exynos ABOX y el stack de audio Samsung.
- **Térmicos:** conservar Samsung/Exynos thermal, CPU/GPU thermal y sus límites.
- **Filesystems:** EXT4, F2FS y EROFS habilitados como built-in. EROFS ZIP se habilita cuando la fuente ofrece esa opción. El bundle confirma la configuración final.
- **Undervolt/overclock:** deshabilitados; no se inventan controles de voltaje ni OPPs.

No se añaden servicios residentes ni daemons FPK en v1. La meta es mantener la pila OEM y evitar gasto de RAM en procesos de fondo.

## Compilación manual

En GitHub Actions → **FPK A35 kernel builder** → Run workflow:

- Android source: **15** (predeterminado y objetivo inicial).
- Variant: **fpk-stock**.
- El workflow es manual (`workflow_dispatch`); no compila en pushes ni pull requests.
- La build usa `FPK=1` y `KSU=0`.

El script comprueba que EXT4/F2FS/EROFS queden integrados (=y), que el DDK Mali Valhall y kbase Samsung sigan presentes, que la identidad ChristyKernel sea correcta y que las protecciones Samsung permanezcan activas.

El artefacto de verificación es **NO FLASHABLE**. No es ZIP de recovery, boot.img ni paquete Odin.

## Alcance de v2

Solo después de comprobar v1 en el dispositivo: evaluar compatibilidad de drivers Vulkan/OpenGL y mejoras de GPU sobre Mali-G68 MP5. No se reemplaza el driver original en v1.

## Reglas del proyecto

1. No desactivar RKP, KDP, CFI, SELinux Enforcing, DEFEX, PROCA ni protecciones originales para forzar compatibilidad.
2. No alterar vbmeta ni el anti-rollback.
3. No elevar límites térmicos, no añadir overclock y no aplicar undervolt no validado.
4. Mantener una imagen de rollback funcional.
5. No llamar estable a una build sin pruebas de arranque, reposo, llamadas, cámara, audio, carga, suspensión, Wi‑Fi, datos y juegos.

## ROM Builder artifact contract

The kernel build artifact includes the non-flashable kernel payload plus a reproducible module inventory:

- `Image`, `s5e8835.dtb`, and the individually compiled A35X DTBO overlays.
- `modules/` preserving each module's path from the kernel source tree.
- `modules.order`, `modules.load`, and `modules.load.paths`; the build fails if the inventory does not match the exported `.ko` files or contains duplicate module basenames.
- `kernel.release`, `compile.h`, `.config`, `Module.symvers`, `System.map`, and `SHA256SUMS`.

The ROM Builder may consume these files only after verifying the Android source version, kernel release, checksums, DTB/DTBO compatibility, and module ABI. The stock firmware `dtbo.img` must not be replaced by concatenating individual DTBO files without constructing and validating a proper DTBO image table.

This artifact is still **not a boot.img, recovery ZIP, Odin package, or proof of device boot**.


## Local build runner

Both the `validate` and `build` jobs in `.github/workflows/kernel-build.yml` use the self-hosted runner labels `self-hosted, linux, x64, a35x-build`. Register the local Linux machine as a self-hosted runner in this repository with the custom label `a35x-build`; the ROM Builder repository needs its own runner registration on the same machine. GitHub stores workflow artifacts but does not provide the build compute.
