# Reglas de otorgamiento desde CRD.TPRQ y documentos obligatorios desde CRD.TPDJ: análisis de la fase 1 (omen-saa-1, 2026-11-30)

**Estado:** análisis y DDL propuesto. **No se programó nada** y el script `438_DDL_REGLAS_OTORGAMIENTO_TPRQ_TPDJ.sql` **no se ejecutó**. Rama `omen1-reglas-otorgamiento`, desde `origin/ear/prod-1130g`. Propiedad propuesta: `saa.crd.reglasOtorgamiento` (apagada por defecto = cero cambio).

## 0. Lo medido en el código de 1130g (base de todo lo de abajo)

- `EvaluacionOtorgamientoServiceImpl.evaluar` calcula remuneración (última PRTC), cuotas y capital de los vigentes (2, 8, 10, 11 por `esVigente`), saldo de la cuenta individual, capacidad (`PORCENTAJE_CAPACIDAD_PAGO = 0.50`) y cupo (`PORCENTAJE_CUPO_CUENTA_INDIVIDUAL = 1.0`). Los incumplimientos van a `ev.getMensajes()`. **No hay ninguna otra regla.**
- Quién bloquea con esos mensajes: `validarAlAprobar` (cualquier mensaje → `IncomeException`), `validarAlGuardar` (solo el **cupo**) y, en solicitudes, `ReglaSolicitud.errorDeCapacidad` (`CAPACIDAD_INSUFICIENTE`, se salta con la excepción del Comité). **Hoy el texto «capacidad» es el que cubre cualquier mensaje**: las reglas nuevas, al meter sus mensajes en `ev.getMensajes()`, quedan bloqueadas por el mismo camino y salvables con la misma excepción, sin tocar `errorDeCapacidad`. Ojo: `validarAlGuardar` solo mira `cupoOk`, así que una regla nueva **no** bloquea al guardar el préstamo, solo al aprobar y en la solicitud; es lo mismo que pasa hoy con la capacidad.
- `aplicaReglas` es **falso para reestructuraciones** (no pasan por el otorgamiento). Las reglas 16, 17 y 18 («refinanciamiento») y los dos requisitos 25/26 viven en ese mundo: ver la pregunta Q1.
- Operaciones de la solicitud: `OPERACION_NUEVO=1`, `NOVACION=2`, `REESTRUCTURACION=3` (`ReglaSolicitud`). **«Jubilado» no es una operación sino una condición del partícipe** (`ReglaSolicitud.condicionParticipe`); las reglas 23 y 24 se evalúan cuando el solicitante es jubilado, sea cual sea la operación.
- Valores de TPRQ: `TPRQVLRR` es `Long`. Los porcentajes están como entero (80, 40): el código los divide por 100.
- Una regla está **activa** cuando la fila con ese código alterno existe y `TPRQESTD = 1`. Sin fila o inactiva = la regla no se evalúa (y capacidad/cupo siguen con el hardcode).
- Fuentes de dato que ya existen: `aportesUltimos12Meses` (suma de aportes por mes y tipo, con `ReglaSolicitud.cuentaComoAporte`), `Participe.fechaIngresoFondo`/`fechaIngresoTrabajo`/`idEstado`/`estadoActual`/`remuneracionUnificada`, `ReglaSolicitud.fechaNacimiento` (texto en la entidad, 4 formatos) y `aniosCumplidos`, `DetallePrestamo` (`estado`, `fechaPagado`, `fechaVencimiento`, `numeroCuota`, `selectCuotasVencidasByPrestamo`), `Contrato` (CRD.CNTR: `estado`, `fechaInicio`, `fechaTerminacion`), `CxcParticipe` (CRD.CXCP), solicitudes (CRD.SLPR) y préstamos pendientes por entidad.

## 1. Regla por regla (1 a 24)

Clasificación: **IMP** = implementable; **DEF** = necesita definición de crédito; **DUP** = duplicada o no aplica.

