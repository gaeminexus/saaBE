# e2-121 — Línea 46 «provisión de beneficios de la administración anterior» (2.5.02) en la plantilla de liquidación

**Equipo 2, 2026-11-29.** Diseño: `general/P3-E2-DISENO-CORTO-POR-ITEM.md`, H05 (1). Patrón: `crd/sql/C45-03`. Empresa 1236.
- **Para qué sirve:** la liquidación de ex trabajadores (`LiquidacionExternaServiceImpl`) consume la provisión traída
  de la administración anterior (2.5.02, D-179, D-202) y no la del personal activo. El BE sugiere la cuenta por esta
  línea (`RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR = 46`), y la cuenta nunca va en el código.
- **Dónde va:** en la plantilla de **liquidación** de la empresa, `RHH.CFNM.CFNMPLLQ`, que hoy es el alterno 166.
- ⛔ **Va ANTES del WAR de `omen2-p3-rhh`.** Sin la línea, el endpoint `GET /rest/lqex/cuentasSugeridas/{idEmpresa}` no
  falla: responde sin sugerencia para los conceptos 2, 3 y 4, con un aviso.
- **Forma:** los `.sql` son puros. Se corre en una sesión interactiva y el `COMMIT` se hace a mano.

## Bloque 0 — Controles ANTES (solo lectura)

```sql
SELECT 'BLOQUE 0.1 - cuenta' AS bloque, PLNNCDGO, PLNNCNTA, PLNNNMBR, PLNNTPOO
  FROM CNT.PLNN WHERE PJRQCDGO = 1236 AND PLNNCNTA = '2.5.02';
```
Esperado: **1 fila con `PLNNTPOO = 2`** (de movimiento).
- ⚠ Si da `PLNNTPOO` distinto de 2, 2.5.02 es una cuenta **de agrupación**. **No se corre:** el usuario tiene que dar
  la subcuenta de movimiento real. La plantilla no puede apuntar a una cuenta padre.
- Si da 0 filas, tampoco se corre.

```sql
SELECT 'BLOQUE 0.2 - plantilla de liquidacion' AS bloque, p.PLNSCDAL, COUNT(*) AS cuantas, MIN(p.PLNSCDGO) AS plnscdgo, MIN(p.PLNSNMBR) AS nombre
  FROM CNT.PLNS p
 WHERE p.PJRQCDGO = 1236
   AND p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
 GROUP BY p.PLNSCDAL;
```
Esperado: **1 fila, con `cuantas = 1`**. Hoy es el alterno 166, PLANTILLA LIQUIDACION DE HABERES.

```sql
SELECT 'BLOQUE 0.3 - aux1 46 libre' AS bloque, d.DTPLCDGO, d.DTPLAXL1, d.PLNNCDGO
  FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO
 WHERE p.PJRQCDGO = 1236
   AND p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
   AND d.DTPLAXL1 = 46;
```
Esperado: **0 filas**.

```sql
SELECT 'BLOQUE 0.4 - secuencia DTPL' AS bloque,
       (SELECT MAX(DTPLCDGO) FROM CNT.DTPL) AS max_pk,
       (SELECT LAST_NUMBER FROM ALL_SEQUENCES WHERE SEQUENCE_OWNER = 'CNT' AND SEQUENCE_NAME = 'SQ_DTPLCDGO') AS secuencia
  FROM DUAL;
```
Esperado: `secuencia > max_pk`. Si no, **no se corre**: el `NEXTVAL` chocaría con ORA-00001.

```sql
SELECT 'BLOQUE 0.5 - PDTR 46 del rubro 214' AS bloque, d.PDTRCDGO, d.PDTRALTR, d.PDTRDSCR
  FROM SCP.PDTR d JOIN SCP.PRBR r ON r.PRBRCDGO = d.PRBRCDGO
 WHERE r.PRBRALTR = 214 AND d.PDTRALTR = 46;
```
Esperado: **0 filas**.

```sql
SELECT 'BLOQUE 0.6 - PDTR max y secuencia' AS bloque,
       (SELECT MAX(PDTRCDGO) FROM SCP.PDTR) AS max_pk,
       (SELECT LAST_NUMBER FROM ALL_SEQUENCES WHERE SEQUENCE_OWNER = 'SCP' AND SEQUENCE_NAME = 'SQ_PDTRCDGO') AS secuencia
  FROM DUAL;
```
Es informativo. La PK de PDTR se pone explícita, `MAX + 1`, porque `SQ_PDTRCDGO` va atrasada en producción. El
bloque 3 la deja sincronizada.

## Bloque 1 — Línea 46 en la plantilla de liquidación
Solo si 0.1 da 1 fila de movimiento, 0.2 da 1 plantilla, 0.3 da 0 filas y 0.4 da la secuencia por delante.

