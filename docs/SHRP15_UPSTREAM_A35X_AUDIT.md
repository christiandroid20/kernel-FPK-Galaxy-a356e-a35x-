# FPK SHRP 15 — auditoría de fuentes upstream A35X

Fecha de revisión: 2026-12-29  
Dispositivo objetivo: Samsung Galaxy A35 5G SM-A356E (codename a35x)  
Firmware de referencia: A356EXXU4BYDC — Android 15 / One UI 7  
Estado: investigación estática; no constituye una build ni una validación en hardware.

## 1. Fuentes reales consultadas

### Samsung / firmware
- La ficha de Samsung para SM-A356E identifica A356EXXU4BYDC como Android 15 / One UI 7, parche 2025-04-01.
- Firmware de referencia del proyecto: Exynos 1380, SoC s5e8835, codename a35x.
- La ficha del dispositivo confirma el objetivo de firmware; no prueba compatibilidad de recovery.

### TeamWin device tree
Repositorio: https://github.com/TeamWin/android_device_samsung_a35x

Ramas consultadas:
- `android-14.1`: commit `35ee34a2f01444e82b2bea85c48ce76e9795a96a`
- `android-16`: commit `15ecda9a4562d9bef93401667204b5c209d07c43`

Archivos relevantes:
- `BoardConfig.mk`
- `recovery.fstab`
- `device.mk`
- `twrp_a35x.mk`
- `recovery/root/init.recovery.s5e8835.rc`
- `recovery/root/init.recovery.usb.rc`
- `recovery/root/lib/modules/modules.dep`
- `recovery/root/lib/modules/modules.load.recovery`

La página oficial de TWRP identifica el dispositivo como `a35x` y señala que usa particiones dinámicas. La página de descargas consultada publica paquetes TWRP 3.7.1_12-2 para a35x; no debe confundirse esa publicación con una build Android 15 ni con el árbol android-16.

## 2. Hallazgo decisivo: fstab de TeamWin

El blob de `recovery.fstab` en ambas ramas es el mismo:
- Blob SHA: `0fdef38e7112cd64c4a208361a5643f6970c50de`

La entrada `/data` del árbol TeamWin incluye:
- F2FS.
- `inlinecrypt`.
- `fileencryption=aes-256-xts:aes-256-cts:v2+inlinecrypt_optimized+wrappedkey_v0`.
- `metadata_encryption=aes-256-xts:wrappedkey_v0`.
- `keydirectory=/metadata/vold/metadata_encryption`.

Esto confirma que un árbol A35X upstream ya incorpora los parámetros criptográficos de Vendor en su fstab de recovery. Es una referencia de configuración real y más útil que copiar el fstab reducido del recovery stock.

**Límite:** que el fstab declare estas opciones no demuestra que TWRP pueda autenticar y descifrar /data. El README upstream indica explícitamente que /data no monta por un problema Samsung conocido.

## 3. Bloqueo explícito de criptografía en upstream

Los `BoardConfig.mk` de `android-14.1` y `android-16` declaran:
- `TW_INCLUDE_CRYPTO := false`
- `TW_INCLUDE_CRYPTO_FBE := false`
- `TW_INCLUDE_FBE_METADATA_DECRYPT := false`

Por tanto, aunque el fstab contiene los parámetros de cifrado, esas configuraciones no habilitan el soporte de descifrado de TWRP. No debemos describir esta base como recovery con descifrado funcional.

## 4. Configuración upstream que FPK no debe heredar sin revisión

Los dos BoardConfig contienen configuraciones de desarrollo que no se deben importar a FPK como valores finales:
- Kernel command line con SELinux permissive.
- `BOARD_AVB_ENABLE := false`.
- Security patch ficticio futuro `2099-12-31`.
- Kernel, DTB y DTBO prebuilts cuya correspondencia con el firmware exacto debe verificarse.

FPK debe conservar SELinux Enforcing y el modelo de Verified Boot del firmware; no usar flags de permissive, desactivar AVB ni falsificar niveles de parche.