| # | Código alterno propuesto | Valor hoy | Qué valida | De dónde sale | Aplica a | Clase |
|---|---|---|---|---|---|---|
| 1 | `CONTRATO_ACTIVO` | 1 | Que el partícipe tenga contrato activo | CRD.CNTR (`estado`, `fechaTerminacion`) | nuevo, novación | **DEF** Q2 |
| 2 | `SOLICITUD_PENDIENTE` | — | Que no tenga otra solicitud o préstamo en trámite | SLPR en estados no terminales (1 a 3 y enviadas) y PRST en `PENDIENTE_DE_APROBACION`/`GENERADO`, de la misma entidad, **excluyendo la actual** | nuevo, novación | **IMP** (Q3 sobre qué estados cuentan) |
| 3 | `MINIMO_APORTACIONES` | 6 | «Tiene 4 aportaciones; se exigen 6» | `aportesUltimos12Meses`: meses distintos con aporte | nuevo, novación | **IMP** con supuesto: meses con aporte en los últimos 12 (Q4: ¿y si son seguidos, o desde siempre?) |
| 4 | `PORCENTAJE_ENDEUDAMIENTO` | 80 | Es **la capacidad de pago**: cuota nueva + cuotas vigentes ≤ % de la remuneración | ya calculado (`capacidadPago`) | nuevo, novación | **IMP**, pero ver Q5: pasa de 50 a 80 |
| 5 | `SALDO_APORTE` | — | Sin valor ni descripción de qué compara | cuenta individual (`saldosPorEntidad`) | — | **DEF** Q6 |
| 6 | `MINIMO_MESES_TRABAJO` | 12 | Meses cumplidos desde el ingreso al trabajo ≥ 12 | `Participe.fechaIngresoTrabajo` | nuevo, novación | **IMP** (Q7: sin fecha, ¿incumple o no aplica?) |
| 7 | `SALDO_DISPONIBLE` | — | Sin valor. Probable duplicado del **cupo** | cuenta individual menos capital de quirografarios/emergentes | nuevo | **DEF** Q6 (ver §3: el cupo no tiene fila en TPRQ) |
| 8 | `CREDITOS_HEREDADOS` | — | Sin marca en ninguna tabla de «crédito heredado» | no existe dato (el fallecimiento solo toca los del fallecido) | — | **DEF** Q8 |
| 9 | `CUENTA_INDIVIDUAL_NOVACION` | — | Sin valor. Probable: la cuenta individual cubre el saldo del préstamo que se nova | cuenta individual y saldo del original | novación | **DEF** Q6 |
| 10 | `CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION` | 6 | El préstamo que se nova tiene ≥ 6 cuotas pagadas | DTPR del original: cuotas con `estado` pagada (4) y `fechaPagado`, `numeroCuota ≥ 1` | novación de quirografario | **IMP** (Q9: producto → tipo y si cuenta una cuota parcial) |
| 11 | `CUOTAS_PAGADAS_HIPOTECARIO_NOVACION` | 12 | Ídem con 12 | ídem | novación de hipotecario | **IMP** (Q9) |
| 12 | `CUOTAS_PAGADAS_PRENDARIO_NOVACION` | 12 | Ídem con 12 | ídem | novación de prendario | **IMP** (Q9) |
| 13 | `MONTO_NOVACION` | — | Sin valor. Probable: el monto nuevo ≥ saldo del original | `montoSolicitado` y saldo de capital del original | novación | **DEF** Q10 |
| 14 | `PRESTAMO_NOVACION` | — | Sin valor. Probable: que exista y esté vigente el préstamo original | `idPrestamoOriginal` | novación | **DUP** de las validaciones de `SustitucionPrestamoService`; Q10 |
| 15 | `SALARIO_NETO_NOVACION` | 80 | Cuota ≤ 80 % del **salario neto** en novación | no existe «salario neto»: solo `remuneracionUnificada` | novación | **DEF** Q5 |
| 16 | `SALARIO_NETO_REFINANCIAMIENTO` | 80 | Ídem en refinanciamiento | ídem | reestructuración | **DEF** Q1, Q5 |
| 17 | `CUENTA_INDIVIDUAL_REFINANCIAMIENTO` | — | Sin valor | — | reestructuración | **DEF** Q1, Q6 |
| 18 | `PARTICIPE_ACTIVO_INACTIVO_REFINANCIAMIENTO` | — | Estado del partícipe permitido, en refinanciamiento | `Participe.idEstado` | reestructuración | **DEF** Q1, Q11 |
| 19 | `EDAD_MAXIMA` | 81 | Edad ≤ 81 | `fechaNacimiento` + `aniosCumplidos` | todas | **IMP** (Q12: ¿edad hoy o al vencimiento del crédito?; sin fecha entendible = no se evalúa) |
| 20 | `PARTICIPE_ACTIVO_INACTIVO` | — | Estado del partícipe permitido | `Participe.idEstado` (`nombreEstadoParticipe`) | todas | **DEF** Q11 (la lista de estados que sí) |
| 21 | `CUOTAS_VENCIDAS` | — | Sin cuotas vencidas impagas en sus préstamos | `selectCuotasVencidasByPrestamo` por cada vigente (la mora ya existe) | nuevo, novación | **IMP** (Q13: ¿cero cuotas o tolera los días de gracia `saa.crd.comportamientoPago.diasGracia`?) |
| 22 | `CXC_PENDIENTE` | — | Sin valor. ¿Cuentas por cobrar del partícipe sin saldar? | CRD.CXCP no tiene saldo en dólares utilizable (`saldoCuenta` es `Long`); no hay kardex confiable | — | **DEF** Q14 |
| 23 | `MONTO_CREDITO_JUBILADO` | 40 | Tope del monto para jubilados; **no dice sobre qué se calcula el 40** | pensión / cuenta individual (hay ambas) | jubilado | **DEF** Q15 |
| 24 | `MONTO_CUOTA_JUBILADO` | 40 | Tope de la cuota para jubilados (¿40 % de la pensión?) | pensión complementaria | jubilado | **DEF** Q15 |

