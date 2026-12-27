# Auditoría integral del repositorio FPK A35

Fecha: 2026-12-27  
Rama auditada: `work/fpk-integration-audit`  
Commit auditado: `17eefc271228364df2994d02d61aebedd9e599ab`  
Dispositivo objetivo declarado: Samsung Galaxy A35 5G SM-A356E  
Resultado: **NO APTO PARA FLASHEAR / NO APTO PARA RELEASE**

Esta revisión inspeccionó el árbol completo versionado de la rama, los archivos Java, C, Kconfig, Makefiles, scripts shell/Python, manifiesto Android, workflows y documentación. Es una auditoría estática del código disponible; no equivale a compilar el kernel ni a probarlo en hardware.

## 1. Resumen ejecutivo

El repositorio es una base experimental pequeña, no contiene el árbol Linux completo de Samsung ni los tres kernels. Contiene un builder que descarga/explota una fuente Samsung, un driver CPU FPK nuevo, un prototipo Java de Kernel Manager, herramientas auxiliares y tres workflows.

**No hay evidencia de una compilación integral del kernel A15/A16/A17, APK reproducible, arranque en el SM-A356E ni pruebas funcionales de biometría, cámara, audio, aplicaciones financieras o Google Wallet.** Los checks verdes disponibles son pruebas de una clase Java con un sysfs simulado y comprobaciones sintácticas/estáticas.

Hallazgos de máxima prioridad:
1. El workflow tiene un posible shell injection por interpolar `inputs.source_url` directamente dentro de un bloque `run:`.
2. La integración FPK modifica `drivers/Kconfig` mediante `sed '/endmenu/i ...'`, lo que inserta el `source` antes de **cada** `endmenu` y puede duplicar declaraciones Kconfig.
3. El código C FPK no está integrado ni compilado contra ninguno de los tres árboles; además, no trata explícitamente políticas cpufreq que ya existan antes de registrar el notifier.
4. El Manager intenta ejecutar `su` durante la detección inicial, incluso cuando la experiencia objetivo es One UI stock sin root. Los procesos no tienen timeout.
5. El Manager permite construir comandos shell concatenando valores; no hay una frontera de comandos segura ni whitelist central de argumentos.
6. El flujo de build no fija por commit las referencias de build-tools que usa por defecto; las ramas son móviles.
7. La salida del builder no es un paquete flasheable y faltan comprobaciones de correspondencia con boot/vendor_boot/vendor_dlkm/AVB y firmware exacto.

## 2. Inventario del repositorio

- `README.md`, `SECURITY.md`, `.gitignore`
- `build.sh`: constructor del kernel Samsung.
- `check_modules.py`: comparación parcial de versiones CRC de módulos.
- `app/`: manifiesto, Java, strings, pruebas y script APK.
- `kernel/fpk/`: Kconfig, Makefile y driver `fpk_cpu.c`.
- `tools/`: captura baseline y empaquetador de artefactos.
- `patches/README.md`: explica por qué no se incorporó el parche KernelSU.
- `.github/workflows/`: core tests, kernel build y static checks.
- `docs/`: matriz, hitos, estado y auditorías.

No se encuentra en el repositorio el árbol completo del kernel Samsung, las fuentes oficiales ZIP, un APK firmado de release, un instalador de recovery, una configuración completa de SELinux específica FPK ni una suite de pruebas de dispositivo.

## 3. Hallazgos críticos

### CRIT-01 — Posible inyección de comandos en GitHub Actions

Archivo: `.github/workflows/kernel-build.yml`

El primer paso inserta `${{ inputs.source_url }}` directamente en el script shell:

```yaml
case "${{ inputs.variant }}" in stock|fpk) ...
[[ "${{ inputs.source_url }}" == https://* ]] ...
```

Los valores de inputs no deben interpolarse directamente en el cuerpo de shell. Un URL malicioso puede terminar alterando el script ejecutado por el runner. La validación posterior con `env: SOURCE_URL` no corrige la primera interpolación.

**Corrección requerida:** pasar ambos inputs mediante variables de entorno; validar URL con parser/allowlist de host, scheme HTTPS y tamaño máximo; nunca insertar el valor dentro de código shell. Mantener la verificación SHA-256 allowlist como defensa adicional. No ejecutar el workflow manualmente con inputs no confiables hasta corregirlo.

