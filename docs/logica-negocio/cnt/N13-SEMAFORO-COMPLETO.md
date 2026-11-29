# N-13 — Semáforo `/prdo/controlCierre` completo

Equipo omen-saa-1 · 2026-11-28 · lote 43, versión de producción (auditoría §3.2 N-13, filas A10, A22, I28 e I29). Base: `ear/siguiente` (motor del B17 de producción, `EstructuraReporteServiceImpl` sobre `CNT.CRRP`; no la C19b). Todos los controles son de **solo lectura**, cada uno en su `REQUIRES_NEW` (`ControlSemaforoCompletoService`), en **ERROR** cuando difieren y en **ADVERTENCIA «No se pudo medir»** (nunca OK) cuando falta algo para medir.

## 1. Controles nuevos
| Código | Qué compara | Fuente |
|---|---|---|
| `ESFO_VS_B17` | Cada renglón del estado de situación de `/esfo` (y del de resultados, si se configura) = su total del B17 del mes | `EstadoFinancieroOficialService.datos` y el B17 preliminar de `EstructuraReporteService.generar` (el mismo de L-7 y de `/esrp/archivo`) |
| `FLUJO_VS_B17` | Caja final del flujo **indirecto** (FE51) = caja final del **directo** (saldo final del último mes) = **grupo 11 del B17** | `FlujoEfectivoService.generar` (C38, preliminar, con directo) — no se recalcula nada; además falla si el generador trae controles propios en ERROR |
| `CPRM_VS_B17_G42` | CPRM (total aportes del resumen C47) = renglón **21** del B17 = **G42** (saldos patronal + personal + voluntario + rendimiento) | `ResumenFinancieroCarteraService.armar` (C47) sobre la última ejecución `RPR.EJCC` del mes; B17; `RPR.CG42` |
| `CCPM_VS_B17_G48` | CCPM (total cartera bruta del C47) = **13 − 1399** del B17 = **G48** (por vencer + vencido) | ídem con `RPR.CG48` |
| `REGULARIZAR_SIN_NOVEDAD` | **Existía** (ADVERTENCIA); ahora ERROR y **por valor** | `SeguimientoNovedadServiceImpl.controlesCierre` |

### Los que ya existían (no se duplican)
`B17_21_VS_G42` (2.1 **contable** = G42), `B17_13_VS_G48` (cartera bruta **contable** = G48), `B17_1399_VS_G48` y `B17_1399_VS_G48_TIPO` (provisión), `B17_OFICIAL` (integridad del archivo), `B17_SALDOS_NEGATIVOS`, `APORTES_21_VS_MODULO`. Las nuevas **no repiten** esas comparaciones: agregan el lado que faltaba (CPRM/CCPM, que son informes, y el **B17 generado**, no la contabilidad directa). **CJBM = G44 no se agregó**: no hay en el rubro 250 una cuenta de jubilación que haga de relación contable; solo existe el control de C47 línea por línea. Si el contador define la cuenta, es un `CJBM_VS_B17_G44` igual a los otros dos.

## 2. `ESFO_VS_B17`: qué se puede comparar
`/esfo` (`EstadoFinancieroOficialServiceImpl.datos`) **sí** permite comparar renglón a renglón: devuelve filas por cuenta (`1.1.01.05`) con el valor en la columna C, en el signo de la naturaleza —el mismo del B17—, y el B17 usa el código de la cuenta sin puntos (`110105`). Se comparan los códigos de hasta **6 dígitos** (el nivel máximo de `/esfo`) que están en los dos lados, con prefijo 1, 2 y 3 (situación) y 4 y 5 (resultados). Un renglón del B17 con valor que el estado no trae cuenta como diferencia; una fila del estado sin renglón en el B17 solo se cuenta (informativo). **Limitaciones**:
- Necesita el **código alterno** del reporte de situación, que no está guardado en ninguna parte: propiedades de sistema **`saa.esfo.alternoSituacion`** y, opcional, **`saa.esfo.alternoResultados`**, sin valor por defecto. Sin ellas: ADVERTENCIA «No se pudo medir».
- El estado de resultados de `/esfo` con la acumulación por defecto puede no ser el año a la fecha del B17: es la parte menos segura; por eso solo corre si se configura.
- `datos()` usa el motor de balances, que **graba en la tabla temporal** `TempReportes` y la borra al terminar (`removeBySecuencia`). Está en `REQUIRES_NEW` para no tocar la transacción del semáforo, pero **no es estrictamente solo lectura**.
- Se comparan los renglones agregados por cuenta: donde la regla de `CNT.CRRP` junte cuentas de forma distinta a su prefijo, saldrá como diferencia (que es lo que se quiere ver).

