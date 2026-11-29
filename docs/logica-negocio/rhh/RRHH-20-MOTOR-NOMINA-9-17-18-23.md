# RRHH #20: cuatro defectos abiertos del motor de nómina (9, 17, 18 y 23)

**Equipo 2 (`omen-saa-2`), 2026-11-29.** Pedido de `omen-saa-1-arb` por decisión del usuario: «#20 corrige todos los
puntos de una vez con el equipo 2». Va en el EAR final.

- **Ramas:**
  - BE `omen2-rrhh-20`, base `origin/ear/siguiente` 539b6112.
  - FE `omen2-rrhh-20-fe`, base saaFE `origin/main`.
- **Fuente de los defectos:** la tabla de `docs/logica-negocio/rhh/ESTADO-RRHH.md` (en `origin/main`), ítems 9, 17, 18 y 23.
- **Contrato para el FE:** `saaFE/docs/rrh/API-APROBACION-NOVEDADES-NOMINA.md`.
- **Script:** `docs/logica-negocio/seguridad/sql/e2-120-permiso-aprobar-novedad.md`.

## Decisión sobre propiedades

| Ítem | Propiedad | Por qué |
|---|---|---|
| 9 | no | Con la cabecera igual al detalle, una nómina correcta da los mismos totales. Solo cambia cuando hoy divergen, que es el defecto |
| 17 | no | Solo rechaza un dato inválido: una provisión sin concepto, que deja la cuenta contable nula |
| 18 | no | Solo rechaza un dato inválido: una novedad que el motor nunca va a leer |
| 23 (a) | no | `aprobar` es una operación nueva; nadie la llama hasta que llegue el FE |
| 23 (b) y (c) | **`saa.rhh.aprobacionNovedadSeparada`**, apagada por defecto | Cambian el flujo de hoy. Apagada, todo queda como hoy salvo el (a) |

Se lee con `System.getProperty("saa.rhh.aprobacionNovedadSeparada", "false")`, igual que `CandadoCierreContableService.activo()`.

## 9 — La cabecera del período sale del detalle guardado
**Hoy.** `calcularPeriodo` (`ProcesoNominaServiceImpl` ~l.341-417) acumula los totales en memoria sobre los contratos
de esta corrida. Una `NMNA` de una corrida anterior de un contrato que ya no está activo sigue en el detalle, pero ya
no suma en la cabecera.

**Cambio.** Después del bucle, con `em.flush()`, la cabecera se calcula desde `RHH.NMNA` del período:
- `totalIngresos`, `totalDescuentos`, `totalNeto` y `totalPatronal` salen de `SUM` de los mismos campos de la entidad
  `Nomina` que hoy se suman: `totalIngresos`, `totalDescuentos`, `netoPagar` y `totalPatronal`. Lo calcula un método
  nuevo en `NominaDaoService`, con JavaDoc.
- `numeroEmpleados` es `COUNT` de las `NMNA` del período.
- Las mismas cifras van al `ResultadoCalculoPeriodo`. `empleadosProcesados` y `empleadosConError` siguen siendo los
  contadores de la corrida.
- Si el conteo de `NMNA` es distinto de `procesados`, se agrega a `errores` un `"Aviso: …"` que da los dos números.
  Así una fila huérfana o un contrato que falló a medias se ven, y no se pierden sin ruido.
- **Medir antes de programar:**
  - Qué deja en `NMNA` un contrato que falla dentro de `calculaContrato`. La cabecera se graba antes de los renglones.
  - Si `RedondeoNomina.suma` y el `SUM` de Oracle dan lo mismo sobre `NUMBER(18,2)`.

  Si encuentras algo que cambie este diseño, avísame antes de seguir.
- **Prueba:** cabecera = Σ detalle, incluido el caso de un contrato que deja de estar activo entre dos cálculos (su
  `NMNA` vieja sigue y la cabecera la suma), y el aviso de conteo distinto.

## 17 — Una provisión sin concepto se rechaza
**Hoy.** `generaProvision` (~l.1842) graba `PVNM.CPNMCDGO` nulo cuando `conceptoPorRol(...)` no encuentra el concepto.

