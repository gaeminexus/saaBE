# N-6 — Cuentas individuales: prelación de aportes, recupero de un pago indebido y reverso de aportes del cobro

Equipo omen-saa-1 · 2026-11-28 · lote 46, versión de producción (auditoría §3.2 N-6, filas E01, E03 y D12). Base: `ear/siguiente`. **(a) y (c) están hechos; (b) NO**: la D-251 no está en `cuadreSuper/01-seguimiento/DECISIONES-Y-PARTIDAS.md` ni en ningún `.md` del cuadre (búsqueda de «D-251» en todo `F:\work\cuadreSuper`: sin resultados), y el asiento del recupero no se inventa. Ver §3.

## 1. (a) Prelación cesantía personal → jubilación personal y rechazo de rendimientos
**Tipos** (verificados en el código y en `MAPEO-CUENTAS-TIPO-APORTE.md`): `TPAPCDGO` **11 = cesantía personal**, **9 = jubilación personal** (los mismos de la carga Petro: `TIPO_APORTE_CESANTIA`/`TIPO_APORTE_JUBILACION`). **Rendimiento** = familia **`RE`** en `CRD.TPAP.TPAPCSBC` (`TipoAporte.codigoSBS`): 24, 12, 15, 19, 20, 16, 18, 17 y el 10, que está mal nombrado «JUBILACION PERSONAL» pero es `RE`. El cruce contable (`aux1ParaTipoAporte`) solo tiene línea para 9, 11, 2, 13, 14, 21, 22 y 23; un tipo `RE` hoy **falla al final**, ya movidas las cuotas.
**Qué se hizo** (`ProcesoPagoPrestamoServiceImpl`, clase pura `PrelacionAportesPago`):
- `validarDesgloseAportes` rechaza al validar, **antes de mover nada**, todo tipo de familia `RE` (`DESGLOSE_INVALIDO: … es un rendimiento y no se puede consumir`). Es el validador compartido: alcanza también al abono a capital con aportes y a la condonación, donde un tipo `RE` tampoco se podía contabilizar.
- **Armado por prelación**: `SolicitudPagoConAportes.valorFaltante` (nuevo, opcional). Sin `aportes` y con `valorFaltante`, `pagarConAportes` arma el desglose con **cesantía personal primero (hasta su saldo) y jubilación personal después**; si entre las dos no alcanza: `SALDO_APORTES_INSUFICIENTE` con los dos saldos. Nunca arma rendimientos.
- **Desglose explícito**: se respeta como viene (más el rechazo de rendimientos). La prelación estricta sobre un desglose explícito (no pedir jubilación mientras la cesantía tenga saldo sin consumir) queda tras la propiedad **`saa.pagoAportes.prelacionCesantiaEstricta`, apagada por defecto**. Motivo: puede chocar con operaciones que hoy eligen jubilación a propósito (cruces D-079 del re-proceso, retiro voluntario, pagos del garante); el árbitro decide si se enciende.
- Hoy el sistema **no** reordena por sí solo un desglose explícito: no había «otro orden» que corregir en el código, solo la libertad de quien arma el desglose.

## 2. (c) El reverso de un cobro anula los aportes que creó
`CobroCreditoServiceImpl.reversarLineasProcesadas` (~668-686) **ya** llama a `AporteService.reversarAporte` por cada línea con `PagoAporte` (REGISTRO_APORTE y las líneas de aporte del COBRO_MIXTO; el vínculo es el mismo PGAP ← DCBC del C53). El defecto estaba **dentro de `reversarAporte`** (`AporteServiceImpl`): creaba una fila contraria con glosa «REVERSO APORTE …» y dejaba el **original vigente** (`APRTIDST` ≠ 0) con su PGAP sin asiento (el del cobro quedó anulado): el control A del C53 (`APORTES_SIN_ASIENTO`) lo seguía viendo, y la contra no llevaba la marca de `AporteVigenteSql`. Cambios:
- El original queda marcado **reversado, `APRTIDST = 0`**, y la contra lleva en la glosa **`reverso APRT <id>`** (tipo de movimiento 5 y estado 4 ya los tenía): el par sale de las lecturas de aportes vigentes (`AporteVigenteSql`: G42, CPRM, C53), exactamente como el par que deja el reproceso de carga Petro. El saldo del partícipe (suma neta) no cambia.
- Un aporte ya reversado no se reversa dos veces (antes era posible).
- Misma regla para el otro llamador de `reversarAporte` (`RecepcionValorSeguroServiceImpl`).
- La contabilidad del aporte sigue yendo con el reverso del cobro (anulación del asiento definitivo, como antes); no se tocó.