### HIGH-01 — Inserción incorrecta de Kconfig

Archivo: `build.sh`

```bash
sed -i '/endmenu/i\source "drivers/fpk/Kconfig"' drivers/Kconfig
```

La expresión se aplica a cada línea `endmenu`, no a una ubicación única. Puede repetir el mismo `source` muchas veces, dependiendo de la estructura del `drivers/Kconfig` Samsung. El chequeo `grep` posterior solo evita insertar si ya encuentra una coincidencia; no verifica que exista una sola declaración ni que esté en el contexto correcto.

La variante KSU repite el mismo patrón para `drivers/kernelsu/Kconfig`.

**Corrección requerida:** analizar el Kconfig real de cada fuente, insertar exactamente una vez en un punto de nivel superior validado, verificar cardinalidad igual a uno y ejecutar `make olddefconfig` en las tres bases. No aplicar la modificación por sed global.

### HIGH-02 — Manager usa shell sin límites ni timeout

Archivos: `app/src/io/fpk/manager/Core.java`, `Actions.java`, `Main.java`

- `Core.run()` construye un proceso `su` o `sh`, escribe una cadena de shell, espera sin timeout y no devuelve el exit code.
- En el inicio de la app, `Main.refresh()` llama `Core.run(true, "id -u")`. Por tanto, incluso el usuario de One UI stock sin root provoca un intento de ejecutar `su`.
- Si el gestor de privilegios muestra una solicitud o el proceso no responde, el hilo puede quedar bloqueado indefinidamente.
- `Core.apply()` concatena el argumento `cpu` dentro de una instrucción shell. Los valores actuales de la UI son constantes, pero el backend no aplica whitelist ni escapa valores.
- `Core.detect()` concatena el path `sys` sin quoting.
- No se captura ni evalúa de forma fiable el código de salida.

**Corrección requerida:** la detección inicial debe ser no privilegiada y de solo lectura; no ejecutar `su` automáticamente. Separar lectura sin root de acciones privilegiadas iniciadas explícitamente. Reemplazar shell concatenado por llamadas con argumentos fijos/whitelist y un servicio mediador de superficie mínima, con timeout, cancelación, exit code y salida acotada. No otorgar permisos globales de escritura a sysfs ni desactivar SELinux.

### HIGH-03 — No hay compilación reproducible demostrada

Archivos: `build.sh`, `.github/workflows/kernel-build.yml`

- `KBUILD_REF`, `BTOOLS_REF` y `KBTOOLS_REF` apuntan por defecto a la rama móvil `master-kernel-build-2022`.
- El script registra los commits resueltos en el artefacto, pero no los fija en el repositorio ni verifica una lista de commits aprobados.
- No hay evidencia de una ejecución exitosa del workflow de kernel en el estado auditado.
- El workflow no crea una matriz de A15/A16/A17: acepta una sola URL y ejecuta una base por invocación.
- A15 no está disponible como fuente ZIP en el material de segundo paquete verificado; su hash está documentado, pero debe verificarse contra el archivo original.

**Corrección requerida:** fijar SHA de todos los repositorios y acciones externas después de validar su procedencia; validar las fuentes A15/A16/A17 con hashes y metadatos; ejecutar cada fuente como job independiente; guardar logs completos, config final, commits y hashes.

### HIGH-04 — Integración FPK CPU no probada ni completa

Archivo: `kernel/fpk/fpk_cpu.c`

- El código se incorpora como built-in opcional, pero no hay build de C exitoso contra los headers de las tres fuentes.
- El notifier registra políticas creadas después de su registro. No hay enumeración/adjunción explícita de políticas que ya existieran antes de registrar el notifier; según el orden de init del árbol Samsung, alguna política podría no recibir solicitudes FPK.
- Se ignoran los retornos de `freq_qos_update_request()`; el sysfs puede informar éxito aunque la actualización de una política falle.
- No existe suite KUnit o prueba de driver para creación/eliminación de políticas, tablas vacías, errores QoS y concurrencia.
- Los perfiles se describen como `interactive`, `powersave` y `performance`, pero el driver no cambia governor: únicamente solicita límites min/max mediante freq_qos. Los nombres pueden inducir a error.
- El perfil `balanced` no impone restricciones, lo que es una buena condición inicial.
- El nodo sysfs es escribible por root según los permisos estándar; el Manager no-root debe permanecer en modo lectura.
- No existe integración de política SELinux para una futura interfaz privilegiada.

