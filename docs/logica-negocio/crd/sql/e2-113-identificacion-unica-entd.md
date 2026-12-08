# e2-113 — Identificación única en `CRD.ENTD` (L-4)

**Equipo 2, 2026-11-28.** Lo pide el L-4 (`crd/L4-OBLIGATORIOS-PARTICIPE.md` §3). Solo lectura **hasta el
bloque 3**, que está comentado y se corre aparte. Los `.sql` van puros: sin `WHENEVER`, `SET` ni `DEFINE`.
**Ninguna consulta muestra cédulas ni nombres**: solo conteos y códigos de entidad.

## Bloque 0 — ¿Ya existe un índice o una restricción única sobre `ENTDNMID`?

```sql
SELECT i.index_name, i.uniqueness, c.column_expression, ic.column_name
  FROM all_indexes i
  JOIN all_ind_columns ic ON ic.index_owner = i.owner AND ic.index_name = i.index_name
  LEFT JOIN all_ind_expressions c ON c.index_owner = i.owner AND c.index_name = i.index_name
 WHERE i.table_owner = 'CRD' AND i.table_name = 'ENTD'
 ORDER BY i.index_name;
```

Esperado: ninguna fila `UNIQUE` sobre `ENTDNMID` ni sobre `TRIM(ENTDNMID)`. Si ya existe, **no se corre el
bloque 3**: avisar al árbitro del equipo 2.

## Bloque 1 — Duplicados por identificación trimeada (CONTROL ANTES)

```sql
SELECT COUNT(*)                     AS identificaciones_repetidas,
       NVL(SUM(veces), 0)           AS filas_involucradas,
       NVL(SUM(veces) - COUNT(*), 0) AS filas_sobrantes
  FROM (SELECT TRIM(ENTDNMID) id, COUNT(*) veces
          FROM CRD.ENTD
         WHERE ENTDNMID IS NOT NULL
         GROUP BY TRIM(ENTDNMID)
        HAVING COUNT(*) > 1);
```

```sql
-- Detalle sin cédulas: los códigos de entidad de cada grupo repetido, numerados por grupo.
SELECT DENSE_RANK() OVER (ORDER BY TRIM(ENTDNMID)) AS grupo,
       ENTDCDGO,
       ENTDIDST                                      AS estado,
       CASE WHEN ENTDNMID <> TRIM(ENTDNMID) THEN 'CON ESPACIOS' ELSE 'LIMPIA' END AS forma
  FROM CRD.ENTD
 WHERE TRIM(ENTDNMID) IN (SELECT TRIM(ENTDNMID) FROM CRD.ENTD
                           WHERE ENTDNMID IS NOT NULL
                           GROUP BY TRIM(ENTDNMID) HAVING COUNT(*) > 1)
 ORDER BY 1, 2;
```

## Bloque 2 — Identificaciones con espacios o nulas (informativo)

```sql
SELECT SUM(CASE WHEN ENTDNMID IS NULL THEN 1 ELSE 0 END)                AS nulas,
       SUM(CASE WHEN ENTDNMID <> TRIM(ENTDNMID) THEN 1 ELSE 0 END)      AS con_espacios,
       COUNT(*)                                                        AS total
  FROM CRD.ENTD;
```

## Bloque 3 — Índice único (COMENTADO: solo cuando el bloque 1 dé 0)

Mientras el bloque 1 devuelva duplicados, **no se corre**. Se corre recién cuando el frente de depuración de
duplicados (de `crd`) los haya fusionado. Es DDL, así que confirma solo.

```sql
-- CREATE UNIQUE INDEX CRD.UX_ENTD_NMID_TRIM ON CRD.ENTD (TRIM(ENTDNMID));
```

## Bloque 4 — Control DESPUÉS del bloque 3

```sql
SELECT index_name, uniqueness, status
  FROM all_indexes
 WHERE owner = 'CRD' AND index_name = 'UX_ENTD_NMID_TRIM';
```

Esperado: una fila `UNIQUE` / `VALID`.

## Reverso (comentado)

```sql
-- DROP INDEX CRD.UX_ENTD_NMID_TRIM;
```

## Lo que hay que mandar de vuelta
Las salidas de los bloques 0, 1 (el resumen: el detalle es solo para quien depure) y 2. Si el bloque 1 da más
de 0, el L-4 se entrega igual: la unicidad la cuida el servicio y el índice queda pendiente.
