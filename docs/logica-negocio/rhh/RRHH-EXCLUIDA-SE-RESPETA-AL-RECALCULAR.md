# RRHH: recalcular respeta la nómina EXCLUIDA

**Equipo 2 (`omen-saa-2`), 2026-11-29.** Decisión del usuario, transmitida por `omen-saa-1-arb`: «Respecto a la exclusion,
sí corrigela en este ear». Rama BE `omen2-rrhh-excluida`, base `origin/ear/siguiente` 13a948c9. Va en el EAR final.

## 1. El defecto (medido en el #20)
`excluirEmpleado` (`ProcesoNominaServiceImpl` ~l.835-858) hace cuatro cosas:
- deja la NMNA en `EXCLUIDA` (6), con los totales en 0 y la observación «Excluido por …»;
- borra sus renglones generados;
- borra sus provisiones.

Pero `calculaContrato` reusa esa NMNA (`selectByPeriodoYEmpleado`, ~l.909), le pone `CALCULADA` sin mirar el estado
anterior y la recalcula entera. La exclusión dura hasta el siguiente cálculo.

## 2. Los tres caminos a `calculaContrato`

| Camino | Línea | Qué hace | Cambio |
|---|---|---|---|
| `calcularPeriodo` | ~l.383 | Recorre `selectActivosEnPeriodo` | Si el contrato ya tiene una NMNA del período en `EXCLUIDA`, **se salta**. No pasa por `calculaContrato` ni por `generaVariacionIess`, y no cuenta en `procesados` ni en `conError`. La NMNA queda intacta: estado, totales en 0 y observación |
| `recalcularEmpleado` | ~l.524 | Recalcula un empleado. Lo llama el botón «Recalcular este colaborador» del dash, **que hoy está habilitado en la fila excluida** | Si la NMNA está en `EXCLUIDA`, sale `IncomeException`: «El colaborador está excluido de este período y no se recalcula.» La validación va **antes** de borrar sus provisiones (~l.521): no se borra nada |
| `simular` | ~l.551 | `persistir=false`, no escribe | No deshace nada, así que no rompe la exclusión. Si la NMNA del período está en `EXCLUIDA` y `ResultadoCalculoNomina` tiene un campo de avisos u observación, se agrega «El colaborador está excluido de este período: el cálculo del período no lo incluirá». Si no lo tiene, queda como está y se reporta. **No se agrega un campo** |

- **Cómo se sabe si está excluido:** `nominaDaoService.selectByPeriodoYEmpleado(idPeriodo, idEmpleado)` y su estado.
  Es el mismo DAO que ya usa `calculaContrato`; no lanza por «sin fila», porque devuelve null.
- **Aviso de conteo del ítem 9:** el excluido no cuenta en `procesados`, y `sumasByPeriodo` ya filtra `EXCLUIDA`. Así
  el aviso da lo mismo que hoy y no salta por un excluido.
- **Las provisiones:** `calcularPeriodo` borra al inicio todas las provisiones del período (~l.369). Un excluido no
  tiene ninguna, porque `excluirEmpleado` las borró, así que no hay nada que preservar. Hay que **verificarlo**.
- **Sin propiedad:** solo preserva una exclusión que alguien ya decidió.

## 3. Reincorporar: no existe, queda pendiente
No hay una operación para deshacer la exclusión: no aparece `reincorporar` ni `incluirEmpleado` ni nada parecido, en
el BE ni en el FE. El único camino era el implícito de recalcular, que este cambio cierra a propósito. **Después de
este cambio, un excluido no tiene forma de volver al período.** No se inventa: lo consulta el integrador con el
usuario.

Mientras tanto, el botón «Recalcular» de la fila excluida responde con el mensaje del servidor. Que el FE lo
deshabilite en esa fila, como ya hace con «Excluir», es un cambio de una línea en `nominas-periodo.component.html`
(~l.85). Queda como opción, no va en esta rama.

## 4. Pruebas
Van en `Rrhh20Pruebas` o en una suite nueva, sin framework:
- `calcularPeriodo` con un contrato cuya NMNA está en `EXCLUIDA`: no se recalcula, sigue excluido con totales en 0 y
  su observación, no cuenta en `procesados` y no hay aviso;
- un período sin excluidos da lo mismo que hoy;
- `recalcularEmpleado` de un excluido da `IncomeException` y no borra nada;
- `simular` de un excluido, según lo que se haya encontrado.

Verificación: `mvn -o -q compile`, y en verde `rrhh20`, `rrhh23`, `n10`, `n7` y `fix1130`.