**Corrección requerida:** revisar API cpufreq de cada fuente; confirmar orden de notifiers y enumerar políticas existentes con locking correcto; propagar errores; renombrar perfiles para describir sus efectos reales; añadir pruebas de ciclo de vida y dejar el driver apagado por defecto hasta superar los tests.

### HIGH-05 — No existe empaquetado de arranque instalable ni plan de recuperación validado

Archivos: `build.sh`, `tools/package.sh`

El builder copia `Image`, `.config`, `Module.symvers`, `System.map`, DTB, DTBO y módulos. `tools/package.sh` crea un TAR.GZ de esos artefactos. No crea un `boot.img`, `vendor_boot.img`, paquete de recovery ni instalador para Odin.

No hay prueba de:
- partición exacta que aloja el kernel en el firmware objetivo;
- formato y cabecera del boot image;
- correspondencia con ramdisk/vendor_boot;
- DTB/DTBO exactos del binary instalado;
- AVB/vbmeta y rollback;
- módulo ABI, CRC, vermagic y ubicación vendor_dlkm;
- restauración stock probada.

**Conclusión:** el artefacto actual no debe flashearse. No generar instrucciones de instalación hasta disponer de un método de recuperación verificado.

## 4. Hallazgos altos adicionales

### HIGH-06 — Manager ofrece controles que no pertenecen al driver FPK

`Core.detect()` busca `/sys/kernel/gpu/gpu_freq_table` y nodos `gpu_min_clock/gpu_max_clock`. El driver `kernel/fpk/fpk_cpu.c` solo crea `/sys/kernel/fpk/profile` y `capabilities`; no implementa GPU. Los nodos GPU, si existen, pertenecen a otra parte del kernel/vendor y no están validados en el A35 real.

Los valores GPU se hardcodean en perfiles y pruebas sintéticas. La prueba usa una tabla GPU artificial con esos mismos valores, por lo que no demuestra que el hardware real acepte esas frecuencias.

**Corrección:** separar soporte GPU externo de FPK CPU; ocultar controles GPU hasta detectar una interfaz documentada y validada en firmware real; no presentar valores de prueba como presets compatibles.

### HIGH-07 — Cambios de pantalla no verificados y restauración frágil

Archivo: `Actions.java`

El código modifica `settings secure refresh_rate_mode` y `settings system min_refresh_rate`. No hay evidencia de que esos keys sean correctos para todas las versiones One UI del SM-A356E ni de que el sistema respete esos valores.

El valor original se guarda una vez en SharedPreferences, pero:
- si la escritura falla, el original queda guardado como si el flujo hubiese sido correcto;
- no se valida que el valor aplicado haya sido aceptado;
- no hay prueba de restauración tras reinicio/actualización;
- el modo 120 Hz mínimo puede ser una imposición no soportada o generar comportamiento no deseado.

**Corrección:** eliminar controles de pantalla de la primera versión o dejarlos ocultos/desactivados hasta verificar claves y comportamiento en firmware exacto, con lectura previa, comprobación posterior y rollback robusto.

### HIGH-08 — App build toolchain incoherente/obsoleta

Archivos: `app/build.sh`, `app/AndroidManifest.xml`, `app/README.md`

El manifiesto declara target SDK 34, mientras el script documenta Android SDK platform 23 como Android JAR de compilación. Además usa herramientas legacy `aapt`, `dalvik-exchange` y una clave efímera. No hay Gradle wrapper, Android Gradle Plugin fijado, compileSdk reproducible, test de instalación, lint, instrumented tests ni configuración de release.

**Corrección:** migrar a Android Gradle Plugin con wrapper y versiones fijadas, compileSdk/targetSdk coherentes y build reproducible. Mantener firma debug/CI separada de una clave release protegida fuera del repositorio. No usar APK de clave efímera para actualizaciones.

### HIGH-09 — Compatibilidad bancaria/Play Integrity no es verificable con los tests actuales

