# Pendiente del préstamo a una fecha de pago

SOLO LECTURA. Devuelve lo que un cobro con esa **fecha de pago** le aplicaría a cada cuota, con la mora recalculada a esa fecha. Lo usa la pantalla de cobros manuales: la mora guardada en la cuota (`DTPRMRAA`) es la del último cálculo y no sirve para cotizar un pago.

## Petición

`GET /SaaBE/rest/prst/pendienteALaFecha/{idPrestamo}?fecha=2026-12-02`

| Parámetro | |
|---|---|
| `idPrestamo` | `PRSTCDGO`. **No** es el número de operación de ASOPREP (`PRSTIDAS`). |
| `fecha` | Fecha de pago, `yyyy-MM-dd`. Opcional; sin ella, hoy (fecha del servidor). Puede ser pasada, hoy o futura. |

## Respuestas

`200` JSON. `400` texto si la fecha no es `yyyy-MM-dd`. `404` texto si el préstamo no existe. `500` texto.

```json
{
  "idPrestamo": 2837,
  "idAsoprep": 70887,
  "idEstadoPrestamo": 2,
  "fecha": "2026-12-02",
  "moraRecalculada": true,
  "cuotas": [
    {
      "idDetalle": 123456,
      "numeroCuota": 22,
      "fechaVencimiento": "2026-11-30",
      "estado": 6,
      "capital": 4.97,
      "interes": 0.00,
      "interesVencido": 0.00,
      "mora": 0.06,
      "desgravamen": 0.00,
      "seguroIncendio": 0.00,
      "total": 5.03
    }
  ],
  "vencidoAntesDelMes": 5.03,
  "alDiaHastaFinDeMes": 5.03,
  "totalPendiente": 5.03
}
```

## Campos

- `cuotas`: las que no están en `DTPRESTD` 4 (pagada), 7 (cancelada anticipada) ni 9 (anulada), por número, futuras incluidas. Puede venir `[]`.
- Importes: número, nunca null. Fechas: texto `yyyy-MM-dd`. Pueden venir null en datos viejos: `idAsoprep`, `idEstadoPrestamo`, `numeroCuota`, `fechaVencimiento`, `estado`.
- `capital` … `seguroIncendio`: lo **pendiente** por componente (descontados los pagos).
- `total`: lo que el motor de pagos le aplicaría a la cuota con esa fecha de pago. **Se usa tal cual**: no re-sumar componentes (en cuotas migradas puede no coincidir con la suma).
- `vencidoAntesDelMes`: Σ `total` de las cuotas que vencen antes del día 1 del mes de `fecha`.
- `alDiaHastaFinDeMes`: Σ `total` de las que vencen hasta el último día de ese mes (incluye lo anterior).
- `totalPendiente`: Σ `total` de todas.
- `moraRecalculada`: siempre `true`.

## De dónde sale cada número

- Mora: `ProcesoMoraPrestamoService.moraCuotaALaFechaDePago`, la misma decisión por cuota que ejecuta `recalcularMoraALaFechaDePagoDetalle` al procesar un cobro tardío (incluye: una cuota con un pago posterior a `fecha` conserva su mora).
- Pendiente y total: `MotorPagoPrestamoService.saldosQueCobraria`, con los mismos saldos al corte y la misma regla de mora no cobrable (C43) que el motor.
- La mora se recalcula **siempre** a `fecha`. `procesarCobro` recalcula solo cuando la fecha de pago es anterior al día en que se procesa: un cobro procesado el mismo día de su fecha de pago usa la mora guardada y puede diferir de esta consulta.
- El reproceso de un mes pasado (reapertura al corte) no está contemplado aquí.

Prueba: `sh tools/pruebas/correr-pruebas-pendientealafecha.sh`.