## 5. Componentes A35X que el árbol upstream sí aporta

El árbol incluye módulos reales para:
- Pantalla y panel Samsung: Exynos DRM, MCD panel y variantes A35X.
- Táctil: `goodix_ts_berlin.ko`.
- UFS: `ufs-exynos-core.ko`.
- USB: `dwc3-exynos-usb.ko`, `xhci-exynos.ko`, Type-C y gadget.
- Seguridad de plataforma: `tzdev.ko`, `tuihw.ko`, `tuihw-inf.ko`.

El árbol también contiene `modules.dep`, `modules.alias` y `modules.load.recovery`. Las dependencias son amplias y específicas de Samsung/Exynos; no se debe seleccionar un módulo aislado ignorando su grafo de dependencias.

El README upstream marca USB-OTG como no soportado por el dispositivo en sus comprobaciones de almacenamiento externo. Por ello FPK debe tratar OTG como no validado, aunque existan controladores USB Host en el inventario.

## 6. Diferencia entre las ramas de plataforma

- `android-14.1` declara `PLATFORM_VERSION := 14`.
- `android-16` declara `PLATFORM_VERSION := 16.0.0`.

Ninguna rama es, por su nombre, una base Android 15 exacta. Ambas son referencias upstream útiles para comparar el device tree; no se deben mezclar sus prebuilts o valores de BoardConfig sin validación contra el firmware A356EXXU4BYDC.


## 6A. Contraste con los headers reales del firmware A356EXXU4BYDC

El artefacto Step 3 del firmware de referencia registra:
- `recovery.img`: Android boot header v2, page size **4096**, kernel de 38,246,912 bytes, ramdisk de 32,874,289 bytes y DTB de 239,308 bytes.
- `vendor_boot.img`: header v4, page size **4096**, dos vendor ramdisk entries y DTB de 239,308 bytes.
- Product name del recovery: `SRPWK07A004`.
- Metadata del header: OS version 13.0.0 y patch 2025-04; son metadatos del artefacto recovery, no la versión del sistema instalado.

Comparación con los BoardConfig upstream:
- `android-14.1`: `BOARD_KERNEL_PAGESIZE := 4096`; coincide con el page size observado en recovery y vendor_boot.
- `android-16`: `BOARD_KERNEL_PAGESIZE := 16384`; no coincide con los headers del firmware de referencia.

Esto hace que `android-14.1` sea la referencia de empaquetado más cercana al firmware auditado. No prueba que sus prebuilts sean compatibles ni convierte Android 14.1 en una base Android 15 exacta.

## 6B. Otros desajustes que impiden copiar el árbol upstream sin adaptar

- `twrp_a35x.mk` declara `PRODUCT_MODEL := SM-A356B`, mientras que el objetivo FPK aquí es SM-A356E.
- Los valores de densidad, brillo y frecuencia de pantalla difieren entre ramas: deben contrastarse con los nodos y propiedades del firmware A356EXXU4BYDC.
- El árbol incluye prebuilts `Image`, `dtb.img` y `dtbo.img`; no se deben aceptar por nombre o tamaño. Se requieren hashes y correspondencia de kernel/build/DTB/DTBO con el firmware exacto.
- El product name `SRPWK07A004` del recovery stock debe conservarse como dato de procedencia, no confundirse con el nombre de modelo comercial.

## 7. Decisión técnica para FPK SHRP 15

1. Mantener el fstab stock como evidencia histórica, no como plantilla única.
2. Usar el fstab TeamWin A35X como referencia estructural de particiones y parámetros declarados por Vendor.
3. No copiar el BoardConfig upstream tal cual: crypto está desactivado y hay flags de desarrollo inseguros.
4. Obtener y verificar los binarios reales del firmware de referencia y la fuente Samsung Android 15.
5. Comparar kernel, DTB/DTBO, módulos, dependencias y bibliotecas por hash/ABI/build-id antes de decidir qué es reutilizable.
6. Mantener la autenticación y gestión de claves dentro de las interfaces legítimas del sistema; no extraer claves protegidas ni modificar userdata.
7. No declarar descifrado, OTG ni arranque funcional sin evidencia específica.


