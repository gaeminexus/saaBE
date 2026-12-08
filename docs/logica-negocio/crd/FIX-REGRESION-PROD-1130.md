# Fix de la regresión del EAR prod-1130 (julio v9)

Equipo omen-saa-1 · 2026-11-28 · lote 53, sobre `ear/prod-1130` (b880337d), rama `omen1-fix-regresion-1130`. Nada corrió contra base ni WildFly.

## A. Lote 23 (reparto del tope de mora) detrás de una propiedad

**Qué pasó.** El lote 23 (`7ccddf1e`) hace que el reparto del tope por préstamo coloque *todo* el tope: el sobrante va a «la cuota candidata más reciente». En julio la provisión ⑦ subió 273,19 (27 cuotas extra, casi todas con vencimiento el 31-jul, el día del corte), y el B17 cambió en 1.4.99.05 y 4.7.05.10.

**Causa (A2).** `TopeProvisionMora.repartir` elegía como destino la última cuota *de la lista de candidatas* por vencimiento. La lista del ⑦ trae todas las cuotas provisionables, también las **por vencer** (la que vence el día del corte, D-156) y las futuras; la de vencimiento más reciente es justo esa. Con mora calculada 0, antes recibía 0; con el lote 23 recibía el sobrante entero. No era un `<=` mal puesto: no había ningún filtro de vencida.

**Fix.**
- Propiedad **`saa.cartera.repartoTopeMoraCompleto`**, **apagada por defecto**. Apagada, `repartir` hace solo la primera pasada (de la más vieja a la más nueva sin pasar de la mora calculada de cada una) y el sobrante **no se coloca**; `ProvisionInteresServiceImpl` vuelve a `min(pendiente, tope repartido)` y no se consulta la cuota de respaldo. Es el comportamiento anterior al lote 23 (verificado leyendo el diff de `7ccddf1e`: las cinco rutas —⑦, `ajusteTopeMora`, A1, último recurso del `LibroInteresArranque` y la herramienta del ajuste— pasan por `repartir`).
- Encendida, el sobrante va a la cuota con vencimiento **estrictamente anterior al corte**: primero la vencida con mora calculada pendiente más reciente, si no la vencida más reciente, si no la cuota de respaldo, si no `sinRepartir`. La que vence el día del corte nunca recibe. El corte entra como parámetro nuevo de `repartir` (`null` = hoy, el modo normal).
- Archivos: `TopeProvisionMora`, `ProvisionInteresServiceImpl`, `AjusteTopeProvisionServiceImpl`, `LibroInteresArranqueServiceImpl`. Prueba: `TopeProvisionMoraRepartoPruebas` (14), `tools/pruebas/correr-pruebas-f1130.sh`.

**No verificado:** que encendida deje 1.4.02 = 1.4.99.05 en julio v9; que el criterio «vencimiento < corte» coincida con el `corteInclusivo` del cierre en un corte hecho a fin de día.

## B. C53 `APORTES_21_VS_MODULO`: falso positivo

El control suma el saldo del módulo con `Σ APRT.APRTVLRR` vigente de **todos los tipos** (también 23 jubilación y cualquiera con cuenta en la 2.1) y lo compara con el saldo acreedor contable de la 2.1. La G42 lee solo patronal, personal, voluntario y rendimiento y limita cada saldo por entidad a ≥ 0 (`GeneracionG42ServiceImpl` ~140). Son dos lecturas distintas y por eso en julio da −2.650.332,78 con 2.1 = G42 al centavo. No pude calibrarlo con certeza sin datos, así que el control sale **ADVERTENCIA** (no entra al candado C51, que solo toma ERROR) con el texto de las diferencias y un aviso de que no está calibrado. Con **`saa.aportes.control21NivelError=true`** vuelve a ERROR. `APORTES_SIN_ASIENTO` no se tocó. Archivo: `ControlAportesServiceImpl`. Pendiente de calibrar: restringir el universo de tipos a los de la G42 y aplicar el piso por entidad, o leer directamente el total de la G42.

## C. Rechazos de negocio del cierre de cartera: 400, no 500