## 3. `REGULARIZAR_SIN_NOVEDAD` por valor y en ERROR
Antes: ADVERTENCIA, contaba asientos sin novedad vinculada y **solo si el mes ya tenía novedades**. Ahora: siempre se mide; se suma el **monto** de cada asiento activo del mes a las cuentas por regularizar sin novedad (Σ |debe − haber| de sus líneas en esas cuentas, `VNNV` activo = tiene novedad); `valor` = ese total; ERROR si es > 0, con el total y la lista (asiento, código, monto) de los 20 mayores. **Efecto en el C25**: el control «hay novedades cargadas» (`NOVEDADES_BORRADOR`) no cambia; sí desaparece la condición `total > 0`, así que un mes sin ninguna novedad pero con partidas por regularizar **ahora sale en ERROR** (antes no se medía). El candado del cierre (`saa.cierres.candadoCierre`) trata todo control en ERROR como falla: con el candado encendido, el cierre de ese mes exige explicar las partidas o una excepción del candado (C51). La línea de C25 doc §14 («REGULARIZ… ADVERTENCIA») queda desactualizada por esto.

## 4. Efecto en el candado y costo
- **Candado (C51)**: `CandadoCierreContableServiceImpl` bloquea con todo control en ERROR del semáforo; los cuatro controles nuevos y el `REGULARIZAR_SIN_NOVEDAD` ahora cuentan. Los «No se pudo medir» son ADVERTENCIA y no bloquean.
- **Costo**: cada llamada de `controlar()` genera el B17 preliminar varias veces (L-7, `ESFO_VS_B17`, `FLUJO_VS_B17`, CPRM/CCPM) y el flujo completo. Es el precio de usar los mismos generadores sin recalcular; si pesa, se puede compartir el B17 entre controles.

## 5. Aceptación (NO corre aquí; la corre el cuadre)
Julio v9 debe dar los mismos resultados que el cuadre integral (102 ✅): `ESFO_VS_B17` OK con las propiedades configuradas, `FLUJO_VS_B17` con las tres cifras en **4.838.564,84**, `CPRM_VS_B17_G42` y `CCPM_VS_B17_G48` OK con las ejecuciones de informes y G del mes, y `REGULARIZAR_SIN_NOVEDAD` OK con las novedades del re-proceso. Lo que el cuadre integral compara y no está acá (CJBM) queda fuera.

## 6. Archivos
Nuevos: `cnt/service/ComparacionesSemaforo.java` (comparaciones puras), `cnt/service/ControlSemaforoCompletoService.java`, `cnt/serviceImpl/ControlSemaforoCompletoServiceImpl.java`, este doc, `src/test/java/.../cnt/service/ComparacionesSemaforoPruebas.java` (16), `tools/pruebas/correr-pruebas-n13.sh`. Modificados: `ControlCierreServiceImpl` (llama a los tres métodos), `SeguimientoNovedadServiceImpl` (`REGULARIZAR_SIN_NOVEDAD`). Sin DDL.

## 7. No verificado
Nada corrió contra base ni WildFly. Faltan: los códigos alternos de `/esfo` (propiedades); que los valores de `/esfo` y del B17 tengan el mismo signo en todas las cuentas (el estado suma `pasivo + patrimonio + resultado = activo`, así que pasivo y patrimonio van positivos como en el B17, pero las provisiones y depreciaciones no se probaron); que el último mes del flujo directo sea el saldo final correcto cuando el período cruza el cierre del ejercicio; que el B17 traiga 21, 13 y 1399 con esos códigos en producción; que el C47 arme sus totales con los grupos «9.» y «4.» y los conceptos «Total aportes» y «Total cartera bruta» (se buscan por prefijo); que `FE51` sea la caja final en el formato de producción; y la consulta nueva de `REGULARIZAR_SIN_NOVEDAD` (cambia el SELECT para sumar el monto).