## 8A. Resultados nuevos del artefacto FPK Recovery Analyzer Step 3 — run #23

Artefacto recibido: `fpk-recovery-audit-step3-23.zip`. El informe registra 1,081 entradas de ramdisk, 582 módulos y 582 registros ELF/modinfo.

### Identidad ELF y vermagic

Los 582 módulos inspeccionados informan:
- `ELF64/AArch64/type-1`.
- `modinfo=ok`.
- `vermagic=5.15.153-android13-3-31153516 SMP preempt mod_unload modversions aarch64`.

Esto es evidencia directa del identificador de release/ABI declarado por los módulos. La cadena `android13` no demuestra por sí sola que el sistema instalado sea Android 13: el firmware de referencia del sistema es Android 15, y el kernel puede conservar una etiqueta de release heredada. Para determinar la correspondencia exacta se necesita comparar contra la configuración y el árbol fuente del kernel.

### Coincidencia exacta entre recovery y vendor ramdisk

Se compararon los nombres y SHA-256 de los módulos:
- Recovery ramdisk: 291 módulos.
- Vendor ramdisk 01: 291 módulos.
- Nombres comunes: 291.
- SHA-256 idéntico para los 291 pares.
- Sin módulos del mismo nombre con hash diferente.

Esto demuestra que el conjunto de módulos empaquetado en ambos ramdisks es idéntico a nivel de bytes para los 291 nombres comparados. No demuestra que todos se carguen ni que sus dependencias estén satisfechas en runtime.

### Módulos relevantes confirmados

- `tzdev.ko`: 351,112 bytes; SHA-256 `22b88716156df06adb841cb236f859b6e69149dd9d9ed6c9f0b37141172a50ff`.
- `ufs-exynos-core.ko`: 374,560 bytes; SHA-256 `adb425851ad714bf064d67a0342b4b8767217ad3e95442e12ccb4cd834c42334`.
- `goodix_ts_berlin.ko`: 1,246,048 bytes; SHA-256 `6e3d5662bb125dfcd8a5c8abe345990c2968c9830ef5fa5ffa36dfb63be1212a`.
- `xhci-exynos.ko`: 54,056 bytes; SHA-256 `5e7b6dcd2f310a424de0a416ea2abde72e1a07d08ec32bf3a804db6d6298e16a`.
- `dwc3-exynos-usb.ko`: 176,208 bytes; SHA-256 `d8fe16798ec395166aa33d2d9f2770f9f155a938d6585535879745973a093feb`.

### Qué no aparece en el inventario por nombre

No se encontraron módulos separados llamados `f2fs`, `fscrypt`, `dm-crypt` o `keymint`. Esto no permite concluir que esas funciones falten: pueden estar integradas en el kernel o implementadas en otros componentes. La auditoría sigue sin incluir el `.config` exacto del kernel.

### Estado actualizado de la evidencia

1. Los módulos de recovery y vendor comparten exactamente el mismo conjunto de 291 binarios.
2. El vermagic de todos los módulos coincide entre sí, pero aún falta contrastarlo con el release del kernel exacto y su `Module.symvers`.
3. La presencia de `tzdev.ko` y módulos TUI confirma componentes de interfaz con el entorno seguro; no confirma que KeyMint ni la gestión de claves FBE estén disponibles en recovery.
4. La configuración del fstab Vendor sigue siendo referencia de parámetros, no prueba de descifrado.
5. No se extrajeron ni manipularon claves; la inspección es de metadatos públicos de módulos.

## 8. Evidencia que falta

