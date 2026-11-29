# e2-123 — Líneas de provisión del SAA (40, 41, 42, 43, 45) en la plantilla de liquidación, con su cuenta real

**Equipo 2, 2026-11-29.** Diseño: `general/P3-E2-DISENO-CORTO-POR-ITEM.md`, H05 (3), opción B. Empresa 1236.
- **Qué hace:** la liquidación de ex trabajadores reparte cada concepto entre la línea 46 (2.5.02, que trae el
  `e2-121`) y la provisión del SAA del concepto:

  | Concepto | Línea |
  |---|---|
  | vacaciones | 42 |
  | décimo tercero | 40 |
  | décimo cuarto | 41 |
  | fondos de reserva | 43 |
  | desahucio | 45 |

  Con la propiedad encendida, `enviarATesoreria` y `cuentasSugeridas` buscan esas líneas **en la plantilla de
  liquidación** (`RHH.CFNM.CFNMPLLQ`). Una línea que falta, o que tiene la cuenta **marcadora**, cuenta como ausente.
- **Este script** copia a la plantilla de liquidación la cuenta que esa misma línea tiene en la plantilla de
  **provisiones** (`CFNMPLPR`), que es la que el motor usa al provisionar. Así la provisión que se consume es la misma
  que se dotó.
- **No toca** una línea que ya existe con una cuenta real.
- ⚠ **No hace falta antes del WAR:** sin las líneas no falla nada. El concepto solo admite la 46 y va un aviso. **Sí
  hace falta antes de encender `saa.rhh.liquidacionExternaContraProvisionTraida`.**
- **Forma:** `.sql` puros, en una sesión interactiva, con el `COMMIT` a mano. **Antes se corre el `e2-122`** (solo
  lectura), que muestra lo mismo que el bloque 0.1 de aquí.

## Bloque 0 — Controles ANTES (solo lectura)

```sql
SELECT 'BLOQUE 0.1 - lineas en liquidacion y provisiones' AS bloque,
       CASE WHEN p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236) THEN 'LIQUIDACION' ELSE 'PROVISIONES' END AS plantilla,
       d.DTPLAXL1 AS linea, d.DTPLCDGO, n.PLNNCDGO, n.PLNNCNTA, n.PLNNNMBR, n.PLNNTPOO, d.DTPLMVMN, d.DTPLESTD
  FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PJRQCDGO = 1236
   AND (p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
        OR p.PLNSCDAL IN (SELECT c.CFNMPLPR FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236))
   AND d.DTPLAXL1 IN (40, 41, 42, 43, 45, 46)
 ORDER BY 2, 3;
```
Lo que dice cada fila:
- **En PROVISIONES:** 40, 41, 42, 43 y 45, cada una una vez, con una cuenta de movimiento (`PLNNTPOO = 2`). La que
  falte en provisiones **no se puede copiar**: se reporta y la decide el contador.
- **En LIQUIDACIÓN:** las que ya estén con una cuenta real se dejan. Las que estén con la **cuenta marcadora** se
  corrigen en el bloque 2. Las que falten se insertan en el bloque 1.

```sql
SELECT 'BLOQUE 0.2 - cuenta marcadora' AS bloque, n.PLNNCDGO, n.PLNNCNTA, n.PLNNNMBR, n.PLNNTPOO
  FROM CNT.PLNN n WHERE n.PJRQCDGO = 1236 AND n.PLNNCDGO = 9678;
```
Es informativo: el seed original de la plantilla 166 sembró la 40, la 41 y la 42 con la marcadora 9678. **Antes de
correr el bloque 2, confirma con esta salida que 9678 es la marcadora** (cuenta de agrupación o «POR CONFIGURAR»). Si
no lo es, **no se corre el bloque 2**: avisa al árbitro del equipo 2.

