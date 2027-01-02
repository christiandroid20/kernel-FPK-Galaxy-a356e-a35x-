# ChristyKernel / FPK — Samsung Galaxy A35 5G (SM-A356E)

> **Estado: desarrollo experimental. No instalar ni flashear.**
>
> FPK v1 Stock necesita su primera compilación integral y pruebas de arranque/regresión en un SM-A356E físico. Una compilación parcial previa no constituye validación del kernel.

## Objetivo de FPK v1 Stock

FPK Stock significa **sin root, pero con las implementaciones FPK habilitadas**. La variante v1 integra perfiles de CPU, conserva la identidad ChristyKernel y mantiene la seguridad y los controladores Samsung. KernelSU y Magisk no forman parte de esta versión.

Base de trabajo: fuentes Samsung Android 15, 16 y 17 para SM-A356E, Linux 5.15.x, SoC Exynos 1380. El builder identifica la fuente por SHA-256 (no solo por el nombre del archivo) y descarga el asset correspondiente del release `samsung-sources`.

La identidad de `uname -r` conserva la versión base de cada fuente Samsung y añade el sufijo `-FPK-ChristyKernel-ChristyGaming18-christiandroid20` (51 caracteres). En Android 15, por ejemplo, el release completo ocupa 59 caracteres y respeta `UTS_LEN=64`. La fecha/hora de compilación se genera dinámicamente en la zona `America/Mexico_City` y aparece en la línea de versión de compilación (`uname -v` / Ajustes → Información de software).

## SUSFS: port Samsung 5.15 (en preparación)

Las tres fuentes objetivo de FPK son árboles Samsung Linux 5.15 independientes:
- Android 15: 5.15.153
- Android 16: 5.15.180
- Android 17: 5.15.197

La etiqueta upstream `gki-android13-5.15` describe una familia GKI concreta; no es una regla para renombrar ni descartar las fuentes Samsung. Tampoco se debe aplicar automáticamente a estos árboles un parche GKI 5.15: Samsung modifica VFS, procfs, namespaces y hooks de seguridad.

El builder ejecuta `tools/audit_susfs_compat.py` sobre cada fuente extraída y guarda `dist/susfs-source-audit.json`. El inventario verifica la versión exacta, calcula hashes de los archivos VFS/procfs relevantes y localiza símbolos candidatos, incluido `susfs_is_current_non_root_user_app_proc` si realmente existe.

**Estado actual: SUSFS todavía no está integrado ni habilitado.** El auditor es de solo lectura; no copia archivos upstream, no aplica parches y no afirma compatibilidad. La integración por versión queda bloqueada hasta portar y revisar los cambios contra cada árbol Samsung real y comprobar que compilan. Christy ISO solo se conectará al hook SUSFS si la función existe y su semántica se valida; no se inventará un hook ni se alterarán RKP, KDP, CFI, DEFEX, PROCA o SELinux.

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

## Objetivo de experiencia premium y eficiencia

La prioridad de ChristyKernel es una respuesta consistente, no un pico corto de frecuencia. La política de optimización se divide en:

1. **Fluidez percibida:** minimizar latencia de entrada y variaciones de frame-time sin bloquear CPU/GPU en frecuencias altas.
2. **Rendimiento sostenido:** coordinar CPU, Mali devfreq/DVFS, ancho de banda de memoria y scheduler, conservando los OPP y voltajes definidos por Samsung.
3. **Eficiencia en reposo:** preservar CPU idle, GPU idle, suspensión, autosuspend y políticas de ahorro nativas; no mantener servicios residentes innecesarios.
4. **Control térmico:** mantener intactos los thermal zones, trip points, cooling devices y restricciones OEM. No elevar temperaturas objetivo ni desactivar throttling.
5. **Compatibilidad gráfica:** no sustituir OpenGL ES, Vulkan, EGL, HAL ni firmware GPU sin identificar versiones exactas, ABI, dependencias y compatibilidad demostrada con Mali-G68 MP5 / Exynos 1380.

Antes de modificar una política se debe guardar un baseline del firmware exacto con `tools/fpk_baseline.sh`. La comparación debe usar la misma escena, resolución, brillo, modo de energía y temperatura inicial; registrar FPS promedio, 1% lows, frame-time, frecuencias, temperatura y consumo durante sesiones sostenidas. Los resultados deben distinguir mejoras sostenidas de boosts breves.

