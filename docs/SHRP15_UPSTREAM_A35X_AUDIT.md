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