**Resumen:** implementables ahora: 2, 3, 4, 6, 10, 11, 12, 19, 21 (**9 reglas**, varias con un supuesto que pido confirmar). El resto (15) espera definición o es duplicada (14).

## 2. Los dos requisitos de la reestructuración (25 y 26) y los documentos

- `ReglaSolicitud.faltantes` exige hoy **por nombre** «SOLICITUD FIRMADA» y «DOCUMENTO DE LA CAUSA» como `RQPR` validados, y el adjunto «INFORME LEGAL DE GARANTIA» por nombre de TPDJ. El DDL les da código alterno (`SOLICITUD_FIRMADA`, `DOCUMENTO_CAUSA`, `INFORME_LEGAL_GARANTIA`).
- **Marca de obligatorio en TPDJ (propuesta):** tres columnas `NUMBER(1) NOT NULL DEFAULT 0` con CHECK 0/1: `TPDJOBNV` (nuevo), `TPDJOBNC` (novación), `TPDJOBRS` (reestructuración), más `TPDJCDAL` (código alterno, único). Prefiero las columnas a una tabla puente: son tres operaciones fijas (las define el código, no el usuario), `faltantes` lee un solo `SELECT`, y la tabla puente suma una entidad, un DAO, un REST y una pantalla para nada. Si mañana aparece una cuarta operación, se agrega otra columna con un `ALTER`.
- **La operación no basta para el «informe legal»:** su obligatoriedad depende de que la garantía sea prendaria/hipotecaria (más las marcas «vigente» y «cubre el monto»). Se queda con su lógica actual (marca de operación en 0); solo cambia que se busque por código.
- **Sin romper las solicitudes en curso:** con la propiedad apagada, `faltantes` queda exactamente igual (nombres y RQPR). Con la propiedad encendida: se exigen los adjuntos con marca de la operación, **pero** para esos dos tipos se acepta **cualquiera de las dos formas** (el adjunto o el requisito `RQPR` validado con el mismo código alterno) mientras haya solicitudes que cumplieron por requisito. Cuando crédito lo decida, se retira la alternativa. (Q16)
- El script crea las dos filas de TPDJ si no existen (`SOLICITUD FIRMADA`, `DOCUMENTO DE LA CAUSA`, `TPDJOBRS = 1`), de modo que quedan listas, pero sin efecto mientras la propiedad esté apagada.

## 3. Capacidad de pago y cupo leyendo de la tabla

- **Capacidad:** con la propiedad encendida, el porcentaje sale de la regla 4 (`/100`); apagada o sin fila activa, 0,50 como hoy. **Efecto a decidir (Q5):** la fila dice 80 y el código usa 50; encendida, la capacidad sube de 50 % a 80 % de la remuneración y **aprueba créditos que hoy se bloquean**. Además el mensaje de hoy dice «(50 % de …)» **fijo**: pasaría a mostrar el porcentaje real.
- **Cupo:** **ninguna de las 24 filas trae el 100 %** del cupo de la cuenta individual (las filas 5 y 7 no tienen valor). La decisión 3 pide que cupo lea su porcentaje de TPRQ, pero hoy no hay de dónde. Opciones: (a) que el cupo siga con el hardcode hasta que crédito defina 5/7 (**recomendada**); (b) que crédito cree una fila nueva `PORCENTAJE_CUPO` con valor 100. Si se elige (b) el DDL no cambia (es una fila nueva con su código alterno).
- Las reglas de jubilado (23, 24) reemplazarían la capacidad cuando el solicitante es jubilado: Q15.

## 4. Lo que haré en la fase 2 (con el OK)

1. `ReglasOtorgamiento` (clase hermana de `ReglaSolicitud`, pura): constantes de los códigos en `com.saa.rubros.ReglaOtorgamiento` (interface), `activa()` con `saa.crd.reglasOtorgamiento`, y una decisión pura por regla (entra el dato y el valor de la tabla; sale `null` o el mensaje «tiene 4 aportaciones; se exigen 6»).
2. `TipoRequisitoPrestamo` (+ `TPRQCDAL`) y `TipoAdjunto` (+ `TPDJCDAL`, tres marcas) con su DAO por código alterno.
3. `EvaluacionOtorgamientoServiceImpl`: con la propiedad encendida, cada regla activa y aplicable a la operación agrega su mensaje a `ev.getMensajes()`; capacidad lee de la regla 4.
4. `faltantes`: con la propiedad encendida, adjuntos obligatorios por marca; apagada, idéntico.
5. Suite pura `ReglasOtorgamientoPruebas` + script en `tools/pruebas`, doc de contrato y entrada en el pase.