No se aceptan valores OPP, voltajes, rutas sysfs o límites térmicos deducidos de otros dispositivos. Si una interfaz no está presente en las fuentes o en el firmware medido, permanece sin modificar.

## Compatibilidad y funciones preservadas

- **Game Booster / Game Mode:** se conserva el original de Samsung. FPK no instala un Game Assist paralelo.
- **GPU:** controlador Samsung Mali Valhall/kbase sin sustitución en v1. No se importan drivers de otro SoC ni blobs Vulkan/OpenGL de otra versión de firmware. La siguiente etapa de GPU debe auditar primero el DDK/kernel driver, GPU devfreq/DVFS, GPU thermal cooling, límites OPP/voltaje y coordinación con el Game Booster Samsung; las mejoras deben conservar las tablas y límites térmicos OEM.
- **Touch:** conservar TCLM e input booster Samsung cuando estén presentes en la fuente.
- **Audio:** conservar Exynos ABOX y el stack de audio Samsung.
- **Térmicos:** conservar Samsung/Exynos thermal, CPU/GPU thermal y sus límites.
- **Filesystems:** EXT4, F2FS y EROFS habilitados como built-in. EROFS ZIP se habilita cuando la fuente ofrece esa opción. El bundle confirma la configuración final.
- **Undervolt/overclock:** deshabilitados; no se inventan controles de voltaje ni OPPs.

No se añaden servicios residentes ni daemons FPK en v1. La meta es mantener la pila OEM y evitar gasto de RAM en procesos de fondo.

## Compilación mediante GitHub Actions

En GitHub Actions → **FPK A35 kernel builder** → Run workflow:

- Selecciona mediante casillas una o varias versiones Android: 15, 16 y/o 17.
- Selecciona mediante casillas uno o varios perfiles: `fpk-stock`, `fpk-mglru` y/o `fpk-performance`.
- Elige SUSFS (0/1) y el motor (Clean, KernelSU-Next, APatch o Magisk).
- El workflow genera una matriz Android × perfil; las nueve combinaciones se pueden solicitar en una sola ejecución.

**Restricciones actuales:** SUSFS=1 se rechaza porque los tres ports específicos Samsung siguen `port_pending`. Los motores KernelSU-Next, APatch y Magisk también se rechazan hasta que cada integración supere su revisión independiente de seguridad. Solo Clean + SUSFS=0 es actualmente una combinación autorizada para compilar desde este workflow.

Antes de compilar, el builder verifica la fuente Samsung por SHA-256. Después de compilar, compara la selección solicitada con `.config`, `source.txt` y el reporte real SUSFS. El empaquetador AnyKernel3 y el bundle de verificación vuelven a revisar la metadata. Una opción seleccionada no se considera implementada solo por aparecer en el formulario.

Cada combinación publica un checkpoint crudo, un instalador AnyKernel3, su SHA-256 y un bundle diagnóstico no flasheable. El instalador AnyKernel3 está destinado a SM-A356E/a35x y reemplaza kernel + DTB en boot preservando el ramdisk y encabezado existentes; no modifica vbmeta, vendor_boot, dtbo, módem ni firmware.

**Estado de validación:** la estructura del builder y sus pruebas estáticas deben pasar en GitHub Actions. No se debe considerar una variante compilada ni estable hasta que la ejecución correspondiente termine correctamente y se pruebe el arranque y las regresiones en el dispositivo físico. No instalar una build experimental sin conservar un boot stock para rollback.

## Alcance de v2

Solo después de comprobar v1 en el dispositivo: evaluar compatibilidad de drivers Vulkan/OpenGL y mejoras de GPU sobre Mali-G68 MP5. No se reemplaza el driver original en v1.

## Reglas del proyecto

1. No desactivar RKP, KDP, CFI, SELinux Enforcing, DEFEX, PROCA ni protecciones originales para forzar compatibilidad.
2. No alterar vbmeta ni el anti-rollback.
3. No elevar límites térmicos, no añadir overclock y no aplicar undervolt no validado.
4. Mantener una imagen de rollback funcional.
5. No llamar estable a una build sin pruebas de arranque, reposo, llamadas, cámara, audio, carga, suspensión, Wi‑Fi, datos y juegos.
