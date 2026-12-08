# N-1 — Cierre anual: B17 de diciembre (D-214) y cierre del ejercicio con traslado del resultado (D-068, D-215)

Equipo omen-saa-1 · 2026-11-28 · lote 38, versión de producción (auditoría §3.2 N-1, filas B01–B03). Base: `ear/siguiente` (motor del B17 de producción: `EstructuraReporteServiceImpl` sobre `CNT.CRRP`). Tiene que estar antes de generar el B17 de diciembre 2026 (en enero 2027).

## 1. Qué exige la Superintendencia
- **Enero a noviembre**: `1 + 4 = 2 + 3 + 5`, con **3403 y 3404 en cero** y el grupo 59 en cero (el resultado queda implícito en 5 − 4).
- **Diciembre** (rechazo 60011 del 26-nov-2026): `1 = 2 + 3` y `5 − 4 = 3403 − 3404`. El resultado del ejercicio tiene que estar en 3403 (excedente) o 3404 (pérdida) y, por tanto, en 34 y en 3, **sin quitar los grupos 4 ni 5**.

## 2. (a) El B17 de diciembre — `ReglaB17Diciembre`
`EstructuraReporteServiceImpl.generar`, para el B17 presentable con corte el **31-dic** (`/esrp/archivo`, preliminar o no), después de calcular los renglones y antes de armar el archivo, llama a `ReglaB17Diciembre.aplicar`: pone `5 − 4` en **3403** (en **3404**, en valor absoluto, si es pérdida), lo suma a **34** y a **3** (con su signo) y recalcula la **suma de control** de la cabecera. Es la misma aritmética de `87-b17-diciembre-3403.js` del cuadre. No quita 4 ni 5.
- Si falta algún renglón, o si 3403/3404 **ya traen valor** (el cierre estaría asentado dentro de diciembre), **no toca nada** y deja una advertencia en el resultado.
- Después de aplicar verifica las dos ecuaciones y deja una advertencia si no cuadran.
- Con resultado nulo no cambia nada.
**Cómo queda diciembre 2025** (prueba pura sobre las cifras de los 534 renglones del B17 que rechazó la Super; sin datos de partícipes): 3403 = 234.640,87; 34 = 802.589,67; 3 = 9.268.481,94; suma de control **881.760.952,74** (la rechazada decía 881.057.030,13); cambian solo 3403, 34 y 3; 1 = 2 + 3 y 5 − 4 = 3403 − 3404 cuadran.

### L-7 (B17_OFICIAL)
`ReglaIntegridadB17`: en diciembre ya no avisa «regla pendiente»; **exige en ERROR** `1 = 2 + 3` y `5 − 4 = 3403 − 3404` (y que el archivo traiga los renglones 3403 y 3404). De enero a noviembre sigue igual (ecuación completa y 3403, 3404, 59 en cero). Con el B17 rechazado de diciembre 2025 (sin 3403) las dos ecuaciones salen en ERROR.

## 3. (b) El cierre del ejercicio — `CierreEjercicioService`
`POST /rest/prdo/cierreEjercicio/{idEmpresa}/{anio}?usuario=&simular=true|false` → `CierreEjercicioServiceImpl.cerrarEjercicio` (cnt). **Por defecto simula.** Dos asientos DIARIO, **los dos fechados el 1-ene de `anio + 1`** (D-068: así el B17 de diciembre conserva 4 y 5 acumulando el año; con el cierre dentro de diciembre 3403 ya vendría lleno y 4 y 5 en cero):
1. **Cierre**: cada cuenta de movimiento de los grupos 4 y 5, con su saldo del año **sin asientos de cierre** (observación con `#CIE-` ni «ASIENTO DE CIERRE DEL PERIODO»), contra el resultado: excedente = **H 3.4.03**, pérdida = **D 3.4.04**.
2. **Traslado** (D-215, después del cierre): excedente **D 3.4.03 / H 3.4.01**; pérdida **H 3.4.04 / D 3.4.02**. Toma el **saldo vigente** de 3.4.03 y 3.4.04 al 1-ene más lo que el cierre pendiente les dejaría (sin depender de que el cierre ya esté grabado); por eso barre también un resultado de años anteriores que se hubiera quedado sin trasladar.
Resultado: B17 de enero con **3401 = 3401 anterior + resultado** (2025: 802.589,67) y **3403 = 3404 = 0**; de enero a noviembre 3403 = 3404 = 0 y el grupo 59 = 0.

