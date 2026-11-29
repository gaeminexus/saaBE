# Mejoras y correcciones del motor contable de SAA (cnt, cxp, cxc, tsr, rhh)

**Para:** el equipo que extrae el sistema contable de SAA como producto aparte.
**Fecha de corte:** 2026-11-29. **Fuente:** historial de git de `saaBE` (rama `ear/siguiente`, que es la base del próximo pase a producción), comparado con `ear/prod-1127` (lo que corre hoy en producción) y con `main`; y los documentos de `docs/logica-negocio/`.

## Cómo leer este documento

- Cada entrada dice **qué fallaba**, **cómo quedó corregido**, **dónde** (clases), la **propiedad** si va detrás de una (casi todas las nuevas nacen **apagadas** = comportamiento anterior), los **scripts** que necesita y su **estado**:
  - **Producción**: ya corre en producción (`ear/prod-1127`).
  - **EAR final**: programado, revisado y con pruebas, en `ear/siguiente`; todavía no desplegado.
  - **Solo main, sin validar**: está en `main` pero no ha pasado la validación del cuadre. **No copiarlo sin revisarlo.**
- Los commits de noviembre 2025 a agosto 2026 con mensajes genéricos («Cambios cxp», «Correcciones contabilidad») no se pudieron inventariar uno por uno; se describen como base del módulo. Desde septiembre 2026 los cambios están documentados por lote.
- Al final de cada módulo hay una sección de **reglas de diseño aprendidas**: son las trampas que se repitieron y conviene adoptar como estándar en el producto nuevo.
- Sin datos personales: no hay nombres, identificaciones, números de operación ni montos individuales. Sí hay números de cuenta del plan, códigos de tabla, de plantilla y de rubro, porque hacen falta para replicar.

## Reglas transversales (aplican a todos los módulos)

1. **La fecha contable es la del hecho de negocio, nunca la fecha del sistema.** Sin fecha de negocio se rechaza; no se usa `now()` como respaldo (A16, C6).
2. **Las cuentas siempre salen de una plantilla**, nunca escritas en el código ni en el FE. Si falta la línea, se siembra con un script con controles y reverso.
3. **Truncar por bytes (UTF-8), no por caracteres**, antes de escribir en un `VARCHAR2`: las tildes ocupan 2 bytes y dan `ORA-12899`.
4. **Nada de `getSingleResult()` ni excepciones de sistema dentro de un EJB que no deba abortar**: marcan la transacción como *rollback-only* y el commit falla después con un 500. Usar consultas de lista.
5. **Los controles y lecturas que no deben tumbar una operación van en `REQUIRES_NEW`** (o por JDBC) y atrapan su propia falla («no se pudo evaluar»).
6. **Todo cambio de comportamiento va detrás de una propiedad apagada por defecto**, para poder desplegar sin cambiar resultados y encender cuando se valida.
7. **Un número de script es global** en el repositorio; antes de usarlo, verificar que no exista.
8. **Los scripts de datos dejan el `COMMIT` a mano**, con controles antes y después y el reverso comentado.

---

# Inventario de mejoras y correcciones del motor contable de SAA

Fecha del corte: 2026-11-29. Fuente: historial de git del repositorio `saaBE`, rama `ear/siguiente` (punta `6188a084`), y los documentos de `docs/logica-negocio/cnt/`, `docs/logica-negocio/rpr/` y `docs/general/`.

**Estados**
- **Producción**: el commit está en `origin/ear/prod-1127`, que es lo que corre hoy en producción.
- **EAR final**: el commit está en `origin/ear/siguiente` pero no en `prod-1127`. Va en el próximo pase y todavía no está desplegado.
- **Solo main, sin validar**: el commit está en `origin/main` y no en `ear/siguiente`. Los lotes VCN y C19b no tienen regresión aprobada.

**Alcance**
- Código bajo `com.saa.{ejb,model,ws.rest}.cnt`, más `com.saa.basico.utilImpl.EntityDaoImpl`.
- También entra lo de otros módulos que cambia cómo se genera, fecha, cierra o controla un asiento.
- Las rutas de scripts son relativas a `docs/logica-negocio/`.
- Una propiedad «apagada» significa que, sin definirla en el servidor, el comportamiento es idéntico al anterior.

**Patrón de casi todas las propiedades:** `Boolean.getBoolean("saa.…")` o `System.getProperty`, leídas en tiempo de ejecución.

---

## Contabilidad (cnt)

### 1. Fecha contable y períodos

**C1 del cuadre (`d88ba7e2`)**
- **Defecto:** los períodos contables se ordenaban por `PRDOCDGO`, que es la secuencia. Los períodos cargados después para meses anteriores quedaban detrás de los más nuevos. Eso rompía la mayorización, el arrastre de saldos, los saldos bancarios y el saldo inicial de los balances.
- **Corrección:** el orden es por fecha de inicio del período (`primerDia`). Los empates se resuelven con el período normal antes que el de cierre y después con el código. La empresa se filtra también en el `where` externo.
- **Dónde:** `PeriodoDaoServiceImpl` y las consultas de «período anterior/siguiente» que lo usan.
- **Propiedad:** no.
- **Scripts:** `cnt/sql/e3-09-control-periodos-antes-del-orden-por-fecha.sql` (control) y `cnt/sql/e3-08-periodos-mayo-diciembre-2025-cuadre.sql` (datos del cuadre, no se replica).
- **Estado:** Producción.

**`fc34badf`: reverso con la fecha del hecho**
- **Defecto:** `generaCabeceraReversion` fechaba el reverso siempre con la fecha de hoy. Un rebote bancario de un mes anterior caía en el mes equivocado. Además, la fecha, el mes/año y el período salían de dos relojes distintos (`LocalDate.now()` y `Calendar`).
- **Corrección:**
  - Hay sobrecargas `reversionAsiento(Long, LocalDate)` y `generaCabeceraReversion(Asiento, LocalDate)`. La fecha, el mes/año y el período salen de la misma `fechaReverso`.
  - La sobrecarga nueva rechaza un período inexistente, MAYORIZADO o CERRADO.
  - La firma de un parámetro sigue igual y delega con hoy.
- **Dónde:** `AsientoServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**C45-5 / DS-16 (`2f616981`), con la parte contable del lote 4 (`4a2b0758`)**
- **Defecto:** varios caminos contables fechaban con `now()` aunque había fecha de negocio. Al reprocesar un mes pasado, el reverso caía en el mes en curso y obligaba a rodeos por SQL cada mes.
- **Corrección:**
  - `anulaAsiento` de un período MAYORIZADO sin cierre contable reversa en el primer período posterior que no esté cerrado ni mayorizado (`EstadoCierreService.fechaReversoEnPeriodoAbierto`).
  - La re-provisión, el contra-APRT, el reverso de aporte, el contra-movimiento de pensión y los asientos y eventos de reestructuración/novación usan la fecha del documento o la del primer período abierto.
  - `fechaRegistro` sigue siendo la de hoy, porque es auditoría.
  - `fechaReProvision` lee el estado del período sin `verificaPeriodoAbierto`, que marcaba rollback.
- **Dónde:** `AsientoServiceImpl.anulaAsiento`, `ContabilidadPrestamoServiceImpl.contabilizarReverso`, `CobroCreditoServiceImpl.fechaReProvision`, `ProcesoPagoPrestamoServiceImpl.anularOperacion`, `AporteServiceImpl.reversarAporte`, `PagoPensionComplementariaServiceImpl.generarContraMovimiento`, `PrestamoServiceImpl.aprobarConNiveles`, `SustitucionPrestamoServiceImpl.cancelarOriginal`.
- **Propiedad:** no.
- **Scripts:** `crd/sql/386_MEDICION_GRUPOS_BANDA_AL_CORTE.sql` (solo lectura).
- **Estado:** Producción.

**A16 y A16b (`2a31646e`, `22b250a1`)**
- **Defecto:** algunos procesos usaban `LocalDate.now()` en silencio cuando no llegaba la fecha de negocio: reverso de desembolso, reapertura de acuerdo, baja de garantía, respuesta del banco y contabilización de pagos en CXP, anulación de devolución de aportes. El asiento quedaba en el mes de hoy.
- **Corrección:**
  - El helper `FechaContableNegocio.deNegocioOHoy(fecha, donde)` hace que la fecha de negocio mande. Si falta y la propiedad está encendida, rechaza con `FECHA_NEGOCIO_REQUERIDA` y nombra el proceso.
  - La anulación de una devolución acepta `fechaContable` opcional. Si viene vacía, toma la fecha de la devolución original, nunca la de hoy. Una fecha futura se rechaza (`FECHA_CONTABLE_FUTURA`).
- **Dónde:** `cnt/service/FechaContableNegocio`, `PrestamoServiceImpl.revertirDesembolso`, `AcuerdoCondonacionServiceImpl.reabrirAcuerdoPorReverso`, `GarantiaOrdenPrestamoServiceImpl.darDeBaja`, `PagoProgramadoServiceImpl` (`procesarRespuestaBanco` y los seis `contabilizarPago*`), `DevolucionAporteService.anularDevolucion(id, motivo, usuario, fechaContable)`.
- **Propiedad:** `saa.contabilidad.rechazarSinFechaNegocio` y `saa.devolucionAporte.fechaContableAnulacion`, las dos apagadas.
- **Scripts:** no.
- **Estado:** EAR final.

### 2. Mayorización y desmayorización

**D-043 (`031c3014`)**
- **Defecto:**
  - Desmayorizar un mes que sostenía un cierre contable perdía la foto de los asientos de ese cierre.
  - Un período DESMAYORIZADO (estado 3) no se aceptaba como abierto, y el reproceso exigía cambiar `PRDOESTD` a mano.
  - La re-provisión de cobros anulados caía en el mes en curso.
- **Corrección:**
  - La desmayorización siempre copia los saldos (MYRH/DTMH).
  - Copia también los asientos (ASNH/DTAH) cuando la mayorización sostuvo un cierre definitivo. Eso se lee de la bitácora `CNT.HCPR`.
  - El respaldo de un cierre ya no se borra.
  - `verificaPeriodoAbierto` acepta DESMAYORIZADO como activo.
  - La re-provisión usa la fecha de afectación si su período sigue abierto.
- **Dónde:** `MayorizacionServiceImpl.desmayorizacion`, `PeriodoServiceImpl.verificaPeriodoAbierto`, `HistAsiento` (ASNHOBSR pasa a 2000), `CobroCreditoServiceImpl` (anular/reversar).
- **Propiedad:** no.
- **Scripts:** `cnt/sql/D043-01-asnh-observacion-2000.sql` (DDL, antes del WAR).
- **Estado:** Producción.

**DS-21 del lote 5 (`21db1402`)**
- **Defecto:** no había forma auditada de desmayorizar. Si `PRDOMYRZ` apuntaba a una mayorización que ya no existía (referencia colgante), la desmayorización fallaba.
- **Corrección:** `POST /prdo/desmayorizar` exige motivo, deja la acción DESMAYORIZAR en la bitácora `CNT.HCPR` y tolera y limpia la referencia colgante.
- **Dónde:** `PeriodoRest`, `MayorizacionServiceImpl`, `CierrePeriodoContableServiceImpl`.
- **Propiedad:** no.
- **Scripts:**
  - `cnt/sql/omen1-02-hcpr-accion-desmayorizar.sql` (amplía `CK_HCPR_ACCION`; obligatorio antes del WAR).
  - Mediciones `crd/sql/388_MEDICION_RESIDUO_BIEN_CUENTAS_ORDEN.sql` y `crd/sql/389_MEDICION_ALTERNO_1_DUPLICADO_PLANTILLA_CIERRE.sql`.
- **Estado:** Producción.

**A21 (`2a31646e`)**
- **Defecto:** reabrir un período con `PRDOMYRZ` colgante fallaba. La desmayorización ya lo toleraba (DS-21), pero la reapertura no.
- **Corrección:** con la propiedad encendida, la reapertura limpia la referencia, pasa el período MAYORIZADO a DESMAYORIZADO y anota «referencia PRDOMYRZ colgante limpiada» en `CNT.HCPR`.
- **Dónde:** `CierrePeriodoContableServiceImpl.reabrir`, `ReglaMayorizacionColgante`.
- **Propiedad:** `saa.periodos.toleraMayorizacionColgante`, apagada.
- **Scripts:** no.
- **Estado:** EAR final.

**L-12 (`0ba81942`)**
- **Defecto:** las cuentas de redondeo con saldo acreedor tenían que regularizarse a mano. Tampoco se podía asentar la regularización después de mayorizar, porque el período MAYORIZADO no admite asientos y la mayorización ya había guardado los saldos.
- **Corrección:**
  - `mayorizacion(empresa, desde, hasta, proceso, usuario)` regulariza los redondeos de cada mes **antes** de `creaMayorizacion`. Solo lo hace en los procesos MAYORIZACION y MAYORIZACION_CIERRE.
  - Corre en transacción propia y nunca lanza. Los problemas van en la cabecera `X-Aviso-Redondeos`.
  - Es idempotente por la marca de la C52.
  - Sin usuario o sin plantilla 40, mayoriza como siempre y avisa.
- **Dónde:** `MayorizacionService(Impl)`, `SaldoContrarioCuentaServiceImpl.regularizarRedondeosAlMayorizar`, `MayorizacionRest` (`?usuario=` opcional).
- **Propiedad:** no; el interruptor es mandar `usuario`.
- **Scripts:** `cnt/sql/415_C52_PLANTILLA_REDONDEO_A_OTROS_INGRESOS.sql`.
- **Estado:** EAR final.

### 3. Cierre del período contable y candado

**C17 (a) y (b) (`81ab7276`, `2b152696`)**
- **Defecto:** no existía el estado «cerrado» de un mes. Se podían crear, modificar o borrar asientos en meses ya presentados.
- **Corrección:**
  - `EstadoCierreService` da ABIERTO/CERRADO por mes: el contable por `CNT.PRDO.PRDOCNCR` y el de cartera por la corrida vigente en `CRD.CRCT`.
  - Las validaciones son `PERIODO_CERRADO`, `CARTERA_CERRADA` y `REPORTE_MES_NO_CERRADO`.
  - `saveSingle`, `validacionAsiento` y reverso bloquean los períodos cerrados.
  - `CierrePeriodoListener` (`@PrePersist`/`@PreRemove` en `Asiento` y `DetalleAsiento`) es la última barrera.
  - Los procesos de módulo validan el mes cerrado al principio.
  - `PUT/POST /prdo` conserva el cierre de la base.
- **Dónde:** `EstadoCierreService(Impl)`, `Periodo` (PRDOCNCR, PRDOFCCN, PRDOUSCN), `AsientoServiceImpl`, `DetalleAsientoServiceImpl`, `model/cnt/CierrePeriodoListener`.
- **Propiedad:** `saa.cierres.permitirFueraDeOrden`, apagada.
- **Scripts:** `cnt/sql/C17-01-cierre-contable-y-bitacora.sql` (DDL `CNT.PRDO` y `CNT.HCPR`) y `cnt/sql/C17-02-control-estado-cierres.sql`.
- **Estado:** Producción.

**C17 (c) (`947da679`)**
- **Defecto:** once anulaciones de documentos de CxC/CxP marcaban el asiento ANULADO con `em.merge`, aunque el período estuviera cerrado. Eso alteraba meses ya presentados.
- **Corrección:**
  - `anulaAsientoDeDocumento` deja igual el caso de período abierto.
  - Con el período cerrado, el original queda ACTIVO con el rastro de anulación y se genera un reverso enlazado (`ASNTASRV`) en el primer período abierto.
  - `POST /asnt/anular/{id}?usuario&motivo&fechaReverso` acepta una fecha de reverso, que debe caer en un período abierto.
- **Dónde:** `AsientoService.anulaAsientoDeDocumento` y `anulaAsiento`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**C17 (d) y la bitácora (`03357c5c`, `38fe7c01`)**
- **Defecto:** no había un cierre ni una reapertura formal, ni reglas de orden entre la cartera y la contabilidad.
- **Corrección:**
  - `cerrar` exige el período MAYORIZADO, la cartera del mes cerrada y el orden (`CIERRE_FUERA_DE_ORDEN`).
  - `reabrir` solo actúa sobre el último cerrado y exige motivo.
  - Todo queda en la bitácora `CNT.HCPR`.
  - La mayorización y la desmayorización rechazan períodos cerrados.
  - El reverso de la corrida de cartera equivale a reabrir y sigue las mismas reglas.
- **Dónde:** `CierrePeriodoContableService(Impl)`. REST: `GET /prdo/estado`, `POST /prdo/cerrar`, `POST /prdo/reabrir`, `GET /prdo/bitacora/{empresa}`, `POST /cierrecartera/reabrir`.
- **Propiedad:** `saa.cierres.permitirFueraDeOrden`, apagada.
- **Scripts:** `seguridad/sql/C17-FE-01-permisos-cierres.sql` (permisos de pantalla).
- **Estado:** Producción.

**C51 (`42c4ab19`)**
- **Defecto:** `/prdo/cerrar` cerraba aunque el semáforo tuviera controles en ERROR o las G del mes estuvieran incompletas, con errores o desactualizadas.
- **Corrección:**
  - Con el candado encendido, el cierre exige el semáforo sin ERROR y la última ejecución de las G40–G51 COMPLETA, sin errores de validación (se revalida) y vigente (C50).
  - Un ERROR del semáforo se excusa con `[{codigoControl, motivo}]` en el cuerpo opcional, recibido como texto. Las fallas de las G no se excusan.
  - Las excepciones quedan en el motivo de la fila CIERRE de `CNT.HCPR`, así que no hace falta DDL.
  - Con el candado apagado cierra como antes y la bitácora anota «habría bloqueado».
  - La evaluación corre en REQUIRES_NEW y un fallo en ella nunca corta el cierre.
  - `GET /prdo/candado/{empresa}/{anio}/{mes}` da la previa.
- **Dónde:** `CandadoCierreContableService(Impl)`, `ReglaCandadoCierre`, `CierrePeriodoContableServiceImpl`, `PeriodoRest`.
- **Propiedad:** `saa.cierres.candadoCierre`, apagada.
- **Scripts:** depende de `rpr/sql/413_C50_EJRC_CORRIDA_Y_ULTIMO_ASIENTO.sql`.
- **Estado:** EAR final.

**Lotes 22 y 24, corregidos por L-8 (`de8e0774`, `71d7c750`, `1690b5e4`)**
- **Defecto:**
  - No se controlaba que el interés por cobrar (1.4.02) cuadrara con su provisión (1.4.99.05) al cerrar.
  - La primera versión daba el saldo total a cada tipo de préstamo, cuando hay cuentas compartidas entre tipos.
  - El bloqueo de `/prdo/cerrar` exigía además que cuadrara el libro de la corrida. Con un ajuste manual asentado después del cierre de cartera, el bloqueo no se levantaba nunca.
- **Corrección:**
  - El control se hace por cuenta contable, por grupo y en total.
  - Hay un ajuste de último recurso (libro y asiento, subproceso 13).
  - El bloqueo del cierre contable mira solo la contabilidad vigente del mes y nombra las cuentas y el asiento que falta.
  - Nuevo control `B17_1399_VS_G48_TIPO` (provisión de cartera contra la G48 por tipo).
  - El ⑧ puede redondearse por operación.
- **Dónde:** `ControlCierreServiceImpl`, `CierreCarteraServiceImpl` (crd), `ControlProvisionInteresServiceImpl`.
- **Propiedad:** `saa.cartera.bloqueoCierreProvision`, `saa.cartera.ajusteUltimoRecurso` (no definirla) y `saa.cartera.provisionRedondeadaPorOperacion`, todas apagadas.
- **Scripts:** `crd/sql/410_ANCC_SUBPROCESO_13_AJUSTE_ULTIMO_RECURSO.sql`.
- **Estado:** lotes 22 y 24 en Producción; la corrección L-8 en EAR final.

### 4. Asientos: cuadre, atomicidad, usuario y numeración

**`f7bd0064`**
- **Defecto:** `validaDebeHaber` comparaba `Math.abs(debe - haber) > 0.01` sobre `double`. Toleraba un centavo y, según la magnitud, el mismo centavo pasaba o no pasaba.
- **Corrección:** se comparan centavos enteros, de forma exacta y determinista. Antes se midió que no había asientos que dependieran de la tolerancia.
- **Dónde:** `DetalleAsientoServiceImpl.validaDebeHaber`.
- **Propiedad:** no.
- **Scripts:** `crd/sql/214_CIERRE_CARTERA_BANDAS_SIN_CONFIGURAR.sql` (diagnóstico de bandas sin configurar).
- **Estado:** Producción.

**D-034 (`c896042f`)**
- **Defecto:** se podían grabar asientos sin líneas, por ejemplo un devengo de pensión que el cruce absorbía entero.
- **Corrección:** `AsientoContableService` rechaza con `ASIENTO_SIN_LINEAS`, y el devengo sin líneas no crea asiento. El mismo lote ordena la generación de G (G46 antes que G45, G48 antes que G49).
- **Dónde:** `AsientoContableServiceImpl`, `PagoPensionComplementariaServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**U-2 (`894dc5e1`, `1fc24033`, `b1191051`)**
- **Defecto:** los procesos rellenaban el usuario del asiento con `SISTEMA`, `CUADRE` o `SISTEMA_PETRO`, o lo dejaban nulo. No había trazabilidad de quién asentaba.
- **Corrección:**
  - Cada proceso valida primero que el usuario exista (`UsuarioValidacionService`, contra `SCP.PJRQ`). Sin usuario válido no se graba nada y el REST responde 400.
  - Se eliminaron los rellenos.
  - Para el reproceso hay un usuario técnico.
- **Dónde:** `basico/ejb/UsuarioValidacionService`, los REST de cnt/crd/asoprep (`?usuario=` obligatorio), la bandeja de documentos de CXP.
- **Propiedad:** no.
- **Scripts:** `cnt/sql/c20-03-usuario-tecnico-reproceso-control.sql`, `cnt/sql/c20-04-usuario-tecnico-reproceso.sql` y `cnt/sql/omen1-01-asientos-con-usuario-sistema.sql` (diagnóstico).
- **Estado:** Producción.

**U-5 (`0f7d7835`, `5bae67db`; inventario `fd735c32`)**
- **Defecto:** había llamadores que atrapaban la excepción del asiento y seguían. Quedaban pagos, anticipos, aplicaciones o documentos grabados sin asiento, o asientos vivos con el documento anulado. Otros quedaban rollback-only en silencio, con un 500 genérico. Los asientos se hacían en otra transacción o en otro paso, como en la nómina.
- **Corrección:**
  - Hay una defensa central: `generarAsiento`, `anulaAsientoDeDocumento`, `marcaAuditoriaAnulacion`, `insertarCabeceraAsiento` y `generaCabeceraTransferencia` validan el usuario.
  - Se quitaron los `try/catch` que se tragaban el asiento en cxp, cxc y tsr.
  - La respuesta del banco es atómica por lote.
  - Una `Exception` checked se relanza como `IncomeException`.
  - rhh no paga ni cierra sin asiento de rol y de provisiones.
  - `/prst/pagarCuota` y `/prst/pagarMultiplesCuotas`, que no generaban asiento, responden 410.
  - `anulaAsiento(Long)` queda `@Deprecated`.
- **Dónde:** `AsientoContableServiceImpl`, `AsientoServiceImpl` y los llamadores de cxp, cxc, tsr y rhh listados en `cnt/INVENTARIO-ATOMICIDAD-ASIENTOS.md`.
- **Propiedad:** no.
- **Scripts:** `crd/sql/VERIFICACION-PAGOS-MANUALES-SIN-ASIENTO.sql` (solo lectura).
- **Estado:** Producción.

**C12, tipos de asiento automáticos (`e7103b60`, `ed53e8b7`, `43c8202a`)**
- **Defecto:** los asientos automáticos no distinguían ingreso, egreso o diario según tocaran un banco real, y la numeración no identificaba el módulo de origen.
- **Corrección:**
  - Desde la vigencia, el asiento es IN-A/EG-A si entra o sale dinero de un banco real y DI-A si no toca banco.
  - Lleva el módulo de origen y una numeración mensual por módulo (`MOD-AAAA-MM-NNNN`).
  - Los reversos conservan el tipo y el módulo.
  - La fecha de vigencia se lee por empresa del rubro 249 (`CNT_PARAMETROS_ASIENTOS_AUTOMATICOS`). La lectura es por lista y nunca lanza.
  - Créditos y Nómina siguen la misma regla.
- **Dónde:** `AsientoContableServiceImpl` (resolución de tipo y numeración), `TipoAsientoAutomatico`.
- **Propiedad:** no; la vigencia está en el rubro 249.
- **Scripts:**
  - Antes del WAR: `cnt/sql/e2-111-tipos-automaticos-banco-real-y-modulo-origen.sql`.
  - Además: `cnt/sql/c12-01-vigencia-tipos-automaticos.sql`, `cnt/sql/c12-01b-vigencia-tipos-automaticos-produccion.sql` y `cnt/sql/c12-02-bancos-reales.sql` (marca de banco real).
  - Diagnóstico: `cnt/sql/c20-07-diagnostico-ingreso-numerado-como-egreso.sql`.
- **Estado:** Producción.

**C5, cargador de asientos manuales (`90948b14`, `dbc652b4`)**
- **Defecto:**
  - No había una carga masiva y auditable de asientos manuales (apertura y ajustes).
  - El tipo APERTURA (alterno 8) chocaba con EG-A.
- **Corrección:**
  - CSV validado entero antes de grabar:
    - cuadre al centavo;
    - cuenta existente, activa y de movimiento;
    - período abierto;
    - importes con dos decimales;
    - una sola fecha por asiento;
    - centro de costo existente;
    - idempotencia por archivo + número.
  - Un error rechaza todo el archivo, con la lista de errores por línea.
  - `generarAsientoManual` graba con el tipo ya resuelto.
  - APERTURA pasa al alterno 10.
- **Dónde:** `CargaAsientosManualesServiceImpl`, `AsientoContableService.generarAsientoManual`, `AsientoRest` (`/asnt/cargarManuales`, `/asnt/cargarManualesArchivo`).
- **Propiedad:** no.
- **Scripts:** `cnt/sql/c5-01-apertura-alterno-10.sql` (idempotente).
- **Estado:** Producción.

