# R1130e — reverso de la cartera (sin cambio), validaciones 4xx de nómina y observaciones por bytes

Equipo omen-saa-1 · 2026-11-29 · rama `omen1-r1130e`. Nada corrió contra base ni servidor.

## 1. Reabrir la cartera de un mes: reverso con la fecha del corte — SIN CAMBIO de código: opción A, operativa
Medido en el código: `reversar` exige que el período contable del corte y el del día siguiente **no tengan cierre contable** (bandera), pero `POST /prdo/reabrir` solo limpia esa bandera: si el período estaba MAYORIZADO, sigue MAYORIZADO. En ese caso `anulaAsiento` no anula: reversa en el primer período abierto posterior (`fechaReversoEnPeriodoAbierto`, día 1 del mes siguiente), y fecharlo al corte lo rechaza `generaCabeceraReversion` (período mayorizado). Si el período del corte está abierto (ni cerrado ni mayorizado) el asiento se **anula** y no hay reverso. Fechar el reverso al corte, en el período del corte, solo es posible si ese período acepta asientos, y ahí no hay reverso que fechar: por eso no se programó una regla. Opciones en el reporte al árbitro.

**Decisión del líder (2026-11-29): opción A.** Antes de reabrir la cartera, se desmayoriza el período contable del corte (`/prdo/desmayorizar`) y se reabre. Así los asientos del corte se anulan y no queda doble conteo; tras el nuevo cierre se vuelve a mayorizar. Descartadas: B (reverso dentro de un período mayorizado, transversal a cnt) y C (cambiar el cierre para contar el ④ una vez). El procedimiento quedó en `API-CIERRE-CARTERA.md` (nota C17).

**Decisión del líder: opción A, y el sistema la exige (R1130e-b, `saa.cartera.reabrirExigeDesmayorizado`, apagada por defecto).** En `reversar` (y por tanto `reabrir`), antes de anular nada, se mira el período contable de cada asiento de cierre de la corrida (el del corte y el del ④): si alguno está MAYORIZADO se rechaza con `PERIODO_MAYORIZADO` y el mensaje con el procedimiento (REST 409). No aplica con la contabilidad de CRD apagada, sin asientos, o con el período cerrado (manda `PERIODO_CERRADO`). Apagada, todo igual que hoy. Pruebas: `tools/pruebas/correr-pruebas-r1130eb.sh` (`R1130ebPruebas`).

## 2. Nómina: validaciones con 4xx
`POST` y `PUT` de `/nvnm` (novedad de nómina) devuelven **409 con el mensaje** cuando la validación de negocio falla (p. ej. «El empleado no tiene contrato vigente en el periodo…»), no 500. Sin propiedad: un 500 con el texto de una validación no era un contrato que alguien dependiera de leer.

## 3. Nómina: observaciones a 500 BYTES
Oracle mide `VARCHAR2(500)` en bytes: un motivo con tildes pesa más que sus caracteres y reventaba con ORA-12899. Utilitario compartido `ejb/rhh/util/ObservacionNomina.ajustar` (usa `TextoBytes.truncarBytes`: no parte un carácter y termina en «...»). Aplicado en todas las vías que escriben observaciones de nómina de 500: `NMNAOBSR` (`excluirEmpleado`, `reincorporarEmpleado`), `PRDNOBSR` (reabrir y cerrar período, descontabilizar) y `ODBSOBSR` (anular / revertir orden de beneficio social).

Pruebas: `tools/pruebas/correr-pruebas-r1130e.sh` (`R1130ePruebas`, 9 verificaciones, puras).
