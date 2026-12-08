# Pase post-fusión de los tres frentes: solicitudes, estado y fallecimiento (omen-saa-1, 2026-11-29)

Un solo orden para el líder. **Nada de esto se ha ejecutado**: ni los scripts, ni la migración, ni las propiedades. Todo código nuevo nace con su propiedad **apagada** (apagada = igual que hoy), pero **los DDL tienen que correr antes del EAR** porque Hibernate incluye toda columna mapeada en el `SELECT`: sin ellos, tocar `CRD.PRST`, `CRD.DCBC` o las tablas nuevas da `ORA-00904`/`ORA-00942` **aunque las propiedades estén apagadas**.

Todos los scripts: sesión **interactiva** de SQL*Plus (por tubería confirma al salir), controles de bloque 0 y de después, reverso comentado y **COMMIT a mano**.

## 1. Antes del EAR: los DDL (en este orden)

| # | Script | Qué hace | Rama |
|---|---|---|---|
| 1 | `427_DDL_MODULO_SOLICITUDES.sql` | `CRD.SLPR`, `SLDT`, `SLEV`; `SLPRCDGO` en las siete hijas; `PRSTCDGO` anulable; el acta en `APPR`; la marca `NVAP.NVAPCMTE` | `omen1-solicitudes` |
| 2 | `433_DDL_PRST_FECHA_CONGELAMIENTO.sql` | `CRD.PRST.PRSTFCCG` | `omen1-fallecimiento` |
| 3 | `435_DDL_DESGRAVAMEN_FALLECIMIENTO.sql` | `CRD.DSFL` | `omen1-fallecimiento` |
| 4 | `436_DDL_CUENTA_POR_COBRAR_HEREDEROS.sql` | `CRD.CPHD`, `CRD.MVHD`, `CRD.DCBC.DCBCVLPC` (necesita el 435: FK a `DSFL`) | `omen1-fallecimiento` |
| 5 | `437_DDL_PRST_FECHA_REANUDACION.sql` | `CRD.PRST.PRSTFCRN` (su control espera que el 433 ya corrió) | `omen1-fallecimiento` |

## 2. Las semillas (antes de encender cualquier propiedad; no necesitan el EAR)

| Script | Qué siembra | Hace falta antes de |
|---|---|---|
| `430_SEMILLA_TIPOS_ADJUNTO_CESANTIA.sql` | tipos de adjunto de cesantía | `accionesCesante` |
| `431_SEMILLA_REQUISITOS_REESTRUCTURACION.sql` | requisitos de la reestructuración | `solicitudesSeparadas` (la reestructuración) |
| `432_SEMILLA_TIPOS_ADJUNTO_FALLECIMIENTO.sql` | «ACTA DE DEFUNCION», «DECISION DE CASTIGO», «AVISO AL GARANTE» | `accionFallecimiento` |
| `434_SEMILLA_EXCEDENTE_DESGRAVAMEN_Y_LINEA_PROVISION.sql` | el tipo de aporte «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» activo | `devolverPostDeceso` y el destino BENEFICIARIOS |

**⛔ Faltan las cuentas del contador y NO se pueden inventar:** la `CTAP` del tipo «EXCEDENTE…», y las líneas 89 (cuenta por cobrar a herederos) y 92 (gasto por castigo) de la plantilla 21 están **comentadas** en la 434. Sin ellas: `TIPO_APORTE_SIN_CUENTA` / `LINEA_CUENTA_POR_COBRAR_NO_CONFIGURADA` (el sistema no adivina cuentas). También el líder marca el nivel Comité (`NVAP.NVAPCMTE = 1`) y parametriza las reglas `RGAP/NVAP/UNAP` (la aprobación por niveles nunca se usó en producción).

## 3. El EAR, con **todas las propiedades apagadas**

Arranca igual que hoy. Humo de solo lectura: `GET` de préstamos, cartera y cierre sin diferencias.

## 4. Después del EAR: la migración 428

`428_MIGRACION_SOLICITUDES.sql` (rama `omen1-solicitudes`), en la **base fusionada**, con `solicitudesSeparadas` **apagada**. Lee el bloque 0 completo antes de seguir: reporta los conteos por estado (sin números fijos), los 3 idAsoprep de los rechazados, las FK, el criterio de los «nacidos en el sistema nuevo» (DEFINE `INICIO_CICLO_NUEVO`, por defecto 2026-11-09) y deja el control de cartera «antes». Al final el control «después» tiene que dar **idéntico**. El respaldo queda en `CRD.PRST_RESP_SLPR` y `CRD.DTPR_RESP_SLPR`.

## 5. El orden de encendido de las propiedades (una por vez, con humo entre una y otra)

1. **Estado** (no necesita DDL propio): `saa.crd.estadoSoloPorAcciones`, luego `saa.crd.estadosParticipeManuales` (propuesto `4,6,7`; vacío = ninguno) y `saa.crd.accionesCesante` (con la 430).
2. **Solicitudes:** tras la 428 y el marcado del nivel Comité: `saa.crd.solicitudesSeparadas`; después, `saa.crd.reestructuracionSoloCapital` (con la 431) y, si se quiere, `saa.crd.comportamientoPago.diasGracia` (valor, no interruptor: 5 por defecto).
3. **Fallecimiento, en cadena** (cada una exige las anteriores): `saa.crd.accionFallecimiento` (con 432, 433 y 435) → `saa.crd.fallecimiento.congelarPrestamos` → `saa.crd.sepelioUnico` → `saa.crd.fallecimiento.devolverPostDeceso` (con 434, su `CTAP`, y para el D18 también `saa.petro.descuentoIndebido` y `saa.petro.descuentoIndebido.tresDestinos`) → `saa.crd.fallecimiento.cuentaPorCobrarHerederos` (con 436 y las líneas 89 y 92) → `saa.crd.fallecimiento.garanteSaldoVivo` (con 437).

## 6. Lo que se prueba en la copia ANTES de encender (no lo cubre ningún test automático)

- **Tercer componente de la precancelación** (cuenta por cobrar a herederos): la imputación al capital futuro y su efecto en la cuenta de apertura y la transitoria; el asiento cuadra y anular el cobro lo reversa todo. Es el punto en mayúsculas de `API-FALLECIMIENTO-PARTICIPE.md`.
- **Fecha de los cobros del garante** (pago fechado al deceso, contable de hoy) con el **mes del deceso cerrado**: que no quede ningún asiento ni MVIC fechado en el mes cerrado.
- **Reanudación del devengo (R1):** mora e interés en el cierre y la provisión con un fallecido reanudado; la simplificación de la primera cuota después de reanudar la decide el contador.
- **Todo EJB/REST de los tres frentes:** hoy solo hay pruebas de las reglas puras; nada se ha corrido contra una base ni un servidor.
- **Qué deja de reportarse** (G48/CCPM) al cancelar un préstamo y pasar el saldo a la cuenta por cobrar: lo decide el contador, no el código.