**Cuentas por plantilla**, nunca un número en el código: plantilla alterno **41** `CNT CIERRE DEL EJERCICIO`, papeles (aux2 0) 1 = 3.4.03, 2 = 3.4.04, 3 = 3.4.01, 4 = 3.4.02. Semilla `sql/416_N1_PLANTILLA_CIERRE_EJERCICIO.sql` (**no ejecutada**; se detiene si el 41 ya existe o si las cuatro cuentas no están una sola vez como cuentas de movimiento). Alterno 41 reservado en `REGISTRO-RESERVAS-EQUIPOS.md` §2c. Sin plantilla: `IncomeException` que manda a correr el 416. Las cuentas de 4 y 5 son las que tienen saldo en el año (datos, no constantes).

**Idempotencia** (marca en la observación, como la C52): `N1 CIERRE EJERCICIO <anio> #CIE-<anio>-12-001 | …` y `N1 TRASLADO RESULTADO <anio> #CIE-<anio>-12-002 | …`.
- Cierre ya hecho si hay un asiento vigente con esa marca **o** cualquier asiento vigente con `#CIE-<anio>-12-` (el que cargó el cuadre a mano con el cargador C5, p. ej. los `CIE-2025-12-…`): no se repite.
- Traslado ya hecho si hay un asiento vigente con su marca; además, si 3.4.03 y 3.4.04 ya están en cero, no hay nada que trasladar (cubre el traslado cargado a mano del 2026-11-26).
- Segunda corrida: `yaCerrado`/`yaTrasladado` con el código del asiento, sin grabar.

**Reglas de corrida**: con el período de **enero** de `anio + 1` cerrado no graba (`validarContableAbierto`, el mismo mensaje del candado). Usuario válido obligatorio al grabar (`UsuarioInvalidoException` → 400). Tipo de asiento `DIARIO` activo y único de la empresa; cuentas por número en el plan.
**Diciembre**: el asiento va en enero, así que el que debe estar abierto es **enero**. Diciembre cerrado **no bloquea**; al contrario, es lo deseable (el resultado ya no cambia). Si diciembre **no** está cerrado, el resultado trae un **aviso**.

## 4. Cómo encaja con la C52 y con el cierre de enero
- **C52** (`SALDO_CONTRARIO_CUENTA`) excluye de los resultados del año los asientos con `#CIE-`: los dos asientos de este servicio la llevan, así que el cierre del 1-ene no reabre el «saldo contrario» de las cuentas 4 y 5 de enero ni hace parecer que el año nuevo parte con gastos acreedores. La parte de **balance** de la C52 sí los ve (3.4.03 sale con saldo acreedor tras el cierre y en cero tras el traslado; 3.4.04 con saldo deudor se trata como cuenta de pérdida/provisión por su nombre «(…)»).
- **Quién la dispara y en qué paso**: la corre el usuario (contabilidad) **en enero, con enero abierto, ANTES del cierre contable de enero** y antes de generar el B17 de enero; primero `simular=true`, después `simular=false&usuario=`. L-7 (B17_OFICIAL) es la red: en el B17 de enero con 3403 ≠ 0 sale en ERROR («debe ser 0 de enero a noviembre»), que es exactamente lo que este servicio arregla. No se dispara solo ni lo llama el cierre de cartera.
- **B17 de diciembre del año**: se genera con la regla (a) y no depende de que el cierre ya esté asentado (va fechado en enero). Puede generarse antes o después de correr el cierre.
- `AsientoServiceImpl.generaAsientoCierre` (el heredado) **no se reusa**: nadie lo llama, no tiene endpoint, genera un asiento con tipo «cierre» en el último día del período y no sabe de plantilla; el cuadre lo descartó en D-068(c). Lo que sí se reusa del cuadre es el **criterio** de `50-lote-cierre-resultados.js` (cuenta a cuenta, 3.4.03/3.4.04, `CIE-AAAA-12-001`) y el traslado de D-215.