`CierreCarteraRest` (`previsualizar`, `ejecutar`, `reversar`): un `IncomeException` cuyo mensaje empieza por un código en mayúsculas seguido de `:` (`CUOTAS_7_SIN_FECHA:`, `APORTES_SIN_ASIENTO:`, `N4_BLOQUEA:`, `SALDO_OTROS_SIN_RESPALDO:`, `PRELACION_CUOTAS:`) responde **400** con el texto. Lo demás (falta de parametrización, fallos inesperados) sigue en 500. `reabrir` ya devolvía 400 y `PeriodoRest` (`/cerrar`, `CIERRE_CANDADO`) ya usaba `respuestaCierre`: no se tocaron.

## Para el pase
- **Nueva propiedad:** `saa.cartera.repartoTopeMoraCompleto` — sin valor (apagada). No encenderla hasta que el cuadre confirme el fix con la regresión de julio.
- **Nueva propiedad:** `saa.aportes.control21NivelError` — sin valor (ADVERTENCIA).
- Sin DDL.

## E. Lote 56: observaciones de EJCC y asientos por bytes
`RPR.EJCC.EJCCOBSR` (500) recibía texto armado sin límite (`GeneracionReportesCarteraServiceImpl`, 2 sitios): ahora `TextoBytes.truncarBytes(…, 490)`. Mismo criterio en `ASNT.ASNTOBSR` (2000, tope 1990): `AsientoContableServiceImpl` (observación de los asientos de cierres) y `AsientoServiceImpl` (COPIA). Dejados: `GeneracionReportesServiceImpl` (EJRC, ya truncado por el equipo 2), `GeneracionUnReporteServiceImpl:186` (constante corta), `SeguimientoNovedad*` (VNNV/ADNV 1000, ya recortan por bytes con `recortar`), asientos de cierre/reversión de `AsientoServiceImpl` (prefijo fijo + número), `AsientoServiceImpl:593/751` (texto del usuario), `HistAsiento` (copia de una observación ya acotada a 2000). Prueba: `TextoBytesEjccPruebas`.

## G. L-23c: el saldo que acota un reverso de provisión, a la fecha del movimiento
Propiedad **`saa.cartera.reversoCobroSaldoALaFecha`**, **apagada por defecto** (apagada: byte a byte lo de hoy). Causa (hipótesis a confirmar con `cuadre/l23b-diagnostico-movimientos-mora-por-cuota.sql`): los cuatro reversos de `ProvisionInteresServiceImpl` (cobro `reversarPorPagos`, condonación `condonarProvision`, cobro por préstamo `reversarCobradoEnCuotas`, cobro tardío `reversarExcesoProvisionPorCobroTardio`) acotaban el reverso contra el saldo de TODO el libro, incluidas constituciones con fecha contable posterior al cobro; el reverso se grababa con la fecha del cobro y al corte de ese mes la provisión de la cuota quedaba negativa. Encendida, el saldo se lee con `selectSaldoProvisionadoPorCuotas(ids, fecha)`, con la **misma `fecha` con que el reverso graba `MVICFCCT`** (verificado en los cuatro: se pasa como `fechaContable` a `guardarMovimiento`). Cubiertos: tipos 2 (cobro), 9 (condonación) y 3 (cobro tardío). Ya leían a fecha y no cambian: el tipo 3 de la cancelación (`ReversoMoraCancelacionServiceImpl`, vía `selectMoraDelPrestamoPorCuota(prestamo, fecha)`), el tipo 10 (`AjusteTopeProvisionServiceImpl`, saldo al corte) y los tipos 13/14 (`LibroInteresArranqueServiceImpl`, al corte). **No corrige lo ya escrito**: las filas negativas existentes quedan para un ajuste aparte (A1, tipo 14, o UPDATE aprobado). Efecto a vigilar al encender: un reverso con fecha anterior a una constitución posterior reversa 0 (no puede reversar lo que aún no estaba constituido); la constitución posterior ya calculada sin ese cobro queda por encima hasta el ⑦ siguiente o el A1. Prueba: `tools/pruebas/correr-pruebas-l23c.sh` (`SaldoReversoALaFechaPruebas`).