**Cambio.**
- En `generaProvision`, si `valor` es distinto de 0 y `concepto == null`, se lanza `IncomeException`. Pasa **con
  `persistir` o sin él**, así también la simulación muestra el problema.
- El mensaje dice el tipo de provisión y qué falta, en lenguaje de usuario. Por ejemplo: «No hay un concepto de nómina
  activo con el rol de provisión de décimo tercero: la provisión quedaría sin cuenta contable. Configure el concepto y
  vuelva a calcular». Para nombrar el rol, se pasa `RhhRolConceptoMotor` desde las llamadas o se traduce `tipoProvision`.
- **Con valor 0 no cambia nada:** una empresa sin ese concepto y sin nadie con derecho no se bloquea.
- **El aislamiento por contrato sigue como hoy.** La excepción la atrapa el `try` del bucle de `calcularPeriodo`, y el
  contrato queda en `conError` con el mensaje. ⚠ **Verificar** que `calculaContrato` y `generaProvision` se llaman como
  métodos de la misma instancia, no por el proxy del EJB, así no marcan la transacción como rollback-only. Si alguna
  llamada cruza un EJB, avísame.
- **Prueba:** concepto nulo con valor > 0 da la excepción con el mensaje; concepto nulo con valor 0 no la da; con concepto, se graba igual que hoy.

## 18 — Una novedad necesita contrato vigente en el período
**Cambio.**
- En `NovedadNominaServiceImpl.saveSingle` y en `save(List)`, se valida antes de grabar. Corre en el **alta**, y en la
  actualización **solo si cambió el empleado o el período**, para no bloquear la edición o la anulación de una fila
  vieja.
- La validación pide que el empleado tenga contrato en
  `contratoEmpleadoDaoService.selectActivosEnPeriodo(idEmpresa, fechaInicio, fechaFin)` del período. Es **el mismo
  selector que usa el motor**: la novedad vale si y solo si el motor la va a leer.
- Si no lo tiene: `IncomeException` con el mensaje «El empleado no tiene contrato vigente en el período <nombre o
  fechas>: la novedad no entraría en la nómina».
- Las novedades que crean los servicios internos (`SolicitudVacacionesServiceImpl` y `OrdenBeneficioSocialServiceImpl`,
  por el DAO) **no pasan por aquí** y no cambian.
- **Prueba:** sin contrato se rechaza; con contrato se graba; actualizar una fila vieja sin cambiar empleado ni período
  no valida.

## 23 — Aprobar deja autor y momento, y es un permiso aparte de capturar
**(a) La operación `aprobar`.** Va siempre, sin propiedad.
- `NovedadNominaService.aprobar(List<Long> ids, String usuario)` devuelve cuántas aprobó.
  `@TransactionAttribute(REQUIRED)`, **todo o nada**.
- El usuario se valida con `usuarioValidacionService.validar`.
- Por cada id:
  - si no existe, `IncomeException` y no se aprueba ninguna;
  - si está anulada (estado distinto de activo), se rechaza;
  - si su período ya no admite cambios, se rechaza. Se usa el mismo criterio que `exigeEstadoCalculable`; léelo y
    reúsalo, no inventes otro;
  - si ya estaba aprobada, **no se toca**: conserva su autor y su fecha originales y no cuenta;
  - si no, se escriben juntos `NVNMAPRB='S'`, `NVNMUSAP=usuario` y `NVNMFCAP=LocalDate.now()`.
- Graba por el DAO, así la guarda del (b) no la bloquea.
- REST: `POST /rest/nvnm/aprobar?usuario=<nombre>`, con un cuerpo `List<Long>`. Sigue el precedente de
  `HoraExtraRest.aprobar`.

  | Respuesta | Cuándo |
  |---|---|
  | 200 | La cantidad aprobada |
  | 400 | Lista vacía o usuario inválido (`UsuarioInvalidoException`) |
  | 403 | Sin permiso, por el (c) |
  | 404 | Un id que no existe |
  | 500 | Cualquier otro error |

  Los textos van en el contrato del FE.