```sql
SELECT 'BLOQUE 0.3 - secuencia DTPL' AS bloque,
       (SELECT MAX(DTPLCDGO) FROM CNT.DTPL) AS max_pk,
       (SELECT LAST_NUMBER FROM ALL_SEQUENCES WHERE SEQUENCE_OWNER = 'CNT' AND SEQUENCE_NAME = 'SQ_DTPLCDGO') AS secuencia
  FROM DUAL;
```
Esperado: `secuencia > max_pk`. Si no, **no se corre el bloque 1**.

```sql
SELECT 'BLOQUE 0.4 - plantillas de la empresa' AS bloque, c.CFNMPLLQ AS liquidacion, c.CFNMPLPR AS provisiones,
       (SELECT COUNT(*) FROM CNT.PLNS p WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL = c.CFNMPLLQ) AS n_liq,
       (SELECT COUNT(*) FROM CNT.PLNS p WHERE p.PJRQCDGO = 1236 AND p.PLNSCDAL = c.CFNMPLPR) AS n_prov
  FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236;
```
Esperado: **1 fila**, con `n_liq = 1` y `n_prov = 1`.

```sql
SELECT 'BLOQUE 0.5 - cuenta distinta entre liquidacion y provisiones' AS bloque,
       dl.DTPLAXL1 AS linea, dl.DTPLCDGO AS dtpl_liq, nl.PLNNCNTA AS cuenta_liq, nl.PLNNNMBR AS nombre_liq,
       np.PLNNCNTA AS cuenta_prov, np.PLNNNMBR AS nombre_prov,
       CASE WHEN EXISTS (SELECT 1 FROM CNT.DTPL dx JOIN CNT.DTPL dy ON dy.PLNSCDGO = dx.PLNSCDGO
                          WHERE dx.PLNSCDGO = dp.PLNSCDGO AND dx.DTPLAXL1 = dl.DTPLAXL1
                            AND dy.DTPLAXL1 <> dl.DTPLAXL1 AND dy.PLNNCDGO = dl.PLNNCDGO
                            AND dy.DTPLAXL1 IN (40, 41, 42, 43, 45))
            THEN 'CRUZADA' ELSE 'DISTINTA' END AS diagnostico
  FROM CNT.PLNS pl JOIN CNT.DTPL dl ON dl.PLNSCDGO = pl.PLNSCDGO JOIN CNT.PLNN nl ON nl.PLNNCDGO = dl.PLNNCDGO
  JOIN CNT.PLNS pp ON pp.PJRQCDGO = pl.PJRQCDGO
  JOIN CNT.DTPL dp ON dp.PLNSCDGO = pp.PLNSCDGO AND dp.DTPLAXL1 = dl.DTPLAXL1
  JOIN CNT.PLNN np ON np.PLNNCDGO = dp.PLNNCDGO
 WHERE pl.PJRQCDGO = 1236
   AND pl.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
   AND pp.PLNSCDAL IN (SELECT c.CFNMPLPR FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
   AND dl.DTPLAXL1 IN (40, 41, 42, 43, 45)
   AND dl.PLNNCDGO <> dp.PLNNCDGO
   AND dl.PLNNCDGO <> 9678
 ORDER BY dl.DTPLAXL1;
```
Es solo informativo. Muestra las líneas que existen en las dos plantillas con una cuenta real distinta:
- **`CRUZADA`:** la cuenta de esa línea en liquidación es la que provisiones tiene en **otra** de las líneas 40-45.
- **Lo que mostró el `e2-122` el 2026-11-29:**

  | Línea | Liquidación (166) | Provisiones (164) |
  |---|---|---|
  | 40 | 2.5.09 | 2.5.08 |
  | 41 | 2.5.08 | 2.5.09 |

  Si sale eso, son **dos filas `CRUZADA`**.
- **Los bloques 1 y 2 no lo corrigen:** solo tocan las líneas que faltan o que tienen la marcadora. Para eso está el
  **bloque 2b, opcional y comentado**.
- **Antes de descomentarlo, el contador confirma cuál de las dos plantillas tiene la cuenta correcta** de cada línea.
  Lo consulta `omen-saa-1-arb` al usuario.