## 5. Para el FE / operación
- Endpoint: `POST /rest/prdo/cierreEjercicio/{idEmpresa}/{anio}?usuario=&simular=`; `anio` = el ejercicio que se cierra (2026), no el de los asientos. Respuesta `ResultadoCierreEjercicio`: `fecha`, `tipoResultado` (EXCEDENTE/PERDIDA/NULO), `resultado` (valor absoluto), `cuentasCerradas`, `yaCerrado`/`idAsientoCierre`, `yaTrasladado`/`idAsientoTraslado`, `trasladado`, `lineas`, `avisos`, `mensaje`. Errores de negocio 400 con el mensaje.
- Sin pantalla nueva obligatoria: se puede correr desde el mismo lugar que `regularizarRedondeos`.

## 6. Aceptación del cuadre (NO corre aquí)
1. B17 de diciembre 2025 generado por `/esrp/archivo` (corte 31-12-2025, con diciembre 2025 tal como estaba al rechazo): 3403 = 234.640,87; 34 = 802.589,67; 3 = 9.268.481,94; suma de control 881.760.952,74 (idéntico al que presentó el cuadre con el script 87).
2. Una base de prueba de un año cualquiera con resultados: `simular=true` muestra el cierre y el traslado; `simular=false` los asienta; una segunda corrida responde `yaCerrado` y `yaTrasladado` sin grabar; el B17 de enero siguiente sale con 3401 = anterior + resultado y 3403 = 0.
3. De enero a noviembre 3403 = 3404 = 0 y el grupo 59 = 0.

## 7. Archivos
Nuevos: `cnt/estructura/ReglaB17Diciembre.java`, `cnt/service/ReglaCierreEjercicio.java`, `cnt/service/CierreEjercicioService.java`, `cnt/serviceImpl/CierreEjercicioServiceImpl.java`, `cnt/service/dto/ResultadoCierreEjercicio.java`, este doc, `cnt/sql/416_N1_PLANTILLA_CIERRE_EJERCICIO.sql`, `src/test/java/.../cnt/estructura/ReglaB17DiciembrePruebas.java` (24), `src/test/java/.../cnt/service/ReglaCierreEjercicioPruebas.java` (24), `tools/pruebas/correr-pruebas-n1.sh`. Modificados: `EstructuraReporteServiceImpl` (llama la regla), `ReglaIntegridadB17` y `ReglaIntegridadB17Pruebas` (diciembre en ERROR, 15), `PlantillasContabilidad` (`CIERRE_EJERCICIO = 41`), `PeriodoRest` (endpoint), `REGISTRO-RESERVAS-EQUIPOS.md` (alterno 41).

## 8. No verificado
Nada corrió contra base, WildFly ni la Superintendencia. Faltan: las consultas nativas del servicio (saldos de 4 y 5, saldo de 3.4.03/3.4.04, búsqueda de asientos por marca) y la grabación con `generarAsientoManual`; que el plan de cuentas de la empresa tenga las cuentas de 4 y 5 como `PLNNTPOO = 2` con el formato con puntos (`4.1.01…`) que usan las demás consultas del módulo; que el B17 de producción traiga los renglones 3403 y 3404 en `CNT.CRRP` (la regla avisa si faltan); el contenido real de la plantilla 41 en la base (no se creó); y el 2025 real contra el B17 del cuadre (solo se probó con las cifras de los renglones).