**L56 (`470f357e`)**
- **Defecto:** las observaciones que arma el sistema (`ASNTOBSR`, `EJCCOBSR`) se truncaban por caracteres. Con tildes, el texto superaba los bytes de la columna, y el ORA-12899 tumbaba el asiento o la generación.
- **Corrección:** se truncan por bytes UTF-8 (`TextoBytes`): 1990 para `ASNTOBSR` y 490 para `EJCCOBSR`.
- **Dónde:** `rpr/util/TextoBytes`, `AsientoContableServiceImpl`, `AsientoServiceImpl`, `GeneracionReportesCarteraServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** EAR final.

**N-8, parte contable (`a1548ad4`)**
- **Defecto:** los documentos de compras y gastos no llevaban centro de costo al asiento. Un rechazo por centro dejaba el documento CXP en ERROR, sin poder reintentar.
- **Corrección:**
  - `ContextoCentroCosto` aplica el centro de costo del documento dentro del embudo `generarAsiento`, solo cuando hay contexto activo.
  - El asiento manual lo toma por `DetalleAsientoRest`.
  - El rechazo solo ocurre con la propiedad encendida y ya no deja el documento en ERROR.
  - `GET /cncs/obligatorio` informa si se exige.
- **Dónde:** `cnt/util/ContextoCentroCosto`, `AsientoContableServiceImpl`, `DetalleAsientoRest`.
- **Propiedad:** `saa.cxp.centroCostoObligatorio`, apagada.
- **Scripts:** `tsr/sql/e2-118-egreso-centro-de-costo.md` (columna `TSR.EGRS.CNCSCDGO`; obligatorio antes del WAR).
- **Estado:** EAR final.

### 5. Plantillas y cuentas (ninguna cuenta escrita en el código)

**P1 y P2 (`f3abf5a0`)**
- **Defecto:** los controles de cierre tenían escritas las cuentas puente (1.4.05.05, 2.3.02.05, 1.4.05.10, 2.3.02.10) y los grupos de la ecuación (`SUBSTR(cuenta,1,1)` = 1…5).
- **Corrección:**
  - Las cuentas puente se leen de la plantilla de aplicación (aux1 1–4).
  - Los grupos de la ecuación salen del rubro 250 (`GRUPO_*`).
  - Si falta algo, el control queda en ADVERTENCIA y no usa ninguna cuenta de respaldo.
- **Dónde:** `ControlCierreServiceImpl`.
- **Propiedad:** no.
- **Scripts:** `cnt/sql/c20-01-verifica-rubro-250-y-plantilla-apertura.sql` (verificación).
- **Estado:** Producción.

**P3, P3-arranque y P5 (`81444c13`, `8489b10c`)**
- **Defecto:**
  - El ajuste de bandas ⑨ del cierre de cartera contabilizaba en cuentas escritas (`madre + ".25"`).
  - El redondeo SRI de compras buscaba una cuenta literal, además sin filtrar por empresa.
- **Corrección:**
  - El ⑨ usa la plantilla 37, aux1 85 por tipo de préstamo.
  - En el modo arranque, la cuenta es la banda de mayor `BNDPNMRO` de cada madre en `CRD.BNDP`.
  - El redondeo SRI usa la plantilla nueva alterno 38, aux1 1.
  - Si falta la línea, el proceso se detiene o avisa; nunca hay cuenta por defecto.
- **Dónde:** `CierreCarteraServiceImpl.cuentaQueAbsorbe`, `ParametroContableService.cuentaBandaMayorPorMadre`, `AsientoContableServiceImpl`.
- **Propiedad:** no.
- **Scripts:** `crd/sql/356_SEMILLAS_P3_P5_CUENTAS_A_PLANTILLA.sql` (antes del EAR) y la medición `crd/sql/358`.
- **Estado:** Producción.

**P4-A, P4-B y P4-C (`8de499ae`, `1cbc7f53`, `e0d2179e`)**
- **Defecto:** el cierre de cartera y sus controles tenían escritas la raíz de cartera (1.3), la provisión (prefijo 1.3.99) y los rangos de cuenta de los grupos Q/P/H.
- **Corrección:**
  - La raíz sale del rubro 250, detalle 17.
  - La provisión son las cuentas exactas de las líneas 83 de la plantilla 37, no un prefijo. Sin ellas, el cierre se detiene.
  - El grupo Q/P/H sale del tipo de préstamo del producto de cada banda (`BNDP → CBPR → PRDC`).
  - Una cuenta sin grupo y con saldo da ADVERTENCIA.
  - Todo pasa por un helper único, `ParametroContableService`.
- **Dónde:** `ParametroContableService(Impl)` (`cuentasProvisionCartera`, `gruposBandaCartera`), `CierreCarteraDaoService.selectSaldoContablePorCuentaExcluyendo`, `ControlCierreServiceImpl`.
- **Propiedad:** no.
- **Scripts:** `cnt/sql/c20-02-rubro-250-cuenta-aportes-participes.sql` (detalles 16 y 17; obligatorio) y la medición `crd/sql/359`.
- **Estado:** Producción.

**P8 (`8e2d605b`)**
- **Defecto:** el control B17 de la cuenta 21 contra la G42 usaba el literal `2.1.`.
- **Corrección:** la cuenta sale del rubro 250, detalle 16 (`CUENTA_APORTES_PARTICIPES`). Sin el detalle, el control queda en ADVERTENCIA.
- **Dónde:** `ControlCierreServiceImpl`.
- **Propiedad:** no.
- **Scripts:** `cnt/sql/c20-02-rubro-250-cuenta-aportes-participes.sql`.
- **Estado:** Producción.

**P11 (`1fc24033`)**
- **Defecto:** el gasto sin clasificar de la nota de débito y de la liquidación de compra caía en una cuenta por defecto escrita.
- **Corrección:** sale de la plantilla 38, aux1 2. Sin la línea, se rechaza.
- **Dónde:** `AsientoContableServiceImpl`.
- **Propiedad:** no.
- **Scripts:** `cnt/sql/c20-06-linea-gasto-sin-clasificar-cxp.sql` (obligatorio antes del EAR) y el diagnóstico `cnt/sql/c20-05-diagnostico-gasto-default-cxp.sql`.
- **Estado:** Producción.

**Plantillas nuevas de esta etapa (referencia)**
- **Contenido:**
  - Alterno 40, `CNT REGULARIZACION SALDOS CONTRARIOS` (C52 y L-12).
  - Alterno 41, `CNT CIERRE DEL EJERCICIO` (N-1).
  - Alterno 42, `CNT CUENTAS DE CONTROL DEL SEMAFORO` (CJBM).
- **Constantes:** `rubros/PlantillasContabilidad`.
- **Scripts:**
  - `cnt/sql/415_C52_PLANTILLA_REDONDEO_A_OTROS_INGRESOS.sql`
  - `cnt/sql/416_N1_PLANTILLA_CIERRE_EJERCICIO.sql`
  - `cnt/sql/417_PLANTILLA_CUENTAS_CONTROL_SEMAFORO.sql`
  - Cada semilla se detiene si el alterno ya existe o si una cuenta no está una sola vez como cuenta de movimiento.
- **Estado:** EAR final.

### 6. Asientos de compras, ventas y tesorería (motor `AsientoContableService`)

**Cuadre contra el total del documento (`4ff8a132`, `8f1fd107`)**
- **Defecto:** en las compras, el haber (CxP) se calculaba como la suma del debe. El asiento siempre cuadraba, pero registraba una CxP distinta del `importeTotal` de la factura, con diferencias de centavos.
- **Corrección:**
  - El haber es el total del XML.
  - La diferencia contra el debe construido va a la línea de redondeo SRI.
  - Por encima de 0,50 el proceso aborta, porque puede ser ICE o propina mal clasificados.
  - Se extendió a la liquidación de compra y a la NC de compra, esta última con los argumentos cruzados.
  - La ND ya anclaba en el total y no se tocó.
  - Los documentos de venta quedan fuera a propósito: un descuadre allí es un defecto propio y debe fallar.
- **Dónde:** `AsientoContableServiceImpl` (factura, liquidación y NC de compra).
- **Propiedad:** no.
- **Scripts:** la cuenta de redondeo viene de la plantilla 38 (`crd/sql/356`).
- **Estado:** Producción.

**N2, N2-fix y P12 (`b286f871`, `b4717e03`)**
- **Defecto:**
  - La NC de compra se contabilizaba contra una cuenta por defecto, no contra la factura que modifica.
  - El IVA de NC, ND y liquidación de compra podía caer al IVA de ventas.
- **Corrección:**
  - La NC se contabiliza contra la factura que modifica. Si es de intermediario, en espejo por el total a la cuenta del producto, sin IVA. Si es normal, a la cuenta del producto de cada detalle o al gasto de la factura.
  - El IVA sale de la tabla 17.
  - La glosa de reverso de gasto conserva el texto exacto que identifica el cargador histórico.
- **Dónde:** `AsientoContableServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**Facturas de intermediario (`61fec65d`)**
- **Defecto:** las facturas en las que el fondo solo es intermediario se contabilizaban como gasto propio.
- **Corrección:**
  - Se marcan al registrar, con un producto.
  - El asiento manda el total a la cuenta del grupo del producto e ignora detalles e impuestos; cuadra por construcción.
  - Una validación que el usuario puede corregir responde «pendiente de clasificación» (422) y no marca el documento en ERROR.
- **Dónde:** `AsientoContableServiceImpl`, `ProcesoCargaDocumentosServiceImpl` (cxp).
- **Propiedad:** no.
- **Scripts:** `cxp/sql/lap1-08-factura-intermediario.sql`. La columna nueva es NULLABLE a propósito (ver la regla 16).
- **Estado:** Producción.

**Retención recibida (`32cdede7`)**
- **Defecto:** el titular de una retención recibida es un CLIENTE, pero el asiento pedía la cuenta del rol PROVEEDOR. Los nombres de variables invertidos hacían parecer invertido un asiento cuyos lados estaban bien.
- **Corrección:**
  - La cuenta del titular se toma con `obtenerCuentaCliente` (rol CLIENTE).
  - Nuevo bloqueante `CLIENTE_SIN_CUENTA`.
  - Si hace falta, se crea el titular como cliente sin quitarle el rol de proveedor.
- **Dónde:** `AsientoContableServiceImpl.generarAsientoRetencionCompra`/`V2`, `ProcesoCargaDocumentosServiceImpl`.
- **Propiedad:** no.
- **Scripts:** medición `cxp/sql/e2-10-retenciones-cargadas-con-cuenta-de-proveedor.sql`.
- **Estado:** Producción.

**Anticipo de un proveedor contra la factura de otro (`9db3dd5c`)**
- **Defecto:** el asiento suponía un único titular para los dos lados. Quitar la validación habría acreditado los anticipos del proveedor equivocado.
- **Corrección:** una sobrecarga con dos titulares debita la CxP del proveedor de la factura y acredita los anticipos del proveedor del anticipo. Cada saldo PRCC se mueve en su titular.
- **Dónde:** `AsientoContableServiceImpl`, `AplicacionPagoCxpServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**NC de compra que excede el saldo (`b170ee2b`)**
- **Defecto:** una NC mayor que el saldo de su factura no tenía tratamiento.
- **Corrección:**
  - La NC aplica hasta el saldo y el resto queda como saldo de la NC, con alerta.
  - Ese saldo se puede cruzar contra otra factura o una ND, sin asiento.
  - La devolución del saldo a favor acepta NC.
  - No se puede anular una NC que tenga una devolución activa.
- **Dónde:** `AplicacionPagoCxpServiceImpl`, `NotaCreditoCompraServiceImpl`.
- **Propiedad:** no.
- **Scripts:** `cxp/sql/e2-109-ddl-devolucion-acepta-notas-de-credito.sql` (antes del WAR).
- **Estado:** Producción.

**Devolución de anticipos y egreso con anticipo (`d9753edf`, `a4e1e042`)**
- **Defecto:** no había circuito contable para que un proveedor devolviera un anticipo ni para un egreso pagado con un anticipo (viáticos sin sustento).
- **Corrección:**
  - Devolución: un asiento por el total (debe banco, haber anticipos) más un movimiento bancario en tránsito. La anulación repone todo y rechaza si ya está conciliada.
  - Egreso: nace pagado, con asiento debe cuenta del grupo del producto y haber anticipos.
  - En los dos casos, sin tragarse errores.
- **Dónde:** `DevolucionAnticipoProveedorServiceImpl` (cxp), `EgresoServiceImpl` (tsr), `AsientoContableServiceImpl`.
- **Propiedad:** no.
- **Scripts:** `cxp/sql/e2-78-ddl-devolucion-de-anticipo-proveedor.sql` y `tsr/sql/e2-89-ddl-egreso-pagado-con-anticipo.sql` (antes del WAR).
- **Estado:** Producción.

**Caja chica y cheques (`3e77606f`, `ffc490fe`)**
- **Defecto:**
  - La caja chica se modelaba como un banco ficticio.
  - La lógica de cheques no tenía llamadores.
  - Un gasto de caja chica que pagaba una factura reconocía el gasto dos veces, y la factura se podía pagar dos veces.
- **Corrección:**
  - Caja chica:
    - es un fondo fijo con su propio asiento de gasto;
    - la reposición es un pago normal;
    - el cierre genera el ajuste por la diferencia entre libros y físico;
    - el gasto que paga un documento asienta debe CxP / haber caja y crea la aplicación del pago.
  - Antes de aplicar se valida el proveedor y lo ya comprometido en la bandeja.
  - Anular el gasto reversa también la aplicación.
  - Un pago con cheque nace confirmado y su número va en la glosa.
- **Dónde:** `PagoProgramadoServiceImpl`, `MovimientoCajaChicaServiceImpl`, `AsientoContableServiceImpl`.
- **Propiedad:** no.
- **Scripts:** `tsr/sql/e2-07-aplicacion-desde-caja-chica.sql` y los scripts de `tsr/` del commit.
- **Estado:** Producción.

### 7. Estados financieros, B17 y semáforo de cierre

**C19, motor de estructuras de renglones (`2b851c02`, `a239ee32`, `a4d6842c`)**
- **Defecto:** el B17 de la Superintendencia y el flujo de caja se armaban con scripts fuera del sistema.
- **Corrección:**
  - Un reporte de `CNT.RPRT` puede ser una estructura: renglones propios (`CNT.RNRP`) alimentados por cuentas del plan con reglas con vigencia (`CNT.CRRP`).
  - Las reglas admiten mapeo por prefijo, signo, neto deudor, fórmulas y base por renglón.
  - El archivo sale con el formato oficial: `POST /esrp/generar` y `POST /esrp/archivo`.
  - Validado byte a byte contra un B17 presentado.
  - Corrección posterior: las columnas `CHAR(1)` se leen como texto. Antes daba `ClassCastException` Character→String.
- **Dónde:** `EstructuraReporteServiceImpl`, `cnt/estructura/CalculadorEstructura`, `ArchivoEstructura`.
- **Propiedad:** no.
- **Scripts:** `rpr/sql/C19-01-ddl-estructuras-de-renglones.sql`, `rpr/sql/C19-02-semilla-b17.sql` y `rpr/sql/C19-03-semilla-flujo-de-caja.sql`.
- **Estado:** Producción.

**C19, integración con C17 (`e13c0b40`)**
- **Defecto:** el estado DEFINITIVO de un período se leía del estado 4 de `PRDOESTD`, y el B17 se podía generar con el mes abierto.
- **Corrección:**
  - DEFINITIVO solo con `PRDOCNCR = 1`.
  - Las estructuras que generan archivo exigen el mes cerrado (`REPORTE_MES_NO_CERRADO`).
  - Con `preliminar: true` se generan igual, marcadas como preliminares y con un nombre de archivo `_PRELIMINAR`, que no es presentable.
- **Dónde:** `EstadoPeriodoConsultaImpl`, `EstructuraReporteServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**C19, estados financieros oficiales (`a84bcc6f`)**
- **Defecto:** los balances no tenían título oficial, encabezado institucional ni resultado del ejercicio, y mostraban una suma de grupos sin sentido.
- **Corrección:**
  - `/esfo` arma cada estado con su nombre, su encabezado, el resultado del ejercicio y una línea de descuadre si la ecuación no cierra.
  - Lleva la marca PRELIMINAR o DEFINITIVO, comparativos, notas y firmas desde el rubro 250.
  - Reusa el motor de balances sin cambiarlo.
- **Dónde:** `EstadoFinancieroOficialServiceImpl`; reporte `RPRT_ESTADO_FINANCIERO_OFICIAL`.
- **Propiedad:** no.
- **Scripts:** `rpr/sql/C19-04-estados-financieros-oficiales.sql` (títulos y rubro 250; los firmantes van vacíos hasta confirmarlos).
- **Estado:** Producción.

**C38, flujo de efectivo (`2bab1ae2`)**
- **Defecto:** el estado de flujos de efectivo, el flujo BIESS y el comparativo se hacían fuera del sistema.
- **Corrección:**
  - Flujo indirecto sobre el B17 a dos cortes y flujo directo por la caja con cuentas puente.
  - Las definiciones están en `CNT.RPRT/RNRP/CRRP`; no hay cuentas en Java.
  - PRELIMINAR/DEFINITIVO como el B17.
  - El cierre del ejercicio del 1 de enero se reparte entre utilidad y resultados.
- **Dónde:** `com.saa.ejb.cnt.flujo` (clases puras), `FlujoEfectivoServiceImpl`. REST: `/flef/generar`, `/flef/excel`, `/flef/comparativo`.
- **Propiedad:** no.
- **Scripts:** `rpr/sql/C38-01-semilla-flujo-efectivo-comparativo.sql`.
- **Estado:** Producción.

**C39, parte contable (`0dcb4416`)**
- **Defecto:** el B17 podía salir con renglones negativos que la Superintendencia rechaza.
- **Corrección:**
  - Aviso «SALDO NEGATIVO» al generar el B17.
  - Control `B17_SALDOS_NEGATIVOS` en el semáforo, salvo los renglones de provisión y de orden.
  - El mismo lote agrega la validación previa de las G (`GET /ejrc/validar`).
- **Dónde:** `EstructuraReporteServiceImpl`, `ControlCierreServiceImpl`, `ValidacionEstructurasGService`.
- **Propiedad:** no.
- **Scripts:** `reportes/sql/C39-01-ddl-sg45-origenes.sql`.
- **Estado:** Producción.

**Semáforo base (`85a31c62`)**
- **Defecto:** no existía un control previo al cierre de mes.
- **Corrección:** `GET /prdo/controlCierre/{empresa}/{anio}/{mes}`, de solo lectura, revisa:
  - las cuentas puente;
  - la ecuación contable;
  - la cartera contable contra el módulo por grupo;
  - los bancos contra el último extracto;
  - los asientos descuadrados, en borrador o sin líneas;
  - el B17 contra las G (21 = G42, 1.3 = G48 bruta, 1.3.99 = provisión).
- **Dónde:** `ControlCierreServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**C50 (`9a5a6853`)**
- **Defecto:** las G se generaban y quedaban «válidas» aunque después se reabriera la cartera o se asentara algo en 1.3, 1.4 o 2.1. Además, `selectByMesAnio` no tenía desempate y «la última» ejecución era indeterminada.
- **Corrección:**
  - Cada ejecución guarda la corrida de cartera y la fecha del último asiento.
  - Está DESACTUALIZADA si su corrida ya no es la vigente o si hay asientos posteriores. En ese caso se regenera sola.
  - El semáforo da `G_DESACTUALIZADAS` en ERROR.
  - Se desempata por código.
- **Dónde:** `ActualizacionEjecucionGService(Impl)` (rpr), `ControlCierreServiceImpl`.
- **Propiedad:** no.
- **Scripts:** `rpr/sql/413_C50_EJRC_CORRIDA_Y_ULTIMO_ASIENTO.sql` (obligatorio antes del EAR).
- **Estado:** EAR final.

**C48 (`67adb790`)**
- **Defecto:** el acuerdo, la precancelación y la sustitución dejaban cuotas en estado 7 con fecha de pago nula. Las lecturas al corte las veían como no liquidadas para siempre, y eso distorsionaba cartera y provisión.
- **Corrección:**
  - La fecha de pago de la cuota es la fecha de negocio de la operación. Al anular, la cuota vuelve a vigente y sin fecha.
  - Control `CARTERA_CUOTAS7_SIN_FECHA` en el semáforo y aviso en la previsualización del cierre de cartera.
- **Dónde:** servicios de acuerdo, precancelación y sustitución (crd), `ControlCierreServiceImpl`.
- **Propiedad:** `saa.cartera.bloqueoCuotas7SinFecha`, apagada.
- **Scripts:** `crd/sql/412_C48_DTPRFCPG_CUOTAS_7_SIN_FECHA.sql`. Es un documento revisable: corrige los datos históricos y solo se ejecuta con aprobación.
- **Estado:** EAR final.

**C53, con la corrección de la regresión (`aadc900c`, `a638048e`)**
- **Defecto:**
  - No se detectaban aportes registrados sin asiento.
  - No se comparaba el pasivo 2.1 contable con los aportes vigentes del módulo.
  - En la regresión, el control 2.1 contra el módulo dio un falso positivo grande y no debía bloquear.
- **Corrección:**
  - Controles `APORTES_SIN_ASIENTO` y `APORTES_21_VS_MODULO` (por cuenta CTAP y en total), en REQUIRES_NEW.
  - `APORTES_21_VS_MODULO` queda en ADVERTENCIA y fuera del candado mientras no se calibre contra la G42.
- **Dónde:** `ControlAportesServiceImpl` (crd), `ControlCierreServiceImpl`.
- **Propiedad:** `saa.cartera.bloqueoAportesSinAsiento` y `saa.aportes.control21NivelError`, las dos apagadas.
- **Scripts:** no.
- **Estado:** EAR final.

**L-7 (`33bad269`)**
- **Defecto:** el semáforo no validaba la integridad del archivo B17 que se presenta; tenía una advertencia «pendiente».
- **Corrección:**
  - El control `B17_OFICIAL` en ERROR valida el mismo archivo de `/esrp/archivo`:
    - las líneas declaradas;
    - la suma de control;
    - que cada padre sea la suma de sus hijas;
    - la ecuación con los grupos del rubro 250;
    - que 3403, 3404 y 59 estén en cero de enero a noviembre.
  - Si el B17 no se puede generar, el control da ERROR, nunca OK. Corre en REQUIRES_NEW.
- **Dónde:** `IntegridadB17ServiceImpl`, `ReglaIntegridadB17` (regla pura).
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** EAR final.

**N-13, fix-1130c y esfo-b (`8229cae0`, `17efae60`, `facee457`)**
- **Defecto:**
  - El semáforo no comparaba el estado financiero, el flujo ni los informes de aportes y cartera contra el B17 generado.
  - `REGULARIZAR_SIN_NOVEDAD` era solo una advertencia y contaba asientos, no montos.
  - La primera versión de `ESFO_VS_B17` daba falsos ERROR: agrupaba el estado por el código del plan, mientras que el B17 asigna cuentas a renglones según reglas (por ejemplo, cuentas de 2.5.08 y 2.5.09 van al 2502).
- **Corrección:**
  - Controles nuevos: `ESFO_VS_B17`, `FLUJO_VS_B17` (indirecto = directo = grupo 11), `CPRM_VS_B17_G42` y `CCPM_VS_B17_G48`, cada uno en su REQUIRES_NEW. Si no se puede medir, dan ADVERTENCIA, nunca OK.
  - `REGULARIZAR_SIN_NOVEDAD` pasa a ERROR y se mide por valor.
  - `ESFO_VS_B17` lee el estado por cuenta (las hojas) y lo reagrupa con el mismo `CalculadorEstructura` y las reglas vigentes del B17. Queda en ADVERTENCIA por defecto.
- **Dónde:** `ControlSemaforoCompletoServiceImpl`, `ComparacionesSemaforo`, `RenglonesDesdeEstado`, `SeguimientoNovedadServiceImpl.controlesCierre`.
- **Propiedad:**
  - `saa.esfo.alternoSituacion` y `saa.esfo.alternoResultados`: sin valor por defecto; sin ellas, ADVERTENCIA.
  - `saa.semaforo.esfoNivelError`: apagada.
- **Scripts:** diagnósticos de solo lectura `cnt/esfo-diagnostico-mayorizacion.sql` y `cnt/esfo-diagnostico-2000-en-2502-2503.sql`.
- **Estado:** EAR final.

**Cuenta de jubilados (`251b37d3`, `5e6dcdc9`)**
- **Defecto:** no se controlaba la cuenta de jubilados contra el módulo, el CJBM ni la G44.
- **Corrección:**
  - `JUBILADOS_CUENTA_VS_MODULO` en ERROR: la cuenta de la plantilla 42 (papel 1) contra los APRT tipo 23 vigentes al corte, sin filtrar por estado de la entidad.
  - `CJBM_VS_B17_G44` en ADVERTENCIA. El detalle muestra las entidades que quedan fuera de la G44, agrupadas por estado.
- **Dónde:** `ControlSemaforoCompletoServiceImpl`, `ComparacionesSemaforo`.
- **Propiedad:** `saa.semaforo.cjbmNivelError`, apagada.
- **Scripts:** `cnt/sql/417_PLANTILLA_CUENTAS_CONTROL_SEMAFORO.sql`.
- **Estado:** EAR final.

**Pensiones y bancos en el semáforo (`eeee5b6b`)**
- **Defecto:**
  - No se detectaban pagos de pensión devengados sin su débito de fondo.
  - Los bancos se comparaban solo contra el saldo del extracto.
- **Corrección:**
  - `PGPC_SIN_DEBITO_FONDO` en ERROR.
  - `BANCO_<cuenta>` contra la conciliación cerrada: `SIN_CONCILIACION_CERRADA` es ADVERTENCIA y no bloquea.
  - Aviso cuando el saldo mayorizado y el saldo por asientos difieren.
- **Dónde:** `ControlCierreServiceImpl`, `ControlPensionFondoService` (crd), `ControlBancosConciliacionService` (tsr).
- **Propiedad:** `saa.bancos.semaforoContraConciliacion`, apagada.
- **Scripts:** no.
- **Estado:** EAR final.

**I15 (`4b8eed22`)**
- **Defecto:** la regla de préstamos de la G48 con saldo menor a 20 USD solo quedaba en las observaciones de la ejecución, que nadie revisa.
- **Corrección:**
  - Control `G48_SALDO_MENOR_20` en ADVERTENCIA, con la lista de números de operación (hasta 30). Nunca da ERROR ni bloquea.
  - La condición está en un solo lugar (`CondicionesG48`).
  - Lee por JDBC y atrapa su propio fallo sin marcar la transacción.
- **Dónde:** `ControlCierreServiceImpl.controlesB17G`, `rpr/util/CondicionesG48`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** EAR final.

**#21 de CXP, parte del semáforo (`514e9063`)**
- **Defecto:** una factura del TXT del SRI que el fondo no acepta quedaba como pendiente de registrar para siempre.
- **Corrección:** estado «No aceptada» (8), reversible, con motivo, usuario y fecha. Control informativo `FACTURAS_TXT_NO_REGISTRADAS` en ADVERTENCIA, fuera del candado.
- **Dónde:** cxp, `ControlCierreServiceImpl`.
- **Propiedad:** no.
- **Scripts:** `cxp/sql/omen1-04-no-aceptada-documento-cxp.sql` (seis columnas en `PGS.DCXP` y la fila PDTR 1401; obligatorio antes del WAR).
- **Estado:** EAR final.

### 8. Novedades C25 y C34

**C25 (`7d455707`, `127b368e`)**
- **Defecto:** el seguimiento de las novedades del cuadre (pedidos a otras áreas, decisiones, ajustes) se llevaba fuera del sistema.
- **Corrección:**
  - Siete tablas: DCSN, NVDD, RQNV, RSNV, ADNV, VNNV y HSNV.
  - Carga idempotente por clave, con simulación.
  - Estados derivados de los requerimientos, usuario obligatorio e historial.
  - Asientos de ajuste vinculados y validados contra `CNT.ASNT`.
  - Saldo en vivo de las cuentas por regularizar.
  - Advertencias en el semáforo.
- **Dónde:** `SeguimientoNovedadService(Impl)`. REST: `nvdd`, `rqnv`, `rsnv`, `vnnv`, `adnv`, `dcsn`, `hsnv`.
- **Propiedad:** no.
- **Scripts:** `cnt/sql/C25-01-seguimiento-novedades.sql` (antes del WAR).
- **Estado:** Producción.

**C25b (`fdf76e78`, `3ae38e84`, `d07e9593`)**
- **Defecto:** faltaban la revisión con el cliente, el versionado de las cargas y una ficha de consulta de las referencias.
- **Corrección:**
  - `CNT.RVNM` guarda la revisión del mes con versiones. Una versión mayor pasa la anterior a HISTÓRICA.
  - `GET /nvdd/referencia` da una ficha de solo lectura de cualquier referencia (asiento, préstamo, pago, cuenta, ejecución G y otras).
  - `GET /dcsn/listado` lista las decisiones.
- **Dónde:** `SeguimientoNovedadServiceImpl`, `NovedadRest`.
- **Propiedad:** no.
- **Scripts:** `cnt/sql/C25-02-revision-con-el-cliente.sql`.
- **Estado:** Producción.

**C34, novedades v2 (`8d91e497`, `091938f3`, `4e5173c1`, `5605f253`)**
- **Defecto:** la v1 no permitía justificar líneas por regularizar con un reparto a cuentas ni cruzar salidas con entradas.
- **Corrección:**
  - Líneas por justificar con reparto a una o varias cuentas, de forma total o parcial.
  - Cruce de una salida con una entrada entre cualquier cuenta por regularizar.
  - Pedidos sin cuatro ojos.
  - Resumen con el saldo real de cada cuenta.
  - Descripción para el usuario y glosas sin rutas técnicas.
  - Líneas DESGLOSE por partícipe.
  - Exportación para el reproceso.
  - La v1 no cambia.
- **Dónde:** `SeguimientoNovedadV2Service(Impl)`, `NovedadV2Rest` (`/nvdd2`).
- **Propiedad:** no.
- **Scripts:** `cnt/sql/C34-01-novedades-v2.sql` y `cnt/sql/C34-01b-ck-adnv-dueno-justificacion.sql`.
- **Estado:** Producción.

**C34b (`c8088449`)**
- **Defecto:** al justificar, el reparto no formaba un asiento de regularización completo.
- **Corrección:**
  - El sistema agrega la línea de la cuenta por regularizar en sentido contrario y el usuario reparte al debe o al haber.
  - El asiento tiene que cuadrar; si no, responde 400.
  - Con varias líneas, el centavo de redondeo va a la última fila del sentido del movimiento.
- **Dónde:** `SeguimientoNovedadV2ServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**C34d a C34g, hechos de crédito (`28f92581`, `438b211d`, `22b6c095`, `74d294d8`, `fcf9a660`)**
- **Defecto:** los hechos de crédito (precancelaciones, series, pagos) no se podían registrar con el origen de su dinero ni resolver la diferencia.
- **Corrección:**
  - Un hecho tiene operación, tipo, fecha, valor y orígenes. La suma de orígenes debe ser igual al valor, y un movimiento no se usa por encima de su valor.
  - El valor de una serie o una precancelación lo calcula el SAA con su propia tabla.
  - La diferencia se trata como no debitada, devuelta, adeudada, cruzada con aportes o condonada. La condonación exige decisión y adjunto.
  - Un hecho manda sobre la regla D-125 y deja historial.
  - No crea asientos: el motor queda para la v8.
- **Dónde:** `SeguimientoNovedadV2ServiceImpl`. REST: `/nvdd2/hechos`, `/nvdd2/origenes`, `/nvdd2/hechos/componentes`.
- **Propiedad:** no.
- **Scripts:** `cnt/sql/C34-07-hechos-credito.sql`, `C34-07b-hechos-serie-y-notas.sql`, `C34-07c-diferencia-cruce-aportes.sql` y `C34-07d-diferencia-condonacion.sql`.
- **Estado:** Producción.

**C25-auto (`87a51d65`)**
- **Defecto:** las excepciones del cierre de cartera, el excedente Petro y los saldos contrarios exigían abrir la novedad a mano.
- **Corrección:**
  - `NovedadAutomaticaService` crea una novedad en borrador mediante `cargarLote`. Es idempotente por clave: código = prefijo + CRC32 y huella SHA-1.
  - La fachada es NOT_SUPPORTED y la creación corre en REQUIRES_NEW. Atrapa cualquier falla y nunca deshace la operación de negocio.
  - La C52 solo la crea por el endpoint explícito `POST /prdo/saldosContrarios/{empresa}/{anio}/{mes}/novedad`, nunca desde el GET ni desde el semáforo.
- **Dónde:** `NovedadAutomaticaService(Impl)`, `PeriodoRest`.
- **Propiedad:** `saa.novedades.c25Automatica`, apagada.
- **Scripts:** no.
- **Estado:** EAR final.

### 9. Saldos contrarios, signos por naturaleza y redondeos