- **Si la correcta es la 166 (liquidación),** no se corre el 2b. Lo que se corrige es la plantilla de provisiones, y
  eso es otro script: se le pide al árbitro del equipo 2.

## Bloque 1 — Insertar en liquidación las líneas que faltan, con la cuenta de provisiones

```sql
INSERT INTO CNT.DTPL (DTPLCDGO, PLNSCDGO, PLNNCDGO, DTPLAXL1, DTPLAXL2, DTPLMVMN, DTPLDSCR, DTPLESTD)
SELECT CNT.SQ_DTPLCDGO.NEXTVAL, liq.PLNSCDGO, dp.PLNNCDGO, dp.DTPLAXL1, 0, 1,
       'Provision del SAA consumida en la liquidacion (copiada de la plantilla de provisiones, e2-123)', 1
  FROM CNT.PLNS liq
  JOIN CNT.PLNS prv ON prv.PJRQCDGO = liq.PJRQCDGO
  JOIN CNT.DTPL dp  ON dp.PLNSCDGO = prv.PLNSCDGO
 WHERE liq.PJRQCDGO = 1236
   AND liq.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
   AND prv.PLNSCDAL IN (SELECT c.CFNMPLPR FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
   AND dp.DTPLAXL1 IN (40, 41, 42, 43, 45)
   AND dp.PLNNCDGO <> 9678
   AND NOT EXISTS (SELECT 1 FROM CNT.DTPL d WHERE d.PLNSCDGO = liq.PLNSCDGO AND d.DTPLAXL1 = dp.DTPLAXL1);
```
Esperado: tantas filas como líneas faltaban en liquidación y existen en provisiones con una cuenta real. Si da más
filas que líneas, la plantilla de provisiones tiene una línea repetida: se hace **ROLLBACK** y se avisa.

## Bloque 2 — Corregir en liquidación las líneas con la cuenta marcadora
Solo si el bloque 0.2 confirmó que 9678 es la marcadora.

```sql
UPDATE CNT.DTPL d
   SET d.PLNNCDGO = (SELECT dp.PLNNCDGO
                       FROM CNT.PLNS prv JOIN CNT.DTPL dp ON dp.PLNSCDGO = prv.PLNSCDGO
                      WHERE prv.PJRQCDGO = 1236
                        AND prv.PLNSCDAL IN (SELECT c.CFNMPLPR FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
                        AND dp.DTPLAXL1 = d.DTPLAXL1 AND dp.PLNNCDGO <> 9678)
 WHERE d.PLNNCDGO = 9678
   AND d.DTPLAXL1 IN (40, 41, 42, 43, 45)
   AND d.PLNSCDGO IN (SELECT p.PLNSCDGO FROM CNT.PLNS p WHERE p.PJRQCDGO = 1236
                       AND p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236))
   AND EXISTS (SELECT 1 FROM CNT.PLNS prv JOIN CNT.DTPL dp ON dp.PLNSCDGO = prv.PLNSCDGO
                WHERE prv.PJRQCDGO = 1236
                  AND prv.PLNSCDAL IN (SELECT c.CFNMPLPR FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
                  AND dp.DTPLAXL1 = d.DTPLAXL1 AND dp.PLNNCDGO <> 9678);
```
Si falla con ORA-01427, la plantilla de provisiones tiene una línea repetida: se avisa. **Antes de correrlo, se
anota en la bitácora la salida del bloque 0.1**, que hace de respaldo del `PLNNCDGO` anterior de cada línea.

## Bloque 2b — OPCIONAL, comentado: alinear la liquidación con provisiones en las líneas que el bloque 0.5 mostró
⛔ **No se corre sin la confirmación del contador** de que la cuenta correcta es la de **provisiones** (164). Antes se
anota en la bitácora la salida del 0.1 y del 0.5, que hacen de respaldo.

El bloque corrige **solo** las líneas que el 0.5 mostró con cuenta real distinta, que en la medición fueron la 40 y la
41. Las que el contador no confirme se sacan de la lista `IN`.

