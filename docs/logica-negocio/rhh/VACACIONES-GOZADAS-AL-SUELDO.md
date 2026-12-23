# RHH: vacaciones gozadas pagadas al sueldo vigente, por propiedad (laptop2, 2026-12-23)

Equipo `lap-saa-2`. **Decisión del usuario el 2026-12-23**, a pedido del cliente: «los valores deben cuadrar cerrados»,
es decir, sueldo más vacaciones pagadas = sueldo mensual.

## El caso

Con la regla corregida (`VALOR-DIA-VACACIONES-MESES-SIN-BASE.md`), la novedad «Vacaciones pagadas» vale días × el
promedio de 1/24 de lo ganado (Código de Trabajo, art. 71). Cuando en la historia hubo otros ingresos que son base de
vacaciones, o un mes distinto, sueldo más vacaciones no da el sueldo:

- un colaborador con sueldo de 700 → 702,16;
- otro con sueldo de 2.200 → 2.199,79.

El cliente quiere que dé exacto: 700 y 2.200.

**Advertencia registrada:** el art. 71 fija el pago en 1/24 de lo ganado. Pagar al sueldo vigente puede quedar
**por debajo** de ese mínimo, como en el caso de 702,16 → 700. El usuario lo eligió sabiéndolo. Que el contador lo
apruebe por escrito queda como recomendación.

## La regla

Propiedad de sistema nueva **`saa.rhh.vacacionesGozadasAlSueldo`**, **apagada por defecto**: el producto es
multicliente y los demás clientes siguen con 1/24. Se lee como las otras, con
`Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim())`.

Con la propiedad encendida, **al aprobar una solicitud de vacaciones**:

- valor de la novedad = `redondea(salarioBase × días / PRNMDIAS)`;
- `salarioBase` es el del contrato vigente del colaborador a `fechaDesde` de la solicitud. Usar el mismo contrato
  que usa el motor para el sueldo del periodo. Si no se encuentra, **error claro**: no se cae a 1/24 sin avisar;
- `PRNMDIAS` es `prnm.getDiasMes()` del año de `fechaDesde`, el mismo divisor que el motor usa para el sueldo.

Como el motor calcula el sueldo con `salarioBase × (días − días de vacación) / diasMes`, las dos líneas suman el
sueldo mensual. Con divisor 30, el redondeo no deja diferencias.

**No cambian:**
- `valorDiaVacaciones` ni el valor del día de los saldos;
- el finiquito, que sigue valorando con 1/24;
- la provisión de vacaciones;
- el motor.

Esto aplica solo a las vacaciones gozadas.

## Implementación

- **BACKEND**, `SolicitudVacacionesServiceImpl.aprobar`, l.~287. Hoy hace
  `valorDia = acreditacionVacacionesService.valorDiaVacaciones(...)`. Con la propiedad encendida se usa la regla de
  arriba.
- La decisión y el cálculo van en una clase pura nueva, `com.saa.ejb.rhh.util.ReglaVacacionesGozadas`:
  `valorNovedad(boolean alSueldo, Double salarioBase, Double diasMes, Double dias, Double valorDia1_24)`.
- **Pruebas:** `tools/pruebas/correr-pruebas-vacacionesgozadas.sh`.
  - 700, 4 días → 93,33; junto con el sueldo de 26 días, 606,67, suma 700,00;
  - 2.200, 4 días → 293,33; junto con 1.906,67, suma 2.200,00;
  - 2.000, 4 días → 266,67;
  - 482, 1 día → 16,07;
  - con la propiedad apagada → días × valorDia1_24, como hoy;
  - salario null con la propiedad encendida → error.
- Anotar la propiedad en `docs/logica-negocio/rhh/CICLO-APROBACION-VACACIONES.md`.
- **FRONTEND:** nada.

## Despliegue

1. **Antes del EAR:** agregar la propiedad en el WildFly de producción, encendida (`true`). Se agrega como las demás
   `saa.*`, en las `system-properties` de `standalone.xml` o con jboss-cli. Lo hace el líder.
2. Desplegar el EAR.
3. Rehacer las dos solicitudes que no cuadran (anular la aprobación, crear una nueva, aprobar y recalcular). Las que ya
   cuadran no hace falta tocarlas.

Sin scripts SQL.
