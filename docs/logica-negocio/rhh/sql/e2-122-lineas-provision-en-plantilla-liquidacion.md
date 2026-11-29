# e2-122 — Qué líneas de provisión tiene la plantilla de liquidación (solo lectura)

**Equipo 2, 2026-11-29.** Diseño: `general/P3-E2-DISENO-CORTO-POR-ITEM.md`, H05 (3).
- **Para qué sirve:** antes de programar el reparto entre 2.5.02 (línea 46) y la provisión del SAA, saber qué líneas
  de provisión existen en las plantillas de **liquidación** (`CFNMPLLQ`) y de **provisiones** (`CFNMPLPR`), y con qué
  cuenta. Las líneas son 40 (décimo tercero), 41 (décimo cuarto), 42 (vacaciones), 43 (fondos de reserva), 45
  (desahucio) y 46 (administración anterior).
- **Forma:** solo lectura, sin nombres. Los `.sql` son puros. Empresa 1236.

## Bloque 1 — Líneas 40-46 en las plantillas de liquidación y de provisiones

```sql
SELECT 'BLOQUE 1' AS bloque,
       CASE WHEN p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236) THEN 'LIQUIDACION'
            WHEN p.PLNSCDAL IN (SELECT c.CFNMPLPR FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236) THEN 'PROVISIONES' END AS plantilla,
       p.PLNSCDAL, d.DTPLAXL1 AS linea, d.DTPLMVMN AS mov, n.PLNNCNTA AS cuenta, n.PLNNTPOO AS tipo, d.DTPLESTD AS estado
  FROM CNT.PLNS p
  JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO
  JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PJRQCDGO = 1236
   AND (p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
        OR p.PLNSCDAL IN (SELECT c.CFNMPLPR FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236))
   AND d.DTPLAXL1 IN (40, 41, 42, 43, 45, 46)
 ORDER BY 2, 4;
```

## Bloque 2 — La cuenta 2.5.02 y sus subcuentas

```sql
SELECT 'BLOQUE 2' AS bloque, PLNNCDGO, PLNNCNTA, PLNNTPOO
  FROM CNT.PLNN
 WHERE PJRQCDGO = 1236 AND (PLNNCNTA = '2.5.02' OR PLNNCNTA LIKE '2.5.02.%')
 ORDER BY PLNNCNTA;
```
`PLNNTPOO = 2` es de movimiento. Si 2.5.02 sale como agrupación, el `e2-121` necesita la subcuenta real.

## Lo que hay que mandar de vuelta
La salida de los dos bloques. Dice si las líneas 43 y 45 existen en la plantilla de liquidación, que el reparto de
fondos de reserva y desahucio necesitaría, y qué cuenta lleva la 46.