No hay pruebas de Play Integrity, KeyMint, TEE, biometría, Knox, RKP/KDP, cámara, NFC, Google Wallet ni aplicaciones Nu/albo/Spin. El repositorio correctamente no promete compatibilidad, pero debe incluir una matriz observacional por firmware y estado de arranque.

No añadir spoofing de bootloader, AVB, KeyMint, Play Integrity o señales de seguridad. La identidad de autoría FPK debe ir en metadatos/manifiesto de artefactos, no sustituir firmas OEM ni la raíz de confianza.

## 5. Hallazgos medios y de calidad

### MED-01 — Pruebas Java demasiado estrechas

`CoreTest.java` solo prueba un sysfs simulado y usa valores GPU artificiales. No prueba:
- ejecución sin `su`;
- permisos de lectura/escritura;
- fallos de procesos;
- timeout/cancelación;
- argumentos hostiles;
- exit codes;
- restauración de settings;
- estado de boot;
- detección en diferentes versiones Android.

Los workflows verdes no son evidencia de compilación de APK o kernel.

### MED-02 — `check_modules.py` no está integrado al workflow

El script usa `modprobe --dump-modversions`, pero no se ejecuta en CI con módulos extraídos del firmware. No verifica por sí solo vermagic, arquitectura ELF, signer, dependencias, namespaces, módulos protegidos o ubicación de instalación. La documentación debe describirlo como comparador parcial de CRC/símbolos, no como certificador de compatibilidad.

### MED-03 — Builder no valida suficientemente los artefactos

- No se verifica explícitamente que `Module.symvers` tenga contenido útil.
- No se compara `vermagic` ni ABI con módulos de firmware.
- La copia de todos los `.ko` a un único directorio puede sobrescribir archivos con basename repetido.
- La compilación no invoca un paso explícito y separado de validación de módulos contra vendor_dlkm.
- Se debe comprobar que el DTB y cada DTBO esperado existan y correspondan al modelo/binary objetivo.
- La verificación de símbolos de seguridad usa una lista rígida de nombres; primero debe comprobarse que esos símbolos existan en cada defconfig y fuente, y que su significado sea el esperado.

### MED-04 — Actions externas no fijadas por SHA

Los workflows usan acciones con tags mayores (`actions/checkout@v4`, `setup-java@v4`, `upload-artifact@v4`). Para builds de kernel y cadena de suministro, fijar SHA completos verificados y revisar actualizaciones mediante PR.

### MED-05 — Captura baseline limitada

`tools/fpk_baseline.sh` es de solo lectura y útil, pero no recoge hashes/versión de vendor_boot, vendor_dlkm, vbmeta, dtbo instalado, build fingerprint completo, versión de módulos ni resultados de KeyMint/biometría. Debe extenderse sin capturar datos personales o identificadores innecesarios.

### MED-06 — Diseño de app aún prototipo

- La UI está construida por código y solo tiene una pantalla informativa mínima.
- El selector de tema recrea la Activity; el tema se aplica parcialmente a controles/textos.
- No hay arquitectura de estado, accesibilidad revisada, navegación, localización, pruebas visuales ni diseño final.
- El tema estándar es neutral y el tema Christy es opcional; mantener esa separación y no añadir símbolos religiosos.
- No se debe priorizar diseño sobre la corrección del backend y la seguridad.

### MED-07 — Acciones de arranque y preferencias

`Boot.java` vuelve a llamar el backend privilegiado al recibir BOOT_COMPLETED si la preferencia está activa. No hay un permiso/servicio privilegiado estable ni validación de que los nodos sigan disponibles después de una actualización. Mantener desactivado el autoaplicar hasta tener un backend de privilegios seguro y una política de recuperación.

## 6. Observaciones específicas sobre el código FPK CPU

El enfoque de usar `freq_qos` para solicitar límites dentro de los límites gestionados por cpufreq es más prudente que escribir directamente en voltajes o registros. No obstante, todavía no se puede afirmar que preserve térmicas o comportamiento Samsung hasta revisar las implementaciones exactas de cpufreq y thermal en los tres árboles.