- Binarios ELF reales de los servicios y bibliotecas necesarios del firmware A356EXXU4BYDC.
- Kernel config correspondiente al kernel de esa versión y su relación con los módulos del firmware.
- Metadatos ELF, vermagic, símbolos y dependencias de los módulos frente al kernel exacto.
- Compatibilidad de los componentes de seguridad con el entorno de recuperación.
- Pruebas observacionales de montaje/autenticación que no alteren userdata.

## Referencias

- Samsung device update page: https://doc.samsungmobile.com/SM-A356E/029545240312/eng.html
- TWRP A35 device page: https://twrp.me/samsung/A35.html
- TWRP A35 downloads: https://dl.twrp.me/a35x/
- TeamWin A35X device tree: https://github.com/TeamWin/android_device_samsung_a35x


## 8B. Revisión del artefacto Step 3 — run #24 (29-12-2026)

Artefacto recibido: `fpk-recovery-audit-step3-24.zip`. Se inspeccionaron directamente los 19 archivos del ZIP. El paquete contiene informes e inventarios, no los payloads completos del firmware.

### Procedencia e inventario del archivo original

El informe Step 1 vuelve a registrar:
- `Resources.zip`: 1,430,206,482 bytes.
- SHA-256 declarado: `129b828b951977d20fe5c761bab8a717c632735aa38301c27e22759e28d367db`.
- 24 entradas en el inventario exterior.
- `vendor.zip.lz4`: identificado como candidato, pero su tipo figura como `UNKNOWN` y no hay extracción automática documentada.
- `vendor_dlkm.img.lz4`: identificado como EROFS con extracción completada.

El informe Step 2 sí conserva contenido seleccionado de `vendor.zip.lz4!/etc/fstab.s5e8835`. Por tanto, la configuración fstab de Vendor ya está disponible como evidencia textual, pero los binarios, bibliotecas y servicios de Vendor no están incluidos en el ZIP #24 y no pueden recuperarse desde ese informe.

### Fstab Vendor: decisión de integración

El fstab de Vendor declara:
- Particiones lógicas `system`, `vendor`, `system_dlkm`, `vendor_dlkm`, `product` y `odm`, con variantes EROFS/F2FS/ext4 donde se especifican.
- `/metadata` como ext4.
- `/data` como F2FS con `inlinecrypt`, `fileencryption`, `metadata_encryption` y `keydirectory`.
- Entradas de almacenamiento extraíble administradas por vold para USB y SD/MMC.

Esto permite utilizar el fstab de Vendor como referencia de topología y opciones declaradas. No autoriza a copiarlo sin adaptación al recovery: deben verificarse los nombres de dispositivos, flags de fs_mgr, el contexto de primera etapa y la disponibilidad real de servicios. La entrada de almacenamiento USB en fstab tampoco prueba que USB Host/OTG funcione en recovery.

### Límite de extracción y siguiente insumo requerido

El ZIP #24 no contiene `vendor.zip.lz4`, `vendor.img`, `super.img` ni el contenido extraído de las particiones Vendor. Tampoco contiene la fuente del kernel Samsung, su `.config`, `Module.symvers` ni un árbol de prebuilts completo. No es posible generar honestamente un inventario de ELF/build-id de Vendor, ni una lista de bibliotecas integrable, usando solo estos reportes.

Para completar esa fase se requiere el `Resources.zip` original (o, como mínimo, el payload exacto `vendor.zip.lz4` y las imágenes pertinentes), además del paquete de código fuente Samsung correspondiente a SM-A356E y al kernel objetivo. No se debe sustituir esta evidencia por nombres inferidos o archivos de otra versión.

### Estado de trabajo después del #24

- **Hecho:** lectura directa de los 19 archivos del informe #24.
- **Hecho:** fstab Vendor disponible en texto desde Step 2 y comparado con recovery.
- **Hecho:** clasificación de `vendor.zip.lz4` como `UNKNOWN` en el primer analizador.
- **Hecho:** extracción EROFS documentada para `vendor_dlkm.img.lz4`.
- **Pendiente:** extraer e inventariar los payloads reales de Vendor.
- **Pendiente:** verificar ABI de kernel con fuente, config y `Module.symvers`.
- **Pendiente:** seleccionar e integrar binarios/bibliotecas compatibles en el ramdisk FPK.
- **Pendiente:** compilar y validar el recovery en hardware.