```sql
-- UPDATE CNT.DTPL d
--    SET d.PLNNCDGO = (SELECT dp.PLNNCDGO
--                        FROM CNT.PLNS prv JOIN CNT.DTPL dp ON dp.PLNSCDGO = prv.PLNSCDGO
--                       WHERE prv.PJRQCDGO = 1236
--                         AND prv.PLNSCDAL IN (SELECT c.CFNMPLPR FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
--                         AND dp.DTPLAXL1 = d.DTPLAXL1 AND dp.PLNNCDGO <> 9678)
--  WHERE d.DTPLAXL1 IN (40, 41)
--    AND d.PLNNCDGO <> 9678
--    AND d.PLNSCDGO IN (SELECT p.PLNSCDGO FROM CNT.PLNS p WHERE p.PJRQCDGO = 1236
--                        AND p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236))
--    AND EXISTS (SELECT 1 FROM CNT.PLNS prv JOIN CNT.DTPL dp ON dp.PLNSCDGO = prv.PLNSCDGO
--                 WHERE prv.PJRQCDGO = 1236
--                   AND prv.PLNSCDAL IN (SELECT c.CFNMPLPR FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
--                   AND dp.DTPLAXL1 = d.DTPLAXL1 AND dp.PLNNCDGO <> 9678
--                   AND dp.PLNNCDGO <> d.PLNNCDGO);
```
- **Esperado:** tantas filas como líneas en el `IN` que estaban distintas. Con la medición, son **2**. Si da otra
  cifra, se hace **ROLLBACK** y se avisa.
- **ORA-01427** significa una línea repetida en provisiones: se avisa.
- **Después se repite el bloque 0.5,** que tiene que dar **0 filas** en las líneas corregidas, y se sigue con el
  bloque 3.
- ⚠ **Los asientos de liquidación que ya se registraron con la cuenta anterior no cambian.** Si hay que reclasificar
  saldos, eso lo decide el contador aparte.

## Bloque 3 — Control DESPUÉS

```sql
SELECT 'BLOQUE 3' AS bloque, d.DTPLAXL1 AS linea, d.DTPLCDGO, n.PLNNCNTA, n.PLNNTPOO, d.DTPLMVMN, d.DTPLESTD
  FROM CNT.PLNS p JOIN CNT.DTPL d ON d.PLNSCDGO = p.PLNSCDGO JOIN CNT.PLNN n ON n.PLNNCDGO = d.PLNNCDGO
 WHERE p.PJRQCDGO = 1236
   AND p.PLNSCDAL IN (SELECT c.CFNMPLLQ FROM RHH.CFNM c WHERE c.PJRQCDGO = 1236)
   AND d.DTPLAXL1 IN (40, 41, 42, 43, 45, 46)
 ORDER BY d.DTPLAXL1;
```
Esperado: cada línea **una vez**, ninguna con 9678 y todas de movimiento. La 46 sale si ya se corrió el `e2-121`. Con
esto bien, se hace `COMMIT;`, a mano.

## Reverso (comentado)

```sql
-- Insertadas por este script:
-- DELETE FROM CNT.DTPL d
--  WHERE d.DTPLDSCR = 'Provision del SAA consumida en la liquidacion (copiada de la plantilla de provisiones, e2-123)';
-- Las del bloque 2: volver cada DTPLCDGO a su PLNNCDGO anterior, tomado de la salida del bloque 0.1 que se anotó:
-- UPDATE CNT.DTPL SET PLNNCDGO = <anterior> WHERE DTPLCDGO = <dtplcdgo>;
-- Las del bloque 2b (si se corrió): lo mismo, con el PLNNCDGO anterior tomado de la salida anotada del 0.1:
-- UPDATE CNT.DTPL SET PLNNCDGO = <anterior> WHERE DTPLCDGO = <dtpl_liq del 0.5>;
-- COMMIT;
```
