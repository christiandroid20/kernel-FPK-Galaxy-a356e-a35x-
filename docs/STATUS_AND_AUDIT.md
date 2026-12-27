# Estado y auditoría de integración

Fecha de revisión: 2026-12-27  
Dispositivo objetivo: Samsung Galaxy A35 5G, SM-A356E  
Estado global: **experimental; no flashear**

## Correcciones a la revisión conversacional anterior

Dos afirmaciones anteriores no estaban sustentadas y se corrigen aquí:

1. El `build.sh` de la raíz **sí es un constructor del kernel**. No es una copia del constructor del APK. `app/build.sh` es el script separado para el prototipo Android.
2. La supuesta discrepancia entre Clang `r450784d` y `r450784e` no se confirma en los archivos fuente inspeccionados. Los `README_Kernel.txt` de los paquetes Samsung Android 16 y 17 indican explícitamente `clang-r450784d`, igual que el script actual. No debe cambiarse a `r450784e` basándose en la revisión anterior.

## Entradas y verificación

El paquete de trabajo incluyó:
- `fpk-a35-completo.zip`: 76 entradas, prueba ZIP íntegra.
- `allkernelproyect.zip.001` + `.002`: partes concatenadas en el orden indicado; ZIP resultante con 8 entradas y prueba CRC íntegra.
- Fuentes Samsung Android 16 y 17: ZIP internos íntegros; hashes SHA-256 coinciden con los valores documentados en `build.sh`:
  - Android 16: `797b9a935634cd07ead5f22416ba3190d62d70450f42b5b234f2c3c3d6fb9751`
  - Android 17: `cdc9f68317fa8a1814895449d8e305a74d822479a1383810dd3de48099cc188c`
- Android 15: el hash esperado se documenta en la auditoría y en el script, pero el paquete completo Android 15 no venía dentro del segundo ZIP.

Los ZIP oficiales Samsung no se incorporan al repositorio: superan el límite individual habitual de GitHub y son fuentes de terceros que el usuario debe descargar desde Samsung. El builder verifica su hash antes de extraer `Kernel.tar.gz`.

## Lo que sí está implementado en el material recibido

- `build.sh`: flujo de kernel Samsung, descarga de Clang y build-tools, extracción del árbol, defconfig, compilación, generación explícita de DTBO, verificaciones de configuración y empaquetado de artefactos de diagnóstico.
- `kernel/fpk/fpk_cpu.c`: capa experimental CPU que usa `freq_qos` y expone `/sys/kernel/fpk/profile` y `capabilities`. Kconfig está apagado por defecto.
- `app/`: prototipo Android Java 0.2 con detección, perfiles, restauración y aplicación al arranque. Depende de privilegios Root para escribir nodos protegidos.
- Evidencia de compilación parcial de componentes; no es evidencia de un enlace completo del kernel.

## Riesgos y defectos pendientes de cerrar

### Builder y CI
- El fallo CI #10 de Android 15 stock ocurrió al compilar `scripts/basic/fixdep`: Clang estaba mezclando headers del sysroot Android con glibc del runner Ubuntu (`bits/timesize.h`).
- Se corrigió `build.sh` para usar explícitamente GCC/G++ nativos de Ubuntu como `HOSTCC`, `HOSTCXX` y `HOSTLD`, manteniendo Clang r450784d para el código del kernel ARM64. La comprobación de headers/libyaml ahora se ejecuta con GCC host.
- Esta corrección aún requiere una nueva ejecución de Actions; no se declara resuelto hasta que pase la compilación real.
- El workflow ofrece selección independiente de Android 15/16/17/todas y perfil stock/custom; las tres versiones se ejecutan secuencialmente cuando se elige `all`.
- Las referencias de repositorios de build-tools usan ramas móviles (`master-kernel-build-2022`); fijar commits solo después de una ejecución reproducible exitosa.
- `check_modules.py` existe, pero el workflow recibido solo valida su sintaxis; no ejecuta una comparación real contra módulos extraídos del firmware.
- El build exige que existan módulos `.ko`, pero no valida todavía la compatibilidad completa de módulos del firmware, CRC, símbolos requeridos y módulos protegidos.

### Kernel FPK CPU
- Los porcentajes de perfiles son provisionales y no medidos en el dispositivo.
- Falta revisar el ciclo de vida de las políticas cpufreq, la inicialización del notifier y el manejo de errores en sysfs en las tres bases.
- No hay reglas SELinux ni una interfaz de privilegios acotada que permita a la app escribir sin Root. La app debe seguir en modo lectura si la capacidad no existe.
- El código FPK no se ha enlazado dentro de un Image completo.

### KernelSU-Next
- La integración está marcada experimental. El análisis recibido identifica interacción potencial con RKP/KDP.
- No debe ejecutarse ni distribuirse una variante KSU como opción predeterminada.
- No se debe apagar ninguna protección Samsung para hacer que el parcheo de memoria funcione.

### Manager
- El prototipo no tiene todavía un sistema de diseño ni un selector de temas terminado.
- Los ajustes de pantalla One UI y los nodos GPU no están validados en el A35 real.
- Los perfiles no deben presentarse como recomendados hasta medir estabilidad, temperatura, consumo y rendimiento.
- La clave `app/test-key.jks` incluida en el ZIP de origen es material de prueba y queda excluida del repositorio. Se ha añadido una regla de exclusión para keystores.

### Compatibilidad y distribución
- No existe evidencia de arranque en el SM-A356E para ninguna de las tres bases.
- No se ha demostrado compatibilidad con One UI, AOSP, LineageOS o GSI.
- No hay instalador flasheable verificado. El script `tools/package.sh` empaqueta artefactos de compilación, no genera un ZIP instalable.
- Se añadió `tools/create_verification_bundle.py` y un paso CI para generar un ZIP de verificación **NO FLASHEABLE** por build, con manifest JSON, hashes, metadatos y checks de Image ARM64, DTBO, módulos, variante y KSU. Su primera ejecución de CI todavía debe validar el empaquetador en la práctica.
- Falta obtener del firmware exacto boot/vendor_boot, vendor_dlkm, módulos, DTB/DTBO, AVB y versión de bootloader.

## Resultado

El material recibido es una base real de desarrollo, pero no un kernel terminado. La siguiente meta verificable es ejecutar una compilación stock completa para una fuente Samsung que coincida con el firmware objetivo; después, integrar FPK CPU como variante separada y comparar los artefactos. No publicar releases ni instrucciones de flasheo hasta superar las verificaciones anteriores.