No se declara recovery completo, descifrado funcional ni compatibilidad de arranque a partir de este informe.


## 8C. Aclaración de versión del firmware: Android 15 con Vendor base Android 13

La ficha oficial de actualización de Samsung para SM-A356E identifica `A356EXXU4BYDC` como Android 15 / One UI 7, con parche 2025-04-01. La ficha de firmware consultada también identifica API 35 para el sistema y `AP3A.240905.015.A2.A356EXXU4BYDC` como build de Android 15, mientras reporta `Vendor base: Android 13` y kernel `5.15.153-android13-3-31153516`.

Por tanto, los valores `ro.vendor.build.version.release=13`, `ro.vndk.version=33` y la cadena `android13` del vermagic no contradicen por sí solos que el sistema objetivo sea Android 15. Son consistentes con una base Vendor/kernel Android 13 conservada bajo una actualización de sistema Android 15. Esta explicación queda respaldada por la información de versión del firmware, pero la compatibilidad binaria aún debe comprobarse con la fuente/configuración exacta del kernel.

Fuentes:
- Samsung device update page: https://doc.samsungmobile.com/SM-A356E/029545240312/eng.html
- Firmware metadata for A356EXXU4BYDC: https://samfrew.com/download/Galaxy__A35__5G__/sy0y/MXO/A356EXXU4BYDC/A356EOWO4BYDC

Esta aclaración reemplaza la interpretación provisional de la sección 8B: la diferencia Android 15 (system) / Android 13 (vendor base) no debe tratarse como una anomalía por sí sola.


## 8D. Auditoría adicional de configuración Vendor preservada en Step 2 — run #26

Artefacto recibido: `fpk-recovery-audit-step3-26.zip`. Se compararon los 19 miembros internos con el artefacto #24: los nombres y SHA-256 de todos los miembros coinciden. El ZIP #26 no aporta diferencias respecto al #24, pero la lectura dirigida de `selected-configs-step2.txt` permite documentar de forma más precisa varios archivos de configuración cuyo contenido sí está preservado en el informe Step 2.

### 1. FBE y topología de almacenamiento

El contenido de `vendor.zip.lz4!/etc/fstab.s5e8835` confirma:
- `/data` sobre F2FS, con `inlinecrypt`.
- `fileencryption=aes-256-xts:aes-256-cts:v2+inlinecrypt_optimized+wrappedkey_v0`.
- `metadata_encryption=aes-256-xts:wrappedkey_v0`.
- `keydirectory=/metadata/vold/metadata_encryption`.
- `/metadata` sobre ext4 y marcado para primera etapa.
- Particiones lógicas de sistema y vendor con alternativas de filesystem declaradas en fstab.
- Dispositivos USB y SD/MMC declarados como almacenamiento administrado por vold.

Este es contenido de configuración Vendor preservado textualmente, no una prueba de que recovery tenga los servicios, bibliotecas o permisos necesarios para montar /data. No se deben copiar las entradas completas al fstab de recovery sin adaptar y revisar el contexto de arranque.

### 2. Servicios de seguridad declarados por Vendor

Los archivos de init preservados contienen declaraciones explícitas:

**KeyMint**
- Archivo: `vendor.zip.lz4!/etc/init/android.hardware.security.keymint-service.rc`.
- Servicio: `vendor.keymint-default`.
- Ejecutable declarado: `/vendor/bin/hw/android.hardware.security.keymint-service`.
- Clase: `early_hal`.
- Usuario/grupo: `system`, grupo adicional `drmrpc`.
- El mismo RC prepara `/data/vendor/keymaster` en `post-fs-data`.

