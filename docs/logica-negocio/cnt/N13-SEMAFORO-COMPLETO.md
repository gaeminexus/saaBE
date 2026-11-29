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

## 9. Pensiones y bancos contra la conciliación (lote 48: se enganchan los controles del equipo 2)
- **`PGPC_SIN_DEBITO_FONDO`** (grupo PENSIONES; N-7): `ControlPensionFondoService.pgpcSinDebitoDeFondo(empresa, anio, mes)` (crd, REQUIRES_NEW, solo lectura). **ERROR** si hay algún PGPC devengado sin su débito de fondo (aporte tipo 23), con la cantidad, el valor y hasta 10 ejemplos; OK si no; **ADVERTENCIA «No se pudo medir»** si el servicio falla. Va siempre (sin propiedad).
- **`BANCO_<cuenta>` contra la conciliación cerrada** (N-9): `ControlBancosConciliacionService.evaluar(empresa, anio, mes)` (tsr, REQUIRES_NEW, solo lectura). **Detrás de la propiedad `saa.bancos.semaforoContraConciliacion`, APAGADA por defecto**: apagada, `controlesBancos` compara contra el saldo final del extracto como siempre. Encendida: `ERROR_DIFERENCIA` → ERROR; `SIN_CONCILIACION_CERRADA` → **ADVERTENCIA** («sin conciliación cerrada del mes», para que el candado no bloquee un mes aún sin conciliar); `OK` → OK. Si `saldoContable` (cierre de la conciliación: mayorizado + asientos posteriores) y `saldoContableControl` (suma por `DTASCNTA`) difieren en una cuenta, el detalle agrega «Diferencia entre saldo mayorizado y saldo por asientos: X» (hallazgo). Si el servicio no puede medir, se cae al criterio de siempre.
- **Para el pase**: propiedad `saa.bancos.semaforoContraConciliacion` (apagada hasta que las conciliaciones del mes estén cerradas a tiempo en producción). Con el candado de cierre (C51), el nuevo `PGPC_SIN_DEBITO_FONDO` en ERROR bloquea el cierre contable del mes salvo excepción.
- No verificado: nada corrió contra base; el detalle por cuenta de los dos controles depende de los servicios del equipo 2 tal como los entregaron.

## 10. `CJBM_VS_B17_G44` (lote 52): la cuenta de jubilados, por plantilla
- **Qué compara** (grupo `B17_G`, `REQUIRES_NEW`, solo lectura, como `CPRM_VS_B17_G42`): (1) saldo **acreedor** al corte de la cuenta de jubilados y sus hijas (asientos 1 y 3, `ASNTFCHA` anterior al día siguiente al corte); (2) total del **CJBM** = `Σ RPR.CJBM.CJBMSCJB` de la última ejecución `RPR.EJCC` del mes (`CJBMEJCC`); (3) total de la **G44** = `Σ RPR.CG44.CG44SCJB` de la última ejecución de G44 del mes (`RPR.EJRD` tipo G44, estado 1, de la `RPR.EJRC` del mes; `CG44EJRD`). Iguales con tolerancia 0,005. Las dos últimas salen de la misma fuente que arma los saldos: los APRT tipo 23 vigentes al corte (`AporteDaoServiceImpl.selectSumaSaldoCuentaJubilacionPorEntidad`, usado en `GeneracionCJBMServiceImpl` y `GeneracionG44ServiceImpl`).
- **La cuenta sale de una plantilla, nunca del código**: alterno **42** «CNT CUENTAS DE CONTROL DEL SEMAFORO» (`PlantillasContabilidad.CUENTAS_CONTROL_SEMAFORO`), papel 1 = cuenta de jubilados (2.1.02.25.01, la que usa la C47 para el tipo 23), aux2 0. Una cuenta de control nueva del semáforo va como papel nuevo en esa plantilla. Semilla `cnt/sql/417_PLANTILLA_CUENTAS_CONTROL_SEMAFORO.sql` (se detiene si el alterno existe o si la cuenta no está una sola vez como movimiento; controles antes y después; reverso comentado). Alterno reservado en `REGISTRO-RESERVAS-EQUIPOS.md` §2c.
- **Nivel**: por defecto **ADVERTENCIA** si difieren (el cuadre todavía confirma que esa cuenta iguala a la G44); con la propiedad **`saa.semaforo.cjbmNivelError=true`**, **ERROR** (y lo toma el candado del cierre, C51). Sin plantilla, sin la línea del papel 1, sin ejecución `EJCC` o sin ejecución de G44: **ADVERTENCIA «No se pudo medir»**, nunca OK.
- **Para el pase**: correr la semilla **417** antes del EAR (sin ella, el control sale «no se pudo medir», no rompe nada); la propiedad `saa.semaforo.cjbmNivelError` queda **sin valor** hasta que el cuadre confirme la cuenta.
- **Archivos**: modificados `ControlSemaforoCompletoService(Impl)`, `ComparacionesSemaforo` (`estadoTresCifras`, `saldoAcreedor`), `ControlCierreServiceImpl` (lo agrega al semáforo), `PlantillasContabilidad`, la prueba `ComparacionesSemaforoPruebas` (ahora 24); nuevos la semilla 417 y esta sección.
- **No verificado**: nada corrió contra base. Que 2.1.02.25.01 sea la cuenta que iguala al total de la G44 (es lo que confirma el cuadre); que `RPR.EJRD` guarde el tipo de reporte en `EJRDTPRP` con valor `'G44'` y el estado vigente en `EJRDESTD = 1` (copiado del patrón de la G42/G48); que el saldo acreedor deba compararse con el total completo del CJBM aunque la G44 solo traiga jubilados vigentes.