**Balances por naturaleza (`b38810d9`, `449226ea`)**
- **Defecto:** el balance calculaba `saldoAnterior + debe - haber` para todas las cuentas. Las acreedoras salían mal.
- **Corrección:** deudora (tipo 1): `+ debe - haber`; acreedora (tipo 2): `- debe + haber`. Una cuenta sin naturaleza lanza error en lugar de suponer deudora.
- **Dónde:** `TempReportesServiceImpl`, `TempReportes`, `PlanCuentaDaoServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**Mayor analítico (`9e0810ae`, `333ceda3`)**
- **Defecto:** el mayor analítico hacía siempre `+ debe - haber` e invertía el signo de pasivo, patrimonio e ingresos. La primera corrección firmó también el saldo anterior, que ya venía firmado, y el mayor descuadró contra el balance.
- **Corrección:**
  - Convención única: el saldo anterior ya viene firmado en origen y se usa tal cual; el incremento de cada fila es `debe - haber` crudo, multiplicado por el signo de la naturaleza.
  - El signo se resuelve una vez por cuenta, no por fila.
  - La convención quedó escrita en el javadoc.
- **Dónde:** `DetalleMayorAnaliticoServiceImpl`, `MayorAnaliticoServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**C28 (`8ef1300a`)**
- **Defecto:** `saldoCuentaFechaEmpresa` sumaba `DTMYSLAC` (guardado siempre como `debe - haber`) al movimiento firmado por naturaleza. En las cuentas acreedoras, el saldo anterior entraba invertido desde el primer mes con mayorización anterior. Afectaba balances, mayor, conciliación bancaria y disponibilidad de pagos.
- **Corrección:** el saldo mayorizado se convierte al signo de la naturaleza antes de sumarlo. Se verificó contra la suma directa de `DTAS` por grupo.
- **Dónde:** `PlanCuentaServiceImpl.saldoCuentaFechaEmpresa`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**C52 (`9623e25b`)**
- **Defecto:** no había control de cuentas con saldo contrario a su naturaleza. Activo acreedor, pasivo o patrimonio deudor, gasto acreedor e ingreso deudor pasaban sin aviso; el B17 netea dentro de un renglón padre y no los ve.
- **Corrección:**
  - Control `SALDO_CONTRARIO_CUENTA` en ERROR: solo cuentas de movimiento y asientos vigentes.
  - El activo de provisión o valuación queda excluido: tercer segmento `99` o nombre que empieza con «(».
  - Los resultados se acumulan en el año sin el asiento de cierre, identificado por la marca `#CIE-` en la observación y no por el tipo de asiento.
  - `POST /prdo/regularizarRedondeos` mueve solo las cuentas de redondeo a otros ingresos. Simula por defecto, es idempotente por marca y no corre con el período cerrado.
  - Para lo demás propone un asiento sugerido, sin grabarlo.
- **Dónde:** `SaldoContrarioCuentaServiceImpl`, `ReglaSaldoContrario`, `PeriodoRest` (`GET /prdo/saldosContrarios`).
- **Propiedad:** no.
- **Scripts:** `cnt/sql/415_C52_PLANTILLA_REDONDEO_A_OTROS_INGRESOS.sql`.
- **Estado:** EAR final.

**L-12 (referencia):** la regularización automática de redondeos dentro de la mayorización está descrita en la sección 2.

### 10. Cierre del ejercicio

**N-1 (`f8964149`)**
- **Defecto:**
  - El B17 de diciembre fue rechazado porque no traía el resultado del ejercicio en 3403/3404.
  - No había un servicio de cierre anual. El heredado `generaAsientoCierre` no tenía llamadores, fechaba el último día del período y no usaba plantilla.
- **Corrección:**
  - `ReglaB17Diciembre` pone `5 − 4` en 3403 (o en 3404 si es pérdida), lo suma a 34 y a 3 sin quitar 4 ni 5, y recalcula la suma de control. Si 3403/3404 ya traen valor, no toca nada y avisa.
  - L-7 exige en diciembre `1 = 2 + 3` y `5 − 4 = 3403 − 3404`.
  - `POST /prdo/cierreEjercicio/{empresa}/{anio}` (simula por defecto) genera el cierre de 4 y 5 contra 3.4.03/3.4.04 y el traslado a 3.4.01/3.4.02. Los dos asientos van fechados el 1 de enero del año siguiente.
  - Es idempotente por la marca `#CIE-<anio>-12-`, exige enero abierto y usuario válido.
- **Dónde:** `cnt/estructura/ReglaB17Diciembre`, `CierreEjercicioServiceImpl`, `ReglaCierreEjercicio`, `ReglaIntegridadB17`.
- **Propiedad:** no.
- **Scripts:** `cnt/sql/416_N1_PLANTILLA_CIERRE_EJERCICIO.sql`.
- **Estado:** EAR final.

### 11. Otros

**Búsqueda por criterios con LIKE (`9f4c6529`)**
- **Defecto:** `selectByCriteria` con LIKE pasaba el valor sin comodines y no encontraba coincidencias parciales.
- **Corrección:** con LIKE, el parámetro es `"%" + valor.toUpperCase() + "%"`. El valor se pasa a mayúsculas pero la columna no: la búsqueda solo funciona sin importar mayúsculas si el dato está guardado en mayúsculas.
- **Dónde:** `basico/utilImpl/EntityDaoImpl.selectByCriteria`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**Mayor analítico en una sola llamada (`f68bc5ee`)**
- **Defecto:** exportar el mayor hacía una petición HTTP por cada cuenta, cientos en paralelo.
- **Corrección:** `GET /myan/detalleReporte/{secuencial}` devuelve todas las filas de una vez, con el asiento anidado para tener el número alterno.
- **Dónde:** `DetalleMayorAnaliticoDaoServiceImpl`, `MayorAnaliticoRest`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**E1, Excel de asientos (`496ca67c`)**
- **Defecto:** no había un listado exportable de asientos por tipo y rango de fechas.
- **Corrección:** `GET /asnt/excel` ordena por número alterno y da subtotales por tipo, total general y un aviso si hay descuadre.
- **Dónde:** `AsientoRest`, `AsientoServiceImpl`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

**Copia de asiento (`481e20bb`)**
- **Defecto:** no se podía copiar un asiento.
- **Corrección:** se copian la cabecera y los detalles a un asiento nuevo. Desde U-2 valida el usuario.
- **Dónde:** `AsientoServiceImpl`, `DetalleAsientoServiceImpl`, `AsientoRest`.
- **Propiedad:** no.
- **Scripts:** no.
- **Estado:** Producción.

---

## Commits de cnt solo en `origin/main` (sin validar, no van en el próximo EAR)

**Lotes cherry-picked:** los originales en `main` de C48, C50, C51, C52, C53 (`6f1d330f`, `9a5b58b3`, `21152018`, `f57431cd`, `ab46141c`) y de los lotes 22 y 24 (`1d70a259`, `3b5ea610`) ya están en `ear/siguiente` o en `prod-1127` con otro hash. No se cuentan aquí.

**Lote VCN 13 (`c11463da`)**
- **Defecto:** la cuenta de un titular podía caer en la del otro rol; el código SRI del IVA no salía del catálogo activo; el anticipo de cliente no creaba movimiento bancario.
- **Corrección:**
  - El respaldo de rol solo se usa si el rol es nulo, y avisa.
  - El IVA sale de la tabla 17 activa (asiento, XML de NC y de liquidación, RIDE).
  - El anticipo de cliente genera su movimiento bancario.
- **Dónde:** `AsientoContableServiceImpl`, cxc, tsr.
- **Estado:** Solo main, sin validar.

**Lote VCN 14b (`9d2858f1`)**
- **Defecto:** borrar un centro de costo o una plantilla con dependientes daba un error genérico; `generaConta` nulo pasaba sin aviso; desmayorizar desvinculaba asiento por asiento.
- **Corrección:**
  - El borrado con dependientes responde 409 con un mensaje claro.
  - `generaConta` nulo deja un aviso en el log.
  - La desmayorización desvincula con un solo `UPDATE`.
- **Dónde:** los REST/servicios de centro de costo y plantilla, `MayorizacionServiceImpl` (nombres de clase no verificados en `main`).
- **Estado:** Solo main, sin validar.

**VCN #2 y #10 (`bd84e90e`)**
- **Defecto:** había un `DELETE` de asientos y escrituras genéricas en 19 REST de cnt que ninguna pantalla usa. El detalle y el subdetalle del asiento se podían escribir con el período cerrado. `FileRest` aceptaba rutas arbitrarias.
- **Corrección:**
  - Se retiran esas escrituras.
  - El detalle y el subdetalle solo se escriben con el período abierto.
  - `FileRest` solo acepta rutas dentro de `saa.upload.dir` o `saa.files.raicesAdicionales`.
- **Dónde:** REST de cnt, `FileRest`.
- **Estado:** Solo main, sin validar.

**VCN #17 y #19 (`d8e27e25`)**
- **Defecto:** el mayor analítico borraba las filas por el secuencial y no por la clave. Varios `delete` y alias no eran válidos en Hibernate 6.
- **Corrección:** se borra por la clave y se corrigen los JPQL de `NaturalezaCuenta`, `PlanCuenta` y `DetallePlantilla`.
- **Scripts:** `sql 393` (rutas fuera de `saa.upload.dir`; solo lectura).
- **Estado:** Solo main, sin validar.

**Cosmético (`4a30ffad`)**
- **Contenido:** corrige la doble codificación de caracteres en los comentarios de `AsientoContableServiceImpl`.
- **Estado:** Solo main, sin validar.

**C19b (`4ed1c88a`)**
- **Contenido:**
  - El B17 y el flujo de caja pasan al motor de balances (`TempReportesService`).
  - Se eliminan `EstructuraReporteService` y `CNT.CRRP` en favor de `CNT.DTRP`.
  - `/esrp` y `/esfo` quedan como alias.
- **Advertencia para el equipo receptor:** es una reestructuración incompatible con las secciones 7 y 10 de este inventario. L-7, N-1 y N-13 están construidos sobre `EstructuraReporteServiceImpl` y `CNT.CRRP`.
- **Scripts:** `rpr/sql/C19-05` y `C19-07`.
- **Estado:** Solo main, sin validar.

---

## Reglas de diseño aprendidas

1. **Una excepción de aplicación con rollback que cruza un EJB condena la transacción aunque se atrape.** Origen: U-5a, C45-5, L-12 y N-7.
   - `IncomeException` y `UsuarioInvalidoException` son `@ApplicationException(rollback = true)`.
   - Cuando cruzan la frontera de un EJB REQUIRED, la transacción queda rollback-only aunque el llamador las atrape. El cliente recibe un 500 genérico y se pierde el mensaje.
   - Lo mismo pasa con una `PersistenceException`.
   - Las lecturas «a ver si existe» se hacen por lista, nunca con `getSingleResult()`: una `NoResultException` dentro del EJB marca rollback. Origen: C12, lectura de vigencia del rubro 249, y C25-auto.
   - `verificaPeriodoAbierto` lanza con rollback: para solo consultar el estado del período se usa otra lectura. Origen: C45-5.
2. **El asiento y el dato de negocio van en la misma transacción. Ningún `catch` se traga el error del asiento.** Origen: U-5.
   - Un lote que absorbe errores por fila solo es válido si cada fila (negocio + asiento) es atómica.
   - Una `Exception` checked no marca rollback: se relanza como `IncomeException` o se llama a `setRollbackOnly()`.
3. **Las lecturas de control corren en REQUIRES_NEW, solo leen y nunca dan OK si no pudieron medir.** Origen: C51, L-7, N-13, C53 e I15.
   - Un fallo del control no puede tumbar el cierre.
   - «No se pudo medir» es ADVERTENCIA.
   - Si el reporte no se puede generar, el control da ERROR.
4. **Los efectos secundarios (novedades, avisos) nunca deshacen la operación de negocio.** Origen: C25-auto y L-12.
   - La fachada es NOT_SUPPORTED, el trabajo corre en REQUIRES_NEW y toda falla se atrapa y se devuelve como texto.
5. **Nunca `now()` como fecha contable.** Origen: `fc34badf`, C45-5, A16 y C48.
   - La fecha de negocio manda.
   - Un reverso va a la fecha del documento o al primer período abierto.
   - La fecha de registro (auditoría) sí es la de hoy.
   - Si falta la fecha de negocio, se rechaza en lugar de suponer hoy.
6. **Fecha, mes/año y período del asiento salen de una sola variable.** Origen: `fc34badf`. Derivarlos de relojes distintos deja un asiento fechado en un mes y periodizado en otro sin ningún error.
7. **Un período cerrado no se toca.** Origen: C17.
   - Anular dentro de un período cerrado se hace con un reverso enlazado en el primer período abierto.
   - Hay una última barrera en `@PrePersist`/`@PreRemove`.
8. **Los períodos se ordenan por fecha, no por la clave primaria.** Origen: C1. Las secuencias no reflejan el orden temporal cuando se cargan meses pasados.
9. **Cuentas siempre por plantilla o parámetro, sin cuenta de respaldo en el código.** Origen: P1–P11, C52 (alterno 40), N-1 (41) y CJBM (42).
   - Si falta la línea, el proceso se detiene o el control queda en ADVERTENCIA.
   - La semilla deja la misma cuenta que estaba escrita, para que el resultado no cambie.
   - Se usan las cuentas exactas, no prefijos.
10. **Truncar por bytes UTF-8, no por caracteres.** Origen: L56 y fix-1130. `VARCHAR2(n)` cuenta bytes, y un texto con tildes revienta con ORA-12899 y tumba el proceso entero.
11. **Comparar dinero en centavos enteros, no `double` con tolerancia.** Origen: `f7bd0064`.
12. **Anclar el asiento al total del documento externo; la diferencia va a una línea de ajuste con tope.** Origen: `4ff8a132`.
    - Un haber derivado del debe cuadra siempre y esconde el error.
    - En los documentos que emite el propio sistema, un descuadre debe fallar.
13. **Una sola convención de signo por naturaleza.** Origen: `9e0810ae`, `333ceda3` y C28.
    - Lo que se guarda (`DTMYSLAC`) es `debe - haber` crudo.
    - Lo que se presenta va firmado por naturaleza.
    - Hay que saber en cuál de las dos convenciones viene cada valor antes de sumarlo.
    - Una cuenta sin naturaleza falla; no se supone deudora.
14. **Regularizar antes de mayorizar.** Origen: L-12. Un período MAYORIZADO no admite asientos, y lo asentado después no entra en los saldos guardados ni en el B17.
15. **Idempotencia por marca en la observación del asiento.** Origen: C52 y N-1.
    - Ejemplos: `C52 REGULARIZACION REDONDEOS AAAA-MM`, `#CIE-AAAA-12-00n`.
    - El asiento de cierre se identifica por esa marca, no por el tipo de asiento, porque los alternos de tipo colisionan.
16. **Un `DEFAULT ... NOT NULL` de Oracle no protege con Hibernate.** Origen: `61fec65d`. Hibernate nombra siempre la columna en el `INSERT`, y el `DEFAULT` solo actúa cuando se omite. La columna nueva va NULLABLE y se inicializa en Java.
17. **Una validación que el usuario puede corregir no deja el documento en ERROR.** Origen: `61fec65d` y N-8. Se responde «pendiente» (422/400) y se permite reintentar.
18. **Las propiedades nuevas nacen apagadas, y apagadas el comportamiento es idéntico.** Origen: C51 y todos los lotes de noviembre. Con el control apagado, la bitácora anota lo que habría bloqueado, para decidir con datos cuándo encenderlo.
19. **Para comparar dos reportes, reusar el mismo motor de agrupación, no reimplementarlo.** Origen: esfo-b. Agrupar por el código del plan cuando el B17 agrupa por reglas dio falsos ERROR.
20. **Desempate determinista en cada «el último».** Origen: C50. Con la misma fecha, «la última ejecución» era indeterminada; se desempata por código.
21. **La integridad se valida sobre el artefacto que se presenta.** Origen: L-7. Se valida el texto del archivo B17 generado, no un recálculo por otra vía.
22. **Un JPQL es un string: compila aunque el campo no exista.** Origen: `f68bc5ee`. Hay que verificarlo contra la entidad.
23. **`EntityDaoImpl.save` hace un `em.merge` desnudo.** Origen: `docs/general/MERGE-DESNUDO-EN-ENTITYDAOIMPL.md` (2026-08-31).
    - Un `PUT` con payload parcial graba `NULL` en todo campo que no venga, incluidas las FK.
    - Es una trampa vigente, no corregida en el DAO. Cualquier actualización debe leer la entidad y copiar solo lo que cambió.


---

# Inventario de mejoras y correcciones: Cuentas por pagar (cxp) y Cuentas por cobrar (cxc) de SAA

**Para:** el equipo que extrae el motor contable de SAA como producto aparte.
**Base medida:** rama `origin/ear/siguiente` (punta `6188a084`, 2026-11-29), que es la base del próximo pase a producción.
**Referencias:** `origin/ear/prod-1127` (lo que corre hoy en producción) y `origin/main` (incluye lotes no validados).
**Fuentes:** `git log` de `src/main/java/com/saa/{ejb,model,ws/rest}/{cxp,cxc}`, `ejb/sri`, `ejb/signature`, `com.saa.rubros`
y los commits de `cnt` que cambian la contabilidad de compras y ventas; documentos de `docs/logica-negocio/{cxp,cxc,sri}`.

**Estado de cada entrada:**
- **Producción**: el commit es ancestro de `origin/ear/prod-1127`.
- **EAR final**: está en `origin/ear/siguiente` y todavía no en producción.
- **Solo main, sin validar**: está en `origin/main` y no en `origin/ear/siguiente`. No se lleva al producto sin validarlo antes.

**Cómo leer las entradas:** las rutas de los scripts son relativas a `docs/logica-negocio/`. «Antes del WAR» quiere decir
que la entidad ya mapea la columna nueva: sin el DDL, toda lectura de la tabla falla con ORA-00904. Las propiedades son
propiedades de sistema de la JVM (`-D...`). En todas, el valor por defecto deja el comportamiento anterior.

---

## Cuentas por pagar (cxp)

### 1. Carga TXT y bandeja electrónica (`DocumentoCxp`, `CargaArchivoTxt`)

**#21: factura del TXT «No aceptada»**
- **Código/lote:** #21 (`514e9063`)
- **Defecto:** el TXT del SRI trae todas las facturas emitidas a nombre de la empresa. Cuando la empresa no se hacía cargo de una (por ejemplo, un servicio no recibido), la factura quedaba pendiente para siempre y no había cómo sacarla de la bandeja.
- **Corrección:** se crea el estado `NO_ACEPTADO = 8`, reversible. Se puede marcar desde los estados 1, 2, 4, 5 y 6, nunca desde 3 (registrado, con asiento) ni desde 7 (anulado, terminal). El motivo es obligatorio. La marca guarda el estado anterior, el usuario y la fecha, y la reversión guarda quién y cuándo. Ningún camino de registro acepta el documento: cargar XML, registrar, crear productos y registrar, marcar reembolso y descargar el XML responden `409 NO_ACEPTADO`. Una nueva carga del TXT lo cuenta como duplicado, y el detector de desaparecidos lo salta. Si un documento no se puede marcar, vuelve en `omitidos` y el lote no falla. La consulta de cargas cuenta `noAceptados` aparte. Se agrega el control `FACTURAS_TXT_NO_REGISTRADAS` al semáforo de cierre: siempre es ADVERTENCIA y nunca entra al candado.
- **Dónde:** `ReglaDocumentoNoAceptado`, `ProcesoCargaDocumentosServiceImpl`, `CargaArchivoTxtServiceImpl`, `DescargaXmlDocumentoServiceImpl`, `DocumentoCxpRest` (`POST /dcxp/noAceptar`, `POST /dcxp/revertirNoAceptado/{id}`), rubro `EstadoDocumentoCxp` y `ControlCierreServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** `cxp/sql/omen1-04-no-aceptada-documento-cxp.sql` (seis columnas en `PGS.DCXP` y el detalle 8 del rubro 175). Es **obligatorio antes del WAR**.
- **Estado:** EAR final.

**Consulta de cargas TXT con filtros**
- **Código/lote:** `eba078f3`
- **Defecto:** el único listado (`getByEmpresa`) devolvía todas las cargas sin filtro ni tope, más de 300, y la consulta era impracticable.
- **Corrección:** `GET /crtx/buscar` filtra por empresa (obligatoria), rango de fecha de carga, período contable, nombre de archivo y estado. El tope por defecto es 100 y el máximo 500. Los contadores de registrados y pendientes salen de una sola consulta agrupada, no de una consulta por fila.
- **Dónde:** `CargaArchivoTxtRest`, `CargaArchivoTxtServiceImpl` y su DAO.
- **Propiedad / Scripts:** ninguno.
- **Estado:** Producción.

**«Mantener» una novedad dejaba el documento atrapado**
- **Código/lote:** `ca2153e1`
- **Defecto:** `resolverNovedad` tiene dos ramas. REEMPLAZAR devolvía el documento a XML_CARGADO, pero MANTENER solo cambiaba `estadoNovedad` y dejaba `estadoDocumento` en NOVEDAD (5). La pantalla decide los botones por ese estado, así que el documento ya no se podía registrar nunca.
- **Corrección:** MANTENER devuelve el estado operativo: XML_CARGADO si el documento tiene XML y LEIDO si no lo tiene. El criterio de «tiene XML» es el mismo de la descarga del XML. Es seguro porque un documento ya registrado nunca llega a NOVEDAD.
- **Dónde:** `ProcesoCargaDocumentosServiceImpl.resolverNovedad`.
- **Estado:** Producción.

**Anular y recontabilizar un documento CXP sin borrar nada**
- **Código/lote:** `8a0d7743`
- **Defecto:** la única salida era revertir el documento, lo que borraba la factura. Con pagos o negociaciones enlazados, eso fallaba con ORA-02292, y faltaban guardas para dos de las siete entidades que referencian la factura (`PGS.PGTR` y `PGS.PGNG`).
- **Corrección:** hay dos operaciones.
  - **(A) Anulación verdadera:** la factura queda anulada y el documento pasa a `ANULADO = 7`, un estado terminal distinto de REVERTIDO (6).
  - **(B) Recontabilizar, en dos pasos:** `anularContabilidad` deja el documento en XML_CARGADO con el asiento anulado; se corrige el catálogo; `recontabilizar` genera el asiento nuevo y el documento vuelve a REGISTRADO_BD (3). Si falla, el documento queda en XML_CARGADO para reintentar.
  - Un pago vigente bloquea con 409. Una negociación se desvincula, porque su FK es opcional.
- **Dónde:** `ProcesoCargaDocumentosServiceImpl` (`revertirDocumento`, `anularContabilidad`, `recontabilizar`) y el REST de carga de documentos.
- **Scripts:** `cxp/sql/e3-01-estado-anulado-documento-cxp.sql` (rubro 175, estado 7), antes del WAR.
- **Estado:** Producción.

**Anular desde la bandeja exige la contabilidad anulada; retención recibida anulada fuera del ATS**
- **Código/lote:** `a4586614` (y la especificación `66d1e8e5`)
- **Defecto:** cuando un cliente anulaba ante el SRI una retención que nos había hecho, la bandeja no tenía cómo anularla. La retención seguía viva en `RCV2/DRC2` (entraba al ATS) y seguía abonando a la factura de venta.
- **Corrección:** anular desde la bandeja exige que la contabilidad ya esté anulada. En una retención recibida se inactivan `RCV2/DRC2` (o `RTCM/DRCM`) para que no entre al ATS, y se reversa su abono a la factura de venta sin tocar el asiento ya anulado.
- **Dónde:** `ProcesoCargaDocumentosServiceImpl` (anulación desde la bandeja) y `AplicacionPagoCxcServiceImpl`.
- **Estado:** Producción.

**La retención recibida aparecía en cero en la consulta de documentos**
- **Código/lote:** `35cf5ecc`
- **Defecto:** el TXT trae subtotal, IVA y total en 0,00 para una retención, y así se grababa en `DocumentoCxp`.
- **Corrección:** `DocumentoCxp.importeTotal` toma lo retenido, la suma que ya se grababa en `RCV2`. El subtotal y el IVA quedan en 0. Ningún lector dependía del cero: se midió antes de cambiarlo.
- **Dónde:** `ProcesoCargaDocumentosServiceImpl.registrarRetencionCompraV2`.
- **Estado:** Producción.

**Descargar el XML de un documento de compra**
- **Código/lote:** `26fb5793`
- **Corrección:** `GET /carga-documentos/xml/{id}` resuelve la ruta del documento o de su tabla `Path*` contra `saa.upload.dir` y la confina ahí: una ruta que se sale de esa carpeta no se lee. Devuelve el archivo en Base64. Sin XML responde 404 con mensaje, nunca un archivo vacío.
- **Dónde:** `DescargaXmlDocumentoServiceImpl` y `ProcesoCargaDocumentosRest`.
- **Estado:** Producción.

**Observación adicional al registrar un XML**
- **Código/lote:** `de9add7f`
- **Corrección:** se crea la columna `PGS.DCXP.DCXPOBAD`. Solo `registrarBD` la escribe, y todo asiento del documento la agrega al final de su observación.
- **Scripts:** `cxp/sql/e2-48-observacion-adicional-documento-cxp.sql`, antes del WAR.
- **Estado:** Producción.

### 2. XML y registro de documentos (factura, NC, ND, liquidación y nota de venta de compra)

**Reparto de bases por tarifa (0 %, no objeto, exento, 5 % y 8 %)**
- **Código/lote:** `774dc0e0`, `b6dd7bcb`, `296fa0c9` y `f3a31602`
- **Defecto:** el reparto por tarifa no existía en ningún punto. Una compra con cualquier porción al 0 % se declaraba entera como gravada. La NC, la ND y la liquidación ni siquiera tenían las columnas.
- **Corrección:**
  - Hay una sola clase de reparto, `BasesPorTarifa`. Recorre el detalle una vez y clasifica por el `codigoPorcentaje` del XML. La usan los cuatro documentos de compra y la nota de venta manual.
  - Un `codigoPorcentaje` nulo no se cuenta como gravado: no suma a ningún grupo y deja traza.
  - La ND no trae impuesto por línea, así que reparte desde el bloque de impuestos de cabecera.
  - El ATS resta tres grupos (0 %, no objeto y exento), no cinco, porque el 5 % y el 8 % son «tarifa distinta de 0 %».
  - Por decisión del usuario, el código 7 (exento) se suma a la base 0 %: el formulario del SRI (DIMM) no muestra la base exenta.
  - Los códigos que no trasladan IVA (0, 6 y 7) viven en un solo helper, `sinIva`.
  - El reparto corre **antes** de agregar las líneas de terceros, para no sumarlas dos veces.
- **Dónde:** `com.saa.ejb.cxp.serviceImpl.BasesPorTarifa`, `ProcesoCargaDocumentosServiceImpl` (los cuatro registradores) y `FacturaCompraServiceImpl.registrarNotaVentaManual`.
- **Scripts:** `cxp/sql/e2-61-columnas-por-tarifa-en-los-documentos-de-compra.sql` (antes del WAR); `cxp/sql/e2-62-recalculo-historico-de-las-bases-por-tarifa.sql` y `sri/sql/e2-88-exento-pasa-a-base-cero.sql` (datos históricos).
- **Estado:** Producción.

**La contribución a bomberos y la tasa de basura son base no objeto de IVA**
- **Código/lote:** `efe8003d`
- **Defecto:** los valores de terceros de las planillas eléctricas se mandaban a la base 0 % (`SUBCERO`), y el ATS emitía `baseNoGraIva` siempre en 0,00.
- **Corrección:** los valores de terceros van a `SUBNOOBJ`, la línea de detalle nace con el código 6 y el ATS emite `baseNoGraIva` desde ese campo. La base gravada pasa a ser `SUBTOTAL − SUBCERO − SUBNOOBJ`. El umbral de formas de pago (USD 500) suma también la base no objeto.
- **Dónde:** `ProcesoCargaDocumentosServiceImpl` (`leerValoresTerceros`) y `GeneradorAtsServiceImpl`.
- **Scripts:** `sri/sql/e2-55-base-no-objeto-de-iva.sql`, antes del WAR.
- **Estado:** Producción.

**G04: aviso cuando no se leen los valores de terceros**
- **Código/lote:** G04 (`63da0eae`)
- **Defecto:** si `leerValoresTerceros` fallaba (por una excepción, un texto que daba 0 o la falta de detalle de productos), la planilla quedaba registrada por menos de lo pagado, sin ningún aviso.
- **Corrección:** se devuelve `advertenciaValoresTerceros` en la respuesta y el aviso se concatena en `DCXPOBSR`, truncado a 2000 bytes, sin pisar el sustento. El cambio es solo aditivo.
- **Dónde:** `ProcesoCargaDocumentosServiceImpl.leerValoresTerceros`.
- **Propiedad:** ninguna.
- **Estado:** EAR final.

**El asiento de compra cuadra contra el importe total del comprobante**
- **Código/lote:** `4ff8a132`, `8f1fd107` y `81444c13` (P3/P5)
- **Defecto:** el HABER (cuenta por pagar) se calculaba como la suma del DEBE. El asiento siempre cuadraba, pero registraba una CxP distinta de la factura, a veces por un centavo.
- **Corrección:**
  - El HABER es `importeTotal` del XML, y la diferencia contra el DEBE construido va a la línea de «diferencia por redondeo SRI».
  - Si la diferencia supera 0,50, el proceso **aborta**: puede ser ICE o propina mal clasificados.
  - Aplica a la factura, la liquidación y la NC de compra. En la NC el signo va invertido, porque la CxP está en el DEBE.
  - La ND ya anclaba en el total y no se toca.
  - Las ventas quedan fuera a propósito: ahí los totales los calcula el propio sistema, y una diferencia debe fallar.
  - La cuenta de ajuste sale de plantilla (P3/P5), no de un número escrito en el código.
- **Dónde:** `AsientoContableServiceImpl` (`generarAsientoFacturaCompra`, `generarAsientoLiquidacionCompraCompra` y `generarAsientoNotaCreditoCompra`), rubros `PlantillasCxp` y `CxpLineaAsiento`.
- **Scripts:** `crd/sql/356_SEMILLAS_P3_P5_CUENTAS_A_PLANTILLA.sql` (plantilla 38, aux1 1), antes del EAR.
- **Estado:** Producción.

**N2 / P11 / P12: la NC de compra contra su factura y sin cuentas por defecto**
- **Código/lote:** N2 (`b286f871`, `b4717e03`), P11 (`1fc24033`, `b1625f1b`) y P12
- **Defecto:**
  - La NC de compra se contabilizaba contra una cuenta de gasto por defecto. Por ejemplo, una NC sobre una factura de intermediario iba a servicios básicos.
  - El gasto sin clasificar de la ND y de la liquidación caía al gasto del primer grupo de producto.
  - El IVA de compras de NC, ND y liquidación podía caer al IVA de ventas.
  - Todos estos respaldos eran silenciosos.
- **Corrección:**
  - La NC se contabiliza contra la factura que modifica. Si la factura es de intermediario, se hace un espejo por el total a la cuenta del producto intermediario, sin IVA. Si es normal, cada detalle va a la cuenta de su producto o al gasto de la factura.
  - El gasto sin clasificar de la ND y la liquidación sale de la plantilla 38 (aux1 2).
  - El IVA sale de la tabla 17 sin respaldo al de ventas.
  - La línea de reverso conserva el texto exacto «NC Compra reverso gasto», del que depende el cargador histórico.
- **Dónde:** `AsientoContableServiceImpl` (NC, ND y liquidación de compra) y `AsientoServiceImpl`.
- **Scripts:** `cnt/sql/c20-06-linea-gasto-sin-clasificar-cxp.sql` (antes del EAR) y `cnt/sql/c20-05-diagnostico-gasto-default-cxp.sql` (diagnóstico). En la base de este cliente los datos se corrigieron con `cxp/sql/omen1-01..03`; esos scripts son específicos y no se replican.
- **Estado:** Producción.

**Factura de intermediario**
- **Código/lote:** `61fec65d` (y la exclusión del ATS y del 104 en `5901c8ef` y `8aaafe62`)
- **Defecto:** algunas facturas no son gasto del fondo, porque el fondo es intermediario. No había forma de contabilizarlas como tales.
- **Corrección:**
  - Al registrar, la factura se marca (`FCTCESIN`) y se elige un producto (`FCTCPRIN`). El asiento ignora detalles e impuestos y lleva el total a la cuenta del grupo de ese producto. Cuadra por construcción, porque las dos líneas salen del mismo número.
  - Las validaciones son **bloqueantes recuperables**: el documento sigue en XML_CARGADO y la respuesta es 422. No lanzan `IncomeException`, porque eso dejaría el documento en ERROR, sin reintento.
  - Las facturas de intermediario salen del ATS y del cuadre del 104.
  - Límite conocido: el registro por lote no puede marcarlas.
- **Dónde:** `ProcesoCargaDocumentosServiceImpl.registrarDocumentoBD`, `AsientoContableServiceImpl` y `GeneradorAtsServiceImpl`.
- **Scripts:** `cxp/sql/lap1-08-factura-intermediario.sql`, antes del WAR. `FCTCESIN` es anulable a propósito (ver la regla 3).
- **Estado:** Producción.

**Nota de venta de compra manual, sin XML**
- **Código/lote:** `59990c5b`, `c0462a8e`, `4b2787d4`, `296fa0c9`, `e8d68ebf` y `1b44e51c` (y una parte de `de9add7f`)
- **Defecto:** las notas de venta nunca traen XML, y no había cómo registrarlas. El `POST /fctc` genérico no valida, no crea detalles, no resuelve el sustento ni genera el asiento. Más tarde se vio que la pantalla mandaba la base 0 % en 0 y el ATS declaraba toda la base como gravada, o con todas las bases en 0.
- **Corrección:**
  - `POST /fctc/manual` (`registrarNotaVentaManual`, REQUIRED, todo o nada) registra una `FacturaCompra` con tipo de comprobante 02.
  - Bloqueantes (respuesta 200 con `exito=false`): proveedor sin cuenta, tipo de asiento no configurado, productos sin clasificar, grupos sin cuenta contable y duplicado. Los códigos se unificaron con los de la carga automática, porque el frontend mapea el texto exacto.
  - La línea sin código se trata como 0 %. Sin IVA ni línea gravada, la base 0 % sale del detalle.
  - Subtotal 0 con total mayor que 0 es bloqueante.
  - El número se normaliza a 3-3-9 dígitos.
  - El asiento nombra al proveedor.
- **Dónde:** `FacturaCompraServiceImpl.registrarNotaVentaManual`, `FacturaCompraRest`, DTO `SolicitudNotaVentaCompra*` y `BasesPorTarifa`.
- **Scripts:** ninguno de DDL. Hubo correcciones de datos históricos, que no se replican: `sri/sql/e2-94-notas-de-venta-septiembre-subtotal.sql` y `cxp/sql/e2-47-nota-venta-numero-a-15-digitos.sql`.
- **Estado:** Producción.

**La NC de compra que excede el saldo de su factura**
- **Código/lote:** `b170ee2b` y `d44618b8`
- **Defecto:** una NC mayor que el saldo de la factura se bloqueaba.
- **Corrección:**
  - La NC se aplica solo hasta el saldo de la factura, y el resto queda como saldo de la NC. Se emite una alerta, no un bloqueo.
  - El saldo se puede cruzar contra otra factura o contra una ND del proveedor (`aplp/cruzarNotaCredito`, sin asiento), o devolverse por transferencia o cheque.
  - Endpoints de consulta: `ntcc/disponibles`, `ntdc/pendientes` y `aplp/porNotaCredito`.
  - No se anula una NC que tenga una devolución activa.
- **Dónde:** `AplicacionPagoCxpServiceImpl` y `DevolucionAnticipoProveedorServiceImpl`.
- **Scripts:** `cxp/sql/e2-109-ddl-devolucion-acepta-notas-de-credito.sql`, antes del WAR.
- **Estado:** Producción.

**Documentos de seguros bloqueados hasta que crédito los libere**
- **Código/lote:** `dadf5109`
- **Corrección:** la factura de seguros nace bloqueada, con tres candados y el mismo mensaje: en la aplicación de pago y en registrar y aprobar el pago programado. La ND de seguros se contabiliza, pero no se aplica a la factura hasta que se libere. Se agrega el servicio `@Local` `DocumentoSeguroCxpService`, para que crédito lo llame dentro de su propia transacción.
- **Scripts:** `cxp/sql/e2-79-ddl-documentos-de-seguros.sql` (columnas `xxxxESSG/xxxxPOSG` en FCTC, NTDC, NTCC y DCXP), antes del WAR.
- **Estado:** Producción.

**FK de producto en el detalle de la factura de compra**
- **Código/lote:** `2ed8ff96`
- **Defecto:** `PGS.DFCC.PRODUCTO` no tenía FK, así que se podían borrar productos en uso. Quedaron líneas huérfanas, y el mismo producto llegó a contabilizarse en dos cuentas distintas.
- **Corrección:** se crea la FK `ENABLE NOVALIDATE`. Protege desde ahora sin exigir reescribir el historial.
- **Scripts:** `cxp/sql/01-fk-producto-detalle-factura.sql`.
- **Estado:** Producción.

**G05: la búsqueda de factura de compra por número excluye las anuladas**
- **Código/lote:** G05 (`63da0eae`)
- **Defecto:** `selectFacturaByNumero` no filtraba por estado. Con una factura anulada y otra vigente del mismo número, nueve llamadores fallaban con «más de una factura», entre ellos NC, ND, el cruce de NC, la retención emitida y la carga histórica.
- **Corrección:** el filtro es `estado activo y (estadoEmision nulo o distinto de ANULADA)`. El valor 3 deja de ser un literal y pasa al rubro `EstadoEmisionFacturaCompra.ANULADA`, que usan los DAO de aplicación, de factura y de ND.
- **Dónde:** `AplicacionPagoCxpDaoServiceImpl`, `FacturaCompraDaoServiceImpl`, `NotaDebitoCompraDaoServiceImpl` y `com.saa.rubros.EstadoEmisionFacturaCompra`.
- **Propiedad:** ninguna. Es una guarda.
- **Estado:** EAR final.

### 3. Retenciones y sustento SRI (lado compras)

**La retención recibida es de un CLIENTE, no de un proveedor**
- **Código/lote:** `32cdede7`
- **Defecto:** el emisor de una retención recibida (que nos retiene a nosotros) se trataba como proveedor: se pedía la cuenta y el rol equivocados. Los lados del asiento estaban bien, pero los nombres de las variables estaban invertidos, y eso hacía parecer invertido un asiento correcto.
- **Corrección:** la cuenta sale del rol CLIENTE (`obtenerCuentaCliente`), con el bloqueante `CLIENTE_SIN_CUENTA`. `obtenerOAutoCrearCliente` agrega el rol Cliente sin quitar el de Proveedor. Las variables se renombraron.
- **Dónde:** `AsientoContableServiceImpl.generarAsientoRetencionCompra/V2` y `ProcesoCargaDocumentosServiceImpl.registrarRetencionCompra/V2`.
- **Scripts:** `cxp/sql/e2-10-retenciones-cargadas-con-cuenta-de-proveedor.sql` (medición previa).
- **Estado:** Producción.

**La retención recibida queda en el titular de la factura que afecta**
- **Código/lote:** `147d1b50`
- **Defecto:** el proveedor de la `RCV2` salía de `buscarTitularPorRuc`, mientras el abono iba a la factura. Con titulares duplicados, la retención no se listaba para el cliente de la factura.
- **Corrección:** el titular se toma de la factura afectada.
- **Estado:** Producción.

**Una retención en cero ya no queda con «cruce pendiente»**
- **Código/lote:** `de9add7f`
- **Corrección:** una retención de total 0,00 no tiene nada que cruzar y deja de marcarse como pendiente.
- **Estado:** Producción.

**D-126 / C37: sustento tributario por centro de costo**
- **Código/lote:** C37 (`96d9d1da`)
- **Defecto:** el sustento se decidía solo por la presencia de IVA (01). La carga histórica nunca llamaba a `resolverSiFalta`, así que facturas y NC quedaron sin sustento. El ATS podía salir con `codSustento` vacío, y el 104 mandaba en silencio las compras sin sustento a «sin derecho a crédito».
- **Corrección:**
  - La regla usa el centro de costo de las líneas del asiento (`CNT.DTAS`). Con IVA, un centro del rubro 251 da 01 y cualquier otro da 02. Sin IVA da 02. Las excepciones por grupo (03, 04, 06, 07 y 08) siguen ganando.
  - Endpoints nuevos: `GET /fctc/sustentoEvaluar/{id}` y `GET /fctc/sustentoVerificar`, este último de solo lectura.
  - El ATS declara con la regla y avisa. Si ni la regla lo resuelve, se detiene y lista los documentos.
- **Dónde:** `SustentoTributarioServiceImpl` y `GeneradorAtsServiceImpl`, más el cuadre del 104 y la carga histórica.
- **Scripts:** `sri/sql/C37-01-rubro-centros-credito-tributario.sql` (rubro 251). El DDL del sustento es `sri/sql/02-sustento-tributario.sql`.
- **Estado:** Producción.

**N-8 (a): compra con IVA y sin centro de costo da sustento 02**
- **Código/lote:** N-8 a / G01 (`a1548ad4`)
- **Defecto:** con IVA y sin centro de costo salía 01 (crédito tributario). Así se tomaba crédito de IVA sin derecho.
- **Corrección:** con la propiedad encendida sale 02 (regla `REGLA_IVA_SIN_CENTRO_02`), con aviso. Si falta el rubro de centros con crédito, queda como antes.
- **Dónde:** `SustentoTributarioServiceImpl.evaluar` y `ResultadoSustento`.
- **Propiedad:** `saa.sri.sustentoSinCentroCosto02`, por defecto `false`.
- **Estado:** EAR final.

**N-8 (c): el `codSustento` del XML de retención sale de la factura**
- **Código/lote:** N-8 c / G03 (`a1548ad4`)
- **Defecto:** el XML de retención llevaba `codSustento` fijo en 02, aunque la compra fuera 01 (por ejemplo, arriendos).
- **Corrección:** con la propiedad encendida, el valor sale del sustento guardado del documento sustento. Si ese valor es nulo o no es de dos dígitos, se usa 02. Solo afecta a los XML nuevos.
- **Dónde:** `com.saa.ejb.cxc.util.SustentoRetencion` y `RetencionV2ServiceImpl.generarXMLContentRetencionV2`.
- **Propiedad:** `saa.sri.retencionSustentoDeLaFactura`, por defecto `false`.
- **Estado:** EAR final.

### 4. Centro de costo

**N-8 (b): centro de costo por documento en compras y gastos**
- **Código/lote:** N-8 b1/b2 (`a1548ad4`, diseño en `50296546`, `528b3b9a`, `a3472514`, `4f5b5fb9` y `73d5a327`)
- **Defecto:** ninguna pantalla de compras ni de gastos capturaba el centro de costo, así que el sustento por centro (D-126) no tenía datos reales. Exigir el centro sin un selector habría bloqueado todas las compras.
- **Corrección:**
  - Se acepta `idCentroCosto` (Long) en seis caminos: `registrarBD`, `registrarLote` (se aplica a todo el lote), `crearProductosYRegistrar`, `POST /fctc/manual`, el gasto de caja chica y el egreso.
  - El centro se aplica solo a las líneas cuya cuenta tiene `naturalezaCuenta.manejaCentroCosto = 1`, mediante `ContextoCentroCosto`, en el embudo `generarAsiento`, y solo cuando hay contexto activo.
  - El asiento manual se valida en `DetalleAsientoRest`.
  - El centro debe estar activo y ser de tipo 2. Si no, la respuesta es `400 CENTRO_COSTO_INVALIDO`, siempre que el campo llegue.
  - Con la propiedad encendida, una línea sin centro da `400 CENTRO_COSTO_OBLIGATORIO`.
  - `GET /rest/cncs/obligatorio` expone la propiedad al frontend. Si el endpoint falla, el frontend lo trata como `false`.
  - **Un rechazo por centro ya no deja el documento CXP en ERROR.**
  - Orden de despliegue: el frontend va junto con el backend o después, nunca antes.
- **Dónde:** `ContextoCentroCosto`, `CentroCostoObligatorio`, `CentroCostoServiceImpl`, `AsientoContableServiceImpl`, `ProcesoCargaDocumentosServiceImpl`, `ProcesoLoteCxpServiceImpl`, `FacturaCompraRest`, `EgresoServiceImpl` y `MovimientoCajaChicaRest`.
- **Propiedad:** `saa.cxp.centroCostoObligatorio`, por defecto `false`. Gobierna compras, gastos y asiento manual.
- **Scripts:** `tsr/sql/e2-118-egreso-centro-de-costo.md` (`TSR.EGRS.CNCSCDGO`), antes del WAR.
- **Estado:** EAR final.

### 5. Pagos programados, anticipos y bancos (`PGS.PGTR`, `APLP`)

**Las guardas contra duplicados no veían los pagos POR_APROBAR**
- **Código/lote:** `33b6fe65`, `4827f836` y `01d6d5e0`
- **Defecto:** `selectVigentesByFactura` y `selectVigentesByOrigen` consideraban vigentes los estados 1, 2 y 3, pero no 0 (POR_APROBAR). Ese es justo el estado en que nace un pago sin cuenta de origen, que es el flujo normal. El resultado:
  - se podía pagar dos veces la misma factura;
  - la guarda «un documento no puede tener dos órdenes vivas» era inútil para los ocho llamadores de `registrarPagoDeOrigenExterno`;
  - anular un anticipo dejaba vivo su pago POR_APROBAR.
- **Corrección:** se agrega POR_APROBAR a esas consultas. RECHAZADO y ANULADO siguen fuera. Se agrega `GET /pgtr/facturasComprometidas/{idTitular}` para que el combo excluya las facturas cubiertas.
- **Dónde:** `PagoProgramadoDaoServiceImpl`, `PagoProgramadoServiceImpl.validaValorContraSaldo` y `AnticipoProveedorServiceImpl.anularAnticipo`.
- **Estado:** Producción.

**El titular deja de ser obligatorio en el pago programado**
- **Código/lote:** `1440b567`
- **Defecto:** `PGTRTTLR` era NOT NULL y `registrarPagoDeOrigenExterno` no pone titular (una caja chica no es un tercero). Todo pago de origen externo fallaba con ORA-01400.
- **Scripts:** `tsr/sql/06-pgtr-titular-nullable.sql`.
- **Estado:** Producción.

**Pagar una liquidación de compra**
- **Código/lote:** `cd800803`
- **Defecto:** `PGTR` solo podía apuntar a una factura, así que la liquidación nunca se podía pagar. Un pago de liquidación caía en la rama de factura y fallaba después de salir al banco.
- **Corrección:** se agrega `PGTRLQCC`, excluyente con la factura, en los cuatro caminos (por aprobar, cheque, transferencia y débito automático). La contabilización tiene una rama propia, con la aplicación sobre la liquidación y el recálculo de `LQCCEPAG`.
- **Scripts:** `cxp/sql/e2-41-pago-programado-a-liquidacion-de-compra.sql`, antes del WAR.
- **Estado:** Producción.

**Cruzar anticipos contra liquidaciones de compra**
- **Código/lote:** `9f875758` y `6d59652a`
- **Defecto:** `APLP` no tenía FK a la liquidación. Además, el reverso resolvía el titular solo desde la factura, así que al reversar un cruce contra una liquidación no se devolvía el saldo global de anticipos, en silencio.
- **Corrección:**
  - Se agregan `APLPLQCC` y `LQCCEPAG`, con el invariante «una aplicación afecta a una factura o a una liquidación, nunca a las dos ni a ninguna».
  - Se agregan los endpoints `/aplp/saldoLiquidacion` y `/aplp/liquidacion/{id}`. No se reutilizan los de factura, porque FCTC y LQCC usan IDENTITY con numeraciones independientes (ver la regla 11).
  - La anulación de la liquidación tiene cascada y responde 409.
- **Scripts:** `cxp/sql/lap1-10-cruce-anticipo-liquidacion.sql`, antes del WAR. `APLPFCTC` pasa a aceptar NULL.
- **Estado:** Producción.

**Cruzar el anticipo de un proveedor contra la factura de otro**
- **Código/lote:** `9db3dd5c`
- **Corrección:** se agrega el flag `permitirOtroProveedor`. El asiento debita la CxP del proveedor de la factura y acredita los anticipos del proveedor del anticipo, mediante una sobrecarga de dos titulares. El saldo del anticipo (`PRCC`) se valida, se descuenta y se repone en el titular del anticipo.
- **Dónde:** `AplicacionPagoCxpServiceImpl` y `AsientoContableServiceImpl`.
- **Estado:** Producción.

**Devolución del saldo de anticipos de un proveedor**
- **Código/lote:** `d9753edf` (extendida a NC en `b170ee2b`)
- **Corrección:** `POST /dvpr/registrar` cubre uno o varios anticipos con un depósito: un asiento por el total, un movimiento bancario en tránsito, y la baja del saldo de cada anticipo y del `PRCC` tipo 2. `anular` repone todo, sin tragarse errores, y rechaza la operación si el movimiento ya está conciliado. Es la primera anulación del sistema que verifica la conciliación.
- **Scripts:** `cxp/sql/e2-78-ddl-devolucion-de-anticipo-proveedor.sql` (`PGS.DVPR`, `PGS.DDPR`), antes del WAR.
- **Estado:** Producción.

**El saldo global de anticipos (`PRCC` tipo 2) ya no se descuadra en silencio**
- **Código/lote:** `34609bd5`
- **Defecto:** `actualizarSaldoInicialPrcc` se tragaba el error cuando faltaba la cuenta de anticipos. Además, al editar `PersonaCuentaContable` se pisaba el saldo persistido, y al crearla nacía en 0.
- **Corrección:** el error se propaga con un mensaje claro y, dentro de un lote bancario, revierte el lote entero a propósito. Al editar se conserva el saldo. Al crear, nace con la suma de los anticipos confirmados. En el lado cliente, el ajuste salió del `catch` que lo disfrazaba de error del asiento.
- **Estado:** Producción.

**Anular un anticipo pagado con cheque dejaba el cheque vivo**
- **Código/lote:** `d9513a19`
- **Defecto:** el bucle de `anularAnticipo` escribía `setEstado(ANULADO)` sin pasar por `anularPago`, así que no liberaba el cheque.
- **Corrección:** se libera el cheque. Si el cheque respalda otros pagos, no se toca y se emite un aviso.
- **Estado:** Producción.

**El control de cuenta de destino mira los datos, no el origen**
- **Código/lote:** `6e646eaf` y `ad8b56ce`
- **Defecto:** `aprobar` declaraba «sin cuenta de destino» según el origen del pago (anticipo a empleado, caja chica), sin mirar si la cuenta existía. Un proveedor sin cuenta pasaba el control y fallaba recién en el banco. Un pago nacido sin cuenta solo se podía anular.
- **Corrección:** hay cuenta de destino si el titular tiene cuenta o si el beneficiario ocasional está completo (banco, tipo y número). Hay un solo método de criterio, que comparten la bandeja y la guarda. `POST /pgtr/cuentaDestino/{id}` asigna la cuenta a un pago POR_APROBAR. La cuenta bancaria guarda su fecha de alta.
- **Estado:** Producción.

**Débito automático y referencia bancaria**
- **Código/lote:** `a35f02e3`, `7ebfe3ce` y `de420963`
- **Defecto:** el débito automático nacía CONFIRMADO y contabilizado al aprobar, con la fecha de aprobación y sin referencia. `confirmarManual` aplicaba una sola referencia a todo el lote. `conReferenciaBanco` con base nula grababa el texto «null | Ref. banco: X».
- **Corrección:** el débito queda REGISTRADO al aprobar y se contabiliza al confirmar, con la fecha y la referencia que se ingresan. `referenciasPorPago` es opcional y retrocompatible. El helper de referencia es único y lo llaman los cinco caminos de `contabilizarSegunOrigen`. Con base nula devuelve solo la referencia.
- **Estado:** Producción.

**La confirmación manual aísla cada pago**
- **Código/lote:** `93c75a2b`
- **Defecto:** un pago con error dejaba toda la transacción en STATUS_MARKED_ROLLBACK y tumbaba a los demás, sin mostrar la causa.
- **Corrección:** cada pago se confirma en su propia transacción (`REQUIRES_NEW`) y la causa real llega a la pantalla.
- **Estado:** Producción.

**Revertir un pago: anular o reversar el asiento, con su movimiento y su fecha**
- **Código/lote:** `b12e0c60` y `9f721534`
- **Defecto:** revertir solo anulaba el asiento, y así no quedaba con qué conciliar el «menos y después más» del extracto. Además, un `try/catch` heredado atrapaba las guardas de período (inexistente, mayorizado o cerrado) y solo las escribía en el log.
- **Corrección:** el parámetro `reversarAsiento` (por defecto `false`) aplica a las cuatro ramas de reverso. El reverso genera su propio movimiento bancario (créditos en tránsito) y acepta `fechaReverso`. El `try` envuelve solo la rama de anulación por defecto, para que las guardas suban a la pantalla. `confirmarPagosManual` devuelve `advertencias` cuando el asiento lo genera el módulo de origen.
- **Estado:** Producción.

**Fecha contable de la respuesta del banco**
- **Código/lote:** C6 (`67599b21`) y A16 (`2a31646e`)
- **Defecto:** `procesarRespuestaBanco` grababa `PGTRFRSP = now()`, y de ahí salen la fecha del asiento y la del movimiento. Reprocesar un mes pasado caía en el mes en curso.
- **Corrección:** se acepta `fechaContable` (nunca futura); si se omite, se usa hoy. A16 centraliza el respaldo en `FechaContableNegocio.deNegocioOHoy`, y con la propiedad encendida se rechaza la operación si no hay fecha de negocio.
- **Propiedad:** `saa.contabilidad.rechazarSinFechaNegocio`, por defecto `false` (A16).
- **Estado:** C6 en Producción; A16 en EAR final.

**El asiento de pago podía salir descuadrado por un centavo**
- **Código/lote:** `a6ff87c0`
- **Defecto:** en los pagos de origen externo, el DEBE salía del desglose y el HABER del valor del pago. Una guarda local toleraba 0,01 y `creaLineaAsiento` no redondeaba.
- **Corrección:** cada línea se redondea a centavos y se compara en centavos enteros. La diferencia **no** se absorbe en ninguna línea: si existe, el proceso falla de forma visible.
- **Estado:** Producción.

**Formatos reales de archivo bancario y listado de lotes**
- **Código/lote:** `de36116e` y `dbf3ad38`
- **Corrección:**
  - Se crea el paquete `com.saa.ejb.tsr.formateador`, con una factory que elige el formato por el banco de la cuenta de origen y falla de forma explícita si el banco no está soportado.
  - Internacional: TXT en windows-1252, valor en centavos. Aborta si falta el código del banco del beneficiario, porque el campo vacío equivale al propio banco.
  - Pacífico: xlsx con el valor en dólares.
  - El archivo se guarda con los bytes del formateador, no con `getBytes("UTF-8")`.
  - `GET /pgtr/lotes` lista los lotes generados, con un tope de 50.
- **Estado:** Producción.

**Filtros del lado del servidor en las bandejas de pagos**
- **Código/lote:** `875d2c7f`, `a8d0a674` y `457be630`
- **Defecto:** `/pgtr/listar` aceptaba un solo estado, así que la pantalla traía todos los pagos y filtraba en el navegador.
- **Corrección:** se aceptan varios estados y varios orígenes, la cuenta de origen, un rango de fechas y texto. Lo mismo para `porAprobar` con varios orígenes, y para `/egrs/listar`. **Cada grupo OR va entre paréntesis**: sin ellos, la rama derecha se evalúa sin el filtro de empresa. El texto busca mediante LEFT JOIN al titular, para no perder a los beneficiarios ocasionales.
- **Estado:** Producción.

**Un cheque puede respaldar varios pagos**
- **Código/lote:** `46465a81`
- **Corrección:** se elimina el índice único `UQ_PGTR_DTCH`. `asignarAGrupo` toma el cheque una sola vez bajo un lock pesimista. Hay validación de beneficiario por id de titular, nunca por nombre. Se corrigieron los siete lugares que asumían «1 cheque = 1 pago». Un pago del grupo no se reversa solo: se reversa el grupo. Se usa `ConflictoNegocioException` para responder 409.
- **Scripts:** `tsr/sql/lap1-03-cheque-multiples-pagos.sql`, antes del WAR.
- **Estado:** Producción.

**Caja chica paga facturas; corrección del ciclo EAGER**
- **Código/lote:** `ffc490fe`, `241211b7`, `5bae67db`, `091db2c4` y `3e77606f`
- **Defecto:** el gasto de caja chica reconocía el gasto dos veces cuando pagaba una factura. El `@ManyToOne` nuevo `APLP → MVCH` cerró un ciclo EAGER (`APLP → MVCH → PGTR → …`, unos 175 joins): aprobar cualquier pago fallaba con ORA-04036. La anulación del movimiento de caja chica de un pago rechazado se tragaba el error.
- **Corrección:** el gasto puede pagar una factura o una liquidación: DEBE CxP, HABER caja, y una aplicación `CAJA_CHICA`. Se valida el proveedor y lo ya comprometido. La relación pasa a un id crudo (`idMovimientoCajaChica`), no a una relación LAZY. Si la anulación falla, se revierte el lote entero.
- **Scripts:** `tsr/sql/e2-07-aplicacion-desde-caja-chica.sql`.
- **Estado:** Producción.

**G11: descripciones bancarias recortadas por bytes**
- **Código/lote:** G11 (`63da0eae`)
- **Defecto:** `MVCBDSCR` (200) se armaba concatenando textos sin límite, por ejemplo con la lista de pagos de un cheque grupal. El ORA-12899 en el flush deshacía todo el pago.
- **Corrección:** `MVCBDSCR` se trunca a 200 bytes y se registra el original en el log. Se cubren los cinco `setDescripcion` de `MovimientoBancoServiceImpl`, y `DEXBDSCR` se trunca a 500 bytes en los 11 parsers de extractos. Lo que ya cabe queda igual.
- **Estado:** EAR final.

**Cartera por pagar y por cobrar a una fecha de corte**
- **Código/lote:** `3c84dcf5` y `4a8c7b16`
- **Corrección:**
  - `GET /aplp/cartera` y `GET /aplc/cartera` calculan el saldo como total menos las aplicaciones activas hasta el corte, con desglose por tipo, vencimiento y antigüedad en cinco tramos.
  - Las consultas son agregadas, con proyección escalar y sin `IN :ids` sin techo.
  - La unidad del plazo se normaliza con NFD, porque «DÍAS» con tilde no coincidía con «DIA» y esas compras salían vencidas desde su emisión.
  - En cxc, la empresa se busca por la factura o por su facturador, con LEFT JOIN.
- **Dónde:** `CarteraCalculo`.
- **Estado:** Producción.

**Otros módulos que se enganchan a los pagos programados**
- **Código/lote:** `2140537c`, `ed2ee07c`, `1a291a78`, `e93a3ebb`, `f323494c`, `2f616981`, `04215778`, `87c4ffd4`, `a4e1e042`, `9751d151` y N-7 (`38e7dbfe`)
- **Corrección:**
  - Crédito: el desembolso pasa a VIGENTE al confirmarse el pago, y la orden sigue a la cuenta del socio. La pensión reversada o rechazada vuelve a pendiente en la misma transacción. El contra-movimiento usa la fecha de la respuesta o del reverso.
  - RRHH: nuevos orígenes para la nómina por empleado y las liquidaciones.
  - Tesorería: egreso pagado con un anticipo; el anticipo a proveedor sin cuenta nace POR_APROBAR.
  - N-7: reverso del devengo de pensión al rechazar.
- **Propiedad:** `saa.pensiones.reversoDevengoAlRechazar`, por defecto `false` (N-7).
- **Scripts:** `tsr/sql/e2-89-ddl-egreso-pagado-con-anticipo.sql` (egreso con anticipo). El script 371 de crédito pertenece a ese módulo.
- **Estado:** Producción; N-7 en EAR final.

**Seguimiento de un pago y origen en el cierre de conciliación**
- **Código/lote:** `f41df926`, `a7a2a06d` y `542b6a80`
- **Corrección:** `GET /pgtr/seguimiento` muestra el origen, las etapas y las acciones; hay un resolutor por origen, y uno sin resolutor devuelve `resuelto:false`, nunca 500. El cierre de conciliación trae el asiento y el pago de origen en una sola consulta (`selectByAsientos`), sin duplicados y en lotes de 900 por el límite de 1000 del `IN` (ORA-01795). Un asiento con más de un pago no se resuelve: se avisa.
- **Estado:** Producción.

### 6. Asientos

**C17: anulación en un período cerrado por reverso en el primer período abierto**
- **Código/lote:** C17 (`947da679` y `2b152696`)
- **Defecto:** once anulaciones de documentos de CxC y CxP marcaban el asiento ANULADO con `em.merge`, aunque su período estuviera cerrado.
- **Corrección:** se usa `AsientoService.anulaAsientoDeDocumento`. Con el período abierto, el comportamiento es el de antes. Con el período cerrado, el original vuelve a ACTIVO con el rastro de la anulación, y se genera un reverso enlazado (`ASNTASRV`) en el primer período abierto. Además se validan temprano los meses cerrados en la respuesta del banco y la confirmación manual.
- **Estado:** Producción.

**Reversos con la fecha contable del documento, no con la de hoy**
- **Código/lote:** C45-5 (`2f616981`)
- **Corrección:** el reverso va al primer período posterior no cerrado ni mayorizado. La fecha de registro (auditoría) sigue siendo la de hoy. Se dejó de usar `verificaPeriodoAbierto` para leer el estado del período, porque su `IncomeException(rollback=true)` marcaba la transacción aunque se capturara.
- **Estado:** Producción.

**U-5: defensa central del asiento**
- **Código/lote:** U-5 (`0f7d7835`)
- **Defecto:** varios `catch` en cxp, cxc y tsr se tragaban la falla del asiento. El documento quedaba grabado sin contabilidad.
- **Corrección:** ningún asiento se graba ni se anula sin un usuario real. Si el asiento se rechaza, se revierte todo el proceso. La respuesta del banco es atómica.
- **Estado:** Producción.

**`idAsiento` en las respuestas; numeración por módulo**
- **Código/lote:** `83e7a59f`, `7da5b002` y `e7103b60`
- **Corrección:** las respuestas de la bandeja, del cobro y de los cruces devuelven la PK del asiento además del número alterno, para poder imprimirlo. Desde noviembre de 2026, los asientos automáticos son IN-A o EG-A si mueven un banco real y DI-A si no lo mueven, con módulo de origen y numeración mensual por módulo. Los reversos conservan el tipo y el módulo.
- **Scripts:** `cnt/sql/e2-111-tipos-automaticos-banco-real-y-modulo-origen.sql`, antes del WAR.
- **Estado:** Producción.

### 7. Otros

**U-3: usuario obligatorio en cxp, sin rellenos «SISTEMA»**
- **Código/lote:** U-3 (`97788193`), `b1191051` y `c36c75ff`
- **Defecto:** los asientos de la bandeja, los pagos, los anticipos y la recepción del SRI se grababan con «SISTEMA» o con el usuario 1. El asiento de caja chica no llevaba el concepto del gasto.
- **Corrección:** las anulaciones, los pagos programados, las aplicaciones, los anticipos, las devoluciones y la carga validan primero el usuario. Sin usuario, la operación se rechaza. La recepción del SRI la ejecuta una persona. El asiento de caja chica lleva el concepto y la observación.
- **Estado:** Producción.

**Carga histórica de compras y ventas (reproceso)**
- **Código/lote:** C11 (`d049ddad`, `2fe2820d`, `fdefc0b3`, `d2dea66e`, `6a43d585`) y C39 (`9104efdc`)
- **Corrección:** se crea el cargador histórico por los mismos motores que la carga diaria. La referencia bancaria tiene 50 caracteres. La NC de compra reemplaza solo la línea de gasto. C39 agrega los valores de terceros con la misma regla de producción (no objeto, código 6).
- **Estado:** Producción. Es útil solo si el producto necesita migrar historial.

**Desarrollo inicial sin descripción**
- **Código/lote:** unos 50 commits entre noviembre de 2025 y agosto de 2026, con mensajes como «Cambios cxp», «Correcciones de retenciones» o «Correccion carga numdoc».
- **Nota:** no se pudieron inventariar como mejoras individuales. Forman la base del módulo que ya está en producción.
- **Estado:** Producción.

### Reglas de diseño aprendidas (cxp)

1. **Una validación que el usuario puede arreglar no debe dejar el documento en ERROR.** Debe ser un bloqueante recuperable: el documento conserva su estado y la respuesta es 422 o 400. Un documento en ERROR no admite reintento. (`61fec65d` intermediario; N-8 `a1548ad4` rechazo por centro de costo.)
2. **Los estados de documento tienen transiciones explícitas y cerradas.** No se debe reutilizar un estado con otro significado: ANULADO (7) es terminal y distinto de REVERTIDO (6). NO_ACEPTADO (8) es reversible y guarda el estado anterior. Todo camino de entrada debe rechazar los estados que no admite. Además, cada rama de una resolución debe devolver el documento a un estado operable. (`8a0d7743`, #21 `514e9063`, `ca2153e1`.)
3. **Una columna `DEFAULT x NOT NULL` no protege un INSERT de Hibernate.** Hibernate siempre nombra la columna, y el DEFAULT de Oracle solo actúa cuando el INSERT la omite. La integridad se da con un inicializador en Java, o la columna se deja anulable. (`61fec65d`; el caso de `CBR.ANTC.ANTCAPLC` en cxc.)
4. **Se trunca por bytes, no por caracteres** (ORA-12899). Todo texto armado por el sistema que va a un `VARCHAR2` se mide en bytes UTF-8 (`TextoBytes`) y se registra el original en el log. (G11 y G04 `63da0eae`; `ASNTOBSR` en l56 `470f357e`.)
5. **Un asiento que siempre cuadra porque deriva el HABER del DEBE esconde errores.** Se ancla contra el total del comprobante del tercero. El ajuste por redondeo se admite solo hasta un tope y, por encima de él, el proceso aborta. En los documentos que calcula el propio sistema, una diferencia debe fallar. Nunca se absorbe un centavo en la línea del banco. (`4ff8a132`, `8f1fd107`, `a6ff87c0`.)
6. **Las cuentas salen siempre de una plantilla.** Nunca se escribe un número de cuenta en el código ni se usa un «respaldo silencioso» a otra cuenta (el gasto del primer grupo, el IVA de ventas). (P3/P5 `81444c13`, P11/P12 `1fc24033` y `b286f871`.)
7. **Toda consulta de «vigentes» debe incluir todos los estados vivos,** también el estado inicial en que nace el registro. Una guarda que no ve lo que su propio método acaba de crear no protege nada. (`33b6fe65`, `4827f836`.)
8. **Escribir una columna de estado a mano se salta todas las reglas del método que debía escribirla.** Se anula por `anularPago` y no con `setEstado(ANULADO)`. (`d9513a19`, `01d6d5e0`.)
9. **No se traga una excepción alrededor de un paso contable ni de una guarda.** Una guarda que solo llega al log no es una guarda. Dentro de un lote se elige a propósito entre «todo o nada» y el aislamiento por pago con `REQUIRES_NEW`. Una `IncomeException(rollback=true)` capturada sigue marcando la transacción. (`9f721534`, `34609bd5`, `93c75a2b`, U-5 `0f7d7835`, `2f616981`.)
10. **Al mapear un `@ManyToOne` nuevo, revisar las FK del extremo de destino:** puede cerrar un ciclo EAGER que revienta una consulta que ni toca la tabla nueva. Se prefiere el id crudo. (`241211b7`, ORA-04036.)
11. **Las tablas con IDENTITY y numeraciones independientes no comparten endpoints por id.** Un id de liquidación pasado al endpoint de factura devuelve una factura ajena, creíble y falsa. (`9f875758`, `6d59652a`.)
12. **El `IN` de Oracle admite como máximo 1000 elementos** (ORA-01795): se deduplica y se parte en lotes dentro del DAO. En JPQL dinámico, cada grupo OR va entre paréntesis para no perder el filtro de empresa. (`542b6a80`, `875d2c7f`, `a8d0a674`.)
13. **Un código de tarifa nulo no es «gravado»: es «no se sabe».** No suma a ningún grupo y deja traza. El reparto por tarifa vive en una sola clase. (`b6dd7bcb`.)
14. **Los textos del catálogo se comparan normalizados** (NFD, sin tildes). (`4a8c7b16`.)
15. **Los cambios de comportamiento van detrás de una propiedad apagada,** y el valor por defecto reproduce el comportamiento anterior. (N-8, A16, N-7.)
16. **La fecha contable es la del negocio, no `now()`:** la respuesta del banco, el documento o el primer período abierto. (C6 `67599b21`, C45-5 `2f616981`, A16 `2a31646e`.)

---

## Cuentas por cobrar (cxc)

### 1. Facturación electrónica y emisión ante el SRI (factura, NC, ND, liquidación de compra y retenciones)

**El tipo de identificación se resuelve del catálogo, sin valores adivinados**
- **Código/lote:** D2 (`4e2915d9`) y `ebce8071`
- **Defecto:**
  - En la liquidación de compra, `tipoIdentificacionProveedor` mandaba el rubro interno crudo y el SRI devolvía «ARCHIVO NO CUMPLE ESTRUCTURA XML».
  - En la retención, el código exigía que las dos columnas del titular fueran no nulas. La del rubro padre, que no aporta información, venía nula y tapaba a la buena, así que salía el literal «05» (cédula) con un RUC de 13 dígitos.
- **Corrección:** se resuelve contra `DetalleRubro`. El rubro padre nunca bloquea la lectura del hijo; si es nulo, se usa `Rubros.TIPO_IDENTIFICACION`. El respaldo es por longitud (10 dígitos da 05; 13 dígitos da 04). Si el catálogo y la longitud no concuerdan, se lanza `IncomeException` antes de firmar. Se eliminó el valor por defecto silencioso. Se corrigió también la retención v1.
- **Dónde:** `LiquidacionCompraServiceImpl`, `RetencionV2ServiceImpl` y `RetencionServiceImpl`.
- **Scripts:** `cxc/sql/e2-39-tipo-identificacion-sujeto-retenido.sql` (diagnóstico).
- **Estado:** Producción.

**El motivo del rechazo del SRI llega a la pantalla**
- **Código/lote:** `70846c1b` y una parte de `ac8685f2`
- **Defecto:** `llamarRecepcionSRI` descartaba los `<mensaje>` del SRI, y el motivo quedaba solo en un `.txt` del servidor. Ante un fault de infraestructura (respuesta sin `<estado>`), los dos web services devolvían null o «SIN_RESPUESTA».
- **Corrección:** se recogen el identificador, el mensaje y la información adicional de cada nodo (solo de los hijos directos) y se devuelven en `detalleSRI`. El `faultstring` se propaga.
- **Pendiente conocido:** la factura, la NC y la ND tienen copias propias de `llamarRecepcionSRI` sin esta mejora.
- **Estado:** Producción.

**Reenviar al SRI una retención atascada**
- **Código/lote:** `ac8685f2`, `1261dadf` y `18a37d2b`
- **Defecto:**
  - Una retención quedaba marcada como enviada sin que el SRI la recibiera, y no había salida.
  - Un reenvío de una retención rechazada por su contenido mandaba el mismo XML defectuoso.
  - Una retención autorizada por el reenvío quedaba sin asiento y sin cruce con la factura: si el SRI no autorizaba al emitir, el método retornaba antes de esos pasos.
- **Corrección:**
  - `POST /rtv2/reenviarSRI/{id}` admite los estados 3, 4 y 6, y rechaza el 1 y el 5 con 409.
  - En los estados 3 y 4 se reutiliza el XML firmado; en el 6 se regenera y se vuelve a firmar. La clave no cambia, así que no se quema el secuencial.
  - El asiento y el cruce se extrajeron a `cerrarContabilidadYCruceRetencionV2`, que es idempotente y lo llaman la emisión y el reenvío. Sus errores salen como advertencia, porque la autorización ya es irreversible.
  - La llamada a `autorizarRetencionV2` (`REQUIRES_NEW`) va por `self()`, no por `this`.
  - 404 y 409 se distinguen por el tipo de excepción.
- **Dónde:** `RetencionV2ServiceImpl` y `RetencionV2Rest`.
- **Estado:** Producción.

**Contabilizar un documento ya autorizado**
- **Código/lote:** `134c2fc2` y `0d5c99eb`
- **Defecto:** la validación de cuentas corre antes de grabar y el asiento se genera después de autorizar. Una falla entre las dos dejaba el documento autorizado (irreversible) y sin contabilidad, sin ninguna salida.
- **Corrección:** se agregan `POST /{rtv2,fctr,ntcr,ntdb}/contabilizar/{id}`, idempotentes porque cortan si ya hay asiento o aplicación activa. La guarda es `estado == 5`, nunca `Estado.ACTIVO`. Cuando falla, se llena `erroresContables` con el texto del validador. La liquidación usa `POST /lqcs/contabilizar/{id}`, que delega en `crearDocumentoCxp`: no se parte esa transacción atómica.
- **Estado:** Producción.

**Campo «RUC Proveedor» en el `infoAdicional` y en el RIDE**
- **Código/lote:** `29b602ec` y `bdb0fa50`
- **Defecto:** la Resolución NAC-DGERCGC26-00000027 (Anexo 26 de la Ficha Técnica 2.34) exige que todo comprobante lleve un `campoAdicional` con el nombre «RUC Proveedor» y el RUC del proveedor del sistema.
- **Corrección:** el campo se agrega en los seis emisores, después de los campos existentes. El RUC y el nombre del campo viven en una sola clase, `ProveedorSistemaSri`. En los cinco RIDE se agrega el parámetro `P_RUC_PROVEEDOR` con `defaultValueExpression`; ahí el valor queda repetido en cada `.jrxml`, porque Jasper no puede leer una constante del WAR. **Para el producto, el valor debe ser el RUC de su propio proveedor de software.**
- **Estado:** Producción.

**El número del documento sustento en 15 dígitos, validado antes de firmar**
- **Código/lote:** `1b44e51c`
- **Defecto:** el SRI devolvió una retención porque su documento sustento (una nota de venta) tenía un secuencial de 7 dígitos.
- **Corrección:** se completan los ceros y se exige `[0-9]{15}` antes de firmar, no después de enviar al SRI.
- **Estado:** Producción.

**El asiento de la retención emitida no lleva la autorización en la observación**
- **Código/lote:** `630153a7`
- **Corrección:** se elimina el fragmento « | Aut: …» de la glosa. El campo sigue grabado y se sigue usando en el ATS y en el RIDE.
- **Estado:** Producción.

**RIDE: documento sustento por tipo y comprobante de cobro**
- **Código/lote:** `2ba64faa`, `02a468ec` y `5a880dbd`
- **Corrección:** el RIDE de la retención rotula el documento sustento por su tipo (antes decía «Factura» siempre). Se agrega `GET /aplc/comprobante/{id}`, con el PDF del cobro (`RPRT_COBRO`), armado por parámetros, sin consulta y sin parámetros nulos. Existen tres catálogos de forma de pago que no son intercambiables (ver la regla 7).
- **Estado:** Producción.

**#6: secuencial de comprobantes con bloqueo de fila**
- **Código/lote:** lote 12 VCN #6 (`cf0a6a8c`)
- **Defecto:** había seis copias de `obtenerSecuencial`, que leían `NUMACTUAL` sin bloqueo. Dos emisiones simultáneas del mismo punto obtenían el mismo secuencial, y el contador avanzaba una sola vez.
- **Corrección:** un solo servicio, `SecuencialComprobanteService.siguienteSecuencial`, con `SELECT … FOR UPDATE` (espera de 30 s), REQUIRED. Si la emisión falla, el número no se consume.
- **Scripts:** `cxc/sql/omen1-01-medicion-lote12-vcn-cxc-sri.sql` (medición) y `cxc/sql/omen1-02-corrige-contador-nota-credito.sql` (contador atrasado en una base concreta).
- **Estado:** Solo main, sin validar.

**#8: estados del SRI (pendiente frente a rechazo)**
- **Código/lote:** lote 12 VCN #8 (`cf0a6a8c` y `68f24a7d`)
- **Defecto:** toda respuesta distinta de AUTORIZADO, incluso una intermedia o vacía, se marcaba como NO AUTORIZADO (estado 6). «CLAVE ACCESO REGISTRADA» se daba por autorizada con una **fecha inventada** (la fecha del documento más 1 min 15 s). Un error de red también dejaba el estado 6.
- **Corrección:**
  - El clasificador `EstadoSri` distingue AUTORIZADO, RECHAZADO (solo con «NO AUTORIZADO» expreso) y PENDIENTE.
  - PENDIENTE deja el comprobante en el estado 4 y se reintenta tres veces (2, 4 y 8 s); después lo completa `consultarYActualizar…`.
  - La clave registrada sigue al WS2 normal, sin fecha inventada.
  - Los errores de red ya no tocan el estado.
- **Estado:** Solo main, sin validar.

**#18: razón social cuando falta el nombre**
- **Código/lote:** lote 12 VCN #18 (`cf0a6a8c`)
- **Corrección:** `NombreTitular.de(titular)` devuelve el nombre o, si está vacío, la razón social. `requerido` falla antes de armar el XML. Se usa en el XML, el RIDE y los mensajes.
- **Estado:** Solo main, sin validar.

**#7: el servidor valida la tarifa de retención**
- **Código/lote:** lote 12 VCN #7 (`68f24a7d`, `071aee39`, `e28ce28e` y `4234e27b`)
- **Defecto:** la base, el porcentaje y el valor de cada línea de retención se escribían en el XML tal como llegaban del navegador.
- **Corrección:**
  - `TarifaRetencionService` toma la tarifa activa de `CBR.TSRI` (tabla 608 para renta y tabla 20 para IVA).
  - Se rechaza (422) si no hay tarifa, si hay varias, si el porcentaje es distinto o si la base es menor o igual a 0.
  - Si el valor difiere hasta 1 centavo, manda el servidor; si difiere más, se rechaza.
  - **Trampa:** en `CBR.TSRI`, la columna `LSRI` guarda el código de tabla del SRI, no el id de `LSRI`. El primer intento por id no encontraba filas.
  - No hay vigencias: una fecha pasada usa la tarifa de hoy.
- **Estado:** Solo main, sin validar.

**#9: TLS normal hacia el SRI**
- **Código/lote:** lote 12 VCN #9 (`68f24a7d`)
- **Defecto:** `SriHttpUtil` aceptaba cualquier certificado y cualquier nombre de host.
- **Corrección:** se usa la validación normal de la JVM. Antes de desplegar se sigue una lista de control: que la raíz del certificado del SRI esté en el almacén de confianza del JDK del servidor, y una prueba de handshake.
- **Propiedad:** `saa.sri.tlsPermisivo`, por defecto `false`. Es una válvula transitoria que reactiva el comportamiento anterior, con un aviso.
- **Estado:** Solo main, sin validar.

**Lote 13 #1/#11/#12 y lote 14/14b**
- **Código/lote:** `c11463da`, `e9bec911` (#24) y `9d2858f1` (#6)
- **Corrección:**
  - #11: el código SRI del IVA sale del catálogo activo de la tabla 17, en el asiento, el XML de NC y de liquidación y el IVA general del RIDE.
  - #1: la cuenta de un titular ya no cae en la de otro rol; solo hay respaldo para un rol nulo, con aviso.
  - #12: el anticipo de cliente crea su movimiento bancario.
  - #24: el PUT del facturador conserva la firma, el logo y los contadores.
  - Se quitó Tahoma de `RPRT_COBRO`.
  - #6 de 14b: se emite un aviso cuando `generaConta` es nulo.
- **Estado:** Solo main, sin validar.

### 2. Retenciones (emitidas y recibidas, lado ventas)

**Retención sobre una liquidación de compra; no se aplica a facturas anuladas**
- **Código/lote:** `fca68efa`
- **Corrección:** la retención recibida solo se aplica a una factura autorizada y no anulada. Una retención con documento sustento 03 resuelve la liquidación por `LQCS.documentoCxp` y cruza contra ella. Anular la liquidación emitida revierte en cascada sus aplicaciones, y se rechaza si ya hay un pago CONFIRMADO.
- **Estado:** Producción.

**Desglose de renta e IVA de la retención emitida**
- **Código/lote:** `3a152487`
- **Corrección:** se agregan dos campos `@Transient`, llenados desde `CBR.DRV2` con una consulta agregada por cada bloque de 500 ids. Un código distinto de 1 y 2 (por ejemplo, ISD) no suma a ninguno.
- **Estado:** Producción.

### 3. Cobros, anticipos de cliente y cartera

**El saldo pendiente salía sin redondear**
- **Código/lote:** `6d638c5a`
- **Defecto:** la resta `total − aplicado` en `double` daba un valor con decimales sucios (x,xx999…), y no se podía cobrar el valor exacto que mostraba la pantalla.
- **Corrección:** se redondean los tres importes que salen hacia el cliente. Las validaciones internas ya usaban una tolerancia.
- **Estado:** Producción.

**Alta y edición del anticipo de cliente**
- **Código/lote:** D1 (`4e2915d9`) y `68966bf9`
- **Defecto:**
  - Crear el anticipo daba ORA-01400 en `ANTCAPLC`, que es `DEFAULT 0 NOT NULL`, porque Hibernate la nombra con NULL.
  - El merge del DAO genérico borraba `idPagoDevolucion` y `aplicado` cuando el frontend no los mandaba.
- **Corrección:** se usa un inicializador `0L` y una red de seguridad si llega un null explícito. Los campos internos se releen en el servidor; no se confía en que el cliente los reenvíe.
- **Estado:** Producción.

**Saldo global de anticipos de cliente**
- **Código/lote:** `34609bd5`
- **Corrección:** es la misma corrección que en cxp. El ajuste sale del `catch` que lo disfrazaba de error del asiento, y solo corre si el anticipo quedó confirmado.
- **Estado:** Producción.

**Consulta de cobros**
- **Código/lote:** `64f6a205` y `3c84dcf5`
- **Corrección:** la observación del cobro viaja en el listado. La consulta sigue siendo una proyección y no devuelve la entidad, porque la entidad arrastra 12 relaciones EAGER. Se agrega la cartera por cobrar a una fecha de corte (ver cxp §5).
- **Estado:** Producción.

**U-3: usuario obligatorio en cxc**
- **Código/lote:** U-3 (`e6de455e`)
- **Corrección:** la emisión, la anulación, los anticipos, las aplicaciones y la recepción del SRI validan que el usuario exista y graban con él, sin «SISTEMA».
- **Estado:** Producción.

### 4. Anexo ATS y cuadres de los formularios 103 y 104 (paquete `sri`, compras y ventas)

**El ATS se genera contra el esquema real**
- **Código/lote:** `38707475`
- **Defecto:** el SRI rechazó el anexo. El generador seguía la ficha técnica, no un ATS realmente autorizado.
  - Emitía elementos inexistentes (`tipoProv`, `denopr`) y nombres equivocados en ventas (`parteRel`, `tipoEm`, `numeroComprob`).
  - `parteRel` iba vacío y `razonSocial` iba completa, sin límite.
  - La factura de venta se declaraba con el código 01.
  - `<anulados>` incluía documentos de proveedores.
  - Faltaba `<ventasEstablecimiento>`.
- **Corrección:** los nombres se corrigieron contra un ATS autorizado. La factura se declara 18, `parteRel` vale NO si es nulo y la razón social se trunca a 100 con aviso. Los anulados son solo de venta; una fila sin autorización se excluye con aviso. Se agrega `<ventasEstablecimiento>`.
- **Estado:** Producción.

**Un documento de venta se declara si está autorizado, no si está «activo»**
- **Código/lote:** `282c3361`
- **Defecto:** en `Factura`, `NotaCredito`, `NotaDebito` y `RetencionV2`, la columna `estado` guarda el flujo de emisión (1, 3, 4, 5 y 6), no el flag 0/1. Filtrar por `Estado.ACTIVO = 1` nunca encontraba un documento autorizado: el ATS salía sin ventas y el 103 y el 104 daban cero.
- **Corrección:** se crea la clase única `CriterioVentaVigente`: `estado = 5` y `estadoEmision ≠ 3` (anulada). Los literales no se repiten en ninguna consulta.
- **Estado:** Producción.

**Formas de pago en el ATS**
- **Código/lote:** `1d81f944` y `e3c1f3ce`
- **Defecto:** en compras, la forma de pago se tomaba de la línea de la retención, que suele venir vacía, o de `FacturaCompra.formaPago`, que nadie escribe. En ventas no se emitía nunca. Al corregirlo, se pasó a emitir siempre, y el SRI devolvió advertencias por los documentos bajo el umbral.
- **Corrección:** las formas de pago salen de la tabla dedicada (`PGS.FPFM` o `FormaPagoFactura`). El bloque se escribe solo si el total **supera** USD 500. El total se calcula una sola vez y lo usan las dos ramas.
- **Estado:** Producción.

**`tipoCliente` y `denoCli` para un cliente con pasaporte**
- **Código/lote:** `160fc8cc`, `b170911e` y `b3ad967a`
- **Defecto:** se leía un campo que ninguna pantalla escribe (`tipoProveedorAts`). El SRI exige `denoCli` cuando `tpIdCliente` es 06.
- **Corrección:** el valor se deriva del tipo de persona (rubro 35): primero el catálogo y después el código alterno (1 da 01; 2 da 02). Un valor desconocido no se adivina: se emite un aviso. Se escribe `denoCli` para el pasaporte.
- **Estado:** Producción.

**Las retenciones del ATS y del 104 salen de las retenciones emitidas**
- **Código/lote:** `fd3265a8` y `f68d7edd`
- **Defecto:** el ATS consultaba `PGS.DRC2`, que tiene CRUD sin ciclo de vida ante el SRI, y declaraba 0,00. Al 104 le faltaba toda la sección de retenciones de IVA (casillas 721 a 731, 799 y 801).
- **Corrección:** ambos toman `CBR.RTV2/DRV2`, los comprobantes efectivamente autorizados, con `CriterioVentaVigente` y el mapeo de la tabla 11 reutilizado. La casilla 801 va a «no disponibles» con su fórmula.
- **Estado:** Producción.

**El ATS declara las retenciones que nos hicieron**
- **Código/lote:** `1aeed9ed`
- **Defecto:** `valorRetIva` y `valorRetRenta` de ventas estaban fijos en 0,00.
- **Corrección:** se leen de `PGS.RCV2/DRC2` en una consulta por período, traduciendo el tipo de comprobante del SRI al del ATS. Lo que no enlaza se avisa.
- **Estado:** Producción.

**Base gravada de compras sin contar dos veces el 0 %**
- **Código/lote:** `e30cfa39`
- **Defecto:** se pasaba `SUBTOTAL` como base gravada, y ese campo ya incluye la parte al 0 %.
- **Corrección:** un solo método, `subtotal − subcero`, que usan los cuatro tipos de compra. Si la resta da negativa, la base queda en 0 con aviso.
- **Estado:** Producción.

**Enlace de la retención por autorización más número; liquidación emitida; exclusión de intermediarios**
- **Código/lote:** `5901c8ef`
- **Corrección:** una nota de venta preimpresa comparte la autorización con su talonario, así que la clave pasa a ser la autorización más el número de 15 dígitos (`NumeroDocumentoSri`). La liquidación de compra emitida guarda `SUBTOTAL` como gravada. Las facturas con `FCTCESIN = 1` quedan fuera de `<compras>`.
- **Estado:** Producción.

**Cuadres del 103 y del 104**
- **Código/lote:** `d82d9aa6` y `8aaafe62`
- **Defecto:** el 103 sumaba las retenciones de IVA (`codImpuesto 2`) dentro del formulario de renta. El 104 no declaraba el no objeto, el exento ni el 5 %, e incluía las facturas de intermediario que el ATS excluye.
- **Corrección:** el 103 filtra `codImpuesto = '1'` (es un String) y cuenta aparte los nulos, con aviso. Se agregan las casillas 531, 532 y 540/550/560, y el filtro de intermediario copiado del ATS.
- **Pendiente:** las casillas 500 a 522 usan el subtotal entero. Corregirlo cambia períodos ya declarados y es decisión del contador.
- **Estado:** Producción.

**`POST /ats/detalle`: el ATS en JSON**
- **Código/lote:** `e37bd62a`
- **Corrección:** `generarAts` se partió en `armar()` más el empaquetado, sin cambiar el cuerpo. El XML sale idéntico byte a byte.
- **Estado:** Producción.

### 5. Asientos (cxc)

**Compartidos con cxp**
- **Código/lote:** C17 (`947da679`), U-5 (`0f7d7835`), `83e7a59f` y `e7103b60`
- **Corrección:** las anulaciones de factura, NC, ND, retenciones v1 y v2 y liquidación pasan por `anulaAsientoDeDocumento`, con reverso en el primer período abierto si el período está cerrado. Se quitan los `catch` que se tragaban el asiento. Se agrega `idAsiento` en las respuestas de emisión y cobro. Ver cxp §6.
- **Estado:** Producción.

### Reglas de diseño aprendidas (cxc)

1. **Una misma columna puede significar cosas distintas en cada tabla.** En los documentos de venta, `estado` es el flujo de emisión (5 = autorizado), no el flag 0/1. El criterio vive en una sola clase y el número no se repite como literal. (`282c3361` `CriterioVentaVigente`.)
2. **La autorización del SRI es irreversible.** Lo que corre después (asiento, cruce) debe ser idempotente y reintentable, y sus errores no deben deshacer ni ocultar la autorización: salen como advertencia y existe un camino para completarlos. (`134c2fc2`, `18a37d2b`.)
3. **No se emite un comprobante fiscal con un dato adivinado.** El tipo de identificación, `tipoCliente` y la tarifa deben resolverse del catálogo o fallar antes de firmar. Nada de valores por defecto silenciosos. Una columna sin información (el rubro padre) nunca bloquea la lectura de la que sí la tiene. (`4e2915d9`, `ebce8071`, `160fc8cc`, #7.)
4. **Se distingue rechazo de pendiente.** Solo un «NO AUTORIZADO» expreso es un rechazo. Lo intermedio, lo vacío y los errores de red quedan pendientes y se consultan después. Nunca se inventa una fecha de autorización. Al reenviar, el XML se reutiliza si el SRI no lo juzgó y se regenera si lo rechazó por su contenido. (Lote 12 #8, `1261dadf`.)
5. **El secuencial se toma con bloqueo de fila**, dentro de la transacción de la emisión. (Lote 12 #6.)
6. **Un ejemplar aceptado por el SRI vale más que la ficha técnica,** pero solo prueba lo que contiene: un elemento condicional puede no aparecer en él. (`38707475`, `1d81f944` `tipoCliente`.)
7. **Los catálogos paralelos no son intercambiables** (por ejemplo, las formas de pago de CxC, de CxP y `TipoFormaPago`): usar el equivocado no da error, imprime otra cosa. (`02a468ec`.)
8. **`DEFAULT x NOT NULL` y el merge genérico.** Hibernate nombra todas las columnas, y el merge desnudo borra los campos que el cliente no reenvía. El estado interno se relee en el servidor. (`4e2915d9` D1, `68966bf9`.)
9. **Se redondea en el borde.** Todo importe que sale hacia el cliente se redondea a centavos. Las comparaciones internas usan una tolerancia o centavos enteros. (`6d638c5a`.)
10. **Las llamadas a métodos `REQUIRES_NEW` del mismo EJB van por el proxy (`self()`),** no por `this`. (`ac8685f2`.)
11. **Un parámetro nulo en Jasper imprime «null»; `Tahoma` pierde la negrita en el PDF;** un reporte sin `<query>` se llena por colección. (`02a468ec`, lote 14 #25.)
12. **Validar que los nombres de un JPQL coincidan con la entidad:** la compilación no los valida y la consulta revienta recién al desplegar. (`282c3361`, `1aeed9ed`.)
13. **Medir el enlace real entre tablas antes de escribir la consulta.** En `CBR.TSRI`, la columna `LSRI` guarda el código de tabla del SRI, no el id. (`e28ce28e`.)


---

# Inventario de mejoras y correcciones: Tesorería (tsr) y Recursos Humanos (rhh) del SAA

**Fecha de corte:** 2026-11-29.
**Base:** `origin/ear/siguiente` (punta `6188a084`), que es la base del próximo pase a producción.
**Referencias:** `origin/ear/prod-1127`, lo que corre hoy en producción, y `origin/main`.
**Alcance:** `src/main/java/com/saa/{ejb,model,ws/rest}/{tsr,rhh}` y sus rubros (`com.saa.rubros`).
**Fuentes:** `git log` (72 commits de tsr y 91 de rhh), los documentos de `docs/logica-negocio/{tsr,rhh,cnt,general}` y los `DESPLIEGUE-EAR-PROD-*`.

## Cómo leer este inventario

- **Estado.** Sale de `git merge-base --is-ancestor`:
  - **Producción:** el commit está en `origin/ear/prod-1127`.
  - **EAR final:** está en `origin/ear/siguiente` pero no en prod-1127, así que todavía no está desplegado. Cuando
    dice «armado en prod-1130/1130b/1130c», el commit ya está también en esas ramas de EAR, que aún no corren en
    producción.
  - **Solo main, sin validar:** está en `origin/main` y no en `origin/ear/siguiente`.
- **Agrupación.** Los commits que forman una misma mejora van en una sola entrada.
- **Lo que se omite:** el mapeo inicial de tablas (enero a julio de 2026), los renombres de paquetes y los commits
  sin descripción, salvo cuando corrigen algo identificable. Esos commits son la base del módulo y están todos en
  producción.
- **Rutas.** Las de código son relativas a `src/main/java/com/saa/`. Las de scripts, a `docs/logica-negocio/`.
- **Privacidad.** No se incluyen nombres de personas, identificaciones, sueldos, montos individuales ni números de
  cuenta.

---

## Tesorería (tsr)

### Conciliación bancaria

**N-9 (a) · G08: semáforo de bancos contra la conciliación cerrada** (`a7869525`)
- **Defecto:** el control de cierre comparaba el saldo contable con el saldo final del extracto. Cualquier partida en
  tránsito, como un cheque no cobrado o un depósito del último día, daba ERROR todos los meses y obligaba a pedir
  excepciones.
- **Corrección:** el servicio nuevo `ControlBancosConciliacionService.evaluar(empresa, año, mes)` corre en
  `REQUIRES_NEW` y solo lee. Da una fila por cuenta bancaria real activa:
  - el saldo contable, con el mismo cálculo que el cierre (`saldoCuentaFechaEmpresa`);
  - el saldo de la conciliación cerrada del mes (`CNCLSLDF`);
  - un resultado: `OK`, `ERROR_DIFERENCIA` o `SIN_CONCILIACION_CERRADA`.
  `ControlCierreServiceImpl.controlesBancos` (cnt) lo llama.
- **Dónde:** `ejb/tsr/service(Impl)/ControlBancosConciliacionService(Impl)`, `ejb/cnt/serviceImpl/ControlCierreServiceImpl`.
- **Propiedad:** `saa.bancos.semaforoContraConciliacion`, apagada. Se enciende cuando las conciliaciones se cierran a
  tiempo.
- **Scripts:** ninguno.
- **Estado:** EAR final, armado en prod-1130/1130b/1130c.

**021ae1cd: la conciliación se rige por el período, no por un tope de días**
- **Defecto:** una tolerancia fija en días no puede expresar «dentro del mes». Con 31 días emparejaba movimientos de
  meses distintos y con menos impedía conciliar dentro del mismo mes. Además, el filtro de fecha mantenía la lista de
  candidatos por debajo del tope combinatorio (`MAX_CANDIDATOS_SUBCONJUNTO = 8`, búsqueda 2^n). Quitarlo sin más
  habría dejado los pases N:1 y 1:N sin sugerir nada, sin ningún aviso.
- **Corrección:** el universo ya viene acotado por el período y por el arrastre de partidas en tránsito. La fecha deja
  de filtrar y pasa a **desempatar** por cercanía. En los pases N:1 y 1:N se toman los 8 candidatos más cercanos en
  fecha. `toleranciaDiasAplicada` queda solo como columna de auditoría.
- **Dónde:** `ejb/tsr/serviceImpl/ConciliacionContableMatchServiceImpl` (`sugerirCoincidencias`, `conciliarGrupo`).
- **Propiedad:** ninguna.
- **Scripts:** `tsr/sql/e2-22-tolerancia-conciliacion-todo-el-mes.sql`, de medición.
- **Estado:** Producción.

**245ad5d7: el depósito en tránsito del mes anterior vuelve a aparecer**
- **Defecto:** el fragmento JPQL de arrastre (`FRAGMENTO_ARRASTRE_ASIENTO`) seguía anclado al movimiento bancario
  (MVCB). El 27-ago el ancla de las partidas en tránsito se había pasado a la línea de asiento (`DTCNDTAS`). Desde
  entonces, una partida declarada sin MVCB no se arrastraba nunca al mes siguiente.
- **Corrección:** el arrastre usa la línea de asiento exacta que se declaró, igual que el arrastre del extracto y el
  saldado.
- **Dónde:** `ConciliacionContableMatchServiceImpl` y los DAO de conciliación.
- **Propiedad:** ninguna.
- **Scripts:** `tsr/sql/e2-92-deposito-transito-agosto-no-arrastra.sql`, de diagnóstico.
- **Estado:** Producción.

**096c7e83 / 8af4c7c9 + corrección del 27-ago: partidas en tránsito y saldo real desde la contabilidad**
- **Defecto:** se usaba `MovimientoBanco` como si fuera el mayor auxiliar del banco, y no lo es. El cierre de la
  conciliación no podía cerrar, y las partidas en tránsito no tenían modelo propio.
- **Corrección:**
  - tabla `TSR.DTCN` (detalle de partidas en tránsito), con el ancla en la línea de asiento;
  - el saldo real sale de la contabilidad (DTAS), no de MVCB;
  - endpoints `/cnct/transito/{preparar,cerrar,anular,antiguas}`.
- **Dónde:** `model/tsr` (DTCN y el cierre), `ejb/tsr/serviceImpl/ConciliacionContable*`, `ws/rest/tsr`. El diseño
  está en `tsr/DISENO-CONCILIACION-PARTIDAS-EN-TRANSITO.md` §7bis y §10.4.
- **Propiedad:** ninguna.
- **Scripts:** `tsr/sql/07-conciliacion-transito.sql`, `tsr/sql/08-rubros-partidas-transito.sql`.
- **Estado:** Producción.

**542b6a80: del asiento al origen real en el cierre de la conciliación**
- **Defecto:** el cierre solo mostraba la fecha, la descripción y el valor de cada pendiente, y no permitía rastrear
  qué pago lo originó. Al armar la lista de ids aparecieron dos riesgos más:
  - un IN con más de 1000 elementos (ORA-01795), porque había un id por cada línea de asiento, con duplicados;
  - un N+1 si se consultaba fila por fila.
- **Corrección:** `prepararCierre` agrega a cada pendiente:
  - el número alterno y el número del asiento;
  - la observación del asiento;
  - el origen, el `idOrigen`, la referencia del banco y el `idPago`, que salen de `PGS.PGTR.PGTRASNT`.
  Todo se resuelve en una sola consulta por lote (`selectByAsientos`), con los ids deduplicados y partidos en lotes
  de 900 **dentro del DAO**. Si un asiento tiene más de un pago, se deja sin origen y se avisa en el log.
- **Dónde:** `ConciliacionContableMatchServiceImpl.prepararCierre`, `ejb/cxp/daoImpl/PagoProgramadoDaoServiceImpl.selectByAsientos`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**90afd06f · C6: el movimiento bancario se fecha con la fecha del asiento**
- **Defecto:** `MovimientoBancoServiceImpl` grababa `MVCBFRGS = hoy` en los movimientos de cobro, depósito,
  transferencia, ingreso, egreso, pago y cheque. La conciliación filtra por esa columna, así que un movimiento
  reprocesado de un mes pasado quedaba fuera del extracto de su mes.
- **Corrección:** se usa la fecha del asiento que origina el movimiento. Solo si el asiento no tiene fecha se usa la
  de hoy.
- **Dónde:** `ejb/tsr/serviceImpl/MovimientoBancoServiceImpl`. Ver también `cnt/FECHA-CONTABLE-REPROCESO.md`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**7406fb80: Pacífico se concilia por fecha contable**
- **Defecto:** el extracto del Pacífico trae la fecha real y la contable. El motor de conciliación usa
  `fechaTransaccion` en sus cuatro puntos de decisión, y en ese campo iba la fecha real.
- **Corrección:** en el parser de ese banco, `fechaTransaccion` pasa a ser la fecha contable. La fecha real se anexa a
  la descripción, solo cuando difiere. El motor no se toca: qué significa la fecha de un banco se decide en su parser.
- **Dónde:** `ejb/tsr/parser/` (parser de Pacífico).
- **Propiedad:** ninguna.
- **Scripts:** `tsr/sql/e2-35-pacifico-fecha-contable-en-cargados.sql`, para los extractos ya cargados y opcional.
- **Estado:** Producción.

### Extractos e importadores

**N-9 (b) · G10: importador de extractos flexible y con errores útiles** (`a7869525`)
- **Defecto:**
  - las fechas `dd/MM/yyyy` y `MM/dd/yyyy` se leían en forma estricta, así que `6/1/2026` reventaba;
  - un serial de Excel no se reconocía;
  - cualquier error de parseo respondía 500, sin fila ni columna.
- **Corrección:**
  - `parseFechaDMY` acepta `d/M/yyyy` y `parseFechaMDY` acepta `M/d/yyyy`, cada uno con su orden fijo. El orden nunca
    se infiere;
  - se acepta el serial de Excel entre los años 2000 y 2100;
  - la excepción nueva `ExtractoFormatoException` (subclase de `IncomeException`) dice la fila y la columna, y el REST
    responde 400.
- **Dónde:** `ejb/tsr/parser/AbstractExcelStatementParser`, `ws/rest/tsr/ExtractoBancarioRest`.
- **Propiedad:** ninguna. Solo acepta lo que antes reventaba.
- **Scripts:** ninguno.
- **Estado:** EAR final, armado en prod-1130/1130b/1130c.

**d830c054 / a6c8b518: un solo extracto activo por cuenta y período, y nada de extractos vacíos**
- **Defecto:** la carga solo rechazaba un archivo con el mismo hash. Un archivo bajado otra vez del banco entraba como
  un extracto más del mismo mes: se midieron hasta cuatro activos en una cuenta. También se aceptaba un archivo del
  que el parser no sacaba ninguna fila aunque los saldos inicial y final fueran distintos.
- **Corrección:**
  - **G-A:** `confirmar` rechaza un segundo extracto activo para la misma cuenta y período, y remite a «Recargar».
    Esta guarda no va en `validar`, porque rompería la vista previa de la recarga.
  - **G-B:** se rechaza un archivo con 0 filas y saldos distintos.
  - El resumen por período trae `idExtractoPeriodo`, con el mismo criterio que `recargar`, y `recargar` dice qué
    extracto de otro período cubre esas fechas.
- **Dónde:** `ejb/tsr/serviceImpl/ImportacionExtractoBancarioServiceImpl` (`confirmar`, `validar`, `recargar`,
  `ejecutarImportacion`). Diseño en `tsr/GUARDA-CARGA-EXTRACTO.md`.
- **Propiedad:** ninguna.
- **Scripts:** de diagnóstico, `tsr/sql/e2-95`, `e2-97`, `e2-102` y `e2-103`.
- **Estado:** Producción.

**8edab19a: recargar un extracto ya cargado, con guardas**
- **Defecto:** no había forma de reemplazar un extracto mal cargado, porque `confirmar` rechaza por hash.
- **Corrección:** `POST /exbc/recargar/{idCuentaBancaria}/{idPeriodo}` revisa cinco guardas **antes** de borrar:
  1. que exista un extracto;
  2. que ningún renglón del extracto (DEXB) esté en un grupo de conciliación ACTIVO;
  3. que ninguno tenga una partida en tránsito;
  4. que el período de conciliación no esté cerrado;
  5. que la conciliación no esté VERIFICADA.
  Las filas que enlazan los renglones con grupos de conciliación (GCEX) de grupos INACTIVOS se borran en cascada. Son
  enlaces muertos, porque `deshacerGrupo` no los borra: bloquear por ellos habría dejado la recarga imposible para
  siempre. El cuerpo de `confirmar` se extrajo a `ejecutarImportacion`, que comparten las dos operaciones.
- **Dónde:** `ImportacionExtractoBancarioServiceImpl`, `ExtractoBancarioRest`. Guion en `tsr/PRUEBA-MANUAL-RECARGAR-EXTRACTO.md`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**f3473cab / 19363599: las validaciones del extracto responden 400 con el motivo**
- **Defecto:** las guardas de `recargar`, `validar` y `confirmar` (período cerrado, archivo ya cargado, filas
  conciliadas, etc.) salían como 500 con un prefijo, como si el servidor se hubiera caído.
- **Corrección:** una `IncomeException` responde 400 con su mensaje tal cual. Los demás errores siguen en 500.
- **Dónde:** `ws/rest/tsr/ExtractoBancarioRest`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**e609e4ed: el extracto de Atlántida no cargaba por una fila de más**
- **Defecto:** el encabezado se buscaba en una posición fija. Una fila extra del banco corría todo un renglón, y el
  mensaje culpaba a la cuenta seleccionada. Además, el saldo y la fecha llegaban como texto donde se esperaba un número
  o una fecha nativa.
- **Corrección:**
  - `buscarFilaEncabezado` prueba una ventana de desplazamientos (0, ±1, ±2) sin relajar la validación por columna
    exacta;
  - `getCellFechaFlexible` lee la fecha nativa o el texto con el formato que impone cada subclase, y nunca infiere el
    orden día/mes;
  - el monto se acepta como número o como texto.
- **Dónde:** `ejb/tsr/parser/AbstractExcelStatementParser`, el parser de Atlántida.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**a25e65bf: importadores de extractos de once bancos**
- **Defecto:** no se podían cargar extractos bancarios; no existía la función.
- **Corrección:** el paquete `ejb/tsr/parser`: una fábrica por banco y once parsers sobre `AbstractExcelStatementParser`,
  que alimentan `TSR.EXBC` y `TSR.DEXB`.
- **Dónde:** `ejb/tsr/parser/*`, `ImportacionExtractoBancarioServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

### Movimientos y egresos

**G11: descripciones bancarias truncadas por bytes** (`63da0eae`)
- **Defecto:** `MVCBDSCR` (200) y `DEXBDSCR` (500) se truncaban por caracteres, no por bytes. Con tildes, un texto
  largo daba ORA-12899 y deshacía el pago entero.
- **Corrección:** `MVCBDSCR` se trunca a 200 bytes y se registra el texto original en el log, en todos los puntos de
  `MovimientoBancoServiceImpl`. `DEXBDSCR` se trunca a 500 bytes en los once parsers. Lo que ya cabía queda igual.
- **Dónde:** `ejb/tsr/serviceImpl/MovimientoBancoServiceImpl`, `ejb/tsr/parser/*`, utilitario `TextoBytes`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** EAR final.

**a4e1e042: egreso pagado con el saldo de un anticipo**
- **Defecto:** no había forma de cerrar contra gasto un anticipo de viáticos sin sustento.
- **Corrección:** `POST /egrs/procesar` acepta `idAnticipo`:
  - el egreso nace PAGADO, sin pago programado ni movimiento bancario;
  - el asiento va al Debe de la cuenta del grupo del producto y al Haber de los anticipos del proveedor;
  - baja el saldo del anticipo y del PRCC (cuenta contable del titular, `PersonaCuentaContable`) tipo 2 juntos.
  `anularEgreso` lo revierte sin tragarse errores, y `anularAnticipo` rechaza un anticipo que pagó un egreso vivo.
- **Dónde:** `ejb/tsr/serviceImpl/EgresoServiceImpl` (`procesarEgreso`, `anularEgresoConAnticipo`).
- **Propiedad:** ninguna. Sin `idAnticipo`, el flujo es el de siempre.
- **Scripts:** `tsr/sql/e2-89-ddl-egreso-pagado-con-anticipo.sql` (`TSR.EGRS.EGRSANTP`), **antes del WAR**.
- **Estado:** Producción.

**6effa975: anular un egreso dejaba vivo su pago POR_APROBAR**
- **Defecto:** la consulta de pagos vigentes omitía POR_APROBAR. El egreso quedaba ANULADO con un pago aprobable, y si
  tesorería lo aprobaba después, salía dinero de algo ya anulado.
- **Corrección:** una consulta propia en el llamador que incluye POR_APROBAR en la rama que anula en cascada. El DAO
  compartido no se tocó, porque cambiarlo afectaba a otros módulos.
- **Dónde:** `EgresoServiceImpl.anularEgreso`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**7663155c: el egreso ya no exige cuenta de origen**
- **Defecto:** la elección de la cuenta de origen se había movido a la aprobación, pero dos guardas del registro (en
  el REST y en el servicio) la seguían exigiendo. No se podía registrar ningún egreso en producción.
- **Corrección:** se quitan las dos guardas. Queda una más chica: una cuenta nula con `debitoAutomatico=true` se
  rechaza, porque esa rama ignoraría el flag.
- **Dónde:** `ws/rest/tsr/EgresoRest`, `EgresoServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**9751d151 (S3): registrar un anticipo a proveedor ya no exige cuenta**
- **Defecto:** la pantalla no manda la cuenta y el backend la exigía, así que el registro fallaba siempre.
- **Corrección:** sin cuenta, el pago nace POR_APROBAR, igual que en el egreso y la caja chica.
- **Dónde:** `ejb/cxp/serviceImpl/AnticipoProveedorServiceImpl` y el circuito PGTR.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**ad8b56ce: asignar la cuenta de destino a un pago por aprobar; la cuenta bancaria guarda su fecha de alta**
- **Defecto:**
  - un pago nacido sin cuenta de destino solo se podía anular y volver a registrar;
  - la bandeja no avisaba lo que la aprobación iba a rechazar;
  - ninguna cuenta nueva guardaba su fecha de alta (`CTBNFCRG`).
- **Corrección:**
  - `POST /pgtr/cuentaDestino/{id}` asigna la cuenta, con las mismas validaciones del registro;
  - el criterio de «tiene cuenta» está en un solo método, que usan la bandeja y la aprobación;
  - `CTBNFCRG` se llena en el alta.
- **Dónde:** `ejb/cxp/serviceImpl/PagoProgramadoServiceImpl`, `ejb/tsr/serviceImpl/CuentaBancariaTitularServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**de36116e / 6c6f0d7e / baa2be58: formateadores reales del archivo del banco (Internacional y Pacífico)**
- **Defecto:**
  - el formateador plano decía «NO USAR EN PRODUCCIÓN»;
  - un tabulador o un salto de línea en el texto libre corría todos los campos posicionales del archivo;
  - el campo de observación superaba el máximo del banco;
  - la identificación no se validaba, y el banco rechaza el archivo entero sin decir la fila;
  - el código de institución salía de la PK de `TSR.BEXT` y no del código BCE (`BEXTTRJT`). El banco interpreta un
    código vacío o desconocido como su propia institución, así que el dinero podía ir a otro banco.
- **Corrección:**
  - el paquete `ejb/tsr/formateador`, con una fábrica por banco de origen que falla explícitamente si el banco no
    está soportado;
  - Internacional: 12 campos separados por tabulador, en windows-1252 y con el valor en centavos;
  - Pacífico: xlsx de 14 columnas, con el valor en dólares;
  - un saneo único sobre todos los campos antes del `join`;
  - validación de la longitud de la identificación;
  - el código BCE sale de un solo resolver (`CodigoBancoBeneficiarioResolver`);
  - el archivo se guarda con los bytes del formateador.
- **Dónde:** `ejb/tsr/formateador/*`, `CodigoBancoBeneficiarioResolver`, `PagoProgramadoServiceImpl.generarLote`.
- **Propiedad:** ninguna.
- **Scripts:** de medición, `tsr/sql/e2-15` y `e2-17`. El `e2-14` se canceló.
- **Estado:** Producción.

**050a8000 / 66ac1fc9 / d28e44ec: tipo de identificación, identificación y nombre de la cuenta del beneficiario**
- **Defecto:**
  - los formateadores leían `TTLRRYYB`, que es el rubro **padre** del tipo de identificación, en lugar del hijo
    `TTLRRZZB`. El archivo fallaba siempre para los pagos de cxp;
  - el banco valida contra la identificación con la que se abrió la cuenta, que puede diferir de la que usa el titular
    para facturar;
  - el nombre que viajaba era el del titular del pago, no el del dueño de la cuenta.
- **Corrección:**
  - se lee el hijo, y solo se confía en él si las dos columnas no son nulas;
  - `CuentaBancariaTitular` mapea `CTBNTPID`/`CTBNIDNT` (cédula 10, RUC 13, pasaporte 5-15) y `CTBNNMBR`;
  - un solo `IdentificacionBeneficiarioResolver` para los dos bancos;
  - los mensajes nombran al beneficiario.
- **Dónde:** `ejb/tsr/formateador/*`, `model/tsr/CuentaBancariaTitular`, `CuentaBancariaTitularServiceImpl.saveSingle`.
- **Propiedad:** ninguna.
- **Scripts:** `tsr/sql/e2-42-identificacion-de-la-cuenta-bancaria-del-titular.sql` y
  `tsr/sql/e2-50-nombre-titular-cuenta-bancaria.sql`, los dos **antes del WAR**. Sin ellos, toda lectura de cuentas da
  ORA-00904.
- **Estado:** Producción.

**5e344ae6: `TipoCuentasBancarias` estaba invertida**
- **Defecto:** la constante decía CORRIENTE=1 y AHORROS=2, y el rubro 23 tiene 1=AHORRO y 2=CORRIENTE. El archivo del
  banco mandaba el tipo de cuenta al revés.
- **Corrección:** se corrige la constante, no los formateadores. Queda documentado que el rubro se identifica por
  código alterno, no por PK.
- **Dónde:** `rubros/TipoCuentasBancarias`.
- **Propiedad:** ninguna.
- **Scripts:** de medición, `tsr/sql/e2-20-tipo-de-cuenta-invertido-en-archivo-banco.sql`.
- **Estado:** Producción.

**3e77606f / 46465a81: pago con cheque; un cheque respalda varios pagos**
- **Defecto:** el modelo de cheques existía pero nadie lo invocaba. Además, el índice único `PGS.UQ_PGTR_DTCH`
  impedía que un cheque respaldara varios pagos, y seis lugares asumían «un cheque, un pago» sin fallar de forma
  visible:
  - el valor y el beneficiario se pisaban con los del último pago;
  - reversar un pago anulaba el cheque de los demás;
  - el listado duplicaba filas.
  Un séptimo lugar, el pago de factura en `AplicacionPagoCxpServiceImpl.aplicarPagoTransferencia`, no estaba en el
  diseño.
- **Corrección:**
  - la recepción de chequera valida que el rango no se solape y genera un cheque por número;
  - el pago con cheque toma el menor número disponible, pasa el cheque a GENERADO y deja el pago CONFIRMADO;
  - `asignarAGrupo` toma el cheque una sola vez para todo el grupo, bajo lock pesimista;
  - reversar un pago del grupo se bloquea: se reversa el grupo entero;
  - el beneficiario se compara por **id de titular**, nunca por nombre;
  - un conflicto se distingue por tipo (`ConflictoNegocioException`, 409), no por el texto del mensaje.
- **Dónde:** `ejb/tsr/serviceImpl/ChequeServiceImpl`, `ChequeraServiceImpl`, `ChequeDaoServiceImpl`,
  `PagoProgramadoServiceImpl`, `AplicacionPagoCxpServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:**
  - `tsr/sql/01-cheques-pago-programado.sql`, `03-cheques-unicidad.sql` y `04-cheques-fk-titular.sql`;
  - `tsr/sql/lap1-03-cheque-multiples-pagos.sql`, **antes del WAR**.
- **Estado:** Producción.

**3e77606f / 091db2c4 / 9e1f9aba / b1c3a9bd / ff143cfc: caja chica**
- **Defecto:**
  - la caja chica se modelaba como un banco ficticio;
  - la reposición y la apertura no validaban la fecha contra el último cierre ni contra un borrador;
  - `confirmarCierre` comparaba contra un saldo congelado;
  - una reposición anulada o rechazada dejaba su movimiento activo;
  - la edición desde la pantalla grababa el estado en null, porque `merge` no relee la fila, y sacaba la caja de
    circulación;
  - no había forma de dar de baja una caja ni de anular una reposición o una apertura.
- **Corrección:**
  - las tablas propias `TSR.CJCH`, `MVCH`, `CRCH` y `PTCH`. El saldo se calcula de los movimientos;
  - la reposición es un pago normal de origen externo;
  - las fechas se validan contra los cierres;
  - el cierre se recalcula al confirmar;
  - la anulación de movimientos está centralizada;
  - `saveSingle` relee el estado interno;
  - `POST /cjch/anular/{id}` (exige saldo 0) y `POST /cjch/activar/{id}`;
  - `POST /mvch/anular/{id}` delega en `revertirPagoConfirmado` o `anularPago` según el estado del pago.
- **Dónde:** `ejb/tsr/serviceImpl/{CajaChica,MovimientoCajaChica,CierreCajaChica}ServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:**
  - `tsr/sql/02-caja-chica.sql` y `05-caja-chica-custodio.sql`;
  - `tsr/sql/lap1-04-caja-chica-estado-borrado-en-edicion.sql`, de recuperación;
  - `tsr/sql/lap1-06-caja-chica-motivo-anulacion.sql`, **antes del WAR**.
- **Estado:** Producción.

**ffc490fe / c4af0411: el gasto de caja chica paga una factura o una liquidación**
- **Defecto:** pagar un documento desde la caja chica reconocía el gasto dos veces, y una factura se podía pagar dos
  veces: desde la bandeja y desde la caja chica.
- **Corrección:**
  - con `tipoDocumento`/`idDocumento`, el gasto va al Debe de la cuenta por pagar del proveedor y al Haber de la caja,
    y crea la `AplicacionPagoCxp` de tipo CAJA_CHICA;
  - se valida en el servidor que el documento sea del mismo proveedor y el saldo contra los pagos vigentes no
    confirmados;
  - el producto se deriva del documento solo si es inequívoco;
  - la anulación reversa la aplicación sin tragarse errores.
- **Dónde:** `MovimientoCajaChicaServiceImpl` (`gasto`, `anularGasto`), `AplicacionPagoCxpServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** `tsr/sql/e2-07-aplicacion-desde-caja-chica.sql`.
- **Estado:** Producción.

### Asientos

**U-4 / U-5: usuario obligatorio y atomicidad del asiento en tsr** (`98bb6e2e`, `0f7d7835`)
- **Defecto:** había procesos de tsr que grababan o anulaban asientos con el usuario «SISTEMA», y tres `catch`
  tragaban el error del asiento:
  - `IngresoServiceImpl` (anulación);
  - `MovimientoCajaChicaServiceImpl.anularGasto`;
  - `CierreCajaChicaServiceImpl.anularCierre`.
  El documento quedaba ANULADO con el asiento vivo, o la transacción quedaba en rollback-only sin aviso.
- **Corrección:**
  - ingresos, egresos, caja chica, cheques, chequeras y conciliación validan primero el usuario
    (`UsuarioValidacionService`), sin rellenos;
  - se quitan los tres `catch`;
  - las anulaciones antiguas de un solo argumento quedan `@Deprecated` y lanzan un error claro;
  - la defensa central de `AsientoService` (`generarAsiento`, `insertarCabeceraAsiento`, `generaCabeceraTransferencia`)
    rechaza un asiento sin usuario real.
- **Dónde:** `ejb/tsr/serviceImpl/*`, `ejb/cnt/serviceImpl/AsientoServiceImpl`. Ver `cnt/DISENO-USUARIO-OBLIGATORIO.md`
  §13 y `cnt/INVENTARIO-ATOMICIDAD-ASIENTOS.md` #12-14.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**e7103b60: tipos IN-A/EG-A/DI-A y numeración por módulo**
- **Defecto:** los asientos automáticos no distinguían si movían dinero de un banco real, ni registraban su módulo de
  origen.
- **Corrección:** el asiento es IN-A o EG-A según entre o salga dinero de un banco real, y DI-A si no toca banco. Lleva
  el módulo de origen y una numeración mensual por módulo. Los reversos conservan el tipo y el módulo. La vigencia se
  lee del rubro 249 (`ed53e8b7`).
- **Dónde:** `ejb/cnt/serviceImpl/AsientoContableServiceImpl` y los llamadores de tsr.
- **Propiedad:** ninguna (la vigencia va por rubro).
- **Scripts:** `cnt/sql/e2-111-tipos-automaticos-banco-real-y-modulo-origen.sql`, **antes del WAR**.
- **Estado:** Producción.

**N-8: centro de costo del egreso** (`a1548ad4`)
- **Defecto:** el egreso no llevaba centro de costo, y el asiento lo perdía.
- **Corrección:** `TSR.EGRS.CNCSCDGO`. El centro de costo se aplica en el embudo `generarAsiento` mediante
  `ContextoCentroCosto`, solo cuando el contexto está activo. Se agrega `GET /cncs/obligatorio`.
- **Dónde:** `model/tsr/Egreso`, `EgresoServiceImpl`, `ejb/cnt` (`ContextoCentroCosto`).
- **Propiedad:** `saa.cxp.centroCostoObligatorio`, apagada. Solo esa propiedad hace que se rechace.
- **Scripts:** `tsr/sql/e2-118-egreso-centro-de-costo.md`, **obligatorio antes del WAR**. Sin él, ORA-00904.
- **Estado:** EAR final, armado en prod-1130/1130b/1130c.

**2b152696 · C17 (b): validación temprana de mes cerrado**
- **Defecto:** un ingreso o un egreso en un mes contable cerrado fallaba tarde, en el asiento, después de haber
  grabado datos de negocio.
- **Corrección:** `validarContableAbierto` corre al inicio de ingresos y egresos.
- **Dónde:** `IngresoServiceImpl`, `EgresoServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**7da5b002: el ingreso, el egreso y la devolución de anticipo devuelven el código del asiento**
- **Defecto:** la respuesta solo traía el número alterno del asiento, y el reporte `RPRT_ASNT_CNTB` necesita el código.
- **Corrección:** se agrega `idAsiento` a la respuesta, sin quitar nada.
- **Dónde:** `IngresoServiceImpl`, `EgresoServiceImpl`, `DevolucionAnticipo*`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

### Otros

**241211b7 / 7a9cad25 / abfdbedb: grafos EAGER que tumbaban producción**
- **Defecto:** una relación `@ManyToOne` nueva (`AplicacionPagoCxp.movimientoCajaChica`) cerró un ciclo EAGER
  `APLP → MVCH → PGTR`. Las consecuencias:
  - aprobar **cualquier** pago daba ORA-04036, con unos 175 joins;
  - `/mvch/listar` se colgaba aun con el resultado vacío;
  - `MovimientoCajaChica.pagoProgramado` arrastraba el grafo entero en cada fila.
- **Corrección:**
  - las relaciones pasan a id crudo (`Long idMovimientoCajaChica`, `Long idPago`). No se usó LAZY, por el riesgo de
    serializar un proxy fuera de la transacción;
  - los listados usan una proyección escalar con `left join` explícito;
  - se actualizó `obtieneCampos()`.
- **Dónde:** `model/cxp/AplicacionPagoCxp`, `model/tsr/MovimientoCajaChica`, `MovimientoCajaChicaServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno. La columna no cambia.
- **Estado:** Producción.

**457be630: filtros de servidor en `/pgtr/listar` y `/egrs/listar`**
- **Defecto:** se filtraba en el navegador sobre listas completas.
- **Corrección:**
  - `/pgtr/listar` acepta `formaPago`;
  - `/egrs/listar` acepta `idTitular`, `concepto` (`upper like`) y `desde`/`hasta`.
  `formaPago` no se agregó a egresos a propósito, porque es `@Transient`. El concepto ahora distingue tildes.
- **Dónde:** `ws/rest/tsr/EgresoRest`, `EgresoDaoServiceImpl`, `PagoProgramado*`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**34609bd5: el saldo global de anticipos ya no se descuadra en silencio**
- **Defecto:** `actualizarSaldoInicialPrcc` se tragaba el error cuando no había cuenta de anticipos. Además,
  `PersonaCuentaContable` tipo 2 se podía editar a mano y nacía sin saldo.
- **Corrección:**
  - el error se propaga, y dentro de un lote bancario revierte todo el lote;
  - al editar, se conserva el saldo persistido;
  - al crear, el saldo nace con la suma de los anticipos confirmados.
- **Dónde:** `ejb/tsr/serviceImpl/PersonaCuentaContableServiceImpl`, los anticipos de cxp y cxc.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**663e4286 (4) / e2-13: comandos de búsqueda del rubro 71 y la numeración de `SCP.PDTR`**
- **Defecto:** algunos scripts usaban una secuencia de `SCP.PDTR` que no existe, y sus reversos borraban rangos de PK
  ajenos. Uno de ellos se llevaba los comandos de búsqueda (paréntesis, IS NULL) que usa `selectByCriteria` en todo el
  sistema.
- **Corrección:** los scripts se corrigieron a PK explícitas medidas contra la base.
- **Dónde:** solo scripts.
- **Propiedad:** ninguna.
- **Scripts:** `tsr/sql/e2-08-diagnostico-comandos-busqueda.sql` y
  `tsr/sql/e2-13-inserta-los-tres-comandos-de-busqueda-faltantes.sql`.
- **Estado:** Producción.

### Defectos conocidos aún abiertos (tsr)

- **G09 + H04 (D-054): sugerencias y grupos de conciliación.**
  - **Qué se decidió:**
    - un anticipo solo va en el pase 1:1;
    - un subconjunto de nómina por empleado solo junta líneas de la misma orden y del mismo día;
    - `conciliarGrupo` rechaza que se mezclen pagos individuales o anticipos con un lote;
    - el 1:N vale con la misma orden y el mismo día.
  - **Estado:** está **decidido pero no programado** en ninguna rama `ear/*`. Va detrás de la propiedad
    `saa.conciliacion.reglasD054`.
  - **Sin resolver:** reconocer un débito de lote en el texto del extracto.
  - Ver `general/P3-E2-DISENO-CORTO-POR-ITEM.md`, que está en `main`.
- **`DELETE /exbc`:** el genérico borra el extracto físicamente, sin guardas. Se dejó aparte en `8edab19a`.
- **`MovimientoBancoRest`:** es una API abierta que se salta las reglas de creación. Está investigada y sin cambiar
  (`DISENO-CONCILIACION-PARTIDAS-EN-TRANSITO.md` §7bis).
- **`EgresoServiceImpl.completaFormaPago`:** arma un IN sin techo, con riesgo de ORA-01795. El filtro de `formaPago`
  en egresos sigue pendiente, porque exige un join contra `PGS.PGTR`.
- **Consultas HQL inválidas en DAO de tsr (VCN #19):**
  - `delete b from X b`;
  - consultas sin alias;
  - un parámetro sin dos puntos en `ConciliacionDaoServiceImpl.selectRegistrosByConciliacion`.
  Están corregidas **solo en `main`** (`e9bec911`) y no se ejecutaron nunca.
- **`RPRT_CNCL_CNTA` y `RPRT_CNCL_GNRL`:** usan `SELECT *` en la envoltura de la consulta. Corregido **solo en
  `main`** (`e9bec911`, VCN #25b), sin probar contra Oracle.

### Solo en main, sin validar (tsr)

- **Lote 14 de VCN** (`e9bec911`), parte tsr:
  - **#19:** consultas HQL inválidas en 18 DAO de tsr, entre ellos `AuxDeposito*`, `TempCobro*`, `TempPago`,
    `CierreCaja`, `CuentaBancaria`, `DesgloseDetalleDeposito` y `Conciliacion`;
  - se borra `CuentaBancariaDao.selectBancoNumeroByIdCuenta`, que no tenía llamadores;
  - **#25:** conciliación sin `SELECT *`, y se quita `fontName="Tahoma"` en reportes de tsr.
- **Lote 13 de VCN** (`c11463da`), **#1:** `PersonaCuentaContableDaoServiceImpl.selectByTitularRolTipoCuenta` ya no
  devuelve la cuenta del **otro** rol del titular. El respaldo queda solo para un rol nulo, con aviso. Tiene 12
  llamadores en cxc y cxp.

### Reglas de diseño aprendidas (tsr)

1. **Un `@ManyToOne` nuevo puede cerrar un ciclo EAGER con relaciones que ya existían en el otro extremo** (`241211b7`).
   - Antes de mapear una relación, revisar las FK de la entidad de destino.
   - Para referencias de paso, preferir el id crudo.
   - En los listados, usar proyecciones escalares, no `select a from Entidad a`.
2. **Un IN de Oracle tiene un techo de 1000 elementos** (`542b6a80`). La partición en lotes va **dentro del DAO** para
   que la hereden todos los llamadores, y la lista se deduplica antes.
3. **Un mapeo posicional se corre con un elemento de más y no avisa** (`6c6f0d7e`): un tabulador en un archivo
   bancario, igual que un `SELECT *` en un `.jrxml`. El saneo va en un solo lugar, sobre todos los campos.
4. **Generar mal es peor que no generar** (`de36116e`, `baa2be58`). Un código de banco vacío no rebota: se va a otra
   institución. Ante un dato inválido, se aborta nombrando el pago y el beneficiario.
5. **Código alterno contra PK, y padre contra hijo, en los rubros** (`050a8000`, `baa2be58`, `5e344ae6`). La
   confusión se repitió al menos tres veces. Hay que verificar contra la base qué columna lleva el dato real y dejarlo
   comentado donde alguien se volvería a equivocar.
6. **Las consultas de «pagos vigentes» deben incluir POR_APROBAR** (`6effa975`). Anular un documento sin anular su
   pago POR_APROBAR deja dinero aprobable de algo anulado.
7. **Al mover una decisión de una capa a otra, las validaciones que dependían de ella no viajan solas** (`7663155c`).
   La que se queda atrás no falla: estorba.
8. **Un `merge` sin releer la fila borra el estado interno que el cliente no reenvía** (`9e1f9aba`). El estado, el
   usuario, la fecha de registro y los motivos se releen en el servidor.
9. **La fecha de un movimiento es la del hecho contable, no la de hoy** (`90afd06f`). Si no, la conciliación lo saca de
   su mes.
10. **Un filtro puede tener una segunda función oculta** (`021ae1cd`). La tolerancia de días acotaba también la
    combinatoria 2^n. Quitarla sin reponer el tope habría apagado dos pases sin ningún error.
11. **Una guarda de borrado debe distinguir los enlaces muertos de los vivos** (`8edab19a`). Si no, la operación queda
    imposible para siempre.
12. **Todo texto que va a un `VARCHAR2` se mide en bytes UTF-8** (G11, `63da0eae`). Un ORA-12899 deshace la
    transacción entera, pago incluido.
13. **Un error de negocio es 400, no 500** (`f3473cab`, `19363599`, N-9). Un conflicto se distingue por el tipo de
    excepción, nunca por el texto del mensaje (`46465a81`).
14. **Ningún `catch` traga la falla del asiento** (U-5). Dejar el documento anulado con el asiento vivo, o una
    transacción en rollback-only silenciosa, es peor que fallar.
15. **Un control de cierre debe comparar contra la conciliación cerrada, no contra el extracto crudo** (N-9). Las
    partidas en tránsito son legítimas.
16. **La fecha que importa de cada banco se decide en su parser, no en el motor** (`7406fb80`). El orden día/mes nunca
    se infiere (`e609e4ed`, N-9).

---

## Recursos humanos (rhh)

### Cálculo del período y cabecera

**#20 ítem 9: la cabecera del período sale del detalle guardado** (`9db264e5`, `5667e835`)
- **Defecto:** `calcularPeriodo` acumulaba los totales en memoria sobre los contratos de la corrida. Una nómina (NMNA)
  de un contrato que dejó de estar activo seguía en el detalle pero no sumaba en la cabecera, y las dos divergían sin
  ruido. Además, la cabecera contaba y sumaba las nóminas EXCLUIDA o ANULADA.
- **Corrección:** después de `em.flush()`, la cabecera toma:
  - los totales de `SUM` sobre `RHH.NMNA` del período;
  - el número de empleados de `COUNT` (`sumasByPeriodo`), sin EXCLUIDA ni ANULADA, con el mismo criterio que
    `cerrarPeriodo` y `PlanillaControlIessServiceImpl`.
  Se agrega un «Aviso:» si el detalle tiene más nóminas que los contratos procesados.
- **Dónde:** `ejb/rhh/serviceImpl/ProcesoNominaServiceImpl.calcularPeriodo` y `actualizaCabecera`,
  `NominaDaoService.sumasByPeriodo`. Diseño en `rhh/RRHH-20-MOTOR-NOMINA-9-17-18-23.md`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** EAR final.

**381b216d: recalcular o reincorporar a un colaborador actualiza la cabecera y genera la variación del IESS**
- **Defecto:**
  - `recalcularEmpleado` dejaba la cabecera con los totales de la última corrida del período;
  - la novedad de variación al IESS solo nacía en `calcularPeriodo`.
- **Corrección:** `recalcularEmpleado` y `reincorporarEmpleado` llaman a `generaVariacionIess`, con sus avisos en
  `advertencias`, y a `actualizaCabecera`. El estado no cambia.
- **Dónde:** `ProcesoNominaServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** EAR final.

**Motor A / B / C (agosto de 2026): prorrateo, no retención del IR y selector de activos** (`8e173fd0`)
- **Defecto:**
  - **A:** el prorrateo de ingreso usaba días calendario (x/31) y daba días con decimales;
  - **B:** no había forma de expresar «este empleador no retiene IR a este trabajador» (art. 43 LRTI, varios
    empleadores);
  - **C:** `selectActivosEnPeriodo` filtraba por el estado de **hoy** del empleado. Al recalcular un mes pasado
    perdía a quien salió después.
- **Corrección:**
  - **A:** prorrateo comercial `min(díaFin, base) − min(díaInicio, base) + 1`, sobre un mes de 30;
  - **B:** columnas `CNTE.CNTENRIR` (+ el motivo en `CNTENRMT`). Con «S», la retención es cero y no se genera ningún
    renglón;
  - **C:** el selector decide por la fecha de terminación del contrato, no por el estado actual.
- **Dónde:** `ProcesoNominaServiceImpl` (`calculaDiasTrabajados`, paso 11), `ContratoEmpleadoDaoServiceImpl.selectActivosEnPeriodo`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/47`, para las columnas `CNTENRIR`/`CNTENRMT`.
- **Estado:** Producción.

**Puntos 10 + 22: fondos de reserva desde el aniversario, prorrateados** (`c86f0a9b`)
- **Defecto:**
  - la rama ACUMULADO no comprobaba la antigüedad y provisionaba desde el primer mes;
  - la rama MENSUALIZADO pagaba el mes completo el primer mes, sin prorratear desde el aniversario.
- **Corrección:** `fechaAniversarioFondosReserva` y `baseFondosReservaProrrateada`, con la fórmula `30 − d`, no
  `30 − d + 1`. El fondo nace al día siguiente de cumplirse el año. No reutiliza `calculaDiasTrabajados`, que tiene
  otra convención.
- **Dónde:** `ProcesoNominaServiceImpl`, paso 8.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**Punto 16: el período de nómina valida su rango** (`6a23e986`)
- **Defecto:** `PeriodoNominaServiceImpl.saveSingle` no validaba nada. Un período del 1 de enero al 21 de agosto habría
  calculado 21 días para todos, sin ningún error.
- **Corrección:** `validaPeriodo` exige el año y el mes declarados, unas fechas coherentes con ese año y mes, y un rango
  de un mes.
- **Dónde:** `ejb/rhh/serviceImpl/PeriodoNominaServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**Punto 12: la cuota del descuento recurrente se marca al pagar** (`f08e92b2`, ajustado en `0f7d7835`)
- **Defecto:** la cuota de descuento (`CTDS`) se aplicaba en el rol pero no se marcaba:
  - el estado (`CTDSESTD`) quedaba PENDIENTE;
  - el valor descontado (`CTDSVLDS`) quedaba en 0;
  - el saldo del descuento recurrente (`DSRCSLDD`) no bajaba.
  Un préstamo nunca bajaba de saldo.
- **Corrección:** `CierreCuotasDescuentoService.descuentaCuotasDelPeriodo` marca las cuotas al confirmar el pago. Desde
  U-5 corre en `REQUIRED`, no en `REQUIRES_NEW`, para que las cuotas, el asiento y el período PAGADO se confirmen o
  reviertan juntos.
- **Dónde:** `ejb/rhh/serviceImpl/CierreCuotasDescuentoServiceImpl`, `ContabilizacionNominaServiceImpl`,
  `GeneracionOrdenPagoServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**b1d467d7: las vacaciones aprobadas salen de los días de sueldo**
- **Defecto:** se pagaban 30 días de sueldo **más** las vacaciones.
- **Corrección:** los días de vacaciones se restan de los días de sueldo. Los días IESS, los fondos de reserva y el
  décimo cuarto no cambian. El recálculo anula la variación por horas extra PENDIENTE que ya no corresponde.
- **Dónde:** `ProcesoNominaServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

### Provisiones y beneficios sociales

**#20 ítem 17: una provisión sin concepto se rechaza** (`9db264e5`)
- **Defecto:** `generaProvision` grababa `PVNM.CPNMCDGO` nulo cuando no encontraba el concepto. La provisión quedaba
  sin cuenta contable y el daño aparecía meses después.
- **Corrección:** con un valor distinto de 0 y sin concepto, sale una `IncomeException` con un mensaje para el
  usuario. Pasa también al simular. Con valor 0 no cambia nada. El contrato queda en `conError`, sin marcar
  rollback-only, porque las llamadas son internas a la instancia.
- **Dónde:** `ProcesoNominaServiceImpl.generaProvision`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** EAR final.

**b4a66e8a: la baja de provisión del décimo ponía la provisión al HABER**
- **Defecto:** la baja reutilizaba la línea de la plantilla de provisión **mensual**, donde la cuenta va al Haber, y
  `construyeLinea` hereda el lado de la plantilla. El asiento de pago salía descuadrado por el doble de la provisión.
- **Corrección:** la sobrecarga `construyeLinea(plantilla, valor, forzarDebe)` impone el lado en las líneas de esta
  baja. Los demás llamadores siguen heredando el lado.
- **Dónde:** `ejb/rhh/serviceImpl/ContabilizacionNominaServiceImpl.contabilizarBajaProvisionBeneficioSocial`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**9ae1307a → db91ceb6: baja de provisión de décimos, fondos de reserva y vacaciones: primero topada y después íntegra**
- **Defecto:**
  - **primera versión:** `RHH.PVNM` incluye los períodos históricos que nunca generaron asiento, y debitar por PVNM
    excedía el pasivo acreditado. Se topó contra lo contabilizado (`modo = PRODUCTIVO_CONTABILIZA`);
  - **medido después:** los meses anteriores a la puesta en marcha vinieron como saldos iniciales en 2.5.09 y 2.5.14,
    sin fila en PVNM. Con el tope, la mayor parte del pasivo real se fue a gasto sin aviso.
- **Corrección:** decisión del usuario «A». La baja va **íntegra**, en una sola línea al Debe contra la plantilla de
  provisión, con el lado impuesto, y el banco al Haber. Se elimina la rama de gasto. `descargaProvisionActuarial`
  (jubilación y desahucio) **sí** sigue topada, porque sin estudio actuarial no hay provisión.
  - Hallazgo lateral: `RhhTipoBeneficioSocial` y `RhhTipoProvision` cruzan los códigos 3 y 4. Se resuelve con un
    traductor explícito que falla de forma visible.
- **Dónde:** `ContabilizacionNominaServiceImpl`, `ProvisionNominaDaoServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e2-30-por-que-la-baja-de-provision-fue-a-gasto.sql`, de medición.
- **Estado:** Producción.

**N-10 · H02 / D-202: baja de provisiones con tope por empleado** (`53dd058c`)
- **Defecto:** con la baja íntegra, el pago de un empleado puede consumir la provisión de otros. Un pozo común esconde
  las cuentas deudoras por empleado.
- **Corrección:** antes del asiento se calcula, por empleado:
  `provisión = PVNM productivo + saldo de apertura SLAP aplicado − liquidaciones ya pagadas`.
  - **AVISO** (por defecto): el asiento no cambia; el exceso va a la glosa y el detalle por código de empleado va al
    log.
  - **RECHAZO:** no graba y responde con la lista.
  - **NO:** se comporta como antes.
  Las lecturas van en `REQUIRES_NEW` y nunca tumban el pago.
- **Dónde:** `ejb/rhh/util/TopeProvisionEmpleado`, `ContabilizacionNominaServiceImpl`. Diseño en
  `rhh/N10-TOPE-POR-EMPLEADO-BAJA-PROVISIONES.md`.
- **Propiedad:** `saa.rhh.bajaProvisionTopePorEmpleado` = `AVISO` (por defecto) | `RECHAZO` | `NO`. RECHAZO solo
  después de comparar SLAP contra 2.5.09/2.5.14.
- **Scripts:** ninguno.
- **Estado:** EAR final, armado en prod-1130/1130b/1130c.

**ce82f34d + 663e4286 (2): al gozar vacaciones se debita la provisión, no todo a gasto**
- **Defecto:** nada descargaba la provisión de vacaciones (PVNM tipo 3), así que el gasto se reconocía dos veces: al
  provisionar y al pagar el mes de vacaciones. Además, la previsualización y `validarCuentasContables` resolvían la
  línea 42 contra la plantilla equivocada.
- **Corrección:**
  - el renglón de vacaciones pagadas se reconoce por el **rol de motor 36**, no por código alterno, y debita
    `PROVISION_VACACIONES_POR_PAGAR` con tope por empleado. El resto va a gasto;
  - la línea 42 se resuelve aparte contra la plantilla de provisiones, con el Debe impuesto
    (`LINEA_ROL_FUERA_DE_PLANTILLA_ROL`);
  - sin el concepto de rol 36 todo sigue como antes, y el log deja el UPDATE exacto que falta.
- **Dónde:** `ContabilizacionNominaServiceImpl` (`importesDelRol`, `previsualizar`, `acumulaBajaProvisionVacaciones`).
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e2-29-rol-motor-vacaciones-gozadas.sql`, con el reverso corregido en `663e4286`.
- **Estado:** Producción.

**2b96c3b6 + decimos B (`8e173fd0`): décimo cuarto anual completo**
- **Defecto:**
  - **B:** `calcularDecimoCuarto` leía el valor (`ACMNVLOR`) de un acumulado que guarda días (`ACMNDIAS`), y daba
    0,00 a todos;
  - **2b96c3b6:** solo sumaba el tipo 10 e ignoraba los días anteriores al sistema, que están en la fila de apertura
    del tipo 4 (`BASE_DECIMO_CUARTO`). Se pagaba de menos.
- **Corrección:** se agrega `sumaDiasRango` al DAO, como único lector de días. El cálculo suma los meses cerrados, la
  fila de apertura y los días del mes, el mismo patrón del finiquito. No hay doble conteo: las filas mensuales del
  tipo 4 llevan días nulos.
- **Dónde:** `ejb/rhh/serviceImpl/BeneficioSocialServiceImpl`, `AcumuladoNominaDaoServiceImpl.sumaDiasRango`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e2-27-dias-trabajados-decimo-cuarto.sql`, de medición.
- **Estado:** Producción.

**e3b53abe: los décimos acumulados se generaban también para los mensualizados**
- **Defecto:** se creaban liquidaciones de beneficio social (`RHH.LQBS`) para quien ya cobra el décimo en el rol.
  Pagarlas lo pagaba dos veces.
- **Corrección:** `MENSUALIZADO → continue`, en lugar de `!ACUMULADO → continue`. Así una modalidad nula cae del lado
  que provisiona, que es el complemento exacto de la rama del motor.
- **Dónde:** `BeneficioSocialServiceImpl.generarDecimoTercero` y `generarDecimoCuarto`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**a820203e / 86d2d895 / 663e4286 (1) / f1347d53: ciclo de pago del décimo acumulado (orden de beneficio social, ODBS)**
- **Defecto:**
  - las LQBS se generaban y nunca se pagaban;
  - el rol del mes no se enteraba del décimo pagado;
  - crear la novedad exigía un período ABIERTO, y ningún período vuelve a ABIERTO: era una pared sin puerta;
  - la primera consulta usaba `nvl`, que no es JPQL (`StrictJpaComplianceViolation`).
- **Corrección:**
  - `RHH.ODBS` consolida las LQBS por tipo y año, con un solo pago en tesorería: nace POR_APROBAR, sin desglose;
  - `confirmarPago` exige el pago CONFIRMADO, da de baja la provisión (Debe 40/41/43, Haber 51) y crea una novedad
    **INFORMATIVA** (roles 32/33), que por construcción no entra al neto;
  - la novedad se admite en un período ABIERTO o CALCULADO, con una advertencia para que se recalcule;
  - la comparación con `nvl` se reemplaza por ramas `is null` / `= :p`.
- **Dónde:** `ejb/rhh/serviceImpl/OrdenBeneficioSocialServiceImpl`, `ContabilizacionNominaServiceImpl`, `ws/rest/rhh/OrdenBeneficioSocialRest` (`/odbs`).
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e2-03-orden-pago-beneficio-social.sql` (**antes del WAR**), `e2-04`, `e2-12` y
  `e2-18*-conceptos-decimo-acumulado-pagado.sql`.
- **Estado:** Producción.

**a0b3ed99 / cf53cff3 / 321bb182: revertir y anular una orden de beneficio social**
- **Defecto:**
  - PAGADA era un estado sin salida: revertir en tesorería no tocaba nada de RRHH;
  - una orden ENVIADA se anulaba dejando su pago aprobable en tesorería.
- **Corrección:**
  - `POST /odbs/revertirPago/{id}` anula el asiento con `anulaAsiento`, devuelve las LQBS a pendiente, borra las
    novedades y deja la orden REVERTIDA;
  - exige que tesorería haya revertido primero;
  - si el rol del mes ya absorbió la novedad, rechaza antes de tocar nada;
  - anular una orden anula el pago en los estados 0/1 y rechaza en 2/3;
  - los mensajes nombran los dos pasos en orden.
- **Dónde:** `OrdenBeneficioSocialServiceImpl`, `OrdenBeneficioSocialRest`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e2-19-estado-revertida-orden-beneficio.sql`.
- **Estado:** Producción.

**19647185: décimo tercero pagado por anticipado**
- **Defecto:** no se podía pagar el décimo tercero antes de diciembre sin romper el cálculo.
- **Corrección:**
  - cálculo hasta el 30 de noviembre con roles calculados (`anticipado=true`);
  - ajuste en el rol de diciembre (roles 37/38);
  - descuento en el finiquito (rol 39);
  - contabilidad contra la provisión del décimo tercero;
  - el generador ya no recalcula liquidaciones pagadas o en orden, y responde con `generados`/`omitidosPagados`.
- **Dónde:** `BeneficioSocialServiceImpl`, `ProcesoNominaServiceImpl`, `LiquidacionHaberesServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e3-21-decimo-tercero-anticipado.sql`, **antes del WAR**.
- **Estado:** Producción.

**b4a0e3eb / cc994001: vacaciones con modalidad parametrizable y acreditación automática**
- **Defecto:**
  - solo existía la acreditación por aniversario;
  - la acreditación había que correrla a mano, y la mayoría de los activos quedó sin saldo del año.
- **Corrección:**
  - modalidad 2: 1,25 días por mes en el año calendario, en base 30/360 inclusiva;
  - bitácora de corridas (`RHH.CRVC`) y `GET /sldv/estadoAcreditacion`;
  - acreditación automática al cerrar el período. Corre en el REST después del commit del cierre; si falla, el cierre
    no se revierte y queda ERROR en la bitácora. Se omite si ya hay un corte posterior o si el año es por aniversario.
- **Dónde:** `ejb/rhh/serviceImpl/SaldoVacaciones*`, `PeriodoNominaRest`.
- **Propiedad:** ninguna. La modalidad va en el parámetro `PRNMMDVC`.
- **Scripts:** `rhh/sql/e3-07-modalidad-acreditacion-vacaciones.sql` y
  `rhh/sql/e3-12-bitacora-corridas-acreditacion-vacaciones.sql`, **antes del WAR**.
- **Estado:** Producción.

### Novedades y aprobación

**#20 ítem 18: una novedad necesita contrato vigente en el período** (`9db264e5`)
- **Defecto:** se podía registrar una novedad a quien no estaba en el período. Quedaba huérfana y el motor no la leía
  nunca, sin ningún aviso.
- **Corrección:** `saveSingle` y `save(List)` exigen un contrato en `selectActivosEnPeriodo`, el mismo selector del
  motor. La validación corre en el alta, y en la edición solo si cambia el empleado o el período. Las novedades
  internas, que se graban por el DAO, no pasan por aquí.
- **Dónde:** `ejb/rhh/serviceImpl/NovedadNominaServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** EAR final.

**#20 ítem 23: aprobar deja autor y momento, y es un permiso aparte de capturar** (`9db264e5`)
- **Defecto:** `NVNMUSAP` y `NVNMFCAP` no los escribía nadie. Aprobar era editar `NVNMAPRB` en el mismo formulario de
  captura, así que no había control interno: quien capturaba aprobaba.
- **Corrección:**
  - **(a)**, siempre activo: `aprobar(ids, usuario)`, todo o nada, escribe los tres campos juntos, sin tocar las que
    ya estaban aprobadas (`POST /rest/nvnm/aprobar`, que responde 400/403/404/500);
  - **(b)**, con la propiedad: la captura no aprueba, y una aprobada que cambia vuelve a pendiente;
  - **(c)**, con la propiedad: el permiso se verifica **en el servidor** contra el árbol `SCP.PJRQ` (nodo 1572). El
    interruptor se lee sin cruzar un EJB que pueda lanzar, por la trampa de rollback-only.
- **Dónde:** `NovedadNominaServiceImpl`, `ws/rest/rhh/NovedadNominaRest`. Contrato para el FE en
  `saaFE/docs/rrh/API-APROBACION-NOVEDADES-NOMINA.md`.
- **Propiedad:** `saa.rhh.aprobacionNovedadSeparada` (false) y `saa.rhh.permisoAprobarNovedad` (por defecto 1572).
- **Scripts:** `seguridad/sql/e2-120-permiso-aprobar-novedad.md`, sin correr. Se necesita antes de encender la
  propiedad.
- **Estado:** EAR final.

**f4fd0561 (2)(3)(4): las vacaciones se aprueban por su ciclo real; guarda de período centralizada**
- **Defecto:**
  - el FE aprobaba las vacaciones con un PUT que `saveSingle` grababa tal cual. Las solicitudes quedaban APROBADAS sin
    consumir saldo, sin detalle de consumo de vacaciones (DVAC) y sin novedad, y el rol no tenía el renglón;
  - la guarda de período estaba copiada en tres clases, y una exigía ABIERTO estricto, un estado inalcanzable.
- **Corrección:**
  - `saveSingle` rechaza los cambios de estado hacia o desde APROBADA, RECHAZADA y ANULADA, e ignora
    `usuarioAprobacion`/`fechaAprobacion` entrantes;
  - `anularAprobacion` acepta también SOLICITADA;
  - `PeriodoModificableNomina.exige` admite ABIERTO o CALCULADO, pide esperar en EN_CALCULO y rechaza desde APROBADO
    en adelante;
  - `POST /slct/consumirSaldoSinNovedad/{id}` repara los casos viejos: es idempotente y extrae el FIFO a
    `consumeSaldoFifo`.
- **Dónde:** `ejb/rhh/serviceImpl/SolicitudVacacionesServiceImpl`, `ejb/rhh/util/PeriodoModificableNomina`.
- **Propiedad:** ninguna.
- **Scripts:** de medición, `rhh/sql/e2-32` y `e2-33`.
- **Estado:** Producción.

### Contratos

**#23 de RRHH (VCN #23): las banderas del contrato nacen en «S» en el alta** (`2c16af10`)
- **Defecto:** el aporte al IESS (`CNTEAPRT`), el derecho al décimo cuarto (`CNTEDCMS`) y la retención en la fuente
  (`CNTERTFN`) nacían nulos desde la ficha. La nómina trataba el nulo como «N» sin avisar: no aportaba, no pagaba el
  décimo y no retenía.
- **Corrección:** solo en el alta, si llegan en blanco se graban en «S». La actualización no cambia. Es el hunk VCN #23
  portado de `e9bec911`; el resto de ese commit no se portó.
- **Dónde:** `ejb/rhh/serviceImpl/ContratoEmpleadoServiceImpl.saveSingle`. Diseño en `rhh/RRHH-23-BANDERAS-ALTA-CONTRATO.md`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e2-119-contratos-vigentes-banderas-nulas.md`, un conteo de solo lectura sin correr.
- **Estado:** EAR final.

**9ead911b: crear un contrato reventaba con ORA-02290**
- **Defecto:** `CNTEESTD` y `CNTEFCHR` son NOT NULL mediante CHECK con nombre de sistema, que da ORA-02290 y no
  ORA-01400. El servidor no sellaba ni el estado ni la fecha de registro.
- **Corrección:**
  - en el alta: estado ACTIVO y la fecha de hoy;
  - en la actualización: se conservan los del contrato previo, para que el `merge` no los pise;
  - mensaje claro si faltan campos obligatorios.
- **Dónde:** `ContratoEmpleadoServiceImpl.saveSingle`. Ver `rhh/REFERENCIA-CHECKS-RHH.md`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

### Exclusión y reincorporación

**ef59cb5c: recalcular respeta la nómina EXCLUIDA**
- **Defecto:** `calculaContrato` reutilizaba la NMNA excluida y la ponía en CALCULADA, así que la exclusión duraba
  hasta el siguiente cálculo.
- **Corrección:**
  - `calcularPeriodo` salta la NMNA excluida, que no cuenta en `procesados`;
  - `recalcularEmpleado` la rechaza antes de borrar las provisiones;
  - `simular` avisa.
- **Dónde:** `ProcesoNominaServiceImpl`. Diseño en `rhh/RRHH-EXCLUIDA-SE-RESPETA-AL-RECALCULAR.md`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** EAR final.

**7e1788d6: «Reincorporar» al período**
- **Defecto:** al cerrar el camino implícito, un excluido ya no tenía forma de volver al período.
- **Corrección:** `POST /rest/prdn/reincorporarEmpleado` valida, antes de tocar nada:
  - el usuario y el motivo;
  - que el período sea calculable;
  - que la NMNA esté EXCLUIDA;
  - que haya contrato vigente.
  Después recalcula con `calculaContrato`, agrega a la observación «Reincorporado por… : motivo», truncada a 500
  bytes UTF-8 con prioridad del último texto, y actualiza la cabecera desde el detalle.
- **Dónde:** `ProcesoNominaServiceImpl.reincorporarEmpleado`, `ws/rest/rhh/PeriodoNominaRest`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** EAR final.

### Liquidaciones y finiquitos

**54c8cdfd: el finiquito descarga la provisión actuarial en vez de duplicar el gasto**
- **Defecto:** el desahucio y la jubilación patronal iban a las líneas de gasto 60/62, mientras la provisión mensual se
  acumulaba en 44/45 y nada la consumía. El gasto se reconocía dos veces y el pasivo crecía sin techo.
- **Corrección:** se descarga hasta el saldo de PVNM del empleado y el exceso va a gasto. Las dos partes pasan por
  `RedondeoNomina`, y la segunda sale por diferencia. Con saldo cero, el comportamiento es el anterior.
- **Dónde:** `ContabilizacionNominaServiceImpl.contabilizarLiquidacion` y `descargaProvisionActuarial`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**Decimos A (`8e173fd0`): el finiquito paga los décimos y las vacaciones acumulados completos**
- **Defecto:** el finiquito pagaba solo la fracción del último mes de los décimos acumulados.
- **Corrección:**
  - décimo tercero = (Σ del acumulado tipo 3 desde diciembre + la remuneración pendiente) / 12;
  - décimo cuarto = SBU × (días tipo 10 + la fila de apertura tipo 4 + los días del mes) / 360;
  - vacaciones en tres tramos: el saldo, los meses no acreditados y el mes en curso.
- **Dónde:** `ejb/rhh/serviceImpl/LiquidacionHaberesServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**87c4ffd4 / 048d97b3: liquidaciones de ex colaboradores de la administración anterior**
- **Defecto:** no había forma de pagar los finiquitos pendientes de la administración anterior.
- **Corrección:**
  - las tablas `RHH.LQEX`/`DLEX`, con los totales calculados en el servidor;
  - 17 conceptos, cada uno con su casilla del RDEP y su cuenta (`DLEXPLNN`), obligatoria para enviar a tesorería;
  - el envío a tesorería es un pago sin desglose;
  - al sincronizarse CONFIRMADO, RRHH genera su asiento contra el banco del que pagó tesorería, cada liquidación en su
    propia transacción;
  - el acta `RPRT_ACTA_FNQT_EXCL`.
- **Dónde:** `ejb/rhh/serviceImpl/LiquidacionExternaServiceImpl`, `ws/rest/rhh/LiquidacionExternaRest` (`/lqex`).
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e3-05-ddl-liquidacion-excolaboradores.sql` y
  `rhh/sql/e3-10-liquidacion-excolaboradores-cuenta-por-concepto.sql`.
- **Estado:** Producción.

**H05 (1)(2) · D-202: cuenta sugerida por plantilla para los finiquitos de ex trabajadores** (`993c6bc9`)
- **Defecto:** el FE sugería cuentas escritas como número en el código, y eran justo las provisiones del personal
  **activo**. Con una sola sugerencia, la asignaba sola. Es el origen del caso D-202.
- **Corrección:**
  - la línea de plantilla nueva `RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR = 46`, para la 2.5.02;
  - `GET /rest/lqex/cuentasSugeridas/{idEmpresa}` sugiere por plantilla: conceptos 2, 3 y 4 a la línea 46; desahucio
    y despido a 60 y 61;
  - nunca sugiere las provisiones activas (40-42), y sin la línea devuelve vacío con aviso.
- **Dónde:** `LiquidacionExternaServiceImpl`, `LiquidacionExternaRest`, `rubros/RhhLineaAsiento`.
- **Propiedad:** ninguna. El rechazo del punto (3) va detrás de `saa.rhh.liquidacionExternaContraProvisionTraida` y
  **no está programado**.
- **Scripts:** `rhh/sql/e2-121-linea-provision-administracion-anterior.md`, sin correr, con controles y reverso.
- **Estado:** EAR final.

**U-4 (`80ca0ca8`): la lista de liquidaciones externas ya no genera asientos**
- **Defecto:** un GET de listado sincronizaba los pagos y generaba asientos como efecto lateral.
- **Corrección:** sincronizar es un POST explícito.
- **Dónde:** `LiquidacionExternaServiceImpl`, `LiquidacionExternaRest`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

### Contabilización y pago

**U-4 / U-5 (`80ca0ca8`, `0f7d7835`): usuario obligatorio, y no se paga ni se cierra sin los asientos del rol y de las provisiones**
- **Defecto:**
  - los procesos de rhh rellenaban el usuario con «SISTEMA»;
  - un período APROBADO, sin asiento de rol, se podía pagar y pasar a PAGADO, y después ya no se podía contabilizar;
  - se podía pagar o cerrar sin el asiento de provisiones;
  - las cuotas se confirmaban en `REQUIRES_NEW` antes que el pago.
  Ver los ítems #19-21 del inventario de atomicidad.
- **Corrección:**
  - todos los procesos de rhh validan primero el usuario: nómina, liquidaciones, órdenes, beneficios, anticipos,
    planillas IESS y novedades;
  - la orden no se emite, el pago no se confirma y el período no pasa a PAGADO sin `asientoRol`, salvo en los
    históricos;
  - no se paga ni se cierra con provisiones sin `asientoProvisiones` (`provisionesPendientes`);
  - las cuotas pasan a `REQUIRED`.
- **Dónde:** `ContabilizacionNominaServiceImpl`, `GeneracionOrdenPagoServiceImpl`, `ProcesoNominaServiceImpl`,
  `CierreCuotasDescuentoServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**bb9bccb8 / e9e9c51b / 04215778: el pago de la nómina pasa por la bandeja de tesorería, por empleado**
- **Defecto:**
  - la nómina era la única salida de dinero que no pasaba por la aprobación de tesorería;
  - el diagnóstico del gate decía «no hay pago» cuando había uno POR_APROBAR, y no distinguía un pago rechazado.
- **Corrección:**
  - un `PagoProgramado` sin desglose y sin cuenta, que nace POR_APROBAR;
  - `confirmar` exige el pago CONFIRMADO;
  - desde el 5 de octubre, un pago por cada detalle de la orden (`RHH_NOMINA_EMPLEADO`), que tesorería contabiliza;
  - RRHH sincroniza (`/rdpg/sincronizarPagos`) y reenvía el rechazado (`/drpg/reenviar`);
  - el mensaje distingue tres casos: no existe pago, fue rechazado o anulado, o sigue en trámite;
  - los históricos no pasan por la bandeja;
  - el `idUsuario` viaja en el cuerpo y no se resuelve por nombre, porque el FE puede mandar «SYSTEM».
- **Dónde:** `GeneracionOrdenPagoServiceImpl`, `ws/rest/rhh/OrdenPagoNominaRest` y `DetalleOrdenPagoNominaRest`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**d302666b · N1 / 8604e205: producto de pago de la nómina por parámetro y plantilla**
- **Defecto:** el pago por empleado dependía de la cuenta que tuviera el grupo PAGO DE NÓMINA.
- **Corrección:** el producto de pago sale del parámetro `RHH.CFNM.CFNMPRPG` (rubro 237, alternos 4 y 5). Se verifica
  que esté activo y que coincida con la cuenta de la línea 50 (sueldos por pagar) de la plantilla de pago. Ya nada se
  resuelve por cuenta.
- **Dónde:** `GeneracionOrdenPagoServiceImpl`, `model/rhh/ConfiguracionNomina`.
- **Propiedad:** ninguna.
- **Scripts:** `crd/sql/363_PARAMETROS_PRODUCTO_DEVOLUCION_DESEMBOLSO_Y_CFNMPRPG.sql`, **antes del EAR**.
- **Estado:** Producción.

**083e7994 · D-053: el redondeo de la nómina va a la línea de redondeo**
- **Defecto:** la diferencia de centavos se absorbía en sueldos por pagar, vacaciones por pagar, banco o liquidaciones,
  y se compensaba a mano cada mes.
- **Corrección:** `comprobarCuadre` manda la diferencia a la línea 90 (`RhhLineaAsiento.REDONDEO_AJUSTES`), cuenta
  4.8.99.08, al Debe o al Haber según el signo. Aplica al rol, las provisiones, el pago y la liquidación. Sin la línea,
  el asiento se detiene; nunca se escribe una cuenta en el código.
- **Dónde:** `ContabilizacionNominaServiceImpl.comprobarCuadre`.
- **Propiedad:** ninguna.
- **Scripts:** `crd/sql/C45-03-D053-lineas-redondeo-4.8.99.08.sql`, **antes del EAR**.
- **Estado:** Producción.

**a6ff87c0: el asiento de pago podía salir con un centavo de descuadre; unificación del tipo de cuenta**
- **Defecto:**
  - en los pagos de origen externo, el Debe salía del desglose y el Haber del valor del pago, y una tolerancia local
    dejaba pasar un centavo;
  - `creaLineaAsiento` no redondeaba;
  - el rubro del tipo de cuenta del empleado era ambiguo.
- **Corrección:** cada línea se redondea a centavos y se compara en centavos enteros. No se absorbe la diferencia: el
  Haber es el dinero real. En rhh, el tipo de cuenta usa el rubro 23 por código alterno, y
  `Rubros.RHH_TIPO_CUENTA_BANCARIA` (199) queda `@Deprecated`.
- **Dónde:** `ejb/cxp/serviceImpl/PagoProgramadoServiceImpl`, `model/rhh/CuentaBancariaEmpleado`, `rubros/Rubros`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e2-24-tipo-cuenta-empleado-vs-archivo-banco.sql`, de medición.
- **Estado:** Producción.

**806d9c97 / ffefbdac: archivo bancario de la nómina con el código BCE; la cuenta del empleado apunta a banco externo**
- **Defecto:**
  - el campo del código de banco llevaba el nombre del banco, y el banco destino interpreta un valor vacío como su
    propia institución;
  - la cuenta del empleado apuntaba a `TSR.BNCO`, los bancos de la empresa, en lugar del catálogo del sistema
    financiero `TSR.BEXT`.
- **Corrección:**
  - el código se resuelve en vivo: cuenta del empleado (`CBEM`) → `TSR.BEXT.BEXTTRJT`. Si no hay código, sale un error
    con el beneficiario;
  - en el formato delimitado, la longitud recorta;
  - la FK pasa a `BancoExterno`.
- **Dónde:** `GeneracionOrdenPagoServiceImpl`, `model/rhh/CuentaBancariaEmpleado`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e2-06-cuenta-empleado-apunta-a-banco-externo.sql` y `e2-11`, **antes del WAR**, más
  `rhh/sql/e3-04-formato-archivo-nomina-banco-internacional.sql`.
- **Estado:** Producción.

**f6f0826f / f4fd0561 (1) / 51c326e9: cierre, descontabilización y borrado de una orden**
- **Defecto:**
  - `cerrarPeriodo` aceptaba un período CONTABILIZADO sin pagar, y luego la orden de pago rechazaba el período
    CERRADO;
  - no había forma de deshacer una contabilización;
  - `DELETE /rdpg/{id}` borraba físicamente una orden confirmada, con asiento.
- **Corrección:**
  - el cierre exige PAGADO. Excepción: los históricos exigen CONTABILIZADO, porque no pueden llegar a PAGADO;
  - `POST /prdn/descontabilizar/{id}` exige un motivo, solo actúa desde CONTABILIZADO, sin órdenes y sin un período
    contable mayorizado; anula los dos asientos y vuelve a CALCULADO;
  - el DELETE pasa por el servicio y responde 409 si la orden está confirmada o tiene VNPG.
- **Dónde:** `ProcesoNominaServiceImpl.cerrarPeriodo`, `ContabilizacionNominaServiceImpl.descontabilizarPeriodo`,
  `OrdenPagoNominaServiceImpl.remove`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e2-28` y `e2-31`, correcciones puntuales de datos.
- **Estado:** Producción.

**42c6b96f / 916be5ef / 72b5cfba / 1190466e: valores no pagados (VNPG)**
- **Defecto:** no había forma de retener del pago de un mes un valor del rol y devolverlo después.
- **Corrección:** la tabla `RHH.VNPG` (estados REGISTRADO, RETENIDO, PAGADO, ANULADO, FINIQUITADO).
  - **Motor:** renglones INFORMATIVOS −X (rol 34) y +X (rol 35), que no entran al neto, a las bases del IESS y del IR,
    a las provisiones ni a la contabilidad. Si X es mayor que el neto, el motor rechaza.
  - **Orden de pago:** neto − X(P) + X(P−1). Exige que el rol tenga el renglón; si no, pide recalcular.
  - **Confirmación:** pasa el VNPG a PAGADO sin tocar el asiento.
  - **Finiquito:** X entra como línea propia, que se paga pero **no** es base del IESS.
  - Se puede registrar en un período ABIERTO o CALCULADO, con una advertencia. El DELETE responde 405.
- **Dónde:** `ejb/rhh/serviceImpl/ValorNoPagadoServiceImpl`, `ProcesoNominaServiceImpl`, `GeneracionOrdenPagoServiceImpl`,
  `LiquidacionHaberesServiceImpl`, `ws/rest/rhh/ValorNoPagadoRest` (`/vnpg`). Plan en `rhh/PLAN-VALORES-NO-PAGADOS.md`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/e2-26-valores-no-pagados.sql`, con el reverso corregido en `663e4286`.
- **Estado:** Producción.

**83aa4245 / d22c9c7e / b5ddf6bf / 19d19e3f / f4364be3 / b4eb234d: planillas del IESS**
- **Defecto:**
  - no había conciliación de la planilla del portal contra la de control;
  - el pago se hacía fuera del sistema;
  - la contribución CCC y el seguro de tiempo parcial se plegaban a la cuenta patronal sin estar provisionados;
  - los préstamos hipotecarios y quirografarios compartían una línea.
- **Corrección:**
  - las tablas `RHH.PLIS`/`DLIS`, cuatro por período, y `/rest/plis`;
  - la conciliación es por concepto normalizado (`DLISCNCT`, rubro 331), no por el texto. Un valor sin contraparte
    queda en `null`, no en 0;
  - `POST /plis/pagar` paga con débito automático y desglose, y `reversarPago` lo revierte;
  - el mapeo concepto → producto es 1:1, con seis productos;
  - la línea de asiento 19 es nueva, para los hipotecarios.
- **Dónde:** `ejb/rhh/serviceImpl/PlanillaIess*ServiceImpl`, `ContabilizacionNominaServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/lap1-08-planilla-iess.sql`, `lap1-09-productos-pago-iess.sql` y
  `lap1-10-linea-asiento-prestamos-hipotecarios.sql`, **antes del WAR**. La 19 aplica desde un período nuevo.
- **Estado:** Producción.

**2b152696 · C17 (b): validación temprana de mes cerrado en la nómina**
- **Defecto:** el rol, las provisiones, el pago y la descontabilización fallaban tarde en un mes contable cerrado.
- **Corrección:** `validarContableAbierto` corre al inicio de esos procesos.
- **Dónde:** `ContabilizacionNominaServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

### Carga histórica

**H06: recortes por bytes en la carga histórica** (`993c6bc9`)
- **Defecto:** los dos `recortar` de la carga histórica, de nómina y de documentos, medían en caracteres.
- **Corrección:** se mide en bytes UTF-8 (`TextoBytes`). Los nombres y los identificadores se truncan con
  `truncarBytesSinSufijo`, sin «...». Lo que cabe queda idéntico, y la guarda de idempotencia con `like` encuentra lo
  mismo.
- **Dónde:** `ejb/rhh/serviceImpl/CargaHistoricaNomina*ServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** EAR final.

**Motor D + decimos C (`8e173fd0`): modo histórico y apertura del décimo tercero**
- **Defecto:**
  - `exigeNovedadesIessReportadas` bloqueaba igual en los períodos históricos;
  - la apertura escribía el **importe** del décimo tercero en un acumulado que guarda la **base**.
- **Corrección:**
  - la validación bifurca por modo: bloquea en productivo y avisa en histórico;
  - `aplicaAcumulado` multiplica por 12 solo para `BASE_DECIMO_TERCERO`. No se debe volver a correr el script 37
    después de reaplicar la migración.
- **Dónde:** `ProcesoNominaServiceImpl`, `MigracionRhhServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/37` (ver `rhh/ESTADO-RRHH.md`).
- **Estado:** Producción.

**Períodos históricos fuera del circuito de pago** (`bb9bccb8`, `f6f0826f`, `9ae1307a`)
- **Defecto:** los períodos históricos (`PRDNMODO=1`) no producen un pago real.
  - Si pasaran por la bandeja de tesorería, esperarían una aprobación que no tiene sentido.
  - Nunca llegan a PAGADO, así que exigirles PAGADO para cerrar los dejaría sin cierre para siempre.
  - Sus provisiones no tienen asiento.
- **Corrección:**
  - los históricos no pasan por la bandeja;
  - para cerrarlos se exige CONTABILIZADO;
  - las sumas de PVNM con efecto contable filtran `modo = PRODUCTIVO_CONTABILIZA`.
- **Dónde:** `GeneracionOrdenPagoServiceImpl`, `ProcesoNominaServiceImpl`, `ProvisionNominaDaoServiceImpl`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

### Otros

**ef157182: `allocationSize = 1` en `OrdenBeneficioSocial`**
- **Defecto:** el `@SequenceGenerator` no declaraba `allocationSize`. El valor por defecto de JPA es 50 y la secuencia
  es INCREMENT BY 1, y Hibernate 6.6 se negó a construir la SessionFactory: no arrancaba la aplicación entera.
- **Corrección:** `allocationSize = 1`. Se descartó `ALTER SEQUENCE INCREMENT BY 50`.
- **Dónde:** `model/rhh/OrdenBeneficioSocial`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**6e646eaf / 9751d151 (S2): anticipos a trabajadores, transferibles; anular el anticipo anula su pago**
- **Defecto:**
  - la aprobación de pagos rechazaba los anticipos y la caja chica por su **origen**, sin mirar si tenían cuenta;
  - el anticipo no leía la cuenta del empleado;
  - anular un anticipo APROBADO dejaba vivo su pago.
- **Corrección:**
  - la aprobación mira el dato real: cuenta del titular o beneficiario ocasional completo;
  - el anticipo toma la cuenta activa del empleado: si tiene una sola, esa; si tiene varias, la principal; si tiene
    varias y ninguna principal, no elige;
  - anular el anticipo anula el pago en los estados 0/1 y rechaza en 2.
- **Dónde:** `ejb/rhh/serviceImpl/AnticipoEmpleadoServiceImpl`, `ejb/cxp/serviceImpl/PagoProgramadoServiceImpl.aprobar`.
- **Propiedad:** ninguna.
- **Scripts:** ninguno.
- **Estado:** Producción.

**c4e79c0e / ec16493c / 75054a89: devolución de un anticipo**
- **Defecto:** no había forma de registrar la devolución de un anticipo, y el primer diseño guardaba las cuotas tocadas
  como una lista CSV.
- **Corrección:**
  - la devolución contabiliza con el ingreso de tesorería;
  - cancela las cuotas próximas hasta cubrir el monto; la que sobra baja de valor y sigue PENDIENTE;
  - avisa si el período de una cuota ya está calculado;
  - la anulación no pisa una cuota que la nómina ya descontó;
  - el rastro queda en la tabla de detalle `RHH.DVCT`.
- **Dónde:** `ejb/rhh/serviceImpl/DevolucionAnticipoServiceImpl`, `model/rhh/DevolucionAnticipo*`.
- **Propiedad:** ninguna.
- **Scripts:** `rhh/sql/lap1-11-devolucion-anticipo.sql` y `omen1-02-producto-cobro-devolucion-anticipo.sql`.
- **Estado:** Producción.

### Defectos conocidos aún abiertos (rhh)

Salen de la lista del motor de `rhh/ESTADO-RRHH.md` (en `main`) y de los documentos de diseño. Los números de la lista
son estables.

- **#2:** la proyección anual del IR de quien entra a mitad de mes no descuenta que el primer mes es parcial. Hoy no
  cambia resultados. En `ear/siguiente`, `RetencionRentaServiceImpl` sigue con `mesesRestantes = 12 − mesInicio + 1`.
  Se corrige solo en `main` (lote 11 de VCN, #3c).
- **#3:** falta el patronal del finiquito: el rol 32 y su rama en `calculaFiniquito`.
- **#4:** `RhhTipoDescuentoRecurrente` 6 y 7 no tienen rol equivalente, así que `rolDelDescuento` lanza ante un
  descuento de seguro privado o de «otros».
- **#6:** `reabrirPeriodo` no avisa cuando hay un mes posterior ya calculado, cuyos acumulados quedan viejos sin aviso.
  Verificado en el código: no avisa.
- **#7:** `cancelaDescuentos` escribe `fechaFin = LocalDate.now()` en lugar de la fecha de salida
  (`LiquidacionHaberesServiceImpl` ~l.957). Verificado.
- **#11:** `ContratoEmpleado` no tiene historia de vigencias, así que una jornada parcial se modela partiendo el
  sueldo. Bloquea una planilla del IESS correcta para tiempo parcial.
- **#14:** al recalcular un mes pasado, el motor lee el sueldo de **hoy** (`CNTESLRB`) en `calculaSueldoPeriodo`, sin
  ningún aviso. Verificado: sigue leyendo `contrato.getSalarioBase()`.
- **#19:** `/rest/lqdc/calcular` y `/simular` reciben solo `idContrato`, así que el servidor no puede validar que el
  contrato sea del colaborador elegido en pantalla. Verificado.
- **#20:** `generarAvisoSalida` no es idempotente: un doble clic en `ejecutarSalida` crea dos novedades IESS.
  Verificado: no busca una existente.
- **#21:** `LQDCESTD` colapsa en el estado 3 tres hitos: aprobada, salida ejecutada y contabilizada. Los estados 4
  (REGISTRADA_EN_SUT), 5 y 6 están declarados y nadie los escribe.
- **Atomicidad #22** (`cnt/INVENTARIO-ATOMICIDAD-ASIENTOS.md`): `ejecutarSalida` cierra el contrato, pasa al empleado a
  CESANTE, caduca saldos y cancela descuentos **sin exigir el asiento de la liquidación**. Verificado: solo exige
  APROBADA.
- **Reverso real de una orden de pago de nómina confirmada,** con su asiento, el período y los VNPG: no existe. Solo
  hay una guarda mínima de borrado (`51c326e9`). Los estados ANULADA y RECHAZADA_PARCIAL del rubro 208 no los asigna
  nadie.
- **El saldo de `RHH.PVNM` no lo consume nadie,** para ningún beneficio. Los asientos de baja están bien, pero el saldo
  sigue creciendo (`ce82f34d`).
- **Numeración de la orden de beneficio por COUNT+1:** si se anula una orden y se genera otra el mismo año, el número
  visible se repite. No hay unicidad forzada (`445c682e`).
- **H05 (3):** el reparto de los conceptos 2 a 6 entre «anterior al SAA» (línea 46) y «SAA» (líneas 40/41/42/43/45),
  con corte en `saa.rhh.fechaArranqueSaa` (2025-06-01), y el rechazo detrás de
  `saa.rhh.liquidacionExternaContraProvisionTraida`.
  - Está **decidido** (opción B, el operador digita las dos partes) **y no programado**.
  - Las líneas 43/45 de la plantilla de liquidación dependen del `e2-122` (solo lectura) y de la semilla `e2-123`.
- **Robustez de `generaVariacionIess`:** las lecturas internas con `getSingleResult` pueden marcar la transacción como
  rollback-only.
  - Está decidido cambiarlas a `getResultList`, sin pasar a `REQUIRES_NEW`.
  - No está programado. Rama propuesta: `omen2-robustez`.
- **VCN #16:** el aviso de entrada al IESS nunca se genera, porque `generarAvisoEntrada` no tiene llamador. Se corrige
  solo en `main`.

### Solo en main, sin validar (rhh)

- **Lote 11 de VCN** (`c6f03612`):
  - **#3, renta:**
    - la retención se proyecta en el mes del rol si la vigente es de otro mes;
    - grabar gastos personales o cargas familiares reproyecta (`RetencionRentaService.reproyectar`);
    - los meses futuros se limitan al contrato (`factorMes`, prorrateo en base 30).
  - **#4, finiquito:** la remuneración pendiente cuenta desde el fin del último período con nómina vigente, los
    décimos proporcionales suman la nómina del mes de salida y `ejecutarSalida` excluye al colaborador de los períodos
    posteriores a la salida.
  - **#5:** `generarFondosReserva` respeta las filas pagadas o en orden.
  - **#13:** los generadores informan las filas obsoletas sin borrarlas.
  - **Scripts:** `rhh/sql/omen1-06-medicion-lote11-vcn-rrhh.sql` y `rhh/sql/omen1-07-retira-beneficios-obsoletos-vcn13.sql`.
    El despliegue de prod-1127 dice expresamente que este último no va.
- **Lote 14 de VCN** (`e9bec911`), parte rhh. El #23 ya se portó al EAR final (`2c16af10`); el resto no:
  - **#14:** `GeneracionOrdenPagoServiceImpl` hace `em.refresh` de los detalles después de `sincronizaUnDetalle`
    (`REQUIRES_NEW`), antes de reclasificar la orden;
  - **#15:** las vacaciones RECHAZADAS tampoco se aprueban ni se rechazan de nuevo;
  - **#16:** el aviso de entrada al IESS se genera en el alta del contrato, y si falla solo deja traza;
  - **#22:** importar marcaciones con 0 líneas válidas ya no deja una carga vacía con su hash;
  - **#25:** 8 reportes de rhh sin `fontName="Tahoma"`, recompilados.

### Reglas de diseño aprendidas (rhh)

1. **La cabecera se calcula desde el detalle guardado, no en memoria** (#20 ítem 9). Excluye EXCLUIDA y ANULADA, y se
   actualiza en todo camino que recalcule: período, empleado y reincorporación (`5667e835`, `381b216d`).
2. **Una novedad sin contrato vigente es una fila que el motor nunca lee** (#20 ítem 18). La validación usa el mismo
   selector que el motor.
3. **Una provisión sin concepto es una provisión sin cuenta contable** (#20 ítem 17). Se rechaza en el momento,
   también al simular, porque el daño aparece meses después y lejos de su causa.
4. **Un valor tragado sin protestar es la familia más cara** (#16, #17, #18): un rango de fechas absurdo, un concepto
   nulo, una novedad de nadie, una bandera nula tratada como «N» (#23 de RRHH). La guarda importa tanto como el
   arreglo.
5. **Trampa rollback-only: ninguna `IncomeException` cruza un EJB** dentro de un proceso que se quiere tolerante (#20
   ítems 17 y 23, N-10).
   - Las llamadas internas van por la misma instancia.
   - Las lecturas auxiliares van en `REQUIRES_NEW` o con `getResultList`.
   - `generaVariacionIess` no pasa a `REQUIRES_NEW`, porque dejaría variaciones huérfanas.
6. **Un `REQUIRES_NEW` que confirma antes que el proceso principal rompe la atomicidad** (U-5, cuotas). Lo que debe
   revertirse junto va en `REQUIRED`.
7. **El lado Debe o Haber de una línea no se hereda de una plantilla pensada para la dirección contraria**
   (`b4a66e8a`, `ce82f34d`). Se impone el lado, porque el nombre de la variable no manda.
8. **Topar contra una tabla que no ve los saldos migrados manda pasivo real a gasto sin aviso** (`db91ceb6`). Primero
   se mide qué ve la tabla. El tope por empleado va en modo aviso hasta comparar contra el mayor (N-10).
9. **Un pozo común esconde cuentas deudoras por empleado** (D-202, N-10). El tope correcto es por individuo, no
   agregado.
10. **Dos catálogos con números parecidos se cruzan** (`9ae1307a`: `RhhTipoBeneficioSocial` contra
    `RhhTipoProvision`). Se traducen de forma explícita y fallan de forma visible.
11. **Una pared sin puerta: una guarda que exige un estado al que nada conduce** (`663e4286`, `f4fd0561`, `f6f0826f`):
    ABIERTO estricto, PAGADO para los históricos, PAGADA sin reverso. Antes de exigir un estado, se busca quién lo
    asigna.
12. **Un informativo no entra al neto por construcción** (décimo pagado, VNPG). Reusar un concepto INGRESO duplica el
    pago, y un valor retenido no se vuelve base del IESS en el finiquito (`1190466e`).
13. **El maestro de hoy no decide sobre un período pasado** (Motor C, #14). Se usa la fecha de terminación, no el
    estado actual. El sueldo de hoy en un recálculo sigue abierto.
14. **El PUT genérico no debe aprobar ni cambiar estados** (`f4fd0561` en vacaciones, #23 en novedades). La aprobación
    es una operación propia que escribe juntos el autor, la fecha y la marca.
15. **El servidor sella el estado y la auditoría, y en la edición los relee** (`9ead911b`). Un CHECK con nombre de
    sistema da ORA-02290, no ORA-01400.
16. **`allocationSize` coincide con el INCREMENT de la secuencia** (`ef157182`). Si no, Hibernate 6.6 no arranca la
    unidad de persistencia entera.
17. **JPQL estricto: nada de `nvl`, `decode` ni `sysdate`** (`f1347d53`). Un código que solo se compiló no se ejecutó:
    el error estaba en la primera consulta del primer clic.
18. **Las cuentas siempre van por plantilla, nunca como número en el código** (D-053 `083e7994`, H05 `993c6bc9`, N1
    `d302666b`). Sin la línea, el proceso se detiene con mensaje.
19. **Todo texto a un `VARCHAR2` se trunca por bytes UTF-8** (H06, la observación de reincorporación).
20. **Los períodos históricos son un caso estructural** (`f6f0826f`, `bb9bccb8`, Motor D). Sin excepción explícita
    quedan sin salida, y sus provisiones no tienen asiento.
21. **No acoplar la regla de negocio de un módulo al DAO de otro** (`e42181e5`, `5537d617`). La noción de «pago vivo»
    de RRHH no es la de «pago vigente» de cxp, aunque hoy coincidan.
22. **Un mensaje que nombra solo la mitad del camino hace inencontrable la función nueva** (`cf53cff3`, `e9e9c51b`). El
    mensaje dice qué hacer, y si reintentar o esperar.
23. **Un script que toma PK de otro rango desplaza a todos los siguientes** (`663e4286`). En `SCP.PDTR` no hay
    secuencia: se usan PK explícitas, medidas, y reversos verificados.