## 5. Preguntas para crédito (concretas)

- **Q1.** Las reglas 16, 17 y 18 son de «refinanciamiento». Hoy las reestructuraciones **no pasan** por la evaluación del otorgamiento. ¿Refinanciamiento es lo mismo que reestructuración y debe evaluarlas? (Si sí, se abre esa puerta solo con la propiedad encendida.)
- **Q2.** «Contrato activo» (1): ¿es el contrato del fondo (CNTR) con estado vigente y sin fecha de terminación, o el contrato laboral del partícipe?
- **Q3.** «Solicitud pendiente» (2): ¿cuenta cualquier solicitud o préstamo en trámite del partícipe, o solo del mismo producto?
- **Q4.** «Mínimo de aportaciones» (3): ¿6 meses con aporte dentro de los últimos 12, 6 seguidos, o 6 en toda la historia? Y ¿qué aportes cuentan (hoy: positivos, sin ajustes manuales, devoluciones ni pagos de préstamo)?
- **Q5.** Regla 4 y 15/16: ¿80 % es de la remuneración unificada (el dato que existe) o del salario **neto** (no existe: habría que definir el descuento)? ¿Y se acepta que, encendida, la capacidad pase de 50 % a 80 %?
- **Q6.** Reglas 5, 7, 9, 17 (sin valor): ¿qué comparan exactamente? Propongo que 7 sea el cupo y 5/9/17 «la cuenta individual cubre el monto/saldo a novar o refinanciar».
- **Q7.** Regla 6: si el partícipe no tiene fecha de ingreso al trabajo, ¿incumple o no se evalúa?
- **Q8.** Regla 8 «créditos heredados»: ¿qué es y qué dato la marca? No hay ninguno hoy.
- **Q9.** Reglas 10 a 12: ¿cómo se sabe si el préstamo que se nova es quirografario, hipotecario o prendario (código Petro del producto, o la garantía)? ¿Una cuota parcial cuenta como pagada?
- **Q10.** Reglas 13 y 14: ¿qué condición exacta? Propongo que 14 se retire (ya lo valida la sustitución) y que 13 sea monto nuevo ≥ saldo del original.
- **Q11.** Reglas 18 y 20: ¿qué estados del partícipe sí pueden pedir crédito? (activo, jubilados, cesante…). Hoy no hay lista.
- **Q12.** Regla 19: ¿81 años se mide hoy o al vencimiento del crédito?
- **Q13.** Regla 21: ¿cero cuotas vencidas, o se toleran los días de gracia (5)?
- **Q14.** Regla 22: ¿qué cuentas por cobrar? (la del sepelio y la de herederos tienen su propio módulo; CXCP no tiene un saldo claro).
- **Q15.** Reglas 23 y 24: el 40 % ¿de qué (pensión, cuenta individual, remuneración que tenía)? ¿Reemplaza a la capacidad del 50 %/80 % en el jubilado?
- **Q16.** ¿Aceptan la regla de transición de §2 (adjunto o requisito para los dos documentos de la reestructuración, hasta que crédito la retire)?

## 6. DDL: script 438

`docs/logica-negocio/crd/sql/438_DDL_REGLAS_OTORGAMIENTO_TPRQ_TPDJ.sql` (apto para DBeaver: sin DEFINE, `&` ni WHENEVER). DDL fuera de la transacción; una sola transacción para la semilla con `ROLLBACK` + `RAISE`; controles antes y después; reverso comentado.
- `CRD.TPRQ.TPRQCDAL VARCHAR2(40)` + `CHECK` en mayúsculas + índice único `UQ_TPRQ_CDAL` (Oracle no indexa los nulos de un índice de una columna).
- `CRD.TPDJ`: `TPDJCDAL VARCHAR2(40)` (único), `TPDJOBNV`, `TPDJOBNC`, `TPDJOBRS` `NUMBER(1) NOT NULL DEFAULT 0` con `CHECK`.
- Semilla: los 24 códigos por `TPRQCDGO` (más 25 y 26), solo donde el código está vacío; el bloque compara el conteo (26 o 0 si ya corrió) y no confirma si no cuadra. **No toca valores, nombres ni estados.**
- Ojo del orden: Hibernate incluye toda columna mapeada en el `SELECT`; en la fase 2 este DDL corre **antes** del EAR, aunque la propiedad esté apagada.
- Verificado con la suite de sintaxis (`ScriptsSqlPruebas`, ahora hasta el 438). No se probó contra Oracle.