```sql
INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLAXL1, DTPLAXL2, DTPLMVMN, DTPLDSCR, DTPLESTD)
SELECT CNT.SQ_DTPLCDGO.NEXTVAL, p.PLNSCDGO, n.PLNNCDGO, 46, 0, 1,
       'Provision de beneficios de la administracion anterior (2.5.02)', 1
  FROM CNT.PLNS p
  JOIN CNT.PLNN n ON n.PJRQCDGO = p.PJRQCDGO AND n.PLNNCNTA = '2.5.02'
 WHERE p.PJRQCDGO = 1236
   AND p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
   AND NOT EXISTS (SELECT 1 FROM CNT.DTPL d WHERE d.PLNSCDGO = p.PLNSCDGO AND d.DTPLAXL1 = 46);
```
Esperado: **1 fila insertada**. `DTPLMVMN = 1` va al DEBE, igual que las líneas 40, 41 y 42 de esa plantilla.

## Bloque 2 — Detalle 46 del rubro 214 (catálogo `RHH_LINEA_ASIENTO`)

```sql
INSERT INTO SCP.PDTR (PDTRCDGO, PRBRCDGO, PDTRDSCR, PDTRVLRN, PDTRVLRV, PDTRALTR, PDTRESTD)
SELECT (SELECT NVL(MAX(PDTRCDGO), 0) + 1 FROM SCP.PDTR), r.PRBRCDGO,
       'PROVISION BENEFICIOS ADMINISTRACION ANTERIOR (2.5.02)', NULL, NULL, 46, 1
  FROM SCP.PRBR r WHERE r.PRBRALTR = 214
   AND NOT EXISTS (SELECT 1 FROM SCP.PDTR d WHERE d.PRBRCDGO = r.PRBRCDGO AND d.PDTRALTR = 46);
```
Esperado: **1 fila insertada**.

## Bloque 3 — Sincronizar la secuencia de PDTR (la PK fue explícita)
Solo si el bloque 0.6 mostró la secuencia `SCP.SQ_PDTRCDGO`. Lleva la secuencia por delante del `MAX`, sin bajarla.

```sql
SELECT 'BLOQUE 3 - antes' AS bloque, (SELECT MAX(PDTRCDGO) FROM SCP.PDTR) AS max_pk,
       (SELECT LAST_NUMBER FROM ALL_SEQUENCES WHERE SEQUENCE_OWNER = 'SCP' AND SEQUENCE_NAME = 'SQ_PDTRCDGO') AS secuencia
  FROM DUAL;
```
Si `secuencia <= max_pk`, se corre con `N = max_pk − secuencia + 1`:

```sql
ALTER SEQUENCE SCP.SQ_PDTRCDGO INCREMENT BY N;
SELECT SCP.SQ_PDTRCDGO.NEXTVAL FROM DUAL;
ALTER SEQUENCE SCP.SQ_PDTRCDGO INCREMENT BY 1;
```
⚠ `ALTER SEQUENCE` es DDL y hace commit implícito. Por eso este bloque va **después** de revisar el bloque 4. Si hay
dudas, se hace el `COMMIT` de los bloques 1 y 2 y se deja este bloque para el final.

## Bloque 4 — Control DESPUÉS

```sql
SELECT 'BLOQUE 4.1 - linea' AS bloque, p.PLNSCDAL, p.PLNSCDGO, d.DTPLAXL1, d.DTPLAXL2, d.DTPLMVMN, n.PLNNCNTA, n.PLNNTPOO, d.DTPLESTD
  FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PJRQCDGO = 1236 AND d.DTPLAXL1 = 46
   AND p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236);
```
Esperado: **1 fila**, con 2.5.02, de movimiento, DEBE y estado 1.

```sql
SELECT 'BLOQUE 4.2 - catalogo' AS bloque, d.PDTRCDGO, d.PDTRALTR, d.PDTRDSCR
  FROM SCP.PDTR d JOIN SCP.PRBR r ON r.PRBRCDGO = d.PRBRCDGO
 WHERE r.PRBRALTR = 214 AND d.PDTRALTR = 46;
```
Esperado: **1 fila**. Con los dos controles bien, se hace `COMMIT;`, a mano.

## Reverso (comentado)

```sql
-- DELETE FROM CNT.DTPL d WHERE d.DTPLAXL1 = 46
--    AND d.PLNSCDGO IN (SELECT p.PLNSCDGO FROM CNT.PLNS p WHERE p.PJRQCDGO = 1236
--                        AND p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236));
-- DELETE FROM SCP.PDTR d WHERE d.PDTRALTR = 46 AND d.PRBRCDGO = (SELECT r.PRBRCDGO FROM SCP.PRBR r WHERE r.PRBRALTR = 214);
-- COMMIT;
```
⚠ Si ya se registraron liquidaciones con esa sugerencia, sus asientos no cambian: el reverso solo quita la sugerencia.