## 3. (b) Recupero de pagos duplicados o sin sustento (D-251) — N-6b
**La regla (D-251, 28-nov; D-246 la fecha; D-256 igual para devoluciones de cobros en exceso):** se **debita** de la cuenta individual del partícipe —**cesantía personal si tiene saldo, si no alcanza jubilación personal**—, **siempre con el aporte NEGATIVO en el módulo además del asiento**, nunca solo contable. El signo es negativo: **resta** de la cuenta individual. **No** va por aquí el caso D-250 (6298: cesantía ya en cero, el partícipe devuelve el dinero): ese es cuenta por cobrar (D 1.4.90.15.09 / H 1.4.90.90.05), y esta operación lo **rechaza** en vez de dejar la cuenta negativa.
**El asiento que tomó el cuadre en agosto** (`REGULARIZACION-AGOSTO-EJECUCION.md`, `sql/def9-23`/`def9-24` y `lotes/v9/asientos-manuales-2026-08-d246-devoluciones-2.csv`): **D 2.1.01.05.01** (aportes personales cesantía, tipo 11) y/o **D 2.1.02.05.01** (aportes personales jubilación, tipo 9) **/ H 1.4.90.90.05** (cuentas por regularizar); en el módulo, un APRT por tipo con valor negativo, `APRTIDST = 4`, `APRTTPMV = 4`, fechado el 1-ago-2026, con la marca en la glosa. El SAA lo reproduce **sin números de cuenta**: el débito va a la **cuenta de pasivo del tipo (`CRD.CTAP.cuentaPasivo`)** y la contrapartida sale de una línea de plantilla.
**Operación**: `POST /rest/aprt/recuperarPagoIndebido` (`AporteRest`, cuerpo `SolicitudRecuperoPagoIndebido`; `RecuperoPagoIndebidoService`):
| Campo | |
|---|---|
| `idEmpresa`, `idEntidad`, `valor`, `fecha`, `usuario` | obligatorios (la fecha es la del aporte negativo y la del asiento; D-246: 2026-08-01 para los de agosto) |
| `motivo` | obligatorio |
| `referencia` | obligatoria: préstamo, cobro u operación del pago indebido; **llave de idempotencia por partícipe** |
| `alternoPlantillaContrapartida`, `auxContrapartida` | opcionales; por defecto la plantilla **40, papel 3** (`CONTRA_PASIVO_DEUDOR` = 1.4.90.90.05, cuentas por regularizar) |
| `simular` | por defecto **true** |
- **Reparto**: la misma prelación de (a) (`PrelacionAportesPago.desglosePorPrelacion`): cesantía personal (11) hasta su saldo, el resto de jubilación personal (9); si entre las dos no alcanza, `SALDO_APORTES_INSUFICIENTE` con los dos saldos.
- **Efectos (simular = false)**: bloquea al partícipe y revalida el saldo (`consumirAportes`), crea los **APRT negativos vigentes** (lo leen la G42, el CPRM y el C53: pasan `AporteVigenteSql`) con su **PGAP** (con el número del asiento), genera el **asiento** (D 2.1 de cada tipo / H contrapartida) y devuelve `idAsiento`, `aportes`, `deCesantia`, `deJubilacion` y las `lineas`.
- **Idempotente por referencia**: marca `[RECUPERO D-251 ref=<referencia>]` en la glosa del APRT; una segunda corrida devuelve `yaRegistrado = true` con los aportes y no graba.
- **No corre con período cerrado**: `validarMovimientoCartera` y `validarContableAbierto` de la fecha.
- **El único camino del negativo**: `AporteService.saveSingle` y `registrarAporte` siguen rechazando valores negativos; no se tocaron.
- Los 2.1 salen por CTAP, así que **2.1 contable = módulo**: el C53 (`APORTES_21_VS_MODULO`) queda en OK porque asiento y APRT mueven lo mismo en la misma cuenta del tipo.

## 4. Aceptación (NO corre aquí; la corre el re-proceso)
- **Faltante de cuota de prueba** (`valorFaltante` sin `aportes`): consume primero cesantía personal (11); solo si no alcanza, jubilación (9); un tipo `RE` en el desglose se rechaza al validar, sin mover cuotas.
- **Recupero (b)**: un recupero de prueba resta primero de la cesantía personal (y de la jubilación solo si no alcanza); el asiento D 2.1 del tipo / H contrapartida cuadra; el C53 da OK (2.1 = módulo); correrlo dos veces con la misma referencia no duplica (`yaRegistrado`).
- **Reverso de un cobro con aporte**: el APRT del cobro queda con `APRTIDST = 0`, su contra lleva «reverso APRT <id>», y el C53 (`APORTES_SIN_ASIENTO`, `APORTES_21_VS_MODULO`) da OK después del reverso.

## 5. Archivos
Nuevos: `crd/service/PrelacionAportesPago.java`, `crd/service/RecuperoPagoIndebidoService.java`, `crd/serviceImpl/RecuperoPagoIndebidoServiceImpl.java`, `crd/service/dto/SolicitudRecuperoPagoIndebido.java` y `ResultadoRecuperoPagoIndebido.java`, este doc, `src/test/java/.../crd/service/PrelacionAportesPagoPruebas.java` (15), `tools/pruebas/correr-pruebas-n6.sh`. Modificados: `ProcesoPagoPrestamoServiceImpl` (`pagarConAportes`, `validarDesgloseAportes`, `exigePrelacionCesantia`), `SolicitudPagoConAportes` (`valorFaltante`), `AporteServiceImpl.reversarAporte`. Sin DDL.

## 6. No verificado
Nada corrió contra base ni WildFly. Faltan: que ningún flujo vivo consuma tipos `RE` por `validarDesgloseAportes` (el cruce contable no los admite, así que no debería); que las lecturas que filtran solo `estado <> 0` (`selectTipoAporteUltimoAnteriorA`, `selectFechaPrimerAporteVigente`, `selectVigentesLegadoPorGlosaCarga`) no cambien de resultado al quedar el original reversado (excluyen justo lo reversado); el comportamiento del control A del C53 tras el reverso con datos reales; y la regla (b).