**Gatekeeper**
- Archivo: `vendor.zip.lz4!/etc/init/android.hardware.gatekeeper@1.0-service.rc`.
- Servicio: `vendor.gatekeeper-1-0`.
- Ejecutable declarado: `/vendor/bin/hw/android.hardware.gatekeeper@1.0-service`.
- Interfaz HIDL declarada: `android.hardware.gatekeeper@1.0::IGatekeeper/default`.
- Prepara `/data/vendor/gatekeeper` en `post-fs-data`.

**Samsung VaultKeeper**
- Archivo: `vendor.zip.lz4!/etc/init/vaultkeeper_common.rc`.
- Servicios declarados: `vaultkeeper` y `vaultkeeper_hal`.
- Ejecutables declarados: `/vendor/bin/vaultkeeperd` y `/vendor/bin/vendor.samsung.hardware.security.vaultkeeper@2.0-service`.
- Se inician en `late-fs`.

El manifiesto VINTF Vendor también declara interfaces KeyMint y Gatekeeper, y el manifiesto específico de VaultKeeper declara `vendor.samsung.hardware.security.vaultkeeper/ISehVaultKeeper/default`.

**Límite importante:** estas declaraciones demuestran que el firmware normal incluye configuración para esos servicios. No demuestran que los ejecutables y sus bibliotecas estén en el ramdisk recovery, que puedan arrancar en ese entorno, ni que recovery tenga integración funcional con la autenticación del dispositivo. La existencia de servicios en Vendor no autoriza a copiar ni ejecutar esos componentes en recovery sin un análisis de dependencias y compatibilidad.

### 3. USB: separar Gadget de Host

El contenido de `vendor.zip.lz4!/etc/init/init.s5e8835.usb.rc` crea funciones bajo `/config/usb_gadget/g1`, prepara FunctionFS para ADB/MTP/PTP y configura el UDC mediante la propiedad `sys.usb.controller`. Esto es evidencia de configuración USB Gadget (el teléfono actuando como dispositivo USB).

El fstab también declara rutas USB administradas por vold, pero esa línea por sí sola no prueba que el controlador Host, la alimentación, Type-C y el montaje de almacenamiento externo estén funcionales en recovery. Se mantiene OTG como no validado hasta disponer de evidencia específica de runtime.

### 4. Init de plataforma y dependencias

El archivo `vendor.zip.lz4!/etc/init/init.s5e8835.rc` contiene acciones de plataforma, incluyendo llamadas a `/vendor/bin/modprobe` para módulos de Vendor DLKM y rutas de módulos Vendor. Esto refuerza que la inicialización normal depende de binarios y módulos que no pueden darse por presentes en el recovery solo porque aparezcan en el inventario del ramdisk.

Para FPK se requiere una matriz de dependencias separada por contexto:
- Primera etapa / init de recovery.
- Servicios propios del recovery.
- Módulos necesarios para pantalla, almacenamiento y entrada.
- Servicios del sistema Android que no deben iniciarse en recovery por defecto.

No importar íntegramente los RC de arranque normal al ramdisk recovery.

### 5. Próxima fase de análisis estático

Con los textos preservados ya se pueden definir objetivos concretos para la extracción real de Vendor:
1. Localizar y verificar los ELF correspondientes a los ejecutables KeyMint, Gatekeeper y VaultKeeper declarados.
2. Resolver sus dependencias dinámicas, bibliotecas, manifiestos y contextos SELinux.
3. Comparar esos componentes con lo que realmente existe en recovery y con los servicios que recovery puede soportar.
4. Auditar los scripts de carga de módulos y sus rutas sin ejecutarlos.
5. Mantener fstab, servicios y binarios como capas independientes; la presencia de una declaración no sustituye la comprobación del payload.

El contenido de Step 2 permite identificar los nombres y rutas que deben buscarse en el payload original, pero no sustituye a los archivos ELF que faltan. No se declara descifrado funcional ni se modifica userdata.