**(b) `saveSingle` no aprueba por la puerta de atrás.** Solo con la propiedad encendida.
- **Alta:** `aprobada='N'`, y `usuarioAprueba` y `fechaAprobacion` en nulo, venga lo que venga.
- **Actualización:** los tres campos se copian de la fila guardada, no del cuerpo. Si la fila estaba aprobada y cambia
  el empleado, el concepto, el período, la cantidad o el valor, vuelve a pendiente: `'N'` y los dos campos en nulo. Si
  no, editar después de aprobar reabre el hueco.
- Lo mismo en `save(List)`.
- **Con la propiedad apagada,** `saveSingle` queda exactamente como hoy.

**(c) Permiso de aprobación.** Se reúsa el árbol de seguridades que ya existe; no se inventa nada.
- El árbol es `SCP.PJRQ`, `PGSPCDGO = 11`, con el SP `scp.pc_crct_espc.pr_vrfc_prms_susr` que ya llama
  `UsuarioDaoService.verificaPermiso`. El interruptor es el rubro `MANEJA_PERMISOS` (7), detalle 1. En el FE está
  `PermisosService` con `shared/model/permisos.ts`.
- **Nodo nuevo:** 1572 `APROBAR NOVEDAD`, nivel 5, hijo de **1534** `RRH_NOVEDADES_DEL_PERIODO`. Lo crea el `e2-120`.
- **En el BE,** con la propiedad encendida, `aprobar` verifica el permiso **en el servidor**. Hoy ningún servicio lo
  hace: solo lo hace el FE, que se puede saltear.
  1. Se lee el interruptor como lo lee el FE: `valorAlfanumerico`, y si viene vacío `descripcion`, igual a `"1"`, con
     `detalleRubroDaoService`.
  2. Apagado, o ilegible, no se valida. Es el mismo criterio del FE: un rubro ilegible no deja afuera a toda la empresa.
  3. Encendido, `usuarioDaoService.verificaPermiso(idEmpresa, idUsuario, idPermiso)` tiene que dar `"OK"`.
     - `idEmpresa` sale del período de la novedad.
     - `idUsuario` sale de `selectByNombre(usuario)`.
     - `idPermiso` sale de la propiedad `saa.rhh.permisoAprobarNovedad`, por defecto **1572**. La numeración del árbol
       en producción puede ser otra: el 9-nov el `lap1-15` no estaba aplicado allí, ver el control 2 del `e2-120`.
  4. Si el SP no da `"OK"`, sale `IncomeException` y la respuesta es 403, con su texto.
- **En el FE:** la acción «Aprobar» (selección y botón) se muestra solo si `PermisosService.verificar(
  Permisos.RRH_APROBAR_NOVEDAD)` lo permite. La captura no ofrece aprobar.

**Pruebas del 23**, sin framework:
- `aprobar` escribe los tres campos juntos;
- no toca una que ya estaba aprobada;
- con un id inexistente no aprueba ninguna;
- rechaza una anulada;
- propiedad encendida: un alta con `'S'` queda `'N'`;
- propiedad encendida: una actualización no cambia los tres campos;
- propiedad encendida: un cambio de valor en una aprobada la devuelve a pendiente;
- propiedad apagada: `saveSingle` queda como hoy;
- permiso: interruptor apagado no valida; encendido con «OK» aprueba; con otro texto, `IncomeException`.

## Verificación
- Suite nueva `tools/pruebas/correr-pruebas-rrhh20.sh`.
- `mvn -o -q compile`.
- En verde: `rrhh20`, `rrhh23` (en su rama), `n10`, `n7` y `fix1130`.
- FE: `npx ng build --configuration development`.

## Al cerrar
El árbitro marca 9, 17, 18 y 23 como cerrados en `ESTADO-RRHH.md`, en `main`, porque es un doc. Lista de propiedades
para el pase:
- `saa.rhh.aprobacionNovedadSeparada=false`;
- `saa.rhh.permisoAprobarNovedad`, sin poner, que es 1572.

Para encenderla hace falta haber corrido el `e2-120` y desplegado el FE.
