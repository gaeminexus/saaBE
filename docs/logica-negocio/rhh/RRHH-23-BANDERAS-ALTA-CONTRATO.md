# RRHH #23: las banderas del contrato nacen en «S» en el alta

**Equipo 2 (`omen-saa-2`), 2026-11-29.** Pedido de `omen-saa-1-arb`. **Decisión del usuario sobre `retieneFuente`: «S».**
Rama `omen2-rrhh-23`, base `origin/ear/siguiente` 539b6112. Va en el EAR final y la integra `omen-saa-1-arb`.

## Qué pasa hoy
En `RHH.CNTE`, las tres banderas que lee la nómina nacen **nulas** cuando el contrato se crea desde la ficha:
- `CNTEAPRT`, aporte al IESS;
- `CNTEDCMS`, derecho al décimo cuarto;
- `CNTERTFN`, retención en la fuente.

La nómina toma el nulo como «N»: no aporta, no paga el décimo y no retiene, y no avisa.

## Cambio, portado de `e9bec911` (lote 14 de VCN, que NO se mezcla entero)
En `ContratoEmpleadoServiceImpl.saveSingle`, **solo en el alta** (rama `else` de `esActualizacion`), después del estado y
de la fecha de registro: si llega en blanco, cada una de las tres banderas se graba en «S», que es el valor de un
empleado en relación de dependencia. Un contrato de servicios profesionales sigue mandando «N» desde la pantalla.
- **La actualización no cambia:** un contrato existente con la bandera nula sigue nulo. Eso se mide con el `e2-119`, y
  si hay que corregirlo se decide aparte.
- **No se porta** el otro cambio del mismo hunk de `e9bec911`, el VCN #16 (`generarAvisoEntrada`): no está pedido.
- Sin propiedad: solo afecta contratos nuevos, que hoy nacerían mal.

## Pruebas
- Suite nueva `tools/pruebas/correr-pruebas-rrhh23.sh`, sin framework. Los casos:
  - un alta con las tres banderas nulas o en blanco las graba en «S»;
  - un alta con «N» las deja en «N»;
  - una actualización con nulo no las toca.
- `mvn -o -q compile`.

## Datos: `sql/e2-119-contratos-vigentes-banderas-nulas.md`
Solo lectura y sin nombres: cuenta, por bandera, los contratos vigentes que la tienen en nulo.