### 10b. Lote 54: dos controles en vez de uno (`JUBILADOS_CUENTA_VS_MODULO` y `CJBM_VS_B17_G44`)
Lo que midió el cuadre (base v9):

| Corte | 2.1.02.25.01 | APRT tipo 23 vigente | G44 vigente |
|---|---|---|---|
| may | 4.795.445,10 | 4.795.445,10 | 4.729.142,66 |
| jun | 4.686.560,17 | 4.686.560,17 | 4.620.664,12 |
| jul | 4.581.816,07 | 4.581.816,07 | 4.476.037,23 |
| ago | 4.445.901,81 | 4.445.901,81 | 4.324.351,91 |
| sep | 4.262.062,27 | 4.262.062,27 | 4.190.398,04 |

**Regla.** La cuenta es igual al módulo al centavo. La G44 y el CJBM son menores porque solo toman entidades en estado 3, jubilado complementario (`GeneracionCJBMServiceImpl:39` y `:69`); la diferencia la hacen unas 24 entidades con saldo tipo 23 en otros estados (7 jubilado pasivo, 2 cesante, 1 activo, 5 cesante fallecido), y qué hacer con ellas lo define el negocio.
- **`JUBILADOS_CUENTA_VS_MODULO`** (nuevo, grupo `B17_G`, `REQUIRES_NEW`, solo lectura): saldo acreedor al corte de la cuenta de la plantilla 42 papel 1 (con hijas, asientos 1 y 3) contra la Σ `APRT` tipo 23 vigentes al corte (`AporteVigenteSql`, la misma lectura de la G44/CJBM), **sin filtrar por el estado de la entidad**. **ERROR** por defecto (tolerancia 0,005), lo toma el candado. Sin plantilla: ADVERTENCIA «no se pudo medir».
- **`CJBM_VS_B17_G44`** (sin cambio de nivel: ADVERTENCIA salvo `saa.semaforo.cjbmNivelError=true`): cuando difiere, el detalle agrega cuántas entidades y qué saldo tipo 23 quedan fuera de la G44, por estado de la entidad (`ENTDIDST`).
- No verificado: nada corrió contra base; `ENTDIDST` se lee directo como las constantes de `EstadoParticipeEntidad` (como `selectByIdEstado`); si el catálogo usara código alterno, los nombres de estado del detalle saldrían corridos (el control no se afecta).