La matemática selecciona una frecuencia válida de la tabla (redondeo superior para floor y redondeo inferior para cap), pero necesita pruebas con tablas no ordenadas, tablas vacías, valores de borde y frecuencias min/max. Los perfiles no cambian gobernador ni garantizan rendimiento. El nombre `Stock Galaxy S` de la app tampoco es una descripción técnica clara; debería decir `Stock / Sin límites FPK`.

## 7. Seguridad, integridad y filosofía de compatibilidad

Criterios que deben permanecer:
- SELinux Enforcing.
- RKP/KDP/CFI/LTO/DEFEX/PROCA y otras protecciones Samsung conservadas según cada fuente y sus dependencias reales.
- KeyMint/TEE y HAL biométrica originales cuando corresponda al firmware.
- Nada de spoofing de bootloader bloqueado, AVB, Play Integrity, KeyMint ni identidad de dispositivo.
- KernelSU/Magisk no obligatorio; cualquier variante de root debe estar separada, revisada y documentada, sin desactivar mitigaciones para ocultar su presencia.
- No prometer Nu, albo, Spin, WhatsApp o Wallet sin pruebas reales por versión y estado del dispositivo.
- Autoría `Christy Vela / FPK Kernel` en metadatos de build, manifiesto y documentación; no reutilizar claves de Samsung ni afirmar firma OEM.

## 8. Plan de corrección ordenado

### Fase 0 — Contención
1. Mantener el PR en draft y no crear releases.
2. No flashear ninguno de los artefactos.
3. Corregir la interpolación de inputs en workflow antes de ejecutar CI con URL.
4. Mantener FPK CPU y KSU desactivados.

### Fase 1 — Builder reproducible
1. Corregir inserción Kconfig.
2. Fijar commits de build-tools y acciones.
3. Validar ZIP oficial por hash, estructura interna, modelo, defconfig y toolchain.
4. Crear jobs independientes A15/A16/A17.
5. Ejecutar primero stock build por cada fuente.
6. Validar Image, DTB/DTBO, módulos, Module.symvers, System.map, config y reproducibilidad.

### Fase 2 — Driver FPK
1. Compilar FPK_CPU apagado y encendido en cada árbol.
2. Añadir pruebas del driver y de políticas cpufreq.
3. Corregir ciclo de vida/notifier y manejo de errores.
4. Validar que la capa FPK no debilite restricciones térmicas ni de seguridad.
5. Mantener los perfiles desactivados por defecto hasta mediciones reales.

### Fase 3 — Kernel Manager
1. Eliminar la comprobación automática de root en el arranque de UI.
2. Separar detección no privilegiada y acciones privilegiadas explícitas.
3. Quitar shell concatenado; añadir timeout y exit status.
4. Desactivar temporalmente GPU y pantalla.
5. Migrar a build Android reproducible y tests.
6. Mantener tema estándar predeterminado y Christy Retro opcional.

### Fase 4 — Validación de dispositivo
1. Confirmar firmware/binario exacto del SM-A356E.
2. Capturar baseline stock no invasivo.
3. Preparar recuperación stock comprobada.
4. Probar primero en banco/entorno de recuperación controlado.
5. Validar arranque, radio, biometría, cámara, audio, sensores, NFC, KeyMint/TEE, SELinux, thermal y suspensión.
6. Evaluar apps financieras y Wallet de forma observacional; documentar resultados reales.

## 9. Criterio de aprobación

No marcar FPK como listo hasta cumplir todos:
- A15, A16 y A17 compilan desde fuentes verificadas y commits fijados.
- Stock y FPK se comparan en artefactos y configuración.
- No hay regresiones de seguridad ni módulos incompatibles.
- El kernel arranca en el firmware exacto de SM-A356E.
- Biometría, KeyMint/TEE, cámara, audio, NFC, sensores, red y térmicas superan pruebas.
- El Manager no requiere root para lectura y no hace cambios inesperados.
- El procedimiento de recuperación stock está probado.
- Los resultados de integridad y aplicaciones se reportan sin falsificación ni garantías infundadas.

**Dictamen final:** la rama sirve como prototipo de ingeniería y documentación, pero el builder, el driver y el Manager requieren correcciones antes de la primera prueba de kernel. Los riesgos CRIT-01 y HIGH-01 deben corregirse antes de ejecutar el workflow o intentar activar FPK.
