# RHH: valor del día de vacaciones con meses sin base y saldos que se citan a sí mismos (laptop2, 2026-12-23)

Equipo `lap-saa-2`. El usuario pidió hacer todos los arreglos. Hallazgo H-2 de `ESTADO-EQUIPO-LAP-2.md`.

## El caso

Un colaborador con sueldo de 2.000 tomó 4 días en diciembre de 2026 (solicitud #81). La novedad «Vacaciones pagadas»
salió en **156,38**, es decir 39,10 por día. Como el sueldo se descuenta por los días de vacaciones (1.733,33), el
colaborador cobra 110,29 menos que su sueldo.

Esto lo corrió el usuario:

| Mes 2026 | Estado PRDN | Base de vacaciones (Σ `PVNMBSCL`, tipo 3) | Días (`ACMN` tipo 10) |
|---|---|---|---|
| 1 | 6 | — | 12 |
| 2 a 7 | 7 | — | 30 |
| 8 a 11 | 7 | 2.000 | 30 |
| 12 | 3 | 1.733,33 | — |

- Saldo `SLDV` del año 2026: 10,25 días pendientes, `SLDVVLDI` 49,4846, `SLDVAPRT = 'N'`.
- De enero a julio, los meses entraron por la **carga histórica** (`CARGA-HISTORICA-NOMINA.md` paso 2). Esa carga
  graba `RNGL` y `PVNM`, pero la base de la provisión (`PVNMBSCL`) está vacía o no existe. **Sin verificar:** cuál
  de las dos (consulta C1 abajo).

## Los defectos (`AcreditacionVacacionesServiceImpl.valorDiaVacaciones`)

### D1 — Los días de meses sin base entran en el divisor
- La base sale de `PVNM`; los días, de `ACMN` tipo 10. El filtro de periodos es el mismo, pero un mes sin base en
  `PVNM` suma días y no suma dinero.
- En el caso: 8.000 de base contra unos 300 días. La ventana da unos 26,7 por día en vez de 66,67.

### D2 — Los saldos que acredita el sistema se ponderan como si fueran historia
- La parte «EL SALDO DE APERTURA ES HISTORIA» recorre **todos** los saldos disponibles, no solo los de apertura.
- Un saldo acreditado por el sistema (`SLDVAPRT = 'N'`) guarda en `SLDVVLDI` una tarifa que salió de este mismo
  método (`acreditar`, l.~271 y l.~764). Cada cálculo se apoya en el anterior, así que un error se arrastra, y la
  ventana termina contada dos veces.
- En el caso: el 49,4846 del saldo 2026 ya venía bajo, y el promedio con la ventana da unos 39.

### D3 — Los valores ya grabados quedan bajos
- `SLDV.SLDVVLDI` de los saldos acreditados por el sistema. `LiquidacionHaberesServiceImpl` (~l.726) valora el
  saldo del finiquito con ese campo, así que **el finiquito también sale bajo**.
- Las novedades «Vacaciones pagadas» que ya se aprobaron.

## La corrección

### BACKEND

1. **Base de la ventana tomada de los renglones**, no de `PVNM`. Para cada mes **cerrado** (`PRDNESTD = 7`) de la
   ventana:
   - **base del mes** = la suma de `RNGL.RNGLVLRO` de la nómina del colaborador en ese periodo, solo de los conceptos
     con la bandera de base de vacaciones (`CPNMBSVC`). Se excluyen las nóminas EXCLUIDA (6) y ANULADA (5).
     **Tiene que ser exactamente la misma regla que usa el motor**: `ProcesoNominaServiceImpl` l.~1153,
     `sumaPorBandera(renglones, "BSVC")`. Copiar esa regla (valor de la bandera, signo de los descuentos si los
     cuenta) y no inventarla. Si `sumaPorBandera` no se puede reproducir en JPQL, **repórtalo y detente**.
   - **días del mes** = `ACMN` tipo 10 (`ACMNDIAS`) de ese mismo periodo, como hoy.
   - **Un mes entra solo si su base es mayor que 0 y sus días son mayores que 0.** Los dos se suman siempre juntos.
   - `mesesConDatos` = la cantidad de meses que entraron.
2. **Solo los saldos de apertura se ponderan como historia:** `SLDVAPRT = 'S'`, disponibles y no caducados, con días
   pendientes y valor del día. Los acreditados por el sistema (`'N'`) **no entran**, porque su tarifa sale de la misma
   ventana. Lo demás del método queda igual: el corte de 12 meses, la ponderación por días y el redondeo.
3. **El cálculo puro va en una clase nueva sin servidor,** por ejemplo `com.saa.ejb.rhh.util.ReglaValorDiaVacaciones`:
   - recibe la lista de meses (base, días), la de saldos de apertura (días, valor del día), `PRNMDIVC`, `PRNMDANO` y
     el tamaño de la ventana;
   - devuelve la tarifa;
   - el servicio solo hace las consultas y la llama.
4. **Pruebas sin framework,** con el modelo de `tools/pruebas/` y un script nuevo
   `correr-pruebas-valordiavacaciones.sh`. Casos mínimos:
   - el caso: meses 1 a 7 con días y base 0, 8 a 11 con 2.000 y 30, sin saldo de apertura → **66,6667**;
   - los mismos meses, más un saldo **no** de apertura a 49,4846 → no se pasa a la regla, así que **66,6667**;
   - 12 meses de 482 por 30 → 16,0667;
   - 2 meses de 2.000 por 30, más un saldo de apertura de 10 días a 15,6354 → la ponderación por días, con
     `diasVentana = 60 × 15 / 360 = 2,5`, da (10 × 15,6354 + 2,5 × 66,6667) / 12,5;
   - sin meses y sin saldo → 0;
   - el primer mes con 12 días y base 800 → la tarifa del mes es 66,6667, no 26,67.
5. Actualizar `docs/logica-negocio/rhh/CICLO-ACREDITACION-VACACIONES.md` con la regla nueva, en el mismo commit.
6. **Verificar sin cambiar código,** y reportarlo:
   - que volver a correr la acreditación de vacaciones de 2026 sobre un saldo que ya existe **reescribe `SLDVVLDI`**
     (`acreditar` y `acreditarDevengoMensual` dicen ser idempotentes);
   - si una corrida ya registrada lo impide, decir qué lo bloquea y por qué pantalla o endpoint se vuelve a correr.

No cambian el motor (`ProcesoNominaServiceImpl`), la provisión mensual, el sueldo descontado por días de vacaciones
ni `LiquidacionHaberesServiceImpl`.

### FRONTEND

Nada.

## Después de desplegar (lo hace el usuario)

1. **Volver a correr la acreditación de vacaciones de 2026,** para que `SLDVVLDI` se recalcule con la regla nueva (D3).
2. **Solicitud #81:** anular la aprobación y volver a aprobarla. Esto borra la novedad de 156,38 y crea otra con la
   tarifa nueva. Se puede porque diciembre está calculado (3) y no pagado. Después, recalcular a ese colaborador en
   diciembre.
3. **Otras solicitudes de 2026** aprobadas en periodos ya pagados: no se tocan solas. La consulta C2 las lista para
   que el contador decida si se ajustan con una novedad.
4. **Finiquitos de 2026** que valoraron un saldo con `SLDVVLDI` bajo: la consulta C3 los lista. El contador decide.

## Consultas de diagnóstico (solo lectura, las corre el usuario)

```sql
-- C1) Carga histórica: ¿las provisiones de vacaciones existen sin base, o no existen?
SELECT p.PRDNANOO, p.PRDNMSEE, COUNT(v.PVNMCDGO) AS filas, COUNT(v.PVNMBSCL) AS con_base, SUM(v.PVNMVLOR) AS valor
FROM RHH.PRDN p LEFT JOIN RHH.PVNM v ON v.PRDNCDGO = p.PRDNCDGO AND v.PVNMTPPR = 3
WHERE p.PRDNANOO = 2026
GROUP BY p.PRDNANOO, p.PRDNMSEE ORDER BY 2;

-- C2) Novedades de vacaciones pagadas de 2026, con el valor por día
SELECT m.MPLDIDNT, p.PRDNMSEE, p.PRDNESTD, nv.NVNMCANT, nv.NVNMVLRR,
       ROUND(nv.NVNMVLRR / NULLIF(nv.NVNMCANT, 0), 4) AS por_dia, nv.NVNMDSCR
FROM RHH.NVNM nv
JOIN RHH.CPNM c ON c.CPNMCDGO = nv.CPNMCDGO AND c.CPNMALTR = 12
JOIN RHH.MPLD m ON m.MPLDCDGO = nv.MPLDCDGO
JOIN RHH.PRDN p ON p.PRDNCDGO = nv.PRDNCDGO
WHERE p.PRDNANOO = 2026 AND nv.NVNMESTD = 1
ORDER BY p.PRDNMSEE, m.MPLDIDNT;

-- C3) Saldos acreditados por el sistema y su valor del día
SELECT m.MPLDIDNT, s.SLDVANOO, s.SLDVPNDE, s.SLDVVLDI, s.SLDVAPRT, s.SLDVCDCD
FROM RHH.SLDV s JOIN RHH.MPLD m ON m.MPLDCDGO = s.MPLDCDGO
WHERE s.SLDVESTD = 1
ORDER BY s.SLDVAPRT, m.MPLDIDNT, s.SLDVANOO;
```

## Despliegue

Sin scripts ni propiedades. Va en el EAR siguiente a prod-1221b.
